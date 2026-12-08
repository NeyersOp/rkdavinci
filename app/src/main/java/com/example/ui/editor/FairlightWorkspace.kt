package com.example.ui.editor

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Diamond
import androidx.compose.material.icons.filled.Equalizer
import androidx.compose.material.icons.filled.FiberManualRecord
import androidx.compose.material.icons.filled.FirstPage
import androidx.compose.material.icons.filled.FitScreen
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.LastPage
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material.icons.filled.ZoomOut
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.media.BuiltInSfxLibrary
import com.example.media.FairlightLiveMeterBus
import com.example.model.AudioSettingsData
import com.example.model.ProjectData
import com.example.model.TimelineClip
import com.example.model.TimelineTrack
import com.example.model.TrackType
import com.example.model.formatDurationShort
import com.example.model.formatTimecode
import kotlin.math.roundToInt
import com.example.ui.components.AudioWaveformCanvas
import com.example.ui.components.NeonGlassPanel
import com.example.ui.components.RkLabeledSlider
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.RkBackground
import com.example.ui.theme.RkBorder
import com.example.ui.theme.RkDeepRedGlow
import com.example.ui.theme.RkError
import com.example.ui.theme.RkNeonRed
import com.example.ui.theme.RkPanel
import com.example.ui.theme.RkPanelElevated
import com.example.ui.theme.RkPrimaryRed
import com.example.ui.theme.RkProGold
import com.example.ui.theme.RkSoftRed
import com.example.ui.theme.RkSuccess
import com.example.ui.theme.RkTextPrimary
import com.example.ui.theme.RkTextSecondary
import com.example.ui.theme.RkTrackAudio
import com.example.ui.theme.RkWarning
import com.example.viewmodel.EditorViewModel

private enum class FairlightSubTab(val label: String) {
    TIMELINE("Timeline"),
    MIXER("Mixer"),
    EFFECTS("Effects Rack"),
    ANALYZE("Analyze"),
    MUSIC_SFX("Music & VO")
}

private val BUS_ROUTES = listOf("Master", "Dialogue", "Music", "SFX")

