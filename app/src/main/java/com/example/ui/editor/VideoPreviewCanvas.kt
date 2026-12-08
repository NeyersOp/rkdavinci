package com.example.ui.editor

import android.net.Uri
import android.view.ViewGroup
import androidx.annotation.OptIn
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.MovieCreation
import androidx.compose.material.icons.filled.OpenWith
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RotateRight
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material.icons.filled.ZoomOut
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.SeekParameters
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.example.media.FairlightLiveMeterBus
import com.example.media.FairlightMedia3AudioProcessor
import com.example.model.AudioSettingsData
import com.example.model.MasterAudioBusState
import coil.compose.rememberAsyncImagePainter
import com.example.R
import com.example.media.ColorAndScopeEngine
import com.example.media.EffectRenderKernel
import com.example.media.EffectsRegistry
import com.example.media.EvaluatedFusionResult
import com.example.media.EvaluatedTransitionFrame
import com.example.media.TransitionsRegistry
import com.example.model.AppliedEffectInstance
import com.example.model.AspectRatioOption
import com.example.model.ColorCompareMode
import com.example.model.PowerWindowType
import com.example.model.PreviewFitMode
import com.example.model.PreviewQuality
import com.example.model.ProjectData
import com.example.model.ResolutionPreset
import com.example.model.TextAnimationPreset
import com.example.model.TrackType
import com.example.model.TransitionDirection
import com.example.model.formatTimecode
import com.example.ui.theme.InterFontFamily
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.RkBackground
import com.example.ui.theme.RkBorder
import com.example.ui.theme.RkDeepRedGlow
import com.example.ui.theme.RkNeonRed
import com.example.ui.theme.RkPanelElevated
import com.example.ui.theme.RkPrimaryRed
import com.example.ui.theme.RkProGold
import com.example.ui.theme.RkSoftRed
import com.example.ui.theme.RkTextPrimary
import com.example.ui.theme.RkTextSecondary
import com.example.ui.theme.SpaceGroteskFontFamily
import java.io.File
import kotlin.math.abs
import kotlin.math.roundToInt

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.os.Build
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.material.icons.filled.Speed
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.unit.IntSize
import com.example.media.AdaptivePreviewScaler
import com.example.media.ColorPerformanceStats
import com.example.media.DecodedFrameCache
import com.example.media.MultitrackTimelineEngine
import com.example.media.RKeidtColorGlEffect
import com.example.media.ResolvedVisualLayer
import com.example.media.ThermalMonitor
import com.example.media.VisualLayerRole
import com.example.model.BlendModeOption
import com.example.model.ColorGradeState
import com.example.model.MaskBrushStroke
import com.example.model.PowerWindowState
import com.example.model.QualifierSelectionMode
import com.example.model.TimelineClip
import com.example.model.ViewerToolMode
import com.example.ui.theme.RkSuccess
import com.example.ui.theme.RkWarning
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicReference

data class InteractiveViewerHost(
    val viewerState: ViewerInteractionState,
    val viewerManager: ViewerInteractionManager,
    val selectedClip: TimelineClip?,
    val onTransformDelta: (dxNorm: Float, dyNorm: Float, scaleMul: Float, rotDeltaDeg: Float) -> Unit,
    val onResetTransform: () -> Unit,
    val onUpdateCrop: (left: Float, top: Float, right: Float, bottom: Float) -> Unit,
    val onResetCrop: () -> Unit,
    val onSampleQualifierAt: (u: Float, v: Float, mode: QualifierSelectionMode) -> Unit,
    val onToggleQualifierMatte: () -> Unit,
    val onSampleDeltaKeyerAt: (u: Float, v: Float) -> Unit,
    val onApplyDeltaKeyerPreset: (String) -> Unit,
    val onToggleDeltaKeyerMatte: () -> Unit,
    val onCommitMagicMaskStroke: (MaskBrushStroke) -> Unit,
    val onAutoMagicMask: (String) -> Unit,
    val onClearMagicMask: () -> Unit,
    val onToggleMagicMaskInvert: () -> Unit,
    val onUpdatePowerWindow: ((PowerWindowState) -> PowerWindowState) -> Unit,
    val onUpdateTrackerPoint: (u: Float, v: Float) -> Unit,
    val onRunMotionTrack: () -> Unit,
    val onOpenEffectsLibrary: () -> Unit,
    val onActivateModeWithAutoEnable: (ViewerToolMode) -> Unit
)

