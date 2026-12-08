package com.example.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.PreviewQuality
import com.example.model.ResolutionPreset
import com.example.ui.editor.NavBarPosition
import com.example.ui.editor.SavedWorkspaceLayout
import com.example.ui.editor.SidePanelSide
import com.example.ui.editor.ToolbarPosition
import com.example.ui.editor.WorkspaceLayoutPreset
import com.example.ui.editor.WorkspaceLayoutPresetEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException

private val Context.rkeidtDataStore: DataStore<Preferences> by preferencesDataStore(name = "rkeidt_settings")

data class EditorSettings(
    val defaultResolution: String = ResolutionPreset.P1080.label,
    val defaultFrameRate: Int = 30,
    val previewQuality: String = PreviewQuality.BALANCED.label,
    val hardwareAcceleration: Boolean = true,
    val proxyEditing: Boolean = false,
    val batteryAwareExport: Boolean = true,
    val autoSaveSeconds: Int = 5,
    val neonGlowBorders: Boolean = true,
    val language: String = "English",
    val exportCodecDefault: String = "H.264",
    // Responsive UI Scaling & Layout Customization
    val uiScale: Float = 1.0f, // 0.70f .. 1.40f
    val uiDensity: String = "Standard", // Compact, Standard, Comfortable
    val previewWeight: Float = 0.42f, // 0.28f .. 0.60f
    val timelineHeightFactor: Float = 0.46f, // 0.32f .. 0.66f
    val leftPanelWeight: Float = 0.28f, // 0.20f .. 0.38f
    val inspectorWeight: Float = 0.28f, // 0.20f .. 0.40f
    val sidebarWidthDp: Int = 66, // 54 .. 84
    val showTopUndoRedo: Boolean = true,
    val showOrientationChip: Boolean = true,
    val showFloatingWindowBar: Boolean = true,
    // Full Customize Layout Controls
    val toolbarPosition: String = ToolbarPosition.BOTTOM.name,
    val sidePanelSide: String = SidePanelSide.LEFT.name,
    val navBarPosition: String = NavBarPosition.BOTTOM.name,
    val showSidebar: Boolean = true,
    val showInspector: Boolean = true,
    val showMediaBrowser: Boolean = true,
    val showTimeline: Boolean = true,
    val showToolbar: Boolean = true,
    val customWorkspaceName: String = "My Custom Studio",
    val previousLayoutJson: String = "",
    // Offline & Workspace Persistence
    val offlineModePreferred: Boolean = false,
    val floatingWindowsJson: String = "",
    val activeLayoutPreset: String = WorkspaceLayoutPreset.STANDARD_MOBILE.name,
    val savedCustomLayoutJson: String = "",
    // Persistent Guest Session & Client-Side Guest AI Quota
    val guestSessionActive: Boolean = false,
    val guestId: String = "",
    val guestCreatedAtMs: Long = 0L,
    val guestAiDailyCount: Int = 0,
    val guestAiQuotaDay: String = "",
    val guestAiLastCallMs: Long = 0L,
    val linkedFromGuestId: String = "",
    // Audio & Preview Cache Controls
    val appSoundsEnabled: Boolean = false, // Default strictly silent
    val previewCacheLimitMb: Int = 100 // 25 .. 500 MB
)

