package com.example.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.annotation.DrawableRes
import com.example.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.atomic.AtomicLong

/**
 * Pure-JVM testable LRU disk budget policy for preview & thumbnail cache management.
 */
object PreviewCachePolicy {
    data class CacheEntryMeta(
        val key: String,
        val sizeBytes: Long,
        val lastModifiedMs: Long
    )

    /**
     * Returns keys to evict (oldest-first) until total bytes <= [maxBytes].
     */
    fun selectKeysToEvict(entries: List<CacheEntryMeta>, maxBytes: Long): List<String> {
        val safeMax = maxBytes.coerceAtLeast(0L)
        var total = entries.sumOf { it.sizeBytes.coerceAtLeast(0L) }
        if (total <= safeMax) return emptyList()
        val sortedOldest = entries.sortedBy { it.lastModifiedMs }
        val evicted = mutableListOf<String>()
        for (entry in sortedOldest) {
            if (total <= safeMax) break
            evicted.add(entry.key)
            total -= entry.sizeBytes.coerceAtLeast(0L)
        }
        return evicted
    }

    fun clampCacheLimitMb(limitMb: Int): Int = limitMb.coerceIn(25, 500)
}

/**
 * Bundled real cinema sample footage identifiers for live Effects, Transitions,
 * Templates, and Loading screen previews.
 */
enum class BundledSampleScene(
    val key: String,
    val label: String,
    @DrawableRes val drawableRes: Int
) {
    CINEMA_STREET("cinema_street", "Tokyo Neon Street", R.drawable.img_sample_cinema_street),
    PORTRAIT_STUDIO("portrait_studio", "Studio Portrait", R.drawable.img_sample_portrait_studio),
    SUNSET_COAST("sunset_coast", "Golden Coastline", R.drawable.img_sample_sunset_coast);

    companion object {
        fun fromKey(key: String?): BundledSampleScene =
            entries.firstOrNull { it.key.equals(key, ignoreCase = true) } ?: CINEMA_STREET
    }
}

/**
 * Memory-safe LRU bitmap + disk preview cache for RK DaVinci.
 * Respects configurable storage limits (25 MB – 500 MB), supports low-memory trimming,
 * and avoids reloading/re-decoding preview frames repeatedly.
 */
object PreviewCacheManager {
    private const val PREVIEW_CACHE_DIR = "rk_davinci_preview_cache"

    private val maxDiskBytes = AtomicLong(100L * 1024L * 1024L)

    // Bounded memory cache (~10% of VM heap, capped between 4MB and 20MB for mobile stability)
    private val memoryCache: LruCache<String, Bitmap> = run {
        val maxKb = (Runtime.getRuntime().maxMemory() / 1024L).toInt()
        val cacheKb = (maxKb / 10).coerceIn(4 * 1024, 20 * 1024)
        object : LruCache<String, Bitmap>(cacheKb) {
            override fun sizeOf(key: String, value: Bitmap): Int {
                return (value.allocationByteCount / 1024).coerceAtLeast(1)
            }
        }
    }

    fun updateDiskLimitMb(limitMb: Int) {
        val clamped = PreviewCachePolicy.clampCacheLimitMb(limitMb)
        maxDiskBytes.set(clamped.toLong() * 1024L * 1024L)
    }

    fun getDiskLimitMb(): Int = (maxDiskBytes.get() / (1024L * 1024L)).toInt()

    fun getCachedBitmap(key: String): Bitmap? = memoryCache.get(key)?.takeIf { !it.isRecycled }

    fun putCachedBitmap(key: String, bitmap: Bitmap) {
        if (!bitmap.isRecycled) {
            memoryCache.put(key, bitmap)
        }
    }

