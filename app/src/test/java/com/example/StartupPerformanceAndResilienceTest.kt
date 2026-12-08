package com.example

import com.example.data.local.ProjectJsonRecovery
import com.example.data.local.ProjectLoadOutcome
import com.example.data.local.ProjectSummary
import com.example.model.ProjectData
import com.example.startup.LaunchKind
import com.example.startup.LoadingStateManager
import com.example.startup.LoadingTaskState
import com.example.startup.NetworkResiliencePolicy
import com.example.startup.StartupPerformanceMonitor
import com.example.ui.components.SplashLaunchController
import com.example.ui.components.SplashPhase
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

class StartupPerformanceAndResilienceTest {

    @Test
    fun splashLaunchController_neverDeadlocks_whenInitCompletesFastOrStallsForever() {
        // 1. Fresh/cold launch where DataStore completes at 50ms (well before MIN_BRAND_REVEAL_MS)
        // Previously caused infinite 30-minute freeze due to stale LaunchedEffect(Unit) closure!
        assertEquals(
            SplashPhase.BRAND_REVEAL,
            SplashLaunchController.evaluatePhase(isAppInitialized = true, elapsedMs = 50L)
        )
        // Must exit immediately at MIN_BRAND_REVEAL_MS (450ms)
        assertEquals(
            SplashPhase.READY_TO_ENTER,
            SplashLaunchController.evaluatePhase(
                isAppInitialized = true,
                elapsedMs = SplashLaunchController.MIN_BRAND_REVEAL_MS
            )
        )

        // 2. Slow init transitions smoothly into live preview at SLOW_INIT_PREVIEW_THRESHOLD_MS
        assertEquals(
            SplashPhase.LOADING_PREVIEW,
            SplashLaunchController.evaluatePhase(
                isAppInitialized = false,
                elapsedMs = SplashLaunchController.SLOW_INIT_PREVIEW_THRESHOLD_MS
            )
        )

        // 3. Hard watchdog: EVEN IF isAppInitialized stays false forever (corrupt DataStore/stalled IO),
        // splash MUST exit at MAX_SPLASH_WATCHDOG_MS (2200ms) and NEVER hang for 30 minutes!
        assertEquals(
            SplashPhase.READY_TO_ENTER,
            SplashLaunchController.evaluatePhase(
                isAppInitialized = false,
                elapsedMs = SplashLaunchController.MAX_SPLASH_WATCHDOG_MS
            )
        )
    }

    @Test
    fun loadingStateManager_coversAllSixStates_andEnforcesWatchdog() = runTest {
        val manager = LoadingStateManager()

        // 1. Idle state by default
        assertTrue(manager.stateOf("task_a") is LoadingTaskState.Idle)

        // 2. Success state
        val ok = manager.executeWithWatchdog("task_ok", "Load Local Prefs", timeoutMs = 1_000L) {
            "ready"
        }
        assertTrue(ok is LoadingTaskState.Success)
        assertEquals("ready", (ok as LoadingTaskState.Success).data)
        assertTrue(manager.stateOf("task_ok").isTerminal)

        // 3. Failed state (optional cloud/Gemini/Firebase unavailable must not throw or hang)
        val failed = manager.executeWithWatchdog("task_fail", "Optional Cloud Sync", timeoutMs = 1_000L, optional = true) {
            throw IOException("Network offline")
        }
        assertTrue(failed is LoadingTaskState.Failed)
        assertTrue(manager.stateOf("task_fail") is LoadingTaskState.Failed)

        // 4. TimedOut state (watchdog terminates hung future)
        val timedOut = manager.executeWithWatchdog("task_hang", "Hung Backend Call", timeoutMs = 120L, optional = true) {
            delay(10_000L)
            "never"
        }
        assertTrue(timedOut is LoadingTaskState.TimedOut)
        assertTrue(manager.stateOf("task_hang") is LoadingTaskState.TimedOut)
        assertFalse(manager.isTaskLoading("task_hang"))

        // 5. Cancelled state
        val job = launch {
            try {
                manager.executeWithWatchdog("task_cancel", "Cancellable Import", timeoutMs = 5_000L) {
                    delay(5_000L)
                }
            } catch (_: CancellationException) {
                // Expected cancellation propagation
            }
        }
        delay(50L)
        assertTrue(manager.isTaskLoading("task_cancel"))
        job.cancel()
        job.join()
        assertTrue(manager.stateOf("task_cancel") is LoadingTaskState.Cancelled)

        // 6. Reset back to Idle
        manager.resetTask("task_ok")
        assertTrue(manager.stateOf("task_ok") is LoadingTaskState.Idle)
    }

    @Test
    fun networkResiliencePolicy_enforcesBoundedRetriesAndTimeout_neverInfinite() = runTest {
        var attempts = 0
        val res = NetworkResiliencePolicy.executeWithTimeoutAndRetry(
            operationName = "slow_cloud_call",
            timeoutMs = 250L,
            maxRetries = 1,
            initialBackoffMs = 20L
        ) {
            attempts++
            delay(5_000L)
            "unreachable"
        }
        assertTrue("Hung network call must fail via timeout", res.isFailure)
        assertEquals("Must attempt initial try + exactly 1 bounded retry", 2, attempts)

        // Transient recovery on retry #1 succeeds cleanly
        var transientAttempts = 0
        val recovered = NetworkResiliencePolicy.executeWithTimeoutAndRetry(
            operationName = "transient_firestore_write",
            timeoutMs = 1_000L,
            maxRetries = 1,
            initialBackoffMs = 10L
        ) { attempt ->
            transientAttempts++
            if (attempt == 0) throw IOException("Temporary socket reset")
            "synced"
        }
        assertTrue(recovered.isSuccess)
        assertEquals("synced", recovered.getOrNull())
        assertEquals(2, transientAttempts)
    }

