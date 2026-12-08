package com.example.ui.editor

import android.content.Context
import android.graphics.Bitmap
import android.opengl.GLES20
import android.opengl.GLSurfaceView
import android.opengl.GLUtils
import android.util.Log
import android.view.Choreographer
import android.view.ViewGroup
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import com.example.media.AdaptivePreviewScaler
import com.example.media.ColorProcessingEngine
import com.example.media.ColorTelemetryCollector
import com.example.media.CubeLut3D
import com.example.media.FrameRequestCoalescer
import com.example.media.IncrementalColorGpuState
import com.example.media.MagicMaskMatte
import com.example.media.MagicMaskMatteStore
import com.example.media.RKeidtColorShaderSource
import com.example.media.ThermalLevel
import com.example.media.ThermalMonitor
import com.example.media.resolveMagicMaskTrackedOffset
import com.example.model.ColorCompareMode
import com.example.model.ColorGradeState
import com.example.model.PowerWindowType
import com.example.model.PreviewFitMode
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Dedicated hardware-accelerated OpenGL ES 2.0 real-time Color Grading Preview View
 * for paused video frames and still images.
 *
 * Key DaVinci-Resolve-style performance features:
 *  - Source frame Bitmap is uploaded to GPU texture ONCE per clip/playhead frame (ZERO re-decoding
 *    and ZERO CPU pixel loops when moving color wheels, sliders, curves, HDR zones, or LUTs!).
 *  - Runs the EXACT SAME GLSL fragment shader ([RKeidtColorShaderSource.FRAGMENT_SHADER]) as
 *    ExoPlayer live playback and Media3 Transformer final export.
 *  - Uses [Choreographer] vsync scheduling + [FrameRequestCoalescer] (`RENDERMODE_WHEN_DIRTY`)
 *    to coalesce rapid touch events with sub-16ms input-to-photon latency and ZERO stale overwrites.
 *  - Adaptive resolution scaling during active dragging with automatic full-quality restoration on release.
 */
@Composable
fun RKeidtGpuColorPreviewView(
    sourceBitmap: Bitmap?,
    sourceFrameId: String,
    grade: ColorGradeState,
    compareMode: ColorCompareMode,
    splitPosition: Float,
    playheadMs: Long,
    fitMode: PreviewFitMode,
    previewQuality: String,
    isActivelyGrading: Boolean,
    cropLeft: Float = 0f,
    cropTop: Float = 0f,
    cropRight: Float = 1f,
    cropBottom: Float = 1f,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val controller = remember { RKeidtGpuPreviewController(context.applicationContext) }

    // Push latest lightweight state & schedule ONE Choreographer vsync GPU draw
    controller.updateState(
        bitmap = sourceBitmap,
        frameId = sourceFrameId,
        grade = grade,
        compareMode = compareMode,
        splitPos = splitPosition,
        playheadMs = playheadMs,
        fitMode = fitMode,
        previewQuality = previewQuality,
        isActivelyGrading = isActivelyGrading,
        cropLeft = cropLeft,
        cropTop = cropTop,
        cropRight = cropRight,
        cropBottom = cropBottom
    )

    DisposableEffect(controller) {
        onDispose {
            controller.release()
        }
    }

    AndroidView(
        factory = { ctx ->
            GLSurfaceView(ctx).apply {
                layoutParams = ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
                setEGLContextClientVersion(2)
                preserveEGLContextOnPause = true
                setRenderer(controller.renderer)
                renderMode = GLSurfaceView.RENDERMODE_WHEN_DIRTY
                controller.attachSurfaceView(this)
            }
        },
        update = { view ->
            controller.attachSurfaceView(view)
        },
        modifier = modifier
    )
}

internal class RKeidtGpuPreviewController(private val appContext: Context) {

    private val coalescer = FrameRequestCoalescer()
    private val vsyncScheduled = AtomicBoolean(false)
    private val surfaceViewRef = AtomicReference<GLSurfaceView?>(null)

    private val stateRef = AtomicReference(RenderParams())
    val renderer = RKeidtGpuPreviewRenderer(stateRef, coalescer)

    private val choreographerCallback = Choreographer.FrameCallback {
        vsyncScheduled.set(false)
        if (coalescer.hasPendingRender()) {
            surfaceViewRef.get()?.requestRender()
        }
    }

    data class RenderParams(
        val bitmap: Bitmap? = null,
        val frameId: String = "",
        val grade: ColorGradeState = ColorGradeState(),
        val compareMode: ColorCompareMode = ColorCompareMode.OFF,
        val splitPos: Float = 0.5f,
        val playheadMs: Long = 0L,
        val fitMode: PreviewFitMode = PreviewFitMode.FIT_SCREEN,
        val previewQuality: String = "Balanced",
        val isActivelyGrading: Boolean = false,
        val thermalLevel: ThermalLevel = ThermalLevel.NOMINAL,
        val cropLeft: Float = 0f,
        val cropTop: Float = 0f,
        val cropRight: Float = 1f,
        val cropBottom: Float = 1f,
        val matteVersion: Int = 0
    )

    private var lastThermalCheckNs = 0L
    private var cachedThermal = ThermalLevel.NOMINAL

    fun attachSurfaceView(view: GLSurfaceView) {
        if (surfaceViewRef.getAndSet(view) !== view) {
            scheduleVsyncRender()
        }
    }

