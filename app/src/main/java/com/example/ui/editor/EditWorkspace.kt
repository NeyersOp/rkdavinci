package com.example.ui.editor

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Crop
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Diamond
import androidx.compose.material.icons.filled.FirstPage
import androidx.compose.material.icons.filled.FitScreen
import androidx.compose.material.icons.filled.Flip
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.GridOn
import androidx.compose.material.icons.filled.LastPage
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RotateRight
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.FindReplace
import androidx.compose.material.icons.filled.FolderCopy
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.LinkOff
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.PauseCircle
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material.icons.filled.Transform
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material.icons.filled.ZoomOut
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material.icons.filled.UnfoldLess
import androidx.compose.material.icons.filled.UnfoldMore
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.rememberAsyncImagePainter
import com.example.R
import com.example.media.MultitrackTimelineEngine
import com.example.model.BlendModeOption
import com.example.model.ProjectData
import com.example.model.TextAnimationPreset
import com.example.model.TimelineClip
import com.example.model.TimelineTrack
import com.example.model.TrackType
import com.example.model.TransitionType
import com.example.model.VideoEffectType
import com.example.model.formatDurationShort
import com.example.model.formatTimecode
import com.example.ui.components.AudioWaveformCanvas
import com.example.ui.components.NeonGlassPanel
import com.example.ui.components.RkLabeledSlider
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.RkBackground
import com.example.ui.theme.RkBorder
import com.example.ui.theme.RkDeepRedGlow
import com.example.ui.theme.RkNeonRed
import com.example.ui.theme.RkPanel
import com.example.ui.theme.RkPanelElevated
import com.example.ui.theme.RkPrimaryRed
import com.example.ui.theme.RkProGold
import com.example.ui.theme.RkSoftRed
import com.example.ui.theme.RkTextPrimary
import com.example.ui.theme.RkTextSecondary
import com.example.ui.theme.RkTrackAudio
import com.example.ui.theme.RkTrackEffect
import com.example.ui.theme.RkTrackEffectAccent
import com.example.ui.theme.RkTrackOverlay
import com.example.ui.theme.RkTrackOverlayAccent
import com.example.ui.theme.RkTrackText
import com.example.ui.theme.RkTrackTextAccent
import com.example.ui.theme.RkTrackVideo
import com.example.viewmodel.ActiveInspectorPanel
import com.example.viewmodel.EditorViewModel
import java.io.File
import kotlin.math.roundToInt

