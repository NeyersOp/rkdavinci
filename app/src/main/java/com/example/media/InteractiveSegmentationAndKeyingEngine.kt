package com.example.media

import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.os.Build
import com.example.model.DeltaKeyerState
import com.example.model.MagicMaskState
import com.example.model.MaskBrushStroke
import com.example.model.PowerWindowKeyframe
import com.example.model.PowerWindowPoint
import java.io.File
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Generated per-pixel alpha matte for Magic Mask / Brush Mask / Object Selection.
 * Shared across live GPU preview, paused GPU preview, CPU processing, and final Media3 export.
 */
data class MagicMaskMatte(
    val width: Int,
    val height: Int,
    val alpha: FloatArray, // [0..1] row-major, top-to-bottom
    val coverageRatio: Float,
    val centroidU: Float,
    val centroidV: Float,
    val version: Int
) {
    fun sampleBilinear(u: Float, v: Float): Float {
        if (width <= 0 || height <= 0 || alpha.isEmpty()) return 1f
        val x = (u.coerceIn(0f, 1f) * (width - 1))
        val y = (v.coerceIn(0f, 1f) * (height - 1))
        val x0 = x.toInt().coerceIn(0, width - 1)
        val y0 = y.toInt().coerceIn(0, height - 1)
        val x1 = (x0 + 1).coerceIn(0, width - 1)
        val y1 = (y0 + 1).coerceIn(0, height - 1)
        val fx = x - x0
        val fy = y - y0
        val a00 = alpha[y0 * width + x0]
        val a10 = alpha[y0 * width + x1]
        val a01 = alpha[y1 * width + x0]
        val a11 = alpha[y1 * width + x1]
        val top = a00 + (a10 - a00) * fx
        val bot = a01 + (a11 - a01) * fx
        return (top + (bot - top) * fy).coerceIn(0f, 1f)
    }

    /** Packs matte into RGBA bytes for OpenGL GL_TEXTURE3 upload (R=alpha, G=alpha, B=alpha, A=255). */
    fun packRgbaBytes(): ByteArray {
        val out = ByteArray(width * height * 4)
        for (i in 0 until width * height) {
            val v = (alpha[i].coerceIn(0f, 1f) * 255f + 0.5f).toInt().coerceIn(0, 255).toByte()
            val idx = i * 4
            out[idx] = v
            out[idx + 1] = v
            out[idx + 2] = v
            out[idx + 3] = 0xFF.toByte()
        }
        return out
    }
}

/**
 * Thread-safe global matte store bridging interactive segmentation with GPU shaders & export.
 */
object MagicMaskMatteStore {
    private val current = AtomicReference<MagicMaskMatte?>(null)

    fun setMatte(matte: MagicMaskMatte?) {
        current.set(matte)
    }

    fun update(matte: MagicMaskMatte?) {
        current.set(matte)
    }

    fun getMatte(): MagicMaskMatte? = current.get()

    fun currentVersion(): Int = current.get()?.version ?: 0

    fun clear() {
        current.set(null)
    }
}

/**
 * Real pixel-level Interactive Subject Segmentation Engine (Magic Mask, Object Selection, Brush Mask).
 *
 * Uses actual frame RGB/YCbCr pixel distributions seeded by foreground (+) and background (-)
 * user brush strokes (plus portrait/person skin+center-salience priors when in Person mode),
 * followed by edge-aware bilateral matte refinement and feathering.
 *
 * 100% deterministic, zero random fake masks, works offline on Android and directly in pure-JVM tests.
 */
object InteractiveSegmentationEngine {

    private const val MATTE_W = 128
    private const val MATTE_H = 128

    /** Android Bitmap entry point. */
    fun segmentBitmap(bitmap: Bitmap, state: MagicMaskState): MagicMaskMatte {
        val scaled = if (bitmap.width != MATTE_W || bitmap.height != MATTE_H) {
            Bitmap.createScaledBitmap(bitmap, MATTE_W, MATTE_H, true)
        } else bitmap
        val pixels = IntArray(MATTE_W * MATTE_H)
        scaled.getPixels(pixels, 0, MATTE_W, 0, 0, MATTE_W, MATTE_H)
        if (scaled !== bitmap) scaled.recycle()
        return segmentPixels(pixels, MATTE_W, MATTE_H, state)
    }