    fun updateState(
        bitmap: Bitmap?,
        frameId: String,
        grade: ColorGradeState,
        compareMode: ColorCompareMode,
        splitPos: Float,
        playheadMs: Long,
        fitMode: PreviewFitMode,
        previewQuality: String,
        isActivelyGrading: Boolean,
        cropLeft: Float = 0f,
        cropTop: Float = 0f,
        cropRight: Float = 1f,
        cropBottom: Float = 1f
    ) {
        val nowNs = System.nanoTime()
        if (nowNs - lastThermalCheckNs > 3_000_000_000L) {
            lastThermalCheckNs = nowNs
            cachedThermal = ThermalMonitor.currentThermalLevel(appContext)
        }
        val currentMatteVer = MagicMaskMatteStore.currentVersion()
        val prev = stateRef.get()
        if (prev.frameId == frameId &&
            prev.bitmap === bitmap &&
            prev.grade == grade &&
            prev.compareMode == compareMode &&
            prev.splitPos == splitPos &&
            prev.playheadMs == playheadMs &&
            prev.fitMode == fitMode &&
            prev.previewQuality == previewQuality &&
            prev.isActivelyGrading == isActivelyGrading &&
            prev.cropLeft == cropLeft &&
            prev.cropTop == cropTop &&
            prev.cropRight == cropRight &&
            prev.cropBottom == cropBottom &&
            prev.matteVersion == currentMatteVer
        ) {
            return
        }

        stateRef.set(
            RenderParams(
                bitmap = bitmap,
                frameId = frameId,
                grade = grade,
                compareMode = compareMode,
                splitPos = splitPos,
                playheadMs = playheadMs,
                fitMode = fitMode,
                previewQuality = previewQuality,
                isActivelyGrading = isActivelyGrading,
                thermalLevel = cachedThermal,
                cropLeft = cropLeft,
                cropTop = cropTop,
                cropRight = cropRight,
                cropBottom = cropBottom,
                matteVersion = currentMatteVer
            )
        )
        coalescer.submitAdjustment(nowNs)
        scheduleVsyncRender()
    }

    private fun scheduleVsyncRender() {
        if (vsyncScheduled.compareAndSet(false, true)) {
            runCatching {
                Choreographer.getInstance().postFrameCallback(choreographerCallback)
            }.onFailure {
                vsyncScheduled.set(false)
                surfaceViewRef.get()?.requestRender()
            }
        }
    }

    fun release() {
        runCatching { Choreographer.getInstance().removeFrameCallback(choreographerCallback) }
        vsyncScheduled.set(false)
        val view = surfaceViewRef.getAndSet(null)
        view?.queueEvent { renderer.releaseGlResources() }
        view?.onPause()
    }
}

