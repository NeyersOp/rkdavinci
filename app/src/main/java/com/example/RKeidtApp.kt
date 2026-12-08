package com.example

import android.app.Application
import android.content.ComponentCallbacks2
import com.example.ai.AiStudioRepository
import com.example.data.firebase.CloudProjectsRepository
import com.example.data.local.ContentCatalogManager
import com.example.data.local.ProjectRepository
import com.example.data.local.RKeidtDatabase
import com.example.data.network.NetworkMonitor
import com.example.data.preferences.SettingsRepository
import com.example.media.MediaImportEngine
import com.example.media.PreviewCacheManager
import com.example.media.RealExportEngine
import com.example.startup.BackgroundStartupCoordinator
import com.example.startup.StartupPerformanceMonitor
import com.google.firebase.FirebaseApp

/**
 * Lazy, phased dependency container for RK DaVinci.
 * Phase A (startup) allocates ZERO heavy services on the main thread;
 * Database, Cloud/Firestore, Media3 Export, and Gemini AI repositories initialize
 * lazily in Phase B (background IO) or Phase C (on-demand when opened).
 */
class RKeidtContainer(private val app: Application) {
    val settingsRepository: SettingsRepository by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        SettingsRepository(app)
    }

    val networkMonitor: NetworkMonitor by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        NetworkMonitor(app)
    }

    val database: RKeidtDatabase by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        RKeidtDatabase.getInstance(app)
    }

    val projectRepository: ProjectRepository by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        ProjectRepository(database.projectDao(), app)
    }

    val cloudProjectsRepository: CloudProjectsRepository by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        CloudProjectsRepository(app)
    }

    val mediaImportEngine: MediaImportEngine by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        MediaImportEngine(app)
    }

    val realExportEngine: RealExportEngine by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        RealExportEngine(app)
    }

    val aiStudioRepository: AiStudioRepository by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        AiStudioRepository(app, mediaImportEngine)
    }
}

class RKeidtApp : Application() {
    lateinit var container: RKeidtContainer
        private set

    override fun onCreate() {
        StartupPerformanceMonitor.markAppCreateStart()
        super.onCreate()
        // Phase A: Minimal container shell only — zero blocking disk/DB/Firebase/JSON work on main thread.
        container = RKeidtContainer(this)
        StartupPerformanceMonitor.markAppCreateEnd()
    }

    /**
     * Phase B: Triggered strictly AFTER MainActivity renders its first frame.
     * Hydrates optional persisted catalog, warms Room DB, and checks cloud readiness on Dispatchers.IO.
     */
    fun triggerBackgroundStartup() {
        val appContext = applicationContext
        BackgroundStartupCoordinator.triggerPhaseB(
            hydrateCatalog = {
                ContentCatalogManager.loadPersistedCatalog(appContext)
            },
            warmDatabase = {
                // Touch Room instance off main thread so subsequent Home/Editor queries are instant
                runCatching { container.database.openHelper.readableDatabase }
            },
            checkFirebaseAndBackend = {
                val firebaseOk = runCatching {
                    FirebaseApp.getApps(appContext).isNotEmpty() || FirebaseApp.initializeApp(appContext) != null
                }.getOrDefault(false)
                val online = runCatching { container.networkMonitor.checkCurrentConnectivity() }.getOrDefault(false)
                firebaseOk to online
            }
        )
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW) {
            PreviewCacheManager.trimMemory()
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onLowMemory() {
        super.onLowMemory()
        PreviewCacheManager.trimMemory()
    }
}