    /**
     * Loads and caches a downsampled lightweight bitmap of a bundled cinema sample frame
     * for thumbnails (e.g. 220px) or live preview players (e.g. 560px).
     */
    suspend fun loadSampleBitmap(
        context: Context,
        scene: BundledSampleScene,
        maxWidthPx: Int = 480
    ): Bitmap? = withContext(Dispatchers.IO) {
        val cacheKey = "sample_${scene.key}_$maxWidthPx"
        getCachedBitmap(cacheKey)?.let { return@withContext it }

        val decoded = runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeResource(context.resources, scene.drawableRes, bounds)
            val sampleSize = computeInSampleSize(bounds.outWidth, maxWidthPx)
            val opts = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.RGB_565
            }
            val raw = BitmapFactory.decodeResource(context.resources, scene.drawableRes, opts)
                ?: return@runCatching null
            if (raw.width > maxWidthPx && maxWidthPx > 0) {
                val targetH = ((raw.height.toFloat() / raw.width.toFloat()) * maxWidthPx).toInt().coerceAtLeast(1)
                val scaled = Bitmap.createScaledBitmap(raw, maxWidthPx, targetH, true)
                if (scaled !== raw) raw.recycle()
                scaled
            } else {
                raw
            }
        }.getOrNull()

        if (decoded != null) {
            putCachedBitmap(cacheKey, decoded)
        }
        decoded
    }

    /**
     * Writes an encoded thumbnail/preview JPEG to bounded disk cache and evicts oldest entries
     * if total cache exceeds [maxDiskBytes].
     */
    suspend fun writeDiskThumbnail(context: Context, key: String, bitmap: Bitmap): File? = withContext(Dispatchers.IO) {
        runCatching {
            val dir = File(context.cacheDir, PREVIEW_CACHE_DIR).apply { mkdirs() }
            val safeName = key.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(72) + ".jpg"
            val outFile = File(dir, safeName)
            FileOutputStream(outFile).use { fos ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, 82, fos)
            }
            enforceDiskBudget(dir)
            outFile
        }.getOrNull()
    }

    suspend fun readDiskThumbnail(context: Context, key: String): Bitmap? = withContext(Dispatchers.IO) {
        getCachedBitmap(key)?.let { return@withContext it }
        runCatching {
            val dir = File(context.cacheDir, PREVIEW_CACHE_DIR)
            val safeName = key.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(72) + ".jpg"
            val f = File(dir, safeName)
            if (!f.exists()) return@runCatching null
            f.setLastModified(System.currentTimeMillis())
            val bmp = BitmapFactory.decodeFile(f.absolutePath)
            if (bmp != null) putCachedBitmap(key, bmp)
            bmp
        }.getOrNull()
    }

    suspend fun enforceDiskBudget(context: Context) = withContext(Dispatchers.IO) {
        val dir = File(context.cacheDir, PREVIEW_CACHE_DIR)
        if (dir.exists()) enforceDiskBudget(dir)
    }

    private fun enforceDiskBudget(dir: File) {
        val files = dir.listFiles()?.filter { it.isFile }.orEmpty()
        val metas = files.map {
            PreviewCachePolicy.CacheEntryMeta(
                key = it.name,
                sizeBytes = it.length(),
                lastModifiedMs = it.lastModified()
            )
        }
        val toEvict = PreviewCachePolicy.selectKeysToEvict(metas, maxDiskBytes.get()).toSet()
        files.forEach { file ->
            if (file.name in toEvict) {
                file.delete()
            }
        }
    }

    suspend fun diskUsageBytes(context: Context): Long = withContext(Dispatchers.IO) {
        val dir = File(context.cacheDir, PREVIEW_CACHE_DIR)
        if (!dir.exists()) return@withContext 0L
        dir.listFiles()?.sumOf { if (it.isFile) it.length() else 0L } ?: 0L
    }

    suspend fun clearAll(context: Context): Long = withContext(Dispatchers.IO) {
        memoryCache.evictAll()
        val dir = File(context.cacheDir, PREVIEW_CACHE_DIR)
        if (dir.exists()) {
            dir.deleteRecursively()
        }
        0L
    }

    fun trimMemory() {
        memoryCache.trimToSize(memoryCache.size() / 2)
    }

    private fun computeInSampleSize(srcWidth: Int, reqWidth: Int): Int {
        if (srcWidth <= 0 || reqWidth <= 0) return 1
        var inSampleSize = 1
        while (srcWidth / (inSampleSize * 2) >= reqWidth) {
            inSampleSize *= 2
        }
        return inSampleSize.coerceAtLeast(1)
    }
}