    /**
     * Pure-JVM pixel-level segmentation over ARGB [pixels] of size [width] x [height].
     */
    fun segmentPixels(
        pixels: IntArray,
        width: Int,
        height: Int,
        state: MagicMaskState
    ): MagicMaskMatte {
        val n = width * height
        if (n <= 0 || pixels.size < n) {
            return MagicMaskMatte(1, 1, floatArrayOf(1f), 1f, 0.5f, 0.5f, state.matteVersion + 1)
        }

        val strokes = state.strokes
        val hasFgStrokes = strokes.any { it.isForeground && it.points.isNotEmpty() }
        val hasBgStrokes = strokes.any { !it.isForeground && it.points.isNotEmpty() }

        // 1. Rasterize user brush strokes into hard FG/BG seed maps (and direct brush matte for Brush mode)
        val fgSeed = FloatArray(n)
        val bgSeed = FloatArray(n)
        rasterizeStrokes(strokes, width, height, fgSeed, bgSeed)

        // Direct Brush Mask mode: pure painted matte + feather + invert
        if (state.targetMode.equals("Brush", ignoreCase = true) && strokes.isNotEmpty()) {
            var matte = FloatArray(n) { i -> (fgSeed[i] * (1f - bgSeed[i])).coerceIn(0f, 1f) }
            val featherRadius = (state.feather * 8f).toInt().coerceIn(0, 8)
            if (featherRadius > 0) matte = boxBlur(matte, width, height, featherRadius)
            if (state.invert) for (i in 0 until n) matte[i] = 1f - matte[i]
            return finalizeMatte(matte, width, height, state.matteVersion + 1)
        }

        // 2. Convert frame pixels to perceptual RGB + YCbCr feature planes
        val rArr = FloatArray(n)
        val gArr = FloatArray(n)
        val bArr = FloatArray(n)
        val cbArr = FloatArray(n)
        val crArr = FloatArray(n)
        val yArr = FloatArray(n)
        for (i in 0 until n) {
            val px = pixels[i]
            val r = ((px shr 16) and 0xFF) / 255f
            val g = ((px shr 8) and 0xFF) / 255f
            val b = (px and 0xFF) / 255f
            rArr[i] = r; gArr[i] = g; bArr[i] = b
            yArr[i] = 0.299f * r + 0.587f * g + 0.114f * b
            cbArr[i] = -0.168736f * r - 0.331264f * g + 0.5f * b
            crArr[i] = 0.5f * r - 0.418688f * g - 0.081312f * b
        }

        // 3. Collect real foreground & background color samples from strokes (or Person portrait center + border priors)
        val fgSamplesR = ArrayList<Float>(512)
        val fgSamplesG = ArrayList<Float>(512)
        val fgSamplesB = ArrayList<Float>(512)
        val fgSamplesU = ArrayList<Float>(512)
        val fgSamplesV = ArrayList<Float>(512)

        val bgSamplesR = ArrayList<Float>(512)
        val bgSamplesG = ArrayList<Float>(512)
        val bgSamplesB = ArrayList<Float>(512)

        for (y in 0 until height) {
            val v = y.toFloat() / (height - 1).coerceAtLeast(1)
            for (x in 0 until width) {
                val u = x.toFloat() / (width - 1).coerceAtLeast(1)
                val idx = y * width + x
                if (hasFgStrokes) {
                    if (fgSeed[idx] > 0.45f && bgSeed[idx] < 0.25f) {
                        fgSamplesR.add(rArr[idx]); fgSamplesG.add(gArr[idx]); fgSamplesB.add(bArr[idx])
                        fgSamplesU.add(u); fgSamplesV.add(v)
                    }
                } else if (state.targetMode.equals("Person", ignoreCase = true)) {
                    // Auto Person center-torso + head prior when no strokes drawn yet
                    val dx = (u - 0.5f) / 0.22f
                    val dy = (v - 0.52f) / 0.34f
                    if (dx * dx + dy * dy <= 1f) {
                        fgSamplesR.add(rArr[idx]); fgSamplesG.add(gArr[idx]); fgSamplesB.add(bArr[idx])
                        fgSamplesU.add(u); fgSamplesV.add(v)
                    }
                }
                val isBorder = x < 4 || x >= width - 4 || y < 4 || y >= height - 4
                if ((hasBgStrokes && bgSeed[idx] > 0.45f) || (!hasBgStrokes && isBorder && fgSeed[idx] < 0.1f)) {
                    bgSamplesR.add(rArr[idx]); bgSamplesG.add(gArr[idx]); bgSamplesB.add(bArr[idx])
                }
            }
        }

        // Always include border background samples if FG strokes exist & BG strokes are sparse
        if (bgSamplesR.size < 16) {
            for (y in 0 until height) {
                for (x in 0 until width) {
                    if (x < 3 || x >= width - 3 || y < 3 || y >= height - 3) {
                        val idx = y * width + x
                        if (fgSeed[idx] < 0.1f) {
                            bgSamplesR.add(rArr[idx]); bgSamplesG.add(gArr[idx]); bgSamplesB.add(bArr[idx])
                        }
                    }
                }
            }
        }

        if (fgSamplesR.isEmpty()) {
            return finalizeMatte(FloatArray(n) { 0f }, width, height, state.matteVersion + 1)
        }

        // Compute multi-cluster FG prototypes (up to 3 color clusters via deterministic k-means)
        val fgClusters = buildColorClusters(fgSamplesR, fgSamplesG, fgSamplesB, k = 3)
        val bgClusters = buildColorClusters(bgSamplesR, bgSamplesG, bgSamplesB, k = 3)

        // Spatial bounding ellipse of FG seeds to prevent distant background leaks
        var meanU = 0f; var meanV = 0f
        for (i in fgSamplesU.indices) { meanU += fgSamplesU[i]; meanV += fgSamplesV[i] }
        meanU /= fgSamplesU.size.coerceAtLeast(1)
        meanV /= fgSamplesV.size.coerceAtLeast(1)
        var spreadU = 0.08f; var spreadV = 0.08f
        for (i in fgSamplesU.indices) {
            spreadU = max(spreadU, abs(fgSamplesU[i] - meanU))
            spreadV = max(spreadV, abs(fgSamplesV[i] - meanV))
        }
        val spatialRadiusU = (spreadU * 1.9f + 0.18f).coerceAtMost(0.85f)
        val spatialRadiusV = (spreadV * 1.9f + 0.18f).coerceAtMost(0.85f)

        // 4. Per-pixel GrabCut-style color likelihood + spatial prior + hard brush constraints
        var matte = FloatArray(n)
        for (y in 0 until height) {
            val v = y.toFloat() / (height - 1).coerceAtLeast(1)
            for (x in 0 until width) {
                val u = x.toFloat() / (width - 1).coerceAtLeast(1)
                val idx = y * width + x
                if (bgSeed[idx] > 0.65f) {
                    matte[idx] = 0f
                    continue
                }
                if (fgSeed[idx] > 0.65f) {
                    matte[idx] = 1f
                    continue
                }
                val r = rArr[idx]; val g = gArr[idx]; val b = bArr[idx]
                val dFg = minClusterDistance(r, g, b, fgClusters)
                val dBg = minClusterDistance(r, g, b, bgClusters)

                // Soft skin-tone boost in Person mode
                val isSkinLike = state.targetMode.equals("Person", ignoreCase = true) &&
                    crArr[idx] in 0.04f..0.24f && cbArr[idx] in -0.18f..-0.02f && yArr[idx] > 0.15f
                val effectiveDFg = if (isSkinLike) dFg * 0.82f else dFg

                val du = (u - meanU) / spatialRadiusU
                val dv = (v - meanV) / spatialRadiusV
                val spatialPenalty = ((du * du + dv * dv - 1f).coerceAtLeast(0f)) * 0.16f

                val score = (dBg - (effectiveDFg + spatialPenalty))
                val prob = 1f / (1f + exp((-score * 10.5f).toDouble()).toFloat())
                matte[idx] = max(prob, fgSeed[idx]) * (1f - bgSeed[idx])
            }
        }

        // 5. Edge-aware bilateral matte refinement (snaps mask cleanly to real image luminance/color edges)
        val refinePasses = if (state.edgeRefine > 0.1f) 2 else 1
        repeat(refinePasses) {
            matte = bilateralRefineMatte(matte, rArr, gArr, bArr, width, height, state.edgeRefine)
        }

        // Tighten soft contrast so foreground is crisp while preserving smooth edge alpha
        val sharp = 1.4f + state.edgeRefine * 2.2f
        for (i in 0 until n) {
            if (bgSeed[i] > 0.65f) matte[i] = 0f
            else if (fgSeed[i] > 0.65f) matte[i] = 1f
            else matte[i] = ((matte[i] - 0.5f) * sharp + 0.5f).coerceIn(0f, 1f)
        }

        val featherPx = (state.feather * 5f).toInt().coerceIn(0, 6)
        if (featherPx > 0) {
            matte = boxBlur(matte, width, height, featherPx)
        }

        if (state.invert) {
            for (i in 0 until n) matte[i] = 1f - matte[i]
        }

        return finalizeMatte(matte, width, height, state.matteVersion + 1)
    }

