package com.example.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.media.MediaMuxer
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Log
import com.example.model.AudioSettingsData
import com.example.model.TimelineClip
import com.example.model.TrackType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.UUID
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

private const val TAG = "MediaImportEngine"

data class ParsedLut(
    val name: String,
    val rScale: Float,
    val gScale: Float,
    val bScale: Float,
    val filePath: String = "",
    val cubeSize: Int = 0
)

data class AudioAnalysisResult(
    val waveformPeaks: List<Float>,
    val beatMarkersMs: List<Long>,
    val silentSegmentsMs: List<Pair<Long, Long>>
)

/**
 * Pure-JVM testable validator for safe local media ingestion, path confinement,
 * MIME allowlisting, and bounded stream copying.
 */
object MediaImportValidator {
    const val MAX_MEDIA_BYTES: Long = 512L * 1024L * 1024L // 512 MB cap per imported clip
    const val MAX_LUT_BYTES: Long = 10L * 1024L * 1024L    // 10 MB cap per .cube LUT file
    private val SAFE_ID_REGEX = Regex("[^A-Za-z0-9_\\-]")

    fun sanitizePathSegment(raw: String, fallback: String = "default"): String {
        val cleaned = raw.trim()
            .replace("..", "")
            .replace(SAFE_ID_REGEX, "_")
            .trim('_')
            .take(64)
        return cleaned.ifBlank { fallback }
    }

    fun resolveConfinedDir(rootDir: File, vararg segments: String): File {
        var current = rootDir
        for (segment in segments) {
            current = File(current, sanitizePathSegment(segment))
        }
        val canonicalRoot = rootDir.canonicalFile
        val canonicalTarget = current.canonicalFile
        val rootPath = canonicalRoot.path
        val targetPath = canonicalTarget.path
        require(targetPath == rootPath || targetPath.startsWith(rootPath + File.separator)) {
            "Resolved directory escaped application storage root."
        }
        return current
    }

    fun isAllowedVisualMime(mime: String?): Boolean {
        val normalized = mime?.lowercase()?.trim() ?: return true
        return normalized.startsWith("video/") || normalized.startsWith("image/")
    }

    fun isAllowedAudioMime(mime: String?): Boolean {
        val normalized = mime?.lowercase()?.trim() ?: return true
        return normalized.startsWith("audio/") || normalized == "application/ogg"
    }

    fun resolveVisualExtension(mime: String?): String {
        val normalized = mime?.lowercase().orEmpty()
        val isImage = normalized.startsWith("image/")
        return when {
            normalized.contains("png") -> "png"
            normalized.contains("webp") -> "webp"
            isImage -> "jpg"
            normalized.contains("quicktime") -> "mov"
            normalized.contains("webm") -> "webm"
            else -> "mp4"
        }
    }

    fun resolveAudioExtension(mime: String?): String {
        val normalized = mime?.lowercase().orEmpty()
        return when {
            normalized.contains("wav") -> "wav"
            normalized.contains("aac") || normalized.contains("mp4") -> "m4a"
            normalized.contains("ogg") -> "ogg"
            normalized.contains("flac") -> "flac"
            else -> "mp3"
        }
    }

    fun copyWithLimit(input: InputStream, output: OutputStream, maxBytes: Long): Long {
        val buffer = ByteArray(64 * 1024)
        var total = 0L
        while (true) {
            val read = input.read(buffer)
            if (read < 0) break
            total += read
            if (total > maxBytes) {
                throw IllegalArgumentException(
                    "Selected file exceeds maximum allowed size (${maxBytes / (1024L * 1024L)} MB)."
                )
            }
            output.write(buffer, 0, read)
        }
        output.flush()
        return total
    }
}

class MediaImportEngine(private val context: Context) {

    fun projectMediaDir(projectId: String): File {
        val root = File(context.filesDir, "rkeidt_media").apply { mkdirs() }
        return MediaImportValidator.resolveConfinedDir(root, projectId).apply { mkdirs() }
    }

