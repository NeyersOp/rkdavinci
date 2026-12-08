package com.example.ui.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Login
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.DashboardCustomize
import androidx.compose.material.icons.filled.PersonOutline
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import com.example.R
import com.example.data.firebase.safeCurrentFirebaseUser
import com.example.data.preferences.GuestSessionPolicy
import com.example.media.EffectsRegistry
import com.example.media.PreviewCacheManager
import com.example.media.TemplatesRegistry
import com.example.media.TransitionsRegistry
import com.example.model.PreviewQuality
import com.example.model.ResolutionPreset
import com.example.startup.StartupPerformanceMonitor
import com.example.ui.components.NeonGlassPanel
import com.example.ui.components.OnlineStatusBadge
import com.example.ui.components.RKeidtAdaptiveShell
import com.example.ui.components.RKeidtDestination
import com.example.ui.components.RKeidtWordmark
import com.example.ui.components.RkLabeledSlider
import com.example.ui.components.UI_DENSITY_OPTIONS
import com.example.ui.components.UI_SCALE_PRESETS
import com.example.ui.theme.JetBrainsMonoFontFamily
import kotlin.math.roundToInt
import com.example.ui.theme.RkBackground
import com.example.ui.theme.RkBorder
import com.example.ui.theme.RkNeonRed
import com.example.ui.theme.RkPanel
import com.example.ui.theme.RkPanelElevated
import com.example.ui.theme.RkPrimaryRed
import com.example.ui.theme.RkSoftRed
import com.example.ui.theme.RkSuccess
import com.example.ui.theme.RkTextPrimary
import com.example.ui.theme.RkTextSecondary
import com.example.ui.theme.RkWarning
import com.example.viewmodel.SettingsViewModel

