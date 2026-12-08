package com.example.media

import android.content.Context
import android.graphics.Bitmap
import android.os.Build
import android.os.PowerManager
import android.util.LruCache
import com.example.model.PreviewQuality
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.roundToInt

/**
 * Device thermal headroom state used by AdaptivePreviewScaler to prevent thermal throttling
 * and excessive battery drain during long color grading sessions.
 */
enum class ThermalLevel(val label: String, val scaleMultiplier: Float) {
    NOMINAL("Nominal", 1.0f),
    LIGHT("Light", 0.92f),
    MODERATE("Moderate", 0.78f),
    SEVERE("Severe", 0.62f)
}

object ThermalMonitor {
    fun currentThermalLevel(context: Context?): ThermalLevel {
        if (context == null || Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            return ThermalLevel.NOMINAL
        }
        return runCatching {
            val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
            when (pm?.currentThermalStatus ?: PowerManager.THERMAL_STATUS_NONE) {
                PowerManager.THERMAL_STATUS_NONE -> ThermalLevel.NOMINAL
                PowerManager.THERMAL_STATUS_LIGHT -> ThermalLevel.LIGHT
                PowerManager.THERMAL_STATUS_MODERATE -> ThermalLevel.MODERATE
                else -> ThermalLevel.SEVERE
            }
        }.getOrDefault(ThermalLevel.NOMINAL)
    }
}

data class AdaptivePreviewTarget(
    val quality: PreviewQuality,
    val renderScale: Float,
    val maxSourceDimension: Int,
    val isInteractiveScaled: Boolean,
    val thermalLevel: ThermalLevel
)

/**
 * Computes optimal GPU preview scale and source decode bounds for any PreviewQuality,
 * interactive dragging state, and device thermal level.
 * Note: Final export NEVER uses this scaler—it always renders at full output resolution.
 */
object AdaptivePreviewScaler {
    fun resolve(
        qualityLabel: String,
        isActivelyGrading: Boolean,
        thermalLevel: ThermalLevel = ThermalLevel.NOMINAL
    ): AdaptivePreviewTarget {
        val quality = PreviewQuality.fromLabel(qualityLabel)
        val baseScale = when (quality) {
            PreviewQuality.PERFORMANCE -> 0.55f
            PreviewQuality.BALANCED -> 0.75f
            PreviewQuality.HIGH_QUALITY -> 0.90f
            PreviewQuality.FULL_RESOLUTION -> 1.00f
        }
        val interactiveScale = if (isActivelyGrading) {
            minOf(baseScale, quality.interactiveScale)
        } else {
            baseScale
        }
        val finalScale = (interactiveScale * thermalLevel.scaleMultiplier).coerceIn(0.40f, 1.0f)
        val maxDim = (quality.maxDimension * thermalLevel.scaleMultiplier)
            .roundToInt()
            .coerceIn(360, 2160)

        return AdaptivePreviewTarget(
            quality = quality,
            renderScale = finalScale,
            maxSourceDimension = maxDim,
            isInteractiveScaled = isActivelyGrading && finalScale < baseScale - 0.01f,
            thermalLevel = thermalLevel
        )
    }
}

/**
 * Lock-free monotonic generation coalescer for real-time color grading render requests.
 *
 * - Every incoming slider/wheel adjustment increments [latestGeneration] and stamps [lastInputNanos].
 * - Rapid events arriving within the same vsync coalesce into a single render pass.
 * - Any outdated request whose generation < [latestGeneration] is marked superseded and discarded,
 *   guaranteeing old frames NEVER overwrite newer user adjustments.
 */
class FrameRequestCoalescer {
    private val latestGen = AtomicLong(0L)
    private val renderedGen = AtomicLong(0L)
    private val lastInputNs = AtomicLong(0L)
    private val supersededCount = AtomicLong(0L)
    private val pendingFlag = AtomicInteger(0)

    val latestGeneration: Long get() = latestGen.get()
    val renderedGeneration: Long get() = renderedGen.get()
    val supersededFrames: Long get() = supersededCount.get()
    val lastInputTimestampNs: Long get() = lastInputNs.get()

    /**
     * Submits a new adjustment event. Returns the assigned monotonic generation ID.
     * If a previous unrendered request was still pending, increments [supersededFrames].
     */
    fun submitAdjustment(nowNanos: Long = System.nanoTime()): Long {
        lastInputNs.set(nowNanos)
        val gen = latestGen.incrementAndGet()
        if (pendingFlag.getAndSet(1) == 1) {
            supersededCount.incrementAndGet()
        }
        return gen
    }