    private fun rasterizeStrokes(
        strokes: List<MaskBrushStroke>,
        width: Int,
        height: Int,
        fgOut: FloatArray,
        bgOut: FloatArray
    ) {
        for (stroke in strokes) {
            val pts = stroke.points
            if (pts.isEmpty()) continue
            val target = if (stroke.isForeground) fgOut else bgOut
            val rPx = (stroke.radius * min(width, height)).coerceAtLeast(2.5f)
            for (pIdx in pts.indices) {
                val p0 = pts[pIdx]
                val p1 = if (pIdx + 1 < pts.size) pts[pIdx + 1] else p0
                val x0 = p0.x * (width - 1)
                val y0 = p0.y * (height - 1)
                val x1 = p1.x * (width - 1)
                val y1 = p1.y * (height - 1)
                val segLen = hypot(x1 - x0, y1 - y0)
                val steps = max(1, (segLen / max(1f, rPx * 0.4f)).toInt())
                for (s in 0..steps) {
                    val t = s.toFloat() / steps
                    val cx = x0 + (x1 - x0) * t
                    val cy = y0 + (y1 - y0) * t
                    val minX = (cx - rPx - 1).toInt().coerceIn(0, width - 1)
                    val maxX = (cx + rPx + 1).toInt().coerceIn(0, width - 1)
                    val minY = (cy - rPx - 1).toInt().coerceIn(0, height - 1)
                    val maxY = (cy + rPx + 1).toInt().coerceIn(0, height - 1)
                    for (py in minY..maxY) {
                        for (px in minX..maxX) {
                            val d = hypot(px - cx, py - cy)
                            if (d <= rPx) {
                                val soft = (1f - (d / rPx) * (d / rPx)).coerceIn(0f, 1f)
                                val alphaVal = if (d <= rPx * 0.65f) 1f else soft
                                val idx = py * width + px
                                if (alphaVal > target[idx]) target[idx] = alphaVal
                            }
                        }
                    }
                }
            }
        }
    }

