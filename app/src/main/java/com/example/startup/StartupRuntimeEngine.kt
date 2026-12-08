package com.example.startup

import android.os.Build
import android.os.SystemClock
import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

private const val TAG = "RkStartupPerf"

/**
 * Reliable, exhaustive loading state machine for RK DaVinci.
 * Every tracked operation must transition cleanly to one of these states
 * and can never remain active forever thanks to watchdog timeout guards.
 */
sealed interface LoadingTaskState<out T> {
    data object Idle : LoadingTaskState<Nothing>
    data class Loading(
        val message: String = "Loading...",
        val progress: Float? = null,
        val startedAtMs: Long = monotonicNowMs()
    ) : LoadingTaskState<Nothing>

    data class Success<T>(
        val data: T,
        val durationMs: Long = 0L
    ) : LoadingTaskState<T>

    data class Failed(
        val message: String,
        val recoverable: Boolean = true,
        val durationMs: Long = 0L
    ) : LoadingTaskState<Nothing>

    data class Cancelled(
        val reason: String = "Cancelled by user",
        val durationMs: Long = 0L
    ) : LoadingTaskState<Nothing>

    data class TimedOut(
        val timeoutMs: Long,
        val message: String = "Operation timed out",
        val durationMs: Long = timeoutMs
    ) : LoadingTaskState<Nothing>

    val isTerminal: Boolean
        get() = this is Success || this is Failed || this is Cancelled || this is TimedOut

    val isActive: Boolean
        get() = this is Loading
}

/**
 * Snapshot of a tracked startup or runtime loading task for UI indicators & diagnostics.
 */
data class TrackedTaskRecord(
    val taskId: String,
    val label: String,
    val optional: Boolean,
    val state: LoadingTaskState<Unit>
)

/**
 * Centralized Loading State Manager with mandatory watchdog protection.
 * Guarantees that:
 * - No loading task can hang indefinitely.
 * - Optional cloud/AI service failures never block the main editor.
 * - Tasks can be cancelled cleanly and always reach a terminal state.
 */
