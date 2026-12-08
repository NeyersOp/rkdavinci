package com.example.ui.home

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.PermMedia
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.SaveAlt
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.rememberAsyncImagePainter
import com.example.R
import com.example.data.firebase.CloudProjectDoc
import com.example.data.firebase.safeCurrentFirebaseUser
import com.example.data.local.ProjectSummary
import com.example.data.preferences.GuestSessionPolicy
import com.example.model.formatDurationShort
import com.example.ui.components.CinematicLoadingOverlay
import com.example.ui.components.NeonGlassPanel
import com.example.ui.components.OnlineStatusBadge
import com.example.ui.components.ProBadgePill
import com.example.ui.components.RKeidtAdaptiveShell
import com.example.ui.components.RKeidtDestination
import com.example.ui.components.RKeidtWordmark
import com.example.ui.editor.TemplatesLibraryDialog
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
import com.example.ui.theme.RkSuccess
import com.example.ui.theme.RkTextPrimary
import com.example.ui.theme.RkTextSecondary
import com.example.viewmodel.CloudUiState
import com.example.viewmodel.HomeViewModel
import com.example.viewmodel.StockMediaItem
import com.example.viewmodel.VideoTemplateItem
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class HomeModal {
    NONE, PROFILE, NOTIFICATIONS, PRO, TEMPLATES, STOCK, TUTORIALS, CLOUD_PROJECTS
}