@Composable
fun EditWorkspace(
    project: ProjectData,
    playheadMs: Long,
    isPlaying: Boolean,
    selectedClipId: String?,
    timelineZoom: Float,
    canUndo: Boolean,
    canRedo: Boolean,
    activeInspector: ActiveInspectorPanel,
    viewModel: EditorViewModel,
    onImportVisual: () -> Unit,
    onImportAudio: () -> Unit,
    onOpenColorPage: () -> Unit,
    onReplaceClipMedia: (String) -> Unit = {},
    onOpenFairlightPage: () -> Unit = {},
    showBottomToolbar: Boolean = true,
    modifier: Modifier = Modifier
) {
    val selectedClip = remember(project.clips, selectedClipId) {
        project.clips.firstOrNull { it.id == selectedClipId }
    }
    var contextVideoClip by remember { mutableStateOf<TimelineClip?>(null) }
    var contextAudioClip by remember { mutableStateOf<TimelineClip?>(null) }
    var contextEmptyTimeMs by remember { mutableStateOf<Long?>(null) }
    var normalizerClip by remember { mutableStateOf<TimelineClip?>(null) }
    var equalizerClip by remember { mutableStateOf<TimelineClip?>(null) }
    var trackOptionsTarget by remember { mutableStateOf<TimelineTrack?>(null) }
    var renameTrackTarget by remember { mutableStateOf<TimelineTrack?>(null) }

    val viewportState = rememberTimelineViewportState()
    val density = LocalDensity.current
    val baseDpPerSec = TimelineMath.BASE_DP_PER_SEC
    val dpPerSec = baseDpPerSec * timelineZoom
    val timelineMaxMs = (project.totalDurationMs.coerceAtLeast(15_000L) + 5_000L)
    val pxPerMs = with(density) { dpPerSec.dp.toPx() / 1000f }
    val contentWidthPx = TimelineMath.timeToPx(timelineMaxMs, pxPerMs)

    LaunchedEffect(contentWidthPx, viewportState.viewportWidthPx) {
        viewportState.clampScroll(contentWidthPx)
    }
    LaunchedEffect(playheadMs, isPlaying) {
        if (isPlaying) {
            viewportState.ensurePlayheadVisible(playheadMs, pxPerMs, contentWidthPx)
        }
    }

    Column(
        modifier = modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        // ---- Timeline Transport & Navigation Controls Row ----
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = RkPanel,
            border = BorderStroke(1.dp, RkBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 6.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                IconButton(
                    onClick = { viewModel.undo() },
                    enabled = canUndo,
                    modifier = Modifier
                        .size(32.dp)
                        .testTag("timeline_undo_button")
                ) {
                    Icon(
                        Icons.AutoMirrored.Filled.Undo,
                        contentDescription = stringResource(R.string.cd_undo),
                        tint = if (canUndo) RkTextPrimary else RkTextSecondary.copy(alpha = 0.35f),
                        modifier = Modifier.size(17.dp)
                    )
                }
                IconButton(
                    onClick = { viewModel.redo() },
                    enabled = canRedo,
                    modifier = Modifier
                        .size(32.dp)
                        .testTag("timeline_redo_button")
                ) {
                    Icon(
                        Icons.AutoMirrored.Filled.Redo,
                        contentDescription = stringResource(R.string.cd_redo),
                        tint = if (canRedo) RkTextPrimary else RkTextSecondary.copy(alpha = 0.35f),
                        modifier = Modifier.size(17.dp)
                    )
                }
                IconButton(
                    onClick = { viewModel.toggleSnap() },
                    modifier = Modifier
                        .size(32.dp)
                        .testTag("timeline_snap_button")
                ) {
                    Icon(
                        Icons.Filled.GridOn,
                        contentDescription = stringResource(R.string.cd_snap_toggle),
                        tint = if (project.snapEnabled) RkNeonRed else RkTextSecondary,
                        modifier = Modifier.size(17.dp)
                    )
                }
                Surface(
                    onClick = { viewModel.toggleMagneticTimeline() },
                    shape = RoundedCornerShape(6.dp),
                    color = if (project.magneticTimeline) RkDeepRedGlow else RkBackground,
                    border = BorderStroke(1.dp, if (project.magneticTimeline) RkNeonRed else RkBorder),
                    modifier = Modifier.testTag("timeline_magnetic_button")
                ) {
                    Text(
                        text = "MAG",
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (project.magneticTimeline) RkNeonRed else RkTextSecondary,
                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 3.dp)
                    )
                }

                // Live continuously updating timecode badge
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = RkBackground,
                    border = BorderStroke(1.dp, RkBorder),
                    modifier = Modifier
                        .padding(horizontal = 2.dp)
                        .testTag("timeline_timecode_readout")
                ) {
                    Text(
                        text = formatTimecode(playheadMs, project.frameRate),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                        fontFamily = JetBrainsMonoFontFamily,
                        color = RkTextPrimary,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                    )
                }

                // Jump to Beginning / -1f / Play-Pause / +1f / Jump to End
                IconButton(
                    onClick = {
                        viewModel.seekToStart()
                        viewportState.scrollToStart()
                    },
                    modifier = Modifier
                        .size(32.dp)
                        .testTag("timeline_jump_start_button")
                ) {
                    Icon(Icons.Filled.FirstPage, contentDescription = "Jump to beginning", tint = RkTextPrimary, modifier = Modifier.size(18.dp))
                }
                IconButton(
                    onClick = {
                        viewModel.stepFrame(-1)
                        val nextMs = TimelineMath.stepByFrames(playheadMs, -1, project.frameRate, timelineMaxMs)
                        viewportState.ensurePlayheadVisible(nextMs, pxPerMs, contentWidthPx)
                    },
                    modifier = Modifier
                        .size(30.dp)
                        .testTag("timeline_step_back_button")
                ) {
                    Icon(Icons.Filled.ChevronLeft, contentDescription = "Previous frame", tint = RkTextPrimary, modifier = Modifier.size(18.dp))
                }
                IconButton(
                    onClick = { viewModel.togglePlayback() },
                    modifier = Modifier
                        .size(36.dp)
                        .testTag("timeline_play_button")
                ) {
                    Icon(
                        imageVector = if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                        contentDescription = stringResource(if (isPlaying) R.string.cd_pause else R.string.cd_play),
                        tint = RkNeonRed,
                        modifier = Modifier.size(22.dp)
                    )
                }
                IconButton(
                    onClick = {
                        viewModel.stepFrame(1)
                        val nextMs = TimelineMath.stepByFrames(playheadMs, 1, project.frameRate, timelineMaxMs)
                        viewportState.ensurePlayheadVisible(nextMs, pxPerMs, contentWidthPx)
                    },
                    modifier = Modifier
                        .size(30.dp)
                        .testTag("timeline_step_forward_button")
                ) {
                    Icon(Icons.Filled.ChevronRight, contentDescription = "Next frame", tint = RkTextPrimary, modifier = Modifier.size(18.dp))
                }
                IconButton(
                    onClick = {
                        viewModel.seekToEnd()
                        val endMs = project.totalDurationMs.coerceAtLeast(0L)
                        viewportState.ensurePlayheadVisible(endMs, pxPerMs, contentWidthPx)
                    },
                    modifier = Modifier
                        .size(32.dp)
                        .testTag("timeline_jump_end_button")
                ) {
                    Icon(Icons.Filled.LastPage, contentDescription = "Jump to end", tint = RkTextPrimary, modifier = Modifier.size(18.dp))
                }

                // Center Playhead & Fit Entire Project to Screen
                IconButton(
                    onClick = { viewportState.centerOnPlayhead(playheadMs, pxPerMs, contentWidthPx) },
                    modifier = Modifier
                        .size(32.dp)
                        .testTag("timeline_center_playhead_button")
                ) {
                    Icon(Icons.Filled.CenterFocusStrong, contentDescription = "Center playhead", tint = RkSoftRed, modifier = Modifier.size(16.dp))
                }
                IconButton(
                    onClick = {
                        val viewportWidthDp = with(density) { viewportState.viewportWidthPx.toDp().value }
                        val fitZoom = TimelineMath.computeFitToScreenZoom(
                            projectDurationMs = project.totalDurationMs,
                            viewportWidthDp = viewportWidthDp.coerceAtLeast(240f),
                            baseDpPerSec = baseDpPerSec
                        )
                        viewModel.setZoom(fitZoom)
                        viewportState.scrollToStart()
                    },
                    modifier = Modifier
                        .size(32.dp)
                        .testTag("timeline_fit_screen_button")
                ) {
                    Icon(Icons.Filled.FitScreen, contentDescription = "Fit project to screen", tint = RkTextSecondary, modifier = Modifier.size(16.dp))
                }

                // Zoom Out / Zoom Level / Zoom In
                IconButton(
                    onClick = {
                        val nextZoom = TimelineMath.clampZoom(timelineZoom * 0.78f)
                        val newPxPerMs = with(density) { (baseDpPerSec * nextZoom).dp.toPx() / 1000f }
                        val newContentW = TimelineMath.timeToPx(timelineMaxMs, newPxPerMs)
                        viewModel.setZoom(nextZoom)
                        viewportState.centerOnPlayhead(playheadMs, newPxPerMs, newContentW)
                    },
                    modifier = Modifier
                        .size(30.dp)
                        .testTag("timeline_zoom_out_button")
                ) {
                    Icon(Icons.Filled.ZoomOut, stringResource(R.string.cd_zoom_out), tint = RkTextSecondary, modifier = Modifier.size(16.dp))
                }
                Text(
                    text = "${"%.1f".format(timelineZoom)}x",
                    fontSize = 9.5.sp,
                    fontFamily = JetBrainsMonoFontFamily,
                    color = RkTextSecondary
                )
                IconButton(
                    onClick = {
                        val nextZoom = TimelineMath.clampZoom(timelineZoom * 1.28f)
                        val newPxPerMs = with(density) { (baseDpPerSec * nextZoom).dp.toPx() / 1000f }
                        val newContentW = TimelineMath.timeToPx(timelineMaxMs, newPxPerMs)
                        viewModel.setZoom(nextZoom)
                        viewportState.centerOnPlayhead(playheadMs, newPxPerMs, newContentW)
                    },
                    modifier = Modifier
                        .size(30.dp)
                        .testTag("timeline_zoom_in_button")
                ) {
                    Icon(Icons.Filled.ZoomIn, stringResource(R.string.cd_zoom_in), tint = RkTextSecondary, modifier = Modifier.size(16.dp))
                }

                IconButton(
                    onClick = { viewModel.addTimelineMarker() },
                    modifier = Modifier
                        .size(30.dp)
                        .testTag("timeline_add_marker_button")
                ) {
                    Icon(
                        Icons.Filled.BookmarkAdd,
                        contentDescription = "Add timeline marker",
                        tint = RkSoftRed,
                        modifier = Modifier.size(16.dp)
                    )
                }
                Surface(
                    onClick = { viewModel.setRangeIn() },
                    shape = RoundedCornerShape(6.dp),
                    color = if (project.rangeInMs != null) RkDeepRedGlow else RkBackground,
                    border = BorderStroke(1.dp, if (project.rangeInMs != null) RkNeonRed else RkBorder),
                    modifier = Modifier.testTag("timeline_range_in_button")
                ) {
                    Text("I", fontSize = 10.sp, color = RkTextPrimary, modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp))
                }
                Surface(
                    onClick = { viewModel.setRangeOut() },
                    shape = RoundedCornerShape(6.dp),
                    color = if (project.rangeOutMs != null) RkDeepRedGlow else RkBackground,
                    border = BorderStroke(1.dp, if (project.rangeOutMs != null) RkNeonRed else RkBorder),
                    modifier = Modifier.testTag("timeline_range_out_button")
                ) {
                    Text("O", fontSize = 10.sp, color = RkTextPrimary, modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp))
                }
                IconButton(
                    onClick = { viewModel.adjustAllTrackHeights(-8f) },
                    modifier = Modifier
                        .size(28.dp)
                        .testTag("timeline_track_height_down")
                ) {
                    Icon(Icons.Filled.UnfoldLess, contentDescription = "Decrease track height", tint = RkTextSecondary, modifier = Modifier.size(15.dp))
                }
                IconButton(
                    onClick = { viewModel.adjustAllTrackHeights(8f) },
                    modifier = Modifier
                        .size(28.dp)
                        .testTag("timeline_track_height_up")
                ) {
                    Icon(Icons.Filled.UnfoldMore, contentDescription = "Increase track height", tint = RkTextSecondary, modifier = Modifier.size(15.dp))
                }
                IconButton(
                    onClick = { viewModel.addOrUpdateKeyframeOnSelectedClip() },
                    modifier = Modifier
                        .size(30.dp)
                        .testTag("timeline_keyframe_button")
                ) {
                    Icon(
                        Icons.Filled.Diamond,
                        contentDescription = stringResource(R.string.cd_keyframe),
                        tint = RkProGold,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }

        // ---- Dynamic Contextual Inspector Panel (when any tool is active) ----
        if (activeInspector != ActiveInspectorPanel.NONE && showBottomToolbar) {
            InspectorDrawer(
                panel = activeInspector,
                project = project,
                selectedClip = selectedClip,
                playheadMs = playheadMs,
                viewModel = viewModel,
                onImportAudio = onImportAudio,
                onClose = { viewModel.closeInspector() }
            )
        }

        // ---- Multitrack Timeline Area + Floating Red + Add FAB ----
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(RkPanel.copy(alpha = 0.85f))
                .border(1.dp, RkBorder, RoundedCornerShape(14.dp))
        ) {
            MultitrackTimelineView(
                project = project,
                playheadMs = playheadMs,
                selectedClipId = selectedClipId,
                zoom = timelineZoom,
                viewportState = viewportState,
                onScrubStart = { viewModel.setScrubbing(true) },
                onScrubTo = { viewModel.scrubTo(it, allowSnap = false) },
                onScrubEnd = { viewModel.setScrubbing(false) },
                onTapSeek = { viewModel.scrubTo(it, allowSnap = true) },
                onZoomChange = { viewModel.setZoom(it) },
                onSelectClip = { viewModel.selectClip(it) },
                onUpdateClipTimeline = { clipId, startMs, durationMs, sourceTrimStartMs, recordUndo, targetTrackId ->
                    viewModel.updateClipTimelineDirect(clipId, startMs, durationMs, sourceTrimStartMs, recordUndo, targetTrackId)
                },
                onLongPressClip = { clip ->
                    viewModel.selectClip(clip.id)
                    if (clip.trackType == TrackType.AUDIO.name) {
                        contextAudioClip = clip
                    } else {
                        contextVideoClip = clip
                    }
                },
                onLongPressEmptyTimeline = { timeMs ->
                    viewModel.scrubTo(timeMs, allowSnap = false)
                    contextEmptyTimeMs = timeMs
                },
                onToggleVisible = { viewModel.toggleTrackVisible(it) },
                onToggleLock = { viewModel.toggleTrackLocked(it) },
                onToggleMute = { viewModel.toggleTrackMuted(it) },
                onToggleSolo = { viewModel.toggleTrackSolo(it) },
                onOpenTrackOptions = { trackOptionsTarget = it },
                onManageTracks = { viewModel.setInspector(ActiveInspectorPanel.TRACKS_MANAGER) }
            )

            FloatingActionButton(
                onClick = onImportVisual,
                shape = CircleShape,
                containerColor = RkPrimaryRed,
                contentColor = RkTextPrimary,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(10.dp)
                    .size(44.dp)
                    .testTag("timeline_add_media_fab")
            ) {
                Icon(Icons.Filled.Add, contentDescription = stringResource(R.string.cd_add_media))
            }
        }

        // ---- CapCut-Style Accessible Basic Editing Quick Tools Bar (19 tools + search + favorites) ----
        if (selectedClip != null) {
            CapCutQuickToolsBar(
                selectedClip = selectedClip,
                viewModel = viewModel,
                onOpenEffects = { viewModel.setInspector(ActiveInspectorPanel.EFFECTS) },
                onOpenTransitions = { viewModel.setInspector(ActiveInspectorPanel.TRANSITIONS) },
                onOpenKeyframes = { viewModel.setInspector(ActiveInspectorPanel.KEYFRAMES) }
            )
        }

        // ---- Bottom Tool Dock (Portrait Mode) ----
        if (showBottomToolbar) {
        NeonGlassPanel(glowActive = false, cornerRadius = 16.dp, modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                BottomToolAction(
                    icon = Icons.Filled.ContentCut,
                    label = "Split",
                    active = false,
                    tag = "tool_split",
                    onClick = { viewModel.splitSelectedOrPlayheadClip() }
                )
                BottomToolAction(
                    icon = Icons.Filled.Speed,
                    label = "Speed",
                    active = activeInspector == ActiveInspectorPanel.SPEED,
                    tag = "tool_speed",
                    onClick = { viewModel.setInspector(ActiveInspectorPanel.SPEED) }
                )
                BottomToolAction(
                    icon = Icons.AutoMirrored.Filled.VolumeUp,
                    label = "Volume",
                    active = activeInspector == ActiveInspectorPanel.VOLUME_AUDIO,
                    tag = "tool_volume",
                    onClick = { viewModel.setInspector(ActiveInspectorPanel.VOLUME_AUDIO) }
                )
                BottomToolAction(
                    icon = Icons.Filled.Crop,
                    label = "Crop",
                    active = activeInspector == ActiveInspectorPanel.CROP_TRANSFORM,
                    tag = "tool_crop",
                    onClick = { viewModel.setInspector(ActiveInspectorPanel.CROP_TRANSFORM) }
                )
                BottomToolAction(
                    icon = Icons.Filled.RotateRight,
                    label = "Rotate",
                    active = false,
                    tag = "tool_rotate",
                    onClick = { viewModel.rotateSelectedClip90() }
                )
                BottomToolAction(
                    icon = Icons.Filled.Tune,
                    label = "Adjust",
                    active = false,
                    tag = "tool_adjust",
                    onClick = onOpenColorPage
                )
                BottomToolAction(
                    icon = Icons.Filled.MoreHoriz,
                    label = "More",
                    active = activeInspector == ActiveInspectorPanel.MORE_CLIP_ACTIONS,
                    tag = "tool_more",
                    onClick = { viewModel.setInspector(ActiveInspectorPanel.MORE_CLIP_ACTIONS) }
                )
            }
        }
        }
    }

    // ---- Long-Press Video / Image / Text / Effect Clip Context Menu (19 actions) ----
    contextVideoClip?.let { clip ->
        val freshClip = project.clips.firstOrNull { it.id == clip.id } ?: clip
        VideoClipContextBottomSheet(
            clip = freshClip,
            viewModel = viewModel,
            onReplaceClip = {
                contextVideoClip = null
                onReplaceClipMedia(freshClip.id)
            },
            onDismiss = { contextVideoClip = null }
        )
    }

    // ---- Long-Press Audio Clip Context Menu (23 actions + EQ & Normalizer) ----
    contextAudioClip?.let { clip ->
        val freshClip = project.clips.firstOrNull { it.id == clip.id } ?: clip
        AudioClipContextBottomSheet(
            clip = freshClip,
            viewModel = viewModel,
            onOpenNormalizer = { normalizerClip = it },
            onOpenEqualizer = { equalizerClip = it },
            onOpenFairlightEffects = onOpenFairlightPage,
            onDismiss = { contextAudioClip = null }
        )
    }

    // ---- Long-Press Empty Timeline Context Menu (7 actions) ----
    contextEmptyTimeMs?.let { timeMs ->
        EmptyTimelineContextBottomSheet(
            timeMs = timeMs,
            viewModel = viewModel,
            onDismiss = { contextEmptyTimeMs = null }
        )
    }

    normalizerClip?.let { clip ->
        val freshClip = project.clips.firstOrNull { it.id == clip.id } ?: clip
        AudioNormalizerDialog(
            clip = freshClip,
            viewModel = viewModel,
            onDismiss = { normalizerClip = null }
        )
    }

    equalizerClip?.let { clip ->
        val freshClip = project.clips.firstOrNull { it.id == clip.id } ?: clip
        AudioEqualizerDialog(
            clip = freshClip,
            viewModel = viewModel,
            onDismiss = { equalizerClip = null }
        )
    }

    trackOptionsTarget?.let { target ->
        val freshTrack = project.tracks.firstOrNull { it.id == target.id }
        if (freshTrack == null) {
            trackOptionsTarget = null
        } else {
            TrackOptionsBottomSheet(
                track = freshTrack,
                canDelete = project.tracks.size > 1,
                viewModel = viewModel,
                onRequestRename = {
                    trackOptionsTarget = null
                    renameTrackTarget = freshTrack
                },
                onDismiss = { trackOptionsTarget = null }
            )
        }
    }

    renameTrackTarget?.let { target ->
        RenameTrackDialog(
            track = target,
            onConfirm = { newName ->
                viewModel.renameTrack(target.id, newName)
                renameTrackTarget = null
            },
            onDismiss = { renameTrackTarget = null }
        )
    }
}