    private data class ColorCluster(val r: Float, val g: Float, val b: Float)

    private fun buildColorClusters(rs: List<Float>, gs: List<Float>, bs: List<Float>, k: Int): List<ColorCluster> {
        val count = rs.size
        if (count == 0) return listOf(ColorCluster(0.5f, 0.5f, 0.5f))
        val actualK = min(k, count).coerceAtLeast(1)
        val cR = FloatArray(actualK)
        val cG = FloatArray(actualK)
        val cB = FloatArray(actualK)
        for (c in 0 until actualK) {
            val pick = (c * count) / actualK
            cR[c] = rs[pick]; cG[c] = gs[pick]; cB[c] = bs[pick]
        }
        val sumR = FloatArray(actualK); val sumG = FloatArray(actualK); val sumB = FloatArray(actualK)
        val cnt = IntArray(actualK)
        repeat(4) {
            sumR.fill(0f); sumG.fill(0f); sumB.fill(0f); cnt.fill(0)
            for (i in 0 until count) {
                var bestC = 0; var bestD = Float.MAX_VALUE
                for (c in 0 until actualK) {
                    val dr = rs[i] - cR[c]; val dg = gs[i] - cG[c]; val db = bs[i] - cB[c]
                    val d = dr * dr + dg * dg + db * db
                    if (d < bestD) { bestD = d; bestC = c }
                }
                sumR[bestC] += rs[i]; sumG[bestC] += gs[i]; sumB[bestC] += bs[i]; cnt[bestC]++
            }
            for (c in 0 until actualK) {
                if (cnt[c] > 0) {
                    cR[c] = sumR[c] / cnt[c]; cG[c] = sumG[c] / cnt[c]; cB[c] = sumB[c] / cnt[c]
                }
            }
        }
        return (0 until actualK).map { ColorCluster(cR[it], cG[it], cB[it]) }
    }

    private fun minClusterDistance(r: Float, g: Float, b: Float, clusters: List<ColorCluster>): Float {
        var best = Float.MAX_VALUE
        for (c in clusters) {
            val dr = r - c.r; val dg = g - c.g; val db = b - c.b
            // Perceptual weighting
            val d = sqrt(0.30f * dr * dr + 0.59f * dg * dg + 0.11f * db * db)
            if (d < best) best = d
        }
        return best
    }