class SettingsRepository(private val context: Context) {
    private object Keys {
        val DEFAULT_RESOLUTION = stringPreferencesKey("default_resolution")
        val DEFAULT_FPS = intPreferencesKey("default_fps")
        val PREVIEW_QUALITY = stringPreferencesKey("preview_quality")
        val HARDWARE_ACCEL = booleanPreferencesKey("hardware_accel")
        val PROXY_EDITING = booleanPreferencesKey("proxy_editing")
        val BATTERY_AWARE = booleanPreferencesKey("battery_aware")
        val AUTO_SAVE_SEC = intPreferencesKey("auto_save_sec")
        val NEON_GLOW = booleanPreferencesKey("neon_glow")
        val LANGUAGE = stringPreferencesKey("language")
        val EXPORT_CODEC = stringPreferencesKey("export_codec")
        val UI_SCALE = floatPreferencesKey("ui_scale")
        val UI_DENSITY = stringPreferencesKey("ui_density")
        val PREVIEW_WEIGHT = floatPreferencesKey("preview_weight")
        val TIMELINE_HEIGHT_FACTOR = floatPreferencesKey("timeline_height_factor")
        val LEFT_PANEL_WEIGHT = floatPreferencesKey("left_panel_weight")
        val INSPECTOR_WEIGHT = floatPreferencesKey("inspector_weight")
        val SIDEBAR_WIDTH_DP = intPreferencesKey("sidebar_width_dp")
        val SHOW_TOP_UNDO_REDO = booleanPreferencesKey("show_top_undo_redo")
        val SHOW_ORIENTATION_CHIP = booleanPreferencesKey("show_orientation_chip")
        val SHOW_FLOATING_BAR = booleanPreferencesKey("show_floating_bar")
        val TOOLBAR_POSITION = stringPreferencesKey("toolbar_position")
        val SIDE_PANEL_SIDE = stringPreferencesKey("side_panel_side")
        val NAV_BAR_POSITION = stringPreferencesKey("nav_bar_position")
        val SHOW_SIDEBAR = booleanPreferencesKey("show_sidebar")
        val SHOW_INSPECTOR = booleanPreferencesKey("show_inspector")
        val SHOW_MEDIA_BROWSER = booleanPreferencesKey("show_media_browser")
        val SHOW_TIMELINE = booleanPreferencesKey("show_timeline")
        val SHOW_TOOLBAR = booleanPreferencesKey("show_toolbar")
        val CUSTOM_WORKSPACE_NAME = stringPreferencesKey("custom_workspace_name")
        val PREVIOUS_LAYOUT_JSON = stringPreferencesKey("previous_layout_json")
        val OFFLINE_MODE_PREFERRED = booleanPreferencesKey("offline_mode_preferred")
        val FLOATING_WINDOWS_JSON = stringPreferencesKey("floating_windows_json")
        val ACTIVE_LAYOUT_PRESET = stringPreferencesKey("active_layout_preset")
        val SAVED_CUSTOM_LAYOUT_JSON = stringPreferencesKey("saved_custom_layout_json")
        val GUEST_SESSION_ACTIVE = booleanPreferencesKey("guest_session_active")
        val GUEST_ID = stringPreferencesKey("guest_id")
        val GUEST_CREATED_AT_MS = androidx.datastore.preferences.core.longPreferencesKey("guest_created_at_ms")
        val GUEST_AI_DAILY_COUNT = intPreferencesKey("guest_ai_daily_count")
        val GUEST_AI_QUOTA_DAY = stringPreferencesKey("guest_ai_quota_day")
        val GUEST_AI_LAST_CALL_MS = androidx.datastore.preferences.core.longPreferencesKey("guest_ai_last_call_ms")
        val LINKED_FROM_GUEST_ID = stringPreferencesKey("linked_from_guest_id")
        val APP_SOUNDS_ENABLED = booleanPreferencesKey("app_sounds_enabled")
        val PREVIEW_CACHE_LIMIT_MB = intPreferencesKey("preview_cache_limit_mb")
    }