class LoadingStateManager(
    private val clockMs: () -> Long = { monotonicNowMs() }
) {
    private val _tasks = MutableStateFlow<Map<String, TrackedTaskRecord>>(emptyMap())
    val tasks: StateFlow<Map<String, TrackedTaskRecord>> = _tasks.asStateFlow()

    private val activeJobs = ConcurrentHashMap<String, Job>()

    fun stateOf(taskId: String): LoadingTaskState<Unit> =
        _tasks.value[taskId]?.state ?: LoadingTaskState.Idle

    fun isTaskLoading(taskId: String): Boolean = stateOf(taskId).isActive

    fun resetTask(taskId: String) {
        activeJobs.remove(taskId)?.cancel()
        _tasks.update { current ->
            val existing = current[taskId] ?: return@update current
            current + (taskId to existing.copy(state = LoadingTaskState.Idle))
        }
    }

    fun cancelTask(taskId: String, reason: String = "Cancelled") {
        val started = (_tasks.value[taskId]?.state as? LoadingTaskState.Loading)?.startedAtMs ?: clockMs()
        activeJobs.remove(taskId)?.cancel()
        _tasks.update { current ->
            val existing = current[taskId] ?: TrackedTaskRecord(taskId, taskId, true, LoadingTaskState.Idle)
            current + (taskId to existing.copy(
                state = LoadingTaskState.Cancelled(reason, (clockMs() - started).coerceAtLeast(0L))
            ))
        }
    }

    fun updateProgress(taskId: String, message: String, progress: Float? = null) {
        _tasks.update { current ->
            val existing = current[taskId] ?: return@update current
            val started = (existing.state as? LoadingTaskState.Loading)?.startedAtMs ?: clockMs()
            current + (taskId to existing.copy(
                state = LoadingTaskState.Loading(message, progress?.coerceIn(0f, 1f), started)
            ))
        }
    }

    /**
     * Executes [block] under a strict [timeoutMs] watchdog.
     * Always transitions [taskId] to Success, Failed, Cancelled, or TimedOut.
     */
    suspend fun <T> executeWithWatchdog(
        taskId: String,
        label: String,
        timeoutMs: Long,
        optional: Boolean = true,
        block: suspend () -> T
    ): LoadingTaskState<T> {
        val start = clockMs()
        _tasks.update {
            it + (taskId to TrackedTaskRecord(
                taskId = taskId,
                label = label,
                optional = optional,
                state = LoadingTaskState.Loading(message = label, progress = null, startedAtMs = start)
            ))
        }

        return try {
            val value = withTimeout(timeoutMs.coerceAtLeast(100L)) {
                block()
            }
            val elapsed = (clockMs() - start).coerceAtLeast(0L)
            recordTerminal(taskId, label, optional, LoadingTaskState.Success(Unit, elapsed))
            LoadingTaskState.Success(value, elapsed)
        } catch (te: TimeoutCancellationException) {
            val elapsed = (clockMs() - start).coerceAtLeast(0L)
            val msg = "$label timed out after ${timeoutMs}ms"
            safeLogWarn("Task [$taskId] timed out in ${elapsed}ms (optional=$optional)")
            recordTerminal(taskId, label, optional, LoadingTaskState.TimedOut(timeoutMs, msg, elapsed))
            LoadingTaskState.TimedOut(timeoutMs, msg, elapsed)
        } catch (ce: CancellationException) {
            val elapsed = (clockMs() - start).coerceAtLeast(0L)
            recordTerminal(taskId, label, optional, LoadingTaskState.Cancelled("Cancelled", elapsed))
            throw ce
        } catch (t: Throwable) {
            val elapsed = (clockMs() - start).coerceAtLeast(0L)
            val safeErr = t.message?.take(120) ?: t::class.java.simpleName
            safeLogWarn("Task [$taskId] failed in ${elapsed}ms (optional=$optional): $safeErr")
            recordTerminal(taskId, label, optional, LoadingTaskState.Failed(safeErr, recoverable = true, durationMs = elapsed))
            LoadingTaskState.Failed(safeErr, recoverable = true, durationMs = elapsed)
        } finally {
            activeJobs.remove(taskId)
        }
    }

    /**
     * Launches a guarded background task and tracks its [Job] for cancellation.
     */
    fun launchGuarded(
        scope: CoroutineScope,
        taskId: String,
        label: String,
        timeoutMs: Long,
        optional: Boolean = true,
        block: suspend () -> Unit
    ): Job {
        activeJobs.remove(taskId)?.cancel()
        val job = scope.launch {
            executeWithWatchdog(taskId, label, timeoutMs, optional, block)
        }
        activeJobs[taskId] = job
        return job
    }

    private fun recordTerminal(
        taskId: String,
        label: String,
        optional: Boolean,
        terminal: LoadingTaskState<Unit>
    ) {
        _tasks.update {
            it + (taskId to TrackedTaskRecord(taskId, label, optional, terminal))
        }
    }
}

/**
 * Bounded network timeout and retry policy.
 * Never retries infinitely and always propagates coroutine cancellation.
 */
object NetworkResiliencePolicy {
    const val CONNECT_TIMEOUT_MS = 8_000L
    const val READ_TIMEOUT_MS = 12_000L
    const val AUTH_AUTO_CHECK_TIMEOUT_MS = 3_500L
    const val AUTH_SIGN_IN_TIMEOUT_MS = 20_000L
    const val FIRESTORE_OP_TIMEOUT_MS = 10_000L
    const val AI_TEXT_TIMEOUT_MS = 35_000L
    const val AI_IMAGE_TIMEOUT_MS = 45_000L
    const val MAX_TRANSIENT_RETRIES = 1
    const val INITIAL_RETRY_BACKOFF_MS = 450L