@OptIn(UnstableApi::class)
@Composable
fun VideoPreviewCanvas(
    project: ProjectData,
    playheadMs: Long,
    isPlaying: Boolean,
    fullscreen: Boolean,
    compareBeforeAfter: Boolean,
    colorCompareMode: ColorCompareMode = if (compareBeforeAfter) ColorCompareMode.BEFORE_AFTER else ColorCompareMode.OFF,
    splitScreenPosition: Float = 0.5f,
    dualViewerEnabled: Boolean = false,
    eyedropperActive: Boolean = false,
    onEyedropperSample: ((u: Float, v: Float) -> Unit)? = null,
    onSplitPositionChange: (Float) -> Unit = {},
    onTogglePlay: () -> Unit,
    onToggleFullscreen: () -> Unit,
    onResolutionSelected: (String) -> Unit,
    onAspectSelected: (String) -> Unit,
    onPreviewQualitySelected: (String) -> Unit = {},
    onAddMediaPrompt: () -> Unit,
    onDirectTransformDrag: ((dxFrac: Float, dyFrac: Float) -> Unit)? = null,
    onDirectTransformScale: ((scaleFactor: Float) -> Unit)? = null,
    onDirectTransformRotate: ((deltaDeg: Float) -> Unit)? = null,
    onDetachFloating: (() -> Unit)? = null,
    liveColorGrade: ColorGradeState? = null,
    isActivelyGrading: Boolean = false,
    showPerfOverlay: Boolean = false,
    perfStats: ColorPerformanceStats = ColorPerformanceStats(),
    onTogglePerfOverlay: (() -> Unit)? = null,
    viewerHost: InteractiveViewerHost? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var resMenuOpen by remember { mutableStateOf(false) }
    var aspectMenuOpen by remember { mutableStateOf(false) }
    var qualityMenuOpen by remember { mutableStateOf(false) }
    var fitMenuOpen by remember { mutableStateOf(false) }
    var fitMode by remember { mutableStateOf(PreviewFitMode.FIT_SCREEN) }
    var previewZoom by remember { mutableFloatStateOf(1f) }
    var previewPan by remember { mutableStateOf(Offset.Zero) }
    var directTransformEnabled by remember { mutableStateOf(false) }

    val visibleTrackIds = remember(project.tracks) {
        project.tracks.filter { it.visible }.map { it.id }.toSet()
    }
    val anyAudioSolo = remember(project.tracks) {
        project.tracks.any { it.type == TrackType.AUDIO.name && it.solo }
    }
    val mutedTrackIds = remember(project.tracks, anyAudioSolo) {
        project.tracks.filter { t ->
            t.muted || (anyAudioSolo && t.type == TrackType.AUDIO.name && !t.solo)
        }.map { it.id }.toSet()
    }

    // True multitrack visual Z-order resolution (bottom-to-top: Base Video -> Secondary Video / Image / Overlay -> Text & Subtitles -> Adjustment Layer)
    val resolvedVisualLayers = remember(project.tracks, project.clips, playheadMs) {
        MultitrackTimelineEngine.resolveVisualLayersAt(project, playheadMs)
    }

    val activeVideoClip = remember(resolvedVisualLayers, project.clips, visibleTrackIds) {
        resolvedVisualLayers.firstOrNull { it.role == VisualLayerRole.BASE_VIDEO }?.clip
            ?: project.clips.firstOrNull {
                (it.trackType == TrackType.VIDEO.name || it.trackType == TrackType.IMAGE.name) &&
                    it.trackId in visibleTrackIds
            }
    }

    val activeOverlayLayers = remember(resolvedVisualLayers) {
        resolvedVisualLayers.filter {
            it.role == VisualLayerRole.SECONDARY_VIDEO || it.role == VisualLayerRole.IMAGE_OVERLAY
        }
    }

    val activeTextLayers = remember(resolvedVisualLayers) {
        resolvedVisualLayers.filter { it.role == VisualLayerRole.TEXT_SUBTITLE }
    }

    val activeEffectLayer = remember(resolvedVisualLayers) {
        resolvedVisualLayers.lastOrNull { it.role == VisualLayerRole.ADJUSTMENT_LAYER }?.clip
    }

    // Resolve all concurrent audible audio tracks (respecting Mute, Solo, and Master Mute)
    val audibleAudioClips = remember(project.tracks, project.clips, project.masterAudioBus.masterMuted, playheadMs) {
        MultitrackTimelineEngine.resolveAudibleAudioClipsAt(project, playheadMs)
    }
    val activeAudioClip = audibleAudioClips.getOrNull(0)?.first
    val secondaryAudioClip = audibleAudioClips.getOrNull(1)?.first

    val effectiveGrade: ColorGradeState = remember(liveColorGrade, activeVideoClip?.clipColorGrade, project.colorGrade) {
        liveColorGrade ?: activeVideoClip?.clipColorGrade ?: project.colorGrade
    }

    // Dynamic lock-free state refs read by our live GPU OpenGL shader & Fairlight DSP on every frame!
    val gradeRef = remember { AtomicReference(effectiveGrade) }
    val compareRef = remember { AtomicReference(colorCompareMode) }
    val splitRef = remember { AtomicReference(splitScreenPosition) }
    val cropRectRef = remember { AtomicReference(floatArrayOf(0f, 0f, 1f, 1f)) }
    val videoAudioRef = remember { AtomicReference(AudioSettingsData()) }
    val musicAudioRef = remember { AtomicReference(AudioSettingsData()) }
    val secondaryAudioRef = remember { AtomicReference(AudioSettingsData()) }
    val masterBusRef = remember { AtomicReference(MasterAudioBusState()) }
    val musicTrackVolRef = remember { AtomicReference(1f) }
    val musicTrackGainRef = remember { AtomicReference(0f) }
    val musicTrackPanRef = remember { AtomicReference(0f) }
    val musicClipDurRef = remember { AtomicReference(0L) }
    val secTrackVolRef = remember { AtomicReference(1f) }
    val secTrackGainRef = remember { AtomicReference(0f) }
    val secTrackPanRef = remember { AtomicReference(0f) }
    val secClipDurRef = remember { AtomicReference(0L) }

    gradeRef.set(effectiveGrade)
    compareRef.set(colorCompareMode)
    splitRef.set(splitScreenPosition)
    cropRectRef.set(
        floatArrayOf(
            activeVideoClip?.cropLeft ?: 0f,
            activeVideoClip?.cropTop ?: 0f,
            activeVideoClip?.cropRight ?: 1f,
            activeVideoClip?.cropBottom ?: 1f
        )
    )
    videoAudioRef.set(activeVideoClip?.audio ?: AudioSettingsData())
    musicAudioRef.set(activeAudioClip?.audio ?: AudioSettingsData())
    secondaryAudioRef.set(secondaryAudioClip?.audio ?: AudioSettingsData())
    masterBusRef.set(project.masterAudioBus)
    val activeAudioTrack = remember(project.tracks, activeAudioClip?.trackId) {
        project.tracks.firstOrNull { it.id == activeAudioClip?.trackId }
    }
    val secondaryAudioTrack = remember(project.tracks, secondaryAudioClip?.trackId) {
        project.tracks.firstOrNull { it.id == secondaryAudioClip?.trackId }
    }
    musicTrackVolRef.set(activeAudioTrack?.volume ?: 1f)
    musicTrackGainRef.set(activeAudioTrack?.gainDb ?: 0f)
    musicTrackPanRef.set(activeAudioTrack?.pan ?: 0f)
    musicClipDurRef.set(activeAudioClip?.durationMs ?: 0L)
    secTrackVolRef.set(secondaryAudioTrack?.volume ?: 1f)
    secTrackGainRef.set(secondaryAudioTrack?.gainDb ?: 0f)
    secTrackPanRef.set(secondaryAudioTrack?.pan ?: 0f)
    secClipDurRef.set(secondaryAudioClip?.durationMs ?: 0L)

    val videoPlayer = remember {
        val rf = object : DefaultRenderersFactory(context) {
            override fun buildAudioSink(
                context: android.content.Context,
                enableFloatOutput: Boolean,
                enableAudioTrackPlaybackParams: Boolean
            ): AudioSink = DefaultAudioSink.Builder(context)
                .setAudioProcessors(
                    arrayOf(
                        FairlightMedia3AudioProcessor(
                            settingsProvider = { videoAudioRef.get() },
                            masterProvider = { masterBusRef.get() },
                            publishLiveMeters = true
                        )
                    )
                )
                .build()
        }
        ExoPlayer.Builder(context, rf).build().apply {
            repeatMode = ExoPlayer.REPEAT_MODE_OFF
            runCatching {
                setVideoEffects(
                    listOf(
                        RKeidtColorGlEffect(
                            gradeProvider = { gradeRef.get() },
                            compareModeProvider = { compareRef.get() },
                            splitPosProvider = { splitRef.get() },
                            usePresentationTimeForKeyframes = true,
                            recordTelemetry = true,
                            cropRectProvider = { cropRectRef.get() },
                            isExportMode = false
                        )
                    )
                )
            }
        }
    }
    val audioPlayer = remember {
        val rf = object : DefaultRenderersFactory(context) {
            override fun buildAudioSink(
                context: android.content.Context,
                enableFloatOutput: Boolean,
                enableAudioTrackPlaybackParams: Boolean
            ): AudioSink = DefaultAudioSink.Builder(context)
                .setAudioProcessors(
                    arrayOf(
                        FairlightMedia3AudioProcessor(
                            settingsProvider = { musicAudioRef.get() },
                            masterProvider = { masterBusRef.get() },
                            trackVolumeProvider = { musicTrackVolRef.get() },
                            trackGainDbProvider = { musicTrackGainRef.get() },
                            trackPanProvider = { musicTrackPanRef.get() },
                            clipDurationMsProvider = { musicClipDurRef.get() },
                            publishLiveMeters = true
                        )
                    )
                )
                .build()
        }
        ExoPlayer.Builder(context, rf).build().apply {
            repeatMode = ExoPlayer.REPEAT_MODE_OFF
        }
    }
    val secondaryAudioPlayer = remember {
        val rf = object : DefaultRenderersFactory(context) {
            override fun buildAudioSink(
                context: android.content.Context,
                enableFloatOutput: Boolean,
                enableAudioTrackPlaybackParams: Boolean
            ): AudioSink = DefaultAudioSink.Builder(context)
                .setAudioProcessors(
                    arrayOf(
                        FairlightMedia3AudioProcessor(
                            settingsProvider = { secondaryAudioRef.get() },
                            masterProvider = { masterBusRef.get() },
                            trackVolumeProvider = { secTrackVolRef.get() },
                            trackGainDbProvider = { secTrackGainRef.get() },
                            trackPanProvider = { secTrackPanRef.get() },
                            clipDurationMsProvider = { secClipDurRef.get() },
                            publishLiveMeters = false
                        )
                    )
                )
                .build()
        }
        ExoPlayer.Builder(context, rf).build().apply {
            repeatMode = ExoPlayer.REPEAT_MODE_OFF
        }
    }

    // Cached source frame decoded per project frame bucket — updates immediately during scrubbing and frame stepping
    // Color grading itself runs 100% on the OpenGL ES GPU via RKeidtGpuColorPreviewView (<1ms per drag tick).
    var rawFrameBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var rawFrameId by remember { mutableStateOf("") }
    val frameStepMs = remember(project.frameRate) { TimelineMath.frameDurationMs(project.frameRate) }
    val frameBucket = if (isPlaying) -1L else (playheadMs / frameStepMs)

    LaunchedEffect(activeVideoClip?.id, activeVideoClip?.mediaPath, activeVideoClip?.isImage, frameBucket, project.previewQuality) {
        val clip = activeVideoClip
        if (clip == null || clip.mediaPath.isBlank() || !File(clip.mediaPath).exists()) {
            rawFrameBitmap = null
            rawFrameId = ""
            return@LaunchedEffect
        }
        if (isPlaying && !clip.isImage) return@LaunchedEffect

        val thermal = ThermalMonitor.currentThermalLevel(context)
        val maxDim = AdaptivePreviewScaler.resolve(project.previewQuality, isActivelyGrading = false, thermalLevel = thermal)
            .maxSourceDimension
        val relMs = (playheadMs - clip.startMs).coerceIn(0L, clip.durationMs)
        val srcTimeMs = if (clip.isImage) 0L else (clip.sourceTrimStartMs + relMs)
        val scopeBucket = if (clip.isImage) 0L else srcTimeMs / frameStepMs
        val cacheKey = "${clip.id}|${clip.mediaPath}|$scopeBucket|$maxDim"

        val cached = DecodedFrameCache.getFrame(cacheKey)
        if (cached != null && !cached.isRecycled) {
            rawFrameBitmap = cached
            rawFrameId = cacheKey
            return@LaunchedEffect
        }

        val decoded = withContext(Dispatchers.IO) {
            runCatching {
                if (clip.isImage) {
                    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    BitmapFactory.decodeFile(clip.mediaPath, bounds)
                    val maxSrc = maxOf(bounds.outWidth, bounds.outHeight).coerceAtLeast(1)
                    var sample = 1
                    while (maxSrc / (sample * 2) >= maxDim) sample *= 2
                    val opts = BitmapFactory.Options().apply {
                        inSampleSize = sample
                        inPreferredConfig = Bitmap.Config.ARGB_8888
                    }
                    BitmapFactory.decodeFile(clip.mediaPath, opts)
                } else {
                    val retriever = MediaMetadataRetriever()
                    try {
                        retriever.setDataSource(clip.mediaPath)
                        val timeUs = srcTimeMs * 1000L
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                            retriever.getScaledFrameAtTime(
                                timeUs,
                                MediaMetadataRetriever.OPTION_CLOSEST,
                                maxDim,
                                maxDim
                            ) ?: retriever.getScaledFrameAtTime(
                                timeUs,
                                MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                                maxDim,
                                maxDim
                            ) ?: retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                                ?: retriever.getFrameAtTime(0L)
                        } else {
                            retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST)
                                ?: retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                                ?: retriever.getFrameAtTime(0L)
                        }
                    } finally {
                        runCatching { retriever.release() }
                    }
                }
            }.getOrNull()
        }

        if (decoded != null && !decoded.isRecycled) {
            DecodedFrameCache.putFrame(cacheKey, decoded)
            // Share a tiny 160px thumbnail with Live Scopes so Scopes NEVER re-open MediaMetadataRetriever
            if (DecodedFrameCache.getScopeThumb(clip.mediaPath, scopeBucket) == null) {
                val maxSide = maxOf(decoded.width, decoded.height)
                val thumb = if (maxSide > 160) {
                    val s = 160f / maxSide.toFloat()
                    runCatching {
                        Bitmap.createScaledBitmap(
                            decoded,
                            (decoded.width * s).toInt().coerceAtLeast(16),
                            (decoded.height * s).toInt().coerceAtLeast(16),
                            true
                        )
                    }.getOrNull()
                } else decoded
                if (thumb != null) DecodedFrameCache.putScopeThumb(clip.mediaPath, scopeBucket, thumb)
            }
            rawFrameBitmap = decoded
            rawFrameId = cacheKey
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            videoPlayer.release()
            audioPlayer.release()
            secondaryAudioPlayer.release()
        }
    }

    LaunchedEffect(activeVideoClip?.id, activeVideoClip?.mediaPath) {
        val clip = activeVideoClip
        if (clip != null && !clip.isImage && clip.mediaPath.isNotBlank() && File(clip.mediaPath).exists()) {
            videoPlayer.setMediaItem(MediaItem.fromUri(Uri.fromFile(File(clip.mediaPath))))
            videoPlayer.prepare()
            val rel = (playheadMs - clip.startMs).coerceIn(0L, clip.durationMs)
            videoPlayer.seekTo(clip.sourceTrimStartMs + rel)
        } else {
            videoPlayer.stop()
            videoPlayer.clearMediaItems()
        }
    }

    LaunchedEffect(activeAudioClip?.id, activeAudioClip?.mediaPath) {
        val clip = activeAudioClip
        if (clip != null && clip.mediaPath.isNotBlank() && File(clip.mediaPath).exists()) {
            audioPlayer.setMediaItem(MediaItem.fromUri(Uri.fromFile(File(clip.mediaPath))))
            audioPlayer.prepare()
            val rel = (playheadMs - clip.startMs).coerceIn(0L, clip.durationMs)
            audioPlayer.seekTo(clip.sourceTrimStartMs + rel)
        } else {
            audioPlayer.stop()
            audioPlayer.clearMediaItems()
        }
    }

    LaunchedEffect(secondaryAudioClip?.id, secondaryAudioClip?.mediaPath) {
        val clip = secondaryAudioClip
        if (clip != null && clip.mediaPath.isNotBlank() && File(clip.mediaPath).exists()) {
            secondaryAudioPlayer.setMediaItem(MediaItem.fromUri(Uri.fromFile(File(clip.mediaPath))))
            secondaryAudioPlayer.prepare()
            val rel = (playheadMs - clip.startMs).coerceIn(0L, clip.durationMs)
            secondaryAudioPlayer.seekTo(clip.sourceTrimStartMs + rel)
        } else {
            secondaryAudioPlayer.stop()
            secondaryAudioPlayer.clearMediaItems()
        }
    }

    LaunchedEffect(
        isPlaying,
        activeVideoClip?.speed,
        activeVideoClip?.audio?.volume,
        activeAudioClip?.audio?.volume,
        secondaryAudioClip?.audio?.volume,
        project.masterAudioBus.masterMuted
    ) {
        val masterMuted = project.masterAudioBus.masterMuted
        val vClip = activeVideoClip
        if (vClip != null && !vClip.isImage) {
            val vMuted = masterMuted || vClip.trackId in mutedTrackIds
            videoPlayer.volume = if (vMuted) 0f else vClip.audio.volume.coerceIn(0f, 1.5f)
            videoPlayer.playbackParameters = PlaybackParameters(vClip.speed.coerceIn(0.25f, 4f))
            videoPlayer.playWhenReady = isPlaying
        } else {
            videoPlayer.playWhenReady = false
        }
        val aClip = activeAudioClip
        if (aClip != null && !masterMuted) {
            audioPlayer.volume = aClip.audio.volume.coerceIn(0f, 1.5f)
            audioPlayer.playWhenReady = isPlaying
        } else {
            audioPlayer.playWhenReady = false
        }
        val sClip = secondaryAudioClip
        if (sClip != null && !masterMuted) {
            secondaryAudioPlayer.volume = sClip.audio.volume.coerceIn(0f, 1.5f)
            secondaryAudioPlayer.playWhenReady = isPlaying
        } else {
            secondaryAudioPlayer.playWhenReady = false
        }
    }

    LaunchedEffect(playheadMs, isPlaying, activeVideoClip?.id, activeAudioClip?.id, secondaryAudioClip?.id) {
        if (!isPlaying) {
            val seekTolerance = (frameStepMs / 2L).coerceAtLeast(10L)
            activeVideoClip?.let { clip ->
                if (!clip.isImage && clip.mediaPath.isNotBlank()) {
                    val rel = (playheadMs - clip.startMs).coerceIn(0L, clip.durationMs)
                    val targetPos = clip.sourceTrimStartMs + rel
                    if (abs(videoPlayer.currentPosition - targetPos) >= seekTolerance) {
                        videoPlayer.setSeekParameters(SeekParameters.EXACT)
                        videoPlayer.seekTo(targetPos)
                    }
                }
            }
            activeAudioClip?.let { aClip ->
                if (aClip.mediaPath.isNotBlank()) {
                    val rel = (playheadMs - aClip.startMs).coerceIn(0L, aClip.durationMs)
                    val targetPos = aClip.sourceTrimStartMs + rel
                    if (abs(audioPlayer.currentPosition - targetPos) >= seekTolerance) {
                        audioPlayer.seekTo(targetPos)
                    }
                }
            }
            secondaryAudioClip?.let { sClip ->
                if (sClip.mediaPath.isNotBlank()) {
                    val rel = (playheadMs - sClip.startMs).coerceIn(0L, sClip.durationMs)
                    val targetPos = sClip.sourceTrimStartMs + rel
                    if (abs(secondaryAudioPlayer.currentPosition - targetPos) >= seekTolerance) {
                        secondaryAudioPlayer.seekTo(targetPos)
                    }
                }
            }
        }
    }

    // Evaluate Fusion DAG (plus optional Viewer 1 node when Dual Viewer is enabled)
    val viewer1Node = remember(project.fusionGraph.nodes) {
        project.fusionGraph.nodes.firstOrNull { it.viewerChannel == 1 }
    }
    val viewer2Node = remember(project.fusionGraph.nodes) {
        project.fusionGraph.nodes.firstOrNull { it.viewerChannel == 2 }
    }

    val fusionResult = remember(project.fusionGraph, playheadMs, viewer2Node?.id) {
        ColorAndScopeEngine.evaluateFusionGraph(project.fusionGraph, playheadMs, viewer2Node?.id)
    }
    val viewer1Fusion = remember(project.fusionGraph, playheadMs, viewer1Node?.id, dualViewerEnabled) {
        if (dualViewerEnabled) ColorAndScopeEngine.evaluateFusionGraph(project.fusionGraph, playheadMs, viewer1Node?.id)
        else fusionResult
    }

    // Resolve stacked effects from active video clip + active effect track clip
    val activeEffects = remember(activeVideoClip, activeEffectLayer) {
        ColorAndScopeEngine.resolveActiveEffects(activeVideoClip) +
            ColorAndScopeEngine.resolveActiveEffects(activeEffectLayer)
    }

    val clipTransform = remember(activeVideoClip, playheadMs) {
        activeVideoClip?.let { ColorAndScopeEngine.interpolateKeyframes(it, playheadMs) }
    }

    val transitionEval = remember(activeVideoClip, playheadMs) {
        val clip = activeVideoClip ?: return@remember EvaluatedTransitionFrame()
        val def = TransitionsRegistry.resolveForClip(clip.transitionId, clip.transitionIn)
            ?: return@remember EvaluatedTransitionFrame()
        val dur = clip.transitionDurationMs.coerceAtLeast(100L)
        val rel = playheadMs - clip.startMs
        if (rel < 0L || rel >= dur) return@remember EvaluatedTransitionFrame()
        val progress = (rel.toFloat() / dur).coerceIn(0f, 1f)
        val dir = runCatching { TransitionDirection.valueOf(clip.transitionDirection) }
            .getOrDefault(def.defaultDirection)
        TransitionsRegistry.evaluateFrame(def, progress, dir, clip.transitionIntensity)
    }

    val isOriginalOnly = colorCompareMode == ColorCompareMode.BEFORE_AFTER
    val colorFilter = remember(effectiveGrade, fusionResult, activeEffects, clipTransform?.exposureOffset, isOriginalOnly) {
        if (isOriginalOnly) null
        else ColorAndScopeEngine.buildComposeColorFilter(
            grade = effectiveGrade,
            fusion = fusionResult,
            activeEffects = activeEffects,
            extraExposureOffset = clipTransform?.exposureOffset ?: 0f
        )
    }

    val blurDp = remember(fusionResult, activeEffects, transitionEval, isOriginalOnly) {
        if (isOriginalOnly) return@remember 0f
        var b = fusionResult.blurRadiusDp + transitionEval.blurDp
        activeEffects.forEach { fx ->
            val kernel = EffectsRegistry.findById(fx.effectId)?.kernel
            if (kernel == EffectRenderKernel.GAUSSIAN_BLUR ||
                kernel == EffectRenderKernel.MOTION_BLUR ||
                kernel == EffectRenderKernel.RADIAL_BLUR ||
                kernel == EffectRenderKernel.DIRECTIONAL_BLUR ||
                kernel == EffectRenderKernel.ZOOM_BLUR ||
                kernel == EffectRenderKernel.LENS_BLUR ||
                kernel == EffectRenderKernel.BACKGROUND_BLUR ||
                kernel == EffectRenderKernel.CINEMATIC_BLUR
            ) {
                b += fx.intensity * 12f
            }
        }
        b.coerceIn(0f, 24f)
    }

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(Color(fusionResult.backgroundArgb ?: 0xFF0A0A0CL))
            .border(
                width = 1.dp,
                brush = Brush.linearGradient(
                    listOf(RkNeonRed.copy(alpha = 0.55f), RkBorder, RkNeonRed.copy(alpha = 0.35f))
                ),
                shape = RoundedCornerShape(16.dp)
            )
            .pointerInput(directTransformEnabled, viewerHost?.viewerState?.activeMode) {
                val interactiveToolActive = viewerHost != null && viewerHost.viewerState.activeMode != ViewerToolMode.SELECT
                if (!directTransformEnabled && !interactiveToolActive) {
                    detectTransformGestures { _, pan, zoom, _ ->
                        val nextZoom = (previewZoom * zoom).coerceIn(0.5f, 4.0f)
                        previewZoom = nextZoom
                        if (nextZoom > 1.02f) {
                            previewPan = Offset(
                                (previewPan.x + pan.x).coerceIn(-260f, 260f),
                                (previewPan.y + pan.y).coerceIn(-260f, 260f)
                            )
                        } else {
                            previewPan = Offset.Zero
                        }
                    }
                }
            }
    ) {
        if (activeVideoClip == null) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .clickable(onClick = onAddMediaPrompt)
                    .padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Icon(Icons.Filled.MovieCreation, null, tint = RkPrimaryRed, modifier = Modifier.size(38.dp))
                Spacer(Modifier.height(8.dp))
                Text("No Media on Timeline", style = MaterialTheme.typography.titleSmall, color = RkTextPrimary)
                Text("Tap + to import video/photo or load Stock MP4", style = MaterialTheme.typography.bodySmall, color = RkTextSecondary)
            }
        } else if (dualViewerEnabled) {
            // Dual Viewer Mode (Viewer 1 Left | Viewer 2 Right) for Fusion Pipeline Inspection
            Row(modifier = Modifier.fillMaxSize()) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .border(0.5.dp, RkBorder)
                ) {
                    val v1Filter = remember(project.colorGrade, viewer1Fusion) {
                        ColorAndScopeEngine.buildComposeColorFilter(project.colorGrade, viewer1Fusion)
                    }
                    if (activeVideoClip.isImage) {
                        Image(
                            painter = rememberAsyncImagePainter(File(activeVideoClip.mediaPath)),
                            contentDescription = "Viewer 1",
                            contentScale = ContentScale.Crop,
                            colorFilter = v1Filter,
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer {
                                    scaleX = viewer1Fusion.scale
                                    scaleY = viewer1Fusion.scale
                                    rotationZ = viewer1Fusion.rotationDeg
                                    alpha = viewer1Fusion.opacity
                                }
                                .then(if (viewer1Fusion.blurRadiusDp > 0.5f) Modifier.blur(viewer1Fusion.blurRadiusDp.dp) else Modifier)
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Color(viewer1Fusion.backgroundArgb ?: 0xFF101016L)),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                "Viewer 1: ${viewer1Node?.label ?: "Media In"}",
                                style = MaterialTheme.typography.labelMedium,
                                color = RkTextSecondary
                            )
                        }
                    }
                    ViewerLabelBadge("V1 • ${viewer1Node?.label ?: "Media In"}", Modifier.align(Alignment.TopCenter).padding(top = 8.dp))
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                ) {
                    PreviewMediaSurface(
                        activeVideoClipIsImage = activeVideoClip.isImage,
                        isPlaying = isPlaying,
                        mediaPath = activeVideoClip.mediaPath,
                        title = activeVideoClip.title,
                        videoPlayer = videoPlayer,
                        rawFrameBitmap = rawFrameBitmap,
                        sourceFrameId = rawFrameId,
                        playheadMs = playheadMs,
                        previewQuality = project.previewQuality,
                        isActivelyGrading = isActivelyGrading,
                        colorCompareMode = colorCompareMode,
                        splitScreenPosition = splitScreenPosition,
                        colorFilter = colorFilter,
                        totalScaleX = (clipTransform?.scale ?: 1f) * (clipTransform?.scaleX ?: 1f) * fusionResult.scale * transitionEval.scaleX * if (activeVideoClip.flipH) -1f else 1f,
                        totalScaleY = (clipTransform?.scale ?: 1f) * (clipTransform?.scaleY ?: 1f) * fusionResult.scale * transitionEval.scaleY * if (activeVideoClip.flipV) -1f else 1f,
                        totalRotation = (clipTransform?.rotationDeg ?: 0f) + fusionResult.rotationDeg + transitionEval.rotationDeg,
                        rotationYDeg = transitionEval.rotationYDeg,
                        totalAlpha = ((clipTransform?.opacity ?: 1f) * fusionResult.opacity * transitionEval.alpha).coerceIn(0.05f, 1f),
                        totalShiftX = ((clipTransform?.posX ?: 0f) * 180f) + fusionResult.offsetX + transitionEval.translateXFrac * 360f + transitionEval.glitchShiftPx,
                        totalShiftY = ((clipTransform?.posY ?: 0f) * 180f) + fusionResult.offsetY + transitionEval.translateYFrac * 260f,
                        blurDp = blurDp,
                        cropLeft = activeVideoClip.cropLeft,
                        cropTop = activeVideoClip.cropTop,
                        cropRight = activeVideoClip.cropRight,
                        cropBottom = activeVideoClip.cropBottom,
                        showGradeOverlay = !isOriginalOnly,
                        effectiveGrade = effectiveGrade,
                        fusionResult = fusionResult,
                        activeEffects = activeEffects,
                        transitionEval = transitionEval
                    )
                    ViewerLabelBadge("V2 • ${viewer2Node?.label ?: "Media Out"}", Modifier.align(Alignment.TopCenter).padding(top = 8.dp))
                }
            }
        } else {
            val totalScaleX = (clipTransform?.scale ?: 1f) * (clipTransform?.scaleX ?: 1f) * fusionResult.scale * transitionEval.scaleX *
                if (activeVideoClip.flipH) -1f else 1f
            val totalScaleY = (clipTransform?.scale ?: 1f) * (clipTransform?.scaleY ?: 1f) * fusionResult.scale * transitionEval.scaleY *
                if (activeVideoClip.flipV) -1f else 1f
            val totalRotation = (clipTransform?.rotationDeg ?: 0f) + fusionResult.rotationDeg + transitionEval.rotationDeg
            val totalAlpha = ((clipTransform?.opacity ?: 1f) * fusionResult.opacity * transitionEval.alpha).coerceIn(0.05f, 1f)
            val totalShiftX = ((clipTransform?.posX ?: 0f) * 180f) + fusionResult.offsetX + transitionEval.translateXFrac * 360f + transitionEval.glitchShiftPx
            val totalShiftY = ((clipTransform?.posY ?: 0f) * 180f) + fusionResult.offsetY + transitionEval.translateYFrac * 260f

            PreviewMediaSurface(
                activeVideoClipIsImage = activeVideoClip.isImage,
                isPlaying = isPlaying,
                mediaPath = activeVideoClip.mediaPath,
                title = activeVideoClip.title,
                videoPlayer = videoPlayer,
                rawFrameBitmap = rawFrameBitmap,
                sourceFrameId = rawFrameId,
                playheadMs = playheadMs,
                previewQuality = project.previewQuality,
                isActivelyGrading = isActivelyGrading,
                colorCompareMode = colorCompareMode,
                splitScreenPosition = splitScreenPosition,
                colorFilter = colorFilter,
                totalScaleX = totalScaleX * previewZoom,
                totalScaleY = totalScaleY * previewZoom,
                totalRotation = totalRotation,
                rotationYDeg = transitionEval.rotationYDeg,
                totalAlpha = totalAlpha,
                totalShiftX = totalShiftX + previewPan.x,
                totalShiftY = totalShiftY + previewPan.y,
                blurDp = blurDp,
                cropLeft = activeVideoClip.cropLeft,
                cropTop = activeVideoClip.cropTop,
                cropRight = activeVideoClip.cropRight,
                cropBottom = activeVideoClip.cropBottom,
                fitMode = fitMode,
                showGradeOverlay = !isOriginalOnly,
                effectiveGrade = effectiveGrade,
                fusionResult = fusionResult,
                activeEffects = activeEffects,
                transitionEval = transitionEval
            )

            // Centralized Interactive Viewer Overlay (Transform, Crop, Qualifier, Delta Keyer, Magic Mask, Brush, Power Window, Tracker)
            if (viewerHost != null) {
                InteractiveViewerOverlay(
                    viewerState = viewerHost.viewerState,
                    viewerManager = viewerHost.viewerManager,
                    selectedClip = viewerHost.selectedClip ?: activeVideoClip,
                    colorGrade = effectiveGrade,
                    previewZoom = previewZoom,
                    previewPan = previewPan,
                    onTransformDelta = viewerHost.onTransformDelta,
                    onResetTransform = viewerHost.onResetTransform,
                    onUpdateCrop = viewerHost.onUpdateCrop,
                    onResetCrop = viewerHost.onResetCrop,
                    onSampleQualifierAt = viewerHost.onSampleQualifierAt,
                    onToggleQualifierMatte = viewerHost.onToggleQualifierMatte,
                    onSampleDeltaKeyerAt = viewerHost.onSampleDeltaKeyerAt,
                    onApplyDeltaKeyerPreset = viewerHost.onApplyDeltaKeyerPreset,
                    onToggleDeltaKeyerMatte = viewerHost.onToggleDeltaKeyerMatte,
                    onCommitMagicMaskStroke = viewerHost.onCommitMagicMaskStroke,
                    onAutoMagicMask = viewerHost.onAutoMagicMask,
                    onClearMagicMask = viewerHost.onClearMagicMask,
                    onToggleMagicMaskInvert = viewerHost.onToggleMagicMaskInvert,
                    onUpdatePowerWindow = viewerHost.onUpdatePowerWindow,
                    onUpdateTrackerPoint = viewerHost.onUpdateTrackerPoint,
                    onRunMotionTrack = viewerHost.onRunMotionTrack,
                    modifier = Modifier.fillMaxSize()
                )
            }

            // Eyedropper tap sampling overlay for Secondary HSL Qualifier
            if (eyedropperActive && onEyedropperSample != null) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .border(2.dp, RkProGold, RoundedCornerShape(16.dp))
                        .pointerInput(eyedropperActive) {
                            detectTapGestures { offset ->
                                val u = (offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                                val v = (offset.y / size.height.coerceAtLeast(1)).coerceIn(0f, 1f)
                                onEyedropperSample(u, v)
                            }
                        }
                        .testTag("preview_eyedropper_overlay")
                ) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = RkBackground.copy(alpha = 0.88f),
                        border = BorderStroke(1.dp, RkProGold),
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = 10.dp)
                    ) {
                        Text(
                            text = "EYEDROPPER ACTIVE • TAP FRAME TO PICK COLOR",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = RkProGold,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            // CapCut-style Direct Manipulation Handles Overlay for Selected Clip
            if (directTransformEnabled && onDirectTransformDrag != null) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(32.dp)
                        .border(1.5.dp, RkNeonRed, RoundedCornerShape(8.dp))
                        .pointerInput(activeVideoClip.id) {
                            detectDragGestures { change, drag ->
                                change.consume()
                                val w = size.width.coerceAtLeast(1).toFloat()
                                val h = size.height.coerceAtLeast(1).toFloat()
                                onDirectTransformDrag(drag.x / w, drag.y / h)
                            }
                        }
                        .testTag("preview_direct_transform_box")
                ) {
                    // Top Rotation Handle
                    Surface(
                        shape = CircleShape,
                        color = RkPrimaryRed,
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .offset(y = (-12).dp)
                            .size(26.dp)
                            .pointerInput(activeVideoClip.id) {
                                detectDragGestures { change, drag ->
                                    change.consume()
                                    onDirectTransformRotate?.invoke(drag.x * 0.45f)
                                }
                            }
                            .testTag("preview_rotate_handle")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.Filled.RotateRight, "Rotate clip", tint = Color.White, modifier = Modifier.size(15.dp))
                        }
                    }

                    // Bottom-Right Scale Handle
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = RkPrimaryRed,
                        border = BorderStroke(1.dp, Color.White),
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .offset(x = 8.dp, y = 8.dp)
                            .size(26.dp)
                            .pointerInput(activeVideoClip.id) {
                                detectDragGestures { change, drag ->
                                    change.consume()
                                    val delta = (drag.x + drag.y) * 0.004f
                                    onDirectTransformScale?.invoke(1f + delta)
                                }
                            }
                            .testTag("preview_scale_handle")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text("⤢", color = Color.White, fontSize = 12.sp)
                        }
                    }
                }
            }

            // Interactive Split-Screen Before/After Wipe Overlay (rendered natively in OpenGL ES shader!)
            if (colorCompareMode == ColorCompareMode.SPLIT_SCREEN) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(Unit) {
                            detectHorizontalDragGestures { change, _ ->
                                change.consume()
                                val frac = (change.position.x / size.width.coerceAtLeast(1)).coerceIn(0.08f, 0.92f)
                                onSplitPositionChange(frac)
                            }
                        }
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val splitX = size.width * splitScreenPosition
                        drawLine(
                            color = RkNeonRed,
                            start = Offset(splitX, 0f),
                            end = Offset(splitX, size.height),
                            strokeWidth = 3f
                        )
                        drawCircle(color = RkNeonRed, radius = 14f, center = Offset(splitX, size.height * 0.5f))
                        drawCircle(color = Color.White, radius = 6f, center = Offset(splitX, size.height * 0.5f))
                    }
                    Row(
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ViewerLabelBadge("ORIGINAL")
                        ViewerLabelBadge("GRADED")
                    }
                }
            }

            // Multi-Layer Composited Secondary Video, PiP, Image, Transparent PNG & Sticker Overlays (sorted strictly bottom-to-top by Z-order)
            activeOverlayLayers.forEach { layer ->
                MultitrackOverlayLayerView(
                    layer = layer,
                    playheadMs = playheadMs,
                    frameStepMs = frameStepMs,
                    isPlaying = isPlaying,
                    previewZoom = previewZoom,
                    previewPan = previewPan,
                    modifier = Modifier.fillMaxSize()
                )
            }

            // Active Text & Subtitle Track Titles & Captions (sorted bottom-to-top by Z-order)
            activeTextLayers.forEach { layer ->
                val tc = layer.clip
                val style = tc.textStyle ?: return@forEach
                val isSubtitle = tc.trackType == TrackType.SUBTITLE.name
                val relFrac = ((playheadMs - tc.startMs).toFloat() / tc.durationMs.coerceAtLeast(300L)).coerceIn(0f, 1f)
                val anim = runCatching { TextAnimationPreset.valueOf(style.animation) }.getOrDefault(TextAnimationPreset.NONE)
                val displayText = if (anim == TextAnimationPreset.TYPEWRITER) {
                    val chars = (style.content.length * (relFrac * 2.5f).coerceIn(0.1f, 1f)).roundToInt()
                    style.content.take(chars.coerceAtLeast(1))
                } else style.content

                val animAlpha = if (anim == TextAnimationPreset.FADE) (relFrac * 3f).coerceIn(0.15f, 1f) else 1f
                val animScale = if (anim == TextAnimationPreset.POP) (0.75f + 0.25f * (relFrac * 4f).coerceIn(0f, 1f)) else 1f
                val animSlideY = if (anim == TextAnimationPreset.SLIDE_UP) (1f - (relFrac * 3.5f).coerceIn(0f, 1f)) * 40f else 0f

                val fontFam = when (style.fontName) {
                    "JetBrains Mono" -> JetBrainsMonoFontFamily
                    "Inter" -> InterFontFamily
                    else -> SpaceGroteskFontFamily
                }
                val resolvedOffsetY = if (isSubtitle && tc.offsetY == 0f) 0.58f else tc.offsetY

                Box(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .offset {
                            IntOffset(
                                (tc.offsetX * 150f).roundToInt(),
                                (resolvedOffsetY * 180f + animSlideY).roundToInt()
                            )
                        }
                        .graphicsLayer {
                            scaleX = animScale * tc.scale
                            scaleY = animScale * tc.scale
                            rotationZ = tc.rotationDeg
                            alpha = animAlpha * tc.opacity
                        }
                        .background(
                            if (isSubtitle && style.backgroundArgb == 0x66000000L) Color(0xBB08080CL)
                            else Color(style.backgroundArgb),
                            RoundedCornerShape(8.dp)
                        )
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = displayText,
                        color = Color(style.colorArgb),
                        fontFamily = fontFam,
                        fontSize = style.fontSizeSp.sp,
                        fontWeight = if (style.bold) FontWeight.Bold else FontWeight.Normal,
                        letterSpacing = style.letterSpacing.sp,
                        textAlign = when (style.alignment) {
                            "LEFT" -> TextAlign.Start
                            "RIGHT" -> TextAlign.End
                            else -> TextAlign.Center
                        }
                    )
                }
            }

            // Fusion Text+ Node Output Overlay
            fusionResult.overlayText?.takeIf { it.isNotBlank() }?.let { fText ->
                Text(
                    text = fText,
                    color = Color(fusionResult.overlayTextColorArgb),
                    fontFamily = SpaceGroteskFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = (22f * fusionResult.overlayTextScale).sp,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 42.dp)
                        .background(RkBackground.copy(alpha = 0.55f), RoundedCornerShape(8.dp))
                        .padding(horizontal = 12.dp, vertical = 4.dp)
                )
            }

            if (colorCompareMode == ColorCompareMode.BEFORE_AFTER) {
                ViewerLabelBadge(
                    "ORIGINAL (BEFORE)",
                    Modifier.align(Alignment.TopCenter).padding(top = 10.dp)
                )
            }
        }

        // Top-Left: Aspect Ratio & Preview Quality Selectors
        Row(
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(8.dp),
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Box {
                Surface(
                    onClick = { aspectMenuOpen = true },
                    shape = RoundedCornerShape(8.dp),
                    color = RkBackground.copy(alpha = 0.74f),
                    border = BorderStroke(1.dp, RkBorder)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(project.aspectRatio, style = MaterialTheme.typography.labelSmall, color = RkTextPrimary)
                        Icon(Icons.Filled.KeyboardArrowDown, null, tint = RkTextSecondary, modifier = Modifier.size(13.dp))
                    }
                }
                DropdownMenu(
                    expanded = aspectMenuOpen,
                    onDismissRequest = { aspectMenuOpen = false },
                    modifier = Modifier.background(RkPanelElevated)
                ) {
                    AspectRatioOption.entries.forEach { opt ->
                        DropdownMenuItem(
                            text = { Text(opt.label, color = RkTextPrimary) },
                            onClick = { aspectMenuOpen = false; onAspectSelected(opt.label) }
                        )
                    }
                }
            }

            Box {
                Surface(
                    onClick = { qualityMenuOpen = true },
                    shape = RoundedCornerShape(8.dp),
                    color = RkBackground.copy(alpha = 0.74f),
                    border = BorderStroke(1.dp, RkBorder)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(project.previewQuality, style = MaterialTheme.typography.labelSmall, color = RkSoftRed)
                        Icon(Icons.Filled.KeyboardArrowDown, null, tint = RkTextSecondary, modifier = Modifier.size(13.dp))
                    }
                }
                DropdownMenu(
                    expanded = qualityMenuOpen,
                    onDismissRequest = { qualityMenuOpen = false },
                    modifier = Modifier.background(RkPanelElevated)
                ) {
                    PreviewQuality.entries.forEach { q ->
                        DropdownMenuItem(
                            text = { Text(q.label, color = RkTextPrimary) },
                            onClick = { qualityMenuOpen = false; onPreviewQualitySelected(q.label) }
                        )
                    }
                }
            }
        }

        // Top-Right: Fit Mode, Direct Transform, Detach PiP & Resolution
        Row(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(8.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Fit Mode Dropdown
            Box {
                Surface(
                    onClick = { fitMenuOpen = true },
                    shape = RoundedCornerShape(8.dp),
                    color = RkBackground.copy(alpha = 0.74f),
                    border = BorderStroke(1.dp, RkBorder),
                    modifier = Modifier.testTag("preview_fit_mode_button")
                ) {
                    Text(
                        text = fitMode.label,
                        style = MaterialTheme.typography.labelSmall,
                        color = RkTextPrimary,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp)
                    )
                }
                DropdownMenu(
                    expanded = fitMenuOpen,
                    onDismissRequest = { fitMenuOpen = false },
                    modifier = Modifier.background(RkPanelElevated)
                ) {
                    PreviewFitMode.entries.forEach { mode ->
                        DropdownMenuItem(
                            text = { Text(mode.label, color = RkTextPrimary) },
                            onClick = { fitMenuOpen = false; fitMode = mode }
                        )
                    }
                }
            }

            if (onDirectTransformDrag != null && activeVideoClip != null) {
                Surface(
                    onClick = { directTransformEnabled = !directTransformEnabled },
                    shape = RoundedCornerShape(8.dp),
                    color = if (directTransformEnabled) RkPrimaryRed else RkBackground.copy(alpha = 0.74f),
                    border = BorderStroke(1.dp, if (directTransformEnabled) RkNeonRed else RkBorder),
                    modifier = Modifier.testTag("preview_direct_transform_toggle")
                ) {
                    Icon(
                        Icons.Filled.OpenWith,
                        contentDescription = "Direct clip transform handles",
                        tint = Color.White,
                        modifier = Modifier.padding(5.dp).size(14.dp)
                    )
                }
            }

            if (onTogglePerfOverlay != null) {
                Surface(
                    onClick = onTogglePerfOverlay,
                    shape = RoundedCornerShape(8.dp),
                    color = if (showPerfOverlay) RkDeepRedGlow else RkBackground.copy(alpha = 0.74f),
                    border = BorderStroke(1.dp, if (showPerfOverlay) RkNeonRed else RkBorder),
                    modifier = Modifier.testTag("preview_perf_hud_toggle")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Icon(
                            Icons.Filled.Speed,
                            contentDescription = "Toggle GPU performance overlay",
                            tint = if (showPerfOverlay) RkNeonRed else RkTextSecondary,
                            modifier = Modifier.size(13.dp)
                        )
                        Text(
                            text = if (perfStats.previewFps > 0.5f) "${perfStats.previewFps.roundToInt()}" else "GPU",
                            fontSize = 9.5.sp,
                            fontFamily = JetBrainsMonoFontFamily,
                            color = if (showPerfOverlay) RkTextPrimary else RkTextSecondary
                        )
                    }
                }
            }

            if (onDetachFloating != null && !fullscreen) {
                Surface(
                    onClick = onDetachFloating,
                    shape = RoundedCornerShape(8.dp),
                    color = RkBackground.copy(alpha = 0.74f),
                    border = BorderStroke(1.dp, RkBorder),
                    modifier = Modifier.testTag("preview_detach_pip_button")
                ) {
                    Icon(
                        Icons.Filled.PictureInPictureAlt,
                        contentDescription = "Detach preview to floating PiP",
                        tint = RkSoftRed,
                        modifier = Modifier.padding(5.dp).size(14.dp)
                    )
                }
            }

            Box {
                Surface(
                    onClick = { resMenuOpen = true },
                    shape = RoundedCornerShape(8.dp),
                    color = RkBackground.copy(alpha = 0.76f),
                    border = BorderStroke(1.dp, RkBorder),
                    modifier = Modifier.testTag("preview_resolution_selector")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(project.resolution, style = MaterialTheme.typography.labelSmall, color = RkTextPrimary)
                        Icon(Icons.Filled.KeyboardArrowDown, null, tint = RkTextSecondary, modifier = Modifier.size(13.dp))
                    }
                }
                DropdownMenu(
                    expanded = resMenuOpen,
                    onDismissRequest = { resMenuOpen = false },
                    modifier = Modifier.background(RkPanelElevated)
                ) {
                    ResolutionPreset.entries.forEach { preset ->
                        DropdownMenuItem(
                            text = { Text(preset.label, color = RkTextPrimary) },
                            onClick = { resMenuOpen = false; onResolutionSelected(preset.label) }
                        )
                    }
                }
            }
        }

        // Developer GPU Performance Monitoring Overlay HUD
        if (showPerfOverlay) {
            PerformanceMetricsOverlay(
                stats = perfStats,
                qualityLabel = project.previewQuality,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(start = 8.dp, top = 40.dp)
            )
        }

        // Centered Glassmorphic Play / Pause Button (hidden while interactive viewer tool is actively drawing/manipulating)
        if (viewerHost == null || viewerHost.viewerState.activeMode == ViewerToolMode.SELECT) {
            Surface(
                onClick = onTogglePlay,
                shape = CircleShape,
                color = RkBackground.copy(alpha = 0.56f),
                border = BorderStroke(1.dp, RkTextPrimary.copy(alpha = 0.35f)),
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(48.dp)
                    .testTag("preview_play_pause_button")
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                        contentDescription = stringResource(if (isPlaying) R.string.cd_pause else R.string.cd_play),
                        tint = RkTextPrimary,
                        modifier = Modifier.size(26.dp)
                    )
                }
            }
        }

        // Draggable 10-Button Viewer Floating Toolbar anchored near lower-left of Preview Window
        if (viewerHost != null) {
            ViewerFloatingToolbar(
                viewerState = viewerHost.viewerState,
                viewerManager = viewerHost.viewerManager,
                onOpenEffectsLibrary = viewerHost.onOpenEffectsLibrary,
                onActivateModeWithAutoEnable = viewerHost.onActivateModeWithAutoEnable,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(start = 8.dp, bottom = 34.dp, end = 8.dp)
            )
        }

        // Bottom-Left Live Timecode Readout
        Surface(
            shape = RoundedCornerShape(8.dp),
            color = RkBackground.copy(alpha = 0.74f),
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(8.dp)
        ) {
            Text(
                text = "${formatTimecode(playheadMs, project.frameRate)} / ${formatTimecode(project.totalDurationMs, project.frameRate)}",
                style = MaterialTheme.typography.labelSmall,
                fontFamily = JetBrainsMonoFontFamily,
                color = RkTextPrimary,
                modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
            )
        }

        // Bottom-Right: Zoom Controls + Fullscreen Button
        Row(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(8.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = RkBackground.copy(alpha = 0.74f),
                border = BorderStroke(1.dp, RkBorder)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .clickable {
                                previewZoom = (previewZoom - 0.25f).coerceAtLeast(0.5f)
                                if (previewZoom <= 1f) previewPan = Offset.Zero
                            }
                            .padding(horizontal = 5.dp, vertical = 4.dp)
                            .testTag("preview_zoom_out")
                    ) {
                        Icon(Icons.Filled.ZoomOut, "Zoom out preview", tint = RkTextSecondary, modifier = Modifier.size(14.dp))
                    }
                    Text(
                        text = "${(previewZoom * 100).roundToInt()}%",
                        fontSize = 10.sp,
                        fontFamily = JetBrainsMonoFontFamily,
                        color = RkTextPrimary,
                        modifier = Modifier
                            .clickable {
                                previewZoom = 1f
                                previewPan = Offset.Zero
                            }
                            .padding(horizontal = 3.dp)
                            .testTag("preview_zoom_reset")
                    )
                    Box(
                        modifier = Modifier
                            .clickable { previewZoom = (previewZoom + 0.25f).coerceAtMost(4f) }
                            .padding(horizontal = 5.dp, vertical = 4.dp)
                            .testTag("preview_zoom_in")
                    ) {
                        Icon(Icons.Filled.ZoomIn, "Zoom in preview", tint = RkTextSecondary, modifier = Modifier.size(14.dp))
                    }
                }
            }

            Surface(
                onClick = onToggleFullscreen,
                shape = RoundedCornerShape(8.dp),
                color = RkBackground.copy(alpha = 0.72f),
                border = BorderStroke(1.dp, RkBorder),
                modifier = Modifier
                    .size(32.dp)
                    .testTag("preview_fullscreen_button")
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = if (fullscreen) Icons.Filled.FullscreenExit else Icons.Filled.Fullscreen,
                        contentDescription = stringResource(R.string.cd_fullscreen),
                        tint = RkTextPrimary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun ViewerLabelBadge(text: String, modifier: Modifier = Modifier) {
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = RkBackground.copy(alpha = 0.82f),
        border = BorderStroke(1.dp, RkNeonRed.copy(0.75f)),
        modifier = modifier
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = RkSoftRed,
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
        )
    }
}

