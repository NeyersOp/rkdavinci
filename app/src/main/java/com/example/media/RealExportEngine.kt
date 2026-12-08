package com.example.media

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.media.MediaCodecList
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.util.Log
import androidx.annotation.OptIn
import androidx.core.content.FileProvider
import androidx.media3.common.Effect
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.BitmapOverlay
import androidx.media3.effect.MatrixTransformation
import androidx.media3.effect.OverlayEffect
import androidx.media3.effect.Presentation
import androidx.media3.effect.RgbMatrix
import androidx.media3.effect.TextureOverlay
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import com.example.model.BlendModeOption
import com.example.model.ExportQueueJob
import com.example.model.ExportQueueStatus
import com.example.model.ExportSettingsData
import com.example.model.PowerWindowType
import com.example.model.ProjectData
import com.example.model.TextAnimationPreset
import com.example.model.TrackType
import com.example.model.TransitionDirection
import com.google.common.collect.ImmutableList
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import kotlin.math.roundToInt

private const val TAG = "RealExportEngine"

sealed interface ExportState {
    data object Idle : ExportState
    data class Running(
        val progress: Float,
        val statusMessage: String,
        val etaSeconds: Long? = null,
        val activeJobId: String? = null
    ) : ExportState
    data class Completed(
        val outputFile: File,
        val shareUri: Uri,
        val galleryUri: Uri?,
        val fileSizeBytes: Long,
        val durationMs: Long
    ) : ExportState
    data class Failed(
        val errorMessage: String,
        val failedJobId: String? = null
    ) : ExportState
    data object Cancelled : ExportState
}

/**
 * Pure-JVM testable helper for ETA calculation and Export Queue/Recovery transitions.
 */
object ExportQueueEstimator {
    fun estimateRemainingSeconds(progress: Float, elapsedMs: Long): Long? {
        if (progress < 0.03f || progress >= 1f || elapsedMs < 400L) return null
        val totalEstimatedMs = elapsedMs / progress.toDouble()
        val remainingMs = (totalEstimatedMs - elapsedMs).coerceAtLeast(0.0)
        return (remainingMs / 1000.0).toLong().coerceIn(0L, 36_000L)
    }

    fun formatEta(etaSeconds: Long?): String {
        if (etaSeconds == null) return "Estimating..."
        if (etaSeconds < 60L) return "${etaSeconds}s left"
        val m = etaSeconds / 60L
        val s = etaSeconds % 60L
        return "${m}m ${s}s left"
    }

    fun markJobRetry(job: ExportQueueJob): ExportQueueJob = job.copy(
        status = ExportQueueStatus.QUEUED.name,
        progress = 0f,
        etaSeconds = null,
        errorMessage = ""
    )
}

class RealExportEngine(private val context: Context) {

    private val _exportState = MutableStateFlow<ExportState>(ExportState.Idle)
    val exportState: StateFlow<ExportState> = _exportState.asStateFlow()

    private val _renderQueue = MutableStateFlow<List<ExportQueueJob>>(emptyList())
    val renderQueue: StateFlow<List<ExportQueueJob>> = _renderQueue.asStateFlow()

    private val _exportHistory = MutableStateFlow<List<ExportQueueJob>>(emptyList())
    val exportHistory: StateFlow<List<ExportQueueJob>> = _exportHistory.asStateFlow()

    private val _isQueuePaused = MutableStateFlow(false)
    val isQueuePaused: StateFlow<Boolean> = _isQueuePaused.asStateFlow()