    /**
     * Returns true if a new unrendered request is pending and should be drawn on this vsync.
     */
    fun hasPendingRender(): Boolean = latestGen.get() > renderedGen.get()

    /**
     * Checks whether [generation] is still the latest (non-stale) request.
     */
    fun isLatest(generation: Long): Boolean = generation == latestGen.get()

    /**
     * Claims the latest generation for rendering on the GPU thread and clears the pending flag.
     * Returns the generation ID to stamp on completion, or -1 if already up to date.
     */
    fun claimForRender(): Long {
        pendingFlag.set(0)
        val latest = latestGen.get()
        return if (latest > renderedGen.get()) latest else -1L
    }

    /**
     * Marks [generation] as completed ONLY if it is newer than [renderedGen].
     * Returns true if accepted, false if stale/outdated.
     */
    fun markRendered(generation: Long): Boolean {
        while (true) {
            val prev = renderedGen.get()
            if (generation <= prev) return false
            if (renderedGen.compareAndSet(prev, generation)) return true
        }
    }

    fun reset() {
        latestGen.set(0L)
        renderedGen.set(0L)
        pendingFlag.set(0)
        supersededCount.set(0L)
    }
}

/**
 * Snapshot of live GPU color rendering performance metrics displayed in the developer overlay.
 */
data class ColorPerformanceStats(
    val previewFps: Float = 0f,
    val renderTimeMs: Float = 0f,
    val gpuTimeMs: Float = 0f,
    val frameLatencyMs: Float = 0f,
    val droppedFrames: Long = 0L,
    val supersededRequests: Long = 0L,
    val previewWidth: Int = 0,
    val previewHeight: Int = 0,
    val renderScale: Float = 1f,
    val isInteractiveMode: Boolean = false,
    val memoryUsedMb: Float = 0f,
    val cacheUsedMb: Float = 0f,
    val thermalLabel: String = ThermalLevel.NOMINAL.label,
    val rendererBackend: String = "OpenGL ES 2.0",
    val curveUploads: Long = 0L,
    val lutUploads: Long = 0L,
    val uniformOnlyFrames: Long = 0L
)

/**
 * Thread-safe, low-overhead telemetry collector fed directly by RKeidtGpuColorPreviewView
 * and RKeidtColorGlEffect without blocking the GPU render thread.
 */
object ColorTelemetryCollector {
    private val _stats = MutableStateFlow(ColorPerformanceStats())
    val stats: StateFlow<ColorPerformanceStats> = _stats.asStateFlow()

    private val frameTimestampsNs = LongArray(60)
    private var tsIndex = 0
    private var tsCount = 0
    private var droppedCounter = 0L
    private var curveUploadCounter = 0L
    private var lutUploadCounter = 0L
    private var uniformOnlyCounter = 0L
    private var lastPublishNs = 0L

    @Synchronized
    fun recordFrame(
        renderTimeMs: Float,
        gpuTimeMs: Float,
        inputLatencyMs: Float,
        supersededRequests: Long,
        previewWidth: Int,
        previewHeight: Int,
        renderScale: Float,
        isInteractive: Boolean,
        thermalLevel: ThermalLevel,
        backend: String,
        uploadedCurves: Boolean,
        uploadedLut: Boolean,
        cacheBytes: Long = DecodedFrameCache.sizeBytes()
    ) {
        val now = System.nanoTime()
        frameTimestampsNs[tsIndex] = now
        tsIndex = (tsIndex + 1) % frameTimestampsNs.size
        if (tsCount < frameTimestampsNs.size) tsCount++

        if (renderTimeMs > 22f) droppedCounter++
        if (uploadedCurves) curveUploadCounter++
        if (uploadedLut) lutUploadCounter++
        if (!uploadedCurves && !uploadedLut) uniformOnlyCounter++

        // Throttle StateFlow emissions to ~12 Hz so the HUD itself never causes Compose churn!
        if (now - lastPublishNs < 80_000_000L && _stats.value.previewWidth != 0) return
        lastPublishNs = now

        // Compute rolling FPS over the last 1 second of rendered frames
        val cutoff = now - 1_000_000_000L
        var recent = 0
        var oldestRecent = now
        for (i in 0 until tsCount) {
            val t = frameTimestampsNs[i]
            if (t >= cutoff) {
                recent++
                if (t < oldestRecent) oldestRecent = t
            }
        }
        val spanSec = ((now - oldestRecent).coerceAtLeast(16_000_000L)) / 1_000_000_000f
        val fps = if (recent <= 1) {
            if (renderTimeMs > 0.1f) (1000f / renderTimeMs).coerceAtMost(60f) else 60f
        } else {
            ((recent - 1) / spanSec).coerceIn(1f, 120f)
        }

        val rt = Runtime.getRuntime()
        val usedMb = ((rt.totalMemory() - rt.freeMemory()).coerceAtLeast(0L)) / (1024f * 1024f)
        val cacheMb = cacheBytes / (1024f * 1024f)

        _stats.value = ColorPerformanceStats(
            previewFps = fps,
            renderTimeMs = renderTimeMs,
            gpuTimeMs = gpuTimeMs,
            frameLatencyMs = inputLatencyMs.coerceIn(0f, 500f),
            droppedFrames = droppedCounter,
            supersededRequests = supersededRequests,
            previewWidth = previewWidth,
            previewHeight = previewHeight,
            renderScale = renderScale,
            isInteractiveMode = isInteractive,
            memoryUsedMb = usedMb,
            cacheUsedMb = cacheMb,
            thermalLabel = thermalLevel.label,
            rendererBackend = backend,
            curveUploads = curveUploadCounter,
            lutUploads = lutUploadCounter,
            uniformOnlyFrames = uniformOnlyCounter
        )
    }