@Composable
private fun PerformanceMetricsOverlay(
    stats: ColorPerformanceStats,
    qualityLabel: String,
    modifier: Modifier = Modifier
) {
    val fpsInt = stats.previewFps.roundToInt()
    val fpsColor = when {
        fpsInt >= 50 -> RkSuccess
        fpsInt >= 30 -> RkWarning
        fpsInt > 0 -> RkNeonRed
        else -> RkTextSecondary
    }
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = Color(0xD908080C),
        border = BorderStroke(1.dp, RkNeonRed.copy(alpha = 0.55f)),
        modifier = modifier.testTag("preview_perf_metrics_overlay")
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "$fpsInt FPS",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = JetBrainsMonoFontFamily,
                    color = fpsColor
                )
                Text(
                    text = stats.rendererBackend,
                    fontSize = 9.5.sp,
                    fontFamily = JetBrainsMonoFontFamily,
                    color = RkSoftRed
                )
                if (stats.isInteractiveMode) {
                    Text(
                        text = "INT ${(stats.renderScale * 100).roundToInt()}%",
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = JetBrainsMonoFontFamily,
                        color = RkProGold
                    )
                }
            }
            Text(
                text = "Render ${"%.1f".format(stats.renderTimeMs)}ms • GPU ${"%.1f".format(stats.gpuTimeMs)}ms • Lat ${"%.1f".format(stats.frameLatencyMs)}ms",
                fontSize = 9.sp,
                fontFamily = JetBrainsMonoFontFamily,
                color = RkTextPrimary
            )
            Text(
                text = "Res ${stats.previewWidth}×${stats.previewHeight} ($qualityLabel) • Drop ${stats.droppedFrames} • Coal ${stats.supersededRequests}",
                fontSize = 9.sp,
                fontFamily = JetBrainsMonoFontFamily,
                color = RkTextSecondary
            )
            Text(
                text = "RAM ${"%.0f".format(stats.memoryUsedMb)}MB (Cache ${"%.1f".format(stats.cacheUsedMb)}MB) • Thermal ${stats.thermalLabel}",
                fontSize = 9.sp,
                fontFamily = JetBrainsMonoFontFamily,
                color = RkTextSecondary
            )
            Text(
                text = "Fast Uniforms ${stats.uniformOnlyFrames} • CurveTex ${stats.curveUploads} • LUT3D ${stats.lutUploads}",
                fontSize = 8.5.sp,
                fontFamily = JetBrainsMonoFontFamily,
                color = RkTextSecondary.copy(alpha = 0.85f)
            )
        }
    }
}