@Composable
private fun BottomToolAction(
    icon: ImageVector,
    label: String,
    active: Boolean,
    tag: String,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(if (active) RkDeepRedGlow else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 5.dp)
            .testTag(tag),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = if (active) RkNeonRed else RkTextPrimary,
            modifier = Modifier.size(19.dp)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = if (active) RkSoftRed else RkTextSecondary
        )
    }
}

@Composable
private fun MultitrackTimelineView(
    project: ProjectData,
    playheadMs: Long,
    selectedClipId: String?,
    zoom: Float,
    viewportState: TimelineViewportState,
    onScrubStart: () -> Unit,
    onScrubTo: (Long) -> Unit,
    onScrubEnd: () -> Unit,
    onTapSeek: (Long) -> Unit,
    onZoomChange: (Float) -> Unit,
    onSelectClip: (String) -> Unit,
    onUpdateClipTimeline: (
        clipId: String,
        startMs: Long,
        durationMs: Long,
        sourceTrimStartMs: Long,
        recordUndo: Boolean,
        targetTrackId: String?
    ) -> Unit,
    onLongPressClip: (TimelineClip) -> Unit,
    onLongPressEmptyTimeline: (Long) -> Unit,
    onToggleVisible: (String) -> Unit,
    onToggleLock: (String) -> Unit,
    onToggleMute: (String) -> Unit,
    onToggleSolo: (String) -> Unit,
    onOpenTrackOptions: (TimelineTrack) -> Unit,
    onManageTracks: () -> Unit
) {
    val baseDpPerSec = TimelineMath.BASE_DP_PER_SEC
    val dpPerSec = baseDpPerSec * zoom
    val timelineMaxMs = (project.totalDurationMs.coerceAtLeast(15_000L) + 5_000L)
    val density = LocalDensity.current
    val densityPxPerDp = density.density
    val pxPerMs = with(density) { dpPerSec.dp.toPx() / 1000f }
    val contentWidthPx = TimelineMath.timeToPx(timelineMaxMs, pxPerMs)
    val trackHeaderWidth = 82.dp

    val orderedTracks = remember(project.tracks) { project.tracks.sortedBy { it.orderIndex } }
    val latestPxPerMs by rememberUpdatedState(pxPerMs)
    val latestMaxMs by rememberUpdatedState(timelineMaxMs)
    val latestOnTapSeek by rememberUpdatedState(onTapSeek)
    val latestOnLongPressEmpty by rememberUpdatedState(onLongPressEmptyTimeline)

    Box(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Top Row: Fixed Left TRACKS Header + Interactive Scrubbing Timecode Ruler
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(32.dp)
            ) {
                Box(
                    modifier = Modifier
                        .width(trackHeaderWidth)
                        .fillMaxHeight()
                        .background(RkBackground.copy(alpha = 0.85f))
                        .border(BorderStroke(0.5.dp, RkBorder))
                        .clickable(onClick = onManageTracks)
                        .testTag("timeline_tracks_header"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "TRACKS (${orderedTracks.size})",
                        style = MaterialTheme.typography.labelSmall,
                        fontSize = 9.5.sp,
                        color = RkSoftRed,
                        maxLines = 1
                    )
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
                        onScrubStart = onScrubStart,
                        onScrubTo = onScrubTo,
                        onScrubEnd = onScrubEnd
                    )
                }
            }

            // Synchronized Multitrack Body: Single LazyColumn keeps track headers aligned with lanes
            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(4.dp),
                contentPadding = PaddingValues(vertical = 4.dp)
            ) {
                items(orderedTracks, key = { it.id }) { track ->
                    val trackRowHeightDp = track.heightDp.coerceIn(
                        MultitrackTimelineEngine.MIN_TRACK_HEIGHT_DP,
                        MultitrackTimelineEngine.MAX_TRACK_HEIGHT_DP
                    )
                    val trackClips = remember(project.clips, track.id) {
                        project.clips.filter { it.trackId == track.id }.sortedBy { it.startMs }
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(trackRowHeightDp.dp)
                    ) {
                        // Left Fixed Track Control Header (completely isolated from timeline pan/zoom)
                        Box(
                            modifier = Modifier
                                .width(trackHeaderWidth)
                                .fillMaxHeight()
                                .background(RkBackground.copy(alpha = 0.72f))
                                .border(BorderStroke(0.5.dp, RkBorder))
                        ) {
                            TrackControlPill(
                                track = track,
                                onToggleVisible = { onToggleVisible(track.id) },
                                onToggleLock = { onToggleLock(track.id) },
                                onToggleMute = { onToggleMute(track.id) },
                                onToggleSolo = { onToggleSolo(track.id) },
                                onOpenTrackOptions = { onOpenTrackOptions(track) }
                            )
                        }

                        // Right Interactive Track Lane: 1-finger horizontal scroll, 2-finger pinch/pan, tap seek, long-press menu
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .background(
                                    if (!track.visible) RkBackground.copy(alpha = 0.22f)
                                    else RkBackground.copy(alpha = 0.45f)
                                )
                                .clipToBounds()
                                .timelineCanvasNavigation(
                                    viewportState = viewportState,
                                    currentZoom = zoom,
                                    baseDpPerSec = baseDpPerSec,
                                    densityPxPerDp = densityPxPerDp,
                                    contentWidthPx = contentWidthPx,
                                    onZoomChange = onZoomChange
                                )
                                .pointerInput(viewportState) {
                                    detectTapGestures(
                                        onTap = { offset ->
                                            val ms = TimelineMath.pxToTimeMs(
                                                viewportState.scrollOffsetPx + offset.x,
                                                latestPxPerMs,
                                                latestMaxMs
                                            )
                                            latestOnTapSeek(ms)
                                        },
                                        onLongPress = { offset ->
                                            val ms = TimelineMath.pxToTimeMs(
                                                viewportState.scrollOffsetPx + offset.x,
                                                latestPxPerMs,
                                                latestMaxMs
                                            )
                                            latestOnLongPressEmpty(ms)
                                        }
                                    )
                                }
                        ) {
                            val scrollPx = viewportState.scrollOffsetPx
                            val avgRowStepPx = with(density) { (trackRowHeightDp + 4f).dp.toPx() }
                            trackClips.forEach { clip ->
                                val clipStartPx = TimelineMath.timeToPx(clip.startMs, pxPerMs) - scrollPx
                                val widthDp = ((clip.durationMs / 1000f) * dpPerSec).coerceAtLeast(42f).dp
                                TimelineClipBlock(
                                    clip = clip,
                                    selected = clip.id == selectedClipId,
                                    trackLocked = track.locked,
                                    orderedTracks = orderedTracks,
                                    avgRowStepPx = avgRowStepPx,
                                    viewportState = viewportState,
                                    pxPerMs = pxPerMs,
                                    onClick = { onSelectClip(clip.id) },
                                    onLongClick = { onLongPressClip(clip) },
                                    onUpdateClipTimeline = onUpdateClipTimeline,
                                    modifier = Modifier
                                        .offset { IntOffset(clipStartPx.roundToInt(), 0) }
                                        .width(widthDp)
                                        .fillMaxHeight()
                                )
                            }
                        }
                    }
                }
            }
        }

        // Full-Height Draggable Playhead Needle + Cap Overlay across Ruler, Video, and Audio Tracks
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(start = trackHeaderWidth)
        ) {
            TimelinePlayheadOverlay(
                playheadMs = playheadMs,
                frameRate = project.frameRate,
                viewportState = viewportState,
                pxPerMs = pxPerMs,
                timelineMaxMs = timelineMaxMs,
                contentWidthPx = contentWidthPx,
                onScrubStart = onScrubStart,
                onScrubTo = onScrubTo,
                onScrubEnd = onScrubEnd
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun TrackControlPill(
    track: TimelineTrack,
    onToggleVisible: () -> Unit,
    onToggleLock: () -> Unit,
    onToggleMute: () -> Unit,
    onToggleSolo: () -> Unit,
    onOpenTrackOptions: () -> Unit
) {
    val isAudio = track.type == TrackType.AUDIO.name
    val typeAccent = when (track.type) {
        TrackType.AUDIO.name -> Color(0xFF8B5CF6)
        TrackType.TEXT.name -> RkTrackTextAccent
        TrackType.SUBTITLE.name -> Color(0xFF22D3EE)
        TrackType.OVERLAY.name, TrackType.IMAGE.name -> RkTrackOverlayAccent
        TrackType.EFFECT.name -> RkTrackEffectAccent
        else -> RkNeonRed
    }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 3.dp, vertical = 1.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(RkPanelElevated)
            .border(
                width = if (track.solo) 1.dp else 0.5.dp,
                color = if (track.solo) RkProGold else RkBorder,
                shape = RoundedCornerShape(8.dp)
            )
            .combinedClickable(
                onClick = onOpenTrackOptions,
                onLongClick = onOpenTrackOptions
            )
            .padding(horizontal = 4.dp, vertical = 2.dp)
            .testTag("track_header_${track.id}"),
        verticalArrangement = Arrangement.SpaceEvenly
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(5.dp)
                    .clip(CircleShape)
                    .background(typeAccent)
            )
            Text(
                text = track.name,
                style = MaterialTheme.typography.labelSmall,
                fontSize = 9.5.sp,
                color = if (track.visible) RkTextPrimary else RkTextSecondary.copy(alpha = 0.5f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (isAudio) {
                Icon(
                    imageVector = if (track.muted) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
                    contentDescription = stringResource(R.string.cd_track_mute),
                    tint = if (track.muted) RkNeonRed else RkTextPrimary,
                    modifier = Modifier
                        .size(15.dp)
                        .clickable(onClick = onToggleMute)
                )
                Surface(
                    onClick = onToggleSolo,
                    shape = RoundedCornerShape(3.dp),
                    color = if (track.solo) RkProGold else RkBackground
                ) {
                    Text(
                        text = "S",
                        fontSize = 8.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (track.solo) Color.Black else RkTextSecondary,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                    )
                }
            } else {
                Icon(
                    imageVector = if (track.visible) Icons.Filled.Visibility else Icons.Filled.VisibilityOff,
                    contentDescription = stringResource(R.string.cd_track_visibility),
                    tint = if (track.visible) RkTextPrimary else RkTextSecondary,
                    modifier = Modifier
                        .size(15.dp)
                        .clickable(onClick = onToggleVisible)
                )
            }
            Icon(
                imageVector = if (track.locked) Icons.Filled.Lock else Icons.Filled.LockOpen,
                contentDescription = stringResource(R.string.cd_track_lock),
                tint = if (track.locked) RkProGold else RkTextSecondary,
                modifier = Modifier
                    .size(14.dp)
                    .clickable(onClick = onToggleLock)
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun TimelineClipBlock(
    clip: TimelineClip,
    selected: Boolean,
    trackLocked: Boolean,
    orderedTracks: List<TimelineTrack>,
    avgRowStepPx: Float,
    viewportState: TimelineViewportState,
    pxPerMs: Float,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onUpdateClipTimeline: (
        clipId: String,
        startMs: Long,
        durationMs: Long,
        sourceTrimStartMs: Long,
        recordUndo: Boolean,
        targetTrackId: String?
    ) -> Unit,
    modifier: Modifier = Modifier
) {
    val latestClip by rememberUpdatedState(clip)
    val latestPxPerMs by rememberUpdatedState(pxPerMs)
    val latestSelected by rememberUpdatedState(selected)
    val latestLocked by rememberUpdatedState(trackLocked)
    val latestTracks by rememberUpdatedState(orderedTracks)
    val latestRowStepPx by rememberUpdatedState(avgRowStepPx)
    val latestOnUpdate by rememberUpdatedState(onUpdateClipTimeline)

    val bgColor = when (clip.trackType) {
        TrackType.AUDIO.name -> RkTrackAudio
        TrackType.TEXT.name -> RkTrackText
        TrackType.SUBTITLE.name -> Color(0xFF0E3440)
        TrackType.OVERLAY.name, TrackType.IMAGE.name -> RkTrackOverlay
        TrackType.EFFECT.name -> RkTrackEffect
        else -> RkTrackVideo
    }
    val accent = when (clip.trackType) {
        TrackType.AUDIO.name -> Color(0xFF8B5CF6)
        TrackType.TEXT.name -> RkTrackTextAccent
        TrackType.SUBTITLE.name -> Color(0xFF22D3EE)
        TrackType.OVERLAY.name, TrackType.IMAGE.name -> RkTrackOverlayAccent
        TrackType.EFFECT.name -> RkTrackEffectAccent
        else -> RkNeonRed
    }

    Box(
        modifier = modifier
            .padding(vertical = 2.dp, horizontal = 1.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(bgColor)
            .border(
                width = if (selected) 2.dp else 1.dp,
                color = if (selected) RkNeonRed else accent.copy(alpha = 0.55f),
                shape = RoundedCornerShape(8.dp)
            )
            // Selected unlocked clip body can be dragged BOTH horizontally (time) AND vertically (across compatible unlocked tracks)!
            .pointerInput(clip.id, viewportState) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    if (!latestSelected || latestLocked) return@awaitEachGesture
                    var dragging = false
                    var accumX = 0f
                    var accumY = 0f
                    var totalDxPx = 0f
                    var totalDyPx = 0f
                    val slop = viewConfiguration.touchSlop
                    val initialClip = latestClip
                    val initialTrackIdx = latestTracks.indexOfFirst { it.id == initialClip.trackId }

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
                                // Record single undo snapshot at start of clip move
                                latestOnUpdate(
                                    initialClip.id,
                                    initialClip.startMs,
                                    initialClip.durationMs,
                                    initialClip.sourceTrimStartMs,
                                    true,
                                    null
                                )
                            }
                        }
                        if (dragging && (delta.x != 0f || delta.y != 0f)) {
                            active.consume()
                            totalDxPx += delta.x
                            totalDyPx += delta.y
                            val deltaMs = (totalDxPx / latestPxPerMs.coerceAtLeast(0.0001f)).toLong()
                            val nextStart = (initialClip.startMs + deltaMs).coerceAtLeast(0L)

                            val rowDelta = (totalDyPx / latestRowStepPx.coerceAtLeast(36f)).roundToInt()
                            var resolvedTrackId: String? = null
                            if (rowDelta != 0 && initialTrackIdx >= 0) {
                                val tracks = latestTracks
                                val desiredIdx = (initialTrackIdx + rowDelta).coerceIn(0, tracks.lastIndex)
                                val candidate = tracks.getOrNull(desiredIdx)
                                if (candidate != null &&
                                    candidate.id != latestClip.trackId &&
                                    !candidate.locked &&
                                    MultitrackTimelineEngine.canTrackAcceptClip(candidate.type, initialClip)
                                ) {
                                    resolvedTrackId = candidate.id
                                }
                            }
                            latestOnUpdate(
                                initialClip.id,
                                nextStart,
                                initialClip.durationMs,
                                initialClip.sourceTrimStartMs,
                                false,
                                resolvedTrackId
                            )
                        }
                    }
                    if (dragging) {
                        viewportState.interactionMode = TimelineInteractionMode.IDLE
                    }
                }
            }
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            )
            .testTag("timeline_clip_${clip.id}")
    ) {
        val isVisualMediaClip = clip.trackType == TrackType.VIDEO.name ||
            clip.trackType == TrackType.IMAGE.name ||
            clip.trackType == TrackType.OVERLAY.name
        if (isVisualMediaClip && clip.thumbnailPaths.isNotEmpty()) {
            Row(modifier = Modifier.fillMaxSize()) {
                clip.thumbnailPaths.take(5).forEach { path ->
                    val f = File(path)
                    if (f.exists()) {
                        Image(
                            painter = rememberAsyncImagePainter(f),
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                        )
                    }
                }
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.22f))
            )
        } else if (clip.trackType == TrackType.AUDIO.name) {
            val peaks = clip.audio.waveformPeaks.ifEmpty { List(24) { 0.2f + (it % 5) * 0.14f } }
            val beatFracs = clip.audio.beatMarkersMs.map { it.toFloat() / clip.durationMs.coerceAtLeast(1L) }
            AudioWaveformCanvas(
                peaks = peaks,
                beatMarkersFraction = beatFracs,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 4.dp, vertical = 4.dp)
            )
        }

        // Clip Label + Speed/Keyframe/Group/Blend badges
        Row(
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(horizontal = if (selected) 15.dp else 5.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            if (clip.trackType == TrackType.AUDIO.name) {
                Icon(Icons.Filled.MusicNote, null, tint = RkTextPrimary, modifier = Modifier.size(11.dp))
            } else if (clip.trackType == TrackType.SUBTITLE.name) {
                Icon(Icons.Filled.Subtitles, null, tint = Color(0xFF22D3EE), modifier = Modifier.size(11.dp))
            }
            Text(
                text = clip.title,
                style = MaterialTheme.typography.labelSmall,
                color = RkTextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (clip.speed != 1f) {
                Text("${"%.1f".format(clip.speed)}x", style = MaterialTheme.typography.labelSmall, color = RkProGold)
            }
            if (!clip.groupId.isNullOrBlank()) {
                Text("GRP", fontSize = 8.5.sp, fontWeight = FontWeight.Bold, color = RkProGold)
            }
            if (clip.blendMode != BlendModeOption.NORMAL.name) {
                Text(clip.blendMode.take(3), fontSize = 8.5.sp, color = RkTrackOverlayAccent)
            }
            if (clip.effectsStack.isNotEmpty()) {
                Text("FX${clip.effectsStack.size}", fontSize = 9.sp, color = RkNeonRed)
            }
            if (clip.transitionId != "none" && clip.transitionId.isNotBlank()) {
                Text("TR", fontSize = 9.sp, color = Color(0xFF38BDF8))
            }
        }

        // Keyframe diamonds rendered on clip
        if (clip.keyframes.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = if (selected) 14.dp else 3.dp, bottom = 3.dp),
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                clip.keyframes.take(5).forEach { _ ->
                    Icon(Icons.Filled.Diamond, null, tint = RkProGold, modifier = Modifier.size(10.dp))
                }
            }
        }

        // Dedicated Left & Right Trim Handles when clip is selected and track is unlocked
        if (selected && !trackLocked) {
            ClipEdgeTrimHandle(
                isLeft = true,
                clip = clip,
                viewportState = viewportState,
                pxPerMs = pxPerMs,
                onUpdateClipTimeline = { id, start, dur, trim, undo ->
                    onUpdateClipTimeline(id, start, dur, trim, undo, null)
                },
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .testTag("timeline_clip_trim_left_${clip.id}")
            )
            ClipEdgeTrimHandle(
                isLeft = false,
                clip = clip,
                viewportState = viewportState,
                pxPerMs = pxPerMs,
                onUpdateClipTimeline = { id, start, dur, trim, undo ->
                    onUpdateClipTimeline(id, start, dur, trim, undo, null)
                },
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .testTag("timeline_clip_trim_right_${clip.id}")
            )
        }
    }
}

