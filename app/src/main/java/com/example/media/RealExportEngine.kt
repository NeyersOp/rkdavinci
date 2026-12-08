package com.example.media

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import android.media.MediaCodecList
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
import com.example.model.ExportQueueJob
import com.example.model.ExportQueueStatus
import com.example.model.ExportSettingsData
import com.example.model.PowerWindowType
import com.example.model.ProjectData
import com.example.model.TrackType
import com.example.model.TransitionDirection
import com.google.common.collect.ImmutableList
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import java.io.FileInputStream
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors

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

        val visibleTrackIds = project.tracks.filter { it.visible }.map { it.id }.toSet()
        val anyAudioSolo = project.tracks.any { it.type == TrackType.AUDIO.name && it.solo }
        val trackMap = project.tracks.associateBy { it.id }
        val mutedTrackIds = project.tracks.filter { t ->
            t.muted || (anyAudioSolo && t.type == TrackType.AUDIO.name && !t.solo)
        }.map { it.id }.toSet()

        val videoClips = project.clips
            .filter {
                (it.trackType == TrackType.VIDEO.name || it.trackType == TrackType.OVERLAY.name) &&
                    it.trackId in visibleTrackIds &&
                    it.mediaPath.isNotBlank() &&
                    File(it.mediaPath).exists()
            }
            .sortedBy { it.startMs }

        if (videoClips.isEmpty()) {
            val err = "No video or image clips found on visible timeline tracks. Import or generate a clip first."
            updateQueueJob(jobId) { it.copy(status = ExportQueueStatus.FAILED.name, errorMessage = err) }
            _renderQueue.value.firstOrNull { it.id == jobId }?.let { archiveJobToHistory(it) }
            _exportState.value = ExportState.Failed(err, failedJobId = jobId)
            return
        }

        val audioClips = project.clips
            .filter {
                it.trackType == TrackType.AUDIO.name &&
                    it.trackId !in mutedTrackIds &&
                    it.mediaPath.isNotBlank() &&
                    File(it.mediaPath).exists()
            }
            .sortedBy { it.startMs }

        val textClips = project.clips.filter {
            it.trackType == TrackType.TEXT.name && it.trackId in visibleTrackIds && it.textStyle != null
        }

        val effectLayerClips = project.clips.filter {
            it.trackType == TrackType.EFFECT.name && it.trackId in visibleTrackIds
        }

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

        // Pre-compute Magic Mask matte on a background thread (never on the UI thread) with guaranteed retriever release
        exportIoExecutor.execute {
            val maskClip = videoClips.firstOrNull { clip ->
                val grade = clip.clipColorGrade ?: project.colorGrade
                grade.magicMask.enabled
            }
            if (maskClip != null && MagicMaskMatteStore.getMatte() == null) {
                val maskGrade = maskClip.clipColorGrade ?: project.colorGrade
                val retriever = android.media.MediaMetadataRetriever()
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
                        statusMessage = "Building OpenGL ES + Fairlight DSP + Media3 Transformer pipeline...",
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

                    // 3. Burn in Text / Captions / Fusion Text+ / Power Window / Vignette / Anamorphic Letterbox via TextureOverlay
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

                    val overlappingText = textClips.firstOrNull { tc ->
                        tc.startMs < clip.endMs && tc.endMs > clip.startMs
                    }
                    val captionText = overlappingText?.textStyle?.content ?: staticFusion.overlayText
                    if (!captionText.isNullOrBlank()) {
                        val overlayBmp = renderTextOverlayBitmap(
                            text = captionText,
                            colorArgb = overlappingText?.textStyle?.colorArgb
                                ?: staticFusion.overlayTextColorArgb
                        )
                        overlays.add(BitmapOverlay.createStaticBitmapOverlay(overlayBmp))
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

                if (audioClips.isNotEmpty() && !project.masterAudioBus.masterMuted) {
                    val hasDialogueTrack = project.tracks.any {
                        it.busRoute.equals("Dialogue", ignoreCase = true) && !it.muted
                    }
                    val editedAudioItems = audioClips.map { clip ->
                        val aTrack = trackMap[clip.trackId]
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
                        EditedMediaItem.Builder(mediaItem)
                            .setRemoveVideo(true)
                            .setEffects(Effects(listOf<AudioProcessor>(audioProc), emptyList()))
                            .build()
                    }
                    sequences.add(EditedMediaItemSequence.Builder(editedAudioItems).build())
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
}