/**
 * Professional Fairlight Audio & Music Workstation for RKeidt.
 * Includes:
 *  1. Multitrack Audio Timeline with real waveforms, trim/split/move/copy/paste, fade in/out,
 *     volume automation keyframes, track Lock/Mute/Solo/Group, beat markers, & long-press menu.
 *  2. Multichannel Audio Mixer with per-track channel strips, Master Bus, faders, pan, gain,
 *     mute, solo, bus routing, and live peak meters driven by [FairlightLiveMeterBus].
 *  3. Real Non-Destructive Audio Effects Rack (Parametric EQ, 5-Band Graphic EQ, Compressor,
 *     Limiter, Noise Gate, De-Esser, Reverb, Delay, Chorus, Flanger, Distortion, Stereo Width,
 *     Noise Reduction, Voice Isolation).
 *  4. Real PCM Signal Analysis (Beat Detection, BPM Detection, LUFS/Peak Normalization,
 *     Clipping & Silence Detection).
 *  5. Music Tools (Looping, Beat Sync, Tempo, Auto-Ducking, Real Microphone Voiceover Recorder,
 *     and Synthesized Real WAV Sound Effect Library).
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun FairlightWorkspace(
    project: ProjectData,
    playheadMs: Long,
    isPlaying: Boolean,
    selectedClipId: String?,
    timelineZoom: Float,
    viewModel: EditorViewModel,
    onImportAudio: () -> Unit,
    isLandscape: Boolean = false,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var activeTab by remember { mutableStateOf(FairlightSubTab.TIMELINE) }
    var contextMenuClip by remember { mutableStateOf<TimelineClip?>(null) }
    var normalizerClip by remember { mutableStateOf<TimelineClip?>(null) }
    var equalizerClip by remember { mutableStateOf<TimelineClip?>(null) }

    val peakL by FairlightLiveMeterBus.masterPeakL.collectAsStateWithLifecycle()
    val peakR by FairlightLiveMeterBus.masterPeakR.collectAsStateWithLifecycle()
    val isRecordingVo by viewModel.isRecordingVoiceover.collectAsStateWithLifecycle()
    val voMicLevel by viewModel.voiceoverMicLevel.collectAsStateWithLifecycle()
    val voElapsedMs by viewModel.voiceoverElapsedMs.collectAsStateWithLifecycle()
    val isAnalyzingAudio by viewModel.isAnalyzingAudio.collectAsStateWithLifecycle()

    val audioTracks = remember(project.tracks) {
        project.tracks.filter { it.type == TrackType.AUDIO.name }.sortedBy { it.orderIndex }
    }
    val audioClips = remember(project.clips) {
        project.clips.filter { it.trackType == TrackType.AUDIO.name }
    }
    val selectedAudioClip = remember(project.clips, selectedClipId, audioClips) {
        project.clips.firstOrNull { it.id == selectedClipId && (it.trackType == TrackType.AUDIO.name || it.trackType == TrackType.VIDEO.name) }
            ?: audioClips.firstOrNull()
            ?: project.clips.firstOrNull { it.trackType == TrackType.VIDEO.name }
    }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            viewModel.startVoiceoverRecording()
        } else {
            viewModel.showStatus("Microphone permission is required to record voiceovers.")
        }
    }

    val toggleVoiceover: () -> Unit = {
        if (isRecordingVo) {
            viewModel.stopVoiceoverRecording()
        } else {
            val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
            if (granted) {
                viewModel.startVoiceoverRecording()
            } else {
                micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
            }
        }
    }

    NeonGlassPanel(glowActive = isRecordingVo, modifier = modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            // ---- Fairlight Top Header & Live Master Meter ----
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(Icons.Filled.GraphicEq, contentDescription = null, tint = RkNeonRed, modifier = Modifier.size(18.dp))
                    Column {
                        Text("FAIRLIGHT AUDIO STUDIO", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = RkTextPrimary)
                        Text(
                            "${formatTimecode(playheadMs, project.frameRate)} • ${audioTracks.size} Audio Track(s) • ${audioClips.size} Clip(s)",
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = JetBrainsMonoFontFamily,
                            color = RkTextSecondary
                        )
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    // Compact Stereo Peak Meter
                    FairlightStereoMiniMeter(left = if (isPlaying) peakL else 0f, right = if (isPlaying) peakR else 0f)

                    IconButton(
                        onClick = { viewModel.togglePlayback() },
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(RkPanelElevated)
                            .testTag("fairlight_play_button")
                    ) {
                        Icon(
                            if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                            contentDescription = "Play/Pause Fairlight",
                            tint = RkTextPrimary,
                            modifier = Modifier.size(18.dp)
                        )
                    }

                    Surface(
                        onClick = toggleVoiceover,
                        shape = RoundedCornerShape(9.dp),
                        color = if (isRecordingVo) RkNeonRed else RkDeepRedGlow,
                        border = BorderStroke(1.dp, RkNeonRed),
                        modifier = Modifier.testTag("fairlight_record_vo_button")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                if (isRecordingVo) Icons.Filled.Stop else Icons.Filled.FiberManualRecord,
                                contentDescription = "Record Voiceover",
                                tint = Color.White,
                                modifier = Modifier.size(13.dp)
                            )
                            Text(
                                if (isRecordingVo) formatDurationShort(voElapsedMs) else "REC",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                        }
                    }

                    OutlinedButton(
                        onClick = onImportAudio,
                        border = BorderStroke(1.dp, RkBorder),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                        modifier = Modifier.height(32.dp).testTag("fairlight_import_audio_button")
                    ) {
                        Icon(Icons.Filled.MusicNote, null, tint = RkSoftRed, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(3.dp))
                        Text("Import", fontSize = 10.sp, color = RkTextPrimary)
                    }
                }
            }

            // ---- Fairlight Sub-Tabs ----
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                FairlightSubTab.entries.forEach { tab ->
                    val sel = activeTab == tab
                    FilterChip(
                        selected = sel,
                        onClick = { activeTab = tab },
                        label = { Text(tab.label, fontSize = 11.sp) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = RkPrimaryRed,
                            selectedLabelColor = Color.White,
                            containerColor = RkBackground,
                            labelColor = RkTextSecondary
                        ),
                        modifier = Modifier.testTag("fairlight_tab_${tab.name.lowercase()}")
                    )
                }
            }

            // ---- Active Sub-Workspace Content ----
            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                when (activeTab) {
                    FairlightSubTab.TIMELINE -> FairlightAudioTimelineSection(
                        project = project,
                        audioTracks = audioTracks,
                        playheadMs = playheadMs,
                        selectedClip = selectedAudioClip,
                        timelineZoom = timelineZoom,
                        viewModel = viewModel,
                        onLongPressClip = { contextMenuClip = it },
                        onOpenEqualizer = { equalizerClip = it },
                        onOpenNormalizer = { normalizerClip = it }
                    )

                    FairlightSubTab.MIXER -> FairlightMixerBoardSection(
                        project = project,
                        audioTracks = audioTracks,
                        isPlaying = isPlaying,
                        masterPeakL = peakL,
                        masterPeakR = peakR,
                        viewModel = viewModel
                    )

                    FairlightSubTab.EFFECTS -> FairlightEffectsRackSection(
                        clip = selectedAudioClip,
                        viewModel = viewModel,
                        onOpenEqualizer = { clip -> equalizerClip = clip }
                    )

                    FairlightSubTab.ANALYZE -> FairlightSignalAnalysisSection(
                        clip = selectedAudioClip,
                        isAnalyzing = isAnalyzingAudio,
                        viewModel = viewModel,
                        onOpenNormalizer = { clip -> normalizerClip = clip }
                    )

                    FairlightSubTab.MUSIC_SFX -> FairlightMusicAndVoiceoverSection(
                        clip = selectedAudioClip,
                        isRecordingVo = isRecordingVo,
                        voMicLevel = voMicLevel,
                        voElapsedMs = voElapsedMs,
                        onToggleVoiceover = toggleVoiceover,
                        onImportAudio = onImportAudio,
                        viewModel = viewModel
                    )
                }
            }
        }
    }

    contextMenuClip?.let { clip ->
        AudioClipContextBottomSheet(
            clip = clip,
            viewModel = viewModel,
            onOpenNormalizer = { normalizerClip = it },
            onOpenEqualizer = { equalizerClip = it },
            onOpenFairlightEffects = { activeTab = FairlightSubTab.EFFECTS },
            onDismiss = { contextMenuClip = null }
        )
    }

    normalizerClip?.let { clip ->
        val fresh = project.clips.firstOrNull { it.id == clip.id } ?: clip
        AudioNormalizerDialog(
            clip = fresh,
            viewModel = viewModel,
            onDismiss = { normalizerClip = null }
        )
    }

    equalizerClip?.let { clip ->
        val fresh = project.clips.firstOrNull { it.id == clip.id } ?: clip
        AudioEqualizerDialog(
            clip = fresh,
            viewModel = viewModel,
            onDismiss = { equalizerClip = null }
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FairlightAudioTimelineSection(
    project: ProjectData,
    audioTracks: List<TimelineTrack>,
    playheadMs: Long,
    selectedClip: TimelineClip?,
    timelineZoom: Float,
    viewModel: EditorViewModel,
    onLongPressClip: (TimelineClip) -> Unit,
    onOpenEqualizer: (TimelineClip) -> Unit,
    onOpenNormalizer: (TimelineClip) -> Unit
) {
    val viewportState = rememberTimelineViewportState()
    val density = LocalDensity.current
    val baseDpPerSec = 60f
    val dpPerSec = baseDpPerSec * timelineZoom
    val timelineMaxMs = (project.totalDurationMs.coerceAtLeast(15_000L) + 5_000L)
    val pxPerMs = with(density) { dpPerSec.dp.toPx() / 1000f }
    val contentWidthPx = TimelineMath.timeToPx(timelineMaxMs, pxPerMs)
    val headerWidth = 96.dp
    val latestPxPerMs by rememberUpdatedState(pxPerMs)
    val latestMaxMs by rememberUpdatedState(timelineMaxMs)

    LaunchedEffect(contentWidthPx, viewportState.viewportWidthPx) {
        viewportState.clampScroll(contentWidthPx)
    }

    Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        // Quick Audio Editing + Timeline Navigation Toolbar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = {
                    viewModel.seekToStart()
                    viewportState.scrollToStart()
                },
                modifier = Modifier.size(28.dp).testTag("fairlight_jump_start")
            ) { Icon(Icons.Filled.FirstPage, "Jump to beginning", tint = RkTextPrimary, modifier = Modifier.size(16.dp)) }
            IconButton(
                onClick = {
                    viewModel.stepFrame(-1)
                    viewportState.ensurePlayheadVisible(
                        TimelineMath.stepByFrames(playheadMs, -1, project.frameRate, timelineMaxMs),
                        pxPerMs,
                        contentWidthPx
                    )
                },
                modifier = Modifier.size(28.dp).testTag("fairlight_step_back")
            ) { Icon(Icons.Filled.ChevronLeft, "Previous frame", tint = RkTextPrimary, modifier = Modifier.size(16.dp)) }
            IconButton(
                onClick = {
                    viewModel.stepFrame(1)
                    viewportState.ensurePlayheadVisible(
                        TimelineMath.stepByFrames(playheadMs, 1, project.frameRate, timelineMaxMs),
                        pxPerMs,
                        contentWidthPx
                    )
                },
                modifier = Modifier.size(28.dp).testTag("fairlight_step_forward")
            ) { Icon(Icons.Filled.ChevronRight, "Next frame", tint = RkTextPrimary, modifier = Modifier.size(16.dp)) }
            IconButton(
                onClick = {
                    viewModel.seekToEnd()
                    viewportState.ensurePlayheadVisible(project.totalDurationMs, pxPerMs, contentWidthPx)
                },
                modifier = Modifier.size(28.dp).testTag("fairlight_jump_end")
            ) { Icon(Icons.Filled.LastPage, "Jump to end", tint = RkTextPrimary, modifier = Modifier.size(16.dp)) }
            IconButton(
                onClick = { viewportState.centerOnPlayhead(playheadMs, pxPerMs, contentWidthPx) },
                modifier = Modifier.size(28.dp).testTag("fairlight_center_playhead")
            ) { Icon(Icons.Filled.CenterFocusStrong, "Center playhead", tint = RkSoftRed, modifier = Modifier.size(15.dp)) }
            IconButton(
                onClick = {
                    val vpDp = with(density) { viewportState.viewportWidthPx.toDp().value }.coerceAtLeast(220f)
                    viewModel.setZoom(TimelineMath.computeFitToScreenZoom(project.totalDurationMs, vpDp, baseDpPerSec))
                    viewportState.scrollToStart()
                },
                modifier = Modifier.size(28.dp).testTag("fairlight_fit_screen")
            ) { Icon(Icons.Filled.FitScreen, "Fit project to screen", tint = RkTextSecondary, modifier = Modifier.size(15.dp)) }
            IconButton(
                onClick = { viewModel.setZoom(TimelineMath.clampZoom(timelineZoom * 0.78f)) },
                modifier = Modifier.size(28.dp).testTag("fairlight_zoom_out")
            ) { Icon(Icons.Filled.ZoomOut, "Zoom out", tint = RkTextSecondary, modifier = Modifier.size(15.dp)) }
            IconButton(
                onClick = { viewModel.setZoom(TimelineMath.clampZoom(timelineZoom * 1.28f)) },
                modifier = Modifier.size(28.dp).testTag("fairlight_zoom_in")
            ) { Icon(Icons.Filled.ZoomIn, "Zoom in", tint = RkTextSecondary, modifier = Modifier.size(15.dp)) }

            SmallFairlightActionChip("+ Audio Track", Icons.Filled.Add, "fairlight_add_track") {
                viewModel.addTrack(TrackType.AUDIO)
            }
            SmallFairlightActionChip("Split", Icons.Filled.ContentCut, "fairlight_split") {
                viewModel.splitSelectedOrPlayheadClip()
            }
            SmallFairlightActionChip("Copy", Icons.Filled.ContentCopy, "fairlight_copy") {
                viewModel.copySelectedClip()
            }
            SmallFairlightActionChip("Paste", Icons.Filled.ContentPaste, "fairlight_paste") {
                viewModel.pasteClipAtPlayhead()
            }
            SmallFairlightActionChip("Vol Keyframe", Icons.Filled.Diamond, "fairlight_vol_kf") {
                selectedClip?.let { viewModel.addAudioVolumeAutomationPoint(it.id, playheadMs, it.audio.volume) }
                    ?: viewModel.showStatus("Select an audio clip first.")
            }
            SmallFairlightActionChip("EQ", Icons.Filled.Equalizer, "fairlight_open_eq") {
                selectedClip?.let(onOpenEqualizer) ?: viewModel.showStatus("Select an audio clip first.")
            }
            SmallFairlightActionChip("Normalize", Icons.Filled.Analytics, "fairlight_open_norm") {
                selectedClip?.let(onOpenNormalizer) ?: viewModel.showStatus("Select an audio clip first.")
            }
            SmallFairlightActionChip("Sync", Icons.Filled.Sync, "fairlight_sync_audio") {
                selectedClip?.let { viewModel.synchronizeAudioClip(it.id) }
                    ?: viewModel.showStatus("Select an audio clip first.")
            }
        }

        // Multitrack Audio Lanes with Interactive Scrubbing Ruler & Draggable Playhead Overlay
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(RkBackground)
                .border(1.dp, RkBorder, RoundedCornerShape(10.dp))
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Top Ruler Row
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(32.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .width(headerWidth)
                            .fillMaxHeight()
                            .background(RkPanel)
                            .border(BorderStroke(0.5.dp, RkBorder)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("AUDIO", fontSize = 9.5.sp, fontWeight = FontWeight.Bold, color = RkSoftRed)
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .onSizeChanged { viewportState.viewportWidthPx = it.width.toFloat() }
                    ) {
                        TimelineInteractiveRuler(
                            project = project,
                            viewportState = viewportState,
                            pxPerMs = pxPerMs,
                            dpPerSec = dpPerSec,
                            timelineMaxMs = timelineMaxMs,
                            contentWidthPx = contentWidthPx,
                            onScrubStart = { viewModel.setScrubbing(true) },
                            onScrubTo = { viewModel.scrubTo(it, allowSnap = false) },
                            onScrubEnd = { viewModel.setScrubbing(false) }
                        )
                    }
                }

                // Synchronized Audio Track Rows (Header + Waveform Lane)
                LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    contentPadding = PaddingValues(vertical = 4.dp)
                ) {
                    items(audioTracks, key = { it.id }) { track ->
                        val trackClips = project.clips.filter { it.trackId == track.id }.sortedBy { it.startMs }
                        val rowHeightDp = track.heightDp.coerceIn(58f, 110f)
                        val rowStepPx = with(density) { (rowHeightDp + 4f).dp.toPx() }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(rowHeightDp.dp)
                        ) {
                            // Left Fixed Track Header (M / S / Lock / Group / Bus)
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = RkPanelElevated,
                                border = BorderStroke(1.dp, if (track.solo) RkProGold else RkBorder),
                                modifier = Modifier
                                    .width(headerWidth)
                                    .fillMaxHeight()
                                    .padding(horizontal = 4.dp)
                            ) {
                                Column(
                                    modifier = Modifier.padding(5.dp),
                                    verticalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            track.name,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = RkTextPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Text(track.busRoute.take(3).uppercase(), fontSize = 8.sp, color = RkSoftRed)
                                    }
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Surface(
                                            onClick = { viewModel.toggleTrackMuted(track.id) },
                                            shape = RoundedCornerShape(4.dp),
                                            color = if (track.muted) RkNeonRed else RkBackground
                                        ) {
                                            Text("M", fontSize = 9.sp, fontWeight = FontWeight.Bold, color = Color.White, modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp))
                                        }
                                        Surface(
                                            onClick = { viewModel.toggleTrackSolo(track.id) },
                                            shape = RoundedCornerShape(4.dp),
                                            color = if (track.solo) RkProGold else RkBackground
                                        ) {
                                            Text("S", fontSize = 9.sp, fontWeight = FontWeight.Bold, color = if (track.solo) Color.Black else Color.White, modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp))
                                        }
                                        Icon(
                                            if (track.locked) Icons.Filled.Lock else Icons.Filled.LockOpen,
                                            contentDescription = "Lock Track",
                                            tint = if (track.locked) RkProGold else RkTextSecondary,
                                            modifier = Modifier
                                                .size(14.dp)
                                                .clickable { viewModel.toggleTrackLocked(track.id) }
                                        )
                                        Surface(
                                            onClick = {
                                                val nextGrp = when (track.groupName) {
                                                    "" -> "G1"
                                                    "G1" -> "G2"
                                                    else -> ""
                                                }
                                                viewModel.setTrackGroup(track.id, nextGrp)
                                            },
                                            shape = RoundedCornerShape(4.dp),
                                            color = if (track.groupName.isNotBlank()) RkDeepRedGlow else RkBackground
                                        ) {
                                            Text(
                                                track.groupName.ifBlank { "GRP" },
                                                fontSize = 8.sp,
                                                color = RkTextPrimary,
                                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                }
                            }

                            // Right Interactive Audio Waveform Lane (scroll, pinch-zoom, tap-seek, selected clip drag/trim)
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .background(RkPanel.copy(alpha = 0.45f))
                                    .clipToBounds()
                                    .timelineCanvasNavigation(
                                        viewportState = viewportState,
                                        currentZoom = timelineZoom,
                                        baseDpPerSec = baseDpPerSec,
                                        densityPxPerDp = density.density,
                                        contentWidthPx = contentWidthPx,
                                        onZoomChange = { viewModel.setZoom(it) }
                                    )
                                    .pointerInput(viewportState) {
                                        detectTapGestures(
                                            onTap = { offset ->
                                                val ms = TimelineMath.pxToTimeMs(
                                                    viewportState.scrollOffsetPx + offset.x,
                                                    latestPxPerMs,
                                                    latestMaxMs
                                                )
                                                viewModel.scrubTo(ms, allowSnap = true)
                                            }
                                        )
                                    }
                            ) {
                                val scrollPx = viewportState.scrollOffsetPx
                                val latestAudioTracks by rememberUpdatedState(audioTracks)
                                val latestRowStepPx by rememberUpdatedState(rowStepPx)
                                trackClips.forEach { clip ->
                                    val clipStartPx = TimelineMath.timeToPx(clip.startMs, pxPerMs) - scrollPx
                                    val widthDp = ((clip.durationMs / 1000f) * dpPerSec).coerceAtLeast(62f).dp
                                    val isSel = clip.id == selectedClip?.id
                                    val latestClip by rememberUpdatedState(clip)
                                    Box(
                                        modifier = Modifier
                                            .offset { IntOffset(clipStartPx.roundToInt(), 0) }
                                            .width(widthDp)
                                            .fillMaxHeight()
                                            .padding(vertical = 2.dp, horizontal = 1.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(RkTrackAudio)
                                            .border(
                                                width = if (isSel) 2.dp else 1.dp,
                                                color = if (isSel) RkNeonRed else Color(0xFF8B5CF6),
                                                shape = RoundedCornerShape(8.dp)
                                            )
                                            .pointerInput(clip.id, isSel, track.locked, viewportState) {
                                                awaitEachGesture {
                                                    val down = awaitFirstDown(requireUnconsumed = false)
                                                    if (!isSel || track.locked) return@awaitEachGesture
                                                    var dragging = false
                                                    var accumX = 0f
                                                    var accumY = 0f
                                                    var totalDx = 0f
                                                    var totalDy = 0f
                                                    val slop = viewConfiguration.touchSlop
                                                    val initial = latestClip
                                                    val initialAudioIdx = latestAudioTracks.indexOfFirst { it.id == initial.trackId }
                                                    while (true) {
                                                        val event = awaitPointerEvent(PointerEventPass.Main)
                                                        if (event.changes.count { it.pressed } >= 2) break
                                                        val active = event.changes.firstOrNull { it.id == down.id }
                                                        if (active == null || !active.pressed) break
                                                        if (active.isConsumed) break
                                                        val delta = active.positionChange()
                                                        if (!dragging) {
                                                            accumX += kotlin.math.abs(delta.x)
                                                            accumY += kotlin.math.abs(delta.y)
                                                            if (accumX > slop || accumY > slop * 1.35f) {
                                                                dragging = true
                                                                viewportState.interactionMode = TimelineInteractionMode.DRAGGING_CLIP
                                                                viewModel.updateClipTimelineDirect(initial.id, initial.startMs, initial.durationMs, initial.sourceTrimStartMs, true)
                                                            }
                                                        }
                                                        if (dragging && (delta.x != 0f || delta.y != 0f)) {
                                                            active.consume()
                                                            totalDx += delta.x
                                                            totalDy += delta.y
                                                            val deltaMs = (totalDx / latestPxPerMs.coerceAtLeast(0.0001f)).toLong()
                                                            val rowDelta = (totalDy / latestRowStepPx.coerceAtLeast(48f)).roundToInt()
                                                            var targetAudioTrackId: String? = null
                                                            if (rowDelta != 0 && initialAudioIdx >= 0) {
                                                                val tracks = latestAudioTracks
                                                                val candidate = tracks.getOrNull((initialAudioIdx + rowDelta).coerceIn(0, tracks.lastIndex))
                                                                if (candidate != null && candidate.id != latestClip.trackId && !candidate.locked) {
                                                                    targetAudioTrackId = candidate.id
                                                                }
                                                            }
                                                            viewModel.updateClipTimelineDirect(
                                                                initial.id,
                                                                (initial.startMs + deltaMs).coerceAtLeast(0L),
                                                                initial.durationMs,
                                                                initial.sourceTrimStartMs,
                                                                false,
                                                                targetAudioTrackId
                                                            )
                                                        }
                                                    }
                                                    if (dragging) viewportState.interactionMode = TimelineInteractionMode.IDLE
                                                }
                                            }
                                            .combinedClickable(
                                                onClick = { viewModel.selectClip(clip.id) },
                                                onLongClick = {
                                                    viewModel.selectClip(clip.id)
                                                    onLongPressClip(clip)
                                                }
                                            )
                                            .testTag("fairlight_clip_${clip.id}")
                                    ) {
                                        val peaks = clip.audio.waveformPeaks.ifEmpty { List(28) { 0.22f + (it % 5) * 0.14f } }
                                        val beatFracs = clip.audio.beatMarkersMs.map { it.toFloat() / clip.durationMs.coerceAtLeast(1L) }
                                        AudioWaveformCanvas(
                                            peaks = peaks,
                                            beatMarkersFraction = beatFracs,
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .padding(horizontal = 4.dp, vertical = 6.dp)
                                        )
                                        // Fade In / Out visual ramps + Volume automation line
                                        Canvas(modifier = Modifier.fillMaxSize()) {
                                            val dur = clip.durationMs.coerceAtLeast(1L).toFloat()
                                            if (clip.audio.fadeInMs > 0L) {
                                                val fw = (clip.audio.fadeInMs / dur).coerceIn(0f, 0.5f) * size.width
                                                drawLine(RkProGold, Offset(0f, size.height), Offset(fw, 4f), strokeWidth = 2f)
                                            }
                                            if (clip.audio.fadeOutMs > 0L) {
                                                val fw = (clip.audio.fadeOutMs / dur).coerceIn(0f, 0.5f) * size.width
                                                drawLine(RkProGold, Offset(size.width - fw, 4f), Offset(size.width, size.height), strokeWidth = 2f)
                                            }
                                            if (clip.audio.volumeAutomation.isNotEmpty()) {
                                                val sorted = clip.audio.volumeAutomation.sortedBy { it.timeMs }
                                                for (i in 0 until sorted.lastIndex) {
                                                    val p1 = sorted[i]
                                                    val p2 = sorted[i + 1]
                                                    val x1 = (p1.timeMs / dur).coerceIn(0f, 1f) * size.width
                                                    val y1 = size.height * (1f - (p1.volume / 1.5f).coerceIn(0.05f, 0.95f))
                                                    val x2 = (p2.timeMs / dur).coerceIn(0f, 1f) * size.width
                                                    val y2 = size.height * (1f - (p2.volume / 1.5f).coerceIn(0.05f, 0.95f))
                                                    drawLine(RkSuccess, Offset(x1, y1), Offset(x2, y2), strokeWidth = 2.5f)
                                                }
                                                sorted.forEach { pt ->
                                                    val px = (pt.timeMs / dur).coerceIn(0f, 1f) * size.width
                                                    val py = size.height * (1f - (pt.volume / 1.5f).coerceIn(0.05f, 0.95f))
                                                    drawCircle(RkSuccess, radius = 4f, center = Offset(px, py))
                                                }
                                            }
                                        }

                                        Row(
                                            modifier = Modifier
                                                .align(Alignment.TopStart)
                                                .padding(horizontal = if (isSel) 15.dp else 5.dp, vertical = 2.dp),
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Text(clip.title, fontSize = 10.sp, color = RkTextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            if (clip.audio.detectedBpm > 0f) {
                                                Text("${clip.audio.detectedBpm.toInt()} BPM", fontSize = 8.5.sp, color = RkProGold)
                                            }
                                        }
                                        Text(
                                            "Hold for menu",
                                            fontSize = 8.sp,
                                            color = RkTextSecondary.copy(alpha = 0.7f),
                                            modifier = Modifier
                                                .align(Alignment.BottomEnd)
                                                .padding(end = if (isSel) 15.dp else 5.dp, bottom = 2.dp)
                                        )

                                        if (isSel && !track.locked) {
                                            ClipEdgeTrimHandle(
                                                isLeft = true,
                                                clip = clip,
                                                viewportState = viewportState,
                                                pxPerMs = pxPerMs,
                                                onUpdateClipTimeline = { id, s, d, t, undo ->
                                                    viewModel.updateClipTimelineDirect(id, s, d, t, undo)
                                                },
                                                modifier = Modifier.align(Alignment.CenterStart)
                                            )
                                            ClipEdgeTrimHandle(
                                                isLeft = false,
                                                clip = clip,
                                                viewportState = viewportState,
                                                pxPerMs = pxPerMs,
                                                onUpdateClipTimeline = { id, s, d, t, undo ->
                                                    viewModel.updateClipTimelineDirect(id, s, d, t, undo)
                                                },
                                                modifier = Modifier.align(Alignment.CenterEnd)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Draggable Playhead Needle + Handle spanning Ruler + Audio Tracks
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(start = headerWidth)
            ) {
                TimelinePlayheadOverlay(
                    playheadMs = playheadMs,
                    frameRate = project.frameRate,
                    viewportState = viewportState,
                    pxPerMs = pxPerMs,
                    timelineMaxMs = timelineMaxMs,
                    contentWidthPx = contentWidthPx,
                    onScrubStart = { viewModel.setScrubbing(true) },
                    onScrubTo = { viewModel.scrubTo(it, allowSnap = false) },
                    onScrubEnd = { viewModel.setScrubbing(false) }
                )
            }
        }

        // Selected Clip Quick Strip (Move/Trim/Fade)
        if (selectedClip != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Clip: ${selectedClip.title}", fontSize = 11.sp, color = RkSoftRed, fontWeight = FontWeight.SemiBold)
                OutlinedButton(
                    onClick = { viewModel.nudgeClipStart(selectedClip.id, -500L) },
                    contentPadding = PaddingValues(horizontal = 7.dp, vertical = 2.dp),
                    modifier = Modifier.height(28.dp)
                ) { Text("← 0.5s", fontSize = 10.sp, color = RkTextPrimary) }
                OutlinedButton(
                    onClick = { viewModel.nudgeClipStart(selectedClip.id, 500L) },
                    contentPadding = PaddingValues(horizontal = 7.dp, vertical = 2.dp),
                    modifier = Modifier.height(28.dp)
                ) { Text("+0.5s →", fontSize = 10.sp, color = RkTextPrimary) }
                OutlinedButton(
                    onClick = { viewModel.trimSelectedClip(0L, -500L) },
                    contentPadding = PaddingValues(horizontal = 7.dp, vertical = 2.dp),
                    modifier = Modifier.height(28.dp)
                ) { Text("Trim End", fontSize = 10.sp, color = RkTextPrimary) }
                OutlinedButton(
                    onClick = { onLongPressClip(selectedClip) },
                    border = BorderStroke(1.dp, RkNeonRed),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                    modifier = Modifier.height(28.dp).testTag("fairlight_clip_context_btn")
                ) { Text("Clip Menu (23)", fontSize = 10.sp, color = RkNeonRed) }
            }
        }
    }
}

@Composable
private fun FairlightMixerBoardSection(
    project: ProjectData,
    audioTracks: List<TimelineTrack>,
    isPlaying: Boolean,
    masterPeakL: Float,
    masterPeakR: Float,
    viewModel: EditorViewModel
) {
    val master = project.masterAudioBus
    LazyRow(
        modifier = Modifier.fillMaxSize(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        contentPadding = PaddingValues(4.dp)
    ) {
        items(audioTracks, key = { it.id }) { track ->
            val trackLevel = if (isPlaying && !track.muted) (masterPeakL * track.volume).coerceIn(0f, 1f) else 0f
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = RkPanelElevated,
                border = BorderStroke(1.dp, if (track.solo) RkProGold else RkBorder),
                modifier = Modifier
                    .width(136.dp)
                    .fillMaxHeight()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(track.name, style = MaterialTheme.typography.labelMedium, color = RkTextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)

                    // Bus Routing Selector
                    Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                        BUS_ROUTES.forEach { bus ->
                            val sel = track.busRoute == bus
                            Surface(
                                onClick = { viewModel.setTrackBusRoute(track.id, bus) },
                                shape = RoundedCornerShape(5.dp),
                                color = if (sel) RkPrimaryRed else RkBackground
                            ) {
                                Text(bus.take(3), fontSize = 8.5.sp, color = Color.White, modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp))
                            }
                        }
                    }

                    // Mute & Solo Buttons
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Surface(
                            onClick = { viewModel.toggleTrackMuted(track.id) },
                            shape = RoundedCornerShape(6.dp),
                            color = if (track.muted) RkNeonRed else RkBackground,
                            border = BorderStroke(1.dp, RkBorder)
                        ) {
                            Text("MUTE", fontSize = 9.sp, fontWeight = FontWeight.Bold, color = Color.White, modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp))
                        }
                        Surface(
                            onClick = { viewModel.toggleTrackSolo(track.id) },
                            shape = RoundedCornerShape(6.dp),
                            color = if (track.solo) RkProGold else RkBackground,
                            border = BorderStroke(1.dp, RkBorder)
                        ) {
                            Text("SOLO", fontSize = 9.sp, fontWeight = FontWeight.Bold, color = if (track.solo) Color.Black else Color.White, modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp))
                        }
                    }

                    // Live Peak Meter Bar
                    FairlightHorizontalPeakMeter(level = trackLevel)

                    // Volume Fader
                    Text("Vol ${(track.volume * 100).toInt()}%", fontSize = 10.sp, fontFamily = JetBrainsMonoFontFamily, color = RkSoftRed)
                    Slider(
                        value = track.volume,
                        onValueChange = { v -> viewModel.updateAudioTrackMixer(track.id) { it.copy(volume = v) } },
                        valueRange = 0f..1.5f,
                        colors = SliderDefaults.colors(thumbColor = RkNeonRed, activeTrackColor = RkPrimaryRed)
                    )

                    // Gain dB
                    Text("Gain ${"%+.1f".format(track.gainDb)} dB", fontSize = 10.sp, fontFamily = JetBrainsMonoFontFamily, color = RkTextSecondary)
                    Slider(
                        value = track.gainDb,
                        onValueChange = { v -> viewModel.updateAudioTrackMixer(track.id) { it.copy(gainDb = v) } },
                        valueRange = -18f..18f,
                        colors = SliderDefaults.colors(thumbColor = RkProGold, activeTrackColor = RkProGold)
                    )

                    // Pan Control
                    Text(
                        when {
                            track.pan < -0.05f -> "Pan L${(-track.pan * 100).toInt()}"
                            track.pan > 0.05f -> "Pan R${(track.pan * 100).toInt()}"
                            else -> "Pan C"
                        },
                        fontSize = 10.sp,
                        fontFamily = JetBrainsMonoFontFamily,
                        color = RkTextSecondary
                    )
                    Slider(
                        value = track.pan,
                        onValueChange = { v -> viewModel.updateAudioTrackMixer(track.id) { it.copy(pan = v) } },
                        valueRange = -1f..1f,
                        colors = SliderDefaults.colors(thumbColor = RkTextPrimary, activeTrackColor = RkSoftRed)
                    )
                }
            }
        }

        // Master Bus Strip
        item(key = "master_bus_strip") {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = RkDeepRedGlow.copy(alpha = 0.55f),
                border = BorderStroke(1.5.dp, RkNeonRed),
                modifier = Modifier
                    .width(156.dp)
                    .fillMaxHeight()
                    .testTag("fairlight_master_bus")
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text("MASTER BUS", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = RkNeonRed)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = { viewModel.updateMasterAudioBus { it.copy(masterMuted = !it.masterMuted) } },
                            modifier = Modifier.size(30.dp)
                        ) {
                            Icon(
                                if (master.masterMuted) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
                                contentDescription = "Master Mute",
                                tint = if (master.masterMuted) RkNeonRed else RkSuccess
                            )
                        }
                        Text(if (master.masterMuted) "MUTED" else "ACTIVE", fontSize = 10.sp, color = if (master.masterMuted) RkSoftRed else RkSuccess)
                    }
                    FairlightHorizontalPeakMeter(level = if (isPlaying && !master.masterMuted) masterPeakL else 0f)
                    FairlightHorizontalPeakMeter(level = if (isPlaying && !master.masterMuted) masterPeakR else 0f)

                    Text("Master ${(master.masterVolume * 100).toInt()}%", fontSize = 10.sp, fontFamily = JetBrainsMonoFontFamily, color = RkTextPrimary)
                    Slider(
                        value = master.masterVolume,
                        onValueChange = { v -> viewModel.updateMasterAudioBus { it.copy(masterVolume = v) } },
                        valueRange = 0f..1.5f,
                        colors = SliderDefaults.colors(thumbColor = RkNeonRed, activeTrackColor = RkNeonRed)
                    )

                    Text("Limiter ${"%.1f".format(master.limiterCeilingDb)} dB", fontSize = 10.sp, fontFamily = JetBrainsMonoFontFamily, color = RkProGold)
                    Slider(
                        value = master.limiterCeilingDb,
                        onValueChange = { v -> viewModel.updateMasterAudioBus { it.copy(limiterCeilingDb = v) } },
                        valueRange = -6f..0f,
                        colors = SliderDefaults.colors(thumbColor = RkProGold, activeTrackColor = RkProGold)
                    )

                    Text("Duck Depth ${master.autoDuckDepthDb.toInt()} dB", fontSize = 10.sp, fontFamily = JetBrainsMonoFontFamily, color = RkTextSecondary)
                    Slider(
                        value = master.autoDuckDepthDb,
                        onValueChange = { v -> viewModel.updateMasterAudioBus { it.copy(autoDuckDepthDb = v) } },
                        valueRange = -24f..-2f,
                        colors = SliderDefaults.colors(thumbColor = RkSoftRed, activeTrackColor = RkSoftRed)
                    )
                }
            }
        }
    }
}

@Composable
private fun FairlightEffectsRackSection(
    clip: TimelineClip?,
    viewModel: EditorViewModel,
    onOpenEqualizer: (TimelineClip) -> Unit
) {
    if (clip == null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text("Import or select an audio/video clip to configure Fairlight DSP effects.", style = MaterialTheme.typography.bodySmall, color = RkTextSecondary)
        }
        return
    }
    val a = clip.audio
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(4.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("DSP Chain • ${clip.title}", style = MaterialTheme.typography.labelLarge, color = RkSoftRed)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedButton(
                    onClick = { onOpenEqualizer(clip) },
                    border = BorderStroke(1.dp, RkNeonRed),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                    modifier = Modifier.height(30.dp)
                ) { Text("5-Band / Para EQ", fontSize = 10.sp, color = RkTextPrimary) }
                OutlinedButton(
                    onClick = {
                        viewModel.updateClipById(clip.id) {
                            it.copy(audio = AudioSettingsData(waveformPeaks = it.audio.waveformPeaks, beatMarkersMs = it.audio.beatMarkersMs))
                        }
                        viewModel.showStatus("Reset Fairlight DSP rack.")
                    },
                    border = BorderStroke(1.dp, RkBorder),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                    modifier = Modifier.height(30.dp)
                ) { Text("Reset DSP", fontSize = 10.sp, color = RkSoftRed) }
            }
        }

        // Dynamics: Compressor, Limiter, Noise Gate, De-Esser
        Text("Dynamics & Cleanup", style = MaterialTheme.typography.labelMedium, color = RkProGold)
        RkLabeledSlider("Compressor Ratio", a.compressorRatio, 1f..12f, "${"%.1f".format(a.compressorRatio)}:1") { v ->
            viewModel.updateClipById(clip.id) { it.copy(audio = it.audio.copy(compressorRatio = v)) }
        }
        RkLabeledSlider("Compressor Threshold", a.compressorThresholdDb, -40f..0f, "${a.compressorThresholdDb.toInt()} dB") { v ->
            viewModel.updateClipById(clip.id) { it.copy(audio = it.audio.copy(compressorThresholdDb = v)) }
        }
        RkLabeledSlider("Limiter Ceiling", a.limiterCeilingDb, -6f..0f, "${"%.1f".format(a.limiterCeilingDb)} dB") { v ->
            viewModel.updateClipById(clip.id) { it.copy(audio = it.audio.copy(limiterCeilingDb = v)) }
        }
        RkLabeledSlider("Noise Gate", a.noiseGateThresholdDb, -60f..-10f, if (a.noiseGateThresholdDb <= -59f) "Off" else "${a.noiseGateThresholdDb.toInt()} dB") { v ->
            viewModel.updateClipById(clip.id) { it.copy(audio = it.audio.copy(noiseGateThresholdDb = v)) }
        }
        RkLabeledSlider("De-Esser", a.deEsserAmount, 0f..1f, "${(a.deEsserAmount * 100).toInt()}%") { v ->
            viewModel.updateClipById(clip.id) { it.copy(audio = it.audio.copy(deEsserAmount = v)) }
        }
        RkLabeledSlider("Noise Reduction", a.noiseReduction, 0f..1f, "${(a.noiseReduction * 100).toInt()}%") { v ->
            viewModel.updateClipById(clip.id) { it.copy(audio = it.audio.copy(noiseReduction = v)) }
        }
        RkLabeledSlider("Voice Isolation", a.voiceIsolation, 0f..1f, "${(a.voiceIsolation * 100).toInt()}%") { v ->
            viewModel.updateClipById(clip.id) { it.copy(audio = it.audio.copy(voiceIsolation = v)) }
        }

        HorizontalDivider(color = RkBorder)
        Text("Spatial, Time & Creative FX", style = MaterialTheme.typography.labelMedium, color = RkProGold)
        RkLabeledSlider("Reverb", a.reverbMix, 0f..0.9f, "${(a.reverbMix * 100).toInt()}%") { v ->
            viewModel.updateClipById(clip.id) { it.copy(audio = it.audio.copy(reverbMix = v)) }
        }
        RkLabeledSlider("Delay Mix", a.delayMix, 0f..0.9f, "${(a.delayMix * 100).toInt()}%") { v ->
            viewModel.updateClipById(clip.id) { it.copy(audio = it.audio.copy(delayMix = v)) }
        }
        RkLabeledSlider("Delay Time", a.delayTimeMs.toFloat(), 40f..800f, "${a.delayTimeMs} ms") { v ->
            viewModel.updateClipById(clip.id) { it.copy(audio = it.audio.copy(delayTimeMs = v.toInt())) }
        }
        RkLabeledSlider("Chorus", a.chorusMix, 0f..0.9f, "${(a.chorusMix * 100).toInt()}%") { v ->
            viewModel.updateClipById(clip.id) { it.copy(audio = it.audio.copy(chorusMix = v)) }
        }
        RkLabeledSlider("Flanger", a.flangerMix, 0f..0.9f, "${(a.flangerMix * 100).toInt()}%") { v ->
            viewModel.updateClipById(clip.id) { it.copy(audio = it.audio.copy(flangerMix = v)) }
        }
        RkLabeledSlider("Distortion / Warm Drive", a.distortionAmount, 0f..1f, "${(a.distortionAmount * 100).toInt()}%") { v ->
            viewModel.updateClipById(clip.id) { it.copy(audio = it.audio.copy(distortionAmount = v)) }
        }
        RkLabeledSlider("Stereo Width", a.stereoWidth, 0f..2f, "${(a.stereoWidth * 100).toInt()}%") { v ->
            viewModel.updateClipById(clip.id) { it.copy(audio = it.audio.copy(stereoWidth = v)) }
        }
    }
}

@Composable
private fun FairlightSignalAnalysisSection(
    clip: TimelineClip?,
    isAnalyzing: Boolean,
    viewModel: EditorViewModel,
    onOpenNormalizer: (TimelineClip) -> Unit
) {
    if (clip == null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text("Select an audio clip to run real PCM Beat, BPM, LUFS, Clipping & Silence analysis.", style = MaterialTheme.typography.bodySmall, color = RkTextSecondary)
        }
        return
    }
    val a = clip.audio
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(4.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = RkBackground,
            border = BorderStroke(1.dp, RkBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Real PCM Signal Metrics • ${clip.title}", style = MaterialTheme.typography.titleSmall, color = RkTextPrimary)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    MetricBadge("LUFS", "${"%.1f".format(a.measuredLufs)} dB", RkSuccess)
                    MetricBadge("True Peak", "${"%.1f".format(a.peakDb)} dBFS", if (a.peakDb > -0.5f) RkError else RkProGold)
                    MetricBadge("BPM", if (a.detectedBpm > 0f) "${"%.1f".format(a.detectedBpm)}" else "--", RkNeonRed)
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    MetricBadge("Beats", "${a.beatMarkersMs.size}", RkSoftRed)
                    MetricBadge("Clipped", "${a.clippingCount}", if (a.clippingCount > 0) RkError else RkSuccess)
                    MetricBadge("Silences", "${a.silenceRegionCount}", RkWarning)
                }
            }
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = { viewModel.analyzeAudioClipSignal(clip.id, applyBeatMarkers = true) },
                enabled = !isAnalyzing,
                colors = ButtonDefaults.buttonColors(containerColor = RkPrimaryRed),
                modifier = Modifier.weight(1f).testTag("fairlight_analyze_pcm_button")
            ) {
                Icon(Icons.Filled.Analytics, null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(5.dp))
                Text(if (isAnalyzing) "Analyzing..." else "Analyze Signal & Beats", fontSize = 11.sp)
            }
            OutlinedButton(
                onClick = { onOpenNormalizer(clip) },
                border = BorderStroke(1.dp, RkNeonRed),
                modifier = Modifier.weight(0.9f).testTag("fairlight_normalize_button")
            ) {
                Text("Normalize (LUFS/Peak)", fontSize = 11.sp, color = RkTextPrimary)
            }
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = { viewModel.detectClipBpm(clip.id) },
                border = BorderStroke(1.dp, RkBorder),
                modifier = Modifier.weight(1f)
            ) { Text("Detect BPM", fontSize = 11.sp, color = RkTextPrimary) }
            OutlinedButton(
                onClick = { viewModel.snapClipToNearestBeat(clip.id) },
                border = BorderStroke(1.dp, RkProGold),
                modifier = Modifier.weight(1f)
            ) { Text("Beat Sync Snap", fontSize = 11.sp, color = RkProGold) }
        }
    }
}

@Composable
private fun FairlightMusicAndVoiceoverSection(
    clip: TimelineClip?,
    isRecordingVo: Boolean,
    voMicLevel: Float,
    voElapsedMs: Long,
    onToggleVoiceover: () -> Unit,
    onImportAudio: () -> Unit,
    viewModel: EditorViewModel
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(4.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Real Microphone Voiceover Recorder Card
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = if (isRecordingVo) RkDeepRedGlow else RkPanelElevated,
            border = BorderStroke(1.dp, if (isRecordingVo) RkNeonRed else RkBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Filled.Mic, null, tint = RkNeonRed, modifier = Modifier.size(18.dp))
                        Column {
                            Text("Voiceover Recorder (44.1kHz WAV)", style = MaterialTheme.typography.labelLarge, color = RkTextPrimary)
                            Text(
                                if (isRecordingVo) "Recording live... ${formatDurationShort(voElapsedMs)}" else "Records directly onto Audio Track",
                                style = MaterialTheme.typography.labelSmall,
                                color = RkTextSecondary
                            )
                        }
                    }
                    Button(
                        onClick = onToggleVoiceover,
                        colors = ButtonDefaults.buttonColors(containerColor = if (isRecordingVo) RkError else RkPrimaryRed),
                        modifier = Modifier.testTag("fairlight_vo_panel_button")
                    ) {
                        Text(if (isRecordingVo) "Stop & Save" else "Record", fontSize = 11.sp)
                    }
                }
                FairlightHorizontalPeakMeter(level = voMicLevel)
            }
        }

        // Music Loop, Tempo & Auto-Ducking Tools
        if (clip != null) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = RkBackground,
                border = BorderStroke(1.dp, RkBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Music & Loop Tools • ${clip.title}", style = MaterialTheme.typography.labelMedium, color = RkSoftRed)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedButton(
                            onClick = { viewModel.createAudioLoop(clip.id, 2) },
                            border = BorderStroke(1.dp, RkProGold),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Icon(Icons.Filled.Repeat, null, tint = RkProGold, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Loop x2", fontSize = 11.sp, color = RkTextPrimary)
                        }
                        OutlinedButton(
                            onClick = { viewModel.snapClipToNearestBeat(clip.id) },
                            border = BorderStroke(1.dp, RkBorder),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                        ) { Text("Beat Sync", fontSize = 11.sp, color = RkTextPrimary) }
                        OutlinedButton(
                            onClick = onImportAudio,
                            border = BorderStroke(1.dp, RkBorder),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                        ) { Text("Add Music", fontSize = 11.sp, color = RkTextPrimary) }
                    }
                    RkLabeledSlider(
                        label = "Tempo / Speed",
                        value = clip.speed,
                        valueRange = 0.5f..2.0f,
                        displayValue = "${"%.2f".format(clip.speed)}x"
                    ) { v -> viewModel.setClipSpeed(v) }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Auto-Duck Under Dialogue", style = MaterialTheme.typography.labelMedium, color = RkTextPrimary)
                        Switch(
                            checked = clip.audio.duckingEnabled,
                            onCheckedChange = { viewModel.toggleAudioDucking(clip.id) },
                            colors = SwitchDefaults.colors(checkedTrackColor = RkPrimaryRed)
                        )
                    }
                }
            }
        }

        // Built-in Real WAV Sound Effects & Beat Loop Library
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Icon(Icons.Filled.LibraryMusic, null, tint = RkProGold, modifier = Modifier.size(16.dp))
            Text("Sound Effect & Beat Loop Library (Real WAV)", style = MaterialTheme.typography.labelLarge, color = RkTextPrimary)
        }
        BuiltInSfxLibrary.ITEMS.forEach { sfx ->
            Surface(
                onClick = { viewModel.insertBuiltInSfx(sfx) },
                shape = RoundedCornerShape(10.dp),
                color = RkPanelElevated,
                border = BorderStroke(1.dp, RkBorder),
                modifier = Modifier.fillMaxWidth().testTag("fairlight_sfx_${sfx.id}")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(sfx.title, style = MaterialTheme.typography.labelMedium, color = RkTextPrimary)
                        Text("${sfx.category} • ${"%.1f".format(sfx.durationMs / 1000f)}s WAV", style = MaterialTheme.typography.labelSmall, color = RkTextSecondary)
                    }
                    Text("+ Add to Track", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = RkNeonRed)
                }
            }
        }
    }
}

@Composable
private fun SmallFairlightActionChip(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    tag: String,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(8.dp),
        color = RkPanelElevated,
        border = BorderStroke(1.dp, RkBorder),
        modifier = Modifier.testTag(tag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(icon, contentDescription = label, tint = RkSoftRed, modifier = Modifier.size(13.dp))
            Text(label, fontSize = 10.sp, color = RkTextPrimary)
        }
    }
}

@Composable
private fun MetricBadge(label: String, value: String, color: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, fontSize = 10.sp, color = RkTextSecondary)
        Text(value, style = MaterialTheme.typography.labelLarge, fontFamily = JetBrainsMonoFontFamily, color = color, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun FairlightStereoMiniMeter(left: Float, right: Float) {
    Column(
        modifier = Modifier
            .width(54.dp)
            .clip(RoundedCornerShape(5.dp))
            .background(RkBackground)
            .border(1.dp, RkBorder, RoundedCornerShape(5.dp))
            .padding(3.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        FairlightHorizontalPeakMeter(level = left, heightDp = 4)
        FairlightHorizontalPeakMeter(level = right, heightDp = 4)
    }
}

@Composable
private fun FairlightHorizontalPeakMeter(level: Float, heightDp: Int = 7) {
    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(heightDp.dp)
            .clip(RoundedCornerShape(3.dp))
            .background(RkBackground)
    ) {
        val w = size.width * level.coerceIn(0f, 1f)
        if (w > 0.5f) {
            drawRect(
                brush = Brush.horizontalGradient(listOf(RkSuccess, RkProGold, RkNeonRed)),
                topLeft = Offset.Zero,
                size = Size(w, size.height)
            )
        }
    }
}