    val settingsFlow: Flow<EditorSettings> = context.rkeidtDataStore.data
        .catch { err ->
            if (err is IOException) {
                emit(emptyPreferences())
            } else {
                emit(emptyPreferences())
            }
        }
        .map { prefs ->
        EditorSettings(
            defaultResolution = prefs[Keys.DEFAULT_RESOLUTION] ?: ResolutionPreset.P1080.label,
            defaultFrameRate = prefs[Keys.DEFAULT_FPS] ?: 30,
            previewQuality = prefs[Keys.PREVIEW_QUALITY] ?: PreviewQuality.BALANCED.label,
            hardwareAcceleration = prefs[Keys.HARDWARE_ACCEL] ?: true,
            proxyEditing = prefs[Keys.PROXY_EDITING] ?: false,
            batteryAwareExport = prefs[Keys.BATTERY_AWARE] ?: true,
            autoSaveSeconds = prefs[Keys.AUTO_SAVE_SEC] ?: 5,
            neonGlowBorders = prefs[Keys.NEON_GLOW] ?: true,
            language = prefs[Keys.LANGUAGE] ?: "English",
            exportCodecDefault = prefs[Keys.EXPORT_CODEC] ?: "H.264",
            uiScale = (prefs[Keys.UI_SCALE] ?: 1.0f).coerceIn(0.70f, 1.40f),
            uiDensity = prefs[Keys.UI_DENSITY] ?: "Standard",
            previewWeight = (prefs[Keys.PREVIEW_WEIGHT] ?: 0.42f).coerceIn(0.28f, 0.60f),
            timelineHeightFactor = (prefs[Keys.TIMELINE_HEIGHT_FACTOR] ?: 0.46f).coerceIn(0.32f, 0.66f),
            leftPanelWeight = (prefs[Keys.LEFT_PANEL_WEIGHT] ?: 0.28f).coerceIn(0.20f, 0.38f),
            inspectorWeight = (prefs[Keys.INSPECTOR_WEIGHT] ?: 0.28f).coerceIn(0.20f, 0.40f),
            sidebarWidthDp = (prefs[Keys.SIDEBAR_WIDTH_DP] ?: 66).coerceIn(54, 84),
            showTopUndoRedo = prefs[Keys.SHOW_TOP_UNDO_REDO] ?: true,
            showOrientationChip = prefs[Keys.SHOW_ORIENTATION_CHIP] ?: true,
            showFloatingWindowBar = prefs[Keys.SHOW_FLOATING_BAR] ?: true,
            toolbarPosition = prefs[Keys.TOOLBAR_POSITION] ?: ToolbarPosition.BOTTOM.name,
            sidePanelSide = prefs[Keys.SIDE_PANEL_SIDE] ?: SidePanelSide.LEFT.name,
            navBarPosition = prefs[Keys.NAV_BAR_POSITION] ?: NavBarPosition.BOTTOM.name,
            showSidebar = prefs[Keys.SHOW_SIDEBAR] ?: true,
            showInspector = prefs[Keys.SHOW_INSPECTOR] ?: true,
            showMediaBrowser = prefs[Keys.SHOW_MEDIA_BROWSER] ?: true,
            showTimeline = prefs[Keys.SHOW_TIMELINE] ?: true,
            showToolbar = prefs[Keys.SHOW_TOOLBAR] ?: true,
            customWorkspaceName = prefs[Keys.CUSTOM_WORKSPACE_NAME] ?: "My Custom Studio",
            previousLayoutJson = prefs[Keys.PREVIOUS_LAYOUT_JSON] ?: "",
            offlineModePreferred = prefs[Keys.OFFLINE_MODE_PREFERRED] ?: false,
            floatingWindowsJson = prefs[Keys.FLOATING_WINDOWS_JSON] ?: "",
            activeLayoutPreset = prefs[Keys.ACTIVE_LAYOUT_PRESET] ?: WorkspaceLayoutPreset.STANDARD_MOBILE.name,
            savedCustomLayoutJson = prefs[Keys.SAVED_CUSTOM_LAYOUT_JSON] ?: "",
            guestSessionActive = prefs[Keys.GUEST_SESSION_ACTIVE] ?: false,
            guestId = prefs[Keys.GUEST_ID] ?: "",
            guestCreatedAtMs = prefs[Keys.GUEST_CREATED_AT_MS] ?: 0L,
            guestAiDailyCount = prefs[Keys.GUEST_AI_DAILY_COUNT] ?: 0,
            guestAiQuotaDay = prefs[Keys.GUEST_AI_QUOTA_DAY] ?: "",
            guestAiLastCallMs = prefs[Keys.GUEST_AI_LAST_CALL_MS] ?: 0L,
            linkedFromGuestId = prefs[Keys.LINKED_FROM_GUEST_ID] ?: "",
            appSoundsEnabled = prefs[Keys.APP_SOUNDS_ENABLED] ?: false,
            previewCacheLimitMb = (prefs[Keys.PREVIEW_CACHE_LIMIT_MB] ?: 100).coerceIn(25, 500)
        )
    }

