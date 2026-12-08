package com.example.ui.editor

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.AccountTree
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.ColorLens
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Diamond
import androidx.compose.material.icons.filled.DisplaySettings
import androidx.compose.material.icons.filled.Dock
import androidx.compose.material.icons.filled.EmojiEmotions
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.RocketLaunch
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.ScreenRotation
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.preferences.EditorSettings
import com.example.media.ExportState
import com.example.model.OrientationMode
import com.example.model.ProjectData
import com.example.model.TrackType
import com.example.model.ViewerToolMode
import com.example.model.WorkspacePage
import com.example.model.formatDurationShort
import com.example.ui.components.CinematicLoadingOverlay
import com.example.ui.components.DraggableSplitHandle
import com.example.ui.components.OnlineStatusBadge
import com.example.ui.components.ProjectSettingsDialog
import com.example.ui.components.RKeidtLogoMark
import com.example.ui.settings.CustomizeLayoutDialog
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
import com.example.ui.theme.RkWarning
import com.example.viewmodel.ActiveInspectorPanel
import com.example.viewmodel.EditorViewModel
import com.example.viewmodel.SettingsViewModel

@Composable
fun EditorScreen(
    projectId: String,
    initialWorkspace: WorkspacePage = WorkspacePage.EDIT,
    viewModel: EditorViewModel,
    settingsViewModel: SettingsViewModel,
    onNavigateBack: () -> Unit,
    onOpenAiStudio: () -> Unit,
    onOpenSettings: () -> Unit
) {
    LaunchedEffect(projectId, initialWorkspace) {
        if (viewModel.project.value.id != projectId) {
            viewModel.loadProject(projectId)
        }
        viewModel.selectWorkspace(initialWorkspace)
    }

    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }
    val configuration = LocalConfiguration.current

    val project by viewModel.project.collectAsStateWithLifecycle()
    val settings by settingsViewModel.settings.collectAsStateWithLifecycle()
    val isOnline by viewModel.isOnline.collectAsStateWithLifecycle()
    val forceOfflineMode by viewModel.forceOfflineMode.collectAsStateWithLifecycle()
    val activeWorkspace by viewModel.activeWorkspace.collectAsStateWithLifecycle()
    val playheadMs by viewModel.playheadMs.collectAsStateWithLifecycle()
    val isPlaying by viewModel.isPlaying.collectAsStateWithLifecycle()
    val selectedClipId by viewModel.selectedClipId.collectAsStateWithLifecycle()
    val selectedNodeId by viewModel.selectedNodeId.collectAsStateWithLifecycle()
    val timelineZoom by viewModel.timelineZoom.collectAsStateWithLifecycle()
    val sidebarExpanded by viewModel.sidebarExpanded.collectAsStateWithLifecycle()
    val fullscreenPreview by viewModel.fullscreenPreview.collectAsStateWithLifecycle()
    val activeInspector by viewModel.activeInspector.collectAsStateWithLifecycle()
    val compareBeforeAfter by viewModel.compareBeforeAfter.collectAsStateWithLifecycle()
    val colorCompareMode by viewModel.colorCompareMode.collectAsStateWithLifecycle()
    val splitScreenPosition by viewModel.splitScreenPosition.collectAsStateWithLifecycle()
    val orientationMode by viewModel.orientationMode.collectAsStateWithLifecycle()
    val dualViewerEnabled by viewModel.dualViewerEnabled.collectAsStateWithLifecycle()
    val scopeMode by viewModel.scopeMode.collectAsStateWithLifecycle()
    val scopeData by viewModel.scopeData.collectAsStateWithLifecycle()
    val statusMessage by viewModel.statusMessage.collectAsStateWithLifecycle()
    val isImporting by viewModel.isImporting.collectAsStateWithLifecycle()
    val loadingTask by viewModel.loadingTask.collectAsStateWithLifecycle()
    val canUndo by viewModel.canUndo.collectAsStateWithLifecycle()
    val canRedo by viewModel.canRedo.collectAsStateWithLifecycle()
    val exportState by viewModel.exportState.collectAsStateWithLifecycle()
    val renderQueue by viewModel.renderQueue.collectAsStateWithLifecycle()
    val floatingWindows by viewModel.floatingWindowManager.windows.collectAsStateWithLifecycle()
    val eyedropperActive by viewModel.eyedropperActive.collectAsStateWithLifecycle()
    val gradeSelectedClip by viewModel.gradeSelectedClip.collectAsStateWithLifecycle()
    val liveColorGrade by viewModel.liveColorGrade.collectAsStateWithLifecycle()
    val isActivelyGrading by viewModel.isActivelyGrading.collectAsStateWithLifecycle()
    val showPerfOverlay by viewModel.showPerfOverlay.collectAsStateWithLifecycle()
    val perfStats by viewModel.perfStats.collectAsStateWithLifecycle()
    val viewerInteractionState by viewModel.viewerInteractionState.collectAsStateWithLifecycle()
    val activeColorGrade = remember(project, selectedClipId, gradeSelectedClip, liveColorGrade) {
        liveColorGrade ?: viewModel.resolveActiveColorGrade(project)
    }
    val density = LocalDensity.current

    val isPreviewFloating = floatingWindows[FloatingPanelType.VIDEO_PREVIEW]?.isOpen == true
    val openFloatingCount = remember(floatingWindows) { floatingWindows.values.count { it.isOpen } }

    // Restore persisted Floating PiP layout once when settings load
    var restoredFloatingOnce by remember { mutableStateOf(false) }
    LaunchedEffect(settings.floatingWindowsJson) {
        if (!restoredFloatingOnce && settings.floatingWindowsJson.isNotBlank()) {
            viewModel.floatingWindowManager.restoreFromJson(settings.floatingWindowsJson)
            restoredFloatingOnce = true
        }
    }

    // Persist floating window layout changes into DataStore
    LaunchedEffect(floatingWindows) {
        if (restoredFloatingOnce || floatingWindows.isNotEmpty()) {
            settingsViewModel.saveFloatingWindowsJson(viewModel.floatingWindowManager.toJson())
        }
    }

    // Apply requested screen orientation whenever user switches Auto / Portrait / Landscape
    LaunchedEffect(orientationMode, activity) {
        activity?.requestedOrientation = when (orientationMode) {
            OrientationMode.AUTO -> ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            OrientationMode.PORTRAIT -> ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
            OrientationMode.LANDSCAPE -> ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        }
    }
    DisposableEffect(activity) {
        onDispose {
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
    }

    val isLandscape = remember(orientationMode, configuration.orientation) {
        when (orientationMode) {
            OrientationMode.LANDSCAPE -> true
            OrientationMode.PORTRAIT -> false
            OrientationMode.AUTO -> configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        }
    }

    var landscapeLeftTab by remember { mutableStateOf(LandscapeLeftTab.EFFECTS) }
    val selectedClip = remember(project.clips, selectedClipId) {
        project.clips.firstOrNull { it.id == selectedClipId }
    }

    val snackbarHostState = remember { SnackbarHostState() }
    var showProjectSettingsDialog by remember { mutableStateOf(false) }
    var showLayoutDialog by remember { mutableStateOf(false) }
    var showTemplatesDialog by remember { mutableStateOf(false) }
    var showFloatingManagerDialog by remember { mutableStateOf(false) }
    var relinkingClipId by remember { mutableStateOf<String?>(null) }
    var workspaceWidthDp by remember { mutableFloatStateOf(380f) }
    var workspaceHeightDp by remember { mutableFloatStateOf(620f) }

    LaunchedEffect(statusMessage) {
        statusMessage?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.clearStatus()
        }
    }

    BackHandler(enabled = fullscreenPreview) {
        viewModel.toggleFullscreen()
    }

    val visualPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 10)
    ) { uris: List<Uri> ->
        if (uris.isNotEmpty()) viewModel.importVisualUris(uris)
    }

    val relinkPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        val clipId = relinkingClipId
        relinkingClipId = null
        if (uri != null && clipId != null) {
            viewModel.relinkClipMedia(clipId, uri)
        }
    }

    val audioPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) viewModel.importAudioUri(uri)
    }

    val lutPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) viewModel.importCubeLutUri(uri)
    }

    // Direct Manipulation callbacks for CapCut-style preview handles
    val onDirectDrag: (Float, Float) -> Unit = { dx, dy ->
        val clip = selectedClip ?: project.clips.firstOrNull { it.trackType == TrackType.VIDEO.name }
        if (clip != null) {
            viewModel.updateClipById(clip.id) {
                it.copy(
                    offsetX = (it.offsetX + dx).coerceIn(-1f, 1f),
                    offsetY = (it.offsetY + dy).coerceIn(-1f, 1f)
                )
            }
        }
    }
    val onDirectScale: (Float) -> Unit = { factor ->
        val clip = selectedClip ?: project.clips.firstOrNull { it.trackType == TrackType.VIDEO.name }
        if (clip != null) {
            viewModel.updateClipById(clip.id) {
                it.copy(scale = (it.scale * factor).coerceIn(0.2f, 4f))
            }
        }
    }
    val onDirectRotate: (Float) -> Unit = { deltaDeg ->
        val clip = selectedClip ?: project.clips.firstOrNull { it.trackType == TrackType.VIDEO.name }
        if (clip != null) {
            viewModel.updateClipById(clip.id) {
                it.copy(rotationDeg = (it.rotationDeg + deltaDeg) % 360f)
            }
        }
    }

    // Dynamic responsive proportions from EditorSettings
    val previewWeight = settings.previewWeight.coerceIn(0.28f, 0.60f)
    val timelineFactor = settings.timelineHeightFactor.coerceIn(0.32f, 0.66f)
    val leftWeight = settings.leftPanelWeight.coerceIn(0.20f, 0.38f)
    val inspectorWeight = settings.inspectorWeight.coerceIn(0.20f, 0.40f)
    val centerPreviewWeight = (1f - leftWeight - inspectorWeight).coerceAtLeast(0.26f)
    val sidebarExpandedWidth = settings.sidebarWidthDp.coerceIn(54, 84)

    val openFloatingExportWindow: () -> Unit = {
        val existing = floatingWindows[FloatingPanelType.EXPORT_DELIVER]
        if (existing != null && existing.isOpen && existing.isMinimized) {
            viewModel.floatingWindowManager.toggleMinimize(FloatingPanelType.EXPORT_DELIVER)
            viewModel.floatingWindowManager.bringToFront(FloatingPanelType.EXPORT_DELIVER)
        } else if (existing != null && existing.isOpen) {
            viewModel.floatingWindowManager.bringToFront(FloatingPanelType.EXPORT_DELIVER)
        } else {
            viewModel.floatingWindowManager.openWindow(
                FloatingPanelType.EXPORT_DELIVER,
                workspaceWidthDp,
                workspaceHeightDp
            )
        }
    }

    val sidebarOnRight = settings.sidePanelSide == SidePanelSide.RIGHT.name
    val navBarOnTop = settings.navBarPosition == NavBarPosition.TOP.name

    val viewerHost = remember(viewerInteractionState, selectedClip, isLandscape) {
        InteractiveViewerHost(
            viewerState = viewerInteractionState,
            viewerManager = viewModel.viewerInteractionManager,
            selectedClip = selectedClip,
            onTransformDelta = { dx, dy, scaleMul, rotDelta ->
                viewModel.applyViewerTransformDelta(dx, dy, scaleMul, rotDelta)
            },
            onResetTransform = { viewModel.resetClipTransform() },
            onUpdateCrop = { l, t, r, b -> viewModel.updateClipCrop(l, t, r, b) },
            onResetCrop = { viewModel.resetClipCrop() },
            onSampleQualifierAt = { u, v, mode -> viewModel.sampleQualifierFromViewer(u, v, mode) },
            onToggleQualifierMatte = {
                viewModel.updateColorGrade { g ->
                    val nextQ = g.qualifier.copy(enabled = true, showMattePreview = !g.qualifier.showMattePreview)
                    g.copy(qualifier = nextQ, qualifierEnabled = true)
                }
            },
            onSampleDeltaKeyerAt = { u, v -> viewModel.sampleDeltaKeyerAt(u, v) },
            onApplyDeltaKeyerPreset = { preset -> viewModel.applyDeltaKeyerPreset(preset) },
            onToggleDeltaKeyerMatte = {
                viewModel.updateDeltaKeyer { it.copy(enabled = true, mattePreview = !it.mattePreview) }
            },
            onCommitMagicMaskStroke = { stroke -> viewModel.addMagicMaskStroke(stroke) },
            onAutoMagicMask = { target -> viewModel.runAutoMagicMask(target) },
            onClearMagicMask = { viewModel.clearMagicMaskStrokes() },
            onToggleMagicMaskInvert = {
                viewModel.updateMagicMask { it.copy(enabled = true, invert = !it.invert) }
            },
            onUpdatePowerWindow = { transform -> viewModel.updatePowerWindowInteractive(transform) },
            onUpdateTrackerPoint = { u, v -> viewModel.updateTrackerPoint(u, v) },
            onRunMotionTrack = { viewModel.runRealMotionTrack() },
            onOpenEffectsLibrary = {
                if (isLandscape) {
                    landscapeLeftTab = LandscapeLeftTab.EFFECTS
                } else {
                    viewModel.selectWorkspace(WorkspacePage.EDIT)
                    viewModel.setInspector(ActiveInspectorPanel.EFFECTS)
                }
            },
            onActivateModeWithAutoEnable = { mode -> viewModel.activateViewerToolMode(mode) }
        )
    }

    Scaffold(
        containerColor = RkBackground,
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(RkBackground)
                .padding(innerPadding)
                .navigationBarsPadding()
                .onPreviewKeyEvent { keyEvent ->
                    if (keyEvent.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                    when (keyEvent.key) {
                        Key.Spacebar -> { viewModel.togglePlayback(); true }
                        Key.Escape, Key.V -> { viewModel.activateViewerToolMode(ViewerToolMode.SELECT); true }
                        Key.T -> { viewModel.activateViewerToolMode(ViewerToolMode.TRANSFORM); true }
                        Key.C -> { viewModel.activateViewerToolMode(ViewerToolMode.CROP); true }
                        Key.Q -> { viewModel.activateViewerToolMode(ViewerToolMode.QUALIFIER); true }
                        Key.M -> { viewModel.activateViewerToolMode(ViewerToolMode.MAGIC_MASK); true }
                        Key.K -> { viewModel.activateViewerToolMode(ViewerToolMode.DELTA_KEYER); true }
                        Key.W -> { viewModel.activateViewerToolMode(ViewerToolMode.POWER_WINDOW); true }
                        Key.B -> { viewModel.activateViewerToolMode(ViewerToolMode.BRUSH_MASK); true }
                        Key.G -> { viewModel.activateViewerToolMode(ViewerToolMode.TRACKER); true }
                        else -> false
                    }
                }
        ) {
            // ---- RESPONSIVE, OVERFLOW-FREE EDITOR TOP BAR ----
            if (!fullscreenPreview) {
                EditorTopBar(
                    projectName = project.name,
                    subtitle = "${project.previewQuality} • ${project.resolution} • ${project.frameRate}fps",
                    isLandscape = isLandscape,
                    orientationMode = orientationMode,
                    activeWorkspace = activeWorkspace,
                    settings = settings,
                    isOnline = isOnline,
                    openFloatingCount = openFloatingCount,
                    canUndo = canUndo,
                    canRedo = canRedo,
                    onBack = {
                        viewModel.pausePlayback()
                        viewModel.saveProjectNow()
                        onNavigateBack()
                    },
                    onProjectSettingsClick = { showProjectSettingsDialog = true },
                    onToggleOffline = { settingsViewModel.setForceOfflineMode(!forceOfflineMode) },
                    onOpenFloatingManager = { showFloatingManagerDialog = true },
                    onOpenLayoutDialog = { showLayoutDialog = true },
                    onOpenTemplates = { showTemplatesDialog = true },
                    onUndo = { viewModel.undo() },
                    onRedo = { viewModel.redo() },
                    onSave = { viewModel.saveProjectNow() },
                    onCycleOrientation = { viewModel.cycleOrientationMode() },
                    onSelectWorkspace = { viewModel.selectWorkspace(it) },
                    onOpenSettings = onOpenSettings,
                    onExport = openFloatingExportWindow
                )
            }

            if (isImporting) {
                LinearProgressIndicator(
                    color = RkNeonRed,
                    trackColor = RkPanel,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(3.dp)
                )
            }

            // ---- MAIN WORKSPACE HOST + FLOATING PiP OVERLAY ----
            BoxWithConstraints(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                workspaceWidthDp = maxWidth.value
                workspaceHeightDp = maxHeight.value

                if (fullscreenPreview) {
                    VideoPreviewCanvas(
                        project = project,
                        playheadMs = playheadMs,
                        isPlaying = isPlaying,
                        fullscreen = true,
                        compareBeforeAfter = compareBeforeAfter,
                        colorCompareMode = colorCompareMode,
                        splitScreenPosition = splitScreenPosition,
                        dualViewerEnabled = dualViewerEnabled && activeWorkspace == WorkspacePage.FUSION,
                        onSplitPositionChange = { viewModel.setSplitScreenPosition(it) },
                        onTogglePlay = { viewModel.togglePlayback() },
                        onToggleFullscreen = { viewModel.toggleFullscreen() },
                        onResolutionSelected = { viewModel.setResolution(it) },
                        onAspectSelected = { viewModel.setAspectRatio(it) },
                        onPreviewQualitySelected = { viewModel.setPreviewQuality(it) },
                        onAddMediaPrompt = {
                            visualPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo))
                        },
                        onDirectTransformDrag = onDirectDrag,
                        onDirectTransformScale = onDirectScale,
                        onDirectTransformRotate = onDirectRotate,
                        eyedropperActive = eyedropperActive,
                        onEyedropperSample = { u, v -> viewModel.sampleEyedropperAt(u, v) },
                        liveColorGrade = liveColorGrade,
                        isActivelyGrading = isActivelyGrading,
                        showPerfOverlay = showPerfOverlay,
                        perfStats = perfStats,
                        onTogglePerfOverlay = { viewModel.togglePerfOverlay() },
                        viewerHost = viewerHost,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(6.dp)
                    )
                } else if (isLandscape) {
                    // =========================================================================
                    // LANDSCAPE 16:9 DESKTOP-STYLE NLE WORKSPACE (DaVinci Resolve + CapCut Pro)
                    // =========================================================================
                    AnimatedContent(
                        targetState = activeWorkspace,
                        transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(140)) },
                        modifier = Modifier.fillMaxSize(),
                        label = "landscape_workspace_transition"
                    ) { workspace ->
                        when (workspace) {
                            WorkspacePage.EDIT -> {
                                val effectiveLeftWeight = if (settings.showMediaBrowser) leftWeight else 0f
                                val effectiveInspectorWeight = if (settings.showInspector) inspectorWeight else 0f
                                val effectiveCenterWeight = (1f - effectiveLeftWeight - effectiveInspectorWeight).coerceAtLeast(0.28f)
                                Column(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(horizontal = 6.dp, vertical = 3.dp)
                                ) {
                                    // Top 3-Pane Row: Media Library | [Drag] | Center Preview | [Drag] | Universal Inspector
                                    Row(
                                        modifier = Modifier
                                            .weight(if (settings.showTimeline) (1f - timelineFactor).coerceIn(0.34f, 0.68f) else 1f)
                                            .fillMaxWidth()
                                    ) {
                                        if (settings.showMediaBrowser && !sidebarOnRight) {
                                            LandscapeLeftLibraryPanel(
                                                project = project,
                                                selectedClip = selectedClip,
                                                activeTab = landscapeLeftTab,
                                                onTabSelected = { landscapeLeftTab = it },
                                                viewModel = viewModel,
                                                onImportVisual = {
                                                    visualPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo))
                                                },
                                                onImportAudio = { audioPicker.launch(arrayOf("audio/*")) },
                                                onOpenAiStudio = onOpenAiStudio,
                                                modifier = Modifier.weight(leftWeight)
                                            )

                                            DraggableSplitHandle(
                                                isVertical = true,
                                                tag = "split_handle_landscape_left",
                                                onDragDeltaPx = { dxPx ->
                                                    val frac = (dxPx / density.density) / workspaceWidthDp.coerceAtLeast(320f)
                                                    settingsViewModel.setLeftPanelWeight((settings.leftPanelWeight + frac).coerceIn(0.20f, 0.38f))
                                                }
                                            )
                                        }

                                        if (settings.showInspector && sidebarOnRight) {
                                            Surface(
                                                shape = RoundedCornerShape(14.dp),
                                                color = RkPanel,
                                                border = BorderStroke(1.dp, RkBorder),
                                                modifier = Modifier
                                                    .weight(inspectorWeight)
                                                    .fillMaxHeight()
                                            ) {
                                                UniversalInspectorPanel(
                                                    project = project,
                                                    activeWorkspace = activeWorkspace,
                                                    selectedClip = selectedClip,
                                                    selectedNodeId = selectedNodeId,
                                                    playheadMs = playheadMs,
                                                    viewModel = viewModel,
                                                    onRelinkMediaRequest = { clipId ->
                                                        relinkingClipId = clipId
                                                        relinkPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo))
                                                    }
                                                )
                                            }
                                            DraggableSplitHandle(
                                                isVertical = true,
                                                tag = "split_handle_landscape_inspector_left",
                                                onDragDeltaPx = { dxPx ->
                                                    val frac = (dxPx / density.density) / workspaceWidthDp.coerceAtLeast(320f)
                                                    settingsViewModel.setInspectorWeight((settings.inspectorWeight + frac).coerceIn(0.20f, 0.40f))
                                                }
                                            )
                                        }

                                        if (isPreviewFloating) {
                                            FloatingPreviewDockPlaceholder(
                                                onDockBack = { viewModel.floatingWindowManager.dockWindow(FloatingPanelType.VIDEO_PREVIEW) },
                                                modifier = Modifier
                                                    .weight(effectiveCenterWeight)
                                                    .fillMaxHeight()
                                            )
                                        } else {
                                            VideoPreviewCanvas(
                                                project = project,
                                                playheadMs = playheadMs,
                                                isPlaying = isPlaying,
                                                fullscreen = false,
                                                compareBeforeAfter = compareBeforeAfter,
                                                colorCompareMode = colorCompareMode,
                                                splitScreenPosition = splitScreenPosition,
                                                dualViewerEnabled = false,
                                                onSplitPositionChange = { viewModel.setSplitScreenPosition(it) },
                                                onTogglePlay = { viewModel.togglePlayback() },
                                                onToggleFullscreen = { viewModel.toggleFullscreen() },
                                                onResolutionSelected = { viewModel.setResolution(it) },
                                                onAspectSelected = { viewModel.setAspectRatio(it) },
                                                onPreviewQualitySelected = { viewModel.setPreviewQuality(it) },
                                                onAddMediaPrompt = {
                                                    visualPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo))
                                                },
                                                onDirectTransformDrag = onDirectDrag,
                                                onDirectTransformScale = onDirectScale,
                                                onDirectTransformRotate = onDirectRotate,
                                                eyedropperActive = eyedropperActive,
                                                onEyedropperSample = { u, v -> viewModel.sampleEyedropperAt(u, v) },
                                                liveColorGrade = liveColorGrade,
                                                isActivelyGrading = isActivelyGrading,
                                                showPerfOverlay = showPerfOverlay,
                                                perfStats = perfStats,
                                                onTogglePerfOverlay = { viewModel.togglePerfOverlay() },
                                                onDetachFloating = {
                                                    viewModel.floatingWindowManager.openWindow(
                                                        FloatingPanelType.VIDEO_PREVIEW,
                                                        workspaceWidthDp,
                                                        workspaceHeightDp
                                                    )
                                                },
                                                viewerHost = viewerHost,
                                                modifier = Modifier
                                                    .weight(effectiveCenterWeight)
                                                    .fillMaxHeight()
                                            )
                                        }

                                        if (settings.showInspector && !sidebarOnRight) {
                                            DraggableSplitHandle(
                                                isVertical = true,
                                                tag = "split_handle_landscape_right",
                                                onDragDeltaPx = { dxPx ->
                                                    val frac = (dxPx / density.density) / workspaceWidthDp.coerceAtLeast(320f)
                                                    settingsViewModel.setInspectorWeight((settings.inspectorWeight - frac).coerceIn(0.20f, 0.40f))
                                                }
                                            )

                                            Surface(
                                                shape = RoundedCornerShape(14.dp),
                                                color = RkPanel,
                                                border = BorderStroke(1.dp, RkBorder),
                                                modifier = Modifier
                                                    .weight(inspectorWeight)
                                                    .fillMaxHeight()
                                            ) {
                                                UniversalInspectorPanel(
                                                    project = project,
                                                    activeWorkspace = activeWorkspace,
                                                    selectedClip = selectedClip,
                                                    selectedNodeId = selectedNodeId,
                                                    playheadMs = playheadMs,
                                                    viewModel = viewModel,
                                                    onRelinkMediaRequest = { clipId ->
                                                        relinkingClipId = clipId
                                                        relinkPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo))
                                                    }
                                                )
                                            }
                                        }

                                        if (settings.showMediaBrowser && sidebarOnRight) {
                                            DraggableSplitHandle(
                                                isVertical = true,
                                                tag = "split_handle_landscape_library_right",
                                                onDragDeltaPx = { dxPx ->
                                                    val frac = (dxPx / density.density) / workspaceWidthDp.coerceAtLeast(320f)
                                                    settingsViewModel.setLeftPanelWeight((settings.leftPanelWeight - frac).coerceIn(0.20f, 0.38f))
                                                }
                                            )
                                            LandscapeLeftLibraryPanel(
                                                project = project,
                                                selectedClip = selectedClip,
                                                activeTab = landscapeLeftTab,
                                                onTabSelected = { landscapeLeftTab = it },
                                                viewModel = viewModel,
                                                onImportVisual = {
                                                    visualPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo))
                                                },
                                                onImportAudio = { audioPicker.launch(arrayOf("audio/*")) },
                                                onOpenAiStudio = onOpenAiStudio,
                                                modifier = Modifier.weight(leftWeight)
                                            )
                                        }
                                    }

                                    if (settings.showTimeline) {
                                        DraggableSplitHandle(
                                            isVertical = false,
                                            tag = "split_handle_landscape_timeline",
                                            onDragDeltaPx = { dyPx ->
                                                val frac = (dyPx / density.density) / workspaceHeightDp.coerceAtLeast(260f)
                                                settingsViewModel.setTimelineHeightFactor((settings.timelineHeightFactor - frac).coerceIn(0.32f, 0.66f))
                                            }
                                        )

                                        // Bottom Full-Width Multitrack Timeline
                                        EditWorkspace(
                                            project = project,
                                            playheadMs = playheadMs,
                                            isPlaying = isPlaying,
                                            selectedClipId = selectedClipId,
                                            timelineZoom = timelineZoom,
                                            canUndo = canUndo,
                                            canRedo = canRedo,
                                            activeInspector = activeInspector,
                                            viewModel = viewModel,
                                            onImportVisual = {
                                                visualPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo))
                                            },
                                            onImportAudio = { audioPicker.launch(arrayOf("audio/*")) },
                                            onOpenColorPage = { viewModel.selectWorkspace(WorkspacePage.COLOR) },
                                            onReplaceClipMedia = { clipId ->
                                                relinkingClipId = clipId
                                                relinkPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo))
                                            },
                                            onOpenFairlightPage = { viewModel.selectWorkspace(WorkspacePage.FAIRLIGHT) },
                                            showBottomToolbar = false,
                                            modifier = Modifier
                                                .weight(timelineFactor)
                                                .fillMaxWidth()
                                        )
                                    }
                                }
                            }

                            WorkspacePage.FUSION -> {
                                Column(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(horizontal = 6.dp, vertical = 3.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    if (isPreviewFloating) {
                                        FloatingPreviewDockBanner(
                                            onDockBack = { viewModel.floatingWindowManager.dockWindow(FloatingPanelType.VIDEO_PREVIEW) }
                                        )
                                    } else {
                                        VideoPreviewCanvas(
                                            project = project,
                                            playheadMs = playheadMs,
                                            isPlaying = isPlaying,
                                            fullscreen = false,
                                            compareBeforeAfter = compareBeforeAfter,
                                            colorCompareMode = colorCompareMode,
                                            splitScreenPosition = splitScreenPosition,
                                            dualViewerEnabled = dualViewerEnabled,
                                            onSplitPositionChange = { viewModel.setSplitScreenPosition(it) },
                                            onTogglePlay = { viewModel.togglePlayback() },
                                            onToggleFullscreen = { viewModel.toggleFullscreen() },
                                            onResolutionSelected = { viewModel.setResolution(it) },
                                            onAspectSelected = { viewModel.setAspectRatio(it) },
                                            onPreviewQualitySelected = { viewModel.setPreviewQuality(it) },
                                            onAddMediaPrompt = {
                                                visualPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo))
                                            },
                                            onDirectTransformDrag = onDirectDrag,
                                            onDirectTransformScale = onDirectScale,
                                            onDirectTransformRotate = onDirectRotate,
                                            liveColorGrade = liveColorGrade,
                                            isActivelyGrading = isActivelyGrading,
                                            showPerfOverlay = showPerfOverlay,
                                            perfStats = perfStats,
                                            onTogglePerfOverlay = { viewModel.togglePerfOverlay() },
                                            onDetachFloating = {
                                                viewModel.floatingWindowManager.openWindow(
                                                    FloatingPanelType.VIDEO_PREVIEW,
                                                    workspaceWidthDp,
                                                    workspaceHeightDp
                                                )
                                            },
                                            viewerHost = viewerHost,
                                            modifier = Modifier
                                                .weight(previewWeight)
                                                .fillMaxWidth()
                                        )
                                    }
                                    FusionWorkspace(
                                        graph = project.fusionGraph,
                                        selectedNodeId = selectedNodeId,
                                        viewModel = viewModel,
                                        isLandscape = true,
                                        modifier = Modifier
                                            .weight(if (isPreviewFloating) 1f else (1f - previewWeight))
                                            .fillMaxWidth()
                                    )
                                }
                            }

                            WorkspacePage.COLOR -> {
                                Row(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(horizontal = 6.dp, vertical = 3.dp)
                                ) {
                                    if (!isPreviewFloating) {
                                        VideoPreviewCanvas(
                                            project = project,
                                            playheadMs = playheadMs,
                                            isPlaying = isPlaying,
                                            fullscreen = false,
                                            compareBeforeAfter = compareBeforeAfter,
                                            colorCompareMode = colorCompareMode,
                                            splitScreenPosition = splitScreenPosition,
                                            dualViewerEnabled = false,
                                            onSplitPositionChange = { viewModel.setSplitScreenPosition(it) },
                                            onTogglePlay = { viewModel.togglePlayback() },
                                            onToggleFullscreen = { viewModel.toggleFullscreen() },
                                            onResolutionSelected = { viewModel.setResolution(it) },
                                            onAspectSelected = { viewModel.setAspectRatio(it) },
                                            onPreviewQualitySelected = { viewModel.setPreviewQuality(it) },
                                            onAddMediaPrompt = {
                                                visualPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo))
                                            },
                                            eyedropperActive = eyedropperActive,
                                            onEyedropperSample = { u, v -> viewModel.sampleEyedropperAt(u, v) },
                                            liveColorGrade = liveColorGrade,
                                            isActivelyGrading = isActivelyGrading,
                                            showPerfOverlay = showPerfOverlay,
                                            perfStats = perfStats,
                                            onTogglePerfOverlay = { viewModel.togglePerfOverlay() },
                                            onDetachFloating = {
                                                viewModel.floatingWindowManager.openWindow(
                                                    FloatingPanelType.VIDEO_PREVIEW,
                                                    workspaceWidthDp,
                                                    workspaceHeightDp
                                                )
                                            },
                                            viewerHost = viewerHost,
                                            modifier = Modifier
                                                .weight(previewWeight)
                                                .fillMaxHeight()
                                        )
                                        DraggableSplitHandle(
                                            isVertical = true,
                                            tag = "split_handle_landscape_color",
                                            onDragDeltaPx = { dxPx ->
                                                val frac = (dxPx / density.density) / workspaceWidthDp.coerceAtLeast(320f)
                                                settingsViewModel.setPreviewWeight((settings.previewWeight + frac).coerceIn(0.28f, 0.60f))
                                            }
                                        )
                                    }
                                    ColorWorkspace(
                                        grade = activeColorGrade,
                                        savedGrades = project.savedColorGrades,
                                        compareBeforeAfter = compareBeforeAfter,
                                        scopeMode = scopeMode,
                                        scopeData = scopeData,
                                        viewModel = viewModel,
                                        onImportCubeLut = { lutPicker.launch(arrayOf("*/*")) },
                                        isLandscape = true,
                                        modifier = Modifier
                                            .weight(if (isPreviewFloating) 1f else (1f - previewWeight))
                                            .fillMaxHeight()
                                    )
                                }
                            }

                            WorkspacePage.FAIRLIGHT -> {
                                Row(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(horizontal = 6.dp, vertical = 3.dp),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    if (!isPreviewFloating) {
                                        VideoPreviewCanvas(
                                            project = project,
                                            playheadMs = playheadMs,
                                            isPlaying = isPlaying,
                                            fullscreen = false,
                                            compareBeforeAfter = false,
                                            onTogglePlay = { viewModel.togglePlayback() },
                                            onToggleFullscreen = { viewModel.toggleFullscreen() },
                                            onResolutionSelected = { viewModel.setResolution(it) },
                                            onAspectSelected = { viewModel.setAspectRatio(it) },
                                            onPreviewQualitySelected = { viewModel.setPreviewQuality(it) },
                                            onAddMediaPrompt = {
                                                visualPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo))
                                            },
                                            liveColorGrade = liveColorGrade,
                                            isActivelyGrading = isActivelyGrading,
                                            showPerfOverlay = showPerfOverlay,
                                            perfStats = perfStats,
                                            onTogglePerfOverlay = { viewModel.togglePerfOverlay() },
                                            onDetachFloating = {
                                                viewModel.floatingWindowManager.openWindow(
                                                    FloatingPanelType.VIDEO_PREVIEW,
                                                    workspaceWidthDp,
                                                    workspaceHeightDp
                                                )
                                            },
                                            viewerHost = viewerHost,
                                            modifier = Modifier
                                                .weight(0.36f)
                                                .fillMaxHeight()
                                        )
                                    }
                                    FairlightWorkspace(
                                        project = project,
                                        playheadMs = playheadMs,
                                        isPlaying = isPlaying,
                                        selectedClipId = selectedClipId,
                                        timelineZoom = timelineZoom,
                                        viewModel = viewModel,
                                        onImportAudio = { audioPicker.launch(arrayOf("audio/*")) },
                                        isLandscape = true,
                                        modifier = Modifier
                                            .weight(if (isPreviewFloating) 1f else 0.64f)
                                            .fillMaxHeight()
                                    )
                                }
                            }

                            WorkspacePage.DELIVER -> {
                                Row(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(horizontal = 6.dp, vertical = 3.dp),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    if (!isPreviewFloating) {
                                        VideoPreviewCanvas(
                                            project = project,
                                            playheadMs = playheadMs,
                                            isPlaying = isPlaying,
                                            fullscreen = false,
                                            compareBeforeAfter = false,
                                            onTogglePlay = { viewModel.togglePlayback() },
                                            onToggleFullscreen = { viewModel.toggleFullscreen() },
                                            onResolutionSelected = { viewModel.setResolution(it) },
                                            onAspectSelected = { viewModel.setAspectRatio(it) },
                                            onPreviewQualitySelected = { viewModel.setPreviewQuality(it) },
                                            onAddMediaPrompt = {
                                                visualPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo))
                                            },
                                            liveColorGrade = liveColorGrade,
                                            isActivelyGrading = isActivelyGrading,
                                            showPerfOverlay = showPerfOverlay,
                                            perfStats = perfStats,
                                            onTogglePerfOverlay = { viewModel.togglePerfOverlay() },
                                            onDetachFloating = {
                                                viewModel.floatingWindowManager.openWindow(
                                                    FloatingPanelType.VIDEO_PREVIEW,
                                                    workspaceWidthDp,
                                                    workspaceHeightDp
                                                )
                                            },
                                            viewerHost = viewerHost,
                                            modifier = Modifier
                                                .weight(0.45f)
                                                .fillMaxHeight()
                                        )
                                    }
                                    DeliverWorkspace(
                                        project = project,
                                        exportState = exportState,
                                        isHevcSupported = viewModel.isHevcSupported,
                                        viewModel = viewModel,
                                        modifier = Modifier
                                            .weight(if (isPreviewFloating) 1f else 0.55f)
                                            .fillMaxHeight()
                                    )
                                }
                            }
                        }
                    }
                } else {
                    // =========================================================================
                    // PORTRAIT 9:16 MOBILE EDITING WORKSPACE (CapCut + DaVinci Mobile)
                    // =========================================================================
                    val portraitSidebar: @Composable () -> Unit = {
                        CollapsibleLeftSidebar(
                            expanded = sidebarExpanded,
                            expandedWidthDp = sidebarExpandedWidth,
                            onToggleExpand = { viewModel.toggleSidebar() },
                            onImportMedia = {
                                visualPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo))
                            },
                            onAiTools = onOpenAiStudio,
                            onTemplates = {
                                viewModel.selectWorkspace(WorkspacePage.EDIT)
                                viewModel.setInspector(ActiveInspectorPanel.TEMPLATES_QUICK)
                            },
                            onAssets = {
                                viewModel.selectWorkspace(WorkspacePage.EDIT)
                                viewModel.setInspector(ActiveInspectorPanel.ASSETS_STOCK)
                            },
                            onEffects = {
                                viewModel.selectWorkspace(WorkspacePage.EDIT)
                                viewModel.setInspector(ActiveInspectorPanel.EFFECTS)
                            },
                            onTransitions = {
                                viewModel.selectWorkspace(WorkspacePage.EDIT)
                                viewModel.setInspector(ActiveInspectorPanel.TRANSITIONS)
                            },
                            onKeyframes = {
                                viewModel.selectWorkspace(WorkspacePage.EDIT)
                                viewModel.setInspector(ActiveInspectorPanel.KEYFRAMES)
                            },
                            onElements = {
                                viewModel.selectWorkspace(WorkspacePage.EDIT)
                                viewModel.setInspector(ActiveInspectorPanel.STICKERS)
                            },
                            onMusic = { audioPicker.launch(arrayOf("audio/*")) },
                            onSoundFx = {
                                viewModel.selectWorkspace(WorkspacePage.FAIRLIGHT)
                            },
                            onText = {
                                viewModel.selectWorkspace(WorkspacePage.EDIT)
                                viewModel.setInspector(ActiveInspectorPanel.TEXT_EDITOR)
                            },
                            onStickers = {
                                viewModel.selectWorkspace(WorkspacePage.EDIT)
                                viewModel.setInspector(ActiveInspectorPanel.STICKERS)
                            },
                            onAdjust = { viewModel.selectWorkspace(WorkspacePage.COLOR) },
                            onMore = {
                                viewModel.selectWorkspace(WorkspacePage.EDIT)
                                viewModel.setInspector(ActiveInspectorPanel.MORE_CLIP_ACTIONS)
                            }
                        )
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 6.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (settings.showSidebar && !sidebarOnRight) {
                            portraitSidebar()
                        }

                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                        ) {
                            if (navBarOnTop) {
                                WorkspaceSwitcherBar(
                                    activeWorkspace = activeWorkspace,
                                    onSelect = { viewModel.selectWorkspace(it) }
                                )
                                Spacer(Modifier.height(4.dp))
                            }

                            if (isPreviewFloating) {
                                FloatingPreviewDockBanner(
                                    onDockBack = { viewModel.floatingWindowManager.dockWindow(FloatingPanelType.VIDEO_PREVIEW) }
                                )
                                Spacer(Modifier.height(4.dp))
                            } else {
                                VideoPreviewCanvas(
                                    project = project,
                                    playheadMs = playheadMs,
                                    isPlaying = isPlaying,
                                    fullscreen = false,
                                    compareBeforeAfter = compareBeforeAfter,
                                    colorCompareMode = colorCompareMode,
                                    splitScreenPosition = splitScreenPosition,
                                    dualViewerEnabled = dualViewerEnabled && activeWorkspace == WorkspacePage.FUSION,
                                    onSplitPositionChange = { viewModel.setSplitScreenPosition(it) },
                                    onTogglePlay = { viewModel.togglePlayback() },
                                    onToggleFullscreen = { viewModel.toggleFullscreen() },
                                    onResolutionSelected = { viewModel.setResolution(it) },
                                    onAspectSelected = { viewModel.setAspectRatio(it) },
                                    onPreviewQualitySelected = { viewModel.setPreviewQuality(it) },
                                    onAddMediaPrompt = {
                                        visualPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo))
                                    },
                                    onDirectTransformDrag = onDirectDrag,
                                    onDirectTransformScale = onDirectScale,
                                    onDirectTransformRotate = onDirectRotate,
                                    eyedropperActive = eyedropperActive,
                                    onEyedropperSample = { u, v -> viewModel.sampleEyedropperAt(u, v) },
                                    liveColorGrade = liveColorGrade,
                                    isActivelyGrading = isActivelyGrading,
                                    showPerfOverlay = showPerfOverlay,
                                    perfStats = perfStats,
                                    onTogglePerfOverlay = { viewModel.togglePerfOverlay() },
                                    onDetachFloating = {
                                        viewModel.floatingWindowManager.openWindow(
                                            FloatingPanelType.VIDEO_PREVIEW,
                                            workspaceWidthDp,
                                            workspaceHeightDp
                                        )
                                    },
                                    viewerHost = viewerHost,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .weight(previewWeight)
                                )
                                DraggableSplitHandle(
                                    isVertical = false,
                                    tag = "split_handle_portrait_preview",
                                    onDragDeltaPx = { dyPx ->
                                        val frac = (dyPx / density.density) / workspaceHeightDp.coerceAtLeast(320f)
                                        settingsViewModel.setPreviewWeight((settings.previewWeight + frac).coerceIn(0.28f, 0.60f))
                                    }
                                )
                            }

                            if (!navBarOnTop) {
                                WorkspaceSwitcherBar(
                                    activeWorkspace = activeWorkspace,
                                    onSelect = { viewModel.selectWorkspace(it) }
                                )
                                Spacer(Modifier.height(4.dp))
                            }

                            AnimatedContent(
                                targetState = activeWorkspace,
                                transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(140)) },
                                modifier = Modifier
                                    .weight(if (isPreviewFloating) 1f else (1f - previewWeight))
                                    .fillMaxWidth(),
                                label = "portrait_workspace_transition"
                            ) { workspace ->
                                when (workspace) {
                                    WorkspacePage.EDIT -> EditWorkspace(
                                        project = project,
                                        playheadMs = playheadMs,
                                        isPlaying = isPlaying,
                                        selectedClipId = selectedClipId,
                                        timelineZoom = timelineZoom,
                                        canUndo = canUndo,
                                        canRedo = canRedo,
                                        activeInspector = activeInspector,
                                        viewModel = viewModel,
                                        onImportVisual = {
                                            visualPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo))
                                        },
                                        onImportAudio = { audioPicker.launch(arrayOf("audio/*")) },
                                        onOpenColorPage = { viewModel.selectWorkspace(WorkspacePage.COLOR) },
                                        onReplaceClipMedia = { clipId ->
                                            relinkingClipId = clipId
                                            relinkPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo))
                                        },
                                        onOpenFairlightPage = { viewModel.selectWorkspace(WorkspacePage.FAIRLIGHT) },
                                        showBottomToolbar = settings.showToolbar
                                    )

                                    WorkspacePage.FUSION -> FusionWorkspace(
                                        graph = project.fusionGraph,
                                        selectedNodeId = selectedNodeId,
                                        viewModel = viewModel,
                                        isLandscape = false
                                    )

                                    WorkspacePage.COLOR -> ColorWorkspace(
                                        grade = activeColorGrade,
                                        savedGrades = project.savedColorGrades,
                                        compareBeforeAfter = compareBeforeAfter,
                                        scopeMode = scopeMode,
                                        scopeData = scopeData,
                                        viewModel = viewModel,
                                        onImportCubeLut = { lutPicker.launch(arrayOf("*/*")) },
                                        isLandscape = false
                                    )

                                    WorkspacePage.FAIRLIGHT -> FairlightWorkspace(
                                        project = project,
                                        playheadMs = playheadMs,
                                        isPlaying = isPlaying,
                                        selectedClipId = selectedClipId,
                                        timelineZoom = timelineZoom,
                                        viewModel = viewModel,
                                        onImportAudio = { audioPicker.launch(arrayOf("audio/*")) },
                                        isLandscape = false
                                    )

                                    WorkspacePage.DELIVER -> DeliverWorkspace(
                                        project = project,
                                        exportState = exportState,
                                        isHevcSupported = viewModel.isHevcSupported,
                                        viewModel = viewModel
                                    )
                                }
                            }
                        }

                        if (settings.showSidebar && sidebarOnRight) {
                            portraitSidebar()
                        }
                    }
                }

                // ---- FLOATING UPPER-RIGHT EXPORT BUTTON (Accessible from Edit, Fusion, Color, Fairlight) ----
                if (!fullscreenPreview) {
                    val runningState = exportState as? ExportState.Running
                    val exportLabel = when {
                        runningState != null -> "${(runningState.progress * 100f).toInt()}%"
                        renderQueue.isNotEmpty() -> "Queue(${renderQueue.size})"
                        else -> "Export"
                    }
                    Surface(
                        onClick = openFloatingExportWindow,
                        shape = RoundedCornerShape(14.dp),
                        color = RkPrimaryRed.copy(alpha = 0.94f),
                        border = BorderStroke(1.2.dp, RkNeonRed),
                        shadowElevation = 6.dp,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(top = 6.dp, end = 8.dp)
                            .testTag("floating_export_corner_button")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.RocketLaunch,
                                contentDescription = "Open Export & Render Queue",
                                tint = Color.White,
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                text = exportLabel,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                        }
                    }
                }

                // ---- FLOATING PICTURE-IN-PICTURE PANEL OVERLAY (ALL 15 PANELS, 8-DIR RESIZE) ----
                if (!fullscreenPreview && openFloatingCount > 0) {
                    FloatingWindowOverlay(
                        windows = floatingWindows,
                        onMove = { type, dx, dy, cw, ch -> viewModel.floatingWindowManager.moveWindow(type, dx, dy, cw, ch) },
                        onResize = { type, dw, dh, cw, ch -> viewModel.floatingWindowManager.resizeWindow(type, dw, dh, cw, ch) },
                        onResizeEdges = { type, dL, dT, dR, dB, cw, ch ->
                            viewModel.floatingWindowManager.resizeWindowEdges(type, dL, dT, dR, dB, cw, ch)
                        },
                        onBringToFront = { viewModel.floatingWindowManager.bringToFront(it) },
                        onSendBackward = { viewModel.floatingWindowManager.sendBackward(it) },
                        onToggleMinimize = { viewModel.floatingWindowManager.toggleMinimize(it) },
                        onToggleMaximize = { type, cw, ch -> viewModel.floatingWindowManager.toggleMaximize(type, cw, ch) },
                        onDock = { viewModel.floatingWindowManager.dockWindow(it) },
                        onClose = { viewModel.floatingWindowManager.closeWindow(it) },
                        panelContent = { panelType ->
                            when (panelType) {
                                FloatingPanelType.VIDEO_PREVIEW -> VideoPreviewCanvas(
                                    project = project,
                                    playheadMs = playheadMs,
                                    isPlaying = isPlaying,
                                    fullscreen = false,
                                    compareBeforeAfter = compareBeforeAfter,
                                    colorCompareMode = colorCompareMode,
                                    splitScreenPosition = splitScreenPosition,
                                    dualViewerEnabled = dualViewerEnabled && activeWorkspace == WorkspacePage.FUSION,
                                    onSplitPositionChange = { viewModel.setSplitScreenPosition(it) },
                                    onTogglePlay = { viewModel.togglePlayback() },
                                    onToggleFullscreen = { viewModel.toggleFullscreen() },
                                    onResolutionSelected = { viewModel.setResolution(it) },
                                    onAspectSelected = { viewModel.setAspectRatio(it) },
                                    onPreviewQualitySelected = { viewModel.setPreviewQuality(it) },
                                    onAddMediaPrompt = {
                                        visualPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo))
                                    },
                                    onDirectTransformDrag = onDirectDrag,
                                    onDirectTransformScale = onDirectScale,
                                    onDirectTransformRotate = onDirectRotate,
                                    eyedropperActive = eyedropperActive,
                                    onEyedropperSample = { u, v -> viewModel.sampleEyedropperAt(u, v) },
                                    liveColorGrade = liveColorGrade,
                                    isActivelyGrading = isActivelyGrading,
                                    showPerfOverlay = showPerfOverlay,
                                    perfStats = perfStats,
                                    onTogglePerfOverlay = { viewModel.togglePerfOverlay() },
                                    viewerHost = viewerHost,
                                    modifier = Modifier.fillMaxSize()
                                )

                                FloatingPanelType.TIMELINE -> EditWorkspace(
                                    project = project,
                                    playheadMs = playheadMs,
                                    isPlaying = isPlaying,
                                    selectedClipId = selectedClipId,
                                    timelineZoom = timelineZoom,
                                    canUndo = canUndo,
                                    canRedo = canRedo,
                                    activeInspector = activeInspector,
                                    viewModel = viewModel,
                                    onImportVisual = {
                                        visualPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo))
                                    },
                                    onImportAudio = { audioPicker.launch(arrayOf("audio/*")) },
                                    onOpenColorPage = { viewModel.selectWorkspace(WorkspacePage.COLOR) },
                                    showBottomToolbar = false,
                                    modifier = Modifier.fillMaxSize()
                                )

                                FloatingPanelType.INSPECTOR -> UniversalInspectorPanel(
                                    project = project,
                                    activeWorkspace = activeWorkspace,
                                    selectedClip = selectedClip,
                                    selectedNodeId = selectedNodeId,
                                    playheadMs = playheadMs,
                                    viewModel = viewModel,
                                    onRelinkMediaRequest = { clipId ->
                                        relinkingClipId = clipId
                                        relinkPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo))
                                    }
                                )

                                FloatingPanelType.COLOR_WHEELS -> Column(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .verticalScroll(rememberScrollState())
                                ) {
                                    PrimaryColorWheelsSection(
                                        grade = activeColorGrade,
                                        viewModel = viewModel
                                    )
                                }

                                FloatingPanelType.CURVES -> Column(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .verticalScroll(rememberScrollState())
                                ) {
                                    ColorCurvesEditorSection(
                                        grade = activeColorGrade,
                                        viewModel = viewModel
                                    )
                                }

                                FloatingPanelType.HDR_CONTROLS -> Column(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .verticalScroll(rememberScrollState())
                                ) {
                                    HdrZonesSection(
                                        grade = activeColorGrade,
                                        viewModel = viewModel
                                    )
                                }

                                FloatingPanelType.COLOR_NODES -> Column(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .verticalScroll(rememberScrollState())
                                ) {
                                    ColorNodesGraphSection(
                                        grade = activeColorGrade,
                                        canUndo = canUndo,
                                        canRedo = canRedo,
                                        viewModel = viewModel
                                    )
                                }

                                FloatingPanelType.EFFECTS_LIBRARY -> EffectsLibraryPanel(
                                    selectedClip = selectedClip,
                                    viewModel = viewModel,
                                    compact = true
                                )

                                FloatingPanelType.TRANSITIONS_LIBRARY -> TransitionsLibraryPanel(
                                    selectedClip = selectedClip,
                                    customPresets = project.customTransitionPresets,
                                    viewModel = viewModel,
                                    compact = true
                                )

                                FloatingPanelType.MEDIA_BROWSER -> FloatingMediaBrowserContent(
                                    project = project,
                                    onSelectClip = { viewModel.selectClip(it) },
                                    onImportVisual = {
                                        visualPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo))
                                    },
                                    onImportAudio = { audioPicker.launch(arrayOf("audio/*")) }
                                )

                                FloatingPanelType.FUSION_NODES -> FusionWorkspace(
                                    graph = project.fusionGraph,
                                    selectedNodeId = selectedNodeId,
                                    viewModel = viewModel,
                                    isLandscape = false
                                )

                                FloatingPanelType.COLOR_SCOPES -> VideoScopesPanel(
                                    scopeMode = scopeMode,
                                    scopeData = scopeData,
                                    onSelectScopeMode = { viewModel.setScopeMode(it) },
                                    scopeHeightDp = 136
                                )

                                FloatingPanelType.AUDIO_MIXER -> AudioMixerPanel(
                                    project = project,
                                    selectedClip = selectedClip,
                                    viewModel = viewModel,
                                    onImportAudio = { audioPicker.launch(arrayOf("audio/*")) }
                                )

                                FloatingPanelType.KEYFRAME_EDITOR -> KeyframeGraphPanel(
                                    selectedClip = selectedClip,
                                    playheadMs = playheadMs,
                                    viewModel = viewModel
                                )

                                FloatingPanelType.AI_ASSISTANT -> FloatingAiAssistantContent(
                                    isOnline = isOnline,
                                    onRunBeatSync = { viewModel.runAiBeatSync() },
                                    onRunSceneCut = { viewModel.runAiSceneDetection() },
                                    onRunVoiceEq = { viewModel.runAiAudioDsp(true) },
                                    onRunAutoCaptions = { viewModel.runAiAutoCaptions(project.name) },
                                    onOpenAiStudio = onOpenAiStudio
                                )

                                FloatingPanelType.EXPORT_DELIVER -> DeliverWorkspace(
                                    project = project,
                                    exportState = exportState,
                                    isHevcSupported = viewModel.isHevcSupported,
                                    viewModel = viewModel,
                                    compactFloating = true,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                        }
                    )
                }
            }
        }
    }

    if (showProjectSettingsDialog) {
        ProjectSettingsDialog(
            project = project,
            onDismiss = { showProjectSettingsDialog = false },
            onRename = { viewModel.renameCurrentProject(it) },
            onSetResolution = { viewModel.setResolution(it) },
            onSetAspectRatio = { viewModel.setAspectRatio(it) },
            onSetFrameRate = { viewModel.setFrameRate(it) },
            onSetPreviewQuality = { viewModel.setPreviewQuality(it) },
            onToggleSnap = { viewModel.toggleSnap() },
            onToggleMagnetic = { viewModel.toggleMagneticTimeline() },
            onOpenAppSettings = onOpenSettings
        )
    }

    if (showLayoutDialog) {
        CustomizeLayoutDialog(
            settings = settings,
            onApplyPreset = { preset ->
                settingsViewModel.applyLayoutPreset(preset)
                when (preset) {
                    WorkspaceLayoutPreset.COLOR_GRADING -> {
                        viewModel.selectWorkspace(WorkspacePage.COLOR)
                    }
                    WorkspaceLayoutPreset.FUSION_VFX -> {
                        viewModel.selectWorkspace(WorkspacePage.FUSION)
                    }
                    WorkspaceLayoutPreset.PRO_LANDSCAPE -> {
                        viewModel.setOrientationMode(OrientationMode.LANDSCAPE)
                    }
                    WorkspaceLayoutPreset.COMPACT_MOBILE,
                    WorkspaceLayoutPreset.STANDARD_MOBILE -> {
                        viewModel.setOrientationMode(OrientationMode.PORTRAIT)
                    }
                    WorkspaceLayoutPreset.CUSTOM -> {
                        val saved = settingsViewModel.loadSavedCustomLayout()
                        if (saved != null && saved.floatingWindowsJson.isNotBlank()) {
                            viewModel.floatingWindowManager.restoreFromJson(saved.floatingWindowsJson)
                        }
                    }
                }
            },
            onSaveCustomLayout = { name ->
                settingsViewModel.saveCustomLayout(viewModel.floatingWindowManager.toJson(), name)
            },
            onLoadCustomLayout = {
                val loaded = settingsViewModel.loadSavedCustomLayout()
                if (loaded != null) {
                    if (loaded.floatingWindowsJson.isNotBlank()) {
                        viewModel.floatingWindowManager.restoreFromJson(loaded.floatingWindowsJson)
                    } else {
                        viewModel.floatingWindowManager.dockAll()
                    }
                }
            },
            onRestorePreviousLayout = {
                settingsViewModel.restorePreviousLayout { restored ->
                    if (restored.floatingWindowsJson.isNotBlank()) {
                        viewModel.floatingWindowManager.restoreFromJson(restored.floatingWindowsJson)
                    }
                }
            },
            onResetLayout = {
                settingsViewModel.resetLayoutDefaults()
                viewModel.floatingWindowManager.dockAll()
            },
            onSetUiScale = { settingsViewModel.setUiScale(it) },
            onSetUiDensity = { settingsViewModel.setUiDensity(it) },
            onSetPreviewWeight = { settingsViewModel.setPreviewWeight(it) },
            onSetTimelineHeightFactor = { settingsViewModel.setTimelineHeightFactor(it) },
            onSetLeftPanelWeight = { settingsViewModel.setLeftPanelWeight(it) },
            onSetInspectorWeight = { settingsViewModel.setInspectorWeight(it) },
            onSetSidebarWidthDp = { settingsViewModel.setSidebarWidthDp(it) },
            onSetToolbarPosition = { settingsViewModel.setToolbarPosition(it) },
            onSetSidePanelSide = { settingsViewModel.setSidePanelSide(it) },
            onSetNavBarPosition = { settingsViewModel.setNavBarPosition(it) },
            onSetShowSidebar = { settingsViewModel.setShowSidebar(it) },
            onSetShowInspector = { settingsViewModel.setShowInspector(it) },
            onSetShowMediaBrowser = { settingsViewModel.setShowMediaBrowser(it) },
            onSetShowTimeline = { settingsViewModel.setShowTimeline(it) },
            onSetShowToolbar = { settingsViewModel.setShowToolbar(it) },
            onSetShowTopUndoRedo = { settingsViewModel.setShowTopUndoRedo(it) },
            onSetShowOrientationChip = { settingsViewModel.setShowOrientationChip(it) },
            onSetShowFloatingWindowBar = { settingsViewModel.setShowFloatingWindowBar(it) },
            onRenameCustomWorkspace = { settingsViewModel.setCustomWorkspaceName(it) },
            onDismiss = { showLayoutDialog = false }
        )
    }

    if (showFloatingManagerDialog) {
        FloatingWindowManagerDialog(
            windows = floatingWindows,
            onTogglePanel = { type ->
                viewModel.floatingWindowManager.toggleWindow(type, workspaceWidthDp, workspaceHeightDp)
            },
            onTileAll = {
                viewModel.floatingWindowManager.tileOpenWindows(workspaceWidthDp, workspaceHeightDp)
            },
            onDockAll = {
                viewModel.floatingWindowManager.dockAll()
            },
            onDismiss = { showFloatingManagerDialog = false }
        )
    }

    if (showTemplatesDialog) {
        TemplatesLibraryDialog(
            onDismiss = { showTemplatesDialog = false },
            onApplyToCurrentProject = { tpl ->
                showTemplatesDialog = false
                viewModel.applyTemplateToCurrentProject(tpl)
            }
        )
    }

    CinematicLoadingOverlay(
        visible = loadingTask.active,
        title = loadingTask.title,
        subtitle = loadingTask.subtitle,
        progress = loadingTask.progress,
        previewKind = loadingTask.previewKind,
        onCancel = if (loadingTask.cancellable) { { viewModel.cancelActiveLoadingTask() } } else null
    )
}

