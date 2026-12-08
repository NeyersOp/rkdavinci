package com.example

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.data.firebase.configureAppCheck
import com.example.data.firebase.onGoogleSignInClicked
import com.example.data.firebase.performGoogleSignOut
import com.example.data.firebase.safeAuthStateFlow
import com.example.data.firebase.safeCurrentFirebaseUser
import com.example.data.preferences.GuestSessionPolicy
import com.example.media.PreviewCacheManager
import com.example.model.WorkspacePage
import com.example.startup.StartupPerformanceMonitor
import com.example.startup.monotonicNowMs
import com.example.ui.ai.AiStudioScreen
import com.example.ui.auth.AuthScreen
import com.example.ui.components.RKeidtDestination
import com.example.ui.components.RkDaVinciSplashScreen
import com.example.ui.editor.EditorScreen
import com.example.ui.home.HomeScreen
import com.example.ui.settings.SettingsScreen
import com.example.ui.theme.RKeidtTheme
import com.example.ui.theme.RkBackground
import com.example.viewmodel.EditorViewModel
import com.example.viewmodel.HomeViewModel
import com.example.viewmodel.SettingsViewModel

private const val ROUTE_HOME = "home"
private const val ROUTE_EDITOR = "editor/{projectId}?tab={tab}"
private const val ROUTE_AI_STUDIO = "ai_studio"
private const val ROUTE_SETTINGS = "settings"

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        val activityStartMs = StartupPerformanceMonitor.markActivityCreateStart(savedInstanceState != null)
        super.onCreate(savedInstanceState)

        // Initialize Firebase App Check safely before any Firebase AI Logic / Firestore calls (fast local setup, never blocks on network)
        val fbStart = monotonicNowMs()
        val appCheckOk = runCatching {
            configureAppCheck(applicationContext, intent)
            true
        }.getOrDefault(false)
        StartupPerformanceMonitor.recordFirebaseInit(monotonicNowMs() - fbStart, available = appCheckOk)

        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
        )

        setContent {
            RKeidtTheme {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(RkBackground)
                ) {
                    RKeidtRootApp(activityViewModelStoreOwner = this@MainActivity)
                }
            }
        }

        // Measure genuine Time-To-First-Frame and kick off Phase B background startup strictly after frame 1
        window.decorView.post {
            StartupPerformanceMonitor.markFirstFrame()
            (application as? RKeidtApp)?.triggerBackgroundStartup()
        }

        StartupPerformanceMonitor.markActivityCreateEnd(activityStartMs)
    }

    @Deprecated("Deprecated in Java")
    override fun onLowMemory() {
        super.onLowMemory()
        PreviewCacheManager.trimMemory()
    }
}