@Composable
internal fun ClipEdgeTrimHandle(
    isLeft: Boolean,
    clip: TimelineClip,
    viewportState: TimelineViewportState,
    pxPerMs: Float,
    onUpdateClipTimeline: (clipId: String, startMs: Long, durationMs: Long, sourceTrimStartMs: Long, recordUndo: Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val latestClip by rememberUpdatedState(clip)
    val latestPxPerMs by rememberUpdatedState(pxPerMs)
    val latestOnUpdate by rememberUpdatedState(onUpdateClipTimeline)

    Box(
        modifier = modifier
            .width(14.dp)
            .fillMaxHeight()
            .background(
                RkNeonRed.copy(alpha = 0.92f),
                RoundedCornerShape(
                    topStart = if (isLeft) 6.dp else 0.dp,
                    bottomStart = if (isLeft) 6.dp else 0.dp,
                    topEnd = if (!isLeft) 6.dp else 0.dp,
                    bottomEnd = if (!isLeft) 6.dp else 0.dp
                )
            )
            .pointerInput(clip.id, isLeft, viewportState) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    down.consume()
                    val initial = latestClip
                    var totalDx = 0f
                    viewportState.interactionMode = if (isLeft) {
                        TimelineInteractionMode.TRIMMING_CLIP_LEFT
                    } else {
                        TimelineInteractionMode.TRIMMING_CLIP_RIGHT
                    }
                    // Single undo checkpoint at trim start
                    latestOnUpdate(initial.id, initial.startMs, initial.durationMs, initial.sourceTrimStartMs, true)

                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Main)
                        if (event.changes.count { it.pressed } >= 2) break
                        val active = event.changes.firstOrNull { it.id == down.id }
                        if (active == null || !active.pressed) break
                        val dx = active.positionChange().x
                        if (dx != 0f) {
                            active.consume()
                            totalDx += dx
                            val deltaMs = (totalDx / latestPxPerMs.coerceAtLeast(0.0001f)).toLong()
                            val trimmed = TimelineMath.applyTrimDelta(initial, isLeftHandle = isLeft, deltaMs = deltaMs)
                            latestOnUpdate(
                                trimmed.id,
                                trimmed.startMs,
                                trimmed.durationMs,
                                trimmed.sourceTrimStartMs,
                                false
                            )
                        }
                    }
                    viewportState.interactionMode = TimelineInteractionMode.IDLE
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .width(2.5.dp)
                .height(18.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(Color.White.copy(alpha = 0.9f))
        )
    }
}