    suspend fun setDefaultResolution(res: String) {
        context.rkeidtDataStore.edit { it[Keys.DEFAULT_RESOLUTION] = res }
    }

    suspend fun setDefaultFrameRate(fps: Int) {
        context.rkeidtDataStore.edit { it[Keys.DEFAULT_FPS] = fps }
    }

    suspend fun setPreviewQuality(quality: String) {
        context.rkeidtDataStore.edit { it[Keys.PREVIEW_QUALITY] = quality }
    }

    suspend fun setHardwareAcceleration(enabled: Boolean) {
        context.rkeidtDataStore.edit { it[Keys.HARDWARE_ACCEL] = enabled }
    }

    suspend fun setProxyEditing(enabled: Boolean) {
        context.rkeidtDataStore.edit { it[Keys.PROXY_EDITING] = enabled }
    }

    suspend fun setBatteryAwareExport(enabled: Boolean) {
        context.rkeidtDataStore.edit { it[Keys.BATTERY_AWARE] = enabled }
    }

    suspend fun setNeonGlowBorders(enabled: Boolean) {
        context.rkeidtDataStore.edit { it[Keys.NEON_GLOW] = enabled }
    }

    suspend fun setAppSoundsEnabled(enabled: Boolean) {
        context.rkeidtDataStore.edit { it[Keys.APP_SOUNDS_ENABLED] = enabled }
    }

    suspend fun setPreviewCacheLimitMb(limitMb: Int) {
        context.rkeidtDataStore.edit { it[Keys.PREVIEW_CACHE_LIMIT_MB] = limitMb.coerceIn(25, 500) }
    }

    suspend fun setLanguage(language: String) {
        context.rkeidtDataStore.edit { it[Keys.LANGUAGE] = language }
    }

    suspend fun setExportCodecDefault(codec: String) {
        context.rkeidtDataStore.edit { it[Keys.EXPORT_CODEC] = codec }
    }

    suspend fun setUiScale(scale: Float) {
        context.rkeidtDataStore.edit { it[Keys.UI_SCALE] = scale.coerceIn(0.70f, 1.40f) }
    }

    suspend fun setUiDensity(density: String) {
        context.rkeidtDataStore.edit { it[Keys.UI_DENSITY] = density }
    }

    suspend fun setPreviewWeight(weight: Float) {
        context.rkeidtDataStore.edit { it[Keys.PREVIEW_WEIGHT] = weight.coerceIn(0.28f, 0.60f) }
    }

    suspend fun setTimelineHeightFactor(factor: Float) {
        context.rkeidtDataStore.edit { it[Keys.TIMELINE_HEIGHT_FACTOR] = factor.coerceIn(0.32f, 0.66f) }
    }

    suspend fun setLeftPanelWeight(weight: Float) {
        context.rkeidtDataStore.edit { it[Keys.LEFT_PANEL_WEIGHT] = weight.coerceIn(0.20f, 0.38f) }
    }

    suspend fun setInspectorWeight(weight: Float) {
        context.rkeidtDataStore.edit { it[Keys.INSPECTOR_WEIGHT] = weight.coerceIn(0.20f, 0.40f) }
    }