@Composable
private fun RKeidtRootApp(
    activityViewModelStoreOwner: ViewModelStoreOwner
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    // Phase A: Only lightweight SettingsViewModel is needed at startup
    val settingsViewModel: SettingsViewModel = viewModel(
        key = "settings_global",
        factory = SettingsViewModel.Factory
    )
    val settings by settingsViewModel.settings.collectAsStateWithLifecycle()
    val isSettingsLoaded by settingsViewModel.isSettingsLoaded.collectAsStateWithLifecycle()
    val isOnline by settingsViewModel.isOnline.collectAsStateWithLifecycle()

    // Apply user-chosen Responsive UI Scale (70% - 140%) globally via LocalDensity
    val baseDensity = LocalDensity.current
    val scaledDensity = remember(baseDensity, settings.uiScale) {
        val factor = settings.uiScale.coerceIn(0.70f, 1.40f)
        Density(
            density = baseDensity.density * factor,
            fontScale = baseDensity.fontScale
        )
    }

    // Safe auth state flow — never crashes or blocks if Firebase is unavailable/offline
    val authUser by remember { safeAuthStateFlow() }
        .collectAsStateWithLifecycle(initialValue = safeCurrentFirebaseUser())

    var isLinkingAccount by remember { mutableStateOf(false) }
    var pendingPostLinkMigration by rememberSaveable { mutableStateOf(false) }
    var splashCompleted by rememberSaveable { mutableStateOf(false) }
    var lastOpenedProjectId by rememberSaveable { mutableStateOf<String?>(null) }

    LaunchedEffect(settings.offlineModePreferred) {
        if (settings.offlineModePreferred) {
            settingsViewModel.setForceOfflineMode(true)
        }
    }

    LaunchedEffect(settings.previewCacheLimitMb) {
        PreviewCacheManager.updateDiskLimitMb(settings.previewCacheLimitMb)
    }

    LaunchedEffect(splashCompleted) {
        if (splashCompleted) {
            StartupPerformanceMonitor.markTimeToInteractive()
        }
    }

    CompositionLocalProvider(LocalDensity provides scaledDensity) {
        val user = authUser
        val hasActiveGuestSession = settings.guestSessionActive

        // Lightweight animated RK DaVinci splash: waits ONLY for minimal local settings (with 2.2s hard watchdog)
        // Never waits for Firebase network, Gemini AI, online effects, or templates.
        if (!splashCompleted) {
            RkDaVinciSplashScreen(
                isAppInitialized = isSettingsLoaded,
                appSoundsEnabled = settings.appSoundsEnabled,
                statusLabel = if (isSettingsLoaded) "Entering RK DaVinci Studio..." else "Preparing studio workspace...",
                onFinished = { splashCompleted = true }
            )
        } else if (user == null && !hasActiveGuestSession) {
            AuthScreen(
                isOnline = isOnline,
                onAuthSuccess = {
                    settingsViewModel.completeGuestToGoogleLink()
                },
                onContinueAsGuest = {
                    settingsViewModel.startGuestSession()
                }
            )
        } else {
            val isGuestSession = (user == null)
            val sessionUid = user?.uid
                ?: settings.guestId.ifBlank { GuestSessionPolicy.LEGACY_OFFLINE_ID }
            val navController = rememberNavController()
            val homeViewModel: HomeViewModel = viewModel(
                key = "home_$sessionUid",
                factory = HomeViewModel.provideFactory(sessionUid)
            )
            val projectSummaries by homeViewModel.projectSummaries.collectAsStateWithLifecycle()

            // After a Guest successfully links their Google account, preserve all local projects/settings
            // and non-destructively back up existing local projects to Firestore Cloud Projects.
            LaunchedEffect(user?.uid, pendingPostLinkMigration) {
                if (user != null && pendingPostLinkMigration) {
                    pendingPostLinkMigration = false
                    homeViewModel.migrateLocalProjectsToCloud { synced, total ->
                        val msg = if (total > 0) {
                            "Google account linked! All $total local project(s) & settings preserved ($synced backed up to Cloud)."
                        } else {
                            "Google account linked! Your settings are preserved and Cloud Sync is now active."
                        }
                        settingsViewModel.showFeedback(msg)
                        homeViewModel.setStatusMessage(msg)
                    }
                }
            }

            // Real in-place Google Sign-In & Guest Account Linking (never deletes or overwrites guest data)
            val linkGoogleAccountInPlace: () -> Unit = {
                if (!isOnline) {
                    val offlineMsg = "Connect to the internet to link a Google account. Your guest projects remain saved locally."
                    settingsViewModel.showFeedback(offlineMsg)
                    homeViewModel.setStatusMessage(offlineMsg)
                } else if (!isLinkingAccount) {
                    isLinkingAccount = true
                    onGoogleSignInClicked(
                        context = context,
                        credentialManager = credentialManager,
                        scope = scope,
                        onAuthSuccess = {
                            isLinkingAccount = false
                            pendingPostLinkMigration = true
                            settingsViewModel.completeGuestToGoogleLink()
                        },
                        onAuthError = { err ->
                            isLinkingAccount = false
                            val safeMsg = "Account linking failed ($err). Your guest projects remain safely saved locally."
                            settingsViewModel.showFeedback(safeMsg)
                            homeViewModel.setStatusMessage(safeMsg)
                        },
                        onAuthCancelled = {
                            isLinkingAccount = false
                            val cancelMsg = "Google sign-in cancelled. Your guest projects remain saved locally."
                            settingsViewModel.showFeedback(cancelMsg)
                            homeViewModel.setStatusMessage(cancelMsg)
                        }
                    )
                }
            }

            val syncAllLocalProjectsToCloud: () -> Unit = {
                homeViewModel.migrateLocalProjectsToCloud { synced, total ->
                    val msg = if (total == 0) {
                        "No local projects to back up yet."
                    } else {
                        "Synced $synced of $total local project(s) to Cloud Projects."
                    }
                    settingsViewModel.showFeedback(msg)
                    homeViewModel.setStatusMessage(msg)
                }
            }

            val performSignOutOrSwitchLogin: () -> Unit = {
                settingsViewModel.exitGuestSession()
                if (user != null) {
                    performGoogleSignOut(
                        credentialManager = credentialManager,
                        scope = scope
                    )
                }
            }

            val openEditorWorkspace: (WorkspacePage) -> Unit = { workspace ->
                val summaries = homeViewModel.projectSummaries.value
                val targetId = lastOpenedProjectId?.takeIf { id -> summaries.any { it.id == id } }
                    ?: summaries.firstOrNull()?.id
                if (targetId != null) {
                    lastOpenedProjectId = targetId
                    navController.navigate("editor/$targetId?tab=${workspace.name}") {
                        launchSingleTop = true
                    }
                } else {
                    homeViewModel.createEmptyProject("Studio ${workspace.label}") { newId ->
                        lastOpenedProjectId = newId
                        navController.navigate("editor/$newId?tab=${workspace.name}") {
                            launchSingleTop = true
                        }
                    }
                }
            }

            val navigateToAiStudio: () -> Unit = {
                val existing = homeViewModel.projectSummaries.value.firstOrNull()
                if (existing != null) {
                    lastOpenedProjectId = existing.id
                    navController.navigate(ROUTE_AI_STUDIO) {
                        launchSingleTop = true
                    }
                } else {
                    homeViewModel.createEmptyProject("AI Studio Edit") { newId ->
                        lastOpenedProjectId = newId
                        navController.navigate(ROUTE_AI_STUDIO) {
                            launchSingleTop = true
                        }
                    }
                }
            }

            val navigateToDestination: (RKeidtDestination) -> Unit = { destination ->
                when (destination) {
                    RKeidtDestination.HOME -> {
                        navController.navigate(ROUTE_HOME) {
                            popUpTo(ROUTE_HOME) { inclusive = false }
                            launchSingleTop = true
                        }
                    }
                    RKeidtDestination.EDIT -> openEditorWorkspace(WorkspacePage.EDIT)
                    RKeidtDestination.FUSION -> openEditorWorkspace(WorkspacePage.FUSION)
                    RKeidtDestination.COLOR -> openEditorWorkspace(WorkspacePage.COLOR)
                    RKeidtDestination.FAIRLIGHT -> openEditorWorkspace(WorkspacePage.FAIRLIGHT)
                    RKeidtDestination.AI_STUDIO -> navigateToAiStudio()
                    RKeidtDestination.SETTINGS -> {
                        navController.navigate(ROUTE_SETTINGS) {
                            launchSingleTop = true
                        }
                    }
                }
            }

            NavHost(
                navController = navController,
                startDestination = ROUTE_HOME,
                enterTransition = { fadeIn(animationSpec = tween(220)) },
                exitTransition = { fadeOut(animationSpec = tween(180)) },
                popEnterTransition = { fadeIn(animationSpec = tween(220)) },
                popExitTransition = { fadeOut(animationSpec = tween(180)) }
            ) {
                composable(ROUTE_HOME) {
                    HomeScreen(
                        viewModel = homeViewModel,
                        guestId = settings.guestId,
                        isLinkingAccount = isLinkingAccount,
                        onOpenProject = { projectId ->
                            lastOpenedProjectId = projectId
                            navController.navigate("editor/$projectId?tab=${WorkspacePage.EDIT.name}")
                        },
                        onOpenAiStudio = navigateToAiStudio,
                        onOpenSettings = {
                            navController.navigate(ROUTE_SETTINGS) { launchSingleTop = true }
                        },
                        onNavigateDestination = navigateToDestination,
                        onLinkGoogleAccount = linkGoogleAccountInPlace,
                        onSignOut = performSignOutOrSwitchLogin
                    )
                }

                composable(
                    route = ROUTE_EDITOR,
                    arguments = listOf(
                        navArgument("projectId") { type = NavType.StringType },
                        navArgument("tab") {
                            type = NavType.StringType
                            defaultValue = WorkspacePage.EDIT.name
                        }
                    )
                ) { backStackEntry ->
                    // Phase C on-demand: EditorViewModel is created lazily only when Editor is opened,
                    // yet scoped to activityViewModelStoreOwner so edits survive Guest -> Google linking.
                    val editorViewModel: EditorViewModel = viewModel(
                        viewModelStoreOwner = activityViewModelStoreOwner,
                        key = "editor_studio_shared",
                        factory = EditorViewModel.Factory
                    )
                    val projectId = backStackEntry.arguments?.getString("projectId").orEmpty()
                    val tabArg = backStackEntry.arguments?.getString("tab") ?: WorkspacePage.EDIT.name
                    val initialWorkspace = WorkspacePage.entries.firstOrNull { it.name == tabArg } ?: WorkspacePage.EDIT
                    LaunchedEffect(projectId) {
                        if (projectId.isNotBlank()) lastOpenedProjectId = projectId
                    }
                    EditorScreen(
                        projectId = projectId,
                        initialWorkspace = initialWorkspace,
                        viewModel = editorViewModel,
                        settingsViewModel = settingsViewModel,
                        onNavigateBack = { navController.popBackStack() },
                        onOpenAiStudio = {
                            navController.navigate(ROUTE_AI_STUDIO) { launchSingleTop = true }
                        },
                        onOpenSettings = {
                            navController.navigate(ROUTE_SETTINGS) { launchSingleTop = true }
                        }
                    )
                }

                composable(ROUTE_AI_STUDIO) {
                    // Phase C on-demand: AI Studio shares the activity-scoped EditorViewModel only when opened
                    val editorViewModel: EditorViewModel = viewModel(
                        viewModelStoreOwner = activityViewModelStoreOwner,
                        key = "editor_studio_shared",
                        factory = EditorViewModel.Factory
                    )
                    LaunchedEffect(lastOpenedProjectId, projectSummaries.size) {
                        val current = editorViewModel.project.value
                        val targetId = lastOpenedProjectId ?: projectSummaries.firstOrNull()?.id
                        if (targetId != null && (current.id != targetId && current.clips.isEmpty() && current.name == "Untitled Project")) {
                            editorViewModel.loadProject(targetId)
                        }
                    }
                    AiStudioScreen(
                        viewModel = editorViewModel,
                        settings = settings,
                        isGuestSession = isGuestSession,
                        isLinkingAccount = isLinkingAccount,
                        onLinkGoogleAccount = linkGoogleAccountInPlace,
                        onNavigateBack = { navController.popBackStack() },
                        onOpenActiveProjectInEditor = { activeId ->
                            lastOpenedProjectId = activeId
                            navController.navigate("editor/$activeId?tab=${WorkspacePage.EDIT.name}") {
                                launchSingleTop = true
                            }
                        },
                        onNavigateDestination = navigateToDestination
                    )
                }

                composable(ROUTE_SETTINGS) {
                    SettingsScreen(
                        viewModel = settingsViewModel,
                        localProjectCount = projectSummaries.size,
                        isGuestSession = isGuestSession,
                        isLinkingAccount = isLinkingAccount,
                        onLinkGoogleAccount = linkGoogleAccountInPlace,
                        onSyncLocalProjectsToCloud = syncAllLocalProjectsToCloud,
                        onNavigateBack = { navController.popBackStack() },
                        onNavigateDestination = navigateToDestination,
                        onSignOut = performSignOutOrSwitchLogin
                    )
                }
            }
        }
    }
}