    private val queuedPayloads = ConcurrentHashMap<String, Pair<ProjectData, ExportSettingsData>>()
    private val mainHandler = Handler(Looper.getMainLooper())
    private val exportIoExecutor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "rkdavinci-export-io").apply { isDaemon = true }
    }
    private var activeTransformer: Transformer? = null
    private var progressRunnable: Runnable? = null
    private var activeJobId: String? = null
    private var activeStartWallMs: Long = 0L

    fun enqueueExport(project: ProjectData, settings: ExportSettingsData, startImmediately: Boolean = true): ExportQueueJob {
        val job = ExportQueueJob(
            id = "exp_" + UUID.randomUUID().toString().replace("-", "").take(10),
            projectName = project.name,
            settings = settings,
            status = ExportQueueStatus.QUEUED.name
        )
        queuedPayloads[job.id] = project to settings
        _renderQueue.value = _renderQueue.value + job
        if (startImmediately && !_isQueuePaused.value && _exportState.value !is ExportState.Running) {
            dispatchNextQueuedJob()
        }
        return job
    }

    fun pauseQueue() {
        _isQueuePaused.value = true
        _renderQueue.value = _renderQueue.value.map { job ->
            if (job.status == ExportQueueStatus.QUEUED.name) job.copy(status = ExportQueueStatus.PAUSED.name) else job
        }
    }

    fun resumeQueue() {
        _isQueuePaused.value = false
        _renderQueue.value = _renderQueue.value.map { job ->
            if (job.status == ExportQueueStatus.PAUSED.name) job.copy(status = ExportQueueStatus.QUEUED.name) else job
        }
        if (_exportState.value !is ExportState.Running) {
            dispatchNextQueuedJob()
        }
    }

    fun retryFailedJob(jobId: String): Boolean {
        val payload = queuedPayloads[jobId] ?: return false
        val existing = _renderQueue.value.firstOrNull { it.id == jobId }
            ?: _exportHistory.value.firstOrNull { it.id == jobId }
            ?: return false
        val retried = ExportQueueEstimator.markJobRetry(existing)
        _renderQueue.value = _renderQueue.value.filterNot { it.id == jobId } + retried
        _isQueuePaused.value = false
        if (_exportState.value !is ExportState.Running) {
            runJobInternal(retried.id, payload.first, payload.second)
        }
        return true
    }

    fun removeQueueJob(jobId: String) {
        if (activeJobId == jobId) {
            cancelExport()
        }
        _renderQueue.value = _renderQueue.value.filterNot { it.id == jobId }
    }

    fun clearExportHistory() {
        _exportHistory.value = emptyList()
    }

    private fun dispatchNextQueuedJob() {
        if (_isQueuePaused.value) return
        val next = _renderQueue.value.firstOrNull { it.status == ExportQueueStatus.QUEUED.name } ?: return
        val payload = queuedPayloads[next.id] ?: return
        runJobInternal(next.id, payload.first, payload.second)
    }

    private fun updateQueueJob(jobId: String?, transform: (ExportQueueJob) -> ExportQueueJob) {
        if (jobId == null) return
        _renderQueue.value = _renderQueue.value.map { if (it.id == jobId) transform(it) else it }
    }

    private fun archiveJobToHistory(job: ExportQueueJob) {
        _exportHistory.value = listOf(job) + _exportHistory.value.filterNot { it.id == job.id }.take(29)
    }

    fun isHevcHardwareSupported(): Boolean {
        return try {
            val list = MediaCodecList(MediaCodecList.REGULAR_CODECS)
            list.codecInfos.any { info ->
                info.isEncoder && info.supportedTypes.any { it.equals(MimeTypes.VIDEO_H265, ignoreCase = true) }
            }
        } catch (_: Exception) {
            false
        }
    }

    @OptIn(UnstableApi::class)
    fun startExport(project: ProjectData, settings: ExportSettingsData) {
        val job = ExportQueueJob(
            id = "exp_" + UUID.randomUUID().toString().replace("-", "").take(10),
            projectName = project.name,
            settings = settings,
            status = ExportQueueStatus.RUNNING.name
        )
        queuedPayloads[job.id] = project to settings
        _renderQueue.value = _renderQueue.value + job
        runJobInternal(job.id, project, settings)
    }

    @OptIn(UnstableApi::class)
    private fun runJobInternal(jobId: String, project: ProjectData, settings: ExportSettingsData) {
        activeJobId = jobId
        activeStartWallMs = System.currentTimeMillis()
        updateQueueJob(jobId) { it.copy(status = ExportQueueStatus.RUNNING.name, progress = 0.02f, errorMessage = "") }

        val exportPlan = MultitrackTimelineEngine.buildExportPlan(project) { path ->
            path.isNotBlank() && File(path).exists()
        }
        val anyAudioSolo = project.tracks.any { it.type == TrackType.AUDIO.name && it.solo }
        val trackMap = project.tracks.associateBy { it.id }
        val mutedTrackIds = project.tracks.filter { t ->
            t.muted || (anyAudioSolo && t.type == TrackType.AUDIO.name && !t.solo)
        }.map { it.id }.toSet()

        val videoClips = exportPlan.baseVideoClips

        if (videoClips.isEmpty()) {
            val err = "No video or image clips found on visible timeline tracks. Import or generate a clip first."
            updateQueueJob(jobId) { it.copy(status = ExportQueueStatus.FAILED.name, errorMessage = err) }
            _renderQueue.value.firstOrNull { it.id == jobId }?.let { archiveJobToHistory(it) }
            _exportState.value = ExportState.Failed(err, failedJobId = jobId)
            return
        }

        val overlayLayers = exportPlan.overlayClips
        val textAndSubtitleLayers = exportPlan.textAndSubtitleClips
        val effectLayerClips = exportPlan.adjustmentClips
        val audioTrackPlans = exportPlan.audioTracks

        val targetHeight = when (settings.resolution) {
            "480P" -> 480
            "720P" -> 720
            "1440P" -> 1440
            "4K" -> 2160
            else -> 1080
        }

        val exportDir = File(context.filesDir, "exports").apply { mkdirs() }
        val safeName = settings.fileName.trim()
            .replace(Regex("[^a-zA-Z0-9_\\-]"), "_")
            .ifBlank { "RK_DaVinci_Export" }
            .take(50)
        val ext = if (settings.format.equals("MOV", ignoreCase = true)) "mov" else "mp4"
        val outFile = File(exportDir, "${safeName}_${System.currentTimeMillis()}.$ext")

        val videoMime = if (settings.codec == "H.265" && isHevcHardwareSupported()) {
            MimeTypes.VIDEO_H265
        } else {
            MimeTypes.VIDEO_H264
        }

        // Pre-compute Magic Mask matte and cached silent audio gap file on background I/O thread
        exportIoExecutor.execute {
            val silenceWavFile = if (audioTrackPlans.any { tp -> tp.items.any { it.leadingGapMs > 20L } }) {
                ensureSilentGapWavFile()
            } else null

            val maskClip = videoClips.firstOrNull { clip ->
                val grade = clip.clipColorGrade ?: project.colorGrade
                grade.magicMask.enabled
            }
            if (maskClip != null && MagicMaskMatteStore.getMatte() == null) {
                val maskGrade = maskClip.clipColorGrade ?: project.colorGrade
                val retriever = MediaMetadataRetriever()
                try {
                    retriever.setDataSource(maskClip.mediaPath)
                    val bmp = retriever.getFrameAtTime(maskClip.sourceTrimStartMs * 1000L)
                    if (bmp != null) {
                        val matte = InteractiveSegmentationEngine.segmentBitmap(bmp, maskGrade.magicMask)
                        MagicMaskMatteStore.update(matte)
                        bmp.recycle()
                    }
                } catch (e: Exception) {
                    Log.w(TAG, "MagicMask export pre-segmentation skipped: ${e.message}")
                } finally {
                    runCatching { retriever.release() }
                }
            }

            mainHandler.post {
                try {
                    cancelInternal()
                    _exportState.value = ExportState.Running(
                        progress = 0.02f,
                        statusMessage = "Building Multitrack GPU + Fairlight DSP + Media3 Transformer pipeline...",
                        etaSeconds = null,
                        activeJobId = jobId
                    )

                    val editedVideoItems = videoClips.map { clip ->
                        val mediaItemBuilder = MediaItem.Builder()
                            .setUri(Uri.fromFile(File(clip.mediaPath)))

                        if (!clip.isImage) {
                            val trimEnd = (clip.sourceTrimStartMs + clip.durationMs)
                                .coerceAtMost(clip.sourceDurationMs.coerceAtLeast(clip.sourceTrimStartMs + 200L))
                            mediaItemBuilder.setClippingConfiguration(
                                MediaItem.ClippingConfiguration.Builder()
                                    .setStartPositionMs(clip.sourceTrimStartMs.coerceAtLeast(0L))
                                    .setEndPositionMs(trimEnd)
                                    .build()
                            )
                        }

                        val overlappingEffectLayer = effectLayerClips.firstOrNull { ef ->
                            ef.startMs < clip.endMs && ef.endMs > clip.startMs
                        }
                        val activeEffects = ColorAndScopeEngine.resolveActiveEffects(clip, overlappingEffectLayer)
                        val transitionDef = TransitionsRegistry.resolveForClip(clip.transitionId, clip.transitionIn)
                        val transitionDir = runCatching { TransitionDirection.valueOf(clip.transitionDirection) }
                            .getOrDefault(TransitionDirection.LEFT)
                        val clipGrade = clip.clipColorGrade ?: project.colorGrade

                        val videoEffects = mutableListOf<Effect>()
                        videoEffects.add(Presentation.createForHeight(targetHeight))

                        // 1. Unified GPU OpenGL Color Grading Shader (Primary/Log/6-HDR/9-Curves/HSL Qualifier/Power Windows/Color Nodes/3D .cube LUT/Crop/Delta Keyer/Magic Mask)
                        val hasCrop = clip.cropLeft > 0.001f || clip.cropTop > 0.001f || clip.cropRight < 0.999f || clip.cropBottom < 0.999f
                        if (!clipGrade.bypassAll || hasCrop || clipGrade.deltaKeyer.enabled || clipGrade.magicMask.enabled) {
                        val cropBounds = floatArrayOf(clip.cropLeft, clip.cropTop, clip.cropRight, clip.cropBottom)
                        videoEffects.add(
                            RKeidtColorGlEffect(
                                gradeProvider = { clipGrade },
                                compareModeProvider = { com.example.model.ColorCompareMode.OFF },
                                splitPosProvider = { 0.5f },
                                usePresentationTimeForKeyframes = true,
                                cropRectProvider = { cropBounds },
                                isExportMode = true
                            )
                        )
                    }

                    // 2. Per-Frame GPU RgbMatrix: Stacked Effects + Fusion Color + Animated Transitions + Keyframe Exposure
                    videoEffects.add(
                        RgbMatrix { presentationTimeUs, _ ->
                            val relMs = (presentationTimeUs / 1000L).coerceAtLeast(0L)
                            val timelineMs = clip.startMs + relMs
                            val fusion = ColorAndScopeEngine.evaluateFusionGraph(project.fusionGraph, timelineMs)
                            val kf = ColorAndScopeEngine.interpolateKeyframes(clip, timelineMs)

                            val transProgress = if (transitionDef != null && clip.transitionDurationMs > 0L) {
                                (relMs.toFloat() / clip.transitionDurationMs).coerceIn(0f, 1f)
                            } else 1f
                            val transFrame = TransitionsRegistry.evaluateFrame(
                                definition = transitionDef,
                                progress = transProgress,
                                direction = transitionDir,
                                intensity = clip.transitionIntensity
                            )

                            ColorAndScopeEngine.buildGl4x4Matrix(
                                grade = com.example.model.ColorGradeState(),
                                fusion = fusion,
                                activeEffects = activeEffects,
                                extraExposureOffset = kf.exposureOffset,
                                fadeAlpha = (kf.opacity * fusion.opacity * transFrame.alpha).coerceIn(0.05f, 1f),
                                dipBlackAlpha = transFrame.dipBlackAlpha,
                                flashWhiteAlpha = transFrame.flashWhiteAlpha,
                                warmLeakAlpha = transFrame.warmLeakAlpha
                            )
                        }
                    )

                    // 2. Per-Frame GPU MatrixTransformation: Keyframe Animation (Pos/Scale/Rot) + Transitions + Fusion Transform + Flip!
                    videoEffects.add(
                        MatrixTransformation { presentationTimeUs ->
                            val relMs = (presentationTimeUs / 1000L).coerceAtLeast(0L)
                            val timelineMs = clip.startMs + relMs
                            val fusion = ColorAndScopeEngine.evaluateFusionGraph(project.fusionGraph, timelineMs)
                            val kf = ColorAndScopeEngine.interpolateKeyframes(clip, timelineMs)

                            val transProgress = if (transitionDef != null && clip.transitionDurationMs > 0L) {
                                (relMs.toFloat() / clip.transitionDurationMs).coerceIn(0f, 1f)
                            } else 1f
                            val transFrame = TransitionsRegistry.evaluateFrame(
                                definition = transitionDef,
                                progress = transProgress,
                                direction = transitionDir,
                                intensity = clip.transitionIntensity
                            )

                            var shakeTx = 0f
                            var shakeTy = 0f
                            var shakeRot = 0f
                            var shakeZoom = 1f
                            val tSec = relMs / 1000.0
                            for (fx in activeEffects) {
                                if (!fx.enabled) continue
                                val k = EffectsRegistry.findById(fx.effectId)?.kernel
                                if (k == EffectRenderKernel.CAMERA_SHAKE || k == EffectRenderKernel.HANDHELD_SHAKE || k == EffectRenderKernel.IMPACT_SHAKE) {
                                    val freq = when (k) {
                                        EffectRenderKernel.HANDHELD_SHAKE -> 4.5
                                        EffectRenderKernel.IMPACT_SHAKE -> 22.0
                                        else -> 13.0
                                    } * (0.6 + fx.param2)
                                    val amp = fx.intensity * (if (k == EffectRenderKernel.HANDHELD_SHAKE) 0.035f else 0.09f) * (0.5f + fx.param1)
                                    shakeTx += (kotlin.math.sin(tSec * freq) * amp).toFloat()
                                    shakeTy += (kotlin.math.cos(tSec * freq * 1.31) * amp).toFloat()
                                    shakeRot += (kotlin.math.sin(tSec * freq * 0.85) * amp * 28f).toFloat()
                                    shakeZoom = kotlin.math.max(shakeZoom, 1f + amp * 1.4f)
                                }
                            }

                            val sx = (kf.scale * kf.scaleX * fusion.scale * fusion.scaleX * transFrame.scaleX * shakeZoom)
                                .coerceIn(0.15f, 4f) * if (clip.flipH) -1f else 1f
                            val sy = (kf.scale * kf.scaleY * fusion.scale * fusion.scaleY * transFrame.scaleY * shakeZoom)
                                .coerceIn(0.15f, 4f) * if (clip.flipV) -1f else 1f
                            val rot = -(kf.rotationDeg + fusion.rotationDeg + transFrame.rotationDeg + shakeRot)
                            val tx = (kf.posX * 0.4f + fusion.offsetX / 360f + transFrame.translateXFrac * 1.4f + transFrame.glitchShiftPx / 400f + shakeTx)
                                .coerceIn(-2f, 2f)
                            val ty = -(kf.posY * 0.4f + fusion.offsetY / 360f + transFrame.translateYFrac * 1.4f + shakeTy)
                                .coerceIn(-2f, 2f)

                            Matrix().apply {
                                postScale(sx, sy)
                                if (rot != 0f) postRotate(rot)
                                if (tx != 0f || ty != 0f) postTranslate(tx, ty)
                            }
                        }
                    )

                    // 3. Multi-Layer Visual Compositing (Secondary Video, PiP, Image/Sticker Overlays, Timed Text & Subtitles, Fusion Text+, Vignette)
                    val overlays = mutableListOf<TextureOverlay>()
                    val staticFusion = ColorAndScopeEngine.evaluateFusionGraph(project.fusionGraph, clip.startMs)
                    val hasVignette = activeEffects.any {
                        val k = EffectsRegistry.findById(it.effectId)?.kernel
                        k == EffectRenderKernel.VIGNETTE || k == EffectRenderKernel.ANAMORPHIC_LOOK
                    }
                    if (hasVignette || staticFusion.maskVignette > 0.05f) {
                        val matteBmp = renderFramingAndVignetteBitmap(
                            anamorphic = activeEffects.any { EffectsRegistry.findById(it.effectId)?.kernel == EffectRenderKernel.ANAMORPHIC_LOOK },
                            vignetteStrength = maxOf(
                                staticFusion.maskVignette,
                                if (hasVignette) 0.65f else 0f
                            )
                        )
                        overlays.add(BitmapOverlay.createStaticBitmapOverlay(matteBmp))
                    }

                    val overlappingOverlays = overlayLayers.filter { ov ->
                        ov.clip.startMs < clip.endMs && ov.clip.endMs > clip.startMs
                    }
                    val overlappingTexts = textAndSubtitleLayers.filter { tc ->
                        tc.clip.startMs < clip.endMs && tc.clip.endMs > clip.startMs
                    }
                    if (overlappingOverlays.isNotEmpty() || overlappingTexts.isNotEmpty() || !staticFusion.overlayText.isNullOrBlank()) {
                        val compH = targetHeight.coerceIn(480, 720)
                        val compW = when (project.aspectRatio) {
                            "9:16" -> (compH * 9 / 16).coerceAtLeast(320)
                            "1:1" -> compH
                            "4:5" -> (compH * 4 / 5).coerceAtLeast(360)
                            else -> (compH * 16 / 9).coerceAtLeast(640)
                        }
                        overlays.add(
                            MultitrackCanvasBitmapOverlay(
                                baseClipStartMs = clip.startMs,
                                canvasWidth = compW,
                                canvasHeight = compH,
                                overlayLayers = overlappingOverlays,
                                textLayers = overlappingTexts,
                                fusionOverlayText = staticFusion.overlayText,
                                fusionOverlayTextColorArgb = staticFusion.overlayTextColorArgb
                            )
                        )
                    }

                    if (overlays.isNotEmpty()) {
                        videoEffects.add(OverlayEffect(ImmutableList.copyOf(overlays)))
                    }

                    val vTrack = trackMap[clip.trackId]
                    val videoAudioProcessors: List<AudioProcessor> = if (!clip.isImage && clip.trackId !in mutedTrackIds && clip.audio.volume > 0.01f) {
                        listOf(
                            FairlightMedia3AudioProcessor(
                                settingsProvider = { clip.audio },
                                masterProvider = { project.masterAudioBus },
                                trackVolumeProvider = { vTrack?.volume ?: 1f },
                                trackGainDbProvider = { vTrack?.gainDb ?: 0f },
                                trackPanProvider = { vTrack?.pan ?: 0f },
                                clipDurationMsProvider = { clip.durationMs },
                                publishLiveMeters = false
                            )
                        )
                    } else emptyList()

                    val itemBuilder = EditedMediaItem.Builder(mediaItemBuilder.build())
                        .setEffects(Effects(videoAudioProcessors, videoEffects))

                    if (clip.isImage) {
                        itemBuilder.setDurationUs(clip.durationMs * 1000L)
                        itemBuilder.setFrameRate(settings.frameRate.coerceIn(24, 60))
                    }
                    if (clip.trackId in mutedTrackIds || clip.audio.volume <= 0.01f || project.masterAudioBus.masterMuted) {
                        itemBuilder.setRemoveAudio(true)
                    }
                    itemBuilder.build()
                }

                val sequences = mutableListOf<EditedMediaItemSequence>()
                sequences.add(EditedMediaItemSequence.Builder(editedVideoItems).build())

                // Synchronized Independent Multi-Track Audio Export (one EditedMediaItemSequence per audible audio track!)
                if (audioTrackPlans.isNotEmpty() && !project.masterAudioBus.masterMuted) {
                    val hasDialogueTrack = project.tracks.any {
                        it.busRoute.equals("Dialogue", ignoreCase = true) && !it.muted
                    }
                    audioTrackPlans.forEach { trackPlan ->
                        val aTrack = trackPlan.track
                        val trackEditedItems = mutableListOf<EditedMediaItem>()
                        trackPlan.items.forEach { entry ->
                            // Insert exact silence gap so audio clips stay locked to their true timeline startMs!
                            if (entry.leadingGapMs > 20L && silenceWavFile != null && silenceWavFile.exists()) {
                                var remainingGap = entry.leadingGapMs
                                while (remainingGap > 20L) {
                                    val chunkMs = remainingGap.coerceAtMost(10_000L)
                                    val gapItem = MediaItem.Builder()
                                        .setUri(Uri.fromFile(silenceWavFile))
                                        .setClippingConfiguration(
                                            MediaItem.ClippingConfiguration.Builder()
                                                .setStartPositionMs(0L)
                                                .setEndPositionMs(chunkMs)
                                                .build()
                                        )
                                        .build()
                                    trackEditedItems.add(
                                        EditedMediaItem.Builder(gapItem)
                                            .setRemoveVideo(true)
                                            .build()
                                    )
                                    remainingGap -= chunkMs
                                }
                            }
                            val clip = entry.clip
                            val mediaItem = MediaItem.Builder()
                                .setUri(Uri.fromFile(File(clip.mediaPath)))
                                .setClippingConfiguration(
                                    MediaItem.ClippingConfiguration.Builder()
                                        .setStartPositionMs(clip.sourceTrimStartMs.coerceAtLeast(0L))
                                        .setEndPositionMs(
                                            (clip.sourceTrimStartMs + clip.durationMs)
                                                .coerceAtMost(clip.sourceDurationMs.coerceAtLeast(500L))
                                        )
                                        .build()
                                )
                                .build()
                            val audioProc = FairlightMedia3AudioProcessor(
                                settingsProvider = { clip.audio },
                                masterProvider = { project.masterAudioBus },
                                trackVolumeProvider = { aTrack?.volume ?: 1f },
                                trackGainDbProvider = { aTrack?.gainDb ?: 0f },
                                trackPanProvider = { aTrack?.pan ?: 0f },
                                clipDurationMsProvider = { clip.durationMs },
                                isDuckedProvider = { hasDialogueTrack && clip.audio.duckingEnabled },
                                publishLiveMeters = false
                            )
                            trackEditedItems.add(
                                EditedMediaItem.Builder(mediaItem)
                                    .setRemoveVideo(true)
                                    .setEffects(Effects(listOf<AudioProcessor>(audioProc), emptyList()))
                                    .build()
                            )
                        }
                        if (trackEditedItems.isNotEmpty()) {
                            sequences.add(EditedMediaItemSequence.Builder(trackEditedItems).build())
                        }
                    }
                }

                val composition = Composition.Builder(sequences).build()

                val transformer = Transformer.Builder(context)
                    .setVideoMimeType(videoMime)
                    .setAudioMimeType(MimeTypes.AUDIO_AAC)
                    .addListener(object : Transformer.Listener {
                        override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                            stopProgressPolling()
                            activeTransformer = null
                            _exportState.value = ExportState.Running(
                                progress = 0.99f,
                                statusMessage = "Saving rendered master to device gallery...",
                                etaSeconds = 0L,
                                activeJobId = jobId
                            )
                            val resolvedDurationMs = exportResult.durationMs.takeIf { it > 0 } ?: project.totalDurationMs
                            exportIoExecutor.execute {
                                val galleryUri = copyExportToGallery(outFile, settings.format, settings.exportFolder)
                                val shareUri = FileProvider.getUriForFile(
                                    context,
                                    "${context.packageName}.fileprovider",
                                    outFile
                                )
                                val finalSize = outFile.length()
                                mainHandler.post {
                                    val doneJob = _renderQueue.value.firstOrNull { it.id == jobId }?.copy(
                                        status = ExportQueueStatus.COMPLETED.name,
                                        progress = 1f,
                                        etaSeconds = 0L,
                                        outputPath = outFile.absolutePath,
                                        fileSizeBytes = finalSize,
                                        completedAtMs = System.currentTimeMillis()
                                    )
                                    if (doneJob != null) {
                                        updateQueueJob(jobId) { doneJob }
                                        archiveJobToHistory(doneJob)
                                    }
                                    activeJobId = null
                                    _exportState.value = ExportState.Completed(
                                        outputFile = outFile,
                                        shareUri = shareUri,
                                        galleryUri = galleryUri,
                                        fileSizeBytes = finalSize,
                                        durationMs = resolvedDurationMs
                                    )
                                    mainHandler.postDelayed({ dispatchNextQueuedJob() }, 250L)
                                }
                            }
                        }

                        override fun onError(
                            composition: Composition,
                            exportResult: ExportResult,
                            exportException: ExportException
                        ) {
                            stopProgressPolling()
                            activeTransformer = null
                            Log.e(TAG, "Media3 Transformer export failed", exportException)
                            val msg = exportException.localizedMessage
                                ?: "Export failed (code ${exportException.errorCode})."
                            val failedJob = _renderQueue.value.firstOrNull { it.id == jobId }?.copy(
                                status = ExportQueueStatus.FAILED.name,
                                errorMessage = msg,
                                completedAtMs = System.currentTimeMillis()
                            )
                            if (failedJob != null) {
                                updateQueueJob(jobId) { failedJob }
                                archiveJobToHistory(failedJob)
                            }
                            activeJobId = null
                            _exportState.value = ExportState.Failed(msg, failedJobId = jobId)
                        }
                    })
                    .build()

                    activeTransformer = transformer
                    transformer.start(composition, outFile.absolutePath)
                    startProgressPolling(transformer, jobId)
                } catch (e: Exception) {
                    Log.e(TAG, "Failed to start Media3 Transformer", e)
                    val msg = e.localizedMessage ?: "Unable to start export."
                    updateQueueJob(jobId) { it.copy(status = ExportQueueStatus.FAILED.name, errorMessage = msg) }
                    activeJobId = null
                    _exportState.value = ExportState.Failed(msg, failedJobId = jobId)
                }
            }
        }
    }

    @OptIn(UnstableApi::class)
    private fun startProgressPolling(transformer: Transformer, jobId: String) {
        val progressHolder = ProgressHolder()
        val poll = object : Runnable {
            override fun run() {
                val state = transformer.getProgress(progressHolder)
                val elapsedMs = System.currentTimeMillis() - activeStartWallMs
                if (state == Transformer.PROGRESS_STATE_AVAILABLE) {
                    val p = (progressHolder.progress / 100f).coerceIn(0f, 0.99f)
                    val eta = ExportQueueEstimator.estimateRemainingSeconds(p, elapsedMs)
                    updateQueueJob(jobId) { it.copy(progress = p, etaSeconds = eta) }
                    _exportState.value = ExportState.Running(
                        progress = p,
                        statusMessage = "GPU + Fairlight DSP render (${(p * 100).toInt()}%) • ${ExportQueueEstimator.formatEta(eta)}",
                        etaSeconds = eta,
                        activeJobId = jobId
                    )
                } else if (state == Transformer.PROGRESS_STATE_WAITING_FOR_AVAILABILITY) {
                    _exportState.value = ExportState.Running(
                        progress = 0.08f,
                        statusMessage = "Preparing MediaCodec hardware encoder...",
                        etaSeconds = null,
                        activeJobId = jobId
                    )
                }
                if (activeTransformer === transformer) {
                    mainHandler.postDelayed(this, 180L)
                }
            }
        }
        progressRunnable = poll
        mainHandler.postDelayed(poll, 150L)
    }

    private fun stopProgressPolling() {
        progressRunnable?.let { mainHandler.removeCallbacks(it) }
        progressRunnable = null
    }

    @OptIn(UnstableApi::class)
    fun cancelExport() {
        mainHandler.post {
            val id = activeJobId
            cancelInternal()
            updateQueueJob(id) { it.copy(status = ExportQueueStatus.CANCELLED.name) }
            activeJobId = null
            _exportState.value = ExportState.Cancelled
        }
    }

    fun resetExportState() {
        _exportState.value = ExportState.Idle
    }

    @OptIn(UnstableApi::class)
    private fun cancelInternal() {
        stopProgressPolling()
        activeTransformer?.cancel()
        activeTransformer = null
    }

    private fun renderFramingAndVignetteBitmap(anamorphic: Boolean, vignetteStrength: Float): Bitmap {
        val w = 960
        val h = 540
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        if (vignetteStrength > 0.05f) {
            val alpha = (vignetteStrength.coerceIn(0f, 1f) * 190f).toInt()
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = RadialGradient(
                    w / 2f,
                    h / 2f,
                    w * 0.65f,
                    intArrayOf(Color.TRANSPARENT, Color.argb(alpha, 0, 0, 0)),
                    floatArrayOf(0.45f, 1f),
                    Shader.TileMode.CLAMP
                )
            }
            canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), paint)
        }
        if (anamorphic) {
            val barH = h * 0.11f
            val barPaint = Paint().apply { color = Color.BLACK }
            canvas.drawRect(0f, 0f, w.toFloat(), barH, barPaint)
            canvas.drawRect(0f, h - barH, w.toFloat(), h.toFloat(), barPaint)
        }
        return bmp
    }

    private fun renderTextOverlayBitmap(text: String, colorArgb: Long): Bitmap {
        val bmp = Bitmap.createBitmap(960, 180, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(135, 8, 8, 8)
        }
        canvas.drawRoundRect(60f, 30f, 900f, 150f, 24f, 24f, bgPaint)

        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = colorArgb.toInt()
            textSize = 54f
            textAlign = Paint.Align.CENTER
            isFakeBoldText = true
            setShadowLayer(8f, 0f, 3f, Color.BLACK)
        }
        canvas.drawText(text.take(48), 480f, 110f, paint)
        return bmp
    }

    private fun copyExportToGallery(file: File, format: String, folderPath: String = "Movies/RKDaVinci"): Uri? {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val safeRelPath = folderPath.trim().ifBlank { "${Environment.DIRECTORY_MOVIES}/RKDaVinci" }
                val values = ContentValues().apply {
                    put(MediaStore.Video.Media.DISPLAY_NAME, file.name)
                    put(
                        MediaStore.Video.Media.MIME_TYPE,
                        if (format.equals("MOV", ignoreCase = true)) "video/quicktime" else "video/mp4"
                    )
                    put(MediaStore.Video.Media.RELATIVE_PATH, safeRelPath)
                    put(MediaStore.Video.Media.IS_PENDING, 1)
                }
                val uri = context.contentResolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
                if (uri != null) {
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        FileInputStream(file).use { input -> input.copyTo(out) }
                    }
                    values.clear()
                    values.put(MediaStore.Video.Media.IS_PENDING, 0)
                    context.contentResolver.update(uri, values, null, null)
                }
                uri
            } else {
                null
            }
        } catch (e: Exception) {
            Log.w(TAG, "Gallery copy skipped: ${e.message}")
            null
        }
    }

    /**
     * Generates/caches a 10-second 48kHz stereo 16-bit PCM silent WAV file in cacheDir so multi-track
     * audio sequences can align clips accurately to their exact timeline `startMs` offsets.
     */
    private fun ensureSilentGapWavFile(): File? {
        return try {
            val file = File(context.cacheDir, "rk_export_silence_10s.wav")
            if (file.exists() && file.length() > 1000L) return file
            val sampleRate = 48_000
            val channels = 2
            val bitsPerSample = 16
            val durationSec = 10
            val byteRate = sampleRate * channels * (bitsPerSample / 8)
            val dataSize = byteRate * durationSec
            val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN).apply {
                put("RIFF".toByteArray())
                putInt(36 + dataSize)
                put("WAVE".toByteArray())
                put("fmt ".toByteArray())
                putInt(16)
                putShort(1) // PCM
                putShort(channels.toShort())
                putInt(sampleRate)
                putInt(byteRate)
                putShort((channels * (bitsPerSample / 8)).toShort())
                putShort(bitsPerSample.toShort())
                put("data".toByteArray())
                putInt(dataSize)
            }
            FileOutputStream(file).use { out ->
                out.write(header.array())
                val zeroChunk = ByteArray(16_384)
                var remaining = dataSize
                while (remaining > 0) {
                    val toWrite = remaining.coerceAtMost(zeroChunk.size)
                    out.write(zeroChunk, 0, toWrite)
                    remaining -= toWrite
                }
            }
            file
        } catch (e: Exception) {
            Log.w(TAG, "Could not create silent gap WAV: ${e.message}")
            null
        }
    }
}