    /**
     * Runs a network operation with strict timeout and bounded retries (never infinite).
     */
    suspend fun <T> executeWithTimeoutAndRetry(
        operationName: String,
        timeoutMs: Long = READ_TIMEOUT_MS,
        maxRetries: Int = MAX_TRANSIENT_RETRIES,
        initialBackoffMs: Long = INITIAL_RETRY_BACKOFF_MS,
        isRetryable: (Throwable) -> Boolean = { it is TimeoutCancellationException || it is java.io.IOException },
        block: suspend (attempt: Int) -> T
    ): Result<T> {
        val safeRetries = maxRetries.coerceIn(0, 2)
        var lastError: Throwable? = null

        for (attempt in 0..safeRetries) {
            try {
                val result = withTimeout(timeoutMs.coerceAtLeast(250L)) {
                    block(attempt)
                }
                return Result.success(result)
            } catch (te: TimeoutCancellationException) {
                lastError = te
                safeLogWarn("Network op [$operationName] timed out on attempt ${attempt + 1}/${safeRetries + 1} (${timeoutMs}ms)")
                if (attempt < safeRetries && isRetryable(te)) {
                    delay(initialBackoffMs * (attempt + 1))
                } else {
                    break
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                lastError = t
                val retry = attempt < safeRetries && isRetryable(t)
                safeLogWarn("Network op [$operationName] failed on attempt ${attempt + 1}/${safeRetries + 1}: ${t::class.java.simpleName}")
                if (retry) {
                    delay(initialBackoffMs * (attempt + 1))
                } else {
                    break
                }
            }
        }

        return Result.failure(
            lastError ?: IllegalStateException("$operationName failed")
        )
    }
}

enum class LaunchKind(val label: String) {
    COLD("Cold Launch"),
    WARM("Warm Launch")
}

data class StartupDiagnosticsSnapshot(
    val launchKind: LaunchKind = LaunchKind.COLD,
    val appCreateDurationMs: Long? = null,
    val activityCreateDurationMs: Long? = null,
    val timeToFirstFrameMs: Long? = null,
    val timeToInteractiveMs: Long? = null,
    val settingsLoadMs: Long? = null,
    val databaseInitMs: Long? = null,
    val firebaseInitMs: Long? = null,
    val backendConnectMs: Long? = null,
    val catalogHydrationMs: Long? = null,
    val phaseBCompleted: Boolean = false,
    val firebaseAvailable: Boolean = true,
    val backendReachable: Boolean = true,
    val mainThreadWarnings: List<String> = emptyList(),
    val usedMemoryMb: Int = 0,
    val maxMemoryMb: Int = 0,
    val recentTimelineLogs: List<String> = emptyList()
)

/**
 * Internal startup performance monitor & telemetry recorder.
 * Captures real monotonic timestamps (never fake values) and never logs secrets or user PII.
 */
object StartupPerformanceMonitor {
    private const val MAIN_THREAD_WARN_THRESHOLD_MS = 100L
    private const val MAX_LOG_LINES = 24

    private var processStartMs: Long = monotonicNowMs()
    private var launchOriginMs: Long = processStartMs
    private val activityLaunchCounter = AtomicInteger(0)
    private val firstFrameRecorded = AtomicBoolean(false)
    private val interactiveRecorded = AtomicBoolean(false)

    private val _snapshot = MutableStateFlow(StartupDiagnosticsSnapshot())
    val snapshot: StateFlow<StartupDiagnosticsSnapshot> = _snapshot.asStateFlow()

    val loadingManager = LoadingStateManager()

    fun resetForTest(originMs: Long = monotonicNowMs()) {
        processStartMs = originMs
        launchOriginMs = originMs
        activityLaunchCounter.set(0)
        firstFrameRecorded.set(false)
        interactiveRecorded.set(false)
        _snapshot.value = StartupDiagnosticsSnapshot()
    }

    fun markAppCreateStart() {
        val now = monotonicNowMs()
        processStartMs = now
        launchOriginMs = now
        appendTimeline("Application.onCreate start (+0ms)")
    }

    fun markAppCreateEnd() {
        val dur = (monotonicNowMs() - processStartMs).coerceAtLeast(0L)
        _snapshot.update { it.copy(appCreateDurationMs = dur) }
        checkMainThreadDuration("Application.onCreate", dur)
        appendTimeline("Application.onCreate complete (${dur}ms)")
        refreshMemoryStats()
    }