@Composable
fun HomeScreen(
    viewModel: HomeViewModel,
    guestId: String = "",
    isLinkingAccount: Boolean = false,
    onOpenProject: (String) -> Unit,
    onOpenAiStudio: () -> Unit,
    onOpenSettings: () -> Unit,
    onNavigateDestination: (RKeidtDestination) -> Unit = {},
    onLinkGoogleAccount: () -> Unit = {},
    onSignOut: () -> Unit
) {
    val context = LocalContext.current
    val localProjects by viewModel.projectSummaries.collectAsStateWithLifecycle()
    val databaseError by viewModel.databaseError.collectAsStateWithLifecycle()
    val profileState by viewModel.userProfileState.collectAsStateWithLifecycle()
    val cloudProjectsState by viewModel.cloudProjectsState.collectAsStateWithLifecycle()
    val statusMessage by viewModel.statusMessage.collectAsStateWithLifecycle()
    val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()
    val loadingTask by viewModel.loadingTask.collectAsStateWithLifecycle()
    val isOnline by viewModel.isOnline.collectAsStateWithLifecycle()
    val pendingQueue by viewModel.pendingQueue.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    var activeModal by remember { mutableStateOf(HomeModal.NONE) }
    var renamingProject by remember { mutableStateOf<ProjectSummary?>(null) }
    var renameDraft by remember { mutableStateOf("") }

    val isPro = (profileState as? CloudUiState.Success)?.data?.planTier == "PRO"
    val authUser = safeCurrentFirebaseUser()

    LaunchedEffect(statusMessage) {
        statusMessage?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.clearStatus()
        }
    }

    // Zero-permission Android Photo Picker for New Project & Import Media
    val mediaPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 12)
    ) { uris: List<Uri> ->
        if (uris.isNotEmpty()) {
            viewModel.createProjectFromMediaUris(uris, onOpenProject)
        }
    }

    // SAF JSON Backup Importer
    val importJsonLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            val text = runCatching {
                context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
            }.getOrNull()
            if (!text.isNullOrBlank()) {
                viewModel.importProjectBackupJson(text, onOpenProject)
            }
        }
    }

    Scaffold(
        containerColor = RkBackground,
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { innerPadding ->
        RKeidtAdaptiveShell(
            currentDestination = RKeidtDestination.HOME,
            onSelectDestination = onNavigateDestination,
            modifier = Modifier
                .fillMaxSize()
                .background(RkBackground)
                .drawBehind {
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(RkDeepRedGlow.copy(alpha = 0.55f), Color.Transparent),
                            center = Offset(size.width * 0.85f, 0f),
                            radius = size.width * 0.75f
                        ),
                        radius = size.width * 0.75f,
                        center = Offset(size.width * 0.85f, 0f)
                    )
                }
                .padding(innerPadding)
        ) { contentModifier ->
            LazyColumn(
                modifier = contentModifier,
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // ---- Top Header ----
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RKeidtWordmark(logoSize = 30.dp, fontSizeSp = 21f, showAttribution = true)

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            OnlineStatusBadge(
                                isOnline = isOnline,
                                isSignedIn = authUser != null,
                                queuedCount = pendingQueue.size,
                                onClick = {
                                    if (authUser == null) {
                                        activeModal = HomeModal.PROFILE
                                    } else if (pendingQueue.isNotEmpty() && isOnline) {
                                        viewModel.flushOfflineQueue()
                                    } else {
                                        activeModal = HomeModal.CLOUD_PROJECTS
                                    }
                                }
                            )
                            ProBadgePill(
                                isPro = isPro,
                                onClick = { activeModal = HomeModal.PRO }
                            )
                            IconButton(
                                onClick = { activeModal = HomeModal.NOTIFICATIONS },
                                modifier = Modifier
                                    .size(44.dp)
                                    .testTag("home_notifications_button")
                            ) {
                                Icon(
                                    Icons.Filled.Notifications,
                                    contentDescription = stringResource(R.string.cd_notifications),
                                    tint = RkTextPrimary
                                )
                            }
                            IconButton(
                                onClick = onOpenSettings,
                                modifier = Modifier
                                    .size(44.dp)
                                    .testTag("home_settings_button")
                            ) {
                                Icon(
                                    Icons.Filled.Settings,
                                    contentDescription = stringResource(R.string.cd_settings),
                                    tint = RkTextPrimary
                                )
                            }
                            Surface(
                                onClick = { activeModal = HomeModal.PROFILE },
                                shape = CircleShape,
                                color = RkPanelElevated,
                                border = BorderStroke(1.dp, RkPrimaryRed.copy(alpha = 0.7f)),
                                modifier = Modifier
                                    .size(40.dp)
                                    .testTag("home_profile_button")
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        Icons.Filled.Person,
                                        contentDescription = stringResource(R.string.cd_profile),
                                        tint = RkTextPrimary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                if (databaseError != null) {
                    item {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = RkPanelElevated,
                            border = BorderStroke(1.dp, RkNeonRed.copy(alpha = 0.6f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = databaseError.orEmpty(),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = RkTextPrimary,
                                    modifier = Modifier.weight(1f)
                                )
                                TextButton(onClick = { viewModel.dismissDatabaseError() }) {
                                    Text("Dismiss", color = RkSoftRed)
                                }
                            }
                        }
                    }
                }

                if (isBusy) {
                    item {
                        LinearProgressIndicator(
                            color = RkNeonRed,
                            trackColor = RkPanel,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                        )
                    }
                }

                // ---- Primary Hero: New Project + Open / Import ----
                item {
                    NeonGlassPanel(glowActive = true, modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(
                                    Brush.horizontalGradient(
                                        listOf(RkDeepRedGlow.copy(alpha = 0.75f), RkPanel)
                                    )
                                )
                                .padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Studio Workspace",
                                        style = MaterialTheme.typography.headlineMedium,
                                        color = RkTextPrimary
                                    )
                                    Text(
                                        text = "Edit • Fusion Nodes • Color • 4K Deliver",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = RkTextSecondary
                                    )
                                }
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = RkPrimaryRed.copy(alpha = 0.2f),
                                    border = BorderStroke(1.dp, RkNeonRed.copy(alpha = 0.6f))
                                ) {
                                    Text(
                                        text = "MEDIA3",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = RkSoftRed,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Button(
                                    onClick = {
                                        mediaPickerLauncher.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)
                                        )
                                    },
                                    shape = RoundedCornerShape(14.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = RkPrimaryRed),
                                    modifier = Modifier
                                        .weight(1.35f)
                                        .height(52.dp)
                                        .testTag("home_new_project_button")
                                ) {
                                    Icon(Icons.Filled.Add, contentDescription = null)
                                    Spacer(Modifier.width(6.dp))
                                    Text("New Project", style = MaterialTheme.typography.titleSmall)
                                }

                                OutlinedButton(
                                    onClick = {
                                        viewModel.createEmptyProject("Studio Edit ${localProjects.size + 1}", onOpenProject)
                                    },
                                    shape = RoundedCornerShape(14.dp),
                                    border = BorderStroke(1.dp, RkBorder),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(52.dp)
                                        .testTag("home_blank_timeline_button")
                                ) {
                                    Icon(Icons.Filled.Movie, contentDescription = null, tint = RkTextPrimary, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Blank Edit", color = RkTextPrimary, style = MaterialTheme.typography.labelLarge)
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                CompactHeroChip(
                                    icon = Icons.Filled.FolderOpen,
                                    label = "Open Project",
                                    onClick = {
                                        localProjects.firstOrNull()?.let { onOpenProject(it.id) }
                                            ?: viewModel.createEmptyProject("New Project", onOpenProject)
                                    },
                                    modifier = Modifier.weight(1f)
                                )
                                CompactHeroChip(
                                    icon = Icons.Filled.SaveAlt,
                                    label = "Import JSON",
                                    onClick = { importJsonLauncher.launch(arrayOf("application/json", "*/*")) },
                                    modifier = Modifier.weight(1f)
                                )
                                CompactHeroChip(
                                    icon = Icons.Filled.PermMedia,
                                    label = "Import Media",
                                    onClick = {
                                        mediaPickerLauncher.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)
                                        )
                                    },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }

                // ---- Quick Access Feature Dock ----
                item {
                    Text(
                        text = "Creative Tools & Hub",
                        style = MaterialTheme.typography.titleMedium,
                        color = RkTextPrimary
                    )
                    Spacer(Modifier.height(8.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        item {
                            QuickHubTile(
                                icon = Icons.Filled.AutoAwesome,
                                title = "AI Studio",
                                badge = "15 TOOLS",
                                highlight = true,
                                tag = "hub_ai_studio",
                                onClick = onOpenAiStudio
                            )
                        }
                        item {
                            QuickHubTile(
                                icon = Icons.Filled.Dashboard,
                                title = "Templates",
                                badge = "${viewModel.templates.size} PRO",
                                tag = "hub_templates",
                                onClick = { activeModal = HomeModal.TEMPLATES }
                            )
                        }
                        item {
                            QuickHubTile(
                                icon = Icons.Filled.VideoLibrary,
                                title = "Stock Media",
                                badge = "MP4 GEN",
                                tag = "hub_stock",
                                onClick = { activeModal = HomeModal.STOCK }
                            )
                        }
                        item {
                            QuickHubTile(
                                icon = Icons.Filled.Cloud,
                                title = "Cloud Projects",
                                badge = "SYNC",
                                tag = "hub_cloud",
                                onClick = { activeModal = HomeModal.CLOUD_PROJECTS }
                            )
                        }
                        item {
                            QuickHubTile(
                                icon = Icons.Filled.School,
                                title = "Tutorials",
                                badge = "GUIDE",
                                tag = "hub_tutorials",
                                onClick = { activeModal = HomeModal.TUTORIALS }
                            )
                        }
                    }
                }

                // ---- Recent Projects Header ----
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Recent Projects (${localProjects.size})",
                            style = MaterialTheme.typography.titleMedium,
                            color = RkTextPrimary
                        )
                        TextButton(onClick = { activeModal = HomeModal.CLOUD_PROJECTS }) {
                            Icon(Icons.Filled.Cloud, contentDescription = null, tint = RkSoftRed, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Cloud Backups", color = RkSoftRed, style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }

                // ---- Recent Projects List or Empty State ----
                if (localProjects.isEmpty()) {
                    item {
                        NeonGlassPanel(modifier = Modifier.fillMaxWidth()) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    Icons.Filled.Movie,
                                    contentDescription = null,
                                    tint = RkPrimaryRed,
                                    modifier = Modifier.size(44.dp)
                                )
                                Text(
                                    text = "No projects yet",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = RkTextPrimary
                                )
                                Text(
                                    text = "Tap New Project to import videos/photos, or pick a ready-to-edit Template below.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = RkTextSecondary
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Button(
                                        onClick = { activeModal = HomeModal.TEMPLATES },
                                        colors = ButtonDefaults.buttonColors(containerColor = RkPrimaryRed)
                                    ) {
                                        Text("Browse Templates")
                                    }
                                    OutlinedButton(
                                        onClick = { viewModel.createEmptyProject("First Edit", onOpenProject) },
                                        border = BorderStroke(1.dp, RkBorder)
                                    ) {
                                        Text("Blank Project", color = RkTextPrimary)
                                    }
                                }
                            }
                        }
                    }
                } else {
                    items(localProjects, key = { it.id }) { project ->
                        RecentProjectCard(
                            project = project,
                            onOpen = { onOpenProject(project.id) },
                            onRename = {
                                renamingProject = project
                                renameDraft = project.name
                            },
                            onDuplicate = { viewModel.duplicateProject(project.id) },
                            onCloudBackup = { viewModel.syncProjectToCloudById(project.id, project.name) },
                            onExportJson = { viewModel.exportProjectBackupFileById(project.id) },
                            onDelete = { viewModel.deleteProject(project.id) }
                        )
                    }
                }
            }
        }
    }

    // ---- Rename Dialog ----
    renamingProject?.let { proj ->
        AlertDialog(
            onDismissRequest = { renamingProject = null },
            containerColor = RkPanel,
            title = { Text("Rename Project", color = RkTextPrimary) },
            text = {
                OutlinedTextField(
                    value = renameDraft,
                    onValueChange = { renameDraft = it },
                    singleLine = true,
                    label = { Text("Project Name") }
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.renameProject(proj.id, renameDraft)
                        renamingProject = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = RkPrimaryRed)
                ) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { renamingProject = null }) { Text("Cancel", color = RkTextSecondary) }
            }
        )
    }

    // ---- Modals for Profile, Notifications, Pro, Templates, Stock, Tutorials, Cloud Projects ----
    when (activeModal) {
        HomeModal.PROFILE -> {
            AlertDialog(
                onDismissRequest = { activeModal = HomeModal.NONE },
                containerColor = RkPanel,
                title = { Text(if (authUser != null) "Editor Profile" else "Guest Studio Session", color = RkTextPrimary) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = authUser?.displayName?.ifBlank { "RK DaVinci Creator" }
                                ?: "Guest Editor (${GuestSessionPolicy.shortDisplayCode(guestId)})",
                            style = MaterialTheme.typography.titleMedium,
                            color = RkTextPrimary
                        )
                        Text(
                            text = authUser?.email
                                ?: "Editing locally without an account. Link a Google account anytime to back up projects to the cloud.",
                            style = MaterialTheme.typography.bodySmall,
                            color = RkTextSecondary
                        )
                        if (authUser == null) {
                            Text(
                                text = "Warning: Guest projects are stored on this device and may be lost if the app is uninstalled or app data is cleared.",
                                style = MaterialTheme.typography.bodySmall,
                                color = RkSoftRed
                            )
                        }
                        Text(
                            text = "Network: ${if (isOnline) "Online" else "Offline"} • Queued sync: ${pendingQueue.size}",
                            style = MaterialTheme.typography.labelMedium,
                            color = RkSoftRed
                        )
                        Text("Plan: ${if (isPro) "RK DaVinci Pro" else "Standard"}", style = MaterialTheme.typography.labelLarge, color = RkProGold)
                        Text("Local Projects: ${localProjects.size}", style = MaterialTheme.typography.bodySmall, color = RkTextSecondary)
                    }
                },
                confirmButton = {
                    if (authUser != null) {
                        Button(
                            onClick = {
                                activeModal = HomeModal.NONE
                                onSignOut()
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = RkPrimaryRed)
                        ) {
                            Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Sign Out")
                        }
                    } else {
                        Button(
                            onClick = {
                                activeModal = HomeModal.NONE
                                onLinkGoogleAccount()
                            },
                            enabled = !isLinkingAccount,
                            colors = ButtonDefaults.buttonColors(containerColor = RkPrimaryRed),
                            modifier = Modifier.testTag("profile_link_google_button")
                        ) {
                            Text(if (isLinkingAccount) "Linking..." else "Sign in / Link Google")
                        }
                    }
                },
                dismissButton = {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (authUser == null) {
                            TextButton(
                                onClick = {
                                    activeModal = HomeModal.NONE
                                    onSignOut()
                                }
                            ) { Text("Login Screen", color = RkSoftRed) }
                        }
                        TextButton(onClick = { activeModal = HomeModal.NONE }) { Text("Close", color = RkTextSecondary) }
                    }
                }
            )
        }
        HomeModal.NOTIFICATIONS -> {
            AlertDialog(
                onDismissRequest = { activeModal = HomeModal.NONE },
                containerColor = RkPanel,
                title = { Text("Studio Activity", color = RkTextPrimary) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("• Media3 Transformer 4K H.264/H.265 export engine ready.", style = MaterialTheme.typography.bodySmall, color = RkTextPrimary)
                        Text("• Firebase AI Logic Gemini 3.8 Flash & Nano Banana 2.1 active in AI Studio.", style = MaterialTheme.typography.bodySmall, color = RkTextPrimary)
                        Text("• Auto-save & crash recovery active across all ${localProjects.size} project(s).", style = MaterialTheme.typography.bodySmall, color = RkTextSecondary)
                    }
                },
                confirmButton = {
                    TextButton(onClick = { activeModal = HomeModal.NONE }) { Text("Dismiss", color = RkPrimaryRed) }
                }
            )
        }
        HomeModal.PRO -> {
            AlertDialog(
                onDismissRequest = { activeModal = HomeModal.NONE },
                containerColor = RkPanel,
                title = { Text("RK DaVinci Pro Studio", color = RkProGold) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = if (isPro) "Your Pro badge is active in your profile." else "Unlock the full RK DaVinci Pro workspace badge & 4K cloud sync status.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = RkTextPrimary
                        )
                        Text("• Unlimited multitrack Video/Audio/FX layers", style = MaterialTheme.typography.bodySmall, color = RkTextSecondary)
                        Text("• DaVinci-style Color Wheels, Scopes & .cube LUT import", style = MaterialTheme.typography.bodySmall, color = RkTextSecondary)
                        Text("• Node-based Fusion FX pipeline & 4K 60FPS Deliver", style = MaterialTheme.typography.bodySmall, color = RkTextSecondary)
                        Text("• Full AI Studio with Gemini 3.8 Flash & Nano Banana 2.1", style = MaterialTheme.typography.bodySmall, color = RkTextSecondary)
                    }
                },
                confirmButton = {
                    if (authUser == null) {
                        Button(
                            onClick = {
                                activeModal = HomeModal.NONE
                                onLinkGoogleAccount()
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = RkPrimaryRed)
                        ) {
                            Text("Sign in with Google")
                        }
                    } else {
                        Button(
                            onClick = {
                                viewModel.toggleProTier(isPro)
                                activeModal = HomeModal.NONE
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = RkPrimaryRed)
                        ) {
                            Text(if (isPro) "Switch to Standard" else "Activate Pro Badge")
                        }
                    }
                },
                dismissButton = {
                    TextButton(onClick = { activeModal = HomeModal.NONE }) { Text("Close", color = RkTextSecondary) }
                }
            )
        }
        HomeModal.TEMPLATES -> {
            TemplatesLibraryDialog(
                onDismiss = { activeModal = HomeModal.NONE },
                onApplyToNewProject = { tpl ->
                    activeModal = HomeModal.NONE
                    viewModel.createProjectFromStudioTemplate(tpl, onOpenProject)
                }
            )
        }
        HomeModal.STOCK -> {
            StockMediaDialog(
                items = viewModel.stockClips,
                onDismiss = { activeModal = HomeModal.NONE },
                onSelect = { stock ->
                    activeModal = HomeModal.NONE
                    viewModel.createProjectFromStock(stock, onOpenProject)
                }
            )
        }
        HomeModal.TUTORIALS -> {
            AlertDialog(
                onDismissRequest = { activeModal = HomeModal.NONE },
                containerColor = RkPanel,
                title = { Text("RK DaVinci Quick Tutorials", color = RkTextPrimary) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("1. Edit Page: Import media via Photo Picker or Stock generator, drag playhead, split/trim/speed/crop clips, and apply 90+ Effects & 65+ Transitions.", style = MaterialTheme.typography.bodySmall, color = RkTextPrimary)
                        Text("2. Fusion Page: Drag nodes, connect Media In -> Transform/Glow/Blur/Chroma Key -> Media Out, and animate with keyframes.", style = MaterialTheme.typography.bodySmall, color = RkTextPrimary)
                        Text("3. Color Page: Drag Lift/Gamma/Gain/Offset wheels, import .cube LUTs, inspect live RGB Parade & Vectorscope, toggle Before/After.", style = MaterialTheme.typography.bodySmall, color = RkTextPrimary)
                        Text("4. Fairlight & Export: Mix multi-track audio and render real H.264/H.265 4K video via the floating Export button. Made by RKB.", style = MaterialTheme.typography.bodySmall, color = RkTextPrimary)
                    }
                },
                confirmButton = {
                    Button(
                        onClick = { activeModal = HomeModal.NONE },
                        colors = ButtonDefaults.buttonColors(containerColor = RkPrimaryRed)
                    ) { Text("Got It") }
                }
            )
        }
        HomeModal.CLOUD_PROJECTS -> {
            CloudProjectsDialog(
                state = cloudProjectsState,
                isGuest = authUser == null,
                isLinkingAccount = isLinkingAccount,
                onLinkGoogleAccount = {
                    activeModal = HomeModal.NONE
                    onLinkGoogleAccount()
                },
                onRestore = { doc ->
                    activeModal = HomeModal.NONE
                    viewModel.restoreCloudProjectLocally(doc, onOpenProject)
                },
                onDelete = { viewModel.deleteCloudProject(it) },
                onDismiss = { activeModal = HomeModal.NONE }
            )
        }
        HomeModal.NONE -> Unit
    }

    // Live Cinematic Loading Overlay (uses real bundled cinema footage + genuine progress + cancel)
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
private fun CompactHeroChip(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(10.dp),
        color = RkBackground.copy(alpha = 0.72f),
        border = BorderStroke(1.dp, RkBorder),
        modifier = modifier.height(40.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(icon, contentDescription = null, tint = RkSoftRed, modifier = Modifier.size(15.dp))
            Spacer(Modifier.width(5.dp))
            Text(label, style = MaterialTheme.typography.labelMedium, color = RkTextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun QuickHubTile(
    icon: ImageVector,
    title: String,
    badge: String,
    tag: String,
    highlight: Boolean = false,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = if (highlight) RkDeepRedGlow.copy(alpha = 0.7f) else RkPanel,
        border = BorderStroke(1.dp, if (highlight) RkNeonRed.copy(alpha = 0.75f) else RkBorder),
        modifier = Modifier
            .width(114.dp)
            .height(94.dp)
            .testTag(tag)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(12.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Icon(icon, contentDescription = title, tint = if (highlight) RkNeonRed else RkTextPrimary, modifier = Modifier.size(22.dp))
                Text(
                    badge,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (highlight) RkSoftRed else RkTextSecondary
                )
            }
            Text(title, style = MaterialTheme.typography.labelLarge, color = RkTextPrimary, maxLines = 1)
        }
    }
}

@Composable
private fun RecentProjectCard(
    project: ProjectSummary,
    onOpen: () -> Unit,
    onRename: () -> Unit,
    onDuplicate: () -> Unit,
    onCloudBackup: () -> Unit,
    onExportJson: () -> Unit,
    onDelete: () -> Unit
) {
    var menuExpanded by remember { mutableStateOf(false) }
    val dateStr = remember(project.lastEditedAt) {
        SimpleDateFormat("MMM dd, HH:mm", Locale.getDefault()).format(Date(project.lastEditedAt))
    }

    NeonGlassPanel(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onOpen)
                .padding(12.dp)
                .testTag("project_card_${project.id}"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(width = 92.dp, height = 64.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(RkPanelElevated)
                    .border(1.dp, RkBorder, RoundedCornerShape(10.dp)),
                contentAlignment = Alignment.Center
            ) {
                val thumbFile = project.thumbnailPath.takeIf { it.isNotBlank() }?.let { File(it) }
                if (thumbFile != null && thumbFile.exists()) {
                    Image(
                        painter = rememberAsyncImagePainter(thumbFile),
                        contentDescription = project.name,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Icon(Icons.Filled.PlayCircle, contentDescription = null, tint = RkPrimaryRed, modifier = Modifier.size(28.dp))
                }
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(4.dp)
                        .background(RkBackground.copy(alpha = 0.85f), RoundedCornerShape(4.dp))
                        .padding(horizontal = 4.dp, vertical = 1.dp)
                ) {
                    Text(
                        formatDurationShort(project.durationMs),
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = JetBrainsMonoFontFamily,
                        color = RkTextPrimary
                    )
                }
            }

            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = project.name,
                    style = MaterialTheme.typography.titleMedium,
                    color = RkTextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "${project.resolution} • ${project.frameRate}FPS • ${project.aspectRatio}",
                        style = MaterialTheme.typography.labelSmall,
                        color = RkSoftRed
                    )
                }
                Text(
                    text = "Edited $dateStr • Local Studio Project",
                    style = MaterialTheme.typography.bodySmall,
                    color = RkTextSecondary
                )
            }

            Box {
                IconButton(
                    onClick = { menuExpanded = true },
                    modifier = Modifier.testTag("project_menu_${project.id}")
                ) {
                    Icon(Icons.Filled.MoreVert, contentDescription = "Project options", tint = RkTextSecondary)
                }
                DropdownMenu(
                    expanded = menuExpanded,
                    onDismissRequest = { menuExpanded = false },
                    modifier = Modifier.background(RkPanelElevated)
                ) {
                    DropdownMenuItem(
                        text = { Text("Rename", color = RkTextPrimary) },
                        leadingIcon = { Icon(Icons.Filled.Edit, null, tint = RkTextPrimary) },
                        onClick = { menuExpanded = false; onRename() }
                    )
                    DropdownMenuItem(
                        text = { Text("Duplicate", color = RkTextPrimary) },
                        leadingIcon = { Icon(Icons.Filled.ContentCopy, null, tint = RkTextPrimary) },
                        onClick = { menuExpanded = false; onDuplicate() }
                    )
                    DropdownMenuItem(
                        text = { Text("Backup to Cloud", color = RkTextPrimary) },
                        leadingIcon = { Icon(Icons.Filled.CloudUpload, null, tint = RkSoftRed) },
                        onClick = { menuExpanded = false; onCloudBackup() }
                    )
                    DropdownMenuItem(
                        text = { Text("Save JSON Backup", color = RkTextPrimary) },
                        leadingIcon = { Icon(Icons.Filled.SaveAlt, null, tint = RkTextPrimary) },
                        onClick = { menuExpanded = false; onExportJson() }
                    )
                    DropdownMenuItem(
                        text = { Text("Delete", color = RkNeonRed) },
                        leadingIcon = { Icon(Icons.Filled.Delete, null, tint = RkNeonRed) },
                        onClick = { menuExpanded = false; onDelete() }
                    )
                }
            }
        }
    }
}