/**
 * Dynamic per-frame Media3 [BitmapOverlay] that composites all concurrent Z-ordered upper visual
 * tracks (secondary video PiP, image/transparent PNG overlays, stickers) plus timed Text and
 * Subtitle clips onto the exported video frame with real transform, crop, opacity, and blend modes.
 */
@OptIn(UnstableApi::class)
private class MultitrackCanvasBitmapOverlay(
    private val baseClipStartMs: Long,
    private val canvasWidth: Int,
    private val canvasHeight: Int,
    private val overlayLayers: List<ResolvedVisualLayer>,
    private val textLayers: List<ResolvedVisualLayer>,
    private val fusionOverlayText: String?,
    private val fusionOverlayTextColorArgb: Long
) : BitmapOverlay() {

    private val frameBitmap: Bitmap = Bitmap.createBitmap(canvasWidth, canvasHeight, Bitmap.Config.ARGB_8888)
    private val frameCanvas: Canvas = Canvas(frameBitmap)
    private val imageCache = HashMap<String, Bitmap>()
    private val videoRetrievers = HashMap<String, MediaMetadataRetriever>()
    private val lastVideoBucket = HashMap<String, Long>()
    private val lastVideoFrame = HashMap<String, Bitmap>()

    override fun getBitmap(presentationTimeUs: Long): Bitmap {
        val timelineMs = baseClipStartMs + (presentationTimeUs / 1000L).coerceAtLeast(0L)
        frameCanvas.drawColor(Color.TRANSPARENT, PorterDuff.Mode.CLEAR)

        // 1. Composite upper visual tracks bottom-to-top by Z-order
        for (layer in overlayLayers) {
            val clip = layer.clip
            if (timelineMs < clip.startMs || timelineMs > clip.endMs) continue
            val kf = ColorAndScopeEngine.interpolateKeyframes(clip, timelineMs)
            val alphaInt = (kf.opacity.coerceIn(0.02f, 1f) * 255f).roundToInt()

            if (clip.stickerIcon.isNotBlank()) {
                drawStickerOverlay(clip.stickerIcon, kf.posX, kf.posY, kf.scale, kf.rotationDeg, alphaInt)
                continue
            }

            val bmp = resolveOverlayBitmap(clip, timelineMs) ?: continue
            if (bmp.isRecycled) continue

            val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
                alpha = alphaInt
                xfermode = resolvePorterDuffBlend(clip.blendMode)
            }

            val isFullSecondary = clip.trackType == TrackType.VIDEO.name &&
                clip.scale == 1f && clip.offsetX == 0f && clip.offsetY == 0f
            val baseFraction = if (isFullSecondary) 1f else 0.62f
            val targetMaxW = canvasWidth * baseFraction
            val targetMaxH = canvasHeight * baseFraction
            val bmpAspect = bmp.width.toFloat() / bmp.height.coerceAtLeast(1).toFloat()
            val boxAspect = targetMaxW / targetMaxH.coerceAtLeast(1f)
            val drawW: Float
            val drawH: Float
            if (bmpAspect > boxAspect) {
                drawW = targetMaxW
                drawH = targetMaxW / bmpAspect
            } else {
                drawH = targetMaxH
                drawW = targetMaxH * bmpAspect
            }

            val cropL = (clip.cropLeft.coerceIn(0f, 0.95f) * bmp.width).roundToInt()
            val cropT = (clip.cropTop.coerceIn(0f, 0.95f) * bmp.height).roundToInt()
            val cropR = (clip.cropRight.coerceIn(0.05f, 1f) * bmp.width).roundToInt().coerceAtLeast(cropL + 1)
            val cropB = (clip.cropBottom.coerceIn(0.05f, 1f) * bmp.height).roundToInt().coerceAtLeast(cropT + 1)
            val srcRect = Rect(cropL, cropT, cropR, cropB)

            val cx = canvasWidth * 0.5f + kf.posX * (canvasWidth * 0.35f)
            val cy = canvasHeight * 0.5f + kf.posY * (canvasHeight * 0.35f)
            val sx = (kf.scale * kf.scaleX).coerceIn(0.1f, 4f) * if (clip.flipH) -1f else 1f
            val sy = (kf.scale * kf.scaleY).coerceIn(0.1f, 4f) * if (clip.flipV) -1f else 1f

            frameCanvas.save()
            frameCanvas.translate(cx, cy)
            if (kf.rotationDeg != 0f) frameCanvas.rotate(kf.rotationDeg)
            frameCanvas.scale(sx, sy)
            val dstRect = RectF(-drawW * 0.5f, -drawH * 0.5f, drawW * 0.5f, drawH * 0.5f)
            frameCanvas.drawBitmap(bmp, srcRect, dstRect, paint)
            frameCanvas.restore()
        }

        // 2. Composite active Text & Subtitle tracks bottom-to-top
        for (textLayer in textLayers) {
            val tc = textLayer.clip
            val style = tc.textStyle ?: continue
            if (timelineMs < tc.startMs || timelineMs > tc.endMs) continue
            val isSubtitle = tc.trackType == TrackType.SUBTITLE.name
            val relFrac = ((timelineMs - tc.startMs).toFloat() / tc.durationMs.coerceAtLeast(300L)).coerceIn(0f, 1f)
            val anim = runCatching { TextAnimationPreset.valueOf(style.animation) }.getOrDefault(TextAnimationPreset.NONE)
            val displayText = if (anim == TextAnimationPreset.TYPEWRITER) {
                val chars = (style.content.length * (relFrac * 2.5f).coerceIn(0.1f, 1f)).roundToInt()
                style.content.take(chars.coerceAtLeast(1))
            } else style.content
            if (displayText.isBlank()) continue

            val animAlpha = if (anim == TextAnimationPreset.FADE) (relFrac * 3f).coerceIn(0.15f, 1f) else 1f
            val animScale = if (anim == TextAnimationPreset.POP) (0.75f + 0.25f * (relFrac * 4f).coerceIn(0f, 1f)) else 1f
            val animSlideY = if (anim == TextAnimationPreset.SLIDE_UP) (1f - (relFrac * 3.5f).coerceIn(0f, 1f)) * (canvasHeight * 0.08f) else 0f

            val resolvedOffsetY = if (isSubtitle && tc.offsetY == 0f) 0.58f else tc.offsetY
            val cx = canvasWidth * 0.5f + tc.offsetX * (canvasWidth * 0.35f)
            val cy = canvasHeight * 0.5f + resolvedOffsetY * (canvasHeight * 0.38f) + animSlideY
            val totalAlpha = ((animAlpha * tc.opacity).coerceIn(0.05f, 1f) * 255f).roundToInt()

            val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = style.colorArgb.toInt()
                alpha = totalAlpha
                textSize = (style.fontSizeSp * (canvasHeight / 340f)).coerceIn(18f, 110f)
                textAlign = Paint.Align.CENTER
                isFakeBoldText = style.bold
                setShadowLayer(6f, 0f, 2f, Color.BLACK)
            }
            val textW = textPaint.measureText(displayText.take(64))
            val padX = 22f
            val padY = 14f
            val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = if (isSubtitle && style.backgroundArgb == 0x66000000L) 0xBB08080C.toInt() else style.backgroundArgb.toInt()
                alpha = (Color.alpha(color) * totalAlpha) / 255
            }

            frameCanvas.save()
            frameCanvas.translate(cx, cy)
            if (tc.rotationDeg != 0f) frameCanvas.rotate(tc.rotationDeg)
            frameCanvas.scale((animScale * tc.scale).coerceIn(0.2f, 4f), (animScale * tc.scale).coerceIn(0.2f, 4f))
            val fm = textPaint.fontMetrics
            val boxRect = RectF(-textW * 0.5f - padX, fm.ascent - padY, textW * 0.5f + padX, fm.descent + padY)
            frameCanvas.drawRoundRect(boxRect, 14f, 14f, bgPaint)
            frameCanvas.drawText(displayText.take(64), 0f, 0f, textPaint)
            frameCanvas.restore()
        }

        // 3. Fusion Text+ overlay if present
        if (!fusionOverlayText.isNullOrBlank()) {
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = fusionOverlayTextColorArgb.toInt()
                textSize = (canvasHeight * 0.065f).coerceIn(24f, 64f)
                textAlign = Paint.Align.CENTER
                isFakeBoldText = true
                setShadowLayer(6f, 0f, 2f, Color.BLACK)
            }
            frameCanvas.drawText(fusionOverlayText.take(48), canvasWidth * 0.5f, canvasHeight * 0.14f, paint)
        }

        return frameBitmap
    }

    private fun resolveOverlayBitmap(clip: com.example.model.TimelineClip, timelineMs: Long): Bitmap? {
        if (clip.mediaPath.isBlank() || !File(clip.mediaPath).exists()) return null
        if (clip.isImage) {
            return imageCache.getOrPut(clip.mediaPath) {
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFile(clip.mediaPath, bounds)
                val maxSrc = maxOf(bounds.outWidth, bounds.outHeight).coerceAtLeast(1)
                var sample = 1
                while (maxSrc / (sample * 2) >= canvasWidth) sample *= 2
                val opts = BitmapFactory.Options().apply {
                    inSampleSize = sample
                    inPreferredConfig = Bitmap.Config.ARGB_8888
                }
                BitmapFactory.decodeFile(clip.mediaPath, opts)
                    ?: Bitmap.createBitmap(2, 2, Bitmap.Config.ARGB_8888)
            }
        }
        val relMs = (timelineMs - clip.startMs).coerceIn(0L, clip.durationMs)
        val srcMs = clip.sourceTrimStartMs + relMs
        val bucket = srcMs / 66L
        if (lastVideoBucket[clip.id] == bucket) {
            lastVideoFrame[clip.id]?.takeIf { !it.isRecycled }?.let { return it }
        }
        val retriever = videoRetrievers.getOrPut(clip.id) {
            MediaMetadataRetriever().apply {
                runCatching { setDataSource(clip.mediaPath) }
            }
        }
        val bmp = runCatching {
            val timeUs = srcMs * 1000L
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                retriever.getScaledFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, canvasWidth, canvasHeight)
                    ?: retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
            } else {
                retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
            }
        }.getOrNull()
        if (bmp != null) {
            lastVideoFrame.put(clip.id, bmp)?.let { old -> if (old !== bmp && !old.isRecycled) old.recycle() }
            lastVideoBucket[clip.id] = bucket
        }
        return lastVideoFrame[clip.id]
    }

    private fun drawStickerOverlay(icon: String, posX: Float, posY: Float, scale: Float, rotDeg: Float, alphaInt: Int) {
        val cx = canvasWidth * 0.5f + posX * (canvasWidth * 0.35f)
        val cy = canvasHeight * 0.5f + posY * (canvasHeight * 0.35f)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            alpha = alphaInt
            textSize = (canvasHeight * 0.08f).coerceIn(28f, 72f)
            textAlign = Paint.Align.CENTER
            isFakeBoldText = true
        }
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb((alphaInt * 0.78f).roundToInt(), 110, 8, 28)
        }
        val tw = paint.measureText(icon)
        frameCanvas.save()
        frameCanvas.translate(cx, cy)
        if (rotDeg != 0f) frameCanvas.rotate(rotDeg)
        frameCanvas.scale(scale.coerceIn(0.2f, 4f), scale.coerceIn(0.2f, 4f))
        val fm = paint.fontMetrics
        frameCanvas.drawRoundRect(RectF(-tw * 0.5f - 20f, fm.ascent - 12f, tw * 0.5f + 20f, fm.descent + 12f), 18f, 18f, bgPaint)
        frameCanvas.drawText(icon, 0f, 0f, paint)
        frameCanvas.restore()
    }

    private fun resolvePorterDuffBlend(blendMode: String): PorterDuffXfermode? {
        return when (runCatching { BlendModeOption.valueOf(blendMode) }.getOrDefault(BlendModeOption.NORMAL)) {
            BlendModeOption.SCREEN -> PorterDuffXfermode(PorterDuff.Mode.SCREEN)
            BlendModeOption.MULTIPLY -> PorterDuffXfermode(PorterDuff.Mode.MULTIPLY)
            BlendModeOption.OVERLAY -> PorterDuffXfermode(PorterDuff.Mode.OVERLAY)
            BlendModeOption.ADD -> PorterDuffXfermode(PorterDuff.Mode.ADD)
            BlendModeOption.DARKEN -> PorterDuffXfermode(PorterDuff.Mode.DARKEN)
            BlendModeOption.LIGHTEN -> PorterDuffXfermode(PorterDuff.Mode.LIGHTEN)
            BlendModeOption.DIFFERENCE -> PorterDuffXfermode(PorterDuff.Mode.XOR)
            BlendModeOption.NORMAL -> null
        }
    }

    override fun release() {
        super.release()
        imageCache.values.forEach { if (!it.isRecycled) it.recycle() }
        imageCache.clear()
        lastVideoFrame.values.forEach { if (!it.isRecycled) it.recycle() }
        lastVideoFrame.clear()
        videoRetrievers.values.forEach { runCatching { it.release() } }
        videoRetrievers.clear()
        if (!frameBitmap.isRecycled) frameBitmap.recycle()
    }
}