@Composable
private fun InspectorDrawer(
    panel: ActiveInspectorPanel,
    project: ProjectData,
    selectedClip: TimelineClip?,
    playheadMs: Long,
    viewModel: EditorViewModel,
    onImportAudio: () -> Unit,
    onClose: () -> Unit
) {
    NeonGlassPanel(glowActive = true, modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = panel.name.replace('_', ' '),
                    style = MaterialTheme.typography.titleSmall,
                    color = RkSoftRed
                )
                IconButton(onClick = onClose, modifier = Modifier.size(28.dp)) {
                    Icon(Icons.Filled.Close, "Close inspector", tint = RkTextSecondary, modifier = Modifier.size(18.dp))
                }
            }

            when (panel) {
                ActiveInspectorPanel.SPEED -> {
                    val spd = selectedClip?.speed ?: 1f
                    RkLabeledSlider(
                        label = "Playback Speed",
                        value = spd,
                        valueRange = 0.25f..4.0f,
                        displayValue = "${"%.2f".format(spd)}x",
                        onValueChange = { viewModel.setClipSpeed(it) }
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(0.5f, 1.0f, 1.5f, 2.0f).forEach { preset ->
                            FilterChip(
                                selected = kotlin.math.abs(spd - preset) < 0.05f,
                                onClick = { viewModel.setClipSpeed(preset) },
                                label = { Text("${preset}x") },
                                colors = FilterChipDefaults.filterChipColors(selectedContainerColor = RkPrimaryRed)
                            )
                        }
                        FilterChip(
                            selected = selectedClip?.reversed == true,
                            onClick = { viewModel.toggleClipReverse() },
                            label = { Text("Reverse") },
                            colors = FilterChipDefaults.filterChipColors(selectedContainerColor = RkPrimaryRed)
                        )
                    }
                }

                ActiveInspectorPanel.VOLUME_AUDIO -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(220.dp)
                    ) {
                        AudioMixerPanel(
                            project = project,
                            selectedClip = selectedClip,
                            viewModel = viewModel,
                            onImportAudio = onImportAudio
                        )
                    }
                }

                ActiveInspectorPanel.CROP_TRANSFORM -> {
                    val clip = selectedClip
                    if (clip == null) {
                        Text("Select a clip on the timeline to transform.", style = MaterialTheme.typography.bodySmall, color = RkTextSecondary)
                    } else {
                        RkLabeledSlider("Scale / Crop Zoom", clip.scale, 0.25f..3.0f, "${"%.2f".format(clip.scale)}x", { v -> viewModel.updateSelectedClip { it.copy(scale = v) } })
                        RkLabeledSlider("Opacity", clip.opacity, 0.05f..1f, "${(clip.opacity * 100).toInt()}%", { v -> viewModel.updateSelectedClip { it.copy(opacity = v) } })
                        RkLabeledSlider("Rotation", clip.rotationDeg, 0f..360f, "${clip.rotationDeg.toInt()}°", { v -> viewModel.updateSelectedClip { it.copy(rotationDeg = v) } })
                        val maxDurSec = (maxOf(clip.sourceDurationMs, clip.durationMs, 15_000L) / 1000f).coerceAtMost(120f)
                        RkLabeledSlider(
                            label = "Clip Duration",
                            value = (clip.durationMs / 1000f).coerceIn(0.2f, maxDurSec),
                            valueRange = 0.2f..maxDurSec,
                            displayValue = "${"%.1f".format(clip.durationMs / 1000f)}s",
                            onValueChange = { sec -> viewModel.setSelectedClipDuration((sec * 1000f).toLong()) }
                        )
                        Text("Blend Mode", style = MaterialTheme.typography.labelSmall, color = RkTextSecondary)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(BlendModeOption.entries) { bm ->
                                FilterChip(
                                    selected = clip.blendMode == bm.name,
                                    onClick = { viewModel.setSelectedClipBlendMode(bm) },
                                    label = { Text(bm.label, fontSize = 11.sp) },
                                    colors = FilterChipDefaults.filterChipColors(selectedContainerColor = RkPrimaryRed)
                                )
                            }
                        }
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            item {
                                OutlinedButton(onClick = { viewModel.toggleFlipH() }) {
                                    Icon(Icons.Filled.Flip, null, tint = RkTextPrimary, modifier = Modifier.size(15.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Flip H", color = RkTextPrimary, fontSize = 11.sp)
                                }
                            }
                            item {
                                OutlinedButton(onClick = { viewModel.toggleFlipV() }) {
                                    Text("Flip V", color = RkTextPrimary, fontSize = 11.sp)
                                }
                            }
                            item {
                                OutlinedButton(onClick = { viewModel.moveSelectedClipToAdjacentTrack(true) }) {
                                    Text("Track ↑", color = RkTextPrimary, fontSize = 11.sp)
                                }
                            }
                            item {
                                OutlinedButton(onClick = { viewModel.moveSelectedClipToAdjacentTrack(false) }) {
                                    Text("Track ↓", color = RkTextPrimary, fontSize = 11.sp)
                                }
                            }
                            item {
                                OutlinedButton(onClick = { viewModel.trimSelectedClip(0L, -500L) }) {
                                    Text("Trim -0.5s", color = RkTextPrimary, fontSize = 11.sp)
                                }
                            }
                        }
                    }
                }

                ActiveInspectorPanel.TEXT_EDITOR -> {
                    val textStyle = selectedClip?.textStyle
                    if (textStyle == null) {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            item {
                                Button(
                                    onClick = { viewModel.addTextClip("RK DAVINCI", "Cinema Title", TextAnimationPreset.NEON_GLOW) },
                                    colors = ButtonDefaults.buttonColors(containerColor = RkPrimaryRed)
                                ) { Text("+ Title") }
                            }
                            item {
                                OutlinedButton(onClick = { viewModel.addTextClip("Lower Third • Editor", "Lower Third", TextAnimationPreset.SLIDE_UP) }) {
                                    Text("+ Lower Third", color = RkTextPrimary)
                                }
                            }
                            item {
                                OutlinedButton(onClick = { viewModel.addSubtitleClip("Subtitle Caption") }) {
                                    Text("+ Subtitle", color = RkTextPrimary)
                                }
                            }
                        }
                    } else {
                        OutlinedTextField(
                            value = textStyle.content,
                            onValueChange = { txt ->
                                viewModel.updateSelectedClip {
                                    it.copy(title = txt.take(22), textStyle = textStyle.copy(content = txt))
                                }
                            },
                            label = { Text("Text Content") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        RkLabeledSlider(
                            label = "Font Size",
                            value = textStyle.fontSizeSp,
                            valueRange = 14f..54f,
                            displayValue = "${textStyle.fontSizeSp.toInt()}sp",
                            onValueChange = { sz -> viewModel.updateSelectedClip { it.copy(textStyle = textStyle.copy(fontSizeSp = sz)) } }
                        )
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(TextAnimationPreset.entries) { anim ->
                                FilterChip(
                                    selected = textStyle.animation == anim.name,
                                    onClick = { viewModel.updateSelectedClip { it.copy(textStyle = textStyle.copy(animation = anim.name)) } },
                                    label = { Text(anim.label, fontSize = 11.sp) },
                                    colors = FilterChipDefaults.filterChipColors(selectedContainerColor = RkPrimaryRed)
                                )
                            }
                        }
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            val swatches = listOf(
                                "White" to 0xFFFFFFFFL,
                                "Neon Red" to 0xFFFF003CL,
                                "Gold" to 0xFFFFC107L,
                                "Cyan" to 0xFF00E5FFL,
                                "Emerald" to 0xFF10B981L
                            )
                            items(swatches) { (name, argb) ->
                                FilterChip(
                                    selected = textStyle.colorArgb == argb,
                                    onClick = { viewModel.updateSelectedClip { it.copy(textStyle = textStyle.copy(colorArgb = argb)) } },
                                    label = { Text(name, fontSize = 11.sp) },
                                    colors = FilterChipDefaults.filterChipColors(selectedContainerColor = Color(argb).copy(alpha = 0.35f))
                                )
                            }
                        }
                    }
                }

                ActiveInspectorPanel.EFFECTS -> {
                    EffectsLibraryPanel(
                        selectedClip = selectedClip,
                        viewModel = viewModel,
                        compact = true
                    )
                }

                ActiveInspectorPanel.TRANSITIONS -> {
                    TransitionsLibraryPanel(
                        selectedClip = selectedClip,
                        customPresets = project.customTransitionPresets,
                        viewModel = viewModel,
                        compact = true
                    )
                }

                ActiveInspectorPanel.STICKERS -> {
                    val stickers = listOf("REC ●" to "● REC", "FIRE" to "🔥", "STAR" to "★ PRO", "LIVE" to "LIVE", "4K" to "4K UHD", "CUT" to "🎬")
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(stickers) { (label, icon) ->
                            OutlinedButton(onClick = { viewModel.addStickerClip(label, icon) }) {
                                Text(icon, color = RkTextPrimary)
                            }
                        }
                    }
                }

                ActiveInspectorPanel.KEYFRAMES -> {
                    KeyframeGraphPanel(
                        selectedClip = selectedClip,
                        playheadMs = playheadMs,
                        viewModel = viewModel
                    )
                }

                ActiveInspectorPanel.ASSETS_STOCK, ActiveInspectorPanel.TEMPLATES_QUICK -> {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        item {
                            Button(
                                onClick = { viewModel.addGeneratedStockClip("Neon Pulse", 0xFF1A0208.toInt(), 0xFF59041B.toInt(), 0xFFFF003C.toInt()) },
                                colors = ButtonDefaults.buttonColors(containerColor = RkPrimaryRed)
                            ) { Text("+ Neon MP4") }
                        }
                        item {
                            OutlinedButton(onClick = { viewModel.addGeneratedStockClip("Cyber Haze", 0xFF070C1F.toInt(), 0xFF1A1038.toInt(), 0xFF00E5FF.toInt()) }) {
                                Text("+ Cyber MP4", color = RkTextPrimary)
                            }
                        }
                        item {
                            OutlinedButton(onClick = { viewModel.addBuiltInSoundFx("Neon Whoosh", 2.5f) }) {
                                Text("+ Whoosh WAV", color = RkTextPrimary)
                            }
                        }
                        item {
                            OutlinedButton(onClick = { viewModel.addBuiltInSoundFx("Ambient Pad", 4f) }) {
                                Text("+ Pad WAV", color = RkTextPrimary)
                            }
                        }
                    }
                }

                ActiveInspectorPanel.TRACKS_MANAGER -> {
                    var renamingTrack by remember { mutableStateOf<TimelineTrack?>(null) }
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(TrackType.entries) { t ->
                            FilterChip(
                                selected = false,
                                onClick = { viewModel.addTrack(t) },
                                label = { Text("+ ${t.label}", fontSize = 11.sp) },
                                modifier = Modifier.testTag("tracks_mgr_add_${t.name.lowercase()}")
                            )
                        }
                    }
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 210.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        val sortedTracks = project.tracks.sortedBy { it.orderIndex }
                        items(sortedTracks, key = { it.id }) { track ->
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = RkBackground,
                                border = BorderStroke(0.5.dp, RkBorder)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 8.dp, vertical = 4.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = track.name,
                                            style = MaterialTheme.typography.bodySmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = RkTextPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${track.type} • ${track.heightDp.roundToInt()}dp",
                                            fontSize = 9.5.sp,
                                            color = RkTextSecondary
                                        )
                                    }
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        IconButton(onClick = { renamingTrack = track }, modifier = Modifier.size(28.dp)) {
                                            Icon(Icons.Filled.Edit, "Rename track", tint = RkTextSecondary, modifier = Modifier.size(15.dp))
                                        }
                                        IconButton(onClick = { viewModel.duplicateTrack(track.id) }, modifier = Modifier.size(28.dp)) {
                                            Icon(Icons.Filled.ContentCopy, "Duplicate track", tint = RkTextSecondary, modifier = Modifier.size(15.dp))
                                        }
                                        IconButton(onClick = { viewModel.reorderTrack(track.id, true) }, modifier = Modifier.size(28.dp)) {
                                            Icon(Icons.Filled.ArrowUpward, "Move track up", tint = RkTextSecondary, modifier = Modifier.size(15.dp))
                                        }
                                        IconButton(onClick = { viewModel.reorderTrack(track.id, false) }, modifier = Modifier.size(28.dp)) {
                                            Icon(Icons.Filled.ArrowDownward, "Move track down", tint = RkTextSecondary, modifier = Modifier.size(15.dp))
                                        }
                                        if (sortedTracks.size > 1) {
                                            IconButton(onClick = { viewModel.deleteTrack(track.id) }, modifier = Modifier.size(28.dp)) {
                                                Icon(Icons.Filled.Delete, "Delete track", tint = RkNeonRed, modifier = Modifier.size(15.dp))
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                    renamingTrack?.let { tr ->
                        RenameTrackDialog(
                            track = tr,
                            onConfirm = { newName ->
                                viewModel.renameTrack(tr.id, newName)
                                renamingTrack = null
                            },
                            onDismiss = { renamingTrack = null }
                        )
                    }
                }

                ActiveInspectorPanel.MORE_CLIP_ACTIONS -> {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        item { OutlinedButton(onClick = { viewModel.duplicateSelectedClip() }) { Icon(Icons.Filled.ContentCopy, null, Modifier.size(15.dp)); Spacer(Modifier.width(4.dp)); Text("Duplicate", fontSize = 12.sp, color = RkTextPrimary) } }
                        item { OutlinedButton(onClick = { viewModel.copySelectedClip() }) { Text("Copy", fontSize = 12.sp, color = RkTextPrimary) } }
                        item { OutlinedButton(onClick = { viewModel.cutSelectedClip() }) { Text("Cut", fontSize = 12.sp, color = RkTextPrimary) } }
                        item { OutlinedButton(onClick = { viewModel.pasteClipAtPlayhead() }) { Icon(Icons.Filled.ContentPaste, null, Modifier.size(15.dp)); Spacer(Modifier.width(4.dp)); Text("Paste", fontSize = 12.sp, color = RkTextPrimary) } }
                        item { OutlinedButton(onClick = { viewModel.freezeFrameSelectedClip() }) { Text("Freeze Frame", fontSize = 12.sp, color = RkTextPrimary) } }
                        item { OutlinedButton(onClick = { viewModel.moveSelectedClip(-500L) }) { Text("Nudge -0.5s", fontSize = 12.sp, color = RkTextPrimary) } }
                        item { OutlinedButton(onClick = { viewModel.moveSelectedClip(500L) }) { Text("Nudge +0.5s", fontSize = 12.sp, color = RkTextPrimary) } }
                        item {
                            Button(
                                onClick = { viewModel.deleteSelectedClip(ripple = true) },
                                colors = ButtonDefaults.buttonColors(containerColor = RkNeonRed)
                            ) {
                                Icon(Icons.Filled.Delete, null, modifier = Modifier.size(15.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Ripple Delete", fontSize = 12.sp)
                            }
                        }
                    }
                }

                ActiveInspectorPanel.NONE -> Unit
            }
        }
    }
}