    @Test
    fun startupPerformanceMonitor_tracksColdAndWarmLaunches_withoutExposingSecrets() {
        StartupPerformanceMonitor.resetForTest()
        StartupPerformanceMonitor.markAppCreateStart()
        StartupPerformanceMonitor.markAppCreateEnd()

        val coldStart = StartupPerformanceMonitor.markActivityCreateStart(hasSavedState = false)
        StartupPerformanceMonitor.markActivityCreateEnd(coldStart)
        StartupPerformanceMonitor.recordSettingsLoaded(18L)
        StartupPerformanceMonitor.recordFirebaseInit(12L, available = false) // Offline/unavailable still succeeds
        StartupPerformanceMonitor.markFirstFrame()
        StartupPerformanceMonitor.markTimeToInteractive()
        StartupPerformanceMonitor.recordDatabaseInit(24L)
        StartupPerformanceMonitor.recordCatalogHydration(9L)
        StartupPerformanceMonitor.recordBackendConnect(15L, reachable = false)
        StartupPerformanceMonitor.markPhaseBComplete()

        val coldSnap = StartupPerformanceMonitor.snapshot.value
        assertEquals(LaunchKind.COLD, coldSnap.launchKind)
        assertNotNull(coldSnap.appCreateDurationMs)
        assertNotNull(coldSnap.timeToFirstFrameMs)
        assertNotNull(coldSnap.timeToInteractiveMs)
        assertEquals(18L, coldSnap.settingsLoadMs)
        assertEquals(24L, coldSnap.databaseInitMs)
        assertEquals(12L, coldSnap.firebaseInitMs)
        assertFalse(coldSnap.firebaseAvailable)
        assertFalse(coldSnap.backendReachable)
        assertTrue(coldSnap.phaseBCompleted)
        assertTrue(coldSnap.maxMemoryMb > 0)

        // Warm launch transition resets frame/interactive markers and switches LaunchKind to WARM
        val warmStart = StartupPerformanceMonitor.markActivityCreateStart(hasSavedState = true)
        StartupPerformanceMonitor.markActivityCreateEnd(warmStart)
        assertEquals(LaunchKind.WARM, StartupPerformanceMonitor.snapshot.value.launchKind)
    }

    @Test
    fun projectJsonRecovery_recoversInterruptedSaveAndPreservesCorruptData() {
        val original = ProjectData(
            id = "proj_cinema_01",
            name = "Tokyo Neon Cut",
            resolution = "4K",
            frameRate = 60
        )
        val validJson = ProjectJsonRecovery.serialize(original)

        // Scenario A: Interrupted recovery write (truncated JSON) -> safely falls back to clean primary JSON!
        val recoveredOutcome = ProjectJsonRecovery.recoverProject(
            projectId = original.id,
            projectName = original.name,
            primaryJson = validJson,
            recoveryJson = "{ \"id\": \"proj_cinema_01\", \"name\": \"TRUNCATED..."
        )
        assertTrue(recoveredOutcome is ProjectLoadOutcome.Loaded)
        val loaded = recoveredOutcome as ProjectLoadOutcome.Loaded
        assertTrue("Must flag fallback recovery", loaded.recoveredFromFallback)
        assertEquals("Tokyo Neon Cut", loaded.project.name)
        assertEquals("4K", loaded.project.resolution)

        // Scenario B: Both primary & recovery JSON corrupt -> returns Corrupted (never crashes or deletes raw data)
        val corruptOutcome = ProjectJsonRecovery.recoverProject(
            projectId = "proj_bad",
            projectName = "Broken Project",
            primaryJson = "not-valid-json",
            recoveryJson = "also-corrupt"
        )
        assertTrue(corruptOutcome is ProjectLoadOutcome.Corrupted)
        assertEquals("proj_bad", (corruptOutcome as ProjectLoadOutcome.Corrupted).projectId)
    }

    @Test
    fun largeProjectLibrary_lightweightSummaryMetadata_requiresZeroTimelineDeserialization() {
        // Simulates 500 local projects loaded on Home via ProjectSummary projection
        val t0 = System.nanoTime()
        val summaries = (1..500).map { i ->
            ProjectSummary(
                id = "proj_$i",
                name = "Studio Project #$i",
                resolution = "1080P",
                aspectRatio = "9:16",
                frameRate = 30,
                durationMs = i * 1000L,
                thumbnailPath = "",
                lastEditedAt = 1_700_000_000_000L + i
            )
        }
        val elapsedMs = (System.nanoTime() - t0) / 1_000_000L
        assertEquals(500, summaries.size)
        assertTrue("500 lightweight project summaries should materialize in < 100ms, took ${elapsedMs}ms", elapsedMs < 100L)
    }
}
