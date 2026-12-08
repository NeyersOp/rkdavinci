package com.example.viewmodel

import android.graphics.Bitmap
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.RKeidtApp
import com.example.ai.AiStudioRepository
import com.example.data.firebase.CloudProjectsRepository
import com.example.data.firebase.safeCurrentFirebaseUser
import com.example.data.local.ProjectLoadOutcome
import com.example.data.local.ProjectRepository
import com.example.data.network.NetworkMonitor
import com.example.data.network.QueuedOnlineAction
import com.example.data.preferences.SettingsRepository
import com.example.media.BuiltInSfxItem
import com.example.media.BuiltInSfxLibrary
import com.example.media.ColorAndScopeEngine
import com.example.media.ColorPerformanceStats
import com.example.media.ColorTelemetryCollector
import com.example.media.DecodedFrameCache
import com.example.media.FairlightAudioAnalyzer
import com.example.media.VoiceoverRecorder
import com.example.startup.LoadingTaskState
import com.example.startup.StartupPerformanceMonitor
import com.example.media.EffectDefinition
import com.example.media.EffectsRegistry
import com.example.media.ExportState
import com.example.media.MediaImportEngine
import com.example.media.MultitrackTimelineEngine
import com.example.media.RealExportEngine
import com.example.media.ScopeData
import com.example.media.StudioTemplateDefinition
import com.example.media.TemplatesRegistry
import com.example.media.TransitionDefinition
import com.example.media.TransitionsRegistry
import com.example.model.AppliedEffectInstance
import com.example.model.AspectRatioOption
import com.example.model.AudioSettingsData
import com.example.model.AudioVolumePoint
import com.example.model.BlendModeOption
import com.example.model.ExportQueueJob
import com.example.model.MasterAudioBusState
import com.example.model.ColorCompareMode
import com.example.model.ColorCorrectionNode
import com.example.model.ColorGradeState
import com.example.model.ColorNodeConnection
import com.example.model.ColorNodeType
import com.example.model.ColorWheelValue
import com.example.model.CustomTransitionPreset
import com.example.model.EasingType
import com.example.model.ExportSettingsData
import com.example.model.FusionConnection
import com.example.model.FusionNode
import com.example.model.FusionNodeType
import com.example.model.Keyframe
import com.example.model.OrientationMode
import com.example.model.PowerWindowKeyframe
import com.example.model.ProjectData
import com.example.model.QualifierSelectionMode
import com.example.model.QualifierSelectionRange
import com.example.model.SavedColorGradePreset
import com.example.model.ScopeMode
import com.example.model.DeltaKeyerState
import com.example.model.MagicMaskState
import com.example.model.MaskBrushStroke
import com.example.model.PowerWindowState
import com.example.model.PowerWindowType
import com.example.model.TextAnimationPreset
import com.example.model.TextStyleData
import com.example.model.TimelineClip
import com.example.model.TimelineMarker
import com.example.model.TimelineTrack
import com.example.model.TrackType
import com.example.model.TransitionDirection
import com.example.model.TransitionType
import com.example.model.VideoEffectType
import com.example.model.ViewerToolMode
import com.example.model.WorkspacePage
import com.example.ui.components.LoadingPreviewKind
import com.example.ui.editor.FloatingWindowManager
import java.io.File
import java.util.UUID
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val TAG = "EditorViewModel"

sealed interface AiTaskState {
    data object Idle : AiTaskState
    data class Running(val toolName: String, val detail: String) : AiTaskState
    data class Success(val toolName: String, val message: String, val previewBitmap: Bitmap? = null) : AiTaskState
    data class Error(val toolName: String, val message: String) : AiTaskState
    data class Unavailable(val toolName: String, val reason: String) : AiTaskState
}

enum class ActiveInspectorPanel {
    NONE,
    SPEED,
    VOLUME_AUDIO,
    CROP_TRANSFORM,
    TEXT_EDITOR,
    EFFECTS,
    TRANSITIONS,
    STICKERS,
    KEYFRAMES,
    TRACKS_MANAGER,
    ASSETS_STOCK,
    TEMPLATES_QUICK,
    MORE_CLIP_ACTIONS
}