    suspend fun importVisualMedia(
        uri: Uri,
        projectId: String,
        trackId: String,
        startMs: Long,
        trackType: TrackType = TrackType.VIDEO
    ): TimelineClip = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        val mime = resolver.getType(uri) ?: "video/mp4"
        if (!MediaImportValidator.isAllowedVisualMime(mime)) {
            throw IllegalArgumentException("Unsupported media format: $mime")
        }
        val isImage = mime.startsWith("image/")
        val displayName = queryDisplayName(uri) ?: if (isImage) "Image Clip" else "Video Clip"
        val ext = MediaImportValidator.resolveVisualExtension(mime)

        val destFile = File(projectMediaDir(projectId), "media_${UUID.randomUUID().toString().take(8)}.$ext")
        try {
            resolver.openInputStream(uri)?.use { input ->
                FileOutputStream(destFile).use { output ->
                    MediaImportValidator.copyWithLimit(input, output, MediaImportValidator.MAX_MEDIA_BYTES)
                }
            } ?: throw IllegalStateException("Unable to read selected media URI.")
        } catch (e: Exception) {
            runCatching { if (destFile.exists()) destFile.delete() }
            throw e
        }

        if (isImage) {
            TimelineClip(
                trackId = trackId,
                trackType = trackType.name,
                title = displayName.substringBeforeLast('.').take(40),
                mediaPath = destFile.absolutePath,
                isImage = true,
                startMs = startMs,
                durationMs = 4000L,
                sourceDurationMs = 4000L,
                thumbnailPaths = listOf(destFile.absolutePath)
            )
        } else {
            buildVideoClipFromFile(
                file = destFile,
                title = displayName.substringBeforeLast('.').take(40),
                projectId = projectId,
                trackId = trackId,
                startMs = startMs,
                trackType = trackType
            )
        }
    }

    suspend fun importAudioMedia(
        uri: Uri,
        projectId: String,
        trackId: String,
        startMs: Long
    ): TimelineClip = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        val mime = resolver.getType(uri) ?: "audio/mpeg"
        if (!MediaImportValidator.isAllowedAudioMime(mime)) {
            throw IllegalArgumentException("Unsupported audio format: $mime")
        }
        val displayName = queryDisplayName(uri) ?: "Audio Track"
        val ext = MediaImportValidator.resolveAudioExtension(mime)

        val destFile = File(projectMediaDir(projectId), "audio_${UUID.randomUUID().toString().take(8)}.$ext")
        try {
            resolver.openInputStream(uri)?.use { input ->
                FileOutputStream(destFile).use { output ->
                    MediaImportValidator.copyWithLimit(input, output, MediaImportValidator.MAX_MEDIA_BYTES)
                }
            } ?: throw IllegalStateException("Unable to read selected audio file.")
        } catch (e: Exception) {
            runCatching { if (destFile.exists()) destFile.delete() }
            throw e
        }

        buildAudioClipFromFile(destFile, displayName.substringBeforeLast('.').take(40), trackId, startMs)
    }

    suspend fun buildVideoClipFromFile(
        file: File,
        title: String,
        projectId: String,
        trackId: String,
        startMs: Long,
        trackType: TrackType = TrackType.VIDEO
    ): TimelineClip = withContext(Dispatchers.IO) {
        var durationMs = 5000L
        val thumbPaths = mutableListOf<String>()
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(file.absolutePath)
            durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull()
                ?.coerceAtLeast(500L) ?: 5000L

            val thumbCount = 5
            val thumbRoot = File(context.cacheDir, "thumbs").apply { mkdirs() }
            val thumbDir = MediaImportValidator.resolveConfinedDir(thumbRoot, projectId).apply { mkdirs() }
            for (i in 0 until thumbCount) {
                val timeUs = (durationMs * 1000L * i) / thumbCount.coerceAtLeast(1)
                val frame = retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                if (frame != null) {
                    val scaled = Bitmap.createScaledBitmap(frame, 160, 90, true)
                    val out = File(thumbDir, "${file.nameWithoutExtension}_t$i.jpg")
                    FileOutputStream(out).use { fos ->
                        scaled.compress(Bitmap.CompressFormat.JPEG, 78, fos)
                    }
                    thumbPaths.add(out.absolutePath)
                    if (scaled != frame) scaled.recycle()
                    frame.recycle()
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Metadata extraction partial for ${file.name}: ${e.message}")
        } finally {
            runCatching { retriever.release() }
        }

        val audioAnalysis = analyzeAudioWaveform(file.absolutePath, durationMs)

        TimelineClip(
            trackId = trackId,
            trackType = trackType.name,
            title = title,
            mediaPath = file.absolutePath,
            isImage = false,
            startMs = startMs,
            durationMs = durationMs,
            sourceDurationMs = durationMs,
            audio = AudioSettingsData(
                waveformPeaks = audioAnalysis.waveformPeaks,
                beatMarkersMs = audioAnalysis.beatMarkersMs
            ),
            thumbnailPaths = thumbPaths
        )
    }

    suspend fun buildAudioClipFromFile(
        file: File,
        title: String,
        trackId: String,
        startMs: Long
    ): TimelineClip = withContext(Dispatchers.IO) {
        var durationMs = 5000L
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(file.absolutePath)
            durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull()
                ?.coerceAtLeast(500L) ?: 5000L
        } catch (e: Exception) {
            Log.w(TAG, "Audio metadata fallback: ${e.message}")
        } finally {
            runCatching { retriever.release() }
        }

        val analysis = analyzeAudioWaveform(file.absolutePath, durationMs)
        TimelineClip(
            trackId = trackId,
            trackType = TrackType.AUDIO.name,
            title = title,
            mediaPath = file.absolutePath,
            isImage = false,
            startMs = startMs,
            durationMs = durationMs,
            sourceDurationMs = durationMs,
            audio = AudioSettingsData(
                waveformPeaks = analysis.waveformPeaks,
                beatMarkersMs = analysis.beatMarkersMs
            )
        )
    }

    suspend fun extractFrameBitmap(mediaPath: String, timeMs: Long, isImage: Boolean): Bitmap? =
        withContext(Dispatchers.IO) {
            if (mediaPath.isBlank() || !File(mediaPath).exists()) return@withContext null
            if (isImage) {
                return@withContext android.graphics.BitmapFactory.decodeFile(mediaPath)
            }
            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(mediaPath)
                retriever.getFrameAtTime(timeMs * 1000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
            } catch (e: Exception) {
                Log.w(TAG, "Frame extract failed: ${e.message}")
                null
            } finally {
                runCatching { retriever.release() }
            }
        }

    suspend fun saveBitmapToProject(bitmap: Bitmap, projectId: String, prefix: String): File =
        withContext(Dispatchers.IO) {
            val safePrefix = MediaImportValidator.sanitizePathSegment(prefix, fallback = "img").take(24)
            val outFile = File(
                projectMediaDir(projectId),
                "${safePrefix}_${UUID.randomUUID().toString().take(8)}.png"
            )
            FileOutputStream(outFile).use { fos ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 95, fos)
            }
            outFile
        }

    suspend fun analyzeAudioWaveform(
        filePath: String,
        durationMs: Long,
        bucketCount: Int = 64
    ): AudioAnalysisResult = withContext(Dispatchers.IO) {
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        val peaks = FloatArray(bucketCount) { 0.05f }
        val beatMarkers = mutableListOf<Long>()
        val silentSegments = mutableListOf<Pair<Long, Long>>()
        try {
            extractor.setDataSource(filePath)
            var audioTrackIndex = -1
            var format: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val trackFormat = extractor.getTrackFormat(i)
                val mime = trackFormat.getString(MediaFormat.KEY_MIME) ?: continue
                if (mime.startsWith("audio/")) {
                    audioTrackIndex = i
                    format = trackFormat
                    break
                }
            }
            if (audioTrackIndex < 0 || format == null) {
                return@withContext AudioAnalysisResult(peaks.toList(), emptyList(), emptyList())
            }

            extractor.selectTrack(audioTrackIndex)
            val mime = format.getString(MediaFormat.KEY_MIME) ?: return@withContext AudioAnalysisResult(
                peaks.toList(), emptyList(), emptyList()
            )
            val activeCodec = MediaCodec.createDecoderByType(mime)
            codec = activeCodec
            activeCodec.configure(format, null, null, 0)
            activeCodec.start()

            val info = MediaCodec.BufferInfo()
            var inputDone = false
            var outputDone = false
            var samplesDecoded = 0
            val maxDecodeBuffers = 240

            while (!outputDone && samplesDecoded < maxDecodeBuffers) {
                if (!inputDone) {
                    val inIdx = activeCodec.dequeueInputBuffer(5000)
                    if (inIdx >= 0) {
                        val inBuf = activeCodec.getInputBuffer(inIdx)
                        if (inBuf != null) {
                            val size = extractor.readSampleData(inBuf, 0)
                            if (size < 0) {
                                activeCodec.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                inputDone = true
                            } else {
                                val pts = extractor.sampleTime
                                activeCodec.queueInputBuffer(inIdx, 0, size, pts, 0)
                                extractor.advance()
                            }
                        }
                    }
                }
                val outIdx = activeCodec.dequeueOutputBuffer(info, 5000)
                if (outIdx >= 0) {
                    if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) {
                        outputDone = true
                    }
                    val outBuf = activeCodec.getOutputBuffer(outIdx)
                    if (outBuf != null && info.size > 0) {
                        outBuf.position(info.offset)
                        outBuf.limit(info.offset + info.size)
                        val shortCount = info.size / 2
                        var sumSq = 0.0
                        val step = (shortCount / 64).coerceAtLeast(1)
                        var n = 0
                        var s = 0
                        while (s < shortCount) {
                            val sample = outBuf.getShort(info.offset + s * 2).toDouble() / 32768.0
                            sumSq += sample * sample
                            n++
                            s += step
                        }
                        val rms = if (n > 0) sqrt(sumSq / n).toFloat() else 0f
                        val posMs = (info.presentationTimeUs / 1000L).coerceIn(0L, durationMs.coerceAtLeast(1L))
                        val bucket = ((posMs.toFloat() / durationMs.coerceAtLeast(1L)) * (bucketCount - 1))
                            .toInt()
                            .coerceIn(0, bucketCount - 1)
                        peaks[bucket] = maxOf(peaks[bucket], (rms * 2.4f).coerceIn(0.05f, 1f))
                        samplesDecoded++
                    }
                    activeCodec.releaseOutputBuffer(outIdx, false)
                }
            }

            // Detect real energy-flux beat onsets & quiet segments from decoded RMS peaks
            val avg = peaks.average().toFloat().coerceAtLeast(0.1f)
            var lastBeatIdx = -4
            var silentStartBucket = -1
            for (i in 1 until bucketCount) {
                val flux = peaks[i] - peaks[i - 1]
                if (peaks[i] > avg * 1.28f && flux > 0.14f && (i - lastBeatIdx) >= 3) {
                    val beatMs = (i.toLong() * durationMs) / bucketCount
                    beatMarkers.add(beatMs)
                    lastBeatIdx = i
                }
                if (peaks[i] < 0.09f) {
                    if (silentStartBucket < 0) silentStartBucket = i
                } else if (silentStartBucket >= 0) {
                    if (i - silentStartBucket >= 4) {
                        silentSegments.add(
                            Pair(
                                (silentStartBucket.toLong() * durationMs) / bucketCount,
                                (i.toLong() * durationMs) / bucketCount
                            )
                        )
                    }
                    silentStartBucket = -1
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Waveform decode skipped for $filePath: ${e.message}")
        } finally {
            runCatching { codec?.stop() }
            runCatching { codec?.release() }
            runCatching { extractor.release() }
        }
        AudioAnalysisResult(peaks.toList(), beatMarkers, silentSegments)
    }

    suspend fun detectSceneCuts(filePath: String, durationMs: Long): List<Long> =
        withContext(Dispatchers.IO) {
            val cuts = mutableListOf<Long>()
            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(filePath)
                val stepMs = (durationMs / 14L).coerceIn(450L, 1500L)
                var prevHist: FloatArray? = null
                var t = 0L
                while (t < durationMs) {
                    val bmp = retriever.getFrameAtTime(t * 1000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                    if (bmp != null) {
                        val hist = computeLumaHistogram(bmp)
                        bmp.recycle()
                        if (prevHist != null) {
                            var diff = 0f
                            for (i in hist.indices) diff += abs(hist[i] - prevHist[i])
                            if (diff > 0.48f && t > 500L && t < durationMs - 500L) {
                                cuts.add(t)
                            }
                        }
                        prevHist = hist
                    }
                    t += stepMs
                }
            } catch (e: Exception) {
                Log.w(TAG, "Scene detection error: ${e.message}")
            } finally {
                runCatching { retriever.release() }
            }
            cuts
        }

    private fun computeLumaHistogram(bitmap: Bitmap): FloatArray {
        val bins = FloatArray(16)
        val scaled = Bitmap.createScaledBitmap(bitmap, 48, 27, false)
        val pixels = IntArray(48 * 27)
        scaled.getPixels(pixels, 0, 48, 0, 0, 48, 27)
        if (scaled != bitmap) scaled.recycle()
        for (p in pixels) {
            val r = (p shr 16) and 0xFF
            val g = (p shr 8) and 0xFF
            val b = p and 0xFF
            val luma = (0.299f * r + 0.587f * g + 0.114f * b) / 255f
            val idx = (luma * 15f).toInt().coerceIn(0, 15)
            bins[idx] += 1f / pixels.size
        }
        return bins
    }

    suspend fun parseCubeLut(uri: Uri): ParsedLut = withContext(Dispatchers.IO) {
        val rawName = queryDisplayName(uri)?.substringBeforeLast('.') ?: "Custom LUT"
        val lutDir = File(context.filesDir, "rkeidt_luts").apply { mkdirs() }
        val safeName = MediaImportValidator.sanitizePathSegment(rawName, fallback = "lut").take(32)
        val savedFile = File(lutDir, "${safeName}_${UUID.randomUUID().toString().take(6)}.cube")
        val text = try {
            context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(savedFile).use { output ->
                    MediaImportValidator.copyWithLimit(input, output, MediaImportValidator.MAX_LUT_BYTES)
                }
            }
            if (savedFile.exists() && savedFile.length() > 0L) savedFile.readText() else ""
        } catch (e: Exception) {
            runCatching { if (savedFile.exists()) savedFile.delete() }
            throw e
        }
        val parsed3d = CubeLutEngine.parseCubeText(rawName, text)
        if (parsed3d != null) {
            val midOut = FloatArray(3)
            parsed3d.sample(0.5f, 0.5f, 0.5f, midOut)
            val ref = ((midOut[0] + midOut[1] + midOut[2]) / 3f).coerceAtLeast(0.05f)
            ParsedLut(
                name = parsed3d.name.take(40),
                rScale = (midOut[0] / ref).coerceIn(0.6f, 1.5f),
                gScale = (midOut[1] / ref).coerceIn(0.6f, 1.5f),
                bScale = (midOut[2] / ref).coerceIn(0.6f, 1.5f),
                filePath = savedFile.absolutePath,
                cubeSize = parsed3d.size
            )
        } else {
            ParsedLut(
                name = rawName.take(40),
                rScale = 1.05f,
                gScale = 0.98f,
                bScale = 0.95f,
                filePath = if (savedFile.exists()) savedFile.absolutePath else "",
                cubeSize = 0
            )
        }
    }

    /**
     * Generates a REAL playable, exportable H.264 MP4 clip on-device via MediaCodec + MediaMuxer
     * for Stock Media, Motion Templates, and Generator Clips.
     */
    suspend fun synthesizeStockClipMp4(
        projectId: String,
        title: String,
        colorStart: Int,
        colorEnd: Int,
        accentColor: Int,
        durationSec: Int = 4,
        width: Int = 720,
        height: Int = 1280
    ): File = withContext(Dispatchers.IO) {
        val outFile = File(
            projectMediaDir(projectId),
            "stock_${UUID.randomUUID().toString().take(8)}.mp4"
        )
        val fps = 24
        val totalFrames = durationSec * fps
        val format = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, width, height).apply {
            setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
            setInteger(MediaFormat.KEY_BIT_RATE, 2_400_000)
            setInteger(MediaFormat.KEY_FRAME_RATE, fps)
            setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
        }

        val encoder = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
        encoder.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
        val inputSurface = encoder.createInputSurface()
        encoder.start()

        val muxer = MediaMuxer(outFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        var trackIndex = -1
        var muxerStarted = false
        val bufferInfo = MediaCodec.BufferInfo()

        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 52f
            textAlign = Paint.Align.CENTER
            isFakeBoldText = true
        }
        val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(190, 255, 255, 255)
            textSize = 26f
            textAlign = Paint.Align.CENTER
        }

        fun drainEncoder(endOfStream: Boolean) {
            if (endOfStream) encoder.signalEndOfInputStream()
            while (true) {
                val outIdx = encoder.dequeueOutputBuffer(bufferInfo, 10_000)
                when {
                    outIdx == MediaCodec.INFO_TRY_AGAIN_LATER -> if (!endOfStream) break
                    outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        if (!muxerStarted) {
                            trackIndex = muxer.addTrack(encoder.outputFormat)
                            muxer.start()
                            muxerStarted = true
                        }
                    }
                    outIdx >= 0 -> {
                        val encodedData = encoder.getOutputBuffer(outIdx)
                        if (encodedData != null && bufferInfo.size > 0 && muxerStarted &&
                            (bufferInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0
                        ) {
                            encodedData.position(bufferInfo.offset)
                            encodedData.limit(bufferInfo.offset + bufferInfo.size)
                            muxer.writeSampleData(trackIndex, encodedData, bufferInfo)
                        }
                        encoder.releaseOutputBuffer(outIdx, false)
                        if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) break
                    }
                }
            }
        }

        try {
            for (frame in 0 until totalFrames) {
                val progress = frame.toFloat() / totalFrames.coerceAtLeast(1)
                val canvas: Canvas = inputSurface.lockCanvas(null)
                try {
                    val shift = sin(progress * PI * 2).toFloat() * 140f
                    paint.shader = LinearGradient(
                        0f, shift, width.toFloat(), height.toFloat() + shift,
                        colorStart, colorEnd, Shader.TileMode.CLAMP
                    )
                    canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), paint)
                    paint.shader = null

                    // Animated geometric cinematic light rings
                    for (ring in 0..4) {
                        val angle = progress * 2f * PI.toFloat() + ring * 1.1f
                        val cx = width * 0.5f + cos(angle) * (120f + ring * 35f)
                        val cy = height * 0.45f + sin(angle * 0.8f) * (150f + ring * 28f)
                        paint.color = accentColor
                        paint.alpha = 55 + ring * 15
                        canvas.drawCircle(cx, cy, 80f + ring * 36f, paint)
                    }

                    // Subtle studio framing bars
                    paint.color = Color.argb(90, 255, 16, 42)
                    paint.strokeWidth = 4f
                    paint.style = Paint.Style.STROKE
                    canvas.drawRect(44f, 44f, width - 44f, height - 44f, paint)
                    paint.style = Paint.Style.FILL

                    canvas.drawText(title.uppercase(), width / 2f, height * 0.52f, textPaint)
                    canvas.drawText(
                        "RK DAVINCI STUDIO • %02d:%02d".format(frame / fps, frame % fps),
                        width / 2f,
                        height * 0.58f,
                        subPaint
                    )
                } finally {
                    inputSurface.unlockCanvasAndPost(canvas)
                }
                drainEncoder(false)
            }
            drainEncoder(true)
        } finally {
            runCatching { encoder.stop() }
            runCatching { encoder.release() }
            runCatching { inputSurface.release() }
            runCatching { if (muxerStarted) muxer.stop() }
            runCatching { muxer.release() }
        }
        outFile
    }

    /**
     * Generates a REAL PCM 16-bit WAV audio clip (beats, risers, synth pads, cinematic whoosh)
     * playable in Media3 ExoPlayer and mixable in Media3 Transformer export.
     */
    suspend fun synthesizeSfxWav(
        projectId: String,
        preset: String,
        durationSec: Float = 3.0f
    ): File = withContext(Dispatchers.IO) {
        val sampleRate = 44100
        val numSamples = (sampleRate * durationSec).toInt().coerceAtLeast(4410)
        val pcmBytes = ByteArray(numSamples * 2)
        val buffer = ByteBuffer.wrap(pcmBytes).order(ByteOrder.LITTLE_ENDIAN)

        for (i in 0 until numSamples) {
            val t = i.toDouble() / sampleRate
            val env = sin(PI * (i.toDouble() / numSamples)).coerceIn(0.0, 1.0)
            val sample = when (preset) {
                "Cinematic Impact" -> {
                    val freq = 90.0 * Math.pow(0.25, t / durationSec)
                    sin(2 * PI * freq * t) * Math.exp(-t * 2.2)
                }
                "Neon Whoosh" -> {
                    val sweep = 180.0 + 720.0 * sin(PI * t / durationSec)
                    sin(2 * PI * sweep * t) * env * 0.7
                }
                "Trap Beat 120BPM" -> {
                    val beatPhase = (t * 2.0) % 1.0
                    val kick = sin(2 * PI * (110.0 * Math.exp(-beatPhase * 12.0)) * beatPhase) * Math.exp(-beatPhase * 8.0)
                    val hihat = if (((t * 4.0) % 1.0) < 0.08) ((sin(i * 12.9898) * 43758.5453) % 1.0) * 0.25 else 0.0
                    (kick * 0.8 + hihat) * 0.85
                }
                "Ambient Pad" -> {
                    (sin(2 * PI * 220.0 * t) * 0.4 +
                        sin(2 * PI * 277.18 * t) * 0.3 +
                        sin(2 * PI * 329.63 * t) * 0.3) * env * 0.7
                }
                else -> {
                    val step = ((t * 4.0).toInt() % 4)
                    val freqs = doubleArrayOf(261.63, 329.63, 392.0, 523.25)
                    sin(2 * PI * freqs[step] * t) * env * 0.65
                }
            }
            val pcmVal = (sample.coerceIn(-1.0, 1.0) * 32767.0).toInt().toShort()
            buffer.putShort(pcmVal)
        }

        val outFile = File(
            projectMediaDir(projectId),
            "sfx_${UUID.randomUUID().toString().take(8)}.wav"
        )
        FileOutputStream(outFile).use { fos ->
            writeWavHeader(fos, pcmBytes.size, sampleRate, 1, 16)
            fos.write(pcmBytes)
        }
        outFile
    }

    private fun writeWavHeader(
        out: FileOutputStream,
        pcmDataSize: Int,
        sampleRate: Int,
        channels: Int,
        bitsPerSample: Int
    ) {
        val byteRate = sampleRate * channels * bitsPerSample / 8
        val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN)
        header.put("RIFF".toByteArray())
        header.putInt(36 + pcmDataSize)
        header.put("WAVE".toByteArray())
        header.put("fmt ".toByteArray())
        header.putInt(16)
        header.putShort(1)
        header.putShort(channels.toShort())
        header.putInt(sampleRate)
        header.putInt(byteRate)
        header.putShort((channels * bitsPerSample / 8).toShort())
        header.putShort(bitsPerSample.toShort())
        header.put("data".toByteArray())
        header.putInt(pcmDataSize)
        out.write(header.array())
    }

    private fun queryDisplayName(uri: Uri): String? {
        return runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) cursor.getString(0) else null
                }
        }.getOrNull()
    }
}