@Composable
private fun TemplatePickerDialog(
    templates: List<VideoTemplateItem>,
    onDismiss: () -> Unit,
    onSelect: (VideoTemplateItem) -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = RkPanel,
        title = { Text("Pro Video Templates", color = RkTextPrimary) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Generates a real MP4 timeline with animated titles, beat audio, and color preset.", style = MaterialTheme.typography.bodySmall, color = RkTextSecondary)
                templates.forEach { tpl ->
                    Surface(
                        onClick = { onSelect(tpl) },
                        shape = RoundedCornerShape(12.dp),
                        color = RkPanelElevated,
                        border = BorderStroke(1.dp, RkBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(tpl.title, style = MaterialTheme.typography.titleSmall, color = RkTextPrimary)
                                Text("${tpl.category} • ${tpl.aspectRatio.label} • ${tpl.durationSec}s • ${tpl.colorPreset}", style = MaterialTheme.typography.bodySmall, color = RkTextSecondary)
                            }
                            Icon(Icons.Filled.PlayCircle, null, tint = RkPrimaryRed)
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close", color = RkTextSecondary) }
        }
    )
}

@Composable
private fun StockMediaDialog(
    items: List<StockMediaItem>,
    onDismiss: () -> Unit,
    onSelect: (StockMediaItem) -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = RkPanel,
        title = { Text("Stock Studio Footage", color = RkTextPrimary) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Synthesizes real hardware-encoded H.264 MP4 studio motion clips for immediate editing.", style = MaterialTheme.typography.bodySmall, color = RkTextSecondary)
                items.forEach { stock ->
                    Surface(
                        onClick = { onSelect(stock) },
                        shape = RoundedCornerShape(12.dp),
                        color = RkPanelElevated,
                        border = BorderStroke(1.dp, RkBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(stock.title, style = MaterialTheme.typography.titleSmall, color = RkTextPrimary)
                                Text("${stock.category} • ${stock.durationSec}s H.264 MP4", style = MaterialTheme.typography.bodySmall, color = RkTextSecondary)
                            }
                            Icon(Icons.Filled.Add, null, tint = RkNeonRed)
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close", color = RkTextSecondary) }
        }
    )
}

@Composable
private fun CloudProjectsDialog(
    state: CloudUiState<List<CloudProjectDoc>>,
    isGuest: Boolean = false,
    isLinkingAccount: Boolean = false,
    onLinkGoogleAccount: () -> Unit = {},
    onRestore: (CloudProjectDoc) -> Unit,
    onDelete: (String) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = RkPanel,
        title = { Text("Cloud Projects (Firestore)", color = RkTextPrimary) },
        text = {
            if (isGuest) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Cloud Projects require a verified Google account to securely store and sync project backups across devices.",
                        style = MaterialTheme.typography.bodySmall,
                        color = RkTextPrimary
                    )
                    Text(
                        text = "Linking your Google account preserves all your existing local Guest projects and backs them up automatically.",
                        style = MaterialTheme.typography.bodySmall,
                        color = RkTextSecondary
                    )
                }
            } else {
                when (state) {
                    is CloudUiState.Loading -> {
                        Box(Modifier.fillMaxWidth().padding(20.dp), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(color = RkPrimaryRed)
                        }
                    }
                    is CloudUiState.Error -> {
                        Text(state.message, color = RkSoftRed, style = MaterialTheme.typography.bodySmall)
                    }
                    is CloudUiState.Success -> {
                        if (state.data.isEmpty()) {
                            Text(
                                "No cloud backups yet. Tap the menu (⋮) on any local project and choose 'Backup to Cloud'.",
                                style = MaterialTheme.typography.bodySmall,
                                color = RkTextSecondary
                            )
                        } else {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                state.data.forEach { doc ->
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = RkPanelElevated,
                                        border = BorderStroke(1.dp, RkBorder),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(10.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(doc.name, style = MaterialTheme.typography.titleSmall, color = RkTextPrimary, maxLines = 1)
                                                Text(
                                                    "${doc.resolution} • ${doc.aspectRatio} • ${doc.clipCount} clips • ${formatDurationShort(doc.durationMs)}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = RkSuccess
                                                )
                                            }
                                            TextButton(onClick = { onRestore(doc) }) {
                                                Text("Open", color = RkPrimaryRed)
                                            }
                                            IconButton(onClick = { onDelete(doc.id) }) {
                                                Icon(Icons.Filled.Delete, "Delete cloud backup", tint = RkTextSecondary, modifier = Modifier.size(18.dp))
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            if (isGuest) {
                Button(
                    onClick = onLinkGoogleAccount,
                    enabled = !isLinkingAccount,
                    colors = ButtonDefaults.buttonColors(containerColor = RkPrimaryRed),
                    modifier = Modifier.testTag("cloud_dialog_link_google_button")
                ) {
                    Text(if (isLinkingAccount) "Linking..." else "Sign in with Google")
                }
            } else {
                TextButton(onClick = onDismiss) { Text("Close", color = RkTextSecondary) }
            }
        },
        dismissButton = if (isGuest) {
            {
                TextButton(onClick = onDismiss) { Text("Keep Editing as Guest", color = RkTextSecondary) }
            }
        } else null
    )
}