internal class RKeidtGpuPreviewRenderer(
    private val paramsRef: AtomicReference<RKeidtGpuPreviewController.RenderParams>,
    private val coalescer: FrameRequestCoalescer
) : GLSurfaceView.Renderer {

    private var programId = 0
    private var sourceTexId = 0
    private var curvesTexId = 0
    private var lutTexId = 0
    private var magicMaskTexId = 0
    private var uploadedMagicMaskVersion = -1
    private var uploadedFrameId = ""
    private var uploadedBitmapRef: Bitmap? = null
    private var sourceWidth = 1
    private var sourceHeight = 1
    private var surfaceWidth = 1
    private var surfaceHeight = 1

    // Offscreen low-res FBO for adaptive interactive scaling during fast scrubbing
    private var fboId = 0
    private var fboTexId = 0
    private var fboW = 0
    private var fboH = 0
    private var blitProgramId = 0

    // Cached attribute & uniform locations (zero glGetUniformLocation calls in draw loop!)
    private var aPosLoc = -1
    private var aTexLoc = -1
    private var uTexSampler = -1
    private var uCurvesTex = -1
    private var uLutTex = -1
    private var uMagicMaskTex = -1
    private var uBypass = -1
    private var uSplitMode = -1
    private var uSplitPos = -1
    private var uTexelSize = -1
    private var uFlipWindowY = -1
    private var uCropRect = -1
    private var uGain = -1
    private var uLift = -1
    private var uOffset = -1
    private var uGamma = -1
    private var uPrimaryParams = -1
    private var uToneBars = -1
    private var uLogShadow = -1
    private var uLogMidtone = -1
    private var uLogHighlight = -1
    private var uLogParams = -1
    private var uHasActiveHdr = -1
    private var uHdrRgbe = -1
    private var uHdrMeta = -1
    private var uUseRgbCurves = -1
    private var uUseHslCurves = -1
    private var uHslExtras = -1
    private var uPwType = -1
    private var uPwGeom = -1
    private var uPwRotFeather = -1
    private var uPwGrade = -1
    private var uQualEnabled = -1
    private var uQualMattePreview = -1
    private var uQualHue = -1
    private var uQualSat = -1
    private var uQualLum = -1
    private var uQualGrade1 = -1
    private var uQualGrade2 = -1
    private var uNodeParams1 = -1
    private var uNodeOffset = -1
    private var uSpatial = -1
    private var uNodeFx = -1
    private var uNodeMask = -1
    private var uLutSize = -1
    private var uLutIntensity = -1
    private var uDeltaKeyEnabled = -1
    private var uDeltaKeyColor = -1
    private var uDeltaKeyParams = -1
    private var uDeltaKeyParams2 = -1
    private var uDeltaKeyBg = -1
    private var uMagicMaskParams = -1
    private var uMagicMaskParams2 = -1

    private var blitPosLoc = -1
    private var blitTexLoc = -1
    private var blitSamplerLoc = -1

    private val gpuState = IncrementalColorGpuState()
    private var frameCounter = 0L

    private val posBuffer: FloatBuffer = ByteBuffer.allocateDirect(8 * 4).order(ByteOrder.nativeOrder()).asFloatBuffer().apply {
        put(floatArrayOf(-1f, -1f, 1f, -1f, -1f, 1f, 1f, 1f))
        position(0)
    }
    private val texBufferTopDown: FloatBuffer = ByteBuffer.allocateDirect(8 * 4).order(ByteOrder.nativeOrder()).asFloatBuffer().apply {
        put(floatArrayOf(0f, 1f, 1f, 1f, 0f, 0f, 1f, 0f))
        position(0)
    }
    private val texBufferBottomUp: FloatBuffer = ByteBuffer.allocateDirect(8 * 4).order(ByteOrder.nativeOrder()).asFloatBuffer().apply {
        put(floatArrayOf(0f, 0f, 1f, 0f, 0f, 1f, 1f, 1f))
        position(0)
    }
    private val dynamicPosArray = FloatArray(8)
    private val dynamicPosBuffer: FloatBuffer = ByteBuffer.allocateDirect(8 * 4).order(ByteOrder.nativeOrder()).asFloatBuffer()

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        GLES20.glClearColor(0.04f, 0.04f, 0.05f, 1f)
        programId = compileProgram(
            RKeidtColorShaderSource.VERTEX_SHADER_BITMAP_QUAD,
            RKeidtColorShaderSource.FRAGMENT_SHADER
        )
        blitProgramId = compileProgram(
            RKeidtColorShaderSource.VERTEX_SHADER_BITMAP_QUAD,
            BLIT_FRAGMENT_SHADER
        )
        cacheLocations()

        sourceTexId = createTexture2D()
        curvesTexId = createTexture2D()
        lutTexId = createTexture2D()
        magicMaskTexId = createTexture2D()
        uploadedMagicMaskVersion = -1
        uploadedFrameId = ""
        uploadedBitmapRef = null

        uploadDummyTexture(sourceTexId)
        uploadDummyTexture(lutTexId)
        uploadDummyTexture(magicMaskTexId)
        val flags = gpuState.syncIncremental(ColorGradeState())
        if (flags.curvesDirty) uploadCurvesTexture()
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        surfaceWidth = width.coerceAtLeast(1)
        surfaceHeight = height.coerceAtLeast(1)
        GLES20.glViewport(0, 0, surfaceWidth, surfaceHeight)
    }

    override fun onDrawFrame(gl: GL10?) {
        if (programId == 0) return
        val claimedGen = coalescer.claimForRender()
        val p = paramsRef.get()
        val tStartNs = System.nanoTime()

        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0)
        GLES20.glViewport(0, 0, surfaceWidth, surfaceHeight)
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT)

        val bmp = p.bitmap
        if (bmp == null || bmp.isRecycled) {
            if (claimedGen > 0L) coalescer.markRendered(claimedGen)
            return
        }

        // Upload source frame texture ONLY when clip/playhead frame actually changed!
        if (p.frameId != uploadedFrameId || bmp !== uploadedBitmapRef) {
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, sourceTexId)
            GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, bmp, 0)
            sourceWidth = bmp.width.coerceAtLeast(1)
            sourceHeight = bmp.height.coerceAtLeast(1)
            uploadedFrameId = p.frameId
            uploadedBitmapRef = bmp
        }

        // Incremental dirty check (0 curve compiles & 0 texture uploads while dragging color wheels!)
        val flags = gpuState.syncIncremental(p.grade)
        if (flags.curvesDirty) uploadCurvesTexture()
        if (flags.lutDirty) {
            val lut3d = flags.lutToUpload
            if (lut3d != null) uploadLutTexture(lut3d) else uploadDummyTexture(lutTexId)
        }

        // Adaptive Preview Scaling (uses fast scaled offscreen FBO when scale < 0.98, full-res direct when 1.0)
        val adaptive = AdaptivePreviewScaler.resolve(
            qualityLabel = p.previewQuality,
            isActivelyGrading = p.isActivelyGrading,
            thermalLevel = p.thermalLevel
        )
        val targetW = (surfaceWidth * adaptive.renderScale).roundToInt().coerceIn(240, surfaceWidth)
        val targetH = (surfaceHeight * adaptive.renderScale).roundToInt().coerceIn(135, surfaceHeight)
        val useScaledFbo = adaptive.renderScale < 0.96f && blitProgramId != 0

        if (useScaledFbo) {
            ensureFbo(targetW, targetH)
            GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, fboId)
            GLES20.glViewport(0, 0, fboW, fboH)
            GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT)
            drawColorPass(p, flags, posBuffer, texBufferTopDown, fboW, fboH)

            // Blit scaled graded texture cleanly to screen respecting Fit Mode aspect ratio
            GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0)
            GLES20.glViewport(0, 0, surfaceWidth, surfaceHeight)
            updateAspectQuad(p.fitMode)
            drawBlitPass(fboTexId, dynamicPosBuffer, texBufferBottomUp)
        } else {
            updateAspectQuad(p.fitMode)
            drawColorPass(p, flags, dynamicPosBuffer, texBufferTopDown, surfaceWidth, surfaceHeight)
        }

        val cpuSubmitEndNs = System.nanoTime()
        frameCounter++
        // Sample real GPU finish time periodically (every 8th frame) to measure GPU cost without stalling 60fps!
        val gpuTimeMs = if (frameCounter % 8L == 0L) {
            GLES20.glFinish()
            (System.nanoTime() - tStartNs) / 1_000_000f
        } else {
            (cpuSubmitEndNs - tStartNs) / 1_000_000f
        }
        val cpuRenderMs = (cpuSubmitEndNs - tStartNs) / 1_000_000f
        val inputTs = coalescer.lastInputTimestampNs
        val latencyMs = if (inputTs > 0L) ((System.nanoTime() - inputTs) / 1_000_000f).coerceIn(0f, 250f) else cpuRenderMs

        if (claimedGen > 0L) coalescer.markRendered(claimedGen)

        ColorTelemetryCollector.recordFrame(
            renderTimeMs = cpuRenderMs,
            gpuTimeMs = gpuTimeMs,
            inputLatencyMs = latencyMs,
            supersededRequests = coalescer.supersededFrames,
            previewWidth = if (useScaledFbo) fboW else surfaceWidth,
            previewHeight = if (useScaledFbo) fboH else surfaceHeight,
            renderScale = adaptive.renderScale,
            isInteractive = adaptive.isInteractiveScaled,
            thermalLevel = adaptive.thermalLevel,
            backend = "OpenGL ES 2.0 (Cached Frame)",
            uploadedCurves = flags.curvesDirty,
            uploadedLut = flags.lutDirty
        )
    }

    private fun drawColorPass(
        p: RKeidtGpuPreviewController.RenderParams,
        flags: IncrementalColorGpuState.UpdateFlags,
        verts: FloatBuffer,
        texCoords: FloatBuffer,
        viewportW: Int,
        viewportH: Int
    ) {
        val grade = p.grade
        val pw = ColorProcessingEngine.resolvePowerWindow(grade, p.playheadMs)
        val pwType = runCatching { PowerWindowType.valueOf(pw.type) }.getOrDefault(PowerWindowType.NONE)
        val q = ColorProcessingEngine.resolveQualifier(grade)
        val nodeAgg = gpuState.nodeAgg

        val activeMatte = if (grade.magicMask.enabled) MagicMaskMatteStore.getMatte() else null
        if (activeMatte != null && activeMatte.version != uploadedMagicMaskVersion) {
            uploadMagicMaskTexture(activeMatte)
            uploadedMagicMaskVersion = activeMatte.version
        }

        GLES20.glUseProgram(programId)

        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, sourceTexId)
        GLES20.glUniform1i(uTexSampler, 0)

        GLES20.glActiveTexture(GLES20.GL_TEXTURE1)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, curvesTexId)
        GLES20.glUniform1i(uCurvesTex, 1)

        GLES20.glActiveTexture(GLES20.GL_TEXTURE2)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, lutTexId)
        GLES20.glUniform1i(uLutTex, 2)

        GLES20.glActiveTexture(GLES20.GL_TEXTURE3)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, magicMaskTexId)
        GLES20.glUniform1i(uMagicMaskTex, 3)

        val bypass = if (grade.bypassAll || p.compareMode == ColorCompareMode.BEFORE_AFTER) 1 else 0
        val splitMode = if (p.compareMode == ColorCompareMode.SPLIT_SCREEN && !grade.bypassAll) 1 else 0
        GLES20.glUniform1i(uBypass, bypass)
        GLES20.glUniform1i(uSplitMode, splitMode)
        GLES20.glUniform1f(uSplitPos, p.splitPos.coerceIn(0.05f, 0.95f))
        GLES20.glUniform1f(uFlipWindowY, 0f)
        GLES20.glUniform4f(
            uCropRect,
            p.cropLeft.coerceIn(0f, 0.9f),
            p.cropTop.coerceIn(0f, 0.9f),
            p.cropRight.coerceIn(p.cropLeft + 0.05f, 1f),
            p.cropBottom.coerceIn(p.cropTop + 0.05f, 1f)
        )
        GLES20.glUniform2f(uTexelSize, 1f / viewportW.coerceAtLeast(1), 1f / viewportH.coerceAtLeast(1))

        // Primary Wheels & Bars
        GLES20.glUniform3f(
            uGain,
            (1f + grade.gain.r * 0.85f + grade.gain.master * 0.7f + grade.balanceR * 0.4f).coerceIn(0.1f, 3.5f),
            (1f + grade.gain.g * 0.85f + grade.gain.master * 0.7f + grade.balanceG * 0.4f).coerceIn(0.1f, 3.5f),
            (1f + grade.gain.b * 0.85f + grade.gain.master * 0.7f + grade.balanceB * 0.4f).coerceIn(0.1f, 3.5f)
        )
        GLES20.glUniform3f(
            uLift,
            (grade.lift.r * 0.45f + grade.lift.master * 0.35f).coerceIn(-0.6f, 0.6f),
            (grade.lift.g * 0.45f + grade.lift.master * 0.35f).coerceIn(-0.6f, 0.6f),
            (grade.lift.b * 0.45f + grade.lift.master * 0.35f).coerceIn(-0.6f, 0.6f)
        )
        GLES20.glUniform3f(
            uOffset,
            grade.offset.r * 0.35f + grade.offset.master * 0.35f + grade.temperature * 0.14f + grade.tint * 0.05f,
            grade.offset.g * 0.35f + grade.offset.master * 0.35f - grade.tint * 0.10f,
            grade.offset.b * 0.35f + grade.offset.master * 0.35f - grade.temperature * 0.14f + grade.tint * 0.05f
        )
        GLES20.glUniform3f(
            uGamma,
            2.0.pow(-(grade.gamma.r * 0.85 + grade.gamma.master * 0.85).coerceIn(-2.0, 2.0)).toFloat(),
            2.0.pow(-(grade.gamma.g * 0.85 + grade.gamma.master * 0.85).coerceIn(-2.0, 2.0)).toFloat(),
            2.0.pow(-(grade.gamma.b * 0.85 + grade.gamma.master * 0.85).coerceIn(-2.0, 2.0)).toFloat()
        )
        GLES20.glUniform4f(
            uPrimaryParams,
            2.0.pow(grade.exposure.coerceIn(-3f, 3f).toDouble()).toFloat(),
            grade.contrast,
            grade.pivot.coerceIn(0.05f, 0.95f),
            grade.saturation
        )
        GLES20.glUniform4f(uToneBars, grade.shadows, grade.highlights, grade.blacks, grade.whites)

        // Log Wheels
        val ls = grade.logState
        GLES20.glUniform3f(
            uLogShadow,
            (grade.logShadow.r + ls.shadow.r + grade.logShadow.master + ls.shadow.master) * 0.38f,
            (grade.logShadow.g + ls.shadow.g + grade.logShadow.master + ls.shadow.master) * 0.38f,
            (grade.logShadow.b + ls.shadow.b + grade.logShadow.master + ls.shadow.master) * 0.38f
        )
        GLES20.glUniform3f(
            uLogMidtone,
            (grade.logMidtone.r + ls.midtone.r + grade.logMidtone.master + ls.midtone.master) * 0.38f,
            (grade.logMidtone.g + ls.midtone.g + grade.logMidtone.master + ls.midtone.master) * 0.38f,
            (grade.logMidtone.b + ls.midtone.b + grade.logMidtone.master + ls.midtone.master) * 0.38f
        )
        GLES20.glUniform3f(
            uLogHighlight,
            (grade.logHighlight.r + ls.highlight.r + grade.logHighlight.master + ls.highlight.master) * 0.38f,
            (grade.logHighlight.g + ls.highlight.g + grade.logHighlight.master + ls.highlight.master) * 0.38f,
            (grade.logHighlight.b + ls.highlight.b + grade.logHighlight.master + ls.highlight.master) * 0.38f
        )
        GLES20.glUniform4f(
            uLogParams,
            2.0.pow((ls.exposure * 0.8).toDouble()).toFloat(),
            ls.saturation,
            ls.shadowRange.coerceIn(0.10f, 0.48f),
            ls.highlightRange.coerceIn(0.52f, 0.92f)
        )

        // 6 HDR Zones
        val hasHdr = gpuState.fillHdrBuffers(grade)
        GLES20.glUniform1i(uHasActiveHdr, if (hasHdr) 1 else 0)
        if (hasHdr) {
            GLES20.glUniform4fv(uHdrRgbe, 6, gpuState.hdrRgbeBuf, 0)
            GLES20.glUniform4fv(uHdrMeta, 6, gpuState.hdrMetaBuf, 0)
        }

        // Curves
        GLES20.glUniform1i(uUseRgbCurves, if (gpuState.hasRgbCurves) 1 else 0)
        GLES20.glUniform1i(uUseHslCurves, if (gpuState.hasHslCurves) 1 else 0)
        GLES20.glUniform4f(uHslExtras, grade.hueShift, grade.hueSatBoost, grade.hueLumBoost * 0.35f, grade.satVsSat * 0.35f)

        // Power Window
        val pwTypeInt = when (pwType) {
            PowerWindowType.NONE -> 0
            PowerWindowType.CIRCLE -> 1
            PowerWindowType.RECTANGLE -> 2
            PowerWindowType.LINEAR -> 3
            PowerWindowType.POLYGON, PowerWindowType.CUSTOM_MASK -> 4
        }
        GLES20.glUniform1i(uPwType, pwTypeInt)
        if (pwTypeInt > 0) {
            val rad = Math.toRadians(-pw.rotationDeg.toDouble())
            GLES20.glUniform4f(uPwGeom, pw.centerX, pw.centerY, (pw.width * 0.5f).coerceAtLeast(0.03f), (pw.height * 0.5f).coerceAtLeast(0.03f))
            GLES20.glUniform4f(uPwRotFeather, cos(rad).toFloat(), sin(rad).toFloat(), pw.feather.coerceIn(0.005f, 0.85f), if (pw.invert) 1f else 0f)
            GLES20.glUniform4f(uPwGrade, 2.0.pow((pw.exposure * 0.85).toDouble()).toFloat(), pw.contrast, pw.saturation, pw.temperature * 0.14f)
        }

        // Secondary HSL Qualifier
        GLES20.glUniform1i(uQualEnabled, if (q.enabled) 1 else 0)
        GLES20.glUniform1i(uQualMattePreview, if (q.enabled && q.showMattePreview) 1 else 0)
        if (q.enabled) {
            val softBoost = q.edgeSoftness.coerceIn(0f, 1f) * 0.12f
            GLES20.glUniform4f(uQualHue, q.hueCenter, (q.hueWidth * 0.5f).coerceAtLeast(2f), (q.hueSoftness + softBoost * 60f).coerceAtLeast(2f), q.cleanBlack.coerceIn(0f, 0.85f))
            GLES20.glUniform4f(uQualSat, q.satMin, q.satMax, (q.satSoftness + softBoost).coerceAtLeast(0.01f), (1f - q.cleanWhite.coerceIn(0f, 0.85f)).coerceAtLeast(q.cleanBlack + 0.02f))
            GLES20.glUniform4f(uQualLum, q.lumMin, q.lumMax, (q.lumSoftness + softBoost).coerceAtLeast(0.01f), 0f)
            GLES20.glUniform4f(uQualGrade1, q.hueShift, q.satAdjust, q.lumAdjust * 0.45f, q.tempAdjust * 0.14f)
            GLES20.glUniform4f(uQualGrade2, 1f + q.gainR * 0.6f, 1f + q.gainG * 0.6f, 1f + q.gainB * 0.6f, q.tintAdjust * 0.10f)
        }

        // Nodes, Spatial & 3D LUT
        GLES20.glUniform4f(uNodeParams1, nodeAgg.expMul, nodeAgg.contrast, nodeAgg.saturation, nodeAgg.alphaGain)
        GLES20.glUniform4f(uNodeOffset, nodeAgg.offR, nodeAgg.offG, nodeAgg.offB, nodeAgg.midBoost)
        GLES20.glUniform4f(uSpatial, gpuState.effectiveBlur, gpuState.effectiveSharpen, nodeAgg.cstMode.toFloat(), nodeAgg.filmMode.toFloat())
        GLES20.glUniform4f(uNodeFx, nodeAgg.glowAmount, nodeAgg.noiseReduction, nodeAgg.maskType.toFloat(), if (nodeAgg.maskInvert) 1f else 0f)
        GLES20.glUniform4f(uNodeMask, nodeAgg.maskCenterX, nodeAgg.maskCenterY, nodeAgg.maskRadius, nodeAgg.maskFeather)
        GLES20.glUniform1f(uLutSize, gpuState.currentLutSize.toFloat())
        GLES20.glUniform1f(uLutIntensity, if (gpuState.currentLutSize >= 2) grade.lutIntensity.coerceIn(0f, 1f) else 0f)

        // Delta Keyer / Chroma Key
        val dk = grade.deltaKeyer
        GLES20.glUniform1i(uDeltaKeyEnabled, if (dk.enabled) 1 else 0)
        GLES20.glUniform4f(uDeltaKeyColor, dk.keyColorR, dk.keyColorG, dk.keyColorB, if (dk.mattePreview) 1f else 0f)
        GLES20.glUniform4f(uDeltaKeyParams, dk.threshold, dk.softness, dk.spillSuppression, dk.despill)
        GLES20.glUniform4f(uDeltaKeyParams2, dk.edgeRefinement, dk.cleanBlack, dk.cleanWhite, dk.foregroundGain)
        val bgModeF = when (dk.bgReplaceMode) {
            "Solid Color", "Solid" -> 1f
            "Transparent" -> 2f
            else -> 0f
        }
        val bgMul = dk.backgroundGain.coerceIn(0f, 2f)
        if (bgModeF > 0.5f && bgModeF < 1.5f) {
            GLES20.glUniform4f(
                uDeltaKeyBg,
                dk.bgColorR * bgMul,
                dk.bgColorG * bgMul,
                dk.bgColorB * bgMul,
                bgModeF
            )
        } else {
            GLES20.glUniform4f(uDeltaKeyBg, 0.04f * bgMul, 0.04f * bgMul, 0.05f * bgMul, bgModeF)
        }

        // Magic Mask / Subject Segmentation Matte
        val mm = grade.magicMask
        val mmOffset = resolveMagicMaskTrackedOffset(grade, p.playheadMs)
        GLES20.glUniform4f(
            uMagicMaskParams,
            if (mm.enabled) 1f else 0f,
            if (mm.showOverlay) 1f else 0f,
            if (mm.isolateSubject) 1f else 0f,
            mm.backgroundDim.coerceIn(0f, 1f)
        )
        GLES20.glUniform4f(
            uMagicMaskParams2,
            if (mm.invert) 1f else 0f,
            if (activeMatte != null) 1f else 0f,
            mmOffset.first,
            mmOffset.second
        )

        GLES20.glEnableVertexAttribArray(aPosLoc)
        GLES20.glVertexAttribPointer(aPosLoc, 2, GLES20.GL_FLOAT, false, 0, verts)
        GLES20.glEnableVertexAttribArray(aTexLoc)
        GLES20.glVertexAttribPointer(aTexLoc, 2, GLES20.GL_FLOAT, false, 0, texCoords)

        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)

        GLES20.glDisableVertexAttribArray(aPosLoc)
        GLES20.glDisableVertexAttribArray(aTexLoc)
    }

    private fun drawBlitPass(texId: Int, verts: FloatBuffer, texCoords: FloatBuffer) {
        GLES20.glUseProgram(blitProgramId)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, texId)
        GLES20.glUniform1i(blitSamplerLoc, 0)

        GLES20.glEnableVertexAttribArray(blitPosLoc)
        GLES20.glVertexAttribPointer(blitPosLoc, 2, GLES20.GL_FLOAT, false, 0, verts)
        GLES20.glEnableVertexAttribArray(blitTexLoc)
        GLES20.glVertexAttribPointer(blitTexLoc, 2, GLES20.GL_FLOAT, false, 0, texCoords)

        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)

        GLES20.glDisableVertexAttribArray(blitPosLoc)
        GLES20.glDisableVertexAttribArray(blitTexLoc)
    }

    private fun updateAspectQuad(fitMode: PreviewFitMode) {
        val srcAspect = sourceWidth.toFloat() / sourceHeight.coerceAtLeast(1)
        val viewAspect = surfaceWidth.toFloat() / surfaceHeight.coerceAtLeast(1)
        var sx = 1f
        var sy = 1f
        when (fitMode) {
            PreviewFitMode.FIT_WIDTH -> {
                sy = viewAspect / srcAspect
            }
            PreviewFitMode.FIT_HEIGHT -> {
                sx = srcAspect / viewAspect
            }
            PreviewFitMode.FIT_SCREEN, PreviewFitMode.ORIGINAL -> {
                if (srcAspect > viewAspect) {
                    sy = viewAspect / srcAspect
                } else {
                    sx = srcAspect / viewAspect
                }
            }
        }
        dynamicPosArray[0] = -sx; dynamicPosArray[1] = -sy
        dynamicPosArray[2] = sx; dynamicPosArray[3] = -sy
        dynamicPosArray[4] = -sx; dynamicPosArray[5] = sy
        dynamicPosArray[6] = sx; dynamicPosArray[7] = sy
        dynamicPosBuffer.clear()
        dynamicPosBuffer.put(dynamicPosArray)
        dynamicPosBuffer.position(0)
    }

    private fun ensureFbo(w: Int, h: Int) {
        if (fboId != 0 && fboW == w && fboH == h) return
        releaseFbo()
        val fbos = IntArray(1)
        GLES20.glGenFramebuffers(1, fbos, 0)
        fboId = fbos[0]
        fboTexId = createTexture2D()
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, fboTexId)
        GLES20.glTexImage2D(GLES20.GL_TEXTURE_2D, 0, GLES20.GL_RGBA, w, h, 0, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, null)
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, fboId)
        GLES20.glFramebufferTexture2D(GLES20.GL_FRAMEBUFFER, GLES20.GL_COLOR_ATTACHMENT0, GLES20.GL_TEXTURE_2D, fboTexId, 0)
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0)
        fboW = w
        fboH = h
    }

    private fun releaseFbo() {
        if (fboId != 0) {
            GLES20.glDeleteFramebuffers(1, intArrayOf(fboId), 0)
            fboId = 0
        }
        if (fboTexId != 0) {
            GLES20.glDeleteTextures(1, intArrayOf(fboTexId), 0)
            fboTexId = 0
        }
        fboW = 0
        fboH = 0
    }

    fun releaseGlResources() {
        releaseFbo()
        val tex = intArrayOf(sourceTexId, curvesTexId, lutTexId, magicMaskTexId).filter { it != 0 }.toIntArray()
        if (tex.isNotEmpty()) runCatching { GLES20.glDeleteTextures(tex.size, tex, 0) }
        sourceTexId = 0; curvesTexId = 0; lutTexId = 0; magicMaskTexId = 0
        uploadedMagicMaskVersion = -1
        if (programId != 0) runCatching { GLES20.glDeleteProgram(programId) }
        if (blitProgramId != 0) runCatching { GLES20.glDeleteProgram(blitProgramId) }
        programId = 0; blitProgramId = 0
        uploadedFrameId = ""
        uploadedBitmapRef = null
    }

    private fun cacheLocations() {
        aPosLoc = GLES20.glGetAttribLocation(programId, "aPosition")
        aTexLoc = GLES20.glGetAttribLocation(programId, "aTexCoord")
        uTexSampler = GLES20.glGetUniformLocation(programId, "uTexSampler")
        uCurvesTex = GLES20.glGetUniformLocation(programId, "uCurvesTex")
        uLutTex = GLES20.glGetUniformLocation(programId, "uLutTex")
        uMagicMaskTex = GLES20.glGetUniformLocation(programId, "uMagicMaskTex")
        uBypass = GLES20.glGetUniformLocation(programId, "uBypass")
        uSplitMode = GLES20.glGetUniformLocation(programId, "uSplitMode")
        uSplitPos = GLES20.glGetUniformLocation(programId, "uSplitPos")
        uTexelSize = GLES20.glGetUniformLocation(programId, "uTexelSize")
        uFlipWindowY = GLES20.glGetUniformLocation(programId, "uFlipWindowY")
        uCropRect = GLES20.glGetUniformLocation(programId, "uCropRect")
        uGain = GLES20.glGetUniformLocation(programId, "uGain")
        uLift = GLES20.glGetUniformLocation(programId, "uLift")
        uOffset = GLES20.glGetUniformLocation(programId, "uOffset")
        uGamma = GLES20.glGetUniformLocation(programId, "uGamma")
        uPrimaryParams = GLES20.glGetUniformLocation(programId, "uPrimaryParams")
        uToneBars = GLES20.glGetUniformLocation(programId, "uToneBars")
        uLogShadow = GLES20.glGetUniformLocation(programId, "uLogShadow")
        uLogMidtone = GLES20.glGetUniformLocation(programId, "uLogMidtone")
        uLogHighlight = GLES20.glGetUniformLocation(programId, "uLogHighlight")
        uLogParams = GLES20.glGetUniformLocation(programId, "uLogParams")
        uHasActiveHdr = GLES20.glGetUniformLocation(programId, "uHasActiveHdr")
        uHdrRgbe = GLES20.glGetUniformLocation(programId, "uHdrRgbe")
        uHdrMeta = GLES20.glGetUniformLocation(programId, "uHdrMeta")
        uUseRgbCurves = GLES20.glGetUniformLocation(programId, "uUseRgbCurves")
        uUseHslCurves = GLES20.glGetUniformLocation(programId, "uUseHslCurves")
        uHslExtras = GLES20.glGetUniformLocation(programId, "uHslExtras")
        uPwType = GLES20.glGetUniformLocation(programId, "uPwType")
        uPwGeom = GLES20.glGetUniformLocation(programId, "uPwGeom")
        uPwRotFeather = GLES20.glGetUniformLocation(programId, "uPwRotFeather")
        uPwGrade = GLES20.glGetUniformLocation(programId, "uPwGrade")
        uQualEnabled = GLES20.glGetUniformLocation(programId, "uQualEnabled")
        uQualMattePreview = GLES20.glGetUniformLocation(programId, "uQualMattePreview")
        uQualHue = GLES20.glGetUniformLocation(programId, "uQualHue")
        uQualSat = GLES20.glGetUniformLocation(programId, "uQualSat")
        uQualLum = GLES20.glGetUniformLocation(programId, "uQualLum")
        uQualGrade1 = GLES20.glGetUniformLocation(programId, "uQualGrade1")
        uQualGrade2 = GLES20.glGetUniformLocation(programId, "uQualGrade2")
        uNodeParams1 = GLES20.glGetUniformLocation(programId, "uNodeParams1")
        uNodeOffset = GLES20.glGetUniformLocation(programId, "uNodeOffset")
        uSpatial = GLES20.glGetUniformLocation(programId, "uSpatial")
        uNodeFx = GLES20.glGetUniformLocation(programId, "uNodeFx")
        uNodeMask = GLES20.glGetUniformLocation(programId, "uNodeMask")
        uLutSize = GLES20.glGetUniformLocation(programId, "uLutSize")
        uLutIntensity = GLES20.glGetUniformLocation(programId, "uLutIntensity")
        uDeltaKeyEnabled = GLES20.glGetUniformLocation(programId, "uDeltaKeyEnabled")
        uDeltaKeyColor = GLES20.glGetUniformLocation(programId, "uDeltaKeyColor")
        uDeltaKeyParams = GLES20.glGetUniformLocation(programId, "uDeltaKeyParams")
        uDeltaKeyParams2 = GLES20.glGetUniformLocation(programId, "uDeltaKeyParams2")
        uDeltaKeyBg = GLES20.glGetUniformLocation(programId, "uDeltaKeyBg")
        uMagicMaskParams = GLES20.glGetUniformLocation(programId, "uMagicMaskParams")
        uMagicMaskParams2 = GLES20.glGetUniformLocation(programId, "uMagicMaskParams2")

        if (blitProgramId != 0) {
            blitPosLoc = GLES20.glGetAttribLocation(blitProgramId, "aPosition")
            blitTexLoc = GLES20.glGetAttribLocation(blitProgramId, "aTexCoord")
            blitSamplerLoc = GLES20.glGetUniformLocation(blitProgramId, "uTexSampler")
        }
    }

    private fun createTexture2D(): Int {
        val ids = IntArray(1)
        GLES20.glGenTextures(1, ids, 0)
        val id = ids[0]
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, id)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
        return id
    }

    private fun uploadDummyTexture(texId: Int) {
        if (texId == 0) return
        val buf = ByteBuffer.allocateDirect(4).apply {
            put(byteArrayOf(0, 0, 0, 255.toByte()))
            position(0)
        }
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, texId)
        GLES20.glTexImage2D(GLES20.GL_TEXTURE_2D, 0, GLES20.GL_RGBA, 1, 1, 0, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, buf)
    }

    private fun uploadCurvesTexture() {
        if (curvesTexId == 0) return
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, curvesTexId)
        GLES20.glTexImage2D(
            GLES20.GL_TEXTURE_2D,
            0,
            GLES20.GL_RGBA,
            256,
            3,
            0,
            GLES20.GL_RGBA,
            GLES20.GL_UNSIGNED_BYTE,
            gpuState.curvesDirectBuffer
        )
    }

    private fun uploadLutTexture(lut: CubeLut3D) {
        if (lutTexId == 0) return
        val bytes = lut.toPacked2DRgbaBytes()
        val buf = ByteBuffer.allocateDirect(bytes.size).apply {
            put(bytes)
            position(0)
        }
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, lutTexId)
        GLES20.glTexImage2D(GLES20.GL_TEXTURE_2D, 0, GLES20.GL_RGBA, lut.size * lut.size, lut.size, 0, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, buf)
    }

    private fun uploadMagicMaskTexture(matte: MagicMaskMatte) {
        if (magicMaskTexId == 0) return
        val bytes = matte.packRgbaBytes()
        val buf = ByteBuffer.allocateDirect(bytes.size).apply {
            put(bytes)
            position(0)
        }
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, magicMaskTexId)
        GLES20.glTexImage2D(GLES20.GL_TEXTURE_2D, 0, GLES20.GL_RGBA, matte.width, matte.height, 0, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, buf)
    }

    private fun compileProgram(vSrc: String, fSrc: String): Int {
        val vs = compileShader(GLES20.GL_VERTEX_SHADER, vSrc)
        val fs = compileShader(GLES20.GL_FRAGMENT_SHADER, fSrc)
        if (vs == 0 || fs == 0) return 0
        val prog = GLES20.glCreateProgram()
        GLES20.glAttachShader(prog, vs)
        GLES20.glAttachShader(prog, fs)
        GLES20.glLinkProgram(prog)
        val status = IntArray(1)
        GLES20.glGetProgramiv(prog, GLES20.GL_LINK_STATUS, status, 0)
        GLES20.glDeleteShader(vs)
        GLES20.glDeleteShader(fs)
        if (status[0] == 0) {
            Log.e(TAG, "GL Program link error: ${GLES20.glGetProgramInfoLog(prog)}")
            GLES20.glDeleteProgram(prog)
            return 0
        }
        return prog
    }

    private fun compileShader(type: Int, src: String): Int {
        val id = GLES20.glCreateShader(type)
        GLES20.glShaderSource(id, src)
        GLES20.glCompileShader(id)
        val status = IntArray(1)
        GLES20.glGetShaderiv(id, GLES20.GL_COMPILE_STATUS, status, 0)
        if (status[0] == 0) {
            Log.e(TAG, "GL Shader compile error: ${GLES20.glGetShaderInfoLog(id)}")
            GLES20.glDeleteShader(id)
            return 0
        }
        return id
    }

    companion object {
        private const val TAG = "RKeidtGpuPreview"
        private const val BLIT_FRAGMENT_SHADER = """
            precision mediump float;
            varying vec2 vTexSamplingCoord;
            uniform sampler2D uTexSampler;
            void main() {
                gl_FragColor = texture2D(uTexSampler, vTexSamplingCoord);
            }
        """
    }
}