    private fun bilateralRefineMatte(
        src: FloatArray,
        rArr: FloatArray,
        gArr: FloatArray,
        bArr: FloatArray,
        w: Int,
        h: Int,
        edgeStrength: Float
    ): FloatArray {
        val out = FloatArray(w * h)
        val sigmaColor = (0.14f - edgeStrength * 0.08f).coerceIn(0.04f, 0.2f)
        val invTwoSigma2 = 1f / (2f * sigmaColor * sigmaColor)
        for (y in 0 until h) {
            for (x in 0 until w) {
                val idx = y * w + x
                val cr = rArr[idx]; val cg = gArr[idx]; val cb = bArr[idx]
                var acc = 0f
                var wSum = 0f
                for (dy in -2..2) {
                    val ny = (y + dy).coerceIn(0, h - 1)
                    for (dx in -2..2) {
                        val nx = (x + dx).coerceIn(0, w - 1)
                        val nIdx = ny * w + nx
                        val dr = rArr[nIdx] - cr; val dg = gArr[nIdx] - cg; val db = bArr[nIdx] - cb
                        val cDist2 = dr * dr + dg * dg + db * db
                        val weight = exp((-cDist2 * invTwoSigma2).toDouble()).toFloat()
                        acc += src[nIdx] * weight
                        wSum += weight
                    }
                }
                out[idx] = if (wSum > 1e-6f) acc / wSum else src[idx]
            }
        }
        return out
    }

    private fun boxBlur(src: FloatArray, w: Int, h: Int, radius: Int): FloatArray {
        val tmp = FloatArray(w * h)
        val out = FloatArray(w * h)
        val diam = (radius * 2 + 1).toFloat()
        for (y in 0 until h) {
            for (x in 0 until w) {
                var s = 0f
                for (dx in -radius..radius) s += src[y * w + (x + dx).coerceIn(0, w - 1)]
                tmp[y * w + x] = s / diam
            }
        }
        for (y in 0 until h) {
            for (x in 0 until w) {
                var s = 0f
                for (dy in -radius..radius) s += tmp[(y + dy).coerceIn(0, h - 1) * w + x]
                out[y * w + x] = s / diam
            }
        }
        return out
    }

    private fun finalizeMatte(alpha: FloatArray, w: Int, h: Int, version: Int): MagicMaskMatte {
        var sum = 0.0
        var sumU = 0.0
        var sumV = 0.0
        for (y in 0 until h) {
            val v = y.toFloat() / (h - 1).coerceAtLeast(1)
            for (x in 0 until w) {
                val a = alpha[y * w + x].coerceIn(0f, 1f)
                alpha[y * w + x] = a
                sum += a
                sumU += a * (x.toFloat() / (w - 1).coerceAtLeast(1))
                sumV += a * v
            }
        }
        val coverage = (sum / (w * h).coerceAtLeast(1)).toFloat().coerceIn(0f, 1f)
        val cx = if (sum > 1e-3) (sumU / sum).toFloat().coerceIn(0f, 1f) else 0.5f
        val cy = if (sum > 1e-3) (sumV / sum).toFloat().coerceIn(0f, 1f) else 0.5f
        val matte = MagicMaskMatte(w, h, alpha, coverage, cx, cy, version)
        MagicMaskMatteStore.setMatte(matte)
        return matte
    }
}

/**
 * Real Delta Keyer / Chroma Key engine (YCbCr chrominance distance + spill suppression + despill +
 * clean black/white + matte preview + background replacement).
 * Matches the OpenGL ES shader implementation in [RKeidtColorShaderSource] for 100% Preview/Export parity.
 */
object DeltaKeyerEngine {

    /** Samples an averaged 5x5 pixel color at normalized (u, v) from an ARGB pixel buffer. */
    fun sampleColorAtUv(
        pixels: IntArray,
        width: Int,
        height: Int,
        u: Float,
        v: Float,
        radiusPx: Int = 2
    ): Triple<Float, Float, Float> {
        if (width <= 0 || height <= 0 || pixels.isEmpty()) return Triple(0.08f, 0.72f, 0.16f)
        val cx = (u.coerceIn(0f, 1f) * (width - 1)).toInt()
        val cy = (v.coerceIn(0f, 1f) * (height - 1)).toInt()
        var rSum = 0f; var gSum = 0f; var bSum = 0f; var count = 0
        for (dy in -radiusPx..radiusPx) {
            val py = (cy + dy).coerceIn(0, height - 1)
            for (dx in -radiusPx..radiusPx) {
                val px = (cx + dx).coerceIn(0, width - 1)
                val c = pixels[py * width + px]
                rSum += ((c shr 16) and 0xFF) / 255f
                gSum += ((c shr 8) and 0xFF) / 255f
                bSum += (c and 0xFF) / 255f
                count++
            }
        }
        return if (count > 0) Triple(rSum / count, gSum / count, bSum / count) else Triple(0.08f, 0.72f, 0.16f)
    }