    fun markActivityCreateStart(hasSavedState: Boolean): Long {
        val count = activityLaunchCounter.incrementAndGet()
        val now = monotonicNowMs()
        val kind = if (count == 1 && !hasSavedState) LaunchKind.COLD else LaunchKind.WARM
        if (kind == LaunchKind.WARM) {
            launchOriginMs = now
            firstFrameRecorded.set(false)
            interactiveRecorded.set(false)
        }
        _snapshot.update { it.copy(launchKind = kind) }
        appendTimeline("MainActivity.onCreate start (${kind.label}, +${now - launchOriginMs}ms)")
        return now
    }

    fun markActivityCreateEnd(activityStartMs: Long) {
        val dur = (monotonicNowMs() - activityStartMs).coerceAtLeast(0L)
        _snapshot.update { it.copy(activityCreateDurationMs = dur) }
        checkMainThreadDuration("MainActivity.onCreate", dur)
        appendTimeline("MainActivity.onCreate complete (${dur}ms)")
    }

    fun markFirstFrame() {
        if (!firstFrameRecorded.compareAndSet(false, true)) return
        val ttff = (monotonicNowMs() - launchOriginMs).coerceAtLeast(0L)
        _snapshot.update { it.copy(timeToFirstFrameMs = ttff) }
        appendTimeline("Time to First Frame (TTFF): ${ttff}ms")
        refreshMemoryStats()
    }

    fun markTimeToInteractive() {
        if (!interactiveRecorded.compareAndSet(false, true)) return
        val tti = (monotonicNowMs() - launchOriginMs).coerceAtLeast(0L)
        _snapshot.update { it.copy(timeToInteractiveMs = tti) }
        appendTimeline("Time to Interactive (TTI): ${tti}ms")
        refreshMemoryStats()
    }

    fun recordSettingsLoaded(durationMs: Long) {
        val safe = durationMs.coerceAtLeast(0L)
        _snapshot.update { it.copy(settingsLoadMs = safe) }
        appendTimeline("Settings hydrated (${safe}ms)")
    }

    fun recordDatabaseInit(durationMs: Long) {
        val safe = durationMs.coerceAtLeast(0L)
        _snapshot.update { it.copy(databaseInitMs = safe) }
        appendTimeline("Local Room DB ready (${safe}ms)")
    }

    fun recordFirebaseInit(durationMs: Long, available: Boolean) {
        val safe = durationMs.coerceAtLeast(0L)
        _snapshot.update { it.copy(firebaseInitMs = safe, firebaseAvailable = available) }
        appendTimeline("Firebase init (${safe}ms, available=$available)")
    }

    fun recordBackendConnect(durationMs: Long, reachable: Boolean) {
        val safe = durationMs.coerceAtLeast(0L)
        _snapshot.update { it.copy(backendConnectMs = safe, backendReachable = reachable) }
        appendTimeline("Backend check (${safe}ms, reachable=$reachable)")
    }

    fun recordCatalogHydration(durationMs: Long) {
        val safe = durationMs.coerceAtLeast(0L)
        _snapshot.update { it.copy(catalogHydrationMs = safe) }
        appendTimeline("Persisted catalog hydrated in background (${safe}ms)")
    }

    fun markPhaseBComplete() {
        _snapshot.update { it.copy(phaseBCompleted = true) }
        appendTimeline("Phase B background startup complete (+${monotonicNowMs() - launchOriginMs}ms)")
        refreshMemoryStats()
    }

    fun recordMainThreadWarning(operation: String, durationMs: Long) {
        val warning = "$operation took ${durationMs}ms on main thread"
        _snapshot.update {
            val next = (it.mainThreadWarnings + warning).takeLast(10)
            it.copy(mainThreadWarnings = next)
        }
        safeLogWarn("MAIN-THREAD BLOCK: $warning")
    }

    fun refreshMemoryStats() {
        val rt = Runtime.getRuntime()
        val usedMb = ((rt.totalMemory() - rt.freeMemory()) / (1024L * 1024L)).toInt().coerceAtLeast(0)
        val maxMb = (rt.maxMemory() / (1024L * 1024L)).toInt().coerceAtLeast(1)
        _snapshot.update { it.copy(usedMemoryMb = usedMb, maxMemoryMb = maxMb) }
    }