    suspend fun setSidebarWidthDp(widthDp: Int) {
        context.rkeidtDataStore.edit { it[Keys.SIDEBAR_WIDTH_DP] = widthDp.coerceIn(54, 84) }
    }

    suspend fun setShowTopUndoRedo(show: Boolean) {
        context.rkeidtDataStore.edit { it[Keys.SHOW_TOP_UNDO_REDO] = show }
    }

    suspend fun setShowOrientationChip(show: Boolean) {
        context.rkeidtDataStore.edit { it[Keys.SHOW_ORIENTATION_CHIP] = show }
    }

    suspend fun setShowFloatingWindowBar(show: Boolean) {
        context.rkeidtDataStore.edit { it[Keys.SHOW_FLOATING_BAR] = show }
    }

    suspend fun setToolbarPosition(pos: ToolbarPosition) {
        context.rkeidtDataStore.edit {
            it[Keys.TOOLBAR_POSITION] = pos.name
            it[Keys.ACTIVE_LAYOUT_PRESET] = WorkspaceLayoutPreset.CUSTOM.name
        }
    }

    suspend fun setSidePanelSide(side: SidePanelSide) {
        context.rkeidtDataStore.edit {
            it[Keys.SIDE_PANEL_SIDE] = side.name
            it[Keys.ACTIVE_LAYOUT_PRESET] = WorkspaceLayoutPreset.CUSTOM.name
        }
    }

    suspend fun setNavBarPosition(pos: NavBarPosition) {
        context.rkeidtDataStore.edit {
            it[Keys.NAV_BAR_POSITION] = pos.name
            it[Keys.ACTIVE_LAYOUT_PRESET] = WorkspaceLayoutPreset.CUSTOM.name
        }
    }

    suspend fun setShowSidebar(show: Boolean) {
        context.rkeidtDataStore.edit { it[Keys.SHOW_SIDEBAR] = show }
    }

    suspend fun setShowInspector(show: Boolean) {
        context.rkeidtDataStore.edit { it[Keys.SHOW_INSPECTOR] = show }
    }

    suspend fun setShowMediaBrowser(show: Boolean) {
        context.rkeidtDataStore.edit { it[Keys.SHOW_MEDIA_BROWSER] = show }
    }

    suspend fun setShowTimeline(show: Boolean) {
        context.rkeidtDataStore.edit { it[Keys.SHOW_TIMELINE] = show }
    }

    suspend fun setShowToolbar(show: Boolean) {
        context.rkeidtDataStore.edit { it[Keys.SHOW_TOOLBAR] = show }
    }

    suspend fun setCustomWorkspaceName(name: String) {
        val clean = name.trim().ifBlank { "My Custom Studio" }.take(32)
        context.rkeidtDataStore.edit { prefs ->
            prefs[Keys.CUSTOM_WORKSPACE_NAME] = clean
            val existing = WorkspaceLayoutPresetEngine.deserializeLayout(prefs[Keys.SAVED_CUSTOM_LAYOUT_JSON].orEmpty())
            if (existing != null) {
                prefs[Keys.SAVED_CUSTOM_LAYOUT_JSON] = WorkspaceLayoutPresetEngine.serializeLayout(existing.copy(customName = clean))
            }
        }
    }

    suspend fun setOfflineModePreferred(offline: Boolean) {
        context.rkeidtDataStore.edit { it[Keys.OFFLINE_MODE_PREFERRED] = offline }
    }

    suspend fun saveFloatingWindowsJson(json: String) {
        context.rkeidtDataStore.edit { it[Keys.FLOATING_WINDOWS_JSON] = json }
    }

    suspend fun applyLayoutPreset(preset: WorkspaceLayoutPreset) {
        val cfg = WorkspaceLayoutPresetEngine.presetConfig(preset)
        applySavedLayout(cfg, updateFloatingWindows = false)
    }