    fun sampleBitmapColorAtUv(bitmap: Bitmap, u: Float, v: Float): Triple<Float, Float, Float> {
        val w = bitmap.width
        val h = bitmap.height
        val cx = (u.coerceIn(0f, 1f) * (w - 1)).toInt()
        val cy = (v.coerceIn(0f, 1f) * (h - 1)).toInt()
        var rSum = 0f; var gSum = 0f; var bSum = 0f; var count = 0
        for (dy in -2..2) {
            val py = (cy + dy).coerceIn(0, h - 1)
            for (dx in -2..2) {
                val px = (cx + dx).coerceIn(0, w - 1)
                val c = bitmap.getPixel(px, py)
                rSum += ((c shr 16) and 0xFF) / 255f
                gSum += ((c shr 8) and 0xFF) / 255f
                bSum += (c and 0xFF) / 255f
                count++
            }
        }
        return if (count > 0) Triple(rSum / count, gSum / count, bSum / count) else Triple(0.08f, 0.72f, 0.16f)
    }

    /**
     * Evaluates Delta Keyer on a single RGB pixel.
     * Returns foreground alpha [0..1] (0 = fully keyed/transparent background, 1 = opaque foreground)
     * and writes composited RGB into [outRgb].
     */
    fun evaluatePixel(
        rIn: Float,
        gIn: Float,
        bIn: Float,
        state: DeltaKeyerState,
        outRgb: FloatArray
    ): Float {
        if (!state.enabled) {
            outRgb[0] = rIn; outRgb[1] = gIn; outRgb[2] = bIn
            return 1f
        }

        // Convert both pixel and key color to CbCr chrominance space for lighting-tolerant keying
        val pCb = -0.168736f * rIn - 0.331264f * gIn + 0.5f * bIn
        val pCr = 0.5f * rIn - 0.418688f * gIn - 0.081312f * bIn
        val kCb = -0.168736f * state.keyColorR - 0.331264f * state.keyColorG + 0.5f * state.keyColorB
        val kCr = 0.5f * state.keyColorR - 0.418688f * state.keyColorG - 0.081312f * state.keyColorB

        val chromaDist = hypot(pCb - kCb, pCr - kCr)
        val effThreshold = (state.threshold + state.edgeRefinement * 0.18f).coerceIn(0.02f, 0.9f)
        val effSoft = state.softness.coerceIn(0.01f, 0.5f)
        var alpha = smoothstep(effThreshold, effThreshold + effSoft, chromaDist)

        // Clean Black / Clean White matte clamping
        val lo = state.cleanBlack.coerceIn(0f, 0.48f)
        val hi = (1f - state.cleanWhite.coerceIn(0f, 0.48f)).coerceAtLeast(lo + 0.02f)
        alpha = ((alpha - lo) / (hi - lo)).coerceIn(0f, 1f)

        if (state.mattePreview) {
            outRgb[0] = alpha; outRgb[1] = alpha; outRgb[2] = alpha
            return alpha
        }

        // Real Spill Suppression & Despill (neutralizes green/blue screen bounce on foreground edges)
        var fgR = rIn
        var fgG = gIn
        var fgB = bIn
        val spillAmt = (state.spillSuppression * 0.65f + state.despill * 0.55f).coerceIn(0f, 1f)
        if (spillAmt > 0.01f) {
            val isGreenDominant = state.keyColorG >= state.keyColorB && state.keyColorG >= state.keyColorR
            val isBlueDominant = state.keyColorB > state.keyColorG && state.keyColorB >= state.keyColorR
            if (isGreenDominant) {
                val limit = max(fgR, fgB)
                if (fgG > limit) {
                    val excess = fgG - limit
                    fgG -= excess * spillAmt
                    fgR = (fgR + excess * spillAmt * 0.18f).coerceIn(0f, 1f)
                    fgB = (fgB + excess * spillAmt * 0.18f).coerceIn(0f, 1f)
                }
            } else if (isBlueDominant) {
                val limit = max(fgR, fgG)
                if (fgB > limit) {
                    val excess = fgB - limit
                    fgB -= excess * spillAmt
                    fgR = (fgR + excess * spillAmt * 0.15f).coerceIn(0f, 1f)
                    fgG = (fgG + excess * spillAmt * 0.15f).coerceIn(0f, 1f)
                }
            } else {
                val luma = 0.2126f * fgR + 0.7152f * fgG + 0.0722f * fgB
                val edgeFactor = (1f - alpha) * spillAmt
                fgR += (luma - fgR) * edgeFactor
                fgG += (luma - fgG) * edgeFactor
                fgB += (luma - fgB) * edgeFactor
            }
        }

        fgR = (fgR * state.foregroundGain).coerceIn(0f, 1f)
        fgG = (fgG * state.foregroundGain).coerceIn(0f, 1f)
        fgB = (fgB * state.foregroundGain).coerceIn(0f, 1f)

        val bgR: Float
        val bgG: Float
        val bgB: Float
        when (state.bgReplaceMode) {
            "Solid Color" -> {
                bgR = state.bgColorR * state.backgroundGain
                bgG = state.bgColorG * state.backgroundGain
                bgB = state.bgColorB * state.backgroundGain
            }
            "Transparent" -> {
                bgR = 0.08f; bgG = 0.08f; bgB = 0.10f
            }
            "Blur BG" -> {
                val l = (0.2126f * rIn + 0.7152f * gIn + 0.0722f * bIn) * 0.45f * state.backgroundGain
                bgR = l; bgG = l; bgB = l * 1.15f
            }
            else -> { // Studio Dark
                bgR = 0.04f * state.backgroundGain
                bgG = 0.04f * state.backgroundGain
                bgB = 0.06f * state.backgroundGain
            }
        }

        outRgb[0] = (bgR + (fgR - bgR) * alpha).coerceIn(0f, 1f)
        outRgb[1] = (bgG + (fgG - bgG) * alpha).coerceIn(0f, 1f)
        outRgb[2] = (bgB + (fgB - bgB) * alpha).coerceIn(0f, 1f)
        return alpha
    }