    @Synchronized
    fun resetCounters() {
        tsIndex = 0
        tsCount = 0
        droppedCounter = 0L
        curveUploadCounter = 0L
        lutUploadCounter = 0L
        uniformOnlyCounter = 0L
        lastPublishNs = 0L
        _stats.value = ColorPerformanceStats()
    }
}

/**
 * Bounded LRU cache of decoded source video/image frames shared between:
 *  - GPU Color Preview (`RKeidtGpuColorPreviewView`) so dragging color wheels NEVER re-decodes video!
 *  - Live Video Scopes (`EditorViewModel.refreshScopes`) so scope computation reuses cached RAM frames!
 *
 * Strictly capped at 14 MB to prevent OOM and avoid GC spikes on 4K/HDR clips.
 */
object DecodedFrameCache {
    private const val MAX_CACHE_KB = 14 * 1024 // 14 MB max decoded frame cache

    private val frameCache = object : LruCache<String, Bitmap>(MAX_CACHE_KB) {
        override fun sizeOf(key: String, value: Bitmap): Int {
            return (value.allocationByteCount / 1024).coerceAtLeast(1)
        }
    }

    private val scopeThumbCache = object : LruCache<String, Bitmap>(2 * 1024) {
        override fun sizeOf(key: String, value: Bitmap): Int {
            return (value.allocationByteCount / 1024).coerceAtLeast(1)
        }
    }

    fun cacheKey(mediaPath: String, timeBucketMs: Long, maxDimension: Int): String =
        "$mediaPath|$timeBucketMs|$maxDimension"

    fun getFrame(key: String): Bitmap? {
        val bmp = frameCache.get(key)
        return if (bmp != null && !bmp.isRecycled) bmp else null
    }

    fun putFrame(key: String, bitmap: Bitmap) {
        if (!bitmap.isRecycled) {
            frameCache.put(key, bitmap)
        }
    }

    fun getScopeThumb(mediaPath: String, timeBucketMs: Long): Bitmap? {
        val bmp = scopeThumbCache.get("$mediaPath|$timeBucketMs")
        return if (bmp != null && !bmp.isRecycled) bmp else null
    }

    fun putScopeThumb(mediaPath: String, timeBucketMs: Long, source: Bitmap): Bitmap {
        val key = "$mediaPath|$timeBucketMs"
        val existing = getScopeThumb(mediaPath, timeBucketMs)
        if (existing != null) return existing
        val maxSide = 160
        val w = source.width.coerceAtLeast(1)
        val h = source.height.coerceAtLeast(1)
        val thumb = if (w <= maxSide && h <= maxSide) {
            source
        } else {
            val scale = maxSide.toFloat() / maxOf(w, h)
            Bitmap.createScaledBitmap(
                source,
                (w * scale).roundToInt().coerceAtLeast(16),
                (h * scale).roundToInt().coerceAtLeast(16),
                true
            )
        }
        if (!thumb.isRecycled) {
            scopeThumbCache.put(key, thumb)
        }
        return thumb
    }

    fun sizeBytes(): Long = (frameCache.size() + scopeThumbCache.size()).toLong() * 1024L

    fun clear() {
        frameCache.evictAll()
        scopeThumbCache.evictAll()
    }
}