    suspend fun saveCustomLayoutJson(json: String, customName: String? = null) {
        context.rkeidtDataStore.edit {
            it[Keys.SAVED_CUSTOM_LAYOUT_JSON] = json
            it[Keys.ACTIVE_LAYOUT_PRESET] = WorkspaceLayoutPreset.CUSTOM.name
            if (!customName.isNullOrBlank()) {
                it[Keys.CUSTOM_WORKSPACE_NAME] = customName.trim().take(32)
            }
        }
    }

    suspend fun applySavedLayout(layout: SavedWorkspaceLayout, updateFloatingWindows: Boolean = true) {
        context.rkeidtDataStore.edit { prefs ->
            // Capture current layout before switching so "Restore Previous Layout" works!
            val prevSnapshot = SavedWorkspaceLayout(
                presetName = prefs[Keys.ACTIVE_LAYOUT_PRESET] ?: WorkspaceLayoutPreset.STANDARD_MOBILE.name,
                customName = prefs[Keys.CUSTOM_WORKSPACE_NAME] ?: "My Custom Studio",
                uiScale = (prefs[Keys.UI_SCALE] ?: 1.0f).coerceIn(0.70f, 1.40f),
                uiDensity = prefs[Keys.UI_DENSITY] ?: "Standard",
                previewWeight = (prefs[Keys.PREVIEW_WEIGHT] ?: 0.42f).coerceIn(0.28f, 0.60f),
                timelineHeightFactor = (prefs[Keys.TIMELINE_HEIGHT_FACTOR] ?: 0.46f).coerceIn(0.32f, 0.66f),
                leftPanelWeight = (prefs[Keys.LEFT_PANEL_WEIGHT] ?: 0.28f).coerceIn(0.20f, 0.38f),
                inspectorWeight = (prefs[Keys.INSPECTOR_WEIGHT] ?: 0.28f).coerceIn(0.20f, 0.40f),
                sidebarWidthDp = (prefs[Keys.SIDEBAR_WIDTH_DP] ?: 66).coerceIn(54, 84),
                toolbarPosition = prefs[Keys.TOOLBAR_POSITION] ?: ToolbarPosition.BOTTOM.name,
                sidePanelSide = prefs[Keys.SIDE_PANEL_SIDE] ?: SidePanelSide.LEFT.name,
                navBarPosition = prefs[Keys.NAV_BAR_POSITION] ?: NavBarPosition.BOTTOM.name,
                showSidebar = prefs[Keys.SHOW_SIDEBAR] ?: true,
                showInspector = prefs[Keys.SHOW_INSPECTOR] ?: true,
                showMediaBrowser = prefs[Keys.SHOW_MEDIA_BROWSER] ?: true,
                showTimeline = prefs[Keys.SHOW_TIMELINE] ?: true,
                showToolbar = prefs[Keys.SHOW_TOOLBAR] ?: true,
                floatingWindowsJson = prefs[Keys.FLOATING_WINDOWS_JSON] ?: ""
            )
            prefs[Keys.PREVIOUS_LAYOUT_JSON] = WorkspaceLayoutPresetEngine.serializeLayout(prevSnapshot)

            prefs[Keys.ACTIVE_LAYOUT_PRESET] = layout.presetName
            prefs[Keys.UI_SCALE] = layout.uiScale.coerceIn(0.70f, 1.40f)
            prefs[Keys.UI_DENSITY] = layout.uiDensity
            prefs[Keys.PREVIEW_WEIGHT] = layout.previewWeight.coerceIn(0.28f, 0.60f)
            prefs[Keys.TIMELINE_HEIGHT_FACTOR] = layout.timelineHeightFactor.coerceIn(0.32f, 0.66f)
            prefs[Keys.LEFT_PANEL_WEIGHT] = layout.leftPanelWeight.coerceIn(0.20f, 0.38f)
            prefs[Keys.INSPECTOR_WEIGHT] = layout.inspectorWeight.coerceIn(0.20f, 0.40f)
            prefs[Keys.SIDEBAR_WIDTH_DP] = layout.sidebarWidthDp.coerceIn(54, 84)
            prefs[Keys.TOOLBAR_POSITION] = layout.toolbarPosition
            prefs[Keys.SIDE_PANEL_SIDE] = layout.sidePanelSide
            prefs[Keys.NAV_BAR_POSITION] = layout.navBarPosition
            prefs[Keys.SHOW_SIDEBAR] = layout.showSidebar
            prefs[Keys.SHOW_INSPECTOR] = layout.showInspector
            prefs[Keys.SHOW_MEDIA_BROWSER] = layout.showMediaBrowser
            prefs[Keys.SHOW_TIMELINE] = layout.showTimeline
            prefs[Keys.SHOW_TOOLBAR] = layout.showToolbar
            if (updateFloatingWindows) {
                prefs[Keys.FLOATING_WINDOWS_JSON] = layout.floatingWindowsJson
            }
        }
    }