@OptIn(UnstableApi::class)
@Composable
private fun PreviewMediaSurface(
    activeVideoClipIsImage: Boolean,
    isPlaying: Boolean,
    mediaPath: String,
    title: String,
    videoPlayer: ExoPlayer,
    rawFrameBitmap: Bitmap?,
    sourceFrameId: String,
    playheadMs: Long,
    previewQuality: String,
    isActivelyGrading: Boolean,
    colorCompareMode: ColorCompareMode,
    splitScreenPosition: Float,
    colorFilter: androidx.compose.ui.graphics.ColorFilter?,
    totalScaleX: Float,
    totalScaleY: Float,
    totalRotation: Float,
    rotationYDeg: Float,
    totalAlpha: Float,
    totalShiftX: Float,
    totalShiftY: Float,
    blurDp: Float,
    cropLeft: Float = 0f,
    cropTop: Float = 0f,
    cropRight: Float = 1f,
    cropBottom: Float = 1f,
    fitMode: PreviewFitMode = PreviewFitMode.FIT_SCREEN,
    showGradeOverlay: Boolean,
    effectiveGrade: ColorGradeState,
    fusionResult: EvaluatedFusionResult,
    activeEffects: List<AppliedEffectInstance>,
    transitionEval: EvaluatedTransitionFrame
) {
    val composeScale = when (fitMode) {
        PreviewFitMode.FIT_SCREEN -> ContentScale.Fit
        PreviewFitMode.FIT_WIDTH -> ContentScale.FillWidth
        PreviewFitMode.FIT_HEIGHT -> ContentScale.FillHeight
        PreviewFitMode.ORIGINAL -> ContentScale.None
    }
    val exoResizeMode = when (fitMode) {
        PreviewFitMode.FIT_SCREEN -> AspectRatioFrameLayout.RESIZE_MODE_FIT
        PreviewFitMode.FIT_WIDTH -> AspectRatioFrameLayout.RESIZE_MODE_FIXED_WIDTH
        PreviewFitMode.FIT_HEIGHT -> AspectRatioFrameLayout.RESIZE_MODE_FIXED_HEIGHT
        PreviewFitMode.ORIGINAL -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer {
                scaleX = totalScaleX
                scaleY = totalScaleY
                rotationZ = totalRotation
                rotationY = rotationYDeg
                alpha = totalAlpha
                translationX = totalShiftX
                translationY = totalShiftY
                cameraDistance = 12f * density
            }
            .then(if (blurDp > 0.5f) Modifier.blur(blurDp.dp) else Modifier)
    ) {
        val useGpuStillRenderer = (activeVideoClipIsImage || !isPlaying) && rawFrameBitmap != null && !rawFrameBitmap.isRecycled

        if (!activeVideoClipIsImage && !useGpuStillRenderer) {
            // Live GPU-graded ExoPlayer surface (RKeidtColorGlEffect attached via setVideoEffects!)
            AndroidView(
                factory = { ctx ->
                    PlayerView(ctx).apply {
                        player = videoPlayer
                        useController = false
                        resizeMode = exoResizeMode
                        layoutParams = ViewGroup.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT
                        )
                    }
                },
                update = { view ->
                    if (view.player !== videoPlayer) view.player = videoPlayer
                    if (view.resizeMode != exoResizeMode) view.resizeMode = exoResizeMode
                },
                modifier = Modifier.fillMaxSize()
            )
        } else if (useGpuStillRenderer && rawFrameBitmap != null) {
            // Hardware-accelerated OpenGL ES 2.0 real-time color grading surface for paused video & stills!
            // Runs the exact same shader as ExoPlayer & Transformer export with Choreographer vsync + adaptive FBO scaling.
            RKeidtGpuColorPreviewView(
                sourceBitmap = rawFrameBitmap,
                sourceFrameId = sourceFrameId,
                grade = effectiveGrade,
                compareMode = colorCompareMode,
                splitPosition = splitScreenPosition,
                playheadMs = playheadMs,
                previewQuality = previewQuality,
                isActivelyGrading = isActivelyGrading,
                fitMode = fitMode,
                cropLeft = cropLeft,
                cropTop = cropTop,
                cropRight = cropRight,
                cropBottom = cropBottom,
                modifier = Modifier.fillMaxSize()
            )
        } else if (activeVideoClipIsImage) {
            Image(
                painter = rememberAsyncImagePainter(File(mediaPath)),
                contentDescription = title,
                contentScale = composeScale,
                colorFilter = colorFilter,
                modifier = Modifier.fillMaxSize()
            )
        }

        if (showGradeOverlay) {
            StackedEffectsVisualOverlay(
                effects = activeEffects,
                fusion = fusionResult,
                transitionEval = transitionEval,
                effectiveGrade = effectiveGrade
            )
        }
    }
}