private data class TimelineContextMenuItem(
    val id: String,
    val label: String,
    val icon: ImageVector,
    val accent: Boolean = false
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun VideoClipContextBottomSheet(
    clip: TimelineClip,
    viewModel: EditorViewModel,
    onReplaceClip: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val actions = remember(clip.reversed, clip.stabilizationStrength, clip.audioLinked, clip.groupId) {
        listOf(
            TimelineContextMenuItem("split", "Split", Icons.Filled.ContentCut),
            TimelineContextMenuItem("cut", "Cut", Icons.Filled.ContentCut),
            TimelineContextMenuItem("copy", "Copy", Icons.Filled.ContentCopy),
            TimelineContextMenuItem("paste", "Paste", Icons.Filled.ContentPaste),
            TimelineContextMenuItem("duplicate", "Duplicate", Icons.Filled.ContentCopy),
            TimelineContextMenuItem("delete", "Delete", Icons.Filled.Delete, accent = true),
            TimelineContextMenuItem("trim", "Trim -0.5s", Icons.Filled.Tune),
            TimelineContextMenuItem("ripple_delete", "Ripple Delete", Icons.Filled.Delete, accent = true),
            TimelineContextMenuItem("move_track_up", "Move Track ↑", Icons.Filled.ArrowUpward),
            TimelineContextMenuItem("move_track_down", "Move Track ↓", Icons.Filled.ArrowDownward),
            TimelineContextMenuItem("detach_audio", "Detach Audio", Icons.Filled.AudioFile),
            TimelineContextMenuItem("replace", "Replace Clip", Icons.Filled.FindReplace),
            TimelineContextMenuItem("speed", "Speed", Icons.Filled.Speed),
            TimelineContextMenuItem("reverse", if (clip.reversed) "Un-Reverse" else "Reverse", Icons.Filled.Replay),
            TimelineContextMenuItem("freeze", "Freeze Frame", Icons.Filled.PauseCircle),
            TimelineContextMenuItem("crop", "Crop & Blend", Icons.Filled.Crop),
            TimelineContextMenuItem("transform", "Transform", Icons.Filled.Transform),
            TimelineContextMenuItem("stabilize", if (clip.stabilizationStrength > 0.05f) "Stab: ${(clip.stabilizationStrength * 100).toInt()}%" else "Stabilization", Icons.Filled.AutoFixHigh),
            TimelineContextMenuItem("marker", "Add Marker", Icons.Filled.BookmarkAdd),
            TimelineContextMenuItem("group", if (clip.groupId.isNullOrBlank()) "Group" else "Ungroup", Icons.Filled.FolderCopy),
            TimelineContextMenuItem("link_audio", if (clip.audioLinked) "Unlink Audio" else "Link Audio", if (clip.audioLinked) Icons.Filled.LinkOff else Icons.Filled.Link)
        )
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = RkPanel,
        contentColor = RkTextPrimary
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Clip Actions • ${clip.title}", style = MaterialTheme.typography.titleSmall, color = RkTextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        "${formatDurationShort(clip.durationMs)} • ${clip.speed}x${if (clip.reversed) " • REV" else ""}",
                        style = MaterialTheme.typography.labelSmall,
                        color = RkSoftRed
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Filled.Close, "Close clip menu", tint = RkTextSecondary)
                }
            }
            HorizontalDivider(color = RkBorder)

            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 104.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.fillMaxWidth().heightIn(max = 390.dp).testTag("video_clip_context_grid")
            ) {
                items(actions, key = { it.id }) { act ->
                    Surface(
                        onClick = {
                            viewModel.selectClip(clip.id)
                            when (act.id) {
                                "split" -> viewModel.splitSelectedOrPlayheadClip()
                                "cut" -> viewModel.cutSelectedClip()
                                "copy" -> viewModel.copySelectedClip()
                                "paste" -> viewModel.pasteClipAtPlayhead()
                                "duplicate" -> viewModel.duplicateSelectedClip()
                                "delete" -> viewModel.deleteSelectedClip(ripple = false)
                                "trim" -> viewModel.trimSelectedClip(0L, -500L)
                                "ripple_delete" -> viewModel.deleteSelectedClip(ripple = true)
                                "move_track_up" -> viewModel.moveSelectedClipToAdjacentTrack(true)
                                "move_track_down" -> viewModel.moveSelectedClipToAdjacentTrack(false)
                                "detach_audio" -> viewModel.detachAudioFromClip(clip.id)
                                "replace" -> { onReplaceClip(); return@Surface }
                                "speed" -> viewModel.setInspector(ActiveInspectorPanel.SPEED)
                                "reverse" -> viewModel.toggleClipReverse(clip.id)
                                "freeze" -> viewModel.freezeFrameSelectedClip()
                                "crop", "transform" -> viewModel.setInspector(ActiveInspectorPanel.CROP_TRANSFORM)
                                "stabilize" -> viewModel.setClipStabilization(clip.id, if (clip.stabilizationStrength > 0.05f) 0f else 0.65f)
                                "marker" -> viewModel.addMarkerAt(clip.startMs, clip.title.take(12))
                                "group" -> {
                                    if (clip.groupId.isNullOrBlank()) viewModel.groupClip(clip.id, "Group 1")
                                    else viewModel.ungroupClip(clip.id)
                                }
                                "link_audio" -> viewModel.toggleLinkAudio(clip.id)
                            }
                            onDismiss()
                        },
                        shape = RoundedCornerShape(10.dp),
                        color = if (act.accent) RkDeepRedGlow.copy(0.65f) else RkBackground,
                        border = BorderStroke(1.dp, if (act.accent) RkNeonRed.copy(0.75f) else RkBorder),
                        modifier = Modifier.testTag("video_ctx_${act.id}")
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(act.icon, contentDescription = null, tint = if (act.accent) RkNeonRed else RkTextPrimary, modifier = Modifier.size(18.dp))
                            Text(act.label, fontSize = 10.5.sp, color = RkTextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EmptyTimelineContextBottomSheet(
    timeMs: Long,
    viewModel: EditorViewModel,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val actions = listOf(
        TimelineContextMenuItem("add_video", "Add Video Track", Icons.Filled.Movie),
        TimelineContextMenuItem("add_audio", "Add Audio Track", Icons.Filled.MusicNote),
        TimelineContextMenuItem("add_overlay", "Add Overlay Track", Icons.Filled.Layers),
        TimelineContextMenuItem("add_image", "Add Image Track", Icons.Filled.Image),
        TimelineContextMenuItem("add_text", "Add Text Track", Icons.Filled.TextFields),
        TimelineContextMenuItem("add_subtitle", "Add Subtitle Track", Icons.Filled.Subtitles),
        TimelineContextMenuItem("add_adj", "Add Adjustment Layer", Icons.Filled.Layers, accent = true),
        TimelineContextMenuItem("paste", "Paste Clip", Icons.Filled.ContentPaste),
        TimelineContextMenuItem("add_marker", "Add Marker", Icons.Filled.BookmarkAdd)
    )

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = RkPanel,
        contentColor = RkTextPrimary
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("Timeline Actions", style = MaterialTheme.typography.titleSmall, color = RkTextPrimary)
                    Text("At ${formatDurationShort(timeMs)}", style = MaterialTheme.typography.labelSmall, color = RkSoftRed)
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Filled.Close, "Close timeline menu", tint = RkTextSecondary)
                }
            }
            HorizontalDivider(color = RkBorder)

            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 132.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth().heightIn(max = 330.dp).testTag("empty_timeline_context_grid")
            ) {
                items(actions, key = { it.id }) { act ->
                    Surface(
                        onClick = {
                            when (act.id) {
                                "add_video" -> viewModel.addTrack(TrackType.VIDEO)
                                "add_audio" -> viewModel.addTrack(TrackType.AUDIO)
                                "add_overlay" -> viewModel.addTrack(TrackType.OVERLAY)
                                "add_image" -> viewModel.addImageTrack()
                                "add_text" -> viewModel.addTrack(TrackType.TEXT)
                                "add_subtitle" -> viewModel.addTrack(TrackType.SUBTITLE)
                                "add_adj" -> viewModel.addAdjustmentLayerAt(timeMs)
                                "paste" -> viewModel.pasteClipAtPlayhead()
                                "add_marker" -> viewModel.addMarkerAt(timeMs)
                            }
                            onDismiss()
                        },
                        shape = RoundedCornerShape(10.dp),
                        color = if (act.accent) RkDeepRedGlow.copy(0.65f) else RkBackground,
                        border = BorderStroke(1.dp, if (act.accent) RkNeonRed else RkBorder),
                        modifier = Modifier.testTag("empty_timeline_ctx_${act.id}")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(act.icon, contentDescription = null, tint = if (act.accent) RkNeonRed else RkTextPrimary, modifier = Modifier.size(18.dp))
                            Text(act.label, fontSize = 11.sp, color = RkTextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TrackOptionsBottomSheet(
    track: TimelineTrack,
    canDelete: Boolean,
    viewModel: EditorViewModel,
    onRequestRename: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var heightValue by remember(track.id, track.heightDp) { mutableFloatStateOf(track.heightDp) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = RkPanel,
        contentColor = RkTextPrimary
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("Track • ${track.name}", style = MaterialTheme.typography.titleSmall, color = RkTextPrimary)
                    Text("${track.type} Track • Order #${track.orderIndex + 1}", style = MaterialTheme.typography.labelSmall, color = RkSoftRed)
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Filled.Close, "Close track options", tint = RkTextSecondary)
                }
            }
            HorizontalDivider(color = RkBorder)

            Column {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Track Height", style = MaterialTheme.typography.labelMedium, color = RkTextSecondary)
                    Text("${heightValue.roundToInt()} dp", style = MaterialTheme.typography.labelMedium, fontFamily = JetBrainsMonoFontFamily, color = RkTextPrimary)
                }
                Slider(
                    value = heightValue,
                    onValueChange = { v ->
                        heightValue = v
                        viewModel.setTrackHeight(track.id, v)
                    },
                    valueRange = MultitrackTimelineEngine.MIN_TRACK_HEIGHT_DP..MultitrackTimelineEngine.MAX_TRACK_HEIGHT_DP,
                    colors = SliderDefaults.colors(
                        thumbColor = RkNeonRed,
                        activeTrackColor = RkPrimaryRed
                    )
                )
            }

            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                item {
                    OutlinedButton(onClick = onRequestRename) {
                        Icon(Icons.Filled.Edit, null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Rename", fontSize = 11.sp, color = RkTextPrimary)
                    }
                }
                item {
                    OutlinedButton(onClick = { viewModel.duplicateTrack(track.id); onDismiss() }) {
                        Icon(Icons.Filled.ContentCopy, null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Duplicate", fontSize = 11.sp, color = RkTextPrimary)
                    }
                }
                item {
                    OutlinedButton(onClick = { viewModel.reorderTrack(track.id, true) }) {
                        Icon(Icons.Filled.ArrowUpward, null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(3.dp))
                        Text("Up", fontSize = 11.sp, color = RkTextPrimary)
                    }
                }
                item {
                    OutlinedButton(onClick = { viewModel.reorderTrack(track.id, false) }) {
                        Icon(Icons.Filled.ArrowDownward, null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(3.dp))
                        Text("Down", fontSize = 11.sp, color = RkTextPrimary)
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = { viewModel.toggleTrackLocked(track.id) },
                    modifier = Modifier.weight(1f)
                ) {
                    Text(if (track.locked) "Unlock" else "Lock", fontSize = 11.sp, color = RkTextPrimary)
                }
                if (track.type == TrackType.AUDIO.name) {
                    OutlinedButton(
                        onClick = { viewModel.toggleTrackMuted(track.id) },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(if (track.muted) "Unmute" else "Mute", fontSize = 11.sp, color = RkTextPrimary)
                    }
                    OutlinedButton(
                        onClick = { viewModel.toggleTrackSolo(track.id) },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(if (track.solo) "Unsolo" else "Solo", fontSize = 11.sp, color = RkProGold)
                    }
                } else {
                    OutlinedButton(
                        onClick = { viewModel.toggleTrackVisible(track.id) },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(if (track.visible) "Hide Track" else "Show Track", fontSize = 11.sp, color = RkTextPrimary)
                    }
                }
            }

            if (canDelete) {
                Button(
                    onClick = { viewModel.deleteTrack(track.id); onDismiss() },
                    colors = ButtonDefaults.buttonColors(containerColor = RkNeonRed),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Filled.Delete, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Delete Track & Its Clips")
                }
            }
            Spacer(Modifier.height(12.dp))
        }
    }
}

@Composable
private fun RenameTrackDialog(
    track: TimelineTrack,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var name by remember(track.id) { mutableStateOf(track.name) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = RkPanel,
        title = { Text("Rename Track", color = RkTextPrimary) },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it.take(28) },
                label = { Text("Track Name") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            Button(
                onClick = { if (name.isNotBlank()) onConfirm(name) },
                colors = ButtonDefaults.buttonColors(containerColor = RkPrimaryRed)
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = RkTextSecondary)
            }
        }
    )
}