    suspend fun restorePreviousLayout(): SavedWorkspaceLayout? {
        var restored: SavedWorkspaceLayout? = null
        context.rkeidtDataStore.edit { prefs ->
            val raw = prefs[Keys.PREVIOUS_LAYOUT_JSON].orEmpty()
            val prev = WorkspaceLayoutPresetEngine.deserializeLayout(raw) ?: return@edit
            restored = prev
            prefs[Keys.ACTIVE_LAYOUT_PRESET] = prev.presetName
            prefs[Keys.UI_SCALE] = prev.uiScale.coerceIn(0.70f, 1.40f)
            prefs[Keys.UI_DENSITY] = prev.uiDensity
            prefs[Keys.PREVIEW_WEIGHT] = prev.previewWeight.coerceIn(0.28f, 0.60f)
            prefs[Keys.TIMELINE_HEIGHT_FACTOR] = prev.timelineHeightFactor.coerceIn(0.32f, 0.66f)
            prefs[Keys.LEFT_PANEL_WEIGHT] = prev.leftPanelWeight.coerceIn(0.20f, 0.38f)
            prefs[Keys.INSPECTOR_WEIGHT] = prev.inspectorWeight.coerceIn(0.20f, 0.40f)
            prefs[Keys.SIDEBAR_WIDTH_DP] = prev.sidebarWidthDp.coerceIn(54, 84)
            prefs[Keys.TOOLBAR_POSITION] = prev.toolbarPosition
            prefs[Keys.SIDE_PANEL_SIDE] = prev.sidePanelSide
            prefs[Keys.NAV_BAR_POSITION] = prev.navBarPosition
            prefs[Keys.SHOW_SIDEBAR] = prev.showSidebar
            prefs[Keys.SHOW_INSPECTOR] = prev.showInspector
            prefs[Keys.SHOW_MEDIA_BROWSER] = prev.showMediaBrowser
            prefs[Keys.SHOW_TIMELINE] = prev.showTimeline
            prefs[Keys.SHOW_TOOLBAR] = prev.showToolbar
            prefs[Keys.FLOATING_WINDOWS_JSON] = prev.floatingWindowsJson
        }
        return restored
    }

    /**
     * Starts or resumes a persistent local Guest session without deleting or overwriting
     * any existing local Room projects or editor preferences.
     */
    suspend fun startGuestSession(): String {
        var resolvedId = ""
        context.rkeidtDataStore.edit { prefs ->
            val existingId = prefs[Keys.GUEST_ID].orEmpty()
            resolvedId = if (existingId.startsWith(GuestSessionPolicy.GUEST_ID_PREFIX)) {
                existingId
            } else {
                GuestSessionPolicy.generateGuestId()
            }
            prefs[Keys.GUEST_ID] = resolvedId
            prefs[Keys.GUEST_SESSION_ACTIVE] = true
            if ((prefs[Keys.GUEST_CREATED_AT_MS] ?: 0L) == 0L) {
                prefs[Keys.GUEST_CREATED_AT_MS] = System.currentTimeMillis()
            }
        }
        return resolvedId
    }