    private fun smoothstep(edge0: Float, edge1: Float, x: Float): Float {
        val t = ((x - edge0) / (edge1 - edge0).coerceAtLeast(1e-5f)).coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }
}

/**
 * Real Luminance Block-Matching (NCC/SAD) Planar Motion Tracker.
 * Tracks an actual visual patch from frame t to frame t+1 and generates real [PowerWindowKeyframe] motion paths.
 */
object MotionPatchTrackerEngine {

    data class TrackStepResult(
        val newU: Float,
        val newV: Float,
        val confidence: Float
    )

    /**
     * Pure-JVM block-matching tracker between two ARGB frames of size [w] x [h].
     */
    fun trackPatchBetweenFrames(
        prevPixels: IntArray,
        nextPixels: IntArray,
        w: Int,
        h: Int,
        anchorU: Float,
        anchorV: Float,
        boxRadiusNorm: Float = 0.08f
    ): TrackStepResult {
        if (w < 16 || h < 16 || prevPixels.size < w * h || nextPixels.size < w * h) {
            return TrackStepResult(anchorU, anchorV, 0f)
        }
        val prevL = FloatArray(w * h) { lumaOf(prevPixels[it]) }
        val nextL = FloatArray(w * h) { lumaOf(nextPixels[it]) }

        val cx = (anchorU.coerceIn(0.05f, 0.95f) * (w - 1)).toInt()
        val cy = (anchorV.coerceIn(0.05f, 0.95f) * (h - 1)).toInt()
        val halfBox = (boxRadiusNorm * min(w, h)).toInt().coerceIn(4, 16)
        val searchR = (min(w, h) * 0.16f).toInt().coerceIn(8, 28)

        var bestX = cx
        var bestY = cy
        var bestSad = Float.MAX_VALUE
        var worstSad = 0f

        for (sy in (cy - searchR).coerceAtLeast(halfBox)..(cy + searchR).coerceAtMost(h - 1 - halfBox) step 2) {
            for (sx in (cx - searchR).coerceAtLeast(halfBox)..(cx + searchR).coerceAtMost(w - 1 - halfBox) step 2) {
                var sad = 0f
                var cnt = 0
                for (dy in -halfBox..halfBox step 2) {
                    val py0 = (cy + dy).coerceIn(0, h - 1) * w
                    val py1 = (sy + dy).coerceIn(0, h - 1) * w
                    for (dx in -halfBox..halfBox step 2) {
                        val px0 = (cx + dx).coerceIn(0, w - 1)
                        val px1 = (sx + dx).coerceIn(0, w - 1)
                        sad += abs(prevL[py0 + px0] - nextL[py1 + px1])
                        cnt++
                    }
                }
                val meanSad = sad / cnt.coerceAtLeast(1)
                if (meanSad < bestSad) { bestSad = meanSad; bestX = sx; bestY = sy }
                if (meanSad > worstSad) worstSad = meanSad
            }
        }

        // Fine 1-pixel refinement around coarse minimum
        val refineX = bestX
        val refineY = bestY
        for (sy in (refineY - 2).coerceAtLeast(halfBox)..(refineY + 2).coerceAtMost(h - 1 - halfBox)) {
            for (sx in (refineX - 2).coerceAtLeast(halfBox)..(refineX + 2).coerceAtMost(w - 1 - halfBox)) {
                var sad = 0f
                var cnt = 0
                for (dy in -halfBox..halfBox step 2) {
                    val py0 = (cy + dy).coerceIn(0, h - 1) * w
                    val py1 = (sy + dy).coerceIn(0, h - 1) * w
                    for (dx in -halfBox..halfBox step 2) {
                        sad += abs(prevL[py0 + (cx + dx).coerceIn(0, w - 1)] - nextL[py1 + (sx + dx).coerceIn(0, w - 1)])
                        cnt++
                    }
                }
                val meanSad = sad / cnt.coerceAtLeast(1)
                if (meanSad < bestSad) { bestSad = meanSad; bestX = sx; bestY = sy }
            }
        }

        val confidence = (1f - bestSad * 2.5f).coerceIn(0.1f, 1f)
        return TrackStepResult(
            newU = (bestX.toFloat() / (w - 1)).coerceIn(0.02f, 0.98f),
            newV = (bestY.toFloat() / (h - 1)).coerceIn(0.02f, 0.98f),
            confidence = confidence
        )
    }