@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
    localProjectCount: Int = 0,
    isGuestSession: Boolean = safeCurrentFirebaseUser() == null,
    isLinkingAccount: Boolean = false,
    onLinkGoogleAccount: () -> Unit = {},
    onSyncLocalProjectsToCloud: () -> Unit = {},
    onNavigateBack: () -> Unit,
    onNavigateDestination: (RKeidtDestination) -> Unit = {},
    onSignOut: () -> Unit
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val isOnline by viewModel.isOnline.collectAsStateWithLifecycle()
    val forceOfflineMode by viewModel.forceOfflineMode.collectAsStateWithLifecycle()
    val cacheBytes by viewModel.cacheBytes.collectAsStateWithLifecycle()
    val mediaBytes by viewModel.mediaBytes.collectAsStateWithLifecycle()
    val feedback by viewModel.feedback.collectAsStateWithLifecycle()
    val startupDiag by StartupPerformanceMonitor.snapshot.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    var showCustomizeLayoutDialog by remember { mutableStateOf(false) }
    var showCatalogManagerDialog by remember { mutableStateOf(false) }
    val user = safeCurrentFirebaseUser()

    // On-demand storage & memory stats refresh only when Settings is opened (never at cold launch)
    LaunchedEffect(Unit) {
        viewModel.refreshStorageStats()
        StartupPerformanceMonitor.refreshMemoryStats()
    }

    LaunchedEffect(feedback) {
        feedback?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.clearFeedback()
        }
    }

    Scaffold(
        containerColor = RkBackground,
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { innerPadding ->
        RKeidtAdaptiveShell(
            currentDestination = RKeidtDestination.SETTINGS,
            onSelectDestination = onNavigateDestination,
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) { contentModifier ->
            Column(modifier = contentModifier) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(RkPanel.copy(alpha = 0.9f))
                    .padding(horizontal = 8.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onNavigateBack,
                        modifier = Modifier.testTag("settings_back_button")
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.cd_back),
                            tint = RkTextPrimary
                        )
                    }
                    Text(
                        text = "Settings",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = RkTextPrimary
                    )
                }
                OnlineStatusBadge(
                    isOnline = isOnline,
                    isSignedIn = user != null,
                    onClick = { viewModel.setForceOfflineMode(!forceOfflineMode) }
                )
            }

            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Account & Guest Session (Top priority for easy discovery & account linking)
                item {
                    SettingsSection(title = if (isGuestSession) "Guest Session & Account Linking" else "Cloud Account") {
                        if (isGuestSession || user == null) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        Icons.Filled.PersonOutline,
                                        contentDescription = stringResource(R.string.cd_guest_icon),
                                        tint = RkNeonRed,
                                        modifier = Modifier.size(22.dp)
                                    )
                                    Column {
                                        Text(
                                            text = "Guest Mode Active",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = RkTextPrimary
                                        )
                                        Text(
                                            text = "Session ${GuestSessionPolicy.shortDisplayCode(settings.guestId)} • $localProjectCount local project(s)",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontFamily = JetBrainsMonoFontFamily,
                                            color = RkTextSecondary
                                        )
                                    }
                                }
                            }

                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = RkPanelElevated,
                                border = BorderStroke(1.dp, RkWarning.copy(alpha = 0.6f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(10.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.Top
                                ) {
                                    Icon(
                                        Icons.Filled.WarningAmber,
                                        contentDescription = null,
                                        tint = RkWarning,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = "Guest projects and settings are saved locally on this device and may be lost if you uninstall RK DaVinci or clear app data. Linking a Google account preserves all $localProjectCount local project(s) and backs them up safely.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = RkTextSecondary
                                    )
                                }
                            }

                            Button(
                                onClick = onLinkGoogleAccount,
                                enabled = !isLinkingAccount && isOnline,
                                colors = ButtonDefaults.buttonColors(containerColor = RkPrimaryRed),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(50.dp)
                                    .testTag("settings_link_google_button")
                            ) {
                                if (isLinkingAccount) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(18.dp),
                                        color = RkTextPrimary,
                                        strokeWidth = 2.dp
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text("Linking Google Account...")
                                } else {
                                    Icon(Icons.Filled.AccountCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        text = if (isOnline) "Sign in / Link Account (Google)" else "Offline — Connect to Link Google",
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }

                            OutlinedButton(
                                onClick = onSignOut,
                                enabled = !isLinkingAccount,
                                border = BorderStroke(1.dp, RkBorder),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("settings_return_login_button")
                            ) {
                                Icon(Icons.AutoMirrored.Filled.Login, contentDescription = null, tint = RkTextPrimary, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("Return to Login Screen (Keeps Local Projects)", color = RkTextPrimary)
                            }

                            Text(
                                text = "Auth backend note: Google Sign-In is active. Email/Password and Firebase Anonymous Auth are not provisioned on this backend and can be enabled in your Firebase Console.",
                                style = MaterialTheme.typography.labelSmall,
                                color = RkTextSecondary
                            )
                        } else {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    Icons.Filled.AccountCircle,
                                    contentDescription = null,
                                    tint = RkSuccess,
                                    modifier = Modifier.size(26.dp)
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = user.displayName?.ifBlank { "RK DaVinci Creator" } ?: "RK DaVinci Creator",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = RkTextPrimary
                                    )
                                    Text(
                                        text = user.email ?: "Verified Google Account",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = RkTextSecondary
                                    )
                                }
                            }
                            if (settings.linkedFromGuestId.isNotBlank()) {
                                Text(
                                    text = "Upgraded from Guest session ${GuestSessionPolicy.shortDisplayCode(settings.linkedFromGuestId)} • Local projects preserved.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = RkSuccess
                                )
                            }
                            Button(
                                onClick = onSyncLocalProjectsToCloud,
                                enabled = isOnline,
                                colors = ButtonDefaults.buttonColors(containerColor = RkPrimaryRed),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("settings_sync_cloud_button")
                            ) {
                                Icon(Icons.Filled.CloudSync, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("Back Up All Local Projects ($localProjectCount) to Cloud")
                            }
                            OutlinedButton(
                                onClick = onSignOut,
                                border = BorderStroke(1.dp, RkNeonRed.copy(alpha = 0.7f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("settings_sign_out_button")
                            ) {
                                Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null, tint = RkSoftRed, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("Sign Out", color = RkSoftRed)
                            }
                        }
                    }
                }

                // Online & Offline Studio Mode
                item {
                    SettingsSection(title = "Online & Offline Mode") {
                        SettingSwitchRow(
                            title = "Force Offline Studio Mode",
                            subtitle = "Work 100% locally without cloud sync or AI network calls. Cloud backups queue until online.",
                            checked = forceOfflineMode,
                            onCheckedChange = { viewModel.setForceOfflineMode(it) }
                        )
                        Text(
                            text = if (isOnline) "Network Status: Online — Local editing, AI Studio & optional Cloud Backups ready."
                            else "Network Status: Offline — Local Room projects, timeline editing, effects, Fusion, Color & Media3 export work fully offline.",
                            style = MaterialTheme.typography.bodySmall,
                            color = RkTextSecondary
                        )
                    }
                }

                // Responsive UI Scaling & Workspace Layout
                item {
                    SettingsSection(title = "Customize Layout & UI Scaling") {
                        Button(
                            onClick = { showCustomizeLayoutDialog = true },
                            colors = ButtonDefaults.buttonColors(containerColor = RkPrimaryRed),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("settings_customize_layout_button")
                        ) {
                            Icon(Icons.Filled.DashboardCustomize, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Customize Layout (Visual Editor & Presets)", fontWeight = FontWeight.SemiBold)
                        }
                        Text("Interface Scale Presets (70% – 140%)", style = MaterialTheme.typography.labelMedium, color = RkTextSecondary)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(UI_SCALE_PRESETS) { preset ->
                                val pct = (preset * 100).roundToInt()
                                FilterChip(
                                    selected = kotlin.math.abs(settings.uiScale - preset) < 0.025f,
                                    onClick = { viewModel.setUiScale(preset) },
                                    label = { Text("$pct%") },
                                    colors = FilterChipDefaults.filterChipColors(selectedContainerColor = RkPrimaryRed),
                                    modifier = Modifier.testTag("settings_scale_$pct")
                                )
                            }
                        }
                        RkLabeledSlider(
                            label = "Custom UI Scale",
                            value = settings.uiScale,
                            valueRange = 0.70f..1.40f,
                            displayValue = "${(settings.uiScale * 100).roundToInt()}%"
                        ) { viewModel.setUiScale(it) }

                        Text("UI Density", style = MaterialTheme.typography.labelMedium, color = RkTextSecondary)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            UI_DENSITY_OPTIONS.forEach { d ->
                                FilterChip(
                                    selected = settings.uiDensity == d,
                                    onClick = { viewModel.setUiDensity(d) },
                                    label = { Text(d) },
                                    colors = FilterChipDefaults.filterChipColors(selectedContainerColor = RkPrimaryRed)
                                )
                            }
                        }
                        RkLabeledSlider(
                            label = "Preview Window Height",
                            value = settings.previewWeight,
                            valueRange = 0.28f..0.60f,
                            displayValue = "${(settings.previewWeight * 100).roundToInt()}%"
                        ) { viewModel.setPreviewWeight(it) }
                        RkLabeledSlider(
                            label = "Landscape Timeline Height",
                            value = settings.timelineHeightFactor,
                            valueRange = 0.32f..0.66f,
                            displayValue = "${(settings.timelineHeightFactor * 100).roundToInt()}%"
                        ) { viewModel.setTimelineHeightFactor(it) }

                        OutlinedButton(
                            onClick = { viewModel.resetLayoutDefaults() },
                            border = BorderStroke(1.dp, RkNeonRed.copy(alpha = 0.65f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("settings_reset_layout_button")
                        ) {
                            Icon(Icons.Filled.Refresh, null, tint = RkSoftRed, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Reset Layout & UI Scale", color = RkSoftRed)
                        }
                    }
                }

                // Project & Export Defaults
                item {
                    SettingsSection(title = "Video & Export Defaults") {
                        Text("Default Resolution", style = MaterialTheme.typography.labelMedium, color = RkTextSecondary)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(ResolutionPreset.entries) { preset ->
                                FilterChip(
                                    selected = settings.defaultResolution == preset.label,
                                    onClick = { viewModel.setDefaultResolution(preset.label) },
                                    label = { Text(preset.label) },
                                    colors = FilterChipDefaults.filterChipColors(selectedContainerColor = RkPrimaryRed)
                                )
                            }
                        }

                        Text("Default Frame Rate", style = MaterialTheme.typography.labelMedium, color = RkTextSecondary)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(listOf(24, 25, 30, 50, 60)) { fps ->
                                FilterChip(
                                    selected = settings.defaultFrameRate == fps,
                                    onClick = { viewModel.setDefaultFrameRate(fps) },
                                    label = { Text("$fps FPS") },
                                    colors = FilterChipDefaults.filterChipColors(selectedContainerColor = RkPrimaryRed)
                                )
                            }
                        }

                        Text("Preview Quality", style = MaterialTheme.typography.labelMedium, color = RkTextSecondary)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            PreviewQuality.entries.forEach { q ->
                                FilterChip(
                                    selected = settings.previewQuality == q.label,
                                    onClick = { viewModel.setPreviewQuality(q.label) },
                                    label = { Text(q.label) },
                                    colors = FilterChipDefaults.filterChipColors(selectedContainerColor = RkPrimaryRed)
                                )
                            }
                        }

                        Text("Default Export Codec", style = MaterialTheme.typography.labelMedium, color = RkTextSecondary)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf("H.264", "H.265").forEach { codec ->
                                FilterChip(
                                    selected = settings.exportCodecDefault == codec,
                                    onClick = { viewModel.setExportCodecDefault(codec) },
                                    label = { Text(codec) },
                                    colors = FilterChipDefaults.filterChipColors(selectedContainerColor = RkPrimaryRed)
                                )
                            }
                        }
                    }
                }

                // Engine & Performance
                item {
                    SettingsSection(title = "Performance & Engine") {
                        SettingSwitchRow(
                            title = "Hardware Acceleration (MediaCodec)",
                            subtitle = "Use device GPU/DSP video encoders during export",
                            checked = settings.hardwareAcceleration,
                            onCheckedChange = { viewModel.setHardwareAcceleration(it) }
                        )
                        SettingSwitchRow(
                            title = "Proxy Editing Mode",
                            subtitle = "Prefer lightweight playback for smoother scrubbing",
                            checked = settings.proxyEditing,
                            onCheckedChange = { viewModel.setProxyEditing(it) }
                        )
                        SettingSwitchRow(
                            title = "Battery-Aware Export",
                            subtitle = "Throttle background preview tasks during long renders",
                            checked = settings.batteryAwareExport,
                            onCheckedChange = { viewModel.setBatteryAwareExport(it) }
                        )
                        SettingSwitchRow(
                            title = "Neon Red Glow Borders",
                            subtitle = "Highlight active editor panels with crimson glow accents",
                            checked = settings.neonGlowBorders,
                            onCheckedChange = { viewModel.setNeonGlowBorders(it) }
                        )
                        SettingSwitchRow(
                            title = "App Sounds (Splash & UI Chimes)",
                            subtitle = "Silent by default; enable for subtle startup sound feedback",
                            checked = settings.appSoundsEnabled,
                            onCheckedChange = { viewModel.setAppSoundsEnabled(it) }
                        )
                    }
                }

                // Language
                item {
                    SettingsSection(title = "Interface Language") {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(listOf("English", "Spanish", "Hindi", "French", "Japanese")) { lang ->
                                FilterChip(
                                    selected = settings.language == lang,
                                    onClick = { viewModel.setLanguage(lang) },
                                    label = { Text(lang) },
                                    colors = FilterChipDefaults.filterChipColors(selectedContainerColor = RkPrimaryRed)
                                )
                            }
                        }
                    }
                }

                // Storage, Preview Cache & Content Catalog
                item {
                    SettingsSection(title = "Storage, Preview Cache & Catalog") {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text("Project Media & Exports", style = MaterialTheme.typography.bodyMedium, color = RkTextPrimary)
                                Text(
                                    formatBytesMb(mediaBytes),
                                    style = MaterialTheme.typography.labelMedium,
                                    fontFamily = JetBrainsMonoFontFamily,
                                    color = RkSoftRed
                                )
                            }
                            IconButton(onClick = { viewModel.refreshStorageStats() }) {
                                Icon(Icons.Filled.Refresh, contentDescription = "Refresh storage", tint = RkTextSecondary)
                            }
                        }

                        Text(
                            "Preview Cache Limit (${settings.previewCacheLimitMb} MB)",
                            style = MaterialTheme.typography.labelMedium,
                            color = RkTextSecondary
                        )
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(listOf(25, 50, 100, 250, 500)) { mb ->
                                FilterChip(
                                    selected = settings.previewCacheLimitMb == mb,
                                    onClick = {
                                        viewModel.setPreviewCacheLimitMb(mb)
                                        PreviewCacheManager.updateDiskLimitMb(mb)
                                    },
                                    label = { Text("$mb MB") },
                                    colors = FilterChipDefaults.filterChipColors(selectedContainerColor = RkPrimaryRed),
                                    modifier = Modifier.testTag("settings_cache_limit_$mb")
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text("Preview & Thumbnail Cache", style = MaterialTheme.typography.bodyMedium, color = RkTextPrimary)
                                Text(
                                    formatBytesMb(cacheBytes),
                                    style = MaterialTheme.typography.labelMedium,
                                    fontFamily = JetBrainsMonoFontFamily,
                                    color = RkTextSecondary
                                )
                            }
                            Button(
                                onClick = { viewModel.clearCache(context) },
                                colors = ButtonDefaults.buttonColors(containerColor = RkPrimaryRed),
                                modifier = Modifier.testTag("settings_clear_cache_button")
                            ) {
                                Icon(Icons.Filled.CleaningServices, null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Clear Cache")
                            }
                        }

                        OutlinedButton(
                            onClick = { showCatalogManagerDialog = true },
                            border = BorderStroke(1.dp, RkNeonRed.copy(alpha = 0.65f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(46.dp)
                                .testTag("settings_open_catalog_manager_button")
                        ) {
                            Text("Manage Effects, Transitions & Templates Catalog", color = RkTextPrimary)
                        }
                    }
                }

                // About RK DaVinci — Made by RKB
                item {
                    SettingsSection(title = "About RK DaVinci") {
                        RKeidtWordmark(logoSize = 30.dp, fontSizeSp = 22f, showAttribution = true)
                        Text(
                            text = "RK DaVinci — Professional Mobile Video Editor, Fusion Node Compositor, DaVinci Color Grading Engine & Fairlight Audio Suite.",
                            style = MaterialTheme.typography.bodySmall,
                            color = RkTextPrimary
                        )
                        Text(
                            text = "Made by RKB • ${EffectsRegistry.effects.value.size} Effects • ${TransitionsRegistry.transitions.value.size} Transitions • ${TemplatesRegistry.allTemplates().size} Multi-Track Templates",
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = JetBrainsMonoFontFamily,
                            color = RkSoftRed,
                            modifier = Modifier.testTag("settings_about_attribution")
                        )
                    }
                }

                // ---- Startup Performance Diagnostics ----
                item {
                    SettingsSection(title = "Startup Performance Diagnostics") {
                        fun fmtMs(v: Long?): String = v?.let { "${it} ms" } ?: "—"
                        Text(
                            text = "${startupDiag.launchKind.label} • TTFF: ${fmtMs(startupDiag.timeToFirstFrameMs)} • Interactive: ${fmtMs(startupDiag.timeToInteractiveMs)}",
                            style = MaterialTheme.typography.labelMedium,
                            fontFamily = JetBrainsMonoFontFamily,
                            color = RkTextPrimary,
                            modifier = Modifier.testTag("settings_startup_summary")
                        )
                        Text(
                            text = "App: ${fmtMs(startupDiag.appCreateDurationMs)} • Activity: ${fmtMs(startupDiag.activityCreateDurationMs)} • Settings: ${fmtMs(startupDiag.settingsLoadMs)}",
                            style = MaterialTheme.typography.bodySmall,
                            fontFamily = JetBrainsMonoFontFamily,
                            color = RkTextSecondary
                        )
                        Text(
                            text = "Room DB: ${fmtMs(startupDiag.databaseInitMs)} • Firebase: ${fmtMs(startupDiag.firebaseInitMs)} • Catalog: ${fmtMs(startupDiag.catalogHydrationMs)}",
                            style = MaterialTheme.typography.bodySmall,
                            fontFamily = JetBrainsMonoFontFamily,
                            color = RkTextSecondary
                        )
                        Text(
                            text = "Heap Memory: ${startupDiag.usedMemoryMb} / ${startupDiag.maxMemoryMb} MB • Phase B: ${if (startupDiag.phaseBCompleted) "Complete" else "Running"} • Cloud: ${if (startupDiag.backendReachable) "Online" else "Offline/Local"}",
                            style = MaterialTheme.typography.bodySmall,
                            fontFamily = JetBrainsMonoFontFamily,
                            color = if (startupDiag.backendReachable) RkSuccess else RkWarning
                        )
                        if (startupDiag.mainThreadWarnings.isNotEmpty()) {
                            Text(
                                text = "Main-thread warnings: ${startupDiag.mainThreadWarnings.last()}",
                                style = MaterialTheme.typography.labelSmall,
                                color = RkWarning
                            )
                        }
                    }
                }

            }
            }
        }
    }

    if (showCustomizeLayoutDialog) {
        CustomizeLayoutDialog(
            settings = settings,
            onApplyPreset = { viewModel.applyLayoutPreset(it) },
            onSaveCustomLayout = { name -> viewModel.saveCustomLayout(settings.floatingWindowsJson, name) },
            onLoadCustomLayout = { viewModel.loadSavedCustomLayout() },
            onRestorePreviousLayout = { viewModel.restorePreviousLayout() },
            onResetLayout = { viewModel.resetLayoutDefaults() },
            onSetUiScale = { viewModel.setUiScale(it) },
            onSetUiDensity = { viewModel.setUiDensity(it) },
            onSetPreviewWeight = { viewModel.setPreviewWeight(it) },
            onSetTimelineHeightFactor = { viewModel.setTimelineHeightFactor(it) },
            onSetLeftPanelWeight = { viewModel.setLeftPanelWeight(it) },
            onSetInspectorWeight = { viewModel.setInspectorWeight(it) },
            onSetSidebarWidthDp = { viewModel.setSidebarWidthDp(it) },
            onSetToolbarPosition = { viewModel.setToolbarPosition(it) },
            onSetSidePanelSide = { viewModel.setSidePanelSide(it) },
            onSetNavBarPosition = { viewModel.setNavBarPosition(it) },
            onSetShowSidebar = { viewModel.setShowSidebar(it) },
            onSetShowInspector = { viewModel.setShowInspector(it) },
            onSetShowMediaBrowser = { viewModel.setShowMediaBrowser(it) },
            onSetShowTimeline = { viewModel.setShowTimeline(it) },
            onSetShowToolbar = { viewModel.setShowToolbar(it) },
            onSetShowTopUndoRedo = { viewModel.setShowTopUndoRedo(it) },
            onSetShowOrientationChip = { viewModel.setShowOrientationChip(it) },
            onSetShowFloatingWindowBar = { viewModel.setShowFloatingWindowBar(it) },
            onRenameCustomWorkspace = { viewModel.setCustomWorkspaceName(it) },
            onDismiss = { showCustomizeLayoutDialog = false }
        )
    }

    if (showCatalogManagerDialog) {
        ContentCatalogManagerDialog(
            onFeedback = { viewModel.showFeedback(it) },
            onDismiss = { showCatalogManagerDialog = false }
        )
    }
}

@Composable
private fun SettingsSection(
    title: String,
    content: @Composable () -> Unit
) {
    NeonGlassPanel(glowActive = false, modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = RkSoftRed)
            content()
        }
    }
}

@Composable
private fun SettingSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
            Text(title, style = MaterialTheme.typography.bodyMedium, color = RkTextPrimary)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = RkTextSecondary)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(checkedTrackColor = RkPrimaryRed)
        )
    }
}

private fun formatBytesMb(bytes: Long): String {
    val mb = bytes / (1024.0 * 1024.0)
    return if (mb < 0.1) "${bytes / 1024} KB" else "${"%.2f".format(mb)} MB"
}