@Composable
private fun FloatingPreviewDockBanner(onDockBack: () -> Unit) {
    Surface(
        onClick = onDockBack,
        shape = RoundedCornerShape(10.dp),
        color = RkDeepRedGlow.copy(alpha = 0.5f),
        border = BorderStroke(1.dp, RkNeonRed.copy(alpha = 0.7f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("floating_preview_dock_banner")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(Icons.Filled.PictureInPictureAlt, null, tint = RkNeonRed, modifier = Modifier.size(16.dp))
                Text("Video Preview is floating in PiP", style = MaterialTheme.typography.labelMedium, color = RkTextPrimary)
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Icon(Icons.Filled.Dock, null, tint = RkSoftRed, modifier = Modifier.size(14.dp))
                Text("Dock", style = MaterialTheme.typography.labelSmall, color = RkSoftRed, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun FloatingPreviewDockPlaceholder(
    onDockBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onDockBack,
        shape = RoundedCornerShape(14.dp),
        color = RkPanel,
        border = BorderStroke(1.dp, RkNeonRed.copy(alpha = 0.55f)),
        modifier = modifier.testTag("floating_preview_dock_placeholder")
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(Icons.Filled.PictureInPictureAlt, null, tint = RkNeonRed, modifier = Modifier.size(30.dp))
            Spacer(Modifier.height(6.dp))
            Text("Preview Detached (Floating PiP)", style = MaterialTheme.typography.titleSmall, color = RkTextPrimary)
            Spacer(Modifier.height(4.dp))
            Text("Drag or resize the floating preview window, or tap here to dock it back.", style = MaterialTheme.typography.labelSmall, color = RkTextSecondary)
        }
    }
}

@Composable
private fun FloatingMediaBrowserContent(
    project: ProjectData,
    onSelectClip: (String) -> Unit,
    onImportVisual: () -> Unit,
    onImportAudio: () -> Unit
) {
    Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
            Button(
                onClick = onImportVisual,
                colors = ButtonDefaults.buttonColors(containerColor = RkPrimaryRed),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                modifier = Modifier.weight(1f)
            ) {
                Icon(Icons.Filled.Add, null, modifier = Modifier.size(14.dp))
                Spacer(Modifier.width(3.dp))
                Text("Video/Photo", fontSize = 11.sp)
            }
            OutlinedButton(
                onClick = onImportAudio,
                border = BorderStroke(1.dp, RkBorder),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                modifier = Modifier.weight(1f)
            ) {
                Icon(Icons.Filled.MusicNote, null, tint = RkTextPrimary, modifier = Modifier.size(14.dp))
                Spacer(Modifier.width(3.dp))
                Text("Audio", fontSize = 11.sp, color = RkTextPrimary)
            }
        }
        LazyColumn(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            items(project.clips, key = { it.id }) { clip ->
                Surface(
                    onClick = { onSelectClip(clip.id) },
                    shape = RoundedCornerShape(8.dp),
                    color = RkPanelElevated,
                    border = BorderStroke(1.dp, RkBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(clip.title, style = MaterialTheme.typography.labelMedium, color = RkTextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("${clip.trackType} • ${formatDurationShort(clip.durationMs)}", style = MaterialTheme.typography.labelSmall, color = RkTextSecondary)
                        }
                        if (clip.proxyPath.isNotBlank()) {
                            Text("PROXY", fontSize = 9.sp, color = RkProGold, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FloatingAiAssistantContent(
    isOnline: Boolean,
    onRunBeatSync: () -> Unit,
    onRunSceneCut: () -> Unit,
    onRunVoiceEq: () -> Unit,
    onRunAutoCaptions: () -> Unit,
    onOpenAiStudio: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        if (!isOnline) {
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = RkPanelElevated,
                border = BorderStroke(1.dp, RkWarning.copy(alpha = 0.7f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(modifier = Modifier.padding(6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.CloudOff, null, tint = RkWarning, modifier = Modifier.size(14.dp))
                    Text("Offline: On-device DSP tools ready. Cloud Gemini tools need internet.", fontSize = 10.sp, color = RkWarning)
                }
            }
        }
        Text("On-Device Quick Tools", style = MaterialTheme.typography.labelMedium, color = RkSoftRed)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
            OutlinedButton(onClick = onRunBeatSync, border = BorderStroke(1.dp, RkBorder), modifier = Modifier.weight(1f)) {
                Text("Beat Sync", fontSize = 11.sp, color = RkTextPrimary)
            }
            OutlinedButton(onClick = onRunSceneCut, border = BorderStroke(1.dp, RkBorder), modifier = Modifier.weight(1f)) {
                Text("Scene Cuts", fontSize = 11.sp, color = RkTextPrimary)
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
            OutlinedButton(onClick = onRunVoiceEq, border = BorderStroke(1.dp, RkBorder), modifier = Modifier.weight(1f)) {
                Text("Voice EQ", fontSize = 11.sp, color = RkTextPrimary)
            }
            Button(
                onClick = onRunAutoCaptions,
                enabled = isOnline,
                colors = ButtonDefaults.buttonColors(containerColor = RkPrimaryRed),
                modifier = Modifier.weight(1f)
            ) {
                Text("AI Captions", fontSize = 11.sp)
            }
        }
        Button(
            onClick = onOpenAiStudio,
            colors = ButtonDefaults.buttonColors(containerColor = RkDeepRedGlow),
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(Icons.Filled.AutoAwesome, null, tint = RkNeonRed, modifier = Modifier.size(15.dp))
            Spacer(Modifier.width(5.dp))
            Text("Open Full AI Studio (15 Tools)", fontSize = 11.sp, color = RkTextPrimary)
        }
    }
}

@Composable
private fun EditorTopBar(
    projectName: String,
    subtitle: String,
    isLandscape: Boolean,
    orientationMode: OrientationMode,
    activeWorkspace: WorkspacePage,
    settings: EditorSettings,
    isOnline: Boolean,
    openFloatingCount: Int,
    canUndo: Boolean,
    canRedo: Boolean,
    onBack: () -> Unit,
    onProjectSettingsClick: () -> Unit,
    onToggleOffline: () -> Unit,
    onOpenFloatingManager: () -> Unit,
    onOpenLayoutDialog: () -> Unit,
    onOpenTemplates: () -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onSave: () -> Unit,
    onCycleOrientation: () -> Unit,
    onSelectWorkspace: (WorkspacePage) -> Unit,
    onOpenSettings: () -> Unit,
    onExport: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 6.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        // Left: Back + Logo (landscape) + Project Title (flexible width, never pushes actions off-screen)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.weight(if (isLandscape) 0.28f else 0.42f)
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier
                    .size(34.dp)
                    .testTag("editor_back_button")
            ) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.cd_back), tint = RkTextPrimary, modifier = Modifier.size(18.dp))
            }
            if (isLandscape) {
                RKeidtLogoMark(size = 22.dp)
                Spacer(Modifier.width(5.dp))
            }
            Column(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(onClick = onProjectSettingsClick)
                    .padding(horizontal = 3.dp, vertical = 2.dp)
                    .testTag("editor_project_settings_button")
            ) {
                Text(
                    text = projectName,
                    style = MaterialTheme.typography.titleSmall,
                    color = RkTextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (!isLandscape) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = RkTextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        // Center (Landscape): Inline Workspace Selector
        if (isLandscape) {
            Row(
                modifier = Modifier.weight(0.30f),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = RkPanel,
                    border = BorderStroke(1.dp, RkBorder)
                ) {
                    Row(
                        modifier = Modifier
                            .horizontalScroll(rememberScrollState())
                            .padding(2.dp),
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        WorkspacePage.primaryWorkspaces.forEach { page ->
                            val sel = page == activeWorkspace
                            Surface(
                                onClick = { onSelectWorkspace(page) },
                                shape = RoundedCornerShape(8.dp),
                                color = if (sel) RkPrimaryRed else Color.Transparent,
                                modifier = Modifier.testTag("landscape_workspace_${page.name.lowercase()}")
                            ) {
                                Text(
                                    text = page.label,
                                    fontSize = 11.sp,
                                    fontWeight = if (sel) FontWeight.Bold else FontWeight.Medium,
                                    color = if (sel) Color.White else RkTextSecondary,
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        // Right: Horizontally scrollable action strip (prevents clipping on narrow 360dp phones!)
        Row(
            modifier = Modifier
                .weight(if (isLandscape) 0.42f else 0.58f)
                .horizontalScroll(rememberScrollState()),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp, Alignment.End)
        ) {
            OnlineStatusBadge(
                isOnline = isOnline,
                onClick = onToggleOffline
            )

            if (settings.showFloatingWindowBar) {
                Surface(
                    onClick = onOpenFloatingManager,
                    shape = RoundedCornerShape(8.dp),
                    color = if (openFloatingCount > 0) RkDeepRedGlow else RkPanel,
                    border = BorderStroke(1.dp, if (openFloatingCount > 0) RkNeonRed else RkBorder),
                    modifier = Modifier.testTag("editor_floating_pip_button")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Icon(Icons.Filled.PictureInPictureAlt, contentDescription = "Floating PiP Panels", tint = if (openFloatingCount > 0) RkNeonRed else RkTextPrimary, modifier = Modifier.size(14.dp))
                        Text(
                            text = if (openFloatingCount > 0) "PiP($openFloatingCount)" else "PiP",
                            fontSize = 10.sp,
                            color = RkTextPrimary
                        )
                    }
                }
            }

            Surface(
                onClick = onOpenTemplates,
                shape = RoundedCornerShape(8.dp),
                color = RkPanel,
                border = BorderStroke(1.dp, RkNeonRed.copy(alpha = 0.55f)),
                modifier = Modifier.testTag("editor_templates_button")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Icon(Icons.Filled.Dashboard, contentDescription = "Templates Library", tint = RkNeonRed, modifier = Modifier.size(13.dp))
                    Text("Templates", fontSize = 10.sp, color = RkTextPrimary)
                }
            }

            IconButton(
                onClick = onOpenLayoutDialog,
                modifier = Modifier
                    .size(30.dp)
                    .testTag("editor_layout_scale_button")
            ) {
                Icon(Icons.Filled.DisplaySettings, "Layout & UI Scale", tint = RkTextPrimary, modifier = Modifier.size(16.dp))
            }

            if (settings.showOrientationChip) {
                Surface(
                    onClick = onCycleOrientation,
                    shape = RoundedCornerShape(8.dp),
                    color = RkPanel,
                    border = BorderStroke(1.dp, if (orientationMode != OrientationMode.AUTO) RkNeonRed else RkBorder),
                    modifier = Modifier.testTag("editor_orientation_toggle")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Icon(Icons.Filled.ScreenRotation, contentDescription = "Switch Portrait/Landscape", tint = RkSoftRed, modifier = Modifier.size(13.dp))
                        Text(
                            text = when (orientationMode) {
                                OrientationMode.AUTO -> "Auto"
                                OrientationMode.PORTRAIT -> "9:16"
                                OrientationMode.LANDSCAPE -> "16:9"
                            },
                            fontSize = 10.sp,
                            color = RkTextPrimary
                        )
                    }
                }
            }

            if (settings.showTopUndoRedo) {
                IconButton(onClick = onUndo, enabled = canUndo, modifier = Modifier.size(30.dp)) {
                    Icon(Icons.AutoMirrored.Filled.Undo, stringResource(R.string.cd_undo), tint = if (canUndo) RkTextPrimary else RkTextSecondary.copy(0.35f), modifier = Modifier.size(16.dp))
                }
                IconButton(onClick = onRedo, enabled = canRedo, modifier = Modifier.size(30.dp)) {
                    Icon(Icons.AutoMirrored.Filled.Redo, stringResource(R.string.cd_redo), tint = if (canRedo) RkTextPrimary else RkTextSecondary.copy(0.35f), modifier = Modifier.size(16.dp))
                }
            }

            IconButton(
                onClick = onSave,
                modifier = Modifier
                    .size(30.dp)
                    .testTag("editor_save_button")
            ) {
                Icon(Icons.Filled.Save, stringResource(R.string.cd_save), tint = RkTextPrimary, modifier = Modifier.size(16.dp))
            }
            IconButton(
                onClick = onProjectSettingsClick,
                modifier = Modifier
                    .size(30.dp)
                    .testTag("editor_project_settings_icon")
            ) {
                Icon(Icons.Filled.Tune, "Project settings", tint = RkSoftRed, modifier = Modifier.size(16.dp))
            }
            IconButton(
                onClick = onOpenSettings,
                modifier = Modifier
                    .size(30.dp)
                    .testTag("editor_app_settings_icon")
            ) {
                Icon(Icons.Filled.Settings, stringResource(R.string.cd_settings), tint = RkTextPrimary, modifier = Modifier.size(16.dp))
            }
            Button(
                onClick = onExport,
                shape = RoundedCornerShape(9.dp),
                colors = ButtonDefaults.buttonColors(containerColor = RkPrimaryRed),
                contentPadding = PaddingValues(horizontal = 9.dp, vertical = 4.dp),
                modifier = Modifier
                    .height(30.dp)
                    .testTag("editor_export_button")
            ) {
                Text("Export", style = MaterialTheme.typography.labelSmall, color = RkTextPrimary)
            }
        }
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

@Composable
private fun CollapsibleLeftSidebar(
    expanded: Boolean,
    expandedWidthDp: Int = 66,
    onToggleExpand: () -> Unit,
    onImportMedia: () -> Unit,
    onAiTools: () -> Unit,
    onTemplates: () -> Unit,
    onAssets: () -> Unit,
    onEffects: () -> Unit,
    onTransitions: () -> Unit,
    onKeyframes: () -> Unit,
    onElements: () -> Unit,
    onMusic: () -> Unit,
    onSoundFx: () -> Unit,
    onText: () -> Unit,
    onStickers: () -> Unit,
    onAdjust: () -> Unit,
    onMore: () -> Unit
) {
    val scrollState = rememberScrollState()
    val widthDp by animateDpAsState(
        targetValue = if (expanded) expandedWidthDp.dp else 36.dp,
        animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMedium),
        label = "sidebar_width_anim"
    )

    Column(
        modifier = Modifier
            .width(widthDp)
            .fillMaxHeight()
            .clip(RoundedCornerShape(20.dp))
            .background(RkPanel.copy(alpha = 0.92f))
            .border(
                width = 1.dp,
                brush = Brush.verticalGradient(
                    listOf(RkNeonRed.copy(alpha = 0.85f), RkSoftRed.copy(alpha = 0.35f), RkNeonRed.copy(alpha = 0.75f))
                ),
                shape = RoundedCornerShape(20.dp)
            )
            .padding(vertical = 6.dp, horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        IconButton(
            onClick = onToggleExpand,
            modifier = Modifier
                .size(26.dp)
                .testTag("sidebar_toggle_button")
        ) {
            Icon(
                imageVector = if (expanded) Icons.Filled.ChevronLeft else Icons.Filled.ChevronRight,
                contentDescription = stringResource(R.string.cd_toggle_sidebar),
                tint = RkSoftRed,
                modifier = Modifier.size(18.dp)
            )
        }

        AnimatedVisibility(visible = expanded) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(scrollState),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(Brush.verticalGradient(listOf(RkPrimaryRed, RkDeepRedGlow)))
                        .border(1.dp, RkNeonRed, RoundedCornerShape(12.dp))
                        .clickable(onClick = onImportMedia)
                        .padding(vertical = 7.dp, horizontal = 4.dp)
                        .testTag("sidebar_media_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(Icons.Filled.Add, "Import media", tint = RkTextPrimary, modifier = Modifier.size(18.dp))
                        Text("Media", fontSize = 9.sp, color = RkTextPrimary, fontWeight = FontWeight.Bold)
                    }
                }

                SidebarToolItem(Icons.Filled.AutoAwesome, "AI Tools", badge = "AI", onClick = onAiTools, tag = "sidebar_ai")
                SidebarToolItem(Icons.Filled.AutoFixHigh, "Effects", badge = "55+", onClick = onEffects, tag = "sidebar_effects")
                SidebarToolItem(Icons.Filled.SwapHoriz, "Trans.", badge = "34+", onClick = onTransitions, tag = "sidebar_transitions")
                SidebarToolItem(Icons.Filled.Diamond, "Keyframes", onClick = onKeyframes, tag = "sidebar_keyframes", tintOverride = RkProGold)
                SidebarToolItem(Icons.Filled.Dashboard, "Templates", onClick = onTemplates)
                SidebarToolItem(Icons.Filled.Folder, "Assets", onClick = onAssets)
                SidebarToolItem(Icons.Filled.Category, "Elements", onClick = onElements)
                SidebarToolItem(Icons.Filled.MusicNote, "Music", onClick = onMusic)
                SidebarToolItem(Icons.Filled.GraphicEq, "Sound FX", onClick = onSoundFx)
                SidebarToolItem(Icons.Filled.TextFields, "Text", onClick = onText)
                SidebarToolItem(Icons.Filled.EmojiEmotions, "Stickers", onClick = onStickers)
                SidebarToolItem(Icons.Filled.Tune, "Color", onClick = onAdjust)
                SidebarToolItem(Icons.Filled.MoreHoriz, "More", onClick = onMore)
            }
        }
    }
}

@Composable
private fun SidebarToolItem(
    icon: ImageVector,
    label: String,
    badge: String? = null,
    tag: String? = null,
    tintOverride: Color? = null,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 3.dp)
            .then(if (tag != null) Modifier.testTag(tag) else Modifier),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box {
                Icon(icon, contentDescription = label, tint = tintOverride ?: RkTextPrimary, modifier = Modifier.size(19.dp))
                if (badge != null) {
                    Surface(
                        shape = RoundedCornerShape(4.dp),
                        color = RkPrimaryRed,
                        modifier = Modifier.align(Alignment.TopEnd)
                    ) {
                        Text(
                            text = badge,
                            fontSize = 6.5.sp,
                            color = RkTextPrimary,
                            modifier = Modifier.padding(horizontal = 2.dp)
                        )
                    }
                }
            }
            Spacer(Modifier.height(2.dp))
            Text(
                text = label,
                fontSize = 8.5.sp,
                color = RkTextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun WorkspaceSwitcherBar(
    activeWorkspace: WorkspacePage,
    onSelect: (WorkspacePage) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = RkPanel,
        border = BorderStroke(1.dp, RkBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(3.dp),
            horizontalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            val items = listOf(
                WorkspacePage.EDIT to Icons.Filled.Movie,
                WorkspacePage.FUSION to Icons.Filled.AccountTree,
                WorkspacePage.COLOR to Icons.Filled.ColorLens,
                WorkspacePage.FAIRLIGHT to Icons.Filled.GraphicEq
            )
            items.forEach { (page, icon) ->
                val selected = activeWorkspace == page
                val itemTint by animateColorAsState(
                    targetValue = if (selected) RkTextPrimary else RkTextSecondary,
                    animationSpec = tween(180),
                    label = "workspace_tint_${page.name}"
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(11.dp))
                        .background(
                            if (selected) Brush.verticalGradient(listOf(RkPrimaryRed.copy(alpha = 0.85f), RkDeepRedGlow))
                            else Brush.verticalGradient(listOf(Color.Transparent, Color.Transparent))
                        )
                        .border(
                            width = if (selected) 1.dp else 0.dp,
                            color = if (selected) RkNeonRed else Color.Transparent,
                            shape = RoundedCornerShape(11.dp)
                        )
                        .clickable { onSelect(page) }
                        .padding(vertical = 5.dp)
                        .testTag("workspace_tab_${page.name.lowercase()}"),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            imageVector = icon,
                            contentDescription = page.label,
                            tint = itemTint,
                            modifier = Modifier.size(17.dp)
                        )
                        Text(
                            text = page.label,
                            style = MaterialTheme.typography.labelSmall,
                            color = itemTint
                        )
                    }
                }
            }
        }
    }
}