    private fun checkMainThreadDuration(operation: String, durationMs: Long) {
        if (durationMs > MAIN_THREAD_WARN_THRESHOLD_MS) {
            recordMainThreadWarning(operation, durationMs)
        }
    }

    private fun appendTimeline(event: String) {
        val stamped = "[+${(monotonicNowMs() - launchOriginMs).coerceAtLeast(0L)}ms] $event"
        safeLogInfo(stamped)
        _snapshot.update {
            it.copy(recentTimelineLogs = (it.recentTimelineLogs + stamped).takeLast(MAX_LOG_LINES))
        }
    }
}

/**
 * Coordinates Phase B background initialization asynchronously on Dispatchers.IO
 * strictly AFTER Phase A (app shell + first frame) is already on screen.
 * All tasks run with watchdog timeouts and optional failure isolation.
 */
object BackgroundStartupCoordinator {
    private val backgroundScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val started = AtomicBoolean(false)

    fun triggerPhaseB(
        hydrateCatalog: suspend () -> Unit,
        warmDatabase: suspend () -> Unit,
        checkFirebaseAndBackend: suspend () -> Pair<Boolean, Boolean>
    ) {
        if (!started.compareAndSet(false, true)) return

        backgroundScope.launch {
            val mgr = StartupPerformanceMonitor.loadingManager

            // 1. Hydrate local persisted effects/transitions/templates catalog off the main thread
            val catalogJob = launch {
                val t0 = monotonicNowMs()
                mgr.executeWithWatchdog(
                    taskId = "phase_b_catalog",
                    label = "Loading local catalog overrides",
                    timeoutMs = 3_000L,
                    optional = true
                ) {
                    withContext(Dispatchers.IO) { hydrateCatalog() }
                }
                StartupPerformanceMonitor.recordCatalogHydration(monotonicNowMs() - t0)
            }

            // 2. Warm Room database connection off main thread (never blocks splash)
            val dbJob = launch {
                val t0 = monotonicNowMs()
                mgr.executeWithWatchdog(
                    taskId = "phase_b_database",
                    label = "Preparing local project database",
                    timeoutMs = 4_000L,
                    optional = true
                ) {
                    withContext(Dispatchers.IO) { warmDatabase() }
                }
                StartupPerformanceMonitor.recordDatabaseInit(monotonicNowMs() - t0)
            }

            // 3. Check Firebase / backend availability asynchronously (strictly optional)
            val cloudJob = launch {
                val t0 = monotonicNowMs()
                val res = mgr.executeWithWatchdog(
                    taskId = "phase_b_cloud",
                    label = "Checking cloud services",
                    timeoutMs = 5_000L,
                    optional = true
                ) {
                    withContext(Dispatchers.IO) { checkFirebaseAndBackend() }
                }
                val elapsed = monotonicNowMs() - t0
                val (fbOk, backendOk) = when (res) {
                    is LoadingTaskState.Success -> res.data
                    else -> false to false
                }
                StartupPerformanceMonitor.recordBackendConnect(elapsed, reachable = fbOk && backendOk)
            }

            catalogJob.join()
            dbJob.join()
            cloudJob.join()
            StartupPerformanceMonitor.markPhaseBComplete()
        }
    }
}

internal fun monotonicNowMs(): Long {
    return try {
        // Safe in both Android runtime and pure JVM unit tests
        if (Build.VERSION.SDK_INT > 0) SystemClock.elapsedRealtime() else System.nanoTime() / 1_000_000L
    } catch (_: Throwable) {
        System.nanoTime() / 1_000_000L
    }
}

private fun safeLogInfo(message: String) {
    try {
        Log.i(TAG, message)
    } catch (_: Throwable) {
        // Pure JVM unit test environment where android.util.Log is stubbed
    }
}

private fun safeLogWarn(message: String) {
    try {
        Log.w(TAG, message)
    } catch (_: Throwable) {
        // Pure JVM unit test environment where android.util.Log is stubbed
    }
}
