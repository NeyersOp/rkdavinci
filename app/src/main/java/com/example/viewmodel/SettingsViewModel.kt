package com.example.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.RKeidtApp
import com.example.data.network.NetworkMonitor
import com.example.data.preferences.EditorSettings
import com.example.data.preferences.SettingsRepository
import com.example.ui.editor.NavBarPosition
import com.example.ui.editor.SavedWorkspaceLayout
import com.example.ui.editor.SidePanelSide
import com.example.ui.editor.ToolbarPosition
import com.example.startup.StartupPerformanceMonitor
import com.example.startup.monotonicNowMs
import com.example.ui.editor.WorkspaceLayoutPreset
import com.example.ui.editor.WorkspaceLayoutPresetEngine
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

class SettingsViewModel(
    private val repository: SettingsRepository,
    private val networkMonitor: NetworkMonitor
) : ViewModel() {

    private val _isSettingsLoaded = MutableStateFlow(false)
    val isSettingsLoaded: StateFlow<Boolean> = _isSettingsLoaded.asStateFlow()

    val settings: StateFlow<EditorSettings> = repository.settingsFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, EditorSettings())

    val isOnline: StateFlow<Boolean> = networkMonitor.isOnline
    val forceOfflineMode: StateFlow<Boolean> = networkMonitor.forceOfflineMode

    private val _cacheBytes = MutableStateFlow(0L)
    val cacheBytes: StateFlow<Long> = _cacheBytes.asStateFlow()

    private val _mediaBytes = MutableStateFlow(0L)
    val mediaBytes: StateFlow<Long> = _mediaBytes.asStateFlow()

    private val _feedback = MutableStateFlow<String?>(null)
    val feedback: StateFlow<String?> = _feedback.asStateFlow()

    init {
        val startMs = monotonicNowMs()
        viewModelScope.launch {
            // Bounded startup hydration: guaranteed to mark settings ready even if DataStore stalls
            withTimeoutOrNull(1_500L) {
                repository.settingsFlow.first()
            }
            if (!_isSettingsLoaded.value) {
                _isSettingsLoaded.value = true
                StartupPerformanceMonitor.recordSettingsLoaded(monotonicNowMs() - startMs)
            }
        }
        // NOTE: Storage directory walk (refreshStorageStats) is intentionally deferred to SettingsScreen on-demand
        // so cold startup NEVER performs recursive filesystem I/O.
    }

    fun refreshStorageStats() {
        viewModelScope.launch {
            _cacheBytes.value = repository.calculateCacheBytes()
            _mediaBytes.value = repository.calculateMediaStorageBytes()
        }
    }

    fun clearFeedback() {
        _feedback.value = null
    }

    fun setDefaultResolution(res: String) = viewModelScope.launch { repository.setDefaultResolution(res) }
    fun setDefaultFrameRate(fps: Int) = viewModelScope.launch { repository.setDefaultFrameRate(fps) }
    fun setPreviewQuality(q: String) = viewModelScope.launch { repository.setPreviewQuality(q) }
    fun setHardwareAcceleration(enabled: Boolean) = viewModelScope.launch { repository.setHardwareAcceleration(enabled) }
    fun setProxyEditing(enabled: Boolean) = viewModelScope.launch { repository.setProxyEditing(enabled) }
    fun setBatteryAwareExport(enabled: Boolean) = viewModelScope.launch { repository.setBatteryAwareExport(enabled) }
    fun setNeonGlowBorders(enabled: Boolean) = viewModelScope.launch { repository.setNeonGlowBorders(enabled) }
    fun setAppSoundsEnabled(enabled: Boolean) = viewModelScope.launch { repository.setAppSoundsEnabled(enabled) }
    fun setPreviewCacheLimitMb(limitMb: Int) = viewModelScope.launch {
        repository.setPreviewCacheLimitMb(limitMb)
        _feedback.value = "Preview cache limit updated to ${limitMb.coerceIn(25, 500)} MB."
    }
    fun setLanguage(lang: String) = viewModelScope.launch { repository.setLanguage(lang) }
    fun setExportCodecDefault(codec: String) = viewModelScope.launch { repository.setExportCodecDefault(codec) }

    // Responsive UI Scaling & Layout Customization
    fun setUiScale(scale: Float) = viewModelScope.launch { repository.setUiScale(scale) }
    fun setUiDensity(density: String) = viewModelScope.launch { repository.setUiDensity(density) }
    fun setPreviewWeight(weight: Float) = viewModelScope.launch { repository.setPreviewWeight(weight) }
    fun setTimelineHeightFactor(factor: Float) = viewModelScope.launch { repository.setTimelineHeightFactor(factor) }
    fun setLeftPanelWeight(weight: Float) = viewModelScope.launch { repository.setLeftPanelWeight(weight) }
    fun setInspectorWeight(weight: Float) = viewModelScope.launch { repository.setInspectorWeight(weight) }
    fun setSidebarWidthDp(widthDp: Int) = viewModelScope.launch { repository.setSidebarWidthDp(widthDp) }
    fun setShowTopUndoRedo(show: Boolean) = viewModelScope.launch { repository.setShowTopUndoRedo(show) }
    fun setShowOrientationChip(show: Boolean) = viewModelScope.launch { repository.setShowOrientationChip(show) }
    fun setShowFloatingWindowBar(show: Boolean) = viewModelScope.launch { repository.setShowFloatingWindowBar(show) }
    fun setToolbarPosition(position: String) = viewModelScope.launch {
        repository.setToolbarPosition(runCatching { ToolbarPosition.valueOf(position) }.getOrDefault(ToolbarPosition.BOTTOM))
    }
    fun setSidePanelSide(side: String) = viewModelScope.launch {
        repository.setSidePanelSide(runCatching { SidePanelSide.valueOf(side) }.getOrDefault(SidePanelSide.LEFT))
    }
    fun setNavBarPosition(position: String) = viewModelScope.launch {
        repository.setNavBarPosition(runCatching { NavBarPosition.valueOf(position) }.getOrDefault(NavBarPosition.BOTTOM))
    }
    fun setShowSidebar(show: Boolean) = viewModelScope.launch { repository.setShowSidebar(show) }
    fun setShowInspector(show: Boolean) = viewModelScope.launch { repository.setShowInspector(show) }
    fun setShowMediaBrowser(show: Boolean) = viewModelScope.launch { repository.setShowMediaBrowser(show) }
    fun setShowTimeline(show: Boolean) = viewModelScope.launch { repository.setShowTimeline(show) }
    fun setShowToolbar(show: Boolean) = viewModelScope.launch { repository.setShowToolbar(show) }
    fun setCustomWorkspaceName(name: String) = viewModelScope.launch { repository.setCustomWorkspaceName(name) }
    fun saveFloatingWindowsJson(json: String) = viewModelScope.launch { repository.saveFloatingWindowsJson(json) }

    fun applyLayoutPreset(preset: WorkspaceLayoutPreset) {
        viewModelScope.launch {
            repository.applyLayoutPreset(preset)
            _feedback.value = "Applied '${preset.label}' workspace preset."
        }
    }

    fun saveCustomLayout(floatingWindowsJson: String, customName: String = settings.value.customWorkspaceName) {
        viewModelScope.launch {
            val s = settings.value
            val cleanName = customName.trim().ifBlank { "My Custom Workspace" }
            val snapshot = SavedWorkspaceLayout(
                presetName = WorkspaceLayoutPreset.CUSTOM.name,
                customName = cleanName,
                uiScale = s.uiScale,
                uiDensity = s.uiDensity,
                previewWeight = s.previewWeight,
                timelineHeightFactor = s.timelineHeightFactor,
                leftPanelWeight = s.leftPanelWeight,
                inspectorWeight = s.inspectorWeight,
                sidebarWidthDp = s.sidebarWidthDp,
                toolbarPosition = s.toolbarPosition,
                sidePanelSide = s.sidePanelSide,
                navBarPosition = s.navBarPosition,
                showSidebar = s.showSidebar,
                showInspector = s.showInspector,
                showMediaBrowser = s.showMediaBrowser,
                showTimeline = s.showTimeline,
                showToolbar = s.showToolbar,
                floatingWindowsJson = floatingWindowsJson
            )
            val json = WorkspaceLayoutPresetEngine.serializeLayout(snapshot)
            repository.saveCustomLayoutJson(json, cleanName)
            _feedback.value = "Saved Custom Workspace '$cleanName'."
        }
    }

    fun loadSavedCustomLayout(): SavedWorkspaceLayout? {
        val raw = settings.value.savedCustomLayoutJson
        val parsed = WorkspaceLayoutPresetEngine.deserializeLayout(raw) ?: run {
            _feedback.value = "No saved custom layout found yet."
            return null
        }
        viewModelScope.launch {
            repository.applySavedLayout(parsed, updateFloatingWindows = true)
            _feedback.value = "Loaded Custom Workspace '${parsed.customName}'."
        }
        return parsed
    }

    fun restorePreviousLayout(onRestored: (SavedWorkspaceLayout) -> Unit = {}) {
        viewModelScope.launch {
            val restored = repository.restorePreviousLayout()
            if (restored != null) {
                onRestored(restored)
                _feedback.value = "Restored previous layout."
            } else {
                _feedback.value = "No previous layout snapshot available."
            }
        }
    }

    fun setForceOfflineMode(offline: Boolean) {
        networkMonitor.setForceOfflineMode(offline)
        viewModelScope.launch { repository.setOfflineModePreferred(offline) }
        _feedback.value = if (offline) "Offline Studio Mode enabled." else "Online Mode enabled."
    }

    fun resetLayoutDefaults() {
        viewModelScope.launch {
            repository.resetLayoutDefaults()
            _feedback.value = "Workspace layout & UI scaling reset to defaults."
        }
    }

    fun startGuestSession() {
        viewModelScope.launch {
            repository.startGuestSession()
        }
    }

    fun exitGuestSession() {
        viewModelScope.launch {
            repository.exitGuestSession()
        }
    }

    fun completeGuestToGoogleLink() {
        viewModelScope.launch {
            repository.completeGuestToGoogleLink()
        }
    }

    fun showFeedback(message: String) {
        _feedback.value = message
    }

    fun clearCache(context: android.content.Context? = null) {
        viewModelScope.launch {
            context?.let { com.example.media.PreviewCacheManager.clearAll(it) }
            _cacheBytes.value = repository.clearCache()
            _feedback.value = "Preview & thumbnail cache cleared."
        }
    }

    companion object {
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY]) as RKeidtApp
                SettingsViewModel(app.container.settingsRepository, app.container.networkMonitor)
            }
        }
    }
}