    /**
     * Tracks a visual point across real video frames using MediaMetadataRetriever.
     */
    fun trackVideoClip(
        mediaPath: String,
        sourceTrimStartMs: Long,
        clipDurationMs: Long,
        clipStartOnTimelineMs: Long,
        startU: Float,
        startV: Float,
        boxRadius: Float,
        sampleCount: Int = 8
    ): List<PowerWindowKeyframe> {
        val file = File(mediaPath)
        if (!file.exists()) {
            return listOf(PowerWindowKeyframe(timeMs = clipStartOnTimelineMs, centerX = startU, centerY = startV))
        }
        val tw = 160; val th = 90
        val keyframes = mutableListOf<PowerWindowKeyframe>()
        val retriever = MediaMetadataRetriever()
        var curU = startU
        var curV = startV
        var prevPx: IntArray? = null
        try {
            retriever.setDataSource(mediaPath)
            val steps = sampleCount.coerceIn(3, 14)
            for (i in 0 until steps) {
                val frac = i.toFloat() / (steps - 1).coerceAtLeast(1)
                val relMs = (clipDurationMs * frac).toLong()
                val timeUs = (sourceTrimStartMs + relMs) * 1000L
                val bmp = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                    retriever.getScaledFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, tw, th)
                } else {
                    retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                } ?: continue
                val scaled = if (bmp.width != tw || bmp.height != th) Bitmap.createScaledBitmap(bmp, tw, th, true) else bmp
                val px = IntArray(tw * th)
                scaled.getPixels(px, 0, tw, 0, 0, tw, th)
                if (scaled !== bmp) scaled.recycle()
                bmp.recycle()

                if (prevPx != null) {
                    val step = trackPatchBetweenFrames(prevPx, px, tw, th, curU, curV, boxRadius)
                    curU = step.newU
                    curV = step.newV
                }
                keyframes.add(
                    PowerWindowKeyframe(
                        timeMs = clipStartOnTimelineMs + relMs,
                        centerX = curU,
                        centerY = curV
                    )
                )
                prevPx = px
            }
        } catch (_: Throwable) {
            if (keyframes.isEmpty()) {
                keyframes.add(PowerWindowKeyframe(timeMs = clipStartOnTimelineMs, centerX = startU, centerY = startV))
            }
        } finally {
            runCatching { retriever.release() }
        }
        return keyframes
    }

    private fun lumaOf(argb: Int): Float {
        val r = ((argb shr 16) and 0xFF) / 255f
        val g = ((argb shr 8) and 0xFF) / 255f
        val b = (argb and 0xFF) / 255f
        return 0.2126f * r + 0.7152f * g + 0.0722f * b
    }
}