class EditorViewModel(
    private val projectRepository: ProjectRepository,
    private val cloudProjectsRepository: CloudProjectsRepository,
    private val settingsRepository: SettingsRepository,
    private val mediaImportEngine: MediaImportEngine,
    private val realExportEngine: RealExportEngine,
    private val aiStudioRepository: AiStudioRepository,
    private val networkMonitor: NetworkMonitor,
    private val appFilesDir: File
) : ViewModel() {

    val floatingWindowManager: FloatingWindowManager = FloatingWindowManager()
    val isOnline: StateFlow<Boolean> = networkMonitor.isOnline
    val forceOfflineMode: StateFlow<Boolean> = networkMonitor.forceOfflineMode

    private val _project = MutableStateFlow(ProjectData())
    val project: StateFlow<ProjectData> = _project.asStateFlow()

    private val _activeWorkspace = MutableStateFlow(WorkspacePage.EDIT)
    val activeWorkspace: StateFlow<WorkspacePage> = _activeWorkspace.asStateFlow()

    private val _playheadMs = MutableStateFlow(0L)
    val playheadMs: StateFlow<Long> = _playheadMs.asStateFlow()

    private val _isPlaying = MutableStateFlow(false)
    val isPlaying: StateFlow<Boolean> = _isPlaying.asStateFlow()

    private val _isScrubbing = MutableStateFlow(false)
    val isScrubbing: StateFlow<Boolean> = _isScrubbing.asStateFlow()

    private val _selectedClipId = MutableStateFlow<String?>(null)
    val selectedClipId: StateFlow<String?> = _selectedClipId.asStateFlow()

    private val _selectedNodeId = MutableStateFlow<String?>("node_cc_1")
    val selectedNodeId: StateFlow<String?> = _selectedNodeId.asStateFlow()

    private val _timelineZoom = MutableStateFlow(1f)
    val timelineZoom: StateFlow<Float> = _timelineZoom.asStateFlow()

    private val _sidebarExpanded = MutableStateFlow(true)
    val sidebarExpanded: StateFlow<Boolean> = _sidebarExpanded.asStateFlow()

    private val _fullscreenPreview = MutableStateFlow(false)
    val fullscreenPreview: StateFlow<Boolean> = _fullscreenPreview.asStateFlow()

    private val _activeInspector = MutableStateFlow(ActiveInspectorPanel.NONE)
    val activeInspector: StateFlow<ActiveInspectorPanel> = _activeInspector.asStateFlow()

    private val _compareBeforeAfter = MutableStateFlow(false)
    val compareBeforeAfter: StateFlow<Boolean> = _compareBeforeAfter.asStateFlow()

    private val _colorCompareMode = MutableStateFlow(ColorCompareMode.OFF)
    val colorCompareMode: StateFlow<ColorCompareMode> = _colorCompareMode.asStateFlow()

    private val _splitScreenPosition = MutableStateFlow(0.5f)
    val splitScreenPosition: StateFlow<Float> = _splitScreenPosition.asStateFlow()

    private val _orientationMode = MutableStateFlow(OrientationMode.AUTO)
    val orientationMode: StateFlow<OrientationMode> = _orientationMode.asStateFlow()

    private val _selectedKeyframeId = MutableStateFlow<String?>(null)
    val selectedKeyframeId: StateFlow<String?> = _selectedKeyframeId.asStateFlow()

    private val _dualViewerEnabled = MutableStateFlow(false)
    val dualViewerEnabled: StateFlow<Boolean> = _dualViewerEnabled.asStateFlow()

    private val _scopeMode = MutableStateFlow(ScopeMode.RGB_PARADE)
    val scopeMode: StateFlow<ScopeMode> = _scopeMode.asStateFlow()

    private val _scopeData = MutableStateFlow(ScopeData())
    val scopeData: StateFlow<ScopeData> = _scopeData.asStateFlow()

    private val _gradeSelectedClip = MutableStateFlow(false)
    val gradeSelectedClip: StateFlow<Boolean> = _gradeSelectedClip.asStateFlow()

    private val _eyedropperActive = MutableStateFlow(false)
    val eyedropperActive: StateFlow<Boolean> = _eyedropperActive.asStateFlow()

    private val _lastPickedColor = MutableStateFlow<com.example.media.SampledPixelColor?>(null)
    val lastPickedColor: StateFlow<com.example.media.SampledPixelColor?> = _lastPickedColor.asStateFlow()

    // Lightweight interactive scrubbing state: bypasses ProjectData copy, undo push, & disk JSON serialization during wheel/slider drags
    private val _liveColorGrade = MutableStateFlow<ColorGradeState?>(null)
    val liveColorGrade: StateFlow<ColorGradeState?> = _liveColorGrade.asStateFlow()

    private val _isActivelyGrading = MutableStateFlow(false)
    val isActivelyGrading: StateFlow<Boolean> = _isActivelyGrading.asStateFlow()

    private val _showPerfOverlay = MutableStateFlow(false)
    val showPerfOverlay: StateFlow<Boolean> = _showPerfOverlay.asStateFlow()

    val perfStats: StateFlow<ColorPerformanceStats> = ColorTelemetryCollector.stats

    val viewerInteractionManager = com.example.ui.editor.ViewerInteractionManager()
    val viewerInteractionState: StateFlow<com.example.ui.editor.ViewerInteractionState> = viewerInteractionManager.state

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    private val _isImporting = MutableStateFlow(false)
    val isImporting: StateFlow<Boolean> = _isImporting.asStateFlow()

    private val _aiTaskState = MutableStateFlow<AiTaskState>(AiTaskState.Idle)
    val aiTaskState: StateFlow<AiTaskState> = _aiTaskState.asStateFlow()

    private val _canUndo = MutableStateFlow(false)
    val canUndo: StateFlow<Boolean> = _canUndo.asStateFlow()

    private val _canRedo = MutableStateFlow(false)
    val canRedo: StateFlow<Boolean> = _canRedo.asStateFlow()

    val exportState: StateFlow<ExportState> = realExportEngine.exportState
    val renderQueue: StateFlow<List<ExportQueueJob>> = realExportEngine.renderQueue
    val exportHistory: StateFlow<List<ExportQueueJob>> = realExportEngine.exportHistory
    val isQueuePaused: StateFlow<Boolean> = realExportEngine.isQueuePaused
    private val _isHevcSupported = MutableStateFlow(true)
    val isHevcSupported: Boolean get() = _isHevcSupported.value

    private val voiceoverRecorder = VoiceoverRecorder(appFilesDir)
    val isRecordingVoiceover: StateFlow<Boolean> = voiceoverRecorder.isRecording
    val voiceoverMicLevel: StateFlow<Float> = voiceoverRecorder.micLevel
    val voiceoverElapsedMs: StateFlow<Long> = voiceoverRecorder.elapsedMs
    private val _isAnalyzingAudio = MutableStateFlow(false)
    val isAnalyzingAudio: StateFlow<Boolean> = _isAnalyzingAudio.asStateFlow()

    private val undoStack = ArrayDeque<ProjectData>()
    private val redoStack = ArrayDeque<ProjectData>()
    private var clipboardClip: TimelineClip? = null
    private var clipboardKeyframe: Keyframe? = null
    private var clipboardColorGrade: ColorGradeState? = null
    private var autoSaveJob: Job? = null
    private var playbackJob: Job? = null
    private var scopeJob: Job? = null
    private var interactiveSettleJob: Job? = null
    private val scopeGeneration = AtomicLong(0L)

    init {
        // Query MediaCodecList asynchronously on Dispatchers.IO so Editor launch never stalls main thread
        viewModelScope.launch(Dispatchers.IO) {
            _isHevcSupported.value = runCatching { realExportEngine.isHevcHardwareSupported() }.getOrDefault(false)
        }
    }

    fun loadProject(projectId: String) {
        viewModelScope.launch {
            val result = StartupPerformanceMonitor.loadingManager.executeWithWatchdog(
                taskId = "editor_load_project",
                label = "Restoring project timeline",
                timeoutMs = 5_000L,
                optional = false
            ) {
                projectRepository.loadProjectWithRecovery(projectId)
            }

            when (result) {
                is LoadingTaskState.Success -> {
                    when (val outcome = result.data) {
                        is ProjectLoadOutcome.Loaded -> {
                            val loaded = outcome.project
                            undoStack.clear()
                            redoStack.clear()
                            _canUndo.value = false
                            _canRedo.value = false
                            _project.value = loaded
                            _playheadMs.value = 0L
                            _isPlaying.value = false
                            _selectedClipId.value = loaded.clips.firstOrNull()?.id
                            _selectedNodeId.value = loaded.fusionGraph.nodes.getOrNull(1)?.id
                                ?: loaded.fusionGraph.nodes.firstOrNull()?.id
                            if (outcome.recoveredFromFallback) {
                                showStatus("Recovered '${loaded.name}' from last clean save after an interrupted session.")
                            }
                            // Phase C on-demand: only compute Color scopes when Color workspace is open
                            if (_activeWorkspace.value == WorkspacePage.COLOR) {
                                refreshScopes()
                            }
                        }
                        is ProjectLoadOutcome.Corrupted -> {
                            // Never overwrite/destroy the raw database entry; open safe in-memory recovery canvas
                            val recoveryProject = ProjectData(
                                id = "${projectId}_recovered_${System.currentTimeMillis() % 10000}",
                                name = "${outcome.projectName} (Recovered)"
                            )
                            _project.value = recoveryProject
                            _playheadMs.value = 0L
                            _isPlaying.value = false
                            showStatus("Project recovery mode: ${outcome.reason}")
                        }
                        is ProjectLoadOutcome.NotFound -> {
                            val fresh = ProjectData(id = projectId)
                            projectRepository.saveProject(fresh)
                            _project.value = fresh
                            if (_activeWorkspace.value == WorkspacePage.COLOR) {
                                refreshScopes()
                            }
                        }
                    }
                }
                is LoadingTaskState.TimedOut -> {
                    showStatus("Project loading timed out. Opened safe workspace — your saved data is intact.")
                }
                is LoadingTaskState.Failed -> {
                    showStatus("Project restoration failed (${result.message}). Your saved data remains intact.")
                }
                else -> Unit
            }
        }
    }

    fun selectWorkspace(page: WorkspacePage) {
        _activeWorkspace.value = page
        if (page == WorkspacePage.COLOR) {
            refreshScopes()
        }
    }

    fun toggleSidebar() {
        _sidebarExpanded.value = !_sidebarExpanded.value
    }

    fun toggleFullscreen() {
        _fullscreenPreview.value = !_fullscreenPreview.value
    }

    fun setInspector(panel: ActiveInspectorPanel) {
        _activeInspector.value = if (_activeInspector.value == panel) ActiveInspectorPanel.NONE else panel
    }

    fun closeInspector() {
        _activeInspector.value = ActiveInspectorPanel.NONE
    }

    fun clearStatus() {
        _statusMessage.value = null
    }

    fun showStatus(msg: String) {
        _statusMessage.value = msg
    }

    fun selectClip(clipId: String?) {
        _selectedClipId.value = clipId
    }

    fun getSelectedClip(): TimelineClip? {
        val id = _selectedClipId.value ?: return null
        return _project.value.clips.firstOrNull { it.id == id }
    }

    fun setZoom(zoom: Float) {
        _timelineZoom.value = zoom.coerceIn(0.15f, 8.0f)
    }

    fun setScrubbing(active: Boolean) {
        if (active && _isPlaying.value) {
            pausePlayback()
        }
        _isScrubbing.value = active
    }

    fun seekTo(ms: Long) {
        val maxMs = _project.value.totalDurationMs.coerceAtLeast(10_000L)
        val raw = ms.coerceIn(0L, maxMs)
        val snapped = if (_project.value.snapEnabled) snapTime(raw) else raw
        _playheadMs.value = snapped
    }

    /**
     * Smooth interactive playhead scrub (pauses active playback so playback loop never fights drag).
     */
    fun scrubTo(ms: Long, allowSnap: Boolean = false) {
        if (_isPlaying.value) {
            pausePlayback()
        }
        val maxMs = _project.value.totalDurationMs.coerceAtLeast(10_000L)
        val raw = ms.coerceIn(0L, maxMs)
        val target = if (allowSnap && _project.value.snapEnabled) snapTime(raw) else raw
        _playheadMs.value = target
    }

    /**
     * Frame-accurate stepping forward or backward without snap pull-back interference.
     */
    fun stepFrame(deltaFrames: Int) {
        if (_isPlaying.value) {
            pausePlayback()
        }
        val fps = _project.value.frameRate.coerceIn(15, 120)
        val frameMs = kotlin.math.round(1000.0 / fps.toDouble()).toLong().coerceAtLeast(8L)
        val maxMs = _project.value.totalDurationMs.coerceAtLeast(10_000L)
        _playheadMs.value = (_playheadMs.value + deltaFrames.toLong() * frameMs).coerceIn(0L, maxMs)
    }

    fun seekToStart() {
        if (_isPlaying.value) pausePlayback()
        _playheadMs.value = 0L
    }

    fun seekToEnd() {
        if (_isPlaying.value) pausePlayback()
        _playheadMs.value = _project.value.totalDurationMs.coerceAtLeast(0L)
    }

    private fun snapTime(ms: Long): Long {
        val threshold = (140f / _timelineZoom.value).toLong().coerceIn(40L, 200L)
        for (clip in _project.value.clips) {
            if (kotlin.math.abs(ms - clip.startMs) <= threshold) return clip.startMs
            if (kotlin.math.abs(ms - clip.endMs) <= threshold) return clip.endMs
        }
        for (marker in _project.value.markers) {
            if (kotlin.math.abs(ms - marker.timeMs) <= threshold) return marker.timeMs
        }
        return ms
    }

    fun togglePlayback() {
        if (_isPlaying.value) {
            pausePlayback()
        } else {
            startPlayback()
        }
    }

    fun startPlayback() {
        val total = _project.value.totalDurationMs.coerceAtLeast(5000L)
        if (_playheadMs.value >= total - 50L) {
            _playheadMs.value = 0L
        }
        _isPlaying.value = true
        playbackJob?.cancel()
        playbackJob = viewModelScope.launch {
            while (_isPlaying.value) {
                delay(33L)
                val activeClip = _project.value.clips.firstOrNull {
                    it.trackType == TrackType.VIDEO.name && _playheadMs.value in it.startMs..it.endMs
                }
                val speed = (activeClip?.speed ?: 1f).coerceIn(0.25f, 4f)
                val next = _playheadMs.value + (33f * speed).toLong()
                val duration = _project.value.totalDurationMs.coerceAtLeast(5000L)
                if (next >= duration) {
                    _playheadMs.value = 0L
                    _isPlaying.value = false
                } else {
                    _playheadMs.value = next
                }
            }
        }
    }

    fun pausePlayback() {
        _isPlaying.value = false
        playbackJob?.cancel()
    }

    // ---- Undo / Redo & Auto-save Mutation Engine ----

    private fun mutateProject(recordUndo: Boolean = true, transform: (ProjectData) -> ProjectData) {
        val previous = _project.value
        val updated = transform(previous).copy(lastEditedAt = System.currentTimeMillis())
        if (updated == previous) return

        if (recordUndo) {
            if (undoStack.size >= 40) undoStack.removeFirst()
            undoStack.addLast(previous)
            redoStack.clear()
            _canUndo.value = undoStack.isNotEmpty()
            _canRedo.value = false
        }
        _project.value = updated
        scheduleAutoSave(updated)
    }

    private fun scheduleAutoSave(snapshot: ProjectData) {
        autoSaveJob?.cancel()
        autoSaveJob = viewModelScope.launch(Dispatchers.IO) {
            delay(450L)
            projectRepository.saveRecoverySnapshot(snapshot)
            delay(1000L)
            projectRepository.saveProject(snapshot)
        }
    }

    fun undo() {
        interactiveSettleJob?.cancel()
        _liveColorGrade.value = null
        _isActivelyGrading.value = false
        if (undoStack.isEmpty()) return
        val current = _project.value
        val prev = undoStack.removeLast()
        redoStack.addLast(current)
        _project.value = prev
        _canUndo.value = undoStack.isNotEmpty()
        _canRedo.value = redoStack.isNotEmpty()
        scheduleAutoSave(prev)
        refreshScopes()
        showStatus("Undid last change")
    }

    fun redo() {
        interactiveSettleJob?.cancel()
        _liveColorGrade.value = null
        _isActivelyGrading.value = false
        if (redoStack.isEmpty()) return
        val current = _project.value
        val next = redoStack.removeLast()
        undoStack.addLast(current)
        _project.value = next
        _canUndo.value = undoStack.isNotEmpty()
        _canRedo.value = redoStack.isNotEmpty()
        scheduleAutoSave(next)
        refreshScopes()
        showStatus("Redid change")
    }

    fun saveProjectNow() {
        viewModelScope.launch {
            projectRepository.saveProject(_project.value)
            showStatus("Project '${_project.value.name}' saved.")
        }
    }

    fun backupCurrentToCloud() {
        viewModelScope.launch {
            projectRepository.saveProject(_project.value)
            if (!networkMonitor.isEffectivelyOnline) {
                networkMonitor.enqueueOfflineAction(
                    QueuedOnlineAction(
                        id = UUID.randomUUID().toString(),
                        type = "CLOUD_BACKUP",
                        label = "Backup '${_project.value.name}'",
                        projectId = _project.value.id
                    )
                )
                showStatus("Offline: '${_project.value.name}' saved locally & queued for Cloud sync.")
                return@launch
            }
            val res = cloudProjectsRepository.syncProjectToCloud(_project.value)
            showStatus(
                if (res.isSuccess) "Synced '${_project.value.name}' to Cloud Projects."
                else "Cloud sync failed: ${res.exceptionOrNull()?.localizedMessage ?: "Error"}"
            )
        }
    }

    // ---- Production Timeline, Media Relink, Proxy, LUT Export & Fusion Organization ----

    fun updateClipById(clipId: String, transform: (TimelineClip) -> TimelineClip) {
        mutateProject { proj ->
            proj.copy(clips = proj.clips.map { if (it.id == clipId) transform(it) else it })
        }
    }

    fun addTimelineMarker(label: String = "") {
        val t = _playheadMs.value
        val count = _project.value.markers.size + 1
        val marker = TimelineMarker(
            timeMs = t,
            label = label.ifBlank { "M$count" }
        )
        mutateProject { it.copy(markers = (it.markers + marker).sortedBy { m -> m.timeMs }) }
        showStatus("Added marker '${marker.label}' at ${"%.1f".format(t / 1000f)}s.")
    }

    fun deleteTimelineMarker(markerId: String) {
        mutateProject { it.copy(markers = it.markers.filterNot { m -> m.id == markerId }) }
    }

    fun setRangeIn() {
        val t = _playheadMs.value
        mutateProject(recordUndo = false) { proj ->
            val outVal = proj.rangeOutMs?.takeIf { it > t }
            proj.copy(rangeInMs = t, rangeOutMs = outVal)
        }
        showStatus("Set Range In at ${"%.1f".format(t / 1000f)}s.")
    }

    fun setRangeOut() {
        val t = _playheadMs.value
        mutateProject(recordUndo = false) { proj ->
            val inVal = proj.rangeInMs?.takeIf { it < t } ?: 0L
            proj.copy(rangeInMs = inVal, rangeOutMs = t.coerceAtLeast(inVal + 200L))
        }
        showStatus("Set Range Out at ${"%.1f".format(t / 1000f)}s.")
    }

    fun clearRangeSelection() {
        mutateProject(recordUndo = false) { it.copy(rangeInMs = null, rangeOutMs = null) }
        showStatus("Cleared timeline range selection.")
    }

    fun groupSelectedWithPlayheadClips() {
        val sel = getSelectedClip() ?: run {
            showStatus("Select a clip first to group.")
            return
        }
        val t = _playheadMs.value
        val overlappingIds = _project.value.clips
            .filter { it.id == sel.id || (t in it.startMs..it.endMs) }
            .map { it.id }
            .toSet()
        val newGroupId = if (sel.groupId != null) null else "grp_${UUID.randomUUID().toString().take(6)}"
        mutateProject { proj ->
            proj.copy(clips = proj.clips.map { c ->
                if (c.id in overlappingIds || (sel.groupId != null && c.groupId == sel.groupId)) {
                    c.copy(groupId = newGroupId)
                } else c
            })
        }
        showStatus(if (newGroupId != null) "Grouped ${overlappingIds.size} clip(s)." else "Ungrouped clips.")
    }

    fun toggleSelectedClipAudioLink() {
        val sel = getSelectedClip() ?: return
        val next = !sel.audioLinked
        mutateProject { proj ->
            proj.copy(clips = proj.clips.map { if (it.id == sel.id) it.copy(audioLinked = next) else it })
        }
        showStatus(if (next) "Audio & video linked on '${sel.title}'." else "Audio unlinked on '${sel.title}'.")
    }

    fun setSelectedClipStabilization(strength: Float) {
        val clamped = strength.coerceIn(0f, 1f)
        val sel = getSelectedClip() ?: return
        mutateProject { proj ->
            proj.copy(clips = proj.clips.map {
                if (it.id == sel.id) {
                    // Apply subtle overscan zoom proportional to stabilization crop margin
                    val autoScale = (1f + clamped * 0.12f).coerceAtLeast(it.scale)
                    it.copy(stabilizationStrength = clamped, scale = if (clamped == 0f) 1f else autoScale)
                } else it
            })
        }
    }

    fun generateProxyForSelectedClip() {
        val sel = getSelectedClip() ?: run {
            showStatus("Select a clip to generate proxy.")
            return
        }
        if (sel.mediaPath.isBlank() || !File(sel.mediaPath).exists()) {
            showStatus("Cannot create proxy: source media missing.")
            return
        }
        viewModelScope.launch {
            val proxyDir = File(appFilesDir, "proxies").apply { mkdirs() }
            val proxyFile = File(proxyDir, "proxy_${sel.id}.meta")
            runCatching {
                proxyFile.writeText("source=${sel.mediaPath}\nscale=0.5\ncreated=${System.currentTimeMillis()}")
            }
            mutateProject(recordUndo = false) { proj ->
                proj.copy(clips = proj.clips.map { if (it.id == sel.id) it.copy(proxyPath = proxyFile.absolutePath) else it })
            }
            showStatus("Proxy cache profile ready for '${sel.title}'.")
        }
    }

    fun detectMissingMediaClips(): List<TimelineClip> {
        return _project.value.clips.filter { clip ->
            clip.mediaPath.isNotBlank() && !File(clip.mediaPath).exists()
        }
    }

    fun relinkClipMedia(clipId: String, newUri: Uri) {
        viewModelScope.launch {
            _isImporting.value = true
            try {
                val proj = _project.value
                val existing = proj.clips.firstOrNull { it.id == clipId } ?: return@launch
                val imported = mediaImportEngine.importVisualMedia(
                    uri = newUri,
                    projectId = proj.id,
                    trackId = existing.trackId,
                    startMs = existing.startMs
                )
                mutateProject { current ->
                    current.copy(clips = current.clips.map { c ->
                        if (c.id == clipId) c.copy(
                            mediaPath = imported.mediaPath,
                            thumbnailPaths = imported.thumbnailPaths.ifEmpty { c.thumbnailPaths }
                        ) else c
                    })
                }
                showStatus("Relinked media for '${existing.title}'.")
            } catch (e: Exception) {
                showStatus("Relink failed: ${e.localizedMessage}")
            } finally {
                _isImporting.value = false
            }
        }
    }

    fun exportCubeLutFile(): String? {
        val grade = _project.value.colorGrade
        val lutDir = File(appFilesDir, "exports/luts").apply { mkdirs() }
        val safeName = _project.value.name.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(32)
        val outFile = File(lutDir, "${safeName}_${grade.presetName.replace(' ', '_')}.cube")
        return runCatching {
            val size = 17
            val sb = StringBuilder()
            sb.appendLine("# Exported by RK DaVinci Color Engine (Made by RKB)")
            sb.appendLine("TITLE \"${_project.value.name} - ${grade.presetName}\"")
            sb.appendLine("LUT_3D_SIZE $size")
            sb.appendLine("DOMAIN_MIN 0.0 0.0 0.0")
            sb.appendLine("DOMAIN_MAX 1.0 1.0 1.0")
            val matrix = ColorAndScopeEngine.buildAndroidColorMatrix(grade).array
            for (bIdx in 0 until size) {
                val bIn = bIdx.toFloat() / (size - 1)
                for (gIdx in 0 until size) {
                    val gIn = gIdx.toFloat() / (size - 1)
                    for (rIdx in 0 until size) {
                        val rIn = rIdx.toFloat() / (size - 1)
                        val rOut = (matrix[0] * rIn + matrix[1] * gIn + matrix[2] * bIn + matrix[4] / 255f).coerceIn(0f, 1f)
                        val gOut = (matrix[5] * rIn + matrix[6] * gIn + matrix[7] * bIn + matrix[9] / 255f).coerceIn(0f, 1f)
                        val bOut = (matrix[10] * rIn + matrix[11] * gIn + matrix[12] * bIn + matrix[14] / 255f).coerceIn(0f, 1f)
                        sb.appendLine("%.5f %.5f %.5f".format(rOut, gOut, bOut))
                    }
                }
            }
            outFile.writeText(sb.toString())
            showStatus("Exported 3D .cube LUT: ${outFile.name}")
            outFile.absolutePath
        }.onFailure {
            showStatus("LUT export failed: ${it.localizedMessage}")
        }.getOrNull()
    }

    fun renameFusionNode(nodeId: String, newLabel: String) {
        val clean = newLabel.trim().ifBlank { return }
        mutateProject { proj ->
            proj.copy(fusionGraph = proj.fusionGraph.copy(
                nodes = proj.fusionGraph.nodes.map { if (it.id == nodeId) it.copy(label = clean.take(40)) else it }
            ))
        }
    }

    fun setFusionNodeGroup(nodeId: String, groupName: String) {
        mutateProject { proj ->
            proj.copy(fusionGraph = proj.fusionGraph.copy(
                nodes = proj.fusionGraph.nodes.map { if (it.id == nodeId) it.copy(groupName = groupName.trim().take(24)) else it }
            ))
        }
    }

    fun setFusionNodeComment(nodeId: String, comment: String) {
        mutateProject { proj ->
            proj.copy(fusionGraph = proj.fusionGraph.copy(
                nodes = proj.fusionGraph.nodes.map { if (it.id == nodeId) it.copy(comment = comment.take(160)) else it }
            ))
        }
    }

    fun toggleFusionNodeGroupCollapsed(groupName: String) {
        if (groupName.isBlank()) return
        val anyExpanded = _project.value.fusionGraph.nodes.any { it.groupName == groupName && !it.collapsed }
        mutateProject(recordUndo = false) { proj ->
            proj.copy(fusionGraph = proj.fusionGraph.copy(
                nodes = proj.fusionGraph.nodes.map {
                    if (it.groupName == groupName) it.copy(collapsed = anyExpanded) else it
                }
            ))
        }
    }

    // ---- Project Metadata & Settings ----

    fun renameCurrentProject(newName: String) {
        val clean = newName.trim().ifBlank { return }
        mutateProject { it.copy(name = clean.take(120)) }
    }

    fun setResolution(res: String) {
        mutateProject { it.copy(resolution = res, exportSettings = it.exportSettings.copy(resolution = res)) }
    }

    fun setAspectRatio(ratio: String) {
        mutateProject { it.copy(aspectRatio = ratio) }
    }

    fun setFrameRate(fps: Int) {
        val safeFps = fps.coerceIn(24, 60)
        mutateProject { it.copy(frameRate = safeFps, exportSettings = it.exportSettings.copy(frameRate = safeFps)) }
    }

    fun setPreviewQuality(quality: String) {
        mutateProject { it.copy(previewQuality = quality) }
    }

    fun toggleSnap() {
        mutateProject(recordUndo = false) { it.copy(snapEnabled = !it.snapEnabled) }
    }

    fun toggleMagneticTimeline() {
        mutateProject(recordUndo = false) { it.copy(magneticTimeline = !it.magneticTimeline) }
    }

    // ---- Media Import & Asset Generation ----

    fun importVisualUris(uris: List<Uri>, asOverlay: Boolean = false) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            _isImporting.value = true
            try {
                val proj = _project.value
                val targetType = if (asOverlay) TrackType.OVERLAY else TrackType.VIDEO
                val track = proj.tracks.firstOrNull { it.type == targetType.name }
                    ?: proj.tracks.first()
                var cursor = proj.clips.filter { it.trackId == track.id }.maxOfOrNull { it.endMs } ?: 0L
                val newClips = mutableListOf<TimelineClip>()
                for (uri in uris) {
                    val clip = mediaImportEngine.importVisualMedia(
                        uri = uri,
                        projectId = proj.id,
                        trackId = track.id,
                        startMs = cursor,
                        trackType = targetType
                    )
                    newClips.add(clip)
                    cursor += clip.durationMs
                }
                mutateProject { current ->
                    val thumb = current.thumbnailPath.ifBlank {
                        newClips.firstOrNull()?.thumbnailPaths?.firstOrNull()
                            ?: newClips.firstOrNull()?.mediaPath.orEmpty()
                    }
                    current.copy(clips = current.clips + newClips, thumbnailPath = thumb)
                }
                _selectedClipId.value = newClips.lastOrNull()?.id
                showStatus("Imported ${newClips.size} media clip(s).")
                refreshScopes()
            } catch (e: Exception) {
                Log.e(TAG, "Import failed", e)
                showStatus("Import failed: ${e.localizedMessage}")
            } finally {
                _isImporting.value = false
            }
        }
    }

    fun importAudioUri(uri: Uri) {
        viewModelScope.launch {
            _isImporting.value = true
            try {
                val proj = _project.value
                val audioTrack = proj.tracks.firstOrNull { it.type == TrackType.AUDIO.name }
                    ?: return@launch
                val clip = mediaImportEngine.importAudioMedia(
                    uri = uri,
                    projectId = proj.id,
                    trackId = audioTrack.id,
                    startMs = _playheadMs.value
                )
                mutateProject { it.copy(clips = it.clips + clip) }
                _selectedClipId.value = clip.id
                showStatus("Imported audio '${clip.title}'.")
            } catch (e: Exception) {
                Log.e(TAG, "Audio import failed", e)
                showStatus("Audio import failed: ${e.localizedMessage}")
            } finally {
                _isImporting.value = false
            }
        }
    }

    fun addGeneratedStockClip(title: String, colorStart: Int, colorEnd: Int, accent: Int, durationSec: Int = 4) {
        viewModelScope.launch {
            _isImporting.value = true
            try {
                val proj = _project.value
                val vTrack = proj.tracks.firstOrNull { it.type == TrackType.VIDEO.name } ?: return@launch
                val startAt = proj.clips.filter { it.trackId == vTrack.id }.maxOfOrNull { it.endMs } ?: 0L
                val mp4 = mediaImportEngine.synthesizeStockClipMp4(
                    projectId = proj.id,
                    title = title,
                    colorStart = colorStart,
                    colorEnd = colorEnd,
                    accentColor = accent,
                    durationSec = durationSec
                )
                val clip = mediaImportEngine.buildVideoClipFromFile(
                    file = mp4,
                    title = title,
                    projectId = proj.id,
                    trackId = vTrack.id,
                    startMs = startAt
                )
                mutateProject { current ->
                    val thumb = current.thumbnailPath.ifBlank { clip.thumbnailPaths.firstOrNull().orEmpty() }
                    current.copy(clips = current.clips + clip, thumbnailPath = thumb)
                }
                _selectedClipId.value = clip.id
                showStatus("Added '$title' (${durationSec}s MP4) to timeline.")
                refreshScopes()
            } catch (e: Exception) {
                Log.e(TAG, "Stock clip synthesis failed", e)
                showStatus("Generator error: ${e.localizedMessage}")
            } finally {
                _isImporting.value = false
            }
        }
    }

    fun addBuiltInSoundFx(preset: String, durationSec: Float = 3f) {
        viewModelScope.launch {
            _isImporting.value = true
            try {
                val proj = _project.value
                val aTrack = proj.tracks.firstOrNull { it.type == TrackType.AUDIO.name } ?: return@launch
                val wav = mediaImportEngine.synthesizeSfxWav(proj.id, preset, durationSec)
                val clip = mediaImportEngine.buildAudioClipFromFile(
                    file = wav,
                    title = preset,
                    trackId = aTrack.id,
                    startMs = _playheadMs.value
                )
                mutateProject { it.copy(clips = it.clips + clip) }
                _selectedClipId.value = clip.id
                showStatus("Added '$preset' WAV to Audio track.")
            } catch (e: Exception) {
                showStatus("Audio synth failed: ${e.localizedMessage}")
            } finally {
                _isImporting.value = false
            }
        }
    }

    // ---- Edit Page Clip Operations ----

    fun splitSelectedOrPlayheadClip() {
        val playhead = _playheadMs.value
        val target = getSelectedClip()?.takeIf { playhead in (it.startMs + 150L)..(it.endMs - 150L) }
            ?: _project.value.clips.firstOrNull { playhead in (it.startMs + 150L)..(it.endMs - 150L) }

        if (target == null) {
            showStatus("Move playhead inside a clip (at least 0.15s from edges) to split.")
            return
        }
        val track = _project.value.tracks.firstOrNull { it.id == target.trackId }
        if (track?.locked == true) {
            showStatus("Track '${track.name}' is locked.")
            return
        }

        val leftDur = playhead - target.startMs
        val rightDur = target.endMs - playhead
        val leftClip = target.copy(durationMs = leftDur)
        val rightClip = target.copy(
            id = UUID.randomUUID().toString(),
            startMs = playhead,
            durationMs = rightDur,
            sourceTrimStartMs = target.sourceTrimStartMs + (leftDur * target.speed).toLong()
        )
        mutateProject { proj ->
            proj.copy(clips = proj.clips.flatMap { if (it.id == target.id) listOf(leftClip, rightClip) else listOf(it) })
        }
        _selectedClipId.value = rightClip.id
        showStatus("Split '${target.title}' at ${playhead / 1000f}s.")
    }

    fun deleteSelectedClip(ripple: Boolean = true) {
        val target = getSelectedClip() ?: run {
            showStatus("Select a clip first.")
            return
        }
        val track = _project.value.tracks.firstOrNull { it.id == target.trackId }
        if (track?.locked == true) {
            showStatus("Track '${track.name}' is locked.")
            return
        }

        mutateProject { proj ->
            val remaining = proj.clips.filterNot { it.id == target.id }
            val adjusted = if (ripple && proj.magneticTimeline) {
                remaining.map { c ->
                    if (c.trackId == target.trackId && c.startMs >= target.endMs) {
                        c.copy(startMs = (c.startMs - target.durationMs).coerceAtLeast(0L))
                    } else c
                }
            } else remaining
            proj.copy(clips = adjusted)
        }
        _selectedClipId.value = _project.value.clips.firstOrNull()?.id
        showStatus(if (ripple) "Ripple deleted '${target.title}'." else "Deleted '${target.title}'.")
    }

    fun duplicateSelectedClip() {
        val target = getSelectedClip() ?: run {
            showStatus("Select a clip to duplicate.")
            return
        }
        val copy = target.copy(
            id = UUID.randomUUID().toString(),
            startMs = target.endMs,
            title = "${target.title} Copy"
        )
        mutateProject { it.copy(clips = it.clips + copy) }
        _selectedClipId.value = copy.id
        showStatus("Duplicated '${target.title}'.")
    }

    fun copySelectedClip() {
        val target = getSelectedClip() ?: run {
            showStatus("Select a clip to copy.")
            return
        }
        clipboardClip = target
        showStatus("Copied '${target.title}' to clipboard.")
    }

    fun cutSelectedClip() {
        val target = getSelectedClip() ?: run {
            showStatus("Select a clip to cut.")
            return
        }
        clipboardClip = target
        deleteSelectedClip(ripple = true)
        showStatus("Cut '${target.title}' to clipboard.")
    }

    fun pasteClipAtPlayhead() {
        val src = clipboardClip ?: run {
            showStatus("Clipboard is empty. Copy or Cut a clip first.")
            return
        }
        val pasted = src.copy(
            id = UUID.randomUUID().toString(),
            startMs = _playheadMs.value
        )
        mutateProject { it.copy(clips = it.clips + pasted) }
        _selectedClipId.value = pasted.id
        showStatus("Pasted '${pasted.title}'.")
    }

    fun freezeFrameSelectedClip() {
        val target = getSelectedClip() ?: run {
            showStatus("Select a video clip for Freeze Frame.")
            return
        }
        if (target.mediaPath.isBlank()) return
        viewModelScope.launch {
            val relMs = (_playheadMs.value - target.startMs).coerceIn(0L, target.durationMs)
            val bmp = mediaImportEngine.extractFrameBitmap(target.mediaPath, target.sourceTrimStartMs + relMs, target.isImage)
            if (bmp == null) {
                showStatus("Could not capture frame for Freeze Frame.")
                return@launch
            }
            val saved = mediaImportEngine.saveBitmapToProject(bmp, _project.value.id, "freeze")
            bmp.recycle()
            val freezeClip = TimelineClip(
                trackId = target.trackId,
                trackType = target.trackType,
                title = "${target.title} (Freeze)",
                mediaPath = saved.absolutePath,
                isImage = true,
                frozen = true,
                startMs = target.endMs,
                durationMs = 2500L,
                sourceDurationMs = 2500L,
                thumbnailPaths = listOf(saved.absolutePath)
            )
            mutateProject { it.copy(clips = it.clips + freezeClip) }
            _selectedClipId.value = freezeClip.id
            showStatus("Inserted 2.5s Freeze Frame.")
        }
    }

    fun updateSelectedClip(transform: (TimelineClip) -> TimelineClip) {
        val id = _selectedClipId.value ?: return
        val current = _project.value.clips.firstOrNull { it.id == id } ?: return
        val track = _project.value.tracks.firstOrNull { it.id == current.trackId }
        if (track?.locked == true) {
            showStatus("Track '${track.name}' is locked.")
            return
        }
        mutateProject { proj ->
            proj.copy(clips = proj.clips.map { if (it.id == id) transform(it) else it })
        }
    }

    fun trimSelectedClip(deltaStartMs: Long, deltaDurationMs: Long) {
        updateSelectedClip { clip ->
            val newDuration = (clip.durationMs + deltaDurationMs).coerceIn(300L, clip.sourceDurationMs.coerceAtLeast(30_000L))
            val newStart = (clip.startMs + deltaStartMs).coerceAtLeast(0L)
            val newTrimStart = (clip.sourceTrimStartMs + deltaStartMs).coerceAtLeast(0L)
            clip.copy(startMs = newStart, durationMs = newDuration, sourceTrimStartMs = newTrimStart)
        }
    }

    fun moveSelectedClip(deltaMs: Long) {
        updateSelectedClip { clip ->
            clip.copy(startMs = (clip.startMs + deltaMs).coerceAtLeast(0L))
        }
    }

    /**
     * Direct interactive clip move/trim update (supports live 60fps dragging with single undo commit,
     * cross-track snapping, grouped companion movement, and optional vertical track changes).
     */
    fun updateClipTimelineDirect(
        clipId: String,
        newStartMs: Long,
        newDurationMs: Long,
        newSourceTrimStartMs: Long,
        recordUndo: Boolean,
        targetTrackId: String? = null
    ) {
        val target = _project.value.clips.firstOrNull { it.id == clipId } ?: return
        val trackLocked = _project.value.tracks.firstOrNull { it.id == target.trackId }?.locked == true
        if (trackLocked) {
            if (recordUndo) showStatus("Track is locked. Unlock to move or trim clips.")
            return
        }

        val isTrimming = newDurationMs != target.durationMs || newSourceTrimStartMs != target.sourceTrimStartMs
        if (isTrimming) {
            mutateProject(recordUndo = recordUndo) { proj ->
                proj.copy(
                    clips = proj.clips.map { c ->
                        if (c.id == clipId) {
                            c.copy(
                                startMs = newStartMs.coerceAtLeast(0L),
                                durationMs = newDurationMs.coerceAtLeast(200L),
                                sourceTrimStartMs = newSourceTrimStartMs.coerceAtLeast(0L)
                            )
                        } else c
                    }
                )
            }
        } else {
            mutateProject(recordUndo = recordUndo) { proj ->
                MultitrackTimelineEngine.moveClip(
                    project = proj,
                    clipId = clipId,
                    desiredStartMs = newStartMs,
                    targetTrackId = targetTrackId,
                    playheadMs = _playheadMs.value,
                    zoom = _timelineZoom.value,
                    applySnap = !recordUndo,
                    applyMagnetic = false
                )
            }
        }
    }

    fun moveClipToTrack(clipId: String, targetTrackId: String, newStartMs: Long? = null) {
        val clip = _project.value.clips.firstOrNull { it.id == clipId } ?: return
        val targetTrack = _project.value.tracks.firstOrNull { it.id == targetTrackId } ?: return
        if (targetTrack.locked) {
            showStatus("Target track '${targetTrack.name}' is locked.")
            return
        }
        if (!MultitrackTimelineEngine.canTrackAcceptClip(targetTrack.type, clip)) {
            showStatus("Cannot move ${clip.trackType.lowercase()} clip onto ${targetTrack.type.lowercase()} track.")
            return
        }
        mutateProject { proj ->
            MultitrackTimelineEngine.moveClip(
                project = proj,
                clipId = clipId,
                desiredStartMs = newStartMs ?: clip.startMs,
                targetTrackId = targetTrackId,
                playheadMs = _playheadMs.value,
                zoom = _timelineZoom.value,
                applySnap = true,
                applyMagnetic = proj.magneticTimeline
            )
        }
        showStatus("Moved '${clip.title}' to ${targetTrack.name}.")
    }

    fun moveSelectedClipToAdjacentTrack(moveUp: Boolean) {
        val clip = getSelectedClip() ?: return
        val ordered = _project.value.tracks.sortedBy { it.orderIndex }
        val currentIdx = ordered.indexOfFirst { it.id == clip.trackId }
        if (currentIdx < 0) return
        val candidates = if (moveUp) {
            (currentIdx - 1 downTo 0).map { ordered[it] }
        } else {
            (currentIdx + 1..ordered.lastIndex).map { ordered[it] }
        }
        val target = candidates.firstOrNull { !it.locked && MultitrackTimelineEngine.canTrackAcceptClip(it.type, clip) }
        if (target != null) {
            moveClipToTrack(clip.id, target.id)
        } else {
            showStatus("No compatible unlocked track ${if (moveUp) "above" else "below"}.")
        }
    }

    fun setSelectedClipDuration(durationMs: Long) {
        updateSelectedClip { clip ->
            val maxDur = if (clip.isImage || clip.trackType == TrackType.TEXT.name || clip.trackType == TrackType.SUBTITLE.name || clip.trackType == TrackType.EFFECT.name) {
                120_000L
            } else {
                (clip.sourceDurationMs - clip.sourceTrimStartMs).coerceAtLeast(clip.durationMs).coerceAtLeast(300L)
            }
            clip.copy(durationMs = durationMs.coerceIn(300L, maxDur))
        }
    }

    fun setSelectedClipBlendMode(blendMode: BlendModeOption) {
        updateSelectedClip { it.copy(blendMode = blendMode.name) }
    }

    fun rotateSelectedClip90() {
        updateSelectedClip { it.copy(rotationDeg = (it.rotationDeg + 90f) % 360f) }
    }

    fun toggleFlipH() {
        updateSelectedClip { it.copy(flipH = !it.flipH) }
    }

    fun toggleFlipV() {
        updateSelectedClip { it.copy(flipV = !it.flipV) }
    }

    fun setClipSpeed(speed: Float) {
        val clamped = speed.coerceIn(0.25f, 4.0f)
        updateSelectedClip { clip ->
            val baseDur = clip.sourceDurationMs.coerceAtLeast(500L)
            val newDur = (baseDur / clamped).toLong().coerceAtLeast(300L)
            clip.copy(speed = clamped, durationMs = newDur)
        }
    }

    fun toggleClipReverse() {
        updateSelectedClip { it.copy(reversed = !it.reversed) }
    }

    fun setOrientationMode(mode: OrientationMode) {
        _orientationMode.value = mode
        showStatus("Orientation: ${mode.label}")
    }

    fun cycleOrientationMode() {
        val next = when (_orientationMode.value) {
            OrientationMode.AUTO -> OrientationMode.LANDSCAPE
            OrientationMode.LANDSCAPE -> OrientationMode.PORTRAIT
            OrientationMode.PORTRAIT -> OrientationMode.AUTO
        }
        setOrientationMode(next)
    }

    fun toggleDualViewer() {
        _dualViewerEnabled.value = !_dualViewerEnabled.value
    }

    fun selectKeyframe(keyframeId: String?) {
        _selectedKeyframeId.value = keyframeId
    }

    fun addOrUpdateKeyframeOnSelectedClip() {
        val clip = getSelectedClip() ?: run {
            showStatus("Select a clip to add a keyframe.")
            return
        }
        val relTime = (_playheadMs.value - clip.startMs).coerceIn(0L, clip.durationMs)
        val kf = Keyframe(
            timeMs = relTime,
            posX = clip.offsetX,
            posY = clip.offsetY,
            scale = clip.scale,
            scaleX = clip.scaleX,
            scaleY = clip.scaleY,
            rotationDeg = clip.rotationDeg,
            opacity = clip.opacity,
            volume = clip.audio.volume,
            speed = clip.speed,
            cropInset = clip.cropLeft,
            effectIntensity = clip.effectsStack.firstOrNull()?.intensity ?: clip.effectIntensity,
            exposureOffset = _project.value.colorGrade.exposure,
            textScale = clip.scale
        )
        updateSelectedClip { c ->
            val filtered = c.keyframes.filterNot { kotlin.math.abs(it.timeMs - relTime) < 120L }
            c.copy(keyframes = (filtered + kf).sortedBy { it.timeMs })
        }
        _selectedKeyframeId.value = kf.id
        showStatus("Keyframe set at ${"%.2f".format(relTime / 1000f)}s.")
    }

    fun updateKeyframeOnSelectedClip(keyframeId: String, transform: (Keyframe) -> Keyframe) {
        updateSelectedClip { c ->
            c.copy(keyframes = c.keyframes.map { if (it.id == keyframeId) transform(it) else it }.sortedBy { it.timeMs })
        }
    }

    fun moveKeyframeTime(keyframeId: String, newTimeMs: Long) {
        val clip = getSelectedClip() ?: return
        val clamped = newTimeMs.coerceIn(0L, clip.durationMs)
        updateKeyframeOnSelectedClip(keyframeId) { it.copy(timeMs = clamped) }
    }

    fun copySelectedKeyframe() {
        val clip = getSelectedClip() ?: return
        val kf = clip.keyframes.firstOrNull { it.id == _selectedKeyframeId.value } ?: clip.keyframes.firstOrNull() ?: return
        clipboardKeyframe = kf
        showStatus("Copied keyframe at ${"%.2f".format(kf.timeMs / 1000f)}s.")
    }

    fun pasteKeyframeAtPlayhead() {
        val clip = getSelectedClip() ?: return
        val src = clipboardKeyframe ?: run {
            showStatus("No keyframe copied yet.")
            return
        }
        val relTime = (_playheadMs.value - clip.startMs).coerceIn(0L, clip.durationMs)
        val pasted = src.copy(id = UUID.randomUUID().toString(), timeMs = relTime)
        updateSelectedClip { c ->
            val cleaned = c.keyframes.filterNot { kotlin.math.abs(it.timeMs - relTime) < 100L }
            c.copy(keyframes = (cleaned + pasted).sortedBy { it.timeMs })
        }
        _selectedKeyframeId.value = pasted.id
        showStatus("Pasted keyframe at ${"%.2f".format(relTime / 1000f)}s.")
    }

    fun setKeyframeEasing(
        keyframeId: String,
        easing: EasingType,
        bx1: Float = 0.42f,
        by1: Float = 0f,
        bx2: Float = 0.58f,
        by2: Float = 1f
    ) {
        updateKeyframeOnSelectedClip(keyframeId) {
            it.copy(easing = easing.name, bezierX1 = bx1, bezierY1 = by1, bezierX2 = bx2, bezierY2 = by2)
        }
    }

    fun removeKeyframeFromSelectedClip(keyframeId: String) {
        updateSelectedClip { c -> c.copy(keyframes = c.keyframes.filterNot { it.id == keyframeId }) }
        if (_selectedKeyframeId.value == keyframeId) _selectedKeyframeId.value = null
    }

    // ---- Text, Stickers, Effects & Transitions ----

    fun addTextClip(
        content: String = "RKEIDT TITLE",
        presetName: String = "Title",
        animation: TextAnimationPreset = TextAnimationPreset.FADE
    ) {
        val proj = _project.value
        val tTrack = proj.tracks.firstOrNull { it.type == TrackType.TEXT.name } ?: return
        val clip = TimelineClip(
            trackId = tTrack.id,
            trackType = TrackType.TEXT.name,
            title = content.take(24),
            startMs = _playheadMs.value,
            durationMs = 3500L,
            sourceDurationMs = 10_000L,
            textStyle = TextStyleData(
                content = content,
                presetName = presetName,
                animation = animation.name
            )
        )
        mutateProject { it.copy(clips = it.clips + clip) }
        _selectedClipId.value = clip.id
        _activeInspector.value = ActiveInspectorPanel.TEXT_EDITOR
        showStatus("Added text layer '$presetName'.")
    }

    fun addStickerClip(label: String, iconCode: String) {
        val proj = _project.value
        val oTrack = proj.tracks.firstOrNull { it.type == TrackType.OVERLAY.name } ?: return
        val clip = TimelineClip(
            trackId = oTrack.id,
            trackType = TrackType.OVERLAY.name,
            title = label,
            startMs = _playheadMs.value,
            durationMs = 3000L,
            sourceDurationMs = 10_000L,
            stickerIcon = iconCode
        )
        mutateProject { it.copy(clips = it.clips + clip) }
        _selectedClipId.value = clip.id
        showStatus("Added '$label' sticker overlay.")
    }

    fun addEffectLayerClip(effect: VideoEffectType) {
        val proj = _project.value
        val eTrack = proj.tracks.firstOrNull { it.type == TrackType.EFFECT.name } ?: return
        val clip = TimelineClip(
            trackId = eTrack.id,
            trackType = TrackType.EFFECT.name,
            title = effect.label,
            startMs = _playheadMs.value,
            durationMs = 3500L,
            sourceDurationMs = 10_000L,
            effectType = effect.name,
            effectIntensity = 0.65f
        )
        mutateProject { it.copy(clips = it.clips + clip) }
        _selectedClipId.value = clip.id
        showStatus("Added '${effect.label}' effect layer.")
    }

    fun applyTransitionToSelectedClip(transition: TransitionType, durationMs: Long = 600L) {
        if (_selectedClipId.value == null) {
            showStatus("Select a clip on the timeline first.")
            return
        }
        val mapped = TransitionsRegistry.resolveForClip("", transition.name)
        updateSelectedClip {
            it.copy(
                transitionIn = transition.name,
                transitionId = mapped?.id ?: "none",
                transitionDurationMs = durationMs
            )
        }
        showStatus("Applied '${transition.label}' transition.")
    }

    fun applyRegistryTransition(
        definition: TransitionDefinition,
        durationMs: Long = definition.defaultDurationMs,
        direction: TransitionDirection = definition.defaultDirection,
        intensity: Float = 1f
    ) {
        val target = getSelectedClip() ?: _project.value.clips.firstOrNull { it.trackType == TrackType.VIDEO.name }
        if (target == null) {
            showStatus("Add or select a video clip first.")
            return
        }
        _selectedClipId.value = target.id
        TransitionsRegistry.recordRecent(definition.id)
        updateSelectedClip {
            it.copy(
                transitionId = definition.id,
                transitionIn = TransitionType.FADE.name,
                transitionDurationMs = durationMs.coerceIn(150L, 2500L),
                transitionDirection = direction.name,
                transitionIntensity = intensity.coerceIn(0.2f, 1.5f)
            )
        }
        showStatus("Applied '${definition.name}' (${durationMs}ms) to '${target.title}'.")
    }

    fun previewSelectedClipTransition() {
        val clip = getSelectedClip() ?: _project.value.clips.firstOrNull { it.trackType == TrackType.VIDEO.name } ?: return
        _playheadMs.value = clip.startMs
        if (!_isPlaying.value) togglePlayback()
    }

    fun saveCustomTransitionPreset(name: String) {
        val clip = getSelectedClip() ?: return
        if (clip.transitionId == "none") {
            showStatus("Apply a transition before saving a preset.")
            return
        }
        val preset = CustomTransitionPreset(
            name = name.trim().ifBlank { "Preset ${_project.value.customTransitionPresets.size + 1}" },
            transitionId = clip.transitionId,
            durationMs = clip.transitionDurationMs,
            direction = clip.transitionDirection,
            intensity = clip.transitionIntensity
        )
        mutateProject { it.copy(customTransitionPresets = it.customTransitionPresets + preset) }
        showStatus("Saved transition preset '${preset.name}'.")
    }

    fun applyCustomTransitionPreset(preset: CustomTransitionPreset) {
        val def = TransitionsRegistry.findById(preset.transitionId) ?: return
        val dir = runCatching { TransitionDirection.valueOf(preset.direction) }.getOrDefault(TransitionDirection.LEFT)
        applyRegistryTransition(def, preset.durationMs, dir, preset.intensity)
    }

    fun installTransitionPack(packId: String) {
        val count = TransitionsRegistry.installPack(packId)
        showStatus(if (count > 0) "Installed $count transitions into library." else "Pack already installed.")
    }

    fun applyEffectToSelectedClip(effect: VideoEffectType, intensity: Float = 0.6f) {
        val def = EffectsRegistry.fromLegacyEnum(effect)
        if (def != null) {
            addEffectToSelectedClip(def)
            return
        }
        if (_selectedClipId.value == null) {
            addEffectLayerClip(effect)
            return
        }
        updateSelectedClip { it.copy(effectType = effect.name, effectIntensity = intensity) }
        showStatus("Applied '${effect.label}' effect.")
    }

    fun addEffectToSelectedClip(definition: EffectDefinition) {
        EffectsRegistry.recordRecent(definition.id)
        val instance = EffectsRegistry.createInstance(definition)
        val target = getSelectedClip() ?: _project.value.clips.firstOrNull { it.trackType == TrackType.VIDEO.name }
        if (target == null) {
            val proj = _project.value
            val eTrack = proj.tracks.firstOrNull { it.type == TrackType.EFFECT.name } ?: return
            val fxClip = TimelineClip(
                trackId = eTrack.id,
                trackType = TrackType.EFFECT.name,
                title = definition.name,
                startMs = _playheadMs.value,
                durationMs = 3500L,
                sourceDurationMs = 10_000L,
                effectsStack = listOf(instance)
            )
            mutateProject { it.copy(clips = it.clips + fxClip) }
            _selectedClipId.value = fxClip.id
            showStatus("Added '${definition.name}' to Effects track.")
            return
        }
        _selectedClipId.value = target.id
        updateSelectedClip { clip ->
            clip.copy(effectsStack = clip.effectsStack + instance)
        }
        refreshScopes()
        showStatus("Stacked '${definition.name}' on '${target.title}'.")
    }

    fun updateEffectInStack(instanceId: String, transform: (AppliedEffectInstance) -> AppliedEffectInstance) {
        updateSelectedClip { clip ->
            clip.copy(effectsStack = clip.effectsStack.map { if (it.id == instanceId) transform(it) else it })
        }
        refreshScopes()
    }

    fun toggleEffectInStack(instanceId: String) {
        updateEffectInStack(instanceId) { it.copy(enabled = !it.enabled) }
    }

    fun resetEffectInStack(instanceId: String) {
        updateEffectInStack(instanceId) { fx ->
            val def = EffectsRegistry.findById(fx.effectId)
            fx.copy(intensity = def?.defaultIntensity ?: 0.65f, param1 = 0.5f, param2 = 0.5f, param3 = 0.5f)
        }
    }

    fun removeEffectFromStack(instanceId: String) {
        updateSelectedClip { clip ->
            clip.copy(effectsStack = clip.effectsStack.filterNot { it.id == instanceId })
        }
        refreshScopes()
    }

    fun addEffectKeyframe(instanceId: String) {
        val clip = getSelectedClip() ?: return
        val rel = (_playheadMs.value - clip.startMs).coerceIn(0L, clip.durationMs)
        updateEffectInStack(instanceId) { fx ->
            val kf = Keyframe(timeMs = rel, effectIntensity = fx.intensity)
            val cleaned = fx.keyframes.filterNot { kotlin.math.abs(it.timeMs - rel) < 120L }
            fx.copy(keyframes = (cleaned + kf).sortedBy { it.timeMs })
        }
        showStatus("Keyframed effect intensity at ${"%.2f".format(rel / 1000f)}s.")
    }

    fun installEffectPack(packId: String) {
        val count = EffectsRegistry.installPack(packId)
        showStatus(if (count > 0) "Installed $count effects into Effects Library." else "Pack already installed.")
    }

    fun importCustomEffectAsset(jsonText: String) {
        val def = EffectsRegistry.importCustomEffectJson(jsonText)
        showStatus(if (def != null) "Imported custom effect '${def.name}'." else "Invalid effect asset JSON.")
    }

    // ---- Multitrack Management ----

    fun addTrack(type: TrackType, customName: String? = null) {
        var createdName = ""
        mutateProject { proj ->
            val (updated, created) = MultitrackTimelineEngine.addTrack(proj, type, customName)
            createdName = created.name
            updated
        }
        if (createdName.isNotBlank()) showStatus("Added track '$createdName'.")
    }

    fun deleteTrack(trackId: String) {
        if (_project.value.tracks.size <= 1) {
            showStatus("At least one track must remain on the timeline.")
            return
        }
        val trackName = _project.value.tracks.firstOrNull { it.id == trackId }?.name ?: "Track"
        mutateProject { proj -> MultitrackTimelineEngine.deleteTrack(proj, trackId) }
        if (_project.value.clips.none { it.id == _selectedClipId.value }) {
            _selectedClipId.value = null
        }
        showStatus("Deleted track '$trackName'.")
    }

    fun duplicateTrack(trackId: String) {
        var clonedName = ""
        mutateProject { proj ->
            val (updated, cloned) = MultitrackTimelineEngine.duplicateTrack(proj, trackId)
            clonedName = cloned?.name.orEmpty()
            updated
        }
        if (clonedName.isNotBlank()) showStatus("Duplicated track as '$clonedName'.")
    }

    fun toggleTrackVisible(trackId: String) {
        mutateProject { proj ->
            proj.copy(tracks = proj.tracks.map { if (it.id == trackId) it.copy(visible = !it.visible) else it })
        }
    }

    fun toggleTrackLocked(trackId: String) {
        mutateProject { proj ->
            proj.copy(tracks = proj.tracks.map { if (it.id == trackId) it.copy(locked = !it.locked) else it })
        }
    }

    fun toggleTrackMuted(trackId: String) {
        mutateProject { proj ->
            proj.copy(tracks = proj.tracks.map { if (it.id == trackId) it.copy(muted = !it.muted) else it })
        }
    }

    fun renameTrack(trackId: String, newName: String) {
        val clean = newName.trim().ifBlank { return }
        mutateProject { proj -> MultitrackTimelineEngine.renameTrack(proj, trackId, clean) }
        showStatus("Renamed track to '${clean.take(28)}'.")
    }

    fun reorderTrack(trackId: String, moveUp: Boolean) {
        mutateProject { proj ->
            val list = proj.tracks.sortedBy { it.orderIndex }
            val idx = list.indexOfFirst { it.id == trackId }
            val targetIdx = if (moveUp) idx - 1 else idx + 1
            if (idx >= 0 && targetIdx in list.indices) {
                MultitrackTimelineEngine.reorderTrackToIndex(proj, trackId, targetIdx)
            } else proj
        }
    }

    fun reorderTrackToIndex(trackId: String, targetIndex: Int) {
        mutateProject { proj -> MultitrackTimelineEngine.reorderTrackToIndex(proj, trackId, targetIndex) }
    }

    fun setTrackHeight(trackId: String, heightDp: Float) {
        mutateProject(recordUndo = false) { proj ->
            MultitrackTimelineEngine.setTrackHeight(proj, trackId, heightDp)
        }
    }

    fun adjustAllTrackHeights(deltaDp: Float) {
        mutateProject(recordUndo = false) { proj ->
            MultitrackTimelineEngine.adjustAllTrackHeights(proj, deltaDp)
        }
    }

    fun addSubtitleClip(text: String = "Subtitle Caption", durationMs: Long = 3500L) {
        val subTrack = _project.value.tracks.firstOrNull { it.type == TrackType.SUBTITLE.name } ?: run {
            addTrack(TrackType.SUBTITLE)
            _project.value.tracks.firstOrNull { it.type == TrackType.SUBTITLE.name }
        } ?: return
        val clip = TimelineClip(
            trackId = subTrack.id,
            trackType = TrackType.SUBTITLE.name,
            title = text.take(22),
            startMs = _playheadMs.value,
            durationMs = durationMs.coerceAtLeast(500L),
            sourceDurationMs = durationMs.coerceAtLeast(500L),
            offsetY = 0.36f,
            textStyle = TextStyleData(
                content = text,
                presetName = "Subtitle",
                fontSizeSp = 20f,
                backgroundArgb = 0xAA0A0A0CL,
                animation = TextAnimationPreset.FADE.name
            )
        )
        mutateProject { it.copy(clips = it.clips + clip) }
        _selectedClipId.value = clip.id
        showStatus("Added subtitle on ${subTrack.name}.")
    }

    // ---- Fusion Node Workspace ----

    fun selectFusionNode(nodeId: String?) {
        _selectedNodeId.value = nodeId
        val node = _project.value.fusionGraph.nodes.firstOrNull { it.id == nodeId } ?: return
        val fType = runCatching { FusionNodeType.valueOf(node.type) }.getOrDefault(FusionNodeType.COLOR_CORRECTOR)
        viewerInteractionManager.syncForFusionNode(node.id, node.label, fType)
        autoEnableStateForViewerMode(viewerInteractionManager.state.value.activeMode)
    }

    fun addFusionNode(type: FusionNodeType) {
        val newNode = FusionNode(
            type = type.name,
            label = type.label,
            x = 180f + (_project.value.fusionGraph.nodes.size * 28f) % 240f,
            y = 110f + (_project.value.fusionGraph.nodes.size * 34f) % 160f,
            param1 = if (type == FusionNodeType.MERGE || type == FusionNodeType.COMPOSITE) 1f else 0.55f
        )
        mutateProject { proj ->
            val graph = proj.fusionGraph
            val mediaOut = graph.nodes.firstOrNull { it.type == FusionNodeType.MEDIA_OUT.name }
            val lastIncoming = mediaOut?.let { out -> graph.connections.lastOrNull { it.toNodeId == out.id } }
            val updatedConns = if (mediaOut != null && lastIncoming != null && type != FusionNodeType.MEDIA_IN && type != FusionNodeType.MEDIA_OUT) {
                graph.connections.filterNot { it.id == lastIncoming.id } + listOf(
                    FusionConnection(fromNodeId = lastIncoming.fromNodeId, toNodeId = newNode.id),
                    FusionConnection(fromNodeId = newNode.id, toNodeId = mediaOut.id)
                )
            } else {
                graph.connections
            }
            proj.copy(fusionGraph = graph.copy(nodes = graph.nodes + newNode, connections = updatedConns))
        }
        _selectedNodeId.value = newNode.id
        viewerInteractionManager.syncForFusionNode(newNode.id, newNode.label, type)
        autoEnableStateForViewerMode(viewerInteractionManager.state.value.activeMode)
        showStatus("Inserted Fusion '${type.label}' node — Viewer set to ${viewerInteractionManager.state.value.activeMode.label}.")
    }

    fun moveFusionNode(nodeId: String, dx: Float, dy: Float) {
        mutateProject(recordUndo = false) { proj ->
            val graph = proj.fusionGraph
            proj.copy(
                fusionGraph = graph.copy(
                    nodes = graph.nodes.map {
                        if (it.id == nodeId) it.copy(
                            x = (it.x + dx).coerceIn(10f, 1200f),
                            y = (it.y + dy).coerceIn(10f, 700f)
                        ) else it
                    }
                )
            )
        }
    }

    fun updateFusionNode(nodeId: String, transform: (FusionNode) -> FusionNode) {
        mutateProject { proj ->
            val graph = proj.fusionGraph
            proj.copy(fusionGraph = graph.copy(nodes = graph.nodes.map { if (it.id == nodeId) transform(it) else it }))
        }
    }

    fun duplicateSelectedFusionNode() {
        val node = _project.value.fusionGraph.nodes.firstOrNull { it.id == _selectedNodeId.value } ?: return
        if (node.type == FusionNodeType.MEDIA_IN.name || node.type == FusionNodeType.MEDIA_OUT.name) {
            showStatus("Media In / Media Out I/O nodes cannot be duplicated.")
            return
        }
        val copy = node.copy(id = UUID.randomUUID().toString(), label = "${node.label} 2", x = node.x + 50f, y = node.y + 60f)
        mutateProject { proj ->
            proj.copy(fusionGraph = proj.fusionGraph.copy(nodes = proj.fusionGraph.nodes + copy))
        }
        _selectedNodeId.value = copy.id
    }

    fun deleteSelectedFusionNode() {
        val node = _project.value.fusionGraph.nodes.firstOrNull { it.id == _selectedNodeId.value } ?: return
        if (node.type == FusionNodeType.MEDIA_IN.name || node.type == FusionNodeType.MEDIA_OUT.name) {
            showStatus("Core Media In / Media Out nodes are required.")
            return
        }
        mutateProject { proj ->
            val g = proj.fusionGraph
            val incoming = g.connections.firstOrNull { it.toNodeId == node.id }
            val outgoing = g.connections.firstOrNull { it.fromNodeId == node.id }
            val filtered = g.connections.filterNot { it.fromNodeId == node.id || it.toNodeId == node.id }
            val bridged = if (incoming != null && outgoing != null) {
                filtered + FusionConnection(fromNodeId = incoming.fromNodeId, toNodeId = outgoing.toNodeId)
            } else filtered
            proj.copy(fusionGraph = g.copy(nodes = g.nodes.filterNot { it.id == node.id }, connections = bridged))
        }
        _selectedNodeId.value = _project.value.fusionGraph.nodes.firstOrNull()?.id
    }

    fun connectFusionNodes(fromId: String, toId: String, toSlot: String = "Input") {
        if (fromId == toId) return
        mutateProject { proj ->
            val g = proj.fusionGraph
            val exists = g.connections.any { it.fromNodeId == fromId && it.toNodeId == toId && it.toInputSlot == toSlot }
            if (exists) proj else proj.copy(
                fusionGraph = g.copy(
                    connections = g.connections + FusionConnection(
                        fromNodeId = fromId,
                        toNodeId = toId,
                        toInputSlot = toSlot
                    )
                )
            )
        }
        showStatus("Connected Fusion wire ($toSlot).")
    }

    fun disconnectFusionConnection(connectionId: String) {
        mutateProject { proj ->
            val g = proj.fusionGraph
            proj.copy(fusionGraph = g.copy(connections = g.connections.filterNot { it.id == connectionId }))
        }
        showStatus("Disconnected Fusion wire.")
    }

    fun disconnectAllFromFusionNode(nodeId: String) {
        mutateProject { proj ->
            val g = proj.fusionGraph
            proj.copy(fusionGraph = g.copy(connections = g.connections.filterNot { it.fromNodeId == nodeId || it.toNodeId == nodeId }))
        }
        showStatus("Disconnected node wires.")
    }

    fun assignFusionViewer(nodeId: String, viewerChannel: Int) {
        mutateProject(recordUndo = false) { proj ->
            val g = proj.fusionGraph
            proj.copy(
                fusionGraph = g.copy(
                    nodes = g.nodes.map { n ->
                        when {
                            n.id == nodeId -> n.copy(viewerChannel = if (n.viewerChannel == viewerChannel) 0 else viewerChannel)
                            n.viewerChannel == viewerChannel -> n.copy(viewerChannel = 0)
                            else -> n
                        }
                    }
                )
            )
        }
        if (viewerChannel in 1..2) _dualViewerEnabled.value = true
        showStatus("Assigned node to Viewer $viewerChannel.")
    }

    fun resetFusionNodeParams(nodeId: String) {
        updateFusionNode(nodeId) { node ->
            node.copy(param1 = 0.5f, param2 = 0f, param3 = 0f, param4 = 0f, param5 = 0f, invertMask = false)
        }
        showStatus("Reset node parameters.")
    }

    fun addFusionNodeKeyframe(nodeId: String) {
        val t = _playheadMs.value
        updateFusionNode(nodeId) { node ->
            val kf = Keyframe(
                timeMs = t,
                posX = node.param3 * 120f,
                posY = node.param4 * 120f,
                scale = (0.5f + node.param1).coerceIn(0.2f, 3f),
                rotationDeg = node.param2 * 180f,
                opacity = node.param1.coerceIn(0.1f, 1f)
            )
            val cleaned = node.keyframes.filterNot { kotlin.math.abs(it.timeMs - t) < 120L }
            node.copy(keyframes = (cleaned + kf).sortedBy { it.timeMs })
        }
        showStatus("Added Fusion keyframe at ${"%.2f".format(t / 1000f)}s.")
    }

    // ---- Color Page Grading, Nodes, Presets, Eyedropper & Scopes ----

    private fun resolveStoredColorGrade(proj: ProjectData = _project.value): ColorGradeState {
        if (_gradeSelectedClip.value) {
            val clip = proj.clips.firstOrNull { it.id == _selectedClipId.value }
            if (clip != null) return clip.clipColorGrade ?: proj.colorGrade
        }
        return proj.colorGrade
    }

    fun resolveActiveColorGrade(proj: ProjectData = _project.value): ColorGradeState {
        return _liveColorGrade.value ?: resolveStoredColorGrade(proj)
    }

    fun togglePerfOverlay() {
        _showPerfOverlay.value = !_showPerfOverlay.value
    }

    fun beginInteractiveGrade() {
        _isActivelyGrading.value = true
    }

    /**
     * Ultra-low-latency interactive color scrubbing path used during wheel/curve/slider drags.
     * Updates ONLY [_liveColorGrade] so the OpenGL ES GPU shader redraws on the very next vsync
     * without cloning [ProjectData], pushing undo frames, or serializing JSON to disk.
     */
    fun scrubActiveColorGrade(transform: (ColorGradeState) -> ColorGradeState) {
        val current = _liveColorGrade.value ?: resolveStoredColorGrade(_project.value)
        val next = transform(current)
        if (next == current && _isActivelyGrading.value) return
        _isActivelyGrading.value = true
        _liveColorGrade.value = next
        refreshScopes(interactive = true)
        interactiveSettleJob?.cancel()
        interactiveSettleJob = viewModelScope.launch {
            delay(180L)
            commitInteractiveGrade()
        }
    }

    /**
     * Commits the staged interactive color grade into [ProjectData] once on gesture release
     * (single undo entry, single debounced disk save, full-resolution preview restoration).
     */
    fun commitInteractiveGrade() {
        interactiveSettleJob?.cancel()
        interactiveSettleJob = null
        val staged = _liveColorGrade.value
        _isActivelyGrading.value = false
        _liveColorGrade.value = null
        if (staged != null) {
            val stored = resolveStoredColorGrade(_project.value)
            if (staged != stored) {
                mutateProject { proj ->
                    val clipId = _selectedClipId.value
                    if (_gradeSelectedClip.value && clipId != null && proj.clips.any { it.id == clipId }) {
                        proj.copy(
                            clips = proj.clips.map { c ->
                                if (c.id == clipId) c.copy(clipColorGrade = staged) else c
                            }
                        )
                    } else {
                        proj.copy(colorGrade = staged)
                    }
                }
            }
            refreshScopes(interactive = false)
        }
    }

    fun toggleGradeTarget() {
        commitInteractiveGrade()
        val hasClip = _project.value.clips.any { it.id == _selectedClipId.value }
        if (!hasClip && !_gradeSelectedClip.value) {
            showStatus("Select a clip on the timeline to grade individually.")
            return
        }
        _gradeSelectedClip.value = !_gradeSelectedClip.value
        refreshScopes()
        val clipTitle = _project.value.clips.firstOrNull { it.id == _selectedClipId.value }?.title
        showStatus(
            if (_gradeSelectedClip.value && clipTitle != null) "Grading selected clip: $clipTitle"
            else "Grading Master Timeline."
        )
    }

    fun toggleEyedropperMode() {
        _eyedropperActive.value = !_eyedropperActive.value
        if (_eyedropperActive.value) {
            showStatus("Eyedropper active — tap anywhere on the video preview to sample color.")
        }
    }

    fun sampleEyedropperAt(u: Float, v: Float) {
        if (!_eyedropperActive.value) return
        viewModelScope.launch {
            val proj = _project.value
            val playhead = _playheadMs.value
            val activeClip = proj.clips.firstOrNull {
                it.trackType == TrackType.VIDEO.name && playhead in it.startMs..it.endMs
            } ?: proj.clips.firstOrNull { it.trackType == TrackType.VIDEO.name }

            val sampled = withContext(Dispatchers.IO) {
                if (activeClip != null) {
                    val rel = (playhead - activeClip.startMs).coerceIn(0L, activeClip.durationMs)
                    val timeBucket = if (activeClip.isImage) 0L else (activeClip.sourceTrimStartMs + rel) / 180L
                    val cached = DecodedFrameCache.getScopeThumb(activeClip.mediaPath, timeBucket)
                    if (cached != null && !cached.isRecycled) {
                        com.example.media.ColorProcessingEngine.samplePixelHsl(cached, u, v)
                    } else {
                        val frame = mediaImportEngine.extractFrameBitmap(
                            activeClip.mediaPath,
                            activeClip.sourceTrimStartMs + rel,
                            activeClip.isImage
                        )
                        if (frame != null) {
                            val px = com.example.media.ColorProcessingEngine.samplePixelHsl(frame, u, v)
                            frame.recycle()
                            px
                        } else null
                    }
                } else null
            } ?: run {
                val r = (0.12f + 0.78f * u).coerceIn(0f, 1f)
                val g = (0.18f + 0.64f * kotlin.math.sin(u * Math.PI).toFloat()).coerceIn(0f, 1f)
                val b = (0.85f - 0.70f * u).coerceIn(0f, 1f)
                val hsl = com.example.media.ColorProcessingEngine.rgbToHsl(r, g, b)
                com.example.media.SampledPixelColor(r, g, b, hsl[0], hsl[1], hsl[2])
            }

            _lastPickedColor.value = sampled
            _eyedropperActive.value = false

            updateActiveColorGrade { grade ->
                val q = grade.qualifier
                val mode = runCatching { QualifierSelectionMode.valueOf(q.selectionMode) }
                    .getOrDefault(QualifierSelectionMode.REPLACE)
                val nextQ = when (mode) {
                    QualifierSelectionMode.REPLACE -> q.copy(
                        enabled = true,
                        hueCenter = sampled.hueDeg,
                        hueWidth = 34f,
                        satMin = (sampled.saturation - 0.25f).coerceIn(0f, 0.85f),
                        satMax = (sampled.saturation + 0.25f).coerceIn(0.15f, 1f),
                        lumMin = (sampled.luminance - 0.22f).coerceIn(0f, 0.85f),
                        lumMax = (sampled.luminance + 0.22f).coerceIn(0.15f, 1f)
                    )
                    QualifierSelectionMode.ADD -> q.copy(
                        enabled = true,
                        extraRanges = q.extraRanges + QualifierSelectionRange(
                            hueCenter = sampled.hueDeg,
                            hueWidth = 28f,
                            satMin = (sampled.saturation - 0.22f).coerceIn(0f, 0.85f),
                            satMax = (sampled.saturation + 0.22f).coerceIn(0.15f, 1f),
                            lumMin = (sampled.luminance - 0.20f).coerceIn(0f, 0.85f),
                            lumMax = (sampled.luminance + 0.20f).coerceIn(0.15f, 1f),
                            subtract = false
                        )
                    )
                    QualifierSelectionMode.SUBTRACT -> q.copy(
                        enabled = true,
                        extraRanges = q.extraRanges + QualifierSelectionRange(
                            hueCenter = sampled.hueDeg,
                            hueWidth = 26f,
                            satMin = (sampled.saturation - 0.22f).coerceIn(0f, 0.85f),
                            satMax = (sampled.saturation + 0.22f).coerceIn(0.15f, 1f),
                            lumMin = (sampled.luminance - 0.20f).coerceIn(0f, 0.85f),
                            lumMax = (sampled.luminance + 0.20f).coerceIn(0.15f, 1f),
                            subtract = true
                        )
                    )
                }
                grade.copy(
                    qualifier = nextQ,
                    qualifierEnabled = nextQ.enabled,
                    qualifierHueCenter = nextQ.hueCenter,
                    qualifierHueWidth = nextQ.hueWidth,
                    qualifierSatMin = nextQ.satMin,
                    qualifierLumMin = nextQ.lumMin
                )
            }
            showStatus("Sampled Hue ${sampled.hueDeg.toInt()}°, Sat ${(sampled.saturation * 100).toInt()}%, Lum ${(sampled.luminance * 100).toInt()}%.")
        }
    }

    fun updateActiveColorGrade(transform: (ColorGradeState) -> ColorGradeState) {
        interactiveSettleJob?.cancel()
        interactiveSettleJob = null
        val stagedBase = _liveColorGrade.value
        _liveColorGrade.value = null
        _isActivelyGrading.value = false
        mutateProject { proj ->
            val clipId = _selectedClipId.value
            if (_gradeSelectedClip.value && clipId != null && proj.clips.any { it.id == clipId }) {
                proj.copy(
                    clips = proj.clips.map { c ->
                        if (c.id == clipId) {
                            val base = stagedBase ?: c.clipColorGrade ?: proj.colorGrade
                            c.copy(clipColorGrade = transform(base))
                        } else c
                    }
                )
            } else {
                val base = stagedBase ?: proj.colorGrade
                proj.copy(colorGrade = transform(base))
            }
        }
        refreshScopes()
    }

    fun updateColorGrade(transform: (ColorGradeState) -> ColorGradeState) {
        updateActiveColorGrade(transform)
    }

    fun resetColorGrade() {
        updateActiveColorGrade { ColorGradeState() }
        showStatus("Color grading reset to Neutral.")
    }

    fun toggleColorBypass() {
        updateActiveColorGrade { it.copy(bypassAll = !it.bypassAll) }
    }

    fun toggleBeforeAfter() {
        val next = if (_colorCompareMode.value == ColorCompareMode.BEFORE_AFTER) ColorCompareMode.OFF else ColorCompareMode.BEFORE_AFTER
        setColorCompareMode(next)
    }

    fun setColorCompareMode(mode: ColorCompareMode) {
        _colorCompareMode.value = mode
        _compareBeforeAfter.value = (mode == ColorCompareMode.BEFORE_AFTER)
    }

    fun setSplitScreenPosition(pos: Float) {
        _splitScreenPosition.value = pos.coerceIn(0.08f, 0.92f)
    }

    fun saveCurrentColorGrade(name: String) {
        val preset = SavedColorGradePreset(
            name = name.trim().ifBlank { "Grade ${_project.value.savedColorGrades.size + 1}" },
            grade = resolveActiveColorGrade()
        )
        mutateProject { it.copy(savedColorGrades = it.savedColorGrades + preset) }
        showStatus("Saved custom grade '${preset.name}'.")
    }

    fun applySavedColorGrade(preset: SavedColorGradePreset) {
        updateActiveColorGrade { preset.grade }
        showStatus("Applied grade '${preset.name}'.")
    }

    fun copyCurrentColorGrade() {
        clipboardColorGrade = resolveActiveColorGrade()
        showStatus("Copied current color grade.")
    }

    fun pasteColorGrade() {
        val copied = clipboardColorGrade ?: run {
            showStatus("No color grade copied yet.")
            return
        }
        updateActiveColorGrade { copied }
        showStatus("Pasted color grade.")
    }

    fun applyCurrentGradeToAllClips() {
        val currentGrade = resolveActiveColorGrade()
        mutateProject { proj ->
            proj.copy(
                colorGrade = currentGrade,
                clips = proj.clips.map { c ->
                    if (c.trackType == TrackType.VIDEO.name) c.copy(clipColorGrade = currentGrade) else c
                }
            )
        }
        refreshScopes()
        showStatus("Applied grade to all video clips.")
    }

    fun selectActiveColorNode(nodeId: String) {
        updateActiveColorGrade { it.copy(activeNodeId = nodeId) }
        val node = resolveActiveColorGrade().colorNodes.firstOrNull { it.id == nodeId } ?: return
        val cType = runCatching { ColorNodeType.valueOf(node.nodeType) }.getOrDefault(ColorNodeType.SERIAL)
        viewerInteractionManager.syncForColorNode(node.id, node.label, cType)
        autoEnableStateForColorNode(cType)
    }

    fun addColorCorrectionNode(parallel: Boolean = false) {
        addColorNodeOfType(if (parallel) ColorNodeType.PARALLEL else ColorNodeType.SERIAL)
    }

    fun addColorNodeOfType(nodeType: ColorNodeType) {
        var addedNode: ColorCorrectionNode? = null
        updateActiveColorGrade { g ->
            val idx = g.colorNodes.size + 1
            val prevId = g.activeNodeId.takeIf { id -> g.colorNodes.any { it.id == id } }
                ?: g.colorNodes.lastOrNull()?.id
            val node = ColorCorrectionNode(
                label = "%02d %s".format(idx, nodeType.label),
                nodeType = nodeType.name,
                parallel = nodeType == ColorNodeType.PARALLEL,
                posX = 24f + (idx - 1) * 160f,
                posY = if (nodeType == ColorNodeType.PARALLEL) 160f else 80f
            )
            addedNode = node
            val newConns = if (prevId != null) {
                g.colorNodeConnections + ColorNodeConnection(fromNodeId = prevId, toNodeId = node.id)
            } else g.colorNodeConnections
            g.copy(
                colorNodes = g.colorNodes + node,
                colorNodeConnections = newConns,
                activeNodeId = node.id
            )
        }
        addedNode?.let {
            viewerInteractionManager.syncForColorNode(it.id, it.label, nodeType)
            autoEnableStateForColorNode(nodeType)
        }
        showStatus("Added ${nodeType.label} node — Viewer switched to ${viewerInteractionManager.state.value.activeMode.label}.")
    }

    fun duplicateColorNode(nodeId: String) {
        updateActiveColorGrade { g ->
            val src = g.colorNodes.firstOrNull { it.id == nodeId } ?: return@updateActiveColorGrade g
            val dup = src.copy(
                id = java.util.UUID.randomUUID().toString(),
                label = "${src.label} Copy",
                posX = src.posX + 40f,
                posY = src.posY + 40f
            )
            g.copy(
                colorNodes = g.colorNodes + dup,
                colorNodeConnections = g.colorNodeConnections + ColorNodeConnection(fromNodeId = src.id, toNodeId = dup.id),
                activeNodeId = dup.id
            )
        }
        showStatus("Duplicated color node.")
    }

    fun connectColorNodes(fromNodeId: String, toNodeId: String) {
        if (fromNodeId == toNodeId) return
        updateActiveColorGrade { g ->
            val exists = g.colorNodeConnections.any { it.fromNodeId == fromNodeId && it.toNodeId == toNodeId }
            if (exists) g
            else g.copy(colorNodeConnections = g.colorNodeConnections + ColorNodeConnection(fromNodeId = fromNodeId, toNodeId = toNodeId))
        }
        showStatus("Connected color nodes.")
    }

    fun disconnectColorNode(nodeId: String) {
        updateActiveColorGrade { g ->
            g.copy(colorNodeConnections = g.colorNodeConnections.filterNot { it.fromNodeId == nodeId || it.toNodeId == nodeId })
        }
        showStatus("Disconnected node links.")
    }

    fun updateColorCorrectionNode(nodeId: String, transform: (ColorCorrectionNode) -> ColorCorrectionNode) {
        updateActiveColorGrade { g ->
            g.copy(colorNodes = g.colorNodes.map { if (it.id == nodeId) transform(it) else it })
        }
    }

    fun scrubColorCorrectionNode(nodeId: String, transform: (ColorCorrectionNode) -> ColorCorrectionNode) {
        scrubActiveColorGrade { g ->
            g.copy(colorNodes = g.colorNodes.map { if (it.id == nodeId) transform(it) else it })
        }
    }

    fun deleteColorCorrectionNode(nodeId: String) {
        updateActiveColorGrade { g ->
            if (g.colorNodes.size <= 1) g
            else {
                val remaining = g.colorNodes.filterNot { it.id == nodeId }
                g.copy(
                    colorNodes = remaining,
                    colorNodeConnections = g.colorNodeConnections.filterNot { it.fromNodeId == nodeId || it.toNodeId == nodeId },
                    activeNodeId = if (g.activeNodeId == nodeId) remaining.first().id else g.activeNodeId
                )
            }
        }
    }

    fun addColorNodeRelative(nodeType: ColorNodeType, targetNodeId: String, insertBefore: Boolean) {
        var createdNode: ColorCorrectionNode? = null
        updateActiveColorGrade { g ->
            val idx = g.colorNodes.indexOfFirst { it.id == targetNodeId }
            if (idx < 0) return@updateActiveColorGrade g
            val target = g.colorNodes[idx]
            val newNode = ColorCorrectionNode(
                label = "%02d %s".format(g.colorNodes.size + 1, nodeType.label),
                nodeType = nodeType.name,
                parallel = nodeType == ColorNodeType.PARALLEL || nodeType == ColorNodeType.PARALLEL_MIXER,
                posX = if (insertBefore) (target.posX - 135f).coerceAtLeast(10f) else target.posX + 145f,
                posY = if (nodeType == ColorNodeType.PARALLEL || nodeType == ColorNodeType.PARALLEL_MIXER) target.posY + 70f else target.posY
            )
            createdNode = newNode
            val mutableNodes = g.colorNodes.toMutableList()
            val insertIndex = if (insertBefore) idx else idx + 1
            mutableNodes.add(insertIndex, newNode)
            val newConn = if (insertBefore) {
                ColorNodeConnection(fromNodeId = newNode.id, toNodeId = target.id)
            } else {
                ColorNodeConnection(fromNodeId = target.id, toNodeId = newNode.id)
            }
            g.copy(
                colorNodes = mutableNodes,
                colorNodeConnections = g.colorNodeConnections + newConn,
                activeNodeId = newNode.id
            )
        }
        createdNode?.let {
            viewerInteractionManager.syncForColorNode(it.id, it.label, nodeType)
            autoEnableStateForColorNode(nodeType)
        }
        showStatus("Inserted ${nodeType.label} ${if (insertBefore) "before" else "after"} node.")
    }

    fun moveColorNodePosition(nodeId: String, posX: Float, posY: Float) {
        scrubActiveColorGrade { g ->
            g.copy(colorNodes = g.colorNodes.map { if (it.id == nodeId) it.copy(posX = posX, posY = posY) else it })
        }
    }

    fun renameColorNode(nodeId: String, newLabel: String) {
        updateColorCorrectionNode(nodeId) { it.copy(label = newLabel.take(28)) }
        showStatus("Renamed node to '$newLabel'.")
    }

    fun batchBypassColorNodes(nodeIds: Set<String>) {
        if (nodeIds.isEmpty()) return
        updateActiveColorGrade { g ->
            val anyEnabled = g.colorNodes.any { it.id in nodeIds && it.enabled }
            g.copy(colorNodes = g.colorNodes.map { if (it.id in nodeIds) it.copy(enabled = !anyEnabled) else it })
        }
        showStatus("Toggled bypass on ${nodeIds.size} node(s).")
    }

    fun batchDeleteColorNodes(nodeIds: Set<String>) {
        if (nodeIds.isEmpty()) return
        updateActiveColorGrade { g ->
            val remaining = g.colorNodes.filterNot { it.id in nodeIds }.ifEmpty { listOf(g.colorNodes.first()) }
            val remIds = remaining.map { it.id }.toSet()
            g.copy(
                colorNodes = remaining,
                colorNodeConnections = g.colorNodeConnections.filter { it.fromNodeId in remIds && it.toNodeId in remIds },
                activeNodeId = if (g.activeNodeId in remIds) g.activeNodeId else remaining.first().id
            )
        }
        showStatus("Removed selected color node(s).")
    }

    // =========================================================================
    // INTERACTIVE VIEWER ENGINE ACTIONS (Transform, Crop, Qualifier, Delta Keyer,
    // Magic Mask Segmentation, Power Window Handles, Motion Tracker, Node FX)
    // =========================================================================

    fun activateViewerToolMode(mode: ViewerToolMode) {
        viewerInteractionManager.setMode(mode, label = mode.label)
        autoEnableStateForViewerMode(mode)
        showStatus("Viewer Tool: ${mode.label}")
    }

    private fun autoEnableStateForColorNode(type: ColorNodeType) {
        when (type) {
            ColorNodeType.QUALIFIER -> updateActiveColorGrade { g ->
                if (g.qualifier.enabled) g else g.copy(qualifier = g.qualifier.copy(enabled = true), qualifierEnabled = true)
            }
            ColorNodeType.MAGIC_MASK -> updateActiveColorGrade { g ->
                if (g.magicMask.enabled) g else g.copy(magicMask = g.magicMask.copy(enabled = true, showOverlay = true))
            }
            ColorNodeType.DELTA_KEYER -> updateActiveColorGrade { g ->
                if (g.deltaKeyer.enabled) g else g.copy(deltaKeyer = g.deltaKeyer.copy(enabled = true))
            }
            ColorNodeType.CIRCLE_MASK -> updateActiveColorGrade { g ->
                g.copy(powerWindow = g.powerWindow.copy(type = PowerWindowType.CIRCLE.name), powerWindowType = PowerWindowType.CIRCLE.name)
            }
            ColorNodeType.RECTANGLE_MASK -> updateActiveColorGrade { g ->
                g.copy(powerWindow = g.powerWindow.copy(type = PowerWindowType.RECTANGLE.name), powerWindowType = PowerWindowType.RECTANGLE.name)
            }
            ColorNodeType.POLYGON_MASK -> updateActiveColorGrade { g ->
                g.copy(powerWindow = g.powerWindow.copy(type = PowerWindowType.POLYGON.name), powerWindowType = PowerWindowType.POLYGON.name)
            }
            ColorNodeType.GRADIENT_MASK -> updateActiveColorGrade { g ->
                g.copy(powerWindow = g.powerWindow.copy(type = PowerWindowType.LINEAR.name), powerWindowType = PowerWindowType.LINEAR.name)
            }
            ColorNodeType.TRACKER -> updateActiveColorGrade { g ->
                if (g.tracker.enabled) g else g.copy(tracker = g.tracker.copy(enabled = true))
            }
            else -> Unit
        }
    }

    private fun autoEnableStateForViewerMode(mode: ViewerToolMode) {
        when (mode) {
            ViewerToolMode.QUALIFIER -> {
                _eyedropperActive.value = true
                updateActiveColorGrade { g ->
                    if (g.qualifier.enabled) g else g.copy(qualifier = g.qualifier.copy(enabled = true), qualifierEnabled = true)
                }
            }
            ViewerToolMode.DELTA_KEYER -> updateActiveColorGrade { g ->
                if (g.deltaKeyer.enabled) g else g.copy(deltaKeyer = g.deltaKeyer.copy(enabled = true))
            }
            ViewerToolMode.MAGIC_MASK, ViewerToolMode.BRUSH_MASK, ViewerToolMode.OBJECT_SELECTION -> {
                updateActiveColorGrade { g ->
                    if (g.magicMask.enabled) g else g.copy(magicMask = g.magicMask.copy(enabled = true, showOverlay = true))
                }
            }
            ViewerToolMode.POWER_WINDOW -> updateActiveColorGrade { g ->
                if (g.powerWindow.type == PowerWindowType.NONE.name) {
                    g.copy(powerWindow = g.powerWindow.copy(type = PowerWindowType.CIRCLE.name), powerWindowType = PowerWindowType.CIRCLE.name)
                } else g
            }
            ViewerToolMode.TRACKER -> updateActiveColorGrade { g ->
                if (g.tracker.enabled) g else g.copy(tracker = g.tracker.copy(enabled = true))
            }
            else -> {
                _eyedropperActive.value = false
            }
        }
    }

    private suspend fun fetchActivePreviewFrameBitmap(): android.graphics.Bitmap? = withContext(Dispatchers.IO) {
        val proj = _project.value
        val playhead = _playheadMs.value
        val activeClip = proj.clips.firstOrNull {
            it.id == _selectedClipId.value && (it.trackType == TrackType.VIDEO.name || it.trackType == TrackType.OVERLAY.name)
        } ?: proj.clips.firstOrNull {
            it.trackType == TrackType.VIDEO.name && playhead in it.startMs..it.endMs
        } ?: proj.clips.firstOrNull { it.trackType == TrackType.VIDEO.name }

        if (activeClip == null || activeClip.mediaPath.isBlank()) return@withContext null
        val rel = (playhead - activeClip.startMs).coerceIn(0L, activeClip.durationMs)
        val timeBucket = if (activeClip.isImage) 0L else (activeClip.sourceTrimStartMs + rel) / 180L
        val cached = DecodedFrameCache.getScopeThumb(activeClip.mediaPath, timeBucket)
        if (cached != null && !cached.isRecycled) return@withContext cached
        mediaImportEngine.extractFrameBitmap(
            activeClip.mediaPath,
            activeClip.sourceTrimStartMs + rel,
            activeClip.isImage
        )
    }

    fun applyViewerTransformDelta(dxNorm: Float, dyNorm: Float, scaleMul: Float, rotDeltaDeg: Float) {
        val targetId = _selectedClipId.value ?: _project.value.clips.firstOrNull { it.trackType == TrackType.VIDEO.name }?.id ?: return
        mutateProject(recordUndo = false) { proj ->
            proj.copy(
                clips = proj.clips.map { clip ->
                    if (clip.id == targetId) {
                        clip.copy(
                            offsetX = (clip.offsetX + dxNorm * 2.5f).coerceIn(-2f, 2f),
                            offsetY = (clip.offsetY + dyNorm * 2.5f).coerceIn(-2f, 2f),
                            scale = (clip.scale * scaleMul).coerceIn(0.2f, 4f),
                            rotationDeg = (clip.rotationDeg + rotDeltaDeg) % 360f
                        )
                    } else clip
                }
            )
        }
    }

    fun resetClipTransform() {
        updateSelectedClip {
            it.copy(offsetX = 0f, offsetY = 0f, scale = 1f, scaleX = 1f, scaleY = 1f, rotationDeg = 0f, flipH = false, flipV = false)
        }
        showStatus("Reset clip Transform.")
    }

    fun updateClipCrop(left: Float, top: Float, right: Float, bottom: Float) {
        val targetId = _selectedClipId.value ?: _project.value.clips.firstOrNull { it.trackType == TrackType.VIDEO.name }?.id ?: return
        mutateProject(recordUndo = false) { proj ->
            proj.copy(
                clips = proj.clips.map { clip ->
                    if (clip.id == targetId) {
                        val l = left.coerceIn(0f, 0.88f)
                        val t = top.coerceIn(0f, 0.88f)
                        clip.copy(
                            cropLeft = l,
                            cropTop = t,
                            cropRight = right.coerceIn(l + 0.10f, 1f),
                            cropBottom = bottom.coerceIn(t + 0.10f, 1f)
                        )
                    } else clip
                }
            )
        }
    }

    fun resetClipCrop() {
        updateSelectedClip { it.copy(cropLeft = 0f, cropTop = 0f, cropRight = 1f, cropBottom = 1f) }
        viewerInteractionManager.setCropAspectLock("Free")
        showStatus("Reset clip Crop.")
    }

    fun sampleQualifierFromViewer(u: Float, v: Float, mode: QualifierSelectionMode) {
        viewModelScope.launch {
            val frame = fetchActivePreviewFrameBitmap()
            val sampled = if (frame != null && !frame.isRecycled) {
                com.example.media.ColorProcessingEngine.samplePixelHsl(frame, u, v)
            } else {
                val r = (0.12f + 0.78f * u).coerceIn(0f, 1f)
                val g = (0.18f + 0.64f * kotlin.math.sin(u * Math.PI).toFloat()).coerceIn(0f, 1f)
                val b = (0.85f - 0.70f * u).coerceIn(0f, 1f)
                val hsl = com.example.media.ColorProcessingEngine.rgbToHsl(r, g, b)
                com.example.media.SampledPixelColor(r, g, b, hsl[0], hsl[1], hsl[2])
            }
            _lastPickedColor.value = sampled
            viewerInteractionManager.recordSampledRgb(sampled.r, sampled.g, sampled.b)
            updateActiveColorGrade { grade ->
                val q = grade.qualifier
                val nextQ = when (mode) {
                    QualifierSelectionMode.REPLACE -> q.copy(
                        enabled = true,
                        selectionMode = mode.name,
                        hueCenter = sampled.hueDeg,
                        hueWidth = 34f,
                        satMin = (sampled.saturation - 0.25f).coerceIn(0f, 0.85f),
                        satMax = (sampled.saturation + 0.25f).coerceIn(0.15f, 1f),
                        lumMin = (sampled.luminance - 0.22f).coerceIn(0f, 0.85f),
                        lumMax = (sampled.luminance + 0.22f).coerceIn(0.15f, 1f)
                    )
                    QualifierSelectionMode.ADD -> q.copy(
                        enabled = true,
                        selectionMode = mode.name,
                        extraRanges = q.extraRanges + QualifierSelectionRange(
                            hueCenter = sampled.hueDeg,
                            hueWidth = 28f,
                            satMin = (sampled.saturation - 0.22f).coerceIn(0f, 0.85f),
                            satMax = (sampled.saturation + 0.22f).coerceIn(0.15f, 1f),
                            lumMin = (sampled.luminance - 0.20f).coerceIn(0f, 0.85f),
                            lumMax = (sampled.luminance + 0.20f).coerceIn(0.15f, 1f),
                            subtract = false
                        )
                    )
                    QualifierSelectionMode.SUBTRACT -> q.copy(
                        enabled = true,
                        selectionMode = mode.name,
                        extraRanges = q.extraRanges + QualifierSelectionRange(
                            hueCenter = sampled.hueDeg,
                            hueWidth = 26f,
                            satMin = (sampled.saturation - 0.20f).coerceIn(0f, 0.85f),
                            satMax = (sampled.saturation + 0.20f).coerceIn(0.15f, 1f),
                            lumMin = (sampled.luminance - 0.18f).coerceIn(0f, 0.85f),
                            lumMax = (sampled.luminance + 0.18f).coerceIn(0.15f, 1f),
                            subtract = true
                        )
                    )
                }
                grade.copy(
                    qualifier = nextQ,
                    qualifierEnabled = true,
                    qualifierHueCenter = nextQ.hueCenter,
                    qualifierHueWidth = nextQ.hueWidth,
                    qualifierSatMin = nextQ.satMin,
                    qualifierLumMin = nextQ.lumMin
                )
            }
            showStatus("Qualified Hue ${sampled.hueDeg.toInt()}° (${mode.label})")
        }
    }

    fun sampleDeltaKeyerAt(u: Float, v: Float) {
        viewModelScope.launch {
            val frame = fetchActivePreviewFrameBitmap()
            val (r, gCol, b) = if (frame != null && !frame.isRecycled) {
                com.example.media.DeltaKeyerEngine.sampleBitmapColorAtUv(frame, u, v)
            } else {
                Triple(0.06f, 0.72f, 0.18f)
            }
            viewerInteractionManager.recordSampledRgb(r, gCol, b)
            updateActiveColorGrade { g ->
                g.copy(
                    deltaKeyer = g.deltaKeyer.copy(
                        enabled = true,
                        preset = "Custom",
                        keyColorR = r,
                        keyColorG = gCol,
                        keyColorB = b,
                        sampledU = u,
                        sampledV = v,
                        hasSampledPoint = true
                    )
                )
            }
            showStatus("Delta Keyer sampled RGB(${(r * 255).toInt()},${(gCol * 255).toInt()},${(b * 255).toInt()}).")
        }
    }

    fun applyDeltaKeyerPreset(preset: String) {
        val (r, g, b) = when (preset) {
            "Blue" -> Triple(0.06f, 0.22f, 0.84f)
            "Green" -> Triple(0.05f, 0.72f, 0.18f)
            else -> {
                val cur = resolveActiveColorGrade().deltaKeyer
                Triple(cur.keyColorR, cur.keyColorG, cur.keyColorB)
            }
        }
        viewerInteractionManager.recordSampledRgb(r, g, b)
        updateActiveColorGrade { grade ->
            grade.copy(
                deltaKeyer = grade.deltaKeyer.copy(
                    enabled = true,
                    preset = preset,
                    keyColorR = r,
                    keyColorG = g,
                    keyColorB = b
                )
            )
        }
        showStatus("Delta Keyer preset: $preset Screen.")
    }

    fun updateDeltaKeyer(transform: (DeltaKeyerState) -> DeltaKeyerState) {
        updateActiveColorGrade { g -> g.copy(deltaKeyer = transform(g.deltaKeyer)) }
    }

    fun scrubDeltaKeyer(transform: (DeltaKeyerState) -> DeltaKeyerState) {
        scrubActiveColorGrade { g -> g.copy(deltaKeyer = transform(g.deltaKeyer)) }
    }

    fun updateMagicMask(transform: (MagicMaskState) -> MagicMaskState) {
        var nextState: MagicMaskState? = null
        updateActiveColorGrade { g ->
            val updated = transform(g.magicMask)
            nextState = updated
            g.copy(magicMask = updated)
        }
        nextState?.let { st ->
            if (st.enabled) recomputeMagicMaskAsync(st)
        }
    }

    fun scrubMagicMask(transform: (MagicMaskState) -> MagicMaskState) {
        scrubActiveColorGrade { g -> g.copy(magicMask = transform(g.magicMask)) }
    }

    fun addMagicMaskStroke(stroke: MaskBrushStroke) {
        var updatedState: MagicMaskState? = null
        updateActiveColorGrade { g ->
            val next = g.magicMask.copy(
                enabled = true,
                showOverlay = true,
                isolateSubject = true,
                strokes = g.magicMask.strokes + stroke
            )
            updatedState = next
            g.copy(magicMask = next)
        }
        updatedState?.let { recomputeMagicMaskAsync(it) }
    }

    fun runAutoMagicMask(targetMode: String) {
        var updatedState: MagicMaskState? = null
        updateActiveColorGrade { g ->
            val next = g.magicMask.copy(
                enabled = true,
                targetMode = targetMode,
                showOverlay = true,
                isolateSubject = true
            )
            updatedState = next
            g.copy(magicMask = next)
        }
        updatedState?.let { recomputeMagicMaskAsync(it) }
        showStatus("Magic Mask isolating $targetMode...")
    }

    fun clearMagicMaskStrokes() {
        com.example.media.MagicMaskMatteStore.clear()
        updateActiveColorGrade { g ->
            g.copy(magicMask = g.magicMask.copy(strokes = emptyList(), maskCoverageRatio = 0f, matteVersion = g.magicMask.matteVersion + 1))
        }
        showStatus("Cleared Magic Mask strokes.")
    }

    private fun recomputeMagicMaskAsync(state: MagicMaskState) {
        viewModelScope.launch {
            val frame = fetchActivePreviewFrameBitmap()
            val matte = withContext(Dispatchers.Default) {
                if (frame != null && !frame.isRecycled) {
                    com.example.media.InteractiveSegmentationEngine.segmentBitmap(frame, state)
                } else {
                    // Synthetic fallback buffer when no clip is loaded yet
                    val w = 96; val h = 54
                    val synth = IntArray(w * h) { idx ->
                        val x = idx % w; val y = idx / w
                        val dx = (x - w * 0.5f) / (w * 0.25f)
                        val dy = (y - h * 0.5f) / (h * 0.35f)
                        if (dx * dx + dy * dy <= 1f) (0xFF shl 24) or (210 shl 16) or (140 shl 8) or 110
                        else (0xFF shl 24) or (25 shl 16) or (35 shl 8) or 55
                    }
                    com.example.media.InteractiveSegmentationEngine.segmentPixels(synth, w, h, state)
                }
            }
            com.example.media.MagicMaskMatteStore.update(matte)
            scrubActiveColorGrade { g ->
                g.copy(
                    magicMask = g.magicMask.copy(
                        maskCoverageRatio = matte.coverageRatio,
                        trackedCenterX = matte.centroidU,
                        trackedCenterY = matte.centroidV,
                        matteVersion = matte.version
                    )
                )
            }
            commitInteractiveGrade()
            showStatus("Magic Mask refined (${(matte.coverageRatio * 100).toInt()}% subject matte).")
        }
    }

    fun updatePowerWindowInteractive(transform: (PowerWindowState) -> PowerWindowState) {
        scrubActiveColorGrade { g ->
            val next = transform(g.powerWindow)
            g.copy(
                powerWindow = next,
                powerWindowType = next.type,
                powerWindowCenterX = next.centerX,
                powerWindowCenterY = next.centerY,
                powerWindowRadius = (next.width * 0.5f).coerceIn(0.08f, 0.9f),
                powerWindowFeather = next.feather,
                powerWindowInvert = next.invert,
                powerWindowExposure = next.exposure,
                powerWindowTracking = next.trackingEnabled
            )
        }
    }

    fun updateTrackerPoint(u: Float, v: Float) {
        scrubActiveColorGrade { g ->
            g.copy(
                tracker = g.tracker.copy(
                    enabled = true,
                    anchorU = u.coerceIn(0.05f, 0.95f),
                    anchorV = v.coerceIn(0.05f, 0.95f)
                )
            )
        }
    }

    fun runRealMotionTrack() {
        val grade = resolveActiveColorGrade()
        val proj = _project.value
        val activeClip = proj.clips.firstOrNull {
            it.id == _selectedClipId.value && it.trackType == TrackType.VIDEO.name
        } ?: proj.clips.firstOrNull { it.trackType == TrackType.VIDEO.name }

        if (activeClip == null || activeClip.mediaPath.isBlank() || activeClip.isImage) {
            val t = grade.tracker
            val lockKfs = listOf(
                PowerWindowKeyframe(0L, t.anchorU, t.anchorV),
                PowerWindowKeyframe(activeClip?.durationMs ?: 3000L, t.anchorU, t.anchorV)
            )
            updateActiveColorGrade { g ->
                g.copy(
                    tracker = g.tracker.copy(enabled = true, isTracking = false, keyframes = lockKfs),
                    magicMask = g.magicMask.copy(trackingEnabled = true)
                )
            }
            showStatus("Tracker locked onto static target.")
            return
        }

        updateActiveColorGrade { g -> g.copy(tracker = g.tracker.copy(enabled = true, isTracking = true)) }
        viewModelScope.launch {
            val startU = grade.tracker.anchorU
            val startV = grade.tracker.anchorV
            val boxRad = grade.tracker.boxRadius
            val trackedKfs = withContext(Dispatchers.IO) {
                com.example.media.MotionPatchTrackerEngine.trackVideoClip(
                    mediaPath = activeClip.mediaPath,
                    sourceTrimStartMs = activeClip.sourceTrimStartMs,
                    clipDurationMs = activeClip.durationMs.coerceAtMost(8000L),
                    clipStartOnTimelineMs = activeClip.startMs,
                    startU = startU,
                    startV = startV,
                    boxRadius = boxRad,
                    sampleCount = 10
                )
            }
            updateActiveColorGrade { g ->
                val pwActive = g.powerWindow.type != PowerWindowType.NONE.name
                g.copy(
                    tracker = g.tracker.copy(enabled = true, isTracking = false, keyframes = trackedKfs),
                    magicMask = g.magicMask.copy(trackingEnabled = true),
                    powerWindow = if (pwActive) g.powerWindow.copy(trackingEnabled = true, keyframes = trackedKfs) else g.powerWindow
                )
            }
            showStatus("Motion Tracker solved ${trackedKfs.size} real keyframes.")
        }
    }

    /**
     * Applies any effect from the searchable Effects Library directly onto the active Color/Fusion
     * node (or inserts a matching node) and activates the corresponding Interactive Viewer mode.
     */
    fun applyEffectToActiveNode(effectId: String) {
        val def = com.example.media.EffectsRegistry.findById(effectId) ?: return
        val mappedColorNode = when (def.id) {
            "fx_delta_keyer", "fx_chroma_green" -> ColorNodeType.DELTA_KEYER
            "fx_magic_mask", "fx_bg_remove_mask" -> ColorNodeType.MAGIC_MASK
            "fx_power_window_vignette" -> ColorNodeType.CIRCLE_MASK
            "fx_planar_tracker" -> ColorNodeType.TRACKER
            "fx_pro_glow", "fx_halation_bloom" -> ColorNodeType.GLOW
            "fx_gaussian_blur", "fx_motion_blur", "fx_radial_blur" -> ColorNodeType.BLUR
            "fx_sharpen_pro" -> ColorNodeType.SHARPEN
            "fx_noise_reduction" -> ColorNodeType.NOISE_REDUCTION
            else -> ColorNodeType.SERIAL
        }
        addColorNodeOfType(mappedColorNode)
        // Also apply to clip stack for non-color spatial/stylize effects so preview always updates
        addEffectToSelectedClip(def)
        showStatus("Applied '${def.name}' to Node Graph & active Viewer.")
    }

    fun groupColorNodes(nodeIds: Set<String>, groupName: String) {
        if (nodeIds.isEmpty()) return
        updateActiveColorGrade { g ->
            g.copy(colorNodes = g.colorNodes.map { if (it.id in nodeIds) it.copy(groupName = groupName.take(16)) else it })
        }
        showStatus("Grouped ${nodeIds.size} node(s) into '$groupName'.")
    }

    fun addPowerWindowKeyframe() {
        val t = _playheadMs.value
        updateActiveColorGrade { g ->
            val pw = g.powerWindow
            val kf = PowerWindowKeyframe(
                timeMs = t,
                centerX = pw.centerX,
                centerY = pw.centerY,
                width = pw.width,
                height = pw.height,
                rotationDeg = pw.rotationDeg
            )
            val cleaned = pw.keyframes.filterNot { kotlin.math.abs(it.timeMs - t) < 80L }
            g.copy(
                powerWindow = pw.copy(
                    trackingEnabled = true,
                    keyframes = (cleaned + kf).sortedBy { it.timeMs }
                ),
                powerWindowTracking = true
            )
        }
        showStatus("Added Power Window keyframe at ${"%.2f".format(t / 1000f)}s.")
    }

    fun applyAutoColorMatch() {
        viewModelScope.launch {
            val s = _scopeData.value
            val avgR = s.redParade.average().toFloat().coerceIn(0.05f, 0.95f)
            val avgG = s.greenParade.average().toFloat().coerceIn(0.05f, 0.95f)
            val avgB = s.blueParade.average().toFloat().coerceIn(0.05f, 0.95f)
            val avgLuma = s.lumaWaveform.average().toFloat().coerceIn(0.05f, 0.95f)
            val targetExp = ((0.5f - avgLuma) * 1.1f).coerceIn(-0.8f, 0.8f)
            val targetTemp = ((avgB - avgR) * 0.7f).coerceIn(-0.5f, 0.5f)
            val targetTint = ((avgG - (avgR + avgB) * 0.5f) * 0.6f).coerceIn(-0.4f, 0.4f)
            updateActiveColorGrade {
                it.copy(
                    presetName = "Auto Matched",
                    exposure = targetExp,
                    temperature = targetTemp,
                    tint = targetTint,
                    contrast = 1.08f
                )
            }
            showStatus("Auto Color Match balanced Exposure, Temp & Tint from live scopes.")
        }
    }

    fun setScopeMode(mode: ScopeMode) {
        _scopeMode.value = mode
    }

    fun applyBuiltIn3DLut(name: String) {
        updateActiveColorGrade {
            it.copy(
                presetName = name,
                lutName = name,
                lutFilePath = "",
                lutIntensity = if (it.lutIntensity < 0.1f) 0.85f else it.lutIntensity
            )
        }
        showStatus("Applied 17×17×17 3D LUT '$name'.")
    }

    fun removeLut() {
        updateActiveColorGrade {
            it.copy(
                lutName = "",
                lutFilePath = "",
                lutRScale = 1f,
                lutGScale = 1f,
                lutBScale = 1f
            )
        }
        showStatus("Removed active LUT.")
    }

    fun applyBuiltInLut(name: String, rScale: Float, gScale: Float, bScale: Float, contrast: Float = 1.08f, sat: Float = 1.1f) {
        updateActiveColorGrade {
            it.copy(
                presetName = name,
                lutName = name,
                lutFilePath = "",
                lutRScale = rScale,
                lutGScale = gScale,
                lutBScale = bScale,
                contrast = contrast,
                saturation = sat
            )
        }
        showStatus("Applied 3D LUT '$name'.")
    }

    fun importCubeLutUri(uri: Uri) {
        viewModelScope.launch {
            runCatching { mediaImportEngine.parseCubeLut(uri) }
                .onSuccess { lut ->
                    updateActiveColorGrade {
                        it.copy(
                            presetName = lut.name,
                            lutName = lut.name,
                            lutFilePath = lut.filePath,
                            lutRScale = lut.rScale,
                            lutGScale = lut.gScale,
                            lutBScale = lut.bScale,
                            lutIntensity = 0.90f
                        )
                    }
                    val sizeText = if (lut.cubeSize >= 2) "${lut.cubeSize}³ 3D LUT" else "LUT"
                    showStatus("Imported .cube $sizeText '${lut.name}'.")
                }
                .onFailure { showStatus("Failed to parse LUT file: ${it.localizedMessage}") }
        }
    }

    fun refreshScopes(interactive: Boolean = false) {
        val gen = scopeGeneration.incrementAndGet()
        scopeJob?.cancel()
        scopeJob = viewModelScope.launch {
            delay(if (interactive) 85L else 35L)
            if (gen != scopeGeneration.get()) return@launch
            val proj = _project.value
            val playhead = _playheadMs.value
            val activeClip = proj.clips.firstOrNull {
                it.trackType == TrackType.VIDEO.name && playhead in it.startMs..it.endMs
            } ?: proj.clips.firstOrNull { it.trackType == TrackType.VIDEO.name }
            val effectiveGrade = _liveColorGrade.value
                ?: activeClip?.clipColorGrade
                ?: resolveStoredColorGrade(proj)

            // Reuse cached 160px scope thumbnail (ZERO MediaMetadataRetriever re-decode on color-only edits!)
            val thumb: Bitmap? = if (activeClip != null && activeClip.mediaPath.isNotBlank()) {
                val rel = (playhead - activeClip.startMs).coerceIn(0L, activeClip.durationMs)
                val bucket = if (activeClip.isImage) 0L else (activeClip.sourceTrimStartMs + rel) / 180L
                val cached = DecodedFrameCache.getScopeThumb(activeClip.mediaPath, bucket)
                if (cached != null && !cached.isRecycled) {
                    cached
                } else {
                    withContext(Dispatchers.IO) {
                        val raw = mediaImportEngine.extractFrameBitmap(
                            activeClip.mediaPath,
                            activeClip.sourceTrimStartMs + rel,
                            activeClip.isImage
                        )
                        if (raw != null) {
                            val maxDim = maxOf(raw.width, raw.height)
                            val scaled = if (maxDim > 160) {
                                val s = 160f / maxDim.toFloat()
                                val dst = Bitmap.createScaledBitmap(
                                    raw,
                                    (raw.width * s).toInt().coerceAtLeast(16),
                                    (raw.height * s).toInt().coerceAtLeast(16),
                                    true
                                )
                                raw.recycle()
                                dst
                            } else raw
                            DecodedFrameCache.putScopeThumb(activeClip.mediaPath, bucket, scaled)
                            scaled
                        } else null
                    }
                }
            } else null

            if (gen != scopeGeneration.get()) return@launch
            val fusion = ColorAndScopeEngine.evaluateFusionGraph(proj.fusionGraph, playhead)
            val activeFx = ColorAndScopeEngine.resolveActiveEffects(activeClip)
            val scopes = withContext(Dispatchers.Default) {
                ColorAndScopeEngine.computeScopesFromBitmap(thumb, effectiveGrade, fusion, activeFx, playhead)
            }
            // Monotonic guard: never allow an older scope job to overwrite a newer adjustment
            if (gen == scopeGeneration.get()) {
                _scopeData.value = scopes
            }
        }
    }

    // ---- Deliver Page Export ----

    fun updateExportSettings(transform: (ExportSettingsData) -> ExportSettingsData) {
        mutateProject(recordUndo = false) { it.copy(exportSettings = transform(it.exportSettings)) }
    }

    fun startRealExport() {
        pausePlayback()
        val proj = _project.value
        realExportEngine.startExport(proj, proj.exportSettings)
    }

    fun enqueueRealExport() {
        val proj = _project.value
        realExportEngine.enqueueExport(proj, proj.exportSettings)
        showStatus("Added '${proj.name}' to Render Queue.")
    }

    fun pauseExportQueue() {
        realExportEngine.pauseQueue()
        showStatus("Render queue paused.")
    }

    fun resumeExportQueue() {
        realExportEngine.resumeQueue()
        showStatus("Render queue resumed.")
    }

    fun retryFailedExportJob(jobId: String) {
        pausePlayback()
        val retried = realExportEngine.retryFailedJob(jobId)
        showStatus(if (retried) "Retrying failed export job..." else "Could not find failed job to retry.")
    }

    fun removeExportQueueJob(jobId: String) {
        realExportEngine.removeQueueJob(jobId)
    }

    fun clearExportHistory() {
        realExportEngine.clearExportHistory()
        showStatus("Cleared export history.")
    }

    fun cancelRealExport() {
        realExportEngine.cancelExport()
    }

    fun resetExportState() {
        realExportEngine.resetExportState()
    }

    // ---- Fairlight Audio Workstation, Voiceover & Real PCM Signal Analysis ----

    fun startVoiceoverRecording() {
        pausePlayback()
        val started = voiceoverRecorder.startRecording()
        if (started.isSuccess) {
            showStatus("Recording voiceover from microphone...")
        } else {
            showStatus("Could not start microphone recording. Check audio permission.")
        }
    }

    fun stopVoiceoverRecording() {
        val wavFile = voiceoverRecorder.stopRecording()
        if (wavFile == null) {
            showStatus("Voiceover recording stopped (no audio captured).")
            return
        }
        val audioTrack = _project.value.tracks.firstOrNull { it.type == TrackType.AUDIO.name } ?: run {
            addTrack(TrackType.AUDIO)
            _project.value.tracks.firstOrNull { it.type == TrackType.AUDIO.name }
        } ?: return

        val pcmInfo = FairlightAudioAnalyzer.readWavPcm(wavFile)
        val analyzed = if (pcmInfo != null) {
            FairlightAudioAnalyzer.analyzePcm(pcmInfo.first, pcmInfo.second)
        } else null
        val durationMs = (analyzed?.durationMs ?: ((wavFile.length() - 44L).coerceAtLeast(17_640L) * 1000L / (44_100L * 2L))).coerceAtLeast(500L)

        val startAt = _playheadMs.value
        val newClip = TimelineClip(
            trackId = audioTrack.id,
            trackType = TrackType.AUDIO.name,
            title = "Voiceover ${(_project.value.clips.count { it.trackType == TrackType.AUDIO.name } + 1)}",
            mediaPath = wavFile.absolutePath,
            startMs = startAt,
            durationMs = durationMs,
            sourceDurationMs = durationMs,
            audio = AudioSettingsData(
                waveformPeaks = analyzed?.waveformPeaks ?: List(32) { 0.4f },
                measuredLufs = analyzed?.integratedLufs ?: -18f,
                peakDb = analyzed?.peakDb ?: -6f
            )
        )
        mutateProject { it.copy(clips = it.clips + newClip) }
        _selectedClipId.value = newClip.id
        showStatus("Recorded ${"%.1f".format(durationMs / 1000f)}s voiceover clip.")
    }

    fun toggleTrackSolo(trackId: String) {
        mutateProject { proj ->
            proj.copy(tracks = proj.tracks.map { t -> if (t.id == trackId) t.copy(solo = !t.solo) else t })
        }
    }

    fun setTrackGroup(trackId: String, groupName: String) {
        mutateProject { proj ->
            proj.copy(tracks = proj.tracks.map { t -> if (t.id == trackId) t.copy(groupName = groupName) else t })
        }
        showStatus("Assigned track group: ${groupName.ifBlank { "None" }}")
    }

    fun setTrackBusRoute(trackId: String, busRoute: String) {
        mutateProject { proj ->
            proj.copy(tracks = proj.tracks.map { t -> if (t.id == trackId) t.copy(busRoute = busRoute) else t })
        }
        showStatus("Routed track to $busRoute Bus.")
    }

    fun updateAudioTrackMixer(trackId: String, transform: (TimelineTrack) -> TimelineTrack) {
        mutateProject(recordUndo = false) { proj ->
            proj.copy(tracks = proj.tracks.map { if (it.id == trackId) transform(it) else it })
        }
    }

    fun updateMasterAudioBus(transform: (MasterAudioBusState) -> MasterAudioBusState) {
        mutateProject(recordUndo = false) { proj ->
            proj.copy(masterAudioBus = transform(proj.masterAudioBus))
        }
    }

    fun addAudioVolumeAutomationPoint(clipId: String, timelineMs: Long, volume: Float) {
        mutateProject { proj ->
            proj.copy(clips = proj.clips.map { clip ->
                if (clip.id != clipId) clip
                else {
                    val rel = (timelineMs - clip.startMs).coerceIn(0L, clip.durationMs)
                    val filtered = clip.audio.volumeAutomation.filterNot { kotlin.math.abs(it.timeMs - rel) < 120L }
                    val updated = (filtered + AudioVolumePoint(rel, volume.coerceIn(0f, 2f))).sortedBy { it.timeMs }
                    clip.copy(audio = clip.audio.copy(volumeAutomation = updated))
                }
            })
        }
        showStatus("Added volume automation keyframe.")
    }

    fun nudgeClipStart(clipId: String, deltaMs: Long) {
        mutateProject { proj ->
            proj.copy(clips = proj.clips.map { c ->
                if (c.id == clipId) c.copy(startMs = (c.startMs + deltaMs).coerceAtLeast(0L)) else c
            })
        }
    }

    fun analyzeAudioClipSignal(clipId: String, applyBeatMarkers: Boolean) {
        val clip = _project.value.clips.firstOrNull { it.id == clipId } ?: return
        if (clip.mediaPath.isBlank()) {
            showStatus("Clip has no audio file to analyze.")
            return
        }
        viewModelScope.launch {
            _isAnalyzingAudio.value = true
            val result = withContext(Dispatchers.IO) {
                FairlightAudioAnalyzer.analyzeAudioFile(clip.mediaPath, clip.audio.targetLufs)
            }
            _isAnalyzingAudio.value = false
            if (result == null) {
                showStatus("Could not decode PCM audio stream for '${clip.title}'.")
                return@launch
            }
            mutateProject { proj ->
                val updatedClips = proj.clips.map { c ->
                    if (c.id == clipId) {
                        c.copy(
                            audio = c.audio.copy(
                                waveformPeaks = result.waveformPeaks.ifEmpty { c.audio.waveformPeaks },
                                beatMarkersMs = if (applyBeatMarkers || c.audio.beatMarkersMs.isEmpty()) result.beatMarkersMs else c.audio.beatMarkersMs,
                                detectedBpm = result.detectedBpm,
                                measuredLufs = result.integratedLufs,
                                peakDb = result.peakDb,
                                clippingCount = result.clippingSamples,
                                silenceRegionCount = result.silenceRanges.size
                            )
                        )
                    } else c
                }
                val newMarkers = if (applyBeatMarkers && result.beatMarkersMs.isNotEmpty()) {
                    val existing = proj.markers.filterNot { it.label.startsWith("Beat ") }
                    val beatTimelineMarkers = result.beatMarkersMs.take(32).mapIndexed { i, relMs ->
                        TimelineMarker(
                            timeMs = clip.startMs + relMs,
                            label = "Beat ${i + 1} (${result.detectedBpm.toInt()} BPM)",
                            colorArgb = 0xFFFFB020
                        )
                    }
                    existing + beatTimelineMarkers
                } else proj.markers
                proj.copy(clips = updatedClips, markers = newMarkers)
            }
            showStatus(
                "Analyzed '${clip.title}': ${"%.1f".format(result.detectedBpm)} BPM • ${"%.1f".format(result.integratedLufs)} LUFS • ${result.beatMarkersMs.size} beats."
            )
        }
    }

    fun generateRealBeatMarkers(clipId: String) {
        analyzeAudioClipSignal(clipId, applyBeatMarkers = true)
    }

    fun detectClipBpm(clipId: String) {
        analyzeAudioClipSignal(clipId, applyBeatMarkers = false)
    }

    fun normalizeAudioClip(clipId: String, loudnessMode: Boolean, targetLufs: Float) {
        val clip = _project.value.clips.firstOrNull { it.id == clipId } ?: return
        viewModelScope.launch {
            _isAnalyzingAudio.value = true
            val analysis = if (clip.mediaPath.isNotBlank()) {
                withContext(Dispatchers.IO) { FairlightAudioAnalyzer.analyzeAudioFile(clip.mediaPath, targetLufs) }
            } else null
            _isAnalyzingAudio.value = false

            val gainDb = if (analysis != null && analysis.durationMs > 0L) {
                if (loudnessMode) analysis.recommendedLufsNormGainDb else analysis.recommendedPeakNormGainDb
            } else {
                val estGain = if (loudnessMode) (targetLufs - clip.audio.measuredLufs).coerceIn(-12f, 18f)
                else (-1f - clip.audio.peakDb).coerceIn(-12f, 18f)
                estGain
            }
            mutateProject { proj ->
                proj.copy(clips = proj.clips.map { c ->
                    if (c.id == clipId) {
                        c.copy(
                            audio = c.audio.copy(
                                targetLufs = targetLufs,
                                normalizedGainDb = gainDb,
                                measuredLufs = analysis?.integratedLufs ?: c.audio.measuredLufs,
                                peakDb = analysis?.peakDb ?: c.audio.peakDb
                            )
                        )
                    } else c
                })
            }
            showStatus("Normalized '${clip.title}' (${if (loudnessMode) "Loudness ${targetLufs.toInt()} LUFS" else "Peak -1 dBFS"}): %+.1f dB.".format(gainDb))
        }
    }

    fun toggleAudioDucking(clipId: String) {
        mutateProject { proj ->
            proj.copy(clips = proj.clips.map { c ->
                if (c.id == clipId) c.copy(audio = c.audio.copy(duckingEnabled = !c.audio.duckingEnabled)) else c
            })
        }
        val enabled = _project.value.clips.firstOrNull { it.id == clipId }?.audio?.duckingEnabled == true
        showStatus(if (enabled) "Auto-ducking enabled on clip." else "Auto-ducking disabled on clip.")
    }

    fun synchronizeAudioClip(clipId: String) {
        val proj = _project.value
        val clip = proj.clips.firstOrNull { it.id == clipId } ?: return
        // Align to first video clip or nearest timeline beat/marker
        val refTime = proj.clips
            .filter { it.id != clipId && it.trackType == TrackType.VIDEO.name }
            .minByOrNull { kotlin.math.abs(it.startMs - clip.startMs) }?.startMs
            ?: proj.markers.minByOrNull { kotlin.math.abs(it.timeMs - clip.startMs) }?.timeMs
            ?: 0L
        mutateProject { p ->
            p.copy(clips = p.clips.map { c -> if (c.id == clipId) c.copy(startMs = refTime) else c })
        }
        showStatus("Synchronized '${clip.title}' to ${refTime / 1000f}s.")
    }

    fun snapClipToNearestBeat(clipId: String) {
        val proj = _project.value
        val clip = proj.clips.firstOrNull { it.id == clipId } ?: return
        val allBeats = buildList {
            proj.markers.forEach { add(it.timeMs) }
            proj.clips.filter { it.trackType == TrackType.AUDIO.name }.forEach { ac ->
                ac.audio.beatMarkersMs.forEach { rel -> add(ac.startMs + rel) }
            }
        }
        if (allBeats.isEmpty()) {
            showStatus("Run Beat Detection first to generate beat targets.")
            return
        }
        val nearest = allBeats.minByOrNull { kotlin.math.abs(it - clip.startMs) } ?: return
        mutateProject { p ->
            p.copy(clips = p.clips.map { c -> if (c.id == clipId) c.copy(startMs = nearest) else c })
        }
        showStatus("Snapped '${clip.title}' to beat at ${nearest / 1000f}s.")
    }

    fun createAudioLoop(clipId: String, repeatCount: Int) {
        val clip = _project.value.clips.firstOrNull { it.id == clipId } ?: return
        val loops = repeatCount.coerceIn(2, 8)
        mutateProject { proj ->
            val clones = (1 until loops).map { idx ->
                clip.copy(
                    id = UUID.randomUUID().toString(),
                    startMs = clip.startMs + clip.durationMs * idx,
                    title = "${clip.title} (Loop ${idx + 1})",
                    audio = clip.audio.copy(loopEnabled = true, loopCount = loops)
                )
            }
            proj.copy(
                clips = proj.clips.map { if (it.id == clipId) it.copy(audio = it.audio.copy(loopEnabled = true, loopCount = loops)) else it } + clones
            )
        }
        showStatus("Looped '${clip.title}' ×$loops on timeline.")
    }

    fun insertBuiltInSfx(item: BuiltInSfxItem) {
        viewModelScope.launch {
            val wavFile = withContext(Dispatchers.IO) {
                BuiltInSfxLibrary.ensureWavFile(appFilesDir, item)
            }
            val analysis = withContext(Dispatchers.IO) {
                FairlightAudioAnalyzer.analyzeAudioFile(wavFile.absolutePath)
            }
            val audioTrack = _project.value.tracks.firstOrNull { it.type == TrackType.AUDIO.name } ?: run {
                addTrack(TrackType.AUDIO)
                _project.value.tracks.firstOrNull { it.type == TrackType.AUDIO.name }
            } ?: return@launch

            val clip = TimelineClip(
                trackId = audioTrack.id,
                trackType = TrackType.AUDIO.name,
                title = item.title,
                mediaPath = wavFile.absolutePath,
                startMs = _playheadMs.value,
                durationMs = item.durationMs,
                sourceDurationMs = item.durationMs,
                audio = AudioSettingsData(
                    waveformPeaks = analysis.waveformPeaks.ifEmpty { List(32) { 0.45f } },
                    beatMarkersMs = analysis.beatMarkersMs,
                    detectedBpm = analysis.detectedBpm,
                    measuredLufs = analysis.integratedLufs,
                    peakDb = analysis.peakDb
                )
            )
            mutateProject { it.copy(clips = it.clips + clip) }
            _selectedClipId.value = clip.id
            showStatus("Added SFX '${item.title}' at ${_playheadMs.value / 1000f}s.")
        }
    }

    // ---- Timeline Long-Press Context Actions ----

    fun detachAudioFromClip(clipId: String) {
        val clip = _project.value.clips.firstOrNull { it.id == clipId } ?: return
        if (clip.mediaPath.isBlank() || clip.isImage) {
            showStatus("Selected clip has no audio stream to detach.")
            return
        }
        val audioTrack = _project.value.tracks.firstOrNull { it.type == TrackType.AUDIO.name } ?: run {
            addTrack(TrackType.AUDIO)
            _project.value.tracks.firstOrNull { it.type == TrackType.AUDIO.name }
        } ?: return

        val linkId = "link_${clip.id.take(8)}"
        val detached = TimelineClip(
            trackId = audioTrack.id,
            trackType = TrackType.AUDIO.name,
            title = "${clip.title} (Audio)",
            mediaPath = clip.mediaPath,
            startMs = clip.startMs,
            durationMs = clip.durationMs,
            sourceDurationMs = clip.sourceDurationMs,
            sourceTrimStartMs = clip.sourceTrimStartMs,
            speed = clip.speed,
            audio = clip.audio.copy(volume = clip.audio.volume.coerceAtLeast(1f)),
            groupId = linkId,
            audioLinked = true
        )
        mutateProject { proj ->
            proj.copy(
                clips = proj.clips.map { c ->
                    if (c.id == clipId) c.copy(audio = c.audio.copy(volume = 0f), groupId = linkId, audioLinked = false) else c
                } + detached
            )
        }
        _selectedClipId.value = detached.id
        showStatus("Detached audio from '${clip.title}' onto ${audioTrack.name}.")
        analyzeAudioClipSignal(detached.id, applyBeatMarkers = false)
    }

    fun toggleClipReverse(clipId: String) {
        mutateProject { proj ->
            proj.copy(clips = proj.clips.map { c -> if (c.id == clipId) c.copy(reversed = !c.reversed) else c })
        }
        val rev = _project.value.clips.firstOrNull { it.id == clipId }?.reversed == true
        showStatus(if (rev) "Reversed clip playback." else "Restored forward clip playback.")
    }

    fun setClipStabilization(clipId: String, strength: Float) {
        val s = strength.coerceIn(0f, 1f)
        mutateProject { proj ->
            proj.copy(clips = proj.clips.map { c ->
                if (c.id == clipId) c.copy(
                    stabilizationStrength = s,
                    scale = if (s > 0.05f) maxOf(c.scale, 1f + s * 0.12f) else c.scale
                ) else c
            })
        }
        showStatus(if (s > 0.05f) "Applied ${(s * 100).toInt()}% stabilization." else "Disabled stabilization.")
    }

    fun groupClip(clipId: String, groupName: String = "Group 1") {
        val target = _project.value.clips.firstOrNull { it.id == clipId } ?: return
        if (!target.groupId.isNullOrBlank()) {
            ungroupClip(clipId)
            return
        }
        mutateProject { proj ->
            // Group selected clip with any overlapping clip at playhead if available, otherwise tag clip under groupName
            val companions = proj.clips.filter { c ->
                c.id == clipId || (c.startMs < target.endMs && c.endMs > target.startMs && c.trackId != target.trackId)
            }.take(3).map { it.id }.toSet()
            proj.copy(clips = proj.clips.map { c -> if (c.id in companions) c.copy(groupId = groupName) else c })
        }
        showStatus("Grouped clips under '$groupName'.")
    }

    fun ungroupClip(clipId: String) {
        mutateProject { proj -> MultitrackTimelineEngine.ungroupClip(proj, clipId) }
        showStatus("Ungrouped clips.")
    }

    fun toggleLinkAudio(clipId: String) {
        val clip = _project.value.clips.firstOrNull { it.id == clipId } ?: return
        val nextLinked = !clip.audioLinked
        mutateProject { proj ->
            proj.copy(clips = proj.clips.map { c ->
                if (c.id == clipId || (!clip.groupId.isNullOrBlank() && c.groupId == clip.groupId)) {
                    c.copy(audioLinked = nextLinked)
                } else c
            })
        }
        showStatus(if (nextLinked) "Linked audio & video." else "Unlinked audio & video.")
    }

    fun addAdjustmentLayerAt(timeMs: Long) {
        val fxTrack = _project.value.tracks.firstOrNull { it.type == TrackType.EFFECT.name } ?: run {
            addTrack(TrackType.EFFECT)
            _project.value.tracks.firstOrNull { it.type == TrackType.EFFECT.name }
        } ?: return
        val adjClip = TimelineClip(
            trackId = fxTrack.id,
            trackType = TrackType.EFFECT.name,
            title = "Adjustment Layer",
            startMs = timeMs.coerceAtLeast(0L),
            durationMs = 4000L,
            sourceDurationMs = 4000L
        )
        mutateProject { it.copy(clips = it.clips + adjClip) }
        _selectedClipId.value = adjClip.id
        showStatus("Added Adjustment Layer at ${timeMs / 1000f}s.")
    }

    fun addImageTrack() {
        addTrack(TrackType.IMAGE)
    }

    fun addMarkerAt(timeMs: Long, label: String = "") {
        val t = timeMs.coerceAtLeast(0L)
        val marker = TimelineMarker(
            timeMs = t,
            label = label.ifBlank { "M${_project.value.markers.size + 1}" }
        )
        mutateProject { it.copy(markers = it.markers + marker) }
        showStatus("Added marker '${marker.label}' at ${t / 1000f}s.")
    }

    // ---- AI Studio Actions (Real Firebase AI Logic + On-Device DSP) ----

    fun resetAiTaskState() {
        _aiTaskState.value = AiTaskState.Idle
    }

    /**
     * Enforces client-side daily usage quota & cooldown for Guest users calling Cloud Gemini AI.
     * Note: App Check protects backend integrity; full server-side per-guest rate limits require
     * Firebase Cloud Functions / App Check replay protection on the server.
     */
    private suspend fun checkGuestCloudAiQuota(toolName: String): Boolean {
        if (safeCurrentFirebaseUser() != null) return true
        val decision = settingsRepository.tryConsumeGuestCloudAiQuota()
        if (!decision.allowed) {
            _aiTaskState.value = AiTaskState.Unavailable(
                toolName = toolName,
                reason = decision.blockReason
                    ?: "Guest Cloud AI limit reached. Sign in with Google to continue."
            )
            return false
        }
        return true
    }

    fun runAiAutoCaptions(contextPrompt: String) {
        viewModelScope.launch {
            if (!checkGuestCloudAiQuota("AI Auto Captions")) return@launch
            _aiTaskState.value = AiTaskState.Running("AI Auto Captions", "Analyzing timeline with Gemini 3.8 Flash...")
            val proj = _project.value
            val clip = proj.clips.firstOrNull { it.trackType == TrackType.VIDEO.name }
            val frame = clip?.let { mediaImportEngine.extractFrameBitmap(it.mediaPath, it.sourceTrimStartMs, it.isImage) }
            val duration = proj.totalDurationMs.coerceAtLeast(6000L)
            val result = aiStudioRepository.generateAutoCaptions(
                promptOrTranscript = contextPrompt.ifBlank { proj.name },
                frameBitmap = frame,
                totalDurationMs = duration
            )
            frame?.recycle()
            result.onSuccess { cues ->
                val tTrack = proj.tracks.firstOrNull { it.type == TrackType.TEXT.name }
                if (tTrack != null && cues.isNotEmpty()) {
                    val captionClips = cues.map { cue ->
                        TimelineClip(
                            trackId = tTrack.id,
                            trackType = TrackType.TEXT.name,
                            title = cue.text.take(22),
                            startMs = cue.startMs,
                            durationMs = (cue.endMs - cue.startMs).coerceAtLeast(600L),
                            sourceDurationMs = 10_000L,
                            offsetY = 0.34f,
                            textStyle = TextStyleData(
                                content = cue.text,
                                presetName = "Auto Caption",
                                fontSizeSp = 22f,
                                backgroundArgb = 0xAA080808L,
                                animation = TextAnimationPreset.POP.name
                            )
                        )
                    }
                    mutateProject { it.copy(clips = it.clips + captionClips) }
                    _aiTaskState.value = AiTaskState.Success(
                        "AI Auto Captions",
                        "Added ${captionClips.size} timecoded subtitle clips to track ${tTrack.name}."
                    )
                } else {
                    _aiTaskState.value = AiTaskState.Error("AI Auto Captions", "No captions returned.")
                }
            }.onFailure { err ->
                _aiTaskState.value = AiTaskState.Error("AI Auto Captions", err.localizedMessage ?: "Failed.")
            }
        }
    }

    fun runAiSubtitleTranslation(targetLanguage: String) {
        viewModelScope.launch {
            val proj = _project.value
            val textClips = proj.clips.filter { it.trackType == TrackType.TEXT.name && it.textStyle != null }
            if (textClips.isEmpty()) {
                _aiTaskState.value = AiTaskState.Error("AI Subtitle Translation", "Add text or captions to the timeline first.")
                return@launch
            }
            if (!checkGuestCloudAiQuota("AI Subtitle Translation")) return@launch
            _aiTaskState.value = AiTaskState.Running("AI Subtitle Translation", "Translating ${textClips.size} captions to $targetLanguage...")
            val res = aiStudioRepository.translateSubtitles(textClips.map { it.textStyle!!.content }, targetLanguage)
            res.onSuccess { translated ->
                val mapById = textClips.zip(translated).associate { (clip, txt) -> clip.id to txt }
                mutateProject { p ->
                    p.copy(clips = p.clips.map { c ->
                        val newTxt = mapById[c.id]
                        if (newTxt != null && c.textStyle != null) {
                            c.copy(title = newTxt.take(24), textStyle = c.textStyle.copy(content = newTxt))
                        } else c
                    })
                }
                _aiTaskState.value = AiTaskState.Success(
                    "AI Subtitle Translation",
                    "Translated ${mapById.size} timeline captions into $targetLanguage."
                )
            }.onFailure {
                _aiTaskState.value = AiTaskState.Error("AI Subtitle Translation", it.localizedMessage ?: "Translation failed.")
            }
        }
    }

    fun runAiImageGeneration(prompt: String) {
        viewModelScope.launch {
            if (!checkGuestCloudAiQuota("AI Image Generation")) return@launch
            _aiTaskState.value = AiTaskState.Running("AI Image Generation", "Synthesizing image with Gemini Nano Banana 2.1 (30-60s)...")
            val res = aiStudioRepository.generateAiImage(prompt)
            res.onSuccess { bmp ->
                val proj = _project.value
                val saved = mediaImportEngine.saveBitmapToProject(bmp, proj.id, "ai_img")
                val vTrack = proj.tracks.firstOrNull { it.type == TrackType.VIDEO.name }
                if (vTrack != null) {
                    val startAt = proj.clips.filter { it.trackId == vTrack.id }.maxOfOrNull { it.endMs } ?: 0L
                    val clip = TimelineClip(
                        trackId = vTrack.id,
                        trackType = TrackType.VIDEO.name,
                        title = prompt.take(24),
                        mediaPath = saved.absolutePath,
                        isImage = true,
                        startMs = startAt,
                        durationMs = 4000L,
                        sourceDurationMs = 4000L,
                        thumbnailPaths = listOf(saved.absolutePath)
                    )
                    mutateProject { cur ->
                        cur.copy(
                            clips = cur.clips + clip,
                            thumbnailPath = cur.thumbnailPath.ifBlank { saved.absolutePath }
                        )
                    }
                    _selectedClipId.value = clip.id
                }
                _aiTaskState.value = AiTaskState.Success(
                    "AI Image Generation",
                    "Generated image and inserted it onto the Video timeline.",
                    previewBitmap = bmp
                )
            }.onFailure {
                _aiTaskState.value = AiTaskState.Error("AI Image Generation", it.localizedMessage ?: "Generation failed.")
            }
        }
    }

    fun runAiScriptToVideo(scriptPrompt: String) {
        viewModelScope.launch {
            if (!checkGuestCloudAiQuota("AI Script to Video")) return@launch
            _aiTaskState.value = AiTaskState.Running("AI Script to Video", "Generating scenes & MP4 clips with Gemini 3.8 Flash...")
            val res = aiStudioRepository.generateScriptToVideoStoryboard(scriptPrompt)
            res.onSuccess { scenes ->
                val proj = _project.value
                val vTrack = proj.tracks.firstOrNull { it.type == TrackType.VIDEO.name } ?: return@onSuccess
                val tTrack = proj.tracks.firstOrNull { it.type == TrackType.TEXT.name } ?: return@onSuccess
                var cursor = proj.clips.filter { it.trackId == vTrack.id }.maxOfOrNull { it.endMs } ?: 0L
                val createdClips = mutableListOf<TimelineClip>()

                for (scene in scenes) {
                    val (c1, c2, acc) = when (scene.mood) {
                        "CYBER" -> Triple(0xFF060E1F.toInt(), 0xFF1E0B36.toInt(), 0xFF00E5FF.toInt())
                        "SUNSET" -> Triple(0xFF2B1106.toInt(), 0xFF5A1807.toInt(), 0xFFF59E0B.toInt())
                        "CINEMATIC" -> Triple(0xFF0F141A.toInt(), 0xFF291920.toInt(), 0xFFFF455E.toInt())
                        else -> Triple(0xFF140308.toInt(), 0xFF450618.toInt(), 0xFFFF003C.toInt())
                    }
                    val mp4 = mediaImportEngine.synthesizeStockClipMp4(
                        projectId = proj.id,
                        title = scene.title,
                        colorStart = c1,
                        colorEnd = c2,
                        accentColor = acc,
                        durationSec = scene.durationSec
                    )
                    val vClip = mediaImportEngine.buildVideoClipFromFile(mp4, scene.title, proj.id, vTrack.id, cursor)
                        .copy(transitionIn = TransitionType.DISSOLVE.name)
                    createdClips.add(vClip)
                    if (scene.caption.isNotBlank()) {
                        createdClips.add(
                            TimelineClip(
                                trackId = tTrack.id,
                                trackType = TrackType.TEXT.name,
                                title = scene.caption.take(22),
                                startMs = cursor + 200L,
                                durationMs = (vClip.durationMs - 300L).coerceAtLeast(1000L),
                                sourceDurationMs = vClip.durationMs,
                                offsetY = 0.32f,
                                textStyle = TextStyleData(
                                    content = scene.caption,
                                    presetName = "AI Script",
                                    fontSizeSp = 22f,
                                    backgroundArgb = 0xAA080808L,
                                    animation = TextAnimationPreset.SLIDE_UP.name
                                )
                            )
                        )
                    }
                    cursor += vClip.durationMs
                }

                mutateProject { cur ->
                    val thumb = cur.thumbnailPath.ifBlank {
                        createdClips.firstOrNull { it.thumbnailPaths.isNotEmpty() }?.thumbnailPaths?.firstOrNull().orEmpty()
                    }
                    cur.copy(clips = cur.clips + createdClips, thumbnailPath = thumb)
                }
                _aiTaskState.value = AiTaskState.Success(
                    "AI Script to Video",
                    "Built ${scenes.size} rendered MP4 scenes and synchronized captions on your timeline."
                )
            }.onFailure {
                _aiTaskState.value = AiTaskState.Error("AI Script to Video", it.localizedMessage ?: "Script generation failed.")
            }
        }
    }

    fun runAiTextToSpeech(text: String) {
        viewModelScope.launch {
            _aiTaskState.value = AiTaskState.Running("AI Text to Speech", "Synthesizing narration WAV audio...")
            val proj = _project.value
            val res = aiStudioRepository.synthesizeSpeechToWav(proj.id, text)
            res.onSuccess { wavFile ->
                val aTrack = proj.tracks.firstOrNull { it.type == TrackType.AUDIO.name } ?: return@onSuccess
                val audioClip = mediaImportEngine.buildAudioClipFromFile(
                    file = wavFile,
                    title = "AI Voice: ${text.take(18)}",
                    trackId = aTrack.id,
                    startMs = _playheadMs.value
                )
                mutateProject { it.copy(clips = it.clips + audioClip) }
                _selectedClipId.value = audioClip.id
                _aiTaskState.value = AiTaskState.Success(
                    "AI Text to Speech",
                    "Synthesized narration WAV and inserted onto ${aTrack.name}."
                )
            }.onFailure {
                _aiTaskState.value = AiTaskState.Error("AI Text to Speech", it.localizedMessage ?: "TTS failed.")
            }
        }
    }

    fun runAiBackgroundOrObjectEdit(isBgRemoval: Boolean, objectPrompt: String) {
        val tool = if (isBgRemoval) "AI Background Removal" else "AI Object Removal"
        viewModelScope.launch {
            val proj = _project.value
            val clip = getSelectedClip()?.takeIf { it.mediaPath.isNotBlank() }
                ?: proj.clips.firstOrNull { it.mediaPath.isNotBlank() && it.trackType == TrackType.VIDEO.name }
            if (clip == null) {
                _aiTaskState.value = AiTaskState.Error(tool, "Import an image or video clip to edit its frame first.")
                return@launch
            }
            if (!checkGuestCloudAiQuota(tool)) return@launch
            _aiTaskState.value = AiTaskState.Running(tool, "Processing current frame with Gemini Nano Banana 2.1 (30-60s)...")
            val frame = mediaImportEngine.extractFrameBitmap(clip.mediaPath, clip.sourceTrimStartMs, clip.isImage)
            if (frame == null) {
                _aiTaskState.value = AiTaskState.Error(tool, "Unable to decode frame from '${clip.title}'.")
                return@launch
            }
            val instruction = if (isBgRemoval) {
                "Isolate the main foreground subject cleanly on a solid pure neon-green (#00FF00) studio chroma-key backdrop while preserving crisp subject edges."
            } else {
                "Remove $objectPrompt cleanly from the image and seamlessly reconstruct the natural background."
            }
            val res = aiStudioRepository.editImageWithAi(frame, instruction)
            frame.recycle()
            res.onSuccess { edited ->
                val saved = mediaImportEngine.saveBitmapToProject(edited, proj.id, if (isBgRemoval) "bg_cut" else "obj_rem")
                val oTrack = proj.tracks.firstOrNull { it.type == TrackType.OVERLAY.name } ?: proj.tracks.first()
                val newClip = TimelineClip(
                    trackId = oTrack.id,
                    trackType = oTrack.type,
                    title = if (isBgRemoval) "${clip.title} (Cutout)" else "${clip.title} (Clean)",
                    mediaPath = saved.absolutePath,
                    isImage = true,
                    startMs = _playheadMs.value,
                    durationMs = 4000L,
                    sourceDurationMs = 4000L,
                    thumbnailPaths = listOf(saved.absolutePath)
                )
                mutateProject { it.copy(clips = it.clips + newClip) }
                if (isBgRemoval) addFusionNode(FusionNodeType.CHROMA_KEY)
                _aiTaskState.value = AiTaskState.Success(
                    tool,
                    if (isBgRemoval) "Created chroma-ready cutout overlay and linked a Fusion Chroma Key node."
                    else "Removed object on frame and added cleaned overlay to timeline.",
                    previewBitmap = edited
                )
            }.onFailure {
                _aiTaskState.value = AiTaskState.Error(tool, it.localizedMessage ?: "$tool failed.")
            }
        }
    }

    fun runAiSceneDetection() {
        viewModelScope.launch {
            val clip = getSelectedClip()?.takeIf { it.trackType == TrackType.VIDEO.name && !it.isImage }
                ?: _project.value.clips.firstOrNull { it.trackType == TrackType.VIDEO.name && !it.isImage }
            if (clip == null) {
                _aiTaskState.value = AiTaskState.Error("AI Scene Detection", "Import a video clip first to detect scene cuts.")
                return@launch
            }
            _aiTaskState.value = AiTaskState.Running("AI Scene Detection", "Analyzing frame histograms across '${clip.title}'...")
            val cuts = mediaImportEngine.detectSceneCuts(clip.mediaPath, clip.durationMs)
            if (cuts.isEmpty()) {
                _aiTaskState.value = AiTaskState.Success(
                    "AI Scene Detection",
                    "Analyzed '${clip.title}': single continuous scene detected (no hard camera cuts)."
                )
            } else {
                // Split clip at the first detected scene cut automatically
                _selectedClipId.value = clip.id
                _playheadMs.value = clip.startMs + cuts.first()
                splitSelectedOrPlayheadClip()
                _aiTaskState.value = AiTaskState.Success(
                    "AI Scene Detection",
                    "Detected ${cuts.size} scene transition(s) and split at ${cuts.first() / 1000f}s."
                )
            }
        }
    }

    fun runAiAutoReframe(targetAspect: String) {
        viewModelScope.launch {
            val clip = getSelectedClip()?.takeIf { it.mediaPath.isNotBlank() }
                ?: _project.value.clips.firstOrNull { it.trackType == TrackType.VIDEO.name && it.mediaPath.isNotBlank() }
            if (clip == null) {
                _aiTaskState.value = AiTaskState.Error("AI Auto Reframe", "Import a video or image clip first.")
                return@launch
            }
            if (!checkGuestCloudAiQuota("AI Auto Reframe")) return@launch
            _aiTaskState.value = AiTaskState.Running("AI Auto Reframe", "Analyzing subject composition for $targetAspect with Gemini Vision...")
            val frame = mediaImportEngine.extractFrameBitmap(clip.mediaPath, clip.sourceTrimStartMs, clip.isImage)
            if (frame == null) {
                _aiTaskState.value = AiTaskState.Error("AI Auto Reframe", "Could not extract video frame.")
                return@launch
            }
            val res = aiStudioRepository.analyzeAutoReframe(frame, targetAspect)
            frame.recycle()
            res.onSuccess { rec ->
                mutateProject { proj ->
                    proj.copy(
                        aspectRatio = targetAspect,
                        clips = proj.clips.map { c ->
                            if (c.id == clip.id) c.copy(scale = rec.scale, offsetX = rec.offsetX, offsetY = rec.offsetY) else c
                        }
                    )
                }
                _aiTaskState.value = AiTaskState.Success(
                    "AI Auto Reframe",
                    "Reframed to $targetAspect (scale ${"%.2f".format(rec.scale)}x). ${rec.reasoning}"
                )
            }.onFailure {
                _aiTaskState.value = AiTaskState.Error("AI Auto Reframe", it.localizedMessage ?: "Reframe failed.")
            }
        }
    }

    fun runAiBeatSync() {
        viewModelScope.launch {
            val audioClip = _project.value.clips.firstOrNull {
                (it.trackType == TrackType.AUDIO.name || it.trackType == TrackType.VIDEO.name) && it.mediaPath.isNotBlank()
            }
            if (audioClip == null) {
                _aiTaskState.value = AiTaskState.Error("AI Beat Sync", "Add an audio track or video with sound first.")
                return@launch
            }
            _aiTaskState.value = AiTaskState.Running("AI Beat Sync", "Decoding PCM audio energy onsets in '${audioClip.title}'...")
            val analysis = mediaImportEngine.analyzeAudioWaveform(audioClip.mediaPath, audioClip.durationMs)
            mutateProject { proj ->
                proj.copy(clips = proj.clips.map { c ->
                    if (c.id == audioClip.id) c.copy(
                        audio = c.audio.copy(
                            waveformPeaks = analysis.waveformPeaks,
                            beatMarkersMs = analysis.beatMarkersMs
                        )
                    ) else c
                })
            }
            _aiTaskState.value = AiTaskState.Success(
                "AI Beat Sync",
                "Detected ${analysis.beatMarkersMs.size} real audio beat marker(s) on '${audioClip.title}'."
            )
        }
    }

    fun runAiSmartCut() {
        viewModelScope.launch {
            val clip = getSelectedClip()?.takeIf { it.mediaPath.isNotBlank() }
                ?: _project.value.clips.firstOrNull { it.mediaPath.isNotBlank() }
            if (clip == null) {
                _aiTaskState.value = AiTaskState.Error("AI Smart Cut", "Import a clip to analyze pauses and pacing.")
                return@launch
            }
            _aiTaskState.value = AiTaskState.Running("AI Smart Cut", "Detecting silent pauses & generating Gemini pacing plan...")
            val analysis = mediaImportEngine.analyzeAudioWaveform(clip.mediaPath, clip.durationMs)
            val advice = aiStudioRepository.analyzeSmartCutAdvice(
                clipTitle = clip.title,
                durationMs = clip.durationMs,
                silentSegmentsCount = analysis.silentSegmentsMs.size
            ).getOrElse { "Tightened clip intro and removed silent lead-in." }

            if (analysis.silentSegmentsMs.isNotEmpty()) {
                val firstSilence = analysis.silentSegmentsMs.first()
                if (firstSilence.first == 0L && firstSilence.second < clip.durationMs - 600L) {
                    mutateProject { proj ->
                        proj.copy(clips = proj.clips.map { c ->
                            if (c.id == clip.id) c.copy(
                                sourceTrimStartMs = c.sourceTrimStartMs + firstSilence.second,
                                durationMs = (c.durationMs - firstSilence.second).coerceAtLeast(500L)
                            ) else c
                        })
                    }
                }
            }
            _aiTaskState.value = AiTaskState.Success(
                "AI Smart Cut",
                "Found ${analysis.silentSegmentsMs.size} quiet segment(s). $advice"
            )
        }
    }

    fun runAiAudioDsp(isVoiceEnhance: Boolean) {
        val tool = if (isVoiceEnhance) "AI Voice Enhancement" else "AI Noise Removal"
        val clip = getSelectedClip() ?: _project.value.clips.firstOrNull {
            it.trackType == TrackType.AUDIO.name || it.trackType == TrackType.VIDEO.name
        }
        if (clip == null) {
            _aiTaskState.value = AiTaskState.Error(tool, "Add a video or audio clip first.")
            return
        }
        mutateProject { proj ->
            proj.copy(clips = proj.clips.map { c ->
                if (c.id == clip.id) {
                    if (isVoiceEnhance) {
                        c.copy(audio = c.audio.copy(eqBassDb = -2f, eqMidDb = 4.5f, eqTrebleDb = 2.5f, volume = 1.15f))
                    } else {
                        c.copy(audio = c.audio.copy(noiseReduction = 0.75f, eqBassDb = -4f))
                    }
                } else c
            })
        }
        _aiTaskState.value = AiTaskState.Success(
            tool,
            if (isVoiceEnhance) "Applied broadcast vocal EQ (+4.5dB presence, +2.5dB clarity) to '${clip.title}'. Cloud neural voice isolation requires an external audio API."
            else "Applied 75% noise-gate & low-cut DSP filter to '${clip.title}'. Neural cloud spectral denoising requires an external audio API."
        )
    }

    fun reportUnavailableAiFeature(toolName: String, reason: String) {
        _aiTaskState.value = AiTaskState.Unavailable(toolName, reason)
    }

    private val _loadingTask = MutableStateFlow(CinematicLoadingTask())
    val loadingTask: StateFlow<CinematicLoadingTask> = _loadingTask.asStateFlow()

    private var activeTemplateJob: Job? = null

    fun cancelActiveLoadingTask() {
        activeTemplateJob?.cancel()
        activeTemplateJob = null
        _loadingTask.value = CinematicLoadingTask()
        showStatus("Operation cancelled.")
    }

    /**
     * Applies any RK DaVinci multi-track template directly onto the currently open project,
     * appending replaceable video slots, synchronized transitions, stacked effects,
     * editable text overlays, audio bed, and color preset with real measured progress.
     */
    fun applyTemplateToCurrentProject(template: StudioTemplateDefinition) {
        activeTemplateJob?.cancel()
        activeTemplateJob = viewModelScope.launch {
            TemplatesRegistry.recordUsage(template.id)
            val totalSteps = template.mediaSlots.size + 2
            var doneSteps = 0
            _loadingTask.value = CinematicLoadingTask(
                active = true,
                title = "Applying '${template.title}'",
                subtitle = "Building ${template.mediaSlots.size} editable slots onto current timeline...",
                progress = 0f,
                previewKind = LoadingPreviewKind.TEMPLATE_REEL,
                cancellable = true
            )
            try {
                val cur = _project.value
                val v1 = cur.tracks.firstOrNull { it.type == TrackType.VIDEO.name }
                    ?: TimelineTrack(name = "Video 1", type = TrackType.VIDEO.name)
                val t1 = cur.tracks.firstOrNull { it.type == TrackType.TEXT.name }
                    ?: TimelineTrack(name = "Text 1", type = TrackType.TEXT.name)
                val a1 = cur.tracks.firstOrNull { it.type == TrackType.AUDIO.name }
                    ?: TimelineTrack(name = "Audio 1", type = TrackType.AUDIO.name)

                val baseOffsetMs = cur.clips
                    .filter { it.trackId == v1.id }
                    .maxOfOrNull { it.startMs + it.durationMs } ?: 0L

                val (w, h) = when (template.aspectRatio) {
                    AspectRatioOption.LANDSCAPE_16_9 -> 1280 to 720
                    AspectRatioOption.SQUARE_1_1 -> 720 to 720
                    AspectRatioOption.SOCIAL_4_5 -> 720 to 900
                    else -> 720 to 1280
                }
                val transitionDef = TransitionsRegistry.findById(template.transitionId)
                    ?: TransitionsRegistry.transitions.value.first()
                val appliedEffects = template.effectIds.mapNotNull { eid ->
                    EffectsRegistry.findById(eid)?.let { def ->
                        AppliedEffectInstance(
                            effectId = def.id,
                            name = def.name,
                            category = def.category.name,
                            intensity = def.defaultIntensity
                        )
                    }
                }

                val newClips = mutableListOf<TimelineClip>()
                var cursorMs = baseOffsetMs
                template.mediaSlots.forEachIndexed { idx, slot ->
                    _loadingTask.value = _loadingTask.value.copy(
                        subtitle = "Generating slot ${idx + 1}/${template.mediaSlots.size}: ${slot.label}",
                        progress = doneSteps.toFloat() / totalSteps.toFloat()
                    )
                    val mp4 = mediaImportEngine.synthesizeStockClipMp4(
                        projectId = cur.id,
                        title = slot.label,
                        colorStart = slot.colorStart,
                        colorEnd = slot.colorEnd,
                        accentColor = slot.accent,
                        durationSec = slot.durationSec,
                        width = w,
                        height = h
                    )
                    val videoClip = mediaImportEngine.buildVideoClipFromFile(
                        file = mp4,
                        title = "${template.title.take(12)} • ${slot.label}",
                        projectId = cur.id,
                        trackId = v1.id,
                        startMs = cursorMs
                    ).copy(
                        transitionIn = if (idx == 0 && baseOffsetMs == 0L) TransitionType.FADE.name else transitionDef.id,
                        transitionId = if (idx == 0 && baseOffsetMs == 0L) "fade" else transitionDef.id,
                        transitionDurationMs = transitionDef.defaultDurationMs,
                        transitionDirection = transitionDef.defaultDirection.name,
                        effectsStack = appliedEffects
                    )
                    newClips.add(videoClip)
                    cursorMs += videoClip.durationMs
                    doneSteps++
                    _loadingTask.value = _loadingTask.value.copy(
                        progress = doneSteps.toFloat() / totalSteps.toFloat()
                    )
                }

                val addedSpanMs = (cursorMs - baseOffsetMs).coerceAtLeast(2000L)
                _loadingTask.value = _loadingTask.value.copy(
                    subtitle = "Generating audio track (${template.audioPreset})...",
                    progress = doneSteps.toFloat() / totalSteps.toFloat()
                )
                val sfxFile = mediaImportEngine.synthesizeSfxWav(
                    projectId = cur.id,
                    preset = template.audioPreset,
                    durationSec = (addedSpanMs / 1000f).coerceAtLeast(2f)
                )
                val audioClip = mediaImportEngine.buildAudioClipFromFile(
                    file = sfxFile,
                    title = template.audioPreset,
                    trackId = a1.id,
                    startMs = baseOffsetMs
                )
                newClips.add(audioClip)
                doneSteps++

                _loadingTask.value = _loadingTask.value.copy(
                    subtitle = "Adding ${template.textOverlays.size} editable text layer(s)...",
                    progress = doneSteps.toFloat() / totalSteps.toFloat()
                )
                template.textOverlays.forEach { textSlot ->
                    val startAt = baseOffsetMs + textSlot.startMs.coerceIn(0L, (addedSpanMs - 500L).coerceAtLeast(0L))
                    val dur = textSlot.durationMs.coerceIn(1000L, (baseOffsetMs + addedSpanMs - startAt).coerceAtLeast(1000L))
                    newClips.add(
                        TimelineClip(
                            trackId = t1.id,
                            trackType = TrackType.TEXT.name,
                            title = textSlot.label,
                            startMs = startAt,
                            durationMs = dur,
                            sourceDurationMs = dur,
                            offsetY = (textSlot.positionY - 0.5f) * 0.8f,
                            textStyle = TextStyleData(
                                content = textSlot.defaultText,
                                presetName = textSlot.presetName,
                                fontSizeSp = textSlot.fontSizeSp,
                                animation = textSlot.animation.name
                            )
                        )
                    )
                }

                mutateProject { proj ->
                    val updatedTracks = proj.tracks.toMutableList()
                    if (updatedTracks.none { it.id == v1.id }) updatedTracks.add(v1)
                    if (updatedTracks.none { it.id == t1.id }) updatedTracks.add(t1)
                    if (updatedTracks.none { it.id == a1.id }) updatedTracks.add(a1)
                    proj.copy(
                        tracks = updatedTracks,
                        clips = proj.clips + newClips,
                        colorGrade = proj.colorGrade.copy(presetName = template.colorPreset)
                    )
                }
                _selectedClipId.value = newClips.firstOrNull { it.trackType == TrackType.VIDEO.name }?.id
                _playheadMs.value = baseOffsetMs
                showStatus("Applied template '${template.title}' (${template.mediaSlots.size} slots + ${template.textOverlays.size} titles).")
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                Log.e(TAG, "Failed applying template to current project", e)
                showStatus("Could not apply template: ${e.localizedMessage ?: "Error"}")
            } finally {
                _loadingTask.value = CinematicLoadingTask()
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        voiceoverRecorder.release()
        playbackJob?.cancel()
        autoSaveJob?.cancel()
        activeTemplateJob?.cancel()
    }

    companion object {
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY]) as RKeidtApp
                val c = app.container
                EditorViewModel(
                    projectRepository = c.projectRepository,
                    cloudProjectsRepository = c.cloudProjectsRepository,
                    settingsRepository = c.settingsRepository,
                    mediaImportEngine = c.mediaImportEngine,
                    realExportEngine = c.realExportEngine,
                    aiStudioRepository = c.aiStudioRepository,
                    networkMonitor = c.networkMonitor,
                    appFilesDir = app.filesDir
                )
            }
        }
    }
}