    /**
     * Leaves the active Guest session (for returning to the login screen) while preserving
     * the guest ID, local projects, and all settings intact.
     */
    suspend fun exitGuestSession() {
        context.rkeidtDataStore.edit { prefs ->
            prefs[Keys.GUEST_SESSION_ACTIVE] = false
        }
    }

    /**
     * Transitions an active Guest session into a linked Google account session without
     * overwriting or deleting any local Room projects or DataStore preferences.
     */
    suspend fun completeGuestToGoogleLink() {
        context.rkeidtDataStore.edit { prefs ->
            val prevGuestId = prefs[Keys.GUEST_ID].orEmpty()
            if (prevGuestId.isNotBlank()) {
                prefs[Keys.LINKED_FROM_GUEST_ID] = prevGuestId
            }
            prefs[Keys.GUEST_SESSION_ACTIVE] = false
        }
    }

    /**
     * Evaluates and atomically consumes one client-side Guest Cloud AI quota slot.
     */
    suspend fun tryConsumeGuestCloudAiQuota(): GuestSessionPolicy.GuestAiQuotaDecision {
        var decision = GuestSessionPolicy.GuestAiQuotaDecision(
            allowed = true,
            remainingToday = GuestSessionPolicy.GUEST_DAILY_CLOUD_AI_LIMIT,
            nextDailyCount = 0,
            quotaDay = GuestSessionPolicy.utcDayStamp()
        )
        context.rkeidtDataStore.edit { prefs ->
            val nowMs = System.currentTimeMillis()
            val today = GuestSessionPolicy.utcDayStamp(nowMs)
            val evaluated = GuestSessionPolicy.evaluateCloudAiQuota(
                currentCount = prefs[Keys.GUEST_AI_DAILY_COUNT] ?: 0,
                savedDay = prefs[Keys.GUEST_AI_QUOTA_DAY].orEmpty(),
                todayDay = today,
                lastCallMs = prefs[Keys.GUEST_AI_LAST_CALL_MS] ?: 0L,
                nowMs = nowMs
            )
            decision = evaluated
            if (evaluated.allowed) {
                prefs[Keys.GUEST_AI_DAILY_COUNT] = evaluated.nextDailyCount
                prefs[Keys.GUEST_AI_QUOTA_DAY] = evaluated.quotaDay
                prefs[Keys.GUEST_AI_LAST_CALL_MS] = nowMs
            }
        }
        return decision
    }

    suspend fun resetLayoutDefaults() {
        applySavedLayout(WorkspaceLayoutPresetEngine.presetConfig(WorkspaceLayoutPreset.STANDARD_MOBILE), updateFloatingWindows = true)
        context.rkeidtDataStore.edit {
            it[Keys.SHOW_TOP_UNDO_REDO] = true
            it[Keys.SHOW_ORIENTATION_CHIP] = true
            it[Keys.SHOW_FLOATING_BAR] = true
            it[Keys.FLOATING_WINDOWS_JSON] = ""
        }
    }

    suspend fun calculateCacheBytes(): Long = withContext(Dispatchers.IO) {
        dirSize(context.cacheDir)
    }

    suspend fun calculateMediaStorageBytes(): Long = withContext(Dispatchers.IO) {
        dirSize(File(context.filesDir, "rkeidt_media")) + dirSize(File(context.filesDir, "exports"))
    }

    suspend fun clearCache(): Long = withContext(Dispatchers.IO) {
        context.cacheDir.listFiles()?.forEach { it.deleteRecursively() }
        dirSize(context.cacheDir)
    }

    private fun dirSize(file: File): Long {
        if (!file.exists()) return 0L
        if (file.isFile) return file.length()
        return file.listFiles()?.sumOf { dirSize(it) } ?: 0L
    }
}