@Composable
internal fun StackedEffectsVisualOverlay(
    effects: List<AppliedEffectInstance>,
    fusion: EvaluatedFusionResult,
    transitionEval: EvaluatedTransitionFrame,
    effectiveGrade: ColorGradeState
) {
    Canvas(modifier = Modifier.fillMaxSize()) {
        effects.filter { it.enabled }.forEach { fx ->
            val kernel = EffectsRegistry.findById(fx.effectId)?.kernel ?: return@forEach
            val a = fx.intensity.coerceIn(0.05f, 1f)
            when (kernel) {
                EffectRenderKernel.VIGNETTE, EffectRenderKernel.CINEMATIC_BLUR -> {
                    drawRect(
                        brush = Brush.radialGradient(
                            colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.8f * a)),
                            radius = size.maxDimension * (0.72f - fx.param1 * 0.25f)
                        )
                    )
                }
                EffectRenderKernel.ANAMORPHIC_LOOK -> {
                    val barH = size.height * (0.06f + fx.param1 * 0.09f) * a
                    drawRect(Color.Black, size = Size(size.width, barH))
                    drawRect(Color.Black, topLeft = Offset(0f, size.height - barH), size = Size(size.width, barH))
                    drawLine(
                        color = Color(0xFF38BDF8).copy(alpha = 0.22f * a),
                        start = Offset(0f, size.height * 0.5f),
                        end = Offset(size.width, size.height * 0.5f),
                        strokeWidth = 6f * a
                    )
                }
                EffectRenderKernel.GLOW, EffectRenderKernel.BLOOM, EffectRenderKernel.CINEMATIC_GLOW, EffectRenderKernel.NEON_GLOW, EffectRenderKernel.FILM_HALATION -> {
                    val glowCol = if (kernel == EffectRenderKernel.NEON_GLOW || kernel == EffectRenderKernel.FILM_HALATION) {
                        Color(0xFFFF1744)
                    } else Color(0xFFFFD180)
                    drawRect(
                        brush = Brush.radialGradient(
                            colors = listOf(glowCol.copy(alpha = 0.26f * a), Color.Transparent),
                            radius = size.maxDimension * (0.45f + fx.param1 * 0.35f)
                        )
                    )
                }
                EffectRenderKernel.LIGHT_LEAKS, EffectRenderKernel.FILM_BURN, EffectRenderKernel.LIGHT_RAYS, EffectRenderKernel.LENS_FLARE, EffectRenderKernel.LIGHT_STREAKS -> {
                    drawRect(
                        brush = Brush.linearGradient(
                            colors = listOf(Color(0xFFFF5500).copy(alpha = 0.34f * a), Color.Transparent, Color(0xFFFFB300).copy(alpha = 0.18f * a))
                        )
                    )
                }
                EffectRenderKernel.FLASH -> {
                    drawRect(Color.White.copy(alpha = 0.38f * a))
                }
                EffectRenderKernel.VHS, EffectRenderKernel.SCANLINES, EffectRenderKernel.CRT_MONITOR, EffectRenderKernel.SUPER8_RETRO, EffectRenderKernel.FILM_GRAIN, EffectRenderKernel.FILM_DAMAGE, EffectRenderKernel.DIGITAL_NOISE -> {
                    var y = 0f
                    val step = (14f - fx.param1 * 8f).coerceAtLeast(4f)
                    while (y < size.height) {
                        drawLine(Color.White.copy(alpha = 0.08f * a), Offset(0f, y), Offset(size.width, y), 1f)
                        y += step
                    }
                }
                EffectRenderKernel.RGB_SPLIT, EffectRenderKernel.CHROMATIC_ABERRATION, EffectRenderKernel.DIGITAL_GLITCH, EffectRenderKernel.SIGNAL_DISTORTION, EffectRenderKernel.CHROMATIC_PULSE, EffectRenderKernel.PRISM_SHIFT, EffectRenderKernel.CYBER_PULSE -> {
                    val shift = 10f * a * (0.4f + fx.param1)
                    drawRect(Color.Red.copy(alpha = 0.14f * a), topLeft = Offset(-shift, 0f))
                    drawRect(Color.Cyan.copy(alpha = 0.14f * a), topLeft = Offset(shift, 0f))
                }
                EffectRenderKernel.NEON_OUTLINE -> {
                    drawRect(
                        color = Color(0xFFFF102A).copy(alpha = 0.35f * a),
                        style = Stroke(width = 4f + 4f * a)
                    )
                }
                EffectRenderKernel.BACKGROUND_DIM, EffectRenderKernel.BACKGROUND_REPLACE -> {
                    drawRect(
                        brush = Brush.radialGradient(
                            colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.72f * a)),
                            radius = size.minDimension * (0.58f - fx.param2 * 0.15f)
                        )
                    )
                }
                EffectRenderKernel.SPEED_LINES, EffectRenderKernel.MOTION_TRAIL -> {
                    val cx = size.width * 0.5f
                    val cy = size.height * 0.5f
                    for (i in 0 until 16) {
                        val angle = (i * 22.5f) * (Math.PI / 180.0)
                        val r0 = size.minDimension * 0.34f
                        val r1 = size.maxDimension * 0.72f
                        drawLine(
                            color = Color.White.copy(alpha = 0.22f * a),
                            start = Offset(cx + (kotlin.math.cos(angle) * r0).toFloat(), cy + (kotlin.math.sin(angle) * r0).toFloat()),
                            end = Offset(cx + (kotlin.math.cos(angle) * r1).toFloat(), cy + (kotlin.math.sin(angle) * r1).toFloat()),
                            strokeWidth = 2f
                        )
                    }
                }
                EffectRenderKernel.FISHEYE, EffectRenderKernel.LENS_DISTORTION, EffectRenderKernel.WAVE, EffectRenderKernel.RIPPLE, EffectRenderKernel.TWIRL, EffectRenderKernel.WARP -> {
                    drawCircle(
                        color = Color.White.copy(alpha = 0.12f * a),
                        radius = size.minDimension * 0.42f,
                        style = Stroke(width = 2f)
                    )
                }
                else -> Unit
            }
        }

        // Fusion Masks, Keying, Lens Flare
        if (fusion.maskVignette > 0.05f) {
            drawRect(
                brush = Brush.radialGradient(
                    listOf(Color.Transparent, Color.Black.copy(alpha = (fusion.maskVignette * 0.85f).coerceIn(0f, 0.9f))),
                    radius = size.maxDimension * (0.75f - fusion.maskVignette * 0.3f)
                )
            )
        }
        if (fusion.lensFlareIntensity > 0.05f) {
            drawCircle(
                brush = Brush.radialGradient(
                    listOf(Color(0xFFFFD54F).copy(alpha = 0.35f * fusion.lensFlareIntensity), Color.Transparent),
                    center = Offset(size.width * 0.72f, size.height * 0.28f),
                    radius = size.minDimension * 0.45f
                ),
                center = Offset(size.width * 0.72f, size.height * 0.28f),
                radius = size.minDimension * 0.45f
            )
        }
        if (fusion.chromaKeyStrength > 0.05f) {
            drawRect(Color(0xFF00FF66).copy(alpha = 0.08f * fusion.chromaKeyStrength))
        }

        // Color Page Power Window accurate wireframe guide (Circle / Rectangle / Linear / Polygon / Custom Mask)
        val pwState = effectiveGrade.powerWindow
        val pw = runCatching { PowerWindowType.valueOf(pwState.type) }.getOrDefault(PowerWindowType.NONE)
        if (pw != PowerWindowType.NONE && !effectiveGrade.bypassAll) {
            val cx = size.width * pwState.centerX
            val cy = size.height * pwState.centerY
            val rw = size.width * (pwState.width * 0.5f)
            val rh = size.height * (pwState.height * 0.5f)
            when (pw) {
                PowerWindowType.CIRCLE -> {
                    drawOval(
                        color = RkNeonRed.copy(alpha = 0.65f),
                        topLeft = Offset(cx - rw, cy - rh),
                        size = Size(rw * 2f, rh * 2f),
                        style = Stroke(width = 2f)
                    )
                }
                PowerWindowType.RECTANGLE -> {
                    drawRect(
                        color = RkNeonRed.copy(alpha = 0.65f),
                        topLeft = Offset(cx - rw, cy - rh),
                        size = Size(rw * 2f, rh * 2f),
                        style = Stroke(width = 2f)
                    )
                }
                PowerWindowType.LINEAR -> {
                    drawLine(
                        color = RkNeonRed.copy(alpha = 0.75f),
                        start = Offset(0f, cy),
                        end = Offset(size.width, cy),
                        strokeWidth = 2.2f
                    )
                }
                PowerWindowType.POLYGON, PowerWindowType.CUSTOM_MASK -> {
                    val path = androidx.compose.ui.graphics.Path()
                    pwState.polygonPoints.forEachIndexed { idx, pt ->
                        val x = size.width * pt.x
                        val y = size.height * pt.y
                        if (idx == 0) path.moveTo(x, y) else path.lineTo(x, y)
                    }
                    path.close()
                    drawPath(path, color = RkNeonRed.copy(alpha = 0.7f), style = Stroke(width = 2f))
                }
                PowerWindowType.NONE -> Unit
            }
        }

        // Transition Visuals (Dip to Black, Flash White, Warm Light Leak, Wipe Reveal)
        if (transitionEval.dipBlackAlpha > 0.01f) {
            drawRect(Color.Black.copy(alpha = transitionEval.dipBlackAlpha.coerceIn(0f, 1f)))
        }
        if (transitionEval.flashWhiteAlpha > 0.01f) {
            drawRect(Color.White.copy(alpha = transitionEval.flashWhiteAlpha.coerceIn(0f, 1f)))
        }
        if (transitionEval.warmLeakAlpha > 0.01f) {
            drawRect(
                brush = Brush.horizontalGradient(
                    listOf(
                        Color(0xFFFF4500).copy(alpha = transitionEval.warmLeakAlpha * 0.7f),
                        Color(0xFFFFB300).copy(alpha = transitionEval.warmLeakAlpha * 0.45f),
                        Color.Transparent
                    )
                )
            )
        }
        if (transitionEval.wipeRevealFraction < 0.99f) {
            val coveredX = size.width * transitionEval.wipeRevealFraction
            drawRect(Color.Black, topLeft = Offset(coveredX, 0f), size = Size(size.width - coveredX, size.height))
        }
    }
}

@Composable
private fun MultitrackOverlayLayerView(
    layer: ResolvedVisualLayer,
    playheadMs: Long,
    frameStepMs: Long,
    isPlaying: Boolean,
    previewZoom: Float,
    previewPan: Offset,
    modifier: Modifier = Modifier
) {
    val ov = layer.clip
    val kf = remember(ov, playheadMs) { ColorAndScopeEngine.interpolateKeyframes(ov, playheadMs) }
    val blendMode = remember(ov.blendMode) {
        when (runCatching { BlendModeOption.valueOf(ov.blendMode) }.getOrDefault(BlendModeOption.NORMAL)) {
            BlendModeOption.SCREEN -> BlendMode.Screen
            BlendModeOption.MULTIPLY -> BlendMode.Multiply
            BlendModeOption.OVERLAY -> BlendMode.Overlay
            BlendModeOption.ADD -> BlendMode.Plus
            BlendModeOption.DARKEN -> BlendMode.Darken
            BlendModeOption.LIGHTEN -> BlendMode.Lighten
            BlendModeOption.DIFFERENCE -> BlendMode.Difference
            BlendModeOption.NORMAL -> BlendMode.SrcOver
        }
    }

    val cropShape = remember(ov.cropLeft, ov.cropTop, ov.cropRight, ov.cropBottom) {
        GenericShape { size, _ ->
            val l = (ov.cropLeft.coerceIn(0f, 0.95f)) * size.width
            val t = (ov.cropTop.coerceIn(0f, 0.95f)) * size.height
            val r = (ov.cropRight.coerceIn(0.05f, 1f)) * size.width
            val b = (ov.cropBottom.coerceIn(0.05f, 1f)) * size.height
            moveTo(l, t)
            lineTo(r, t)
            lineTo(r, b)
            lineTo(l, b)
            close()
        }
    }

    // Decode secondary video frames or image overlay bitmaps asynchronously on Dispatchers.IO with DecodedFrameCache
    var layerBitmap by remember(ov.id, ov.mediaPath) { mutableStateOf<Bitmap?>(null) }
    val bucketStep = if (isPlaying) 100L else frameStepMs.coerceAtLeast(16L)
    val relMs = (playheadMs - ov.startMs).coerceIn(0L, ov.durationMs)
    val srcTimeMs = if (ov.isImage) 0L else (ov.sourceTrimStartMs + relMs)
    val timeBucket = if (ov.isImage) 0L else (srcTimeMs / bucketStep)

    LaunchedEffect(ov.id, ov.mediaPath, ov.isImage, ov.stickerIcon, timeBucket) {
        if (ov.stickerIcon.isNotBlank() || ov.mediaPath.isBlank() || !File(ov.mediaPath).exists()) {
            layerBitmap = null
            return@LaunchedEffect
        }
        val cacheKey = "ov|${ov.id}|${ov.mediaPath}|$timeBucket"
        val cached = DecodedFrameCache.getFrame(cacheKey)
        if (cached != null && !cached.isRecycled) {
            layerBitmap = cached
            return@LaunchedEffect
        }
        val decoded = withContext(Dispatchers.IO) {
            runCatching {
                if (ov.isImage) {
                    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    BitmapFactory.decodeFile(ov.mediaPath, bounds)
                    val maxSrc = maxOf(bounds.outWidth, bounds.outHeight).coerceAtLeast(1)
                    var sample = 1
                    while (maxSrc / (sample * 2) >= 720) sample *= 2
                    val opts = BitmapFactory.Options().apply {
                        inSampleSize = sample
                        inPreferredConfig = Bitmap.Config.ARGB_8888
                    }
                    BitmapFactory.decodeFile(ov.mediaPath, opts)
                } else {
                    val retriever = MediaMetadataRetriever()
                    try {
                        retriever.setDataSource(ov.mediaPath)
                        val timeUs = srcTimeMs * 1000L
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                            retriever.getScaledFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, 640, 640)
                                ?: retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                                ?: retriever.getFrameAtTime(0L)
                        } else {
                            retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                                ?: retriever.getFrameAtTime(0L)
                        }
                    } finally {
                        runCatching { retriever.release() }
                    }
                }
            }.getOrNull()
        }
        if (decoded != null && !decoded.isRecycled) {
            DecodedFrameCache.putFrame(cacheKey, decoded)
            layerBitmap = decoded
        }
    }

    val isFullFrameSecondary = layer.role == VisualLayerRole.SECONDARY_VIDEO &&
        ov.scale == 1f && ov.offsetX == 0f && ov.offsetY == 0f

    Box(
        modifier = modifier
            .graphicsLayer {
                compositingStrategy = CompositingStrategy.Offscreen
                scaleX = kf.scale * kf.scaleX * previewZoom * if (ov.flipH) -1f else 1f
                scaleY = kf.scale * kf.scaleY * previewZoom * if (ov.flipV) -1f else 1f
                rotationZ = kf.rotationDeg
                translationX = (kf.posX * 160f) + previewPan.x
                translationY = (kf.posY * 160f) + previewPan.y
                alpha = kf.opacity.coerceIn(0.02f, 1f)
            },
        contentAlignment = Alignment.Center
    ) {
        if (ov.stickerIcon.isNotBlank()) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = RkDeepRedGlow.copy(alpha = 0.85f),
                border = BorderStroke(1.dp, RkNeonRed)
            ) {
                Text(
                    text = ov.stickerIcon,
                    fontSize = 26.sp,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                )
            }
        } else {
            val bmp = layerBitmap
            if (bmp != null && !bmp.isRecycled) {
                val imgBmp = remember(bmp) { bmp.asImageBitmap() }
                Canvas(
                    modifier = Modifier
                        .then(if (isFullFrameSecondary) Modifier.fillMaxSize() else Modifier.fillMaxSize(0.62f))
                        .clip(cropShape)
                ) {
                    val bmpAspect = bmp.width.toFloat() / bmp.height.coerceAtLeast(1).toFloat()
                    val boxAspect = size.width / size.height.coerceAtLeast(1f)
                    val drawW: Float
                    val drawH: Float
                    if (bmpAspect > boxAspect) {
                        drawW = size.width
                        drawH = size.width / bmpAspect
                    } else {
                        drawH = size.height
                        drawW = size.height * bmpAspect
                    }
                    val left = ((size.width - drawW) * 0.5f).roundToInt()
                    val top = ((size.height - drawH) * 0.5f).roundToInt()
                    drawImage(
                        image = imgBmp,
                        dstOffset = IntOffset(left, top),
                        dstSize = IntSize(drawW.roundToInt().coerceAtLeast(1), drawH.roundToInt().coerceAtLeast(1)),
                        alpha = kf.opacity.coerceIn(0.02f, 1f),
                        blendMode = blendMode
                    )
                }
            }
        }
    }
}
