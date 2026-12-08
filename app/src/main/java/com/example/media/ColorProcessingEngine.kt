package com.example.media

import android.graphics.Bitmap
import com.example.model.AppliedEffectInstance
import com.example.model.ColorCorrectionNode
import com.example.model.ColorGradeState
import com.example.model.ColorNodeType
import com.example.model.ColorWheelValue
import com.example.model.CurveChannelType
import com.example.model.CurvePoint
import com.example.model.CurvesState
import com.example.model.HdrZoneValue
import com.example.model.HslQualifierState
import com.example.model.PowerWindowKeyframe
import com.example.model.PowerWindowPoint
import com.example.model.PowerWindowState
import com.example.model.PowerWindowType
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

data class SampledPixelColor(
    val r: Float,
    val g: Float,
    val b: Float,
    val hueDeg: Float,
    val saturation: Float,
    val luminance: Float
)

/**
 * Monotone cubic Hermite spline (Fritsch-Carlson) for smooth, overshoot-free
 * grading curves compiled into 256-sample 1D LUTs.
 */
object CurveInterpolator {

    fun compileLut256(points: List<CurvePoint>, isDeltaCurve: Boolean = false): FloatArray {
        val lut = FloatArray(256)
        val defaultVal = if (isDeltaCurve) 0.5f else 0f
        if (points.isEmpty()) {
            for (i in 0 until 256) lut[i] = if (isDeltaCurve) 0.5f else i / 255f
            return lut
        }
        val sorted = points
            .map { CurvePoint(it.x.coerceIn(0f, 1f), it.y.coerceIn(0f, 1f)) }
            .sortedBy { it.x }
            .fold(mutableListOf<CurvePoint>()) { acc, p ->
                if (acc.isEmpty() || abs(acc.last().x - p.x) > 0.002f) acc.add(p)
                else acc[acc.lastIndex] = p
                acc
            }
        if (sorted.size == 1) {
            lut.fill(sorted[0].y)
            return lut
        }
        val n = sorted.size
        val xs = FloatArray(n) { sorted[it].x }
        val ys = FloatArray(n) { sorted[it].y }
        val d = FloatArray(n - 1)
        val m = FloatArray(n)
        for (i in 0 until n - 1) {
            val dx = (xs[i + 1] - xs[i]).coerceAtLeast(1e-5f)
            d[i] = (ys[i + 1] - ys[i]) / dx
        }
        m[0] = d[0]
        m[n - 1] = d[n - 2]
        for (i in 1 until n - 1) {
            m[i] = if (d[i - 1] * d[i] <= 0f) 0f else (d[i - 1] + d[i]) * 0.5f
        }
        // Fritsch-Carlson monotonicity clamp
        for (i in 0 until n - 1) {
            if (abs(d[i]) < 1e-6f) {
                m[i] = 0f
                m[i + 1] = 0f
            } else {
                val a = m[i] / d[i]
                val b = m[i + 1] / d[i]
                val h = hypot(a, b)
                if (h > 3f) {
                    val t = 3f / h
                    m[i] = t * a * d[i]
                    m[i + 1] = t * b * d[i]
                }
            }
        }

        for (i in 0 until 256) {
            val x = i / 255f
            val y = when {
                x <= xs[0] -> ys[0]
                x >= xs[n - 1] -> ys[n - 1]
                else -> {
                    var seg = 0
                    while (seg < n - 2 && x > xs[seg + 1]) seg++
                    val dx = (xs[seg + 1] - xs[seg]).coerceAtLeast(1e-5f)
                    val t = ((x - xs[seg]) / dx).coerceIn(0f, 1f)
                    val t2 = t * t
                    val t3 = t2 * t
                    val h00 = 2f * t3 - 3f * t2 + 1f
                    val h10 = t3 - 2f * t2 + t
                    val h01 = -2f * t3 + 3f * t2
                    val h11 = t3 - t2
                    (h00 * ys[seg] + h10 * dx * m[seg] + h01 * ys[seg + 1] + h11 * dx * m[seg + 1])
                        .coerceIn(0f, 1f)
                }
            }
            lut[i] = if (y.isNaN()) defaultVal else y
        }
        return lut
    }

    fun sampleLut(lut: FloatArray, x: Float): Float {
        val pos = x.coerceIn(0f, 1f) * 255f
        val i0 = pos.toInt().coerceIn(0, 255)
        val i1 = (i0 + 1).coerceAtMost(255)
        val f = pos - i0
        return lut[i0] + (lut[i1] - lut[i0]) * f
    }

    fun isIdentityCurve(lut: FloatArray, isDeltaCurve: Boolean): Boolean {
        for (i in 0 until 256 step 4) {
            val expected = if (isDeltaCurve) 0.5f else i / 255f
            if (abs(lut[i] - expected) > 0.004f) return false
        }
        return true
    }
}

/**
 * Precompiled grading pipeline shared by CPU pixel grading, Scopes, Eyedropper, and GPU GLSL shader.
 */
data class ColorPipelineCompiled(
    val grade: ColorGradeState,
    val masterLut: FloatArray,
    val redLut: FloatArray,
    val greenLut: FloatArray,
    val blueLut: FloatArray,
    val hueVsHueLut: FloatArray,
    val hueVsSatLut: FloatArray,
    val hueVsLumLut: FloatArray,
    val lumVsSatLut: FloatArray,
    val lumVsHueLut: FloatArray,
    val hasActiveCurves: Boolean,
    val hasActiveHslCurves: Boolean,
    val primaryLut3D: CubeLut3D?,
    val nodeLuts: Map<String, CubeLut3D>,
    val effectiveBlur: Float,
    val effectiveSharpen: Float
) {
    /**
     * Packs all 9 256-entry curves into a 256x3 RGBA byte array for GPU GL_TEXTURE_2D upload:
     * Row 0: R=master, G=red, B=green, A=blue
     * Row 1: R=hueVsHue, G=hueVsSat, B=hueVsLum, A=lumVsSat
     * Row 2: R=lumVsHue, G=0.5, B=0.5, A=1.0
     */
    fun packCurvesTexture256x3Rgba(): ByteArray {
        val bytes = ByteArray(256 * 3 * 4)
        for (i in 0 until 256) {
            val r0 = i * 4
            bytes[r0] = toUByte(masterLut[i])
            bytes[r0 + 1] = toUByte(redLut[i])
            bytes[r0 + 2] = toUByte(greenLut[i])
            bytes[r0 + 3] = toUByte(blueLut[i])

            val r1 = (256 + i) * 4
            bytes[r1] = toUByte(hueVsHueLut[i])
            bytes[r1 + 1] = toUByte(hueVsSatLut[i])
            bytes[r1 + 2] = toUByte(hueVsLumLut[i])
            bytes[r1 + 3] = toUByte(lumVsSatLut[i])

            val r2 = (512 + i) * 4
            bytes[r2] = toUByte(lumVsHueLut[i])
            bytes[r2 + 1] = 128.toByte()
            bytes[r2 + 2] = 128.toByte()
            bytes[r2 + 3] = 255.toByte()
        }
        return bytes
    }

    private fun toUByte(v: Float): Byte = (v.coerceIn(0f, 1f) * 255f + 0.5f).toInt().toByte()
}

/**
 * Unified professional Color Processing Engine.
 * Executes real non-linear color math identically on CPU (still images, scopes, matte preview,
 * eyedropper, unit tests) and mirrors exact formulas in RKeidtColorGlEffect (GPU live playback + export).
 */
object ColorProcessingEngine {

    fun compile(grade: ColorGradeState): ColorPipelineCompiled {
        val curves = grade.curves
        val masterLut = CurveInterpolator.compileLut256(curves.masterRgb, false)
        val redLut = CurveInterpolator.compileLut256(curves.red, false)
        val greenLut = CurveInterpolator.compileLut256(curves.green, false)
        val blueLut = CurveInterpolator.compileLut256(curves.blue, false)

        // Blend legacy scalar curves if user moved older sliders
        if (abs(grade.curveLuma) > 0.001f || abs(grade.curveRed) > 0.001f || abs(grade.curveGreen) > 0.001f || abs(grade.curveBlue) > 0.001f) {
            for (i in 0 until 256) {
                val x = i / 255f
                val bell = 4f * x * (1f - x)
                masterLut[i] = (masterLut[i] + grade.curveLuma * 0.25f * bell).coerceIn(0f, 1f)
                redLut[i] = (redLut[i] + grade.curveRed * 0.25f * bell).coerceIn(0f, 1f)
                greenLut[i] = (greenLut[i] + grade.curveGreen * 0.25f * bell).coerceIn(0f, 1f)
                blueLut[i] = (blueLut[i] + grade.curveBlue * 0.25f * bell).coerceIn(0f, 1f)
            }
        }

        val hvh = CurveInterpolator.compileLut256(curves.hueVsHue, true)
        val hvs = CurveInterpolator.compileLut256(curves.hueVsSat, true)
        val hvl = CurveInterpolator.compileLut256(curves.hueVsLum, true)
        val lvs = CurveInterpolator.compileLut256(curves.lumVsSat, true)
        val lvh = CurveInterpolator.compileLut256(curves.lumVsHue, true)

        val hasRgbCurves = !CurveInterpolator.isIdentityCurve(masterLut, false) ||
            !CurveInterpolator.isIdentityCurve(redLut, false) ||
            !CurveInterpolator.isIdentityCurve(greenLut, false) ||
            !CurveInterpolator.isIdentityCurve(blueLut, false)

        val hasHslCurves = !CurveInterpolator.isIdentityCurve(hvh, true) ||
            !CurveInterpolator.isIdentityCurve(hvs, true) ||
            !CurveInterpolator.isIdentityCurve(hvl, true) ||
            !CurveInterpolator.isIdentityCurve(lvs, true) ||
            !CurveInterpolator.isIdentityCurve(lvh, true) ||
            abs(grade.hueShift) > 0.01f || abs(grade.hueSatBoost) > 0.01f ||
            abs(grade.hueLumBoost) > 0.01f || abs(grade.lumVsSat) > 0.01f || abs(grade.satVsSat) > 0.01f

        val primaryLut = CubeLutEngine.resolveForGrade(grade)
        val nodeLuts = HashMap<String, CubeLut3D>()
        var blurSum = 0f
        var sharpenSum = 0f
        grade.colorNodes.filter { it.enabled }.forEach { node ->
            val type = runCatching { ColorNodeType.valueOf(node.nodeType) }.getOrDefault(ColorNodeType.SERIAL)
            if (type == ColorNodeType.LUT) {
                CubeLutEngine.resolveForNode(node.lutName, node.lutFilePath)?.let { nodeLuts[node.id] = it }
            }
            if (type == ColorNodeType.BLUR || node.blurAmount > 0.01f) blurSum += node.blurAmount
            if (type == ColorNodeType.SHARPEN || node.sharpenAmount > 0.01f) sharpenSum += node.sharpenAmount
        }

        return ColorPipelineCompiled(
            grade = grade,
            masterLut = masterLut,
            redLut = redLut,
            greenLut = greenLut,
            blueLut = blueLut,
            hueVsHueLut = hvh,
            hueVsSatLut = hvs,
            hueVsLumLut = hvl,
            lumVsSatLut = lvs,
            lumVsHueLut = lvh,
            hasActiveCurves = hasRgbCurves,
            hasActiveHslCurves = hasHslCurves,
            primaryLut3D = primaryLut,
            nodeLuts = nodeLuts,
            effectiveBlur = blurSum.coerceIn(0f, 1f),
            effectiveSharpen = sharpenSum.coerceIn(0f, 1f)
        )
    }

    /**
     * Evaluates the COMPLETE Color Page grading pipeline on a single RGB pixel at UV coordinate (u, v) in [0, 1].
     */
    fun evaluatePixel(
        rIn: Float,
        gIn: Float,
        bIn: Float,
        u: Float,
        v: Float,
        compiled: ColorPipelineCompiled,
        outRgb: FloatArray,
        timeMs: Long = 0L
    ) {
        val g = compiled.grade
        if (g.bypassAll) {
            outRgb[0] = rIn.coerceIn(0f, 1f)
            outRgb[1] = gIn.coerceIn(0f, 1f)
            outRgb[2] = bIn.coerceIn(0f, 1f)
            return
        }

        var r = rIn.coerceIn(0f, 1f)
        var gr = gIn.coerceIn(0f, 1f)
        var b = bIn.coerceIn(0f, 1f)

        // 1. PRIMARY WHEELS (True Lift / Gamma / Gain / Offset) + PRIMARY BARS
        val prim = applyPrimaryCorrector(
            r, gr, b,
            lift = g.lift,
            gamma = g.gamma,
            gain = g.gain,
            offset = g.offset,
            exposure = g.exposure,
            contrast = g.contrast,
            pivot = g.pivot,
            saturation = g.saturation,
            temperature = g.temperature,
            tint = g.tint,
            highlights = g.highlights,
            shadows = g.shadows,
            whites = g.whites,
            blacks = g.blacks,
            balanceR = g.balanceR,
            balanceG = g.balanceG,
            balanceB = g.balanceB
        )
        r = prim[0]; gr = prim[1]; b = prim[2]

        // 2. LOG WHEELS (Shadow / Midtone / Highlight with custom range separation)
        val log = applyLogWheels(r, gr, b, g)
        r = log[0]; gr = log[1]; b = log[2]

        // 3. HDR 6 ZONES (Black / Dark / Shadow / Light / Highlight / Specular)
        val hdr = applyHdrZones(r, gr, b, g)
        r = hdr[0]; gr = hdr[1]; b = hdr[2]

        // 4. CURVES (Master RGB, R, G, B + Hue vs Hue/Sat/Lum + Lum vs Sat/Hue)
        if (compiled.hasActiveCurves) {
            r = CurveInterpolator.sampleLut(compiled.redLut, CurveInterpolator.sampleLut(compiled.masterLut, r))
            gr = CurveInterpolator.sampleLut(compiled.greenLut, CurveInterpolator.sampleLut(compiled.masterLut, gr))
            b = CurveInterpolator.sampleLut(compiled.blueLut, CurveInterpolator.sampleLut(compiled.masterLut, b))
        }
        if (compiled.hasActiveHslCurves) {
            val hslOut = applyHslCurves(r, gr, b, compiled)
            r = hslOut[0]; gr = hslOut[1]; b = hslOut[2]
        }

        // 5. SPLIT TONING
        if (g.splitHighlightSat > 0.005f || g.splitShadowSat > 0.005f) {
            val st = applySplitToning(r, gr, b, g)
            r = st[0]; gr = st[1]; b = st[2]
        }

        // 6. POWER WINDOW (Spatial mask with Circle, Rectangle, Polygon, Linear Grad, Custom Mask + Feather + Invert)
        val activePw = resolvePowerWindow(g, timeMs)
        val pwType = runCatching { PowerWindowType.valueOf(activePw.type) }.getOrDefault(PowerWindowType.NONE)
        if (pwType != PowerWindowType.NONE) {
            val pwMask = evaluatePowerWindowMask(u, v, activePw, pwType)
            if (pwMask > 0.001f) {
                val winExp = 2f.pow(activePw.exposure * 0.85f)
                var wr = (r * winExp).coerceIn(0f, 1f)
                var wg = (gr * winExp).coerceIn(0f, 1f)
                var wb = (b * winExp).coerceIn(0f, 1f)
                wr = ((wr - 0.5f) * activePw.contrast + 0.5f + activePw.temperature * 0.14f).coerceIn(0f, 1f)
                wg = ((wg - 0.5f) * activePw.contrast + 0.5f).coerceIn(0f, 1f)
                wb = ((wb - 0.5f) * activePw.contrast + 0.5f - activePw.temperature * 0.14f).coerceIn(0f, 1f)
                val wl = luma(wr, wg, wb)
                wr = (wl + (wr - wl) * activePw.saturation).coerceIn(0f, 1f)
                wg = (wl + (wg - wl) * activePw.saturation).coerceIn(0f, 1f)
                wb = (wl + (wb - wl) * activePw.saturation).coerceIn(0f, 1f)
                r = lerp(r, wr, pwMask)
                gr = lerp(gr, wg, pwMask)
                b = lerp(b, wb, pwMask)
            }
        }

        // 7. SECONDARY HSL QUALIFIER (Selection matte + Matte Preview + Secondary Grade)
        val q = resolveQualifier(g)
        if (q.enabled) {
            val matte = evaluateQualifierMatte(r, gr, b, q)
            if (q.showMattePreview) {
                outRgb[0] = matte
                outRgb[1] = matte
                outRgb[2] = matte
                return
            }
            if (matte > 0.001f) {
                val sec = applySecondaryQualifierGrade(r, gr, b, q)
                r = lerp(r, sec[0], matte)
                gr = lerp(gr, sec[1], matte)
                b = lerp(b, sec[2], matte)
            }
        }

        // 8. COLOR NODE DAG (Serial, Parallel, Layer Mixer, Corrector, Curves, HDR, Balance, Masks, Effects, LUT, CST, Alpha Output)
        if (g.colorNodes.isNotEmpty()) {
            val nodeOut = evaluateColorNodeDag(r, gr, b, u, v, compiled)
            r = nodeOut[0]; gr = nodeOut[1]; b = nodeOut[2]
        }

        // 9. 3D .CUBE LUT (Trilinear sampling) & FILM EMULATION & COLOR SPACE
        compiled.primaryLut3D?.let { lut3d ->
            val intensity = g.lutIntensity.coerceIn(0f, 1f)
            if (intensity > 0.001f) {
                val lutOut = FloatArray(3)
                lut3d.sample(r, gr, b, lutOut)
                r = lerp(r, lutOut[0], intensity)
                gr = lerp(gr, lutOut[1], intensity)
                b = lerp(b, lutOut[2], intensity)
            }
        }

        if (g.filmEmulation != "None" && g.filmEmulation.isNotBlank()) {
            val fm = applyFilmEmulation(r, gr, b, g.filmEmulation)
            r = fm[0]; gr = fm[1]; b = fm[2]
        }
        if (g.colorSpace != "Rec.709" && g.colorSpace.isNotBlank()) {
            val cs = applyColorSpaceTransform(r, gr, b, "Rec.709", g.colorSpace)
            r = cs[0]; gr = cs[1]; b = cs[2]
        }

        // 10. DELTA KEYER / CHROMA KEY (exact parity with GPU shader)
        if (g.deltaKeyer.enabled) {
            val dkOut = FloatArray(4)
            DeltaKeyerEngine.evaluatePixel(r, gr, b, g.deltaKeyer, dkOut)
            r = dkOut[0]
            gr = dkOut[1]
            b = dkOut[2]
        }

        // 11. MAGIC MASK / SUBJECT SEGMENTATION MATTE (exact parity with GPU shader)
        if (g.magicMask.enabled) {
            val matte = MagicMaskMatteStore.getMatte()
            if (matte != null) {
                val offset = resolveMagicMaskTrackedOffset(g, timeMs)
                var m = matte.sampleBilinear((u - offset.first).coerceIn(0f, 1f), (v - offset.second).coerceIn(0f, 1f))
                if (g.magicMask.invert) m = 1f - m
                m = m.coerceIn(0f, 1f)
                if (g.magicMask.isolateSubject) {
                    val bgScale = (1f - g.magicMask.backgroundDim).coerceIn(0f, 1f)
                    r = lerp(r * bgScale, r, m)
                    gr = lerp(gr * bgScale, gr, m)
                    b = lerp(b * bgScale, b, m)
                }
            }
        }

        outRgb[0] = r.coerceIn(0f, 1f)
        outRgb[1] = gr.coerceIn(0f, 1f)
        outRgb[2] = b.coerceIn(0f, 1f)
    }

    /** Maps output UV (u, v) through a clip's crop rectangle [cropLeft, cropTop, cropRight, cropBottom]. */
    fun evaluateCroppedUv(
        u: Float,
        v: Float,
        cropLeft: Float,
        cropTop: Float,
        cropRight: Float,
        cropBottom: Float
    ): Pair<Float, Float> {
        val l = cropLeft.coerceIn(0f, 0.9f)
        val t = cropTop.coerceIn(0f, 0.9f)
        val r = cropRight.coerceIn(l + 0.05f, 1f)
        val b = cropBottom.coerceIn(t + 0.05f, 1f)
        return (l + (r - l) * u.coerceIn(0f, 1f)) to (t + (b - t) * v.coerceIn(0f, 1f))
    }

    /**
     * Grades an entire Android Bitmap using the unified ColorProcessingEngine,
     * including optional 2D spatial Qualifier Matte Blur/Denoise and Node Blur/Sharpen passes.
     */
    fun gradeBitmap(
        source: Bitmap,
        grade: ColorGradeState,
        timeMs: Long = 0L,
        maxDimension: Int = 720
    ): Bitmap {
        val scale = min(1f, maxDimension.toFloat() / max(source.width, source.height).coerceAtLeast(1))
        val working = if (scale < 0.99f) {
            Bitmap.createScaledBitmap(
                source,
                (source.width * scale).toInt().coerceAtLeast(1),
                (source.height * scale).toInt().coerceAtLeast(1),
                true
            )
        } else {
            source.copy(Bitmap.Config.ARGB_8888, true)
        }

        val w = working.width
        val h = working.height
        val pixels = IntArray(w * h)
        working.getPixels(pixels, 0, w, 0, 0, w, h)
        if (grade.bypassAll) return working

        val compiled = compile(grade)
        val out = FloatArray(3)
        val q = resolveQualifier(grade)

        // Optional spatial Qualifier Matte Blur/Denoise when qualifier is active with blur/denoise > 0
        val blurredMatte: FloatArray? = if (q.enabled && (q.blur > 0.02f || q.denoise > 0.02f)) {
            val rawMatte = FloatArray(w * h)
            for (y in 0 until h) {
                for (x in 0 until w) {
                    val p = pixels[y * w + x]
                    val rf = ((p shr 16) and 0xFF) / 255f
                    val gf = ((p shr 8) and 0xFF) / 255f
                    val bf = (p and 0xFF) / 255f
                    rawMatte[y * w + x] = evaluateQualifierMatte(rf, gf, bf, q)
                }
            }
            val radius = ((q.blur * 3f + q.denoise * 2f).toInt()).coerceIn(1, 4)
            boxBlurFloatPlane(rawMatte, w, h, radius)
        } else null

        val invW = 1f / max(1, w - 1)
        val invH = 1f / max(1, h - 1)
        for (y in 0 until h) {
            val v = y * invH
            val rowOff = y * w
            for (x in 0 until w) {
                val idx = rowOff + x
                val p = pixels[idx]
                val a = (p ushr 24) and 0xFF
                val rf = ((p shr 16) and 0xFF) / 255f
                val gf = ((p shr 8) and 0xFF) / 255f
                val bf = (p and 0xFF) / 255f
                if (blurredMatte != null && q.showMattePreview) {
                    val mv = (blurredMatte[idx].coerceIn(0f, 1f) * 255f + 0.5f).toInt()
                    pixels[idx] = (a shl 24) or (mv shl 16) or (mv shl 8) or mv
                } else {
                    evaluatePixel(rf, gf, bf, x * invW, v, compiled, out, timeMs)
                    val nr = (out[0] * 255f + 0.5f).toInt().coerceIn(0, 255)
                    val ng = (out[1] * 255f + 0.5f).toInt().coerceIn(0, 255)
                    val nb = (out[2] * 255f + 0.5f).toInt().coerceIn(0, 255)
                    pixels[idx] = (a shl 24) or (nr shl 16) or (ng shl 8) or nb
                }
            }
        }

        // Spatial Node Blur / Sharpen pass
        if (compiled.effectiveBlur > 0.02f) {
            applySpatialBlur(pixels, w, h, (compiled.effectiveBlur * 2.5f).toInt().coerceIn(1, 3))
        }
        if (compiled.effectiveSharpen > 0.02f) {
            applySpatialSharpen(pixels, w, h, compiled.effectiveSharpen * 1.1f)
        }

        val result = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        result.setPixels(pixels, 0, w, 0, 0, w, h)
        if (working !== source) working.recycle()
        return result
    }

    /**
     * Eyedropper sampler: reads the actual RGB & HSL color at normalized UV coordinates (u, v) in [0, 1].
     */
    fun samplePixelHsl(bitmap: Bitmap, u: Float, v: Float): SampledPixelColor {
        val x = (u.coerceIn(0f, 1f) * (bitmap.width - 1)).toInt().coerceIn(0, bitmap.width - 1)
        val y = (v.coerceIn(0f, 1f) * (bitmap.height - 1)).toInt().coerceIn(0, bitmap.height - 1)
        // 3x3 average around tap point for stable noise-free eyedropper sampling
        var rSum = 0f; var gSum = 0f; var bSum = 0f; var count = 0
        for (dy in -1..1) {
            for (dx in -1..1) {
                val sx = (x + dx).coerceIn(0, bitmap.width - 1)
                val sy = (y + dy).coerceIn(0, bitmap.height - 1)
                val p = bitmap.getPixel(sx, sy)
                rSum += ((p shr 16) and 0xFF) / 255f
                gSum += ((p shr 8) and 0xFF) / 255f
                bSum += (p and 0xFF) / 255f
                count++
            }
        }
        val r = rSum / count
        val g = gSum / count
        val b = bSum / count
        val hsl = rgbToHsl(r, g, b)
        return SampledPixelColor(r, g, b, hsl[0], hsl[1], hsl[2])
    }

    /**
     * Computes real RGB Parade, Waveform, Luma, Histogram, and Vectorscope directly from
     * pixels graded through the full non-linear ColorProcessingEngine!
     */
    fun computeAccurateScopes(
        sourceBitmap: Bitmap?,
        grade: ColorGradeState,
        fusion: EvaluatedFusionResult,
        activeEffects: List<AppliedEffectInstance>,
        timeMs: Long = 0L
    ): ScopeData {
        val columns = 48
        val histBins = 32
        val redParade = FloatArray(columns)
        val greenParade = FloatArray(columns)
        val blueParade = FloatArray(columns)
        val lumaWave = FloatArray(columns)
        val redHist = FloatArray(histBins)
        val greenHist = FloatArray(histBins)
        val blueHist = FloatArray(histBins)
        val vectorPts = ArrayList<Pair<Float, Float>>(256)

        val compiled = compile(grade)
        val out = FloatArray(3)
        val w = 48
        val h = 28

        if (sourceBitmap != null && !sourceBitmap.isRecycled) {
            val scaled = Bitmap.createScaledBitmap(sourceBitmap, w, h, true)
            val px = IntArray(w * h)
            scaled.getPixels(px, 0, w, 0, 0, w, h)
            if (scaled !== sourceBitmap) scaled.recycle()

            for (col in 0 until columns) {
                var rAcc = 0f; var gAcc = 0f; var bAcc = 0f; var lAcc = 0f
                val u = col / (columns - 1f)
                for (row in 0 until h) {
                    val p = px[row * w + col]
                    val r0 = ((p shr 16) and 0xFF) / 255f
                    val g0 = ((p shr 8) and 0xFF) / 255f
                    val b0 = (p and 0xFF) / 255f
                    evaluatePixel(r0, g0, b0, u, row / (h - 1f), compiled, out, timeMs)
                    val expShift = fusion.colorExposureBoost * 0.25f
                    val r = (out[0] + expShift).coerceIn(0f, 1f)
                    val g = (out[1] + expShift).coerceIn(0f, 1f)
                    val b = (out[2] + expShift).coerceIn(0f, 1f)
                    val l = luma(r, g, b)
                    rAcc += r; gAcc += g; bAcc += b; lAcc += l
                    redHist[(r * (histBins - 1)).toInt().coerceIn(0, histBins - 1)] += 1f
                    greenHist[(g * (histBins - 1)).toInt().coerceIn(0, histBins - 1)] += 1f
                    blueHist[(b * (histBins - 1)).toInt().coerceIn(0, histBins - 1)] += 1f
                    if (col % 2 == 0 && row % 2 == 0) {
                        val cb = (-0.168736f * r - 0.331264f * g + 0.5f * b).coerceIn(-0.5f, 0.5f)
                        val cr = (0.5f * r - 0.418688f * g - 0.081312f * b).coerceIn(-0.5f, 0.5f)
                        vectorPts.add(cb to cr)
                    }
                }
                redParade[col] = (rAcc / h).coerceIn(0f, 1f)
                greenParade[col] = (gAcc / h).coerceIn(0f, 1f)
                blueParade[col] = (bAcc / h).coerceIn(0f, 1f)
                lumaWave[col] = (lAcc / h).coerceIn(0f, 1f)
            }
        } else {
            // Color-bar reference ramp graded through the REAL pipeline so scopes respond live even before media import
            for (col in 0 until columns) {
                val u = col / (columns - 1f)
                val baseR = (0.12f + 0.78f * u).coerceIn(0f, 1f)
                val baseG = (0.18f + 0.64f * sin(u * PI).toFloat()).coerceIn(0f, 1f)
                val baseB = (0.85f - 0.70f * u).coerceIn(0f, 1f)
                evaluatePixel(baseR, baseG, baseB, u, 0.5f, compiled, out, timeMs)
                val r = out[0]; val g = out[1]; val b = out[2]
                val l = luma(r, g, b)
                redParade[col] = r
                greenParade[col] = g
                blueParade[col] = b
                lumaWave[col] = l
                redHist[(r * (histBins - 1)).toInt().coerceIn(0, histBins - 1)] += 1f
                greenHist[(g * (histBins - 1)).toInt().coerceIn(0, histBins - 1)] += 1f
                blueHist[(b * (histBins - 1)).toInt().coerceIn(0, histBins - 1)] += 1f
                val cb = (-0.168736f * r - 0.331264f * g + 0.5f * b).coerceIn(-0.5f, 0.5f)
                val cr = (0.5f * r - 0.418688f * g - 0.081312f * b).coerceIn(-0.5f, 0.5f)
                vectorPts.add(cb to cr)
            }
        }

        val maxH = maxOf(
            redHist.maxOrNull() ?: 1f,
            greenHist.maxOrNull() ?: 1f,
            blueHist.maxOrNull() ?: 1f,
            1f
        )
        return ScopeData(
            redParade = redParade.toList(),
            greenParade = greenParade.toList(),
            blueParade = blueParade.toList(),
            lumaWaveform = lumaWave.toList(),
            redHist = redHist.map { (it / maxH).coerceIn(0f, 1f) },
            greenHist = greenHist.map { (it / maxH).coerceIn(0f, 1f) },
            blueHist = blueHist.map { (it / maxH).coerceIn(0f, 1f) },
            vectorPoints = vectorPts
        )
    }

    // =========================================================================
    // INTERNAL MATH KERNELS (Mirrored identically in RKeidtColorGlEffect GLSL)
    // =========================================================================

    private fun applyPrimaryCorrector(
        r0: Float, g0: Float, b0: Float,
        lift: ColorWheelValue,
        gamma: ColorWheelValue,
        gain: ColorWheelValue,
        offset: ColorWheelValue,
        exposure: Float,
        contrast: Float,
        pivot: Float,
        saturation: Float,
        temperature: Float,
        tint: Float,
        highlights: Float = 0f,
        shadows: Float = 0f,
        whites: Float = 0f,
        blacks: Float = 0f,
        balanceR: Float = 0f,
        balanceG: Float = 0f,
        balanceB: Float = 0f
    ): FloatArray {
        val expMul = 2f.pow(exposure.coerceIn(-3f, 3f))
        // Gain (highlights multiplier)
        val gainR = (1f + gain.r * 0.85f + gain.master * 0.7f + balanceR * 0.4f).coerceIn(0.1f, 3.5f)
        val gainG = (1f + gain.g * 0.85f + gain.master * 0.7f + balanceG * 0.4f).coerceIn(0.1f, 3.5f)
        val gainB = (1f + gain.b * 0.85f + gain.master * 0.7f + balanceB * 0.4f).coerceIn(0.1f, 3.5f)

        // Lift (shadow floor pivot around 1.0)
        val liftR = (lift.r * 0.45f + lift.master * 0.35f).coerceIn(-0.6f, 0.6f)
        val liftG = (lift.g * 0.45f + lift.master * 0.35f).coerceIn(-0.6f, 0.6f)
        val liftB = (lift.b * 0.45f + lift.master * 0.35f).coerceIn(-0.6f, 0.6f)

        // Offset (global linear shift + temp/tint)
        val offR = offset.r * 0.35f + offset.master * 0.35f + temperature * 0.14f + tint * 0.05f
        val offG = offset.g * 0.35f + offset.master * 0.35f - tint * 0.10f
        val offB = offset.b * 0.35f + offset.master * 0.35f - temperature * 0.14f + tint * 0.05f

        var r = ((r0 * expMul) * gainR + liftR * (1f - r0) + offR).coerceIn(0f, 1f)
        var g = ((g0 * expMul) * gainG + liftG * (1f - g0) + offG).coerceIn(0f, 1f)
        var b = ((b0 * expMul) * gainB + liftB * (1f - b0) + offB).coerceIn(0f, 1f)

        // Gamma (true midtone power-law curve)
        val gamR = 2f.pow(-(gamma.r * 0.85f + gamma.master * 0.85f).coerceIn(-2f, 2f))
        val gamG = 2f.pow(-(gamma.g * 0.85f + gamma.master * 0.85f).coerceIn(-2f, 2f))
        val gamB = 2f.pow(-(gamma.b * 0.85f + gamma.master * 0.85f).coerceIn(-2f, 2f))
        if (abs(gamR - 1f) > 0.002f) r = r.coerceAtLeast(1e-5f).pow(gamR)
        if (abs(gamG - 1f) > 0.002f) g = g.coerceAtLeast(1e-5f).pow(gamG)
        if (abs(gamB - 1f) > 0.002f) b = b.coerceAtLeast(1e-5f).pow(gamB)

        // Tonal bars: Shadows, Highlights, Blacks, Whites
        if (abs(shadows) > 0.002f || abs(highlights) > 0.002f || abs(blacks) > 0.002f || abs(whites) > 0.002f) {
            val l = luma(r, g, b)
            val shW = (1f - smoothstep(0.05f, 0.55f, l))
            val hiW = smoothstep(0.45f, 0.95f, l)
            val blW = (1f - smoothstep(0.0f, 0.25f, l))
            val whW = smoothstep(0.75f, 1.0f, l)
            val delta = shadows * 0.28f * shW + highlights * 0.28f * hiW + blacks * 0.22f * blW + whites * 0.22f * whW
            r = (r + delta).coerceIn(0f, 1f)
            g = (g + delta).coerceIn(0f, 1f)
            b = (b + delta).coerceIn(0f, 1f)
        }

        // Contrast around Pivot
        if (abs(contrast - 1f) > 0.002f) {
            val pv = pivot.coerceIn(0.05f, 0.95f)
            r = ((r - pv) * contrast + pv).coerceIn(0f, 1f)
            g = ((g - pv) * contrast + pv).coerceIn(0f, 1f)
            b = ((b - pv) * contrast + pv).coerceIn(0f, 1f)
        }

        // Saturation (Rec.709 luminance preserving)
        if (abs(saturation - 1f) > 0.002f) {
            val l = luma(r, g, b)
            r = (l + (r - l) * saturation).coerceIn(0f, 1f)
            g = (l + (g - l) * saturation).coerceIn(0f, 1f)
            b = (l + (b - l) * saturation).coerceIn(0f, 1f)
        }

        return floatArrayOf(r, g, b)
    }

    private fun applyLogWheels(r0: Float, g0: Float, b0: Float, g: ColorGradeState): FloatArray {
        val ls = g.logState
        // Merge legacy logShadow/Midtone/Highlight with logState so old projects work seamlessly
        val sh = mergeWheel(g.logShadow, ls.shadow)
        val mid = mergeWheel(g.logMidtone, ls.midtone)
        val hi = mergeWheel(g.logHighlight, ls.highlight)
        val active = isWheelActive(sh) || isWheelActive(mid) || isWheelActive(hi) ||
            abs(ls.exposure) > 0.002f || abs(ls.saturation - 1f) > 0.002f
        if (!active) return floatArrayOf(r0, g0, b0)

        var r = r0; var gr = g0; var b = b0
        if (abs(ls.exposure) > 0.002f) {
            val m = 2f.pow(ls.exposure * 0.8f)
            r = (r * m).coerceIn(0f, 1f); gr = (gr * m).coerceIn(0f, 1f); b = (b * m).coerceIn(0f, 1f)
        }

        val l = luma(r, gr, b)
        val lowCut = ls.shadowRange.coerceIn(0.10f, 0.48f)
        val highCut = ls.highlightRange.coerceIn(0.52f, 0.92f)
        val wShadow = 1f - smoothstep(0f, lowCut, l)
        val wHigh = smoothstep(highCut, 1f, l)
        val wMid = (1f - wShadow - wHigh).coerceIn(0f, 1f)

        val dR = (sh.r + sh.master) * 0.38f * wShadow + (mid.r + mid.master) * 0.38f * wMid + (hi.r + hi.master) * 0.38f * wHigh
        val dG = (sh.g + sh.master) * 0.38f * wShadow + (mid.g + mid.master) * 0.38f * wMid + (hi.g + hi.master) * 0.38f * wHigh
        val dB = (sh.b + sh.master) * 0.38f * wShadow + (mid.b + mid.master) * 0.38f * wMid + (hi.b + hi.master) * 0.38f * wHigh

        r = (r + dR).coerceIn(0f, 1f)
        gr = (gr + dG).coerceIn(0f, 1f)
        b = (b + dB).coerceIn(0f, 1f)

        if (abs(ls.saturation - 1f) > 0.002f) {
            val nl = luma(r, gr, b)
            r = (nl + (r - nl) * ls.saturation).coerceIn(0f, 1f)
            gr = (nl + (gr - nl) * ls.saturation).coerceIn(0f, 1f)
            b = (nl + (b - nl) * ls.saturation).coerceIn(0f, 1f)
        }
        return floatArrayOf(r, gr, b)
    }

    private fun applyHdrZones(r0: Float, g0: Float, b0: Float, g: ColorGradeState): FloatArray {
        val h = g.hdrState
        val zones = arrayOf(
            h.black,
            h.dark.copy(exposure = h.dark.exposure + g.hdrDark),
            h.shadow,
            h.light.copy(exposure = h.light.exposure + g.hdrLight),
            h.highlight,
            h.specular.copy(exposure = h.specular.exposure + g.hdrSpecular)
        )
        var r = r0; var gr = g0; var b = b0
        val baseLuma = luma(r, gr, b)
        for (z in zones) {
            if (!isHdrZoneActive(z)) continue
            val w = hdrZoneWeight(baseLuma, z.rangeMin, z.rangeMax)
            if (w <= 0.001f) continue
            val expBoost = 2f.pow(z.exposure * 0.75f * w)
            var zr = (r * expBoost + (z.r * 0.35f + z.temperature * 0.14f) * w).coerceIn(0f, 1f)
            var zg = (gr * expBoost + (z.g * 0.35f) * w).coerceIn(0f, 1f)
            var zb = (b * expBoost + (z.b * 0.35f - z.temperature * 0.14f) * w).coerceIn(0f, 1f)
            if (abs(z.saturation - 1f) > 0.002f) {
                val zl = luma(zr, zg, zb)
                val sat = lerp(1f, z.saturation, w)
                zr = (zl + (zr - zl) * sat).coerceIn(0f, 1f)
                zg = (zl + (zg - zl) * sat).coerceIn(0f, 1f)
                zb = (zl + (zb - zl) * sat).coerceIn(0f, 1f)
            }
            r = zr; gr = zg; b = zb
        }
        return floatArrayOf(r, gr, b)
    }

    private fun applyHslCurves(r0: Float, g0: Float, b0: Float, c: ColorPipelineCompiled): FloatArray {
        val hsl = rgbToHsl(r0, g0, b0)
        val hNorm = (hsl[0] / 360f).coerceIn(0f, 1f)
        val lNorm = hsl[2].coerceIn(0f, 1f)

        val dHueFromHue = (CurveInterpolator.sampleLut(c.hueVsHueLut, hNorm) - 0.5f) * 180f + c.grade.hueShift
        val dSatFromHue = (CurveInterpolator.sampleLut(c.hueVsSatLut, hNorm) - 0.5f) * 2.0f + c.grade.hueSatBoost
        val dLumFromHue = (CurveInterpolator.sampleLut(c.hueVsLumLut, hNorm) - 0.5f) * 0.8f + c.grade.hueLumBoost * 0.35f
        val dSatFromLum = (CurveInterpolator.sampleLut(c.lumVsSatLut, lNorm) - 0.5f) * 2.0f + c.grade.lumVsSat * (lNorm - 0.5f)
        val dHueFromLum = (CurveInterpolator.sampleLut(c.lumVsHueLut, lNorm) - 0.5f) * 180f

        var h = (hsl[0] + dHueFromHue + dHueFromLum) % 360f
        if (h < 0f) h += 360f
        var s = (hsl[1] * (1f + dSatFromHue + dSatFromLum) + c.grade.satVsSat * hsl[1] * 0.35f).coerceIn(0f, 1f)
        var l = (hsl[2] + dLumFromHue).coerceIn(0f, 1f)
        return hslToRgb(h, s, l)
    }

    private fun applySplitToning(r: Float, g: Float, b: Float, grade: ColorGradeState): FloatArray {
        val l = luma(r, g, b)
        val pivot = (0.5f + grade.splitBalance * 0.35f).coerceIn(0.15f, 0.85f)
        val hiW = smoothstep(pivot, 1f, l) * grade.splitHighlightSat.coerceIn(0f, 1f) * 0.32f
        val shW = (1f - smoothstep(0f, pivot, l)) * grade.splitShadowSat.coerceIn(0f, 1f) * 0.32f
        val hiRgb = hslToRgb(grade.splitHighlightHue, 1f, 0.5f)
        val shRgb = hslToRgb(grade.splitShadowHue, 1f, 0.5f)
        return floatArrayOf(
            (r + (hiRgb[0] - 0.5f) * hiW + (shRgb[0] - 0.5f) * shW).coerceIn(0f, 1f),
            (g + (hiRgb[1] - 0.5f) * hiW + (shRgb[1] - 0.5f) * shW).coerceIn(0f, 1f),
            (b + (hiRgb[2] - 0.5f) * hiW + (shRgb[2] - 0.5f) * shW).coerceIn(0f, 1f)
        )
    }

    fun resolvePowerWindow(g: ColorGradeState, timeMs: Long): PowerWindowState {
        val base = if (g.powerWindow.type != PowerWindowType.NONE.name) {
            g.powerWindow
        } else if (g.powerWindowType != PowerWindowType.NONE.name) {
            PowerWindowState(
                type = g.powerWindowType,
                centerX = g.powerWindowCenterX,
                centerY = g.powerWindowCenterY,
                width = g.powerWindowRadius * 2f,
                height = g.powerWindowRadius * 2f,
                feather = g.powerWindowFeather,
                invert = g.powerWindowInvert,
                exposure = g.powerWindowExposure,
                trackingEnabled = g.powerWindowTracking
            )
        } else g.powerWindow

        if (base.keyframes.size >= 2) {
            val kfs = base.keyframes.sortedBy { it.timeMs }
            val t = timeMs
            val interp: PowerWindowKeyframe = when {
                t <= kfs.first().timeMs -> kfs.first()
                t >= kfs.last().timeMs -> kfs.last()
                else -> {
                    var idx = 0
                    while (idx < kfs.size - 2 && t > kfs[idx + 1].timeMs) idx++
                    val a = kfs[idx]; val b = kfs[idx + 1]
                    val f = ((t - a.timeMs).toFloat() / (b.timeMs - a.timeMs).coerceAtLeast(1L)).coerceIn(0f, 1f)
                    PowerWindowKeyframe(
                        timeMs = t,
                        centerX = lerp(a.centerX, b.centerX, f),
                        centerY = lerp(a.centerY, b.centerY, f),
                        width = lerp(a.width, b.width, f),
                        height = lerp(a.height, b.height, f),
                        rotationDeg = lerp(a.rotationDeg, b.rotationDeg, f)
                    )
                }
            }
            return base.copy(
                centerX = interp.centerX,
                centerY = interp.centerY,
                width = interp.width,
                height = interp.height,
                rotationDeg = interp.rotationDeg
            )
        }
        return base
    }

    fun evaluatePowerWindowMask(u: Float, v: Float, pw: PowerWindowState, type: PowerWindowType): Float {
        val rad = Math.toRadians(-pw.rotationDeg.toDouble())
        val cosA = cos(rad).toFloat()
        val sinA = sin(rad).toFloat()
        val dx = u - pw.centerX
        val dy = v - pw.centerY
        val rx = dx * cosA - dy * sinA
        val ry = dx * sinA + dy * cosA
        val hw = (pw.width * 0.5f).coerceAtLeast(0.03f)
        val hh = (pw.height * 0.5f).coerceAtLeast(0.03f)
        val feather = pw.feather.coerceIn(0.005f, 0.85f)

        val insideMask = when (type) {
            PowerWindowType.NONE -> 0f
            PowerWindowType.CIRCLE -> {
                val dist = hypot(rx / hw, ry / hh)
                1f - smoothstep(1f - feather, 1f + feather * 0.5f, dist)
            }
            PowerWindowType.RECTANGLE -> {
                val ex = abs(rx) / hw
                val ey = abs(ry) / hh
                val d = max(ex, ey)
                1f - smoothstep(1f - feather, 1f + feather * 0.5f, d)
            }
            PowerWindowType.LINEAR -> {
                // Soft directional half-plane gradient rotated by rotationDeg
                val signed = ry / (feather * 0.6f + 0.04f)
                smoothstep(-1f, 1f, -signed)
            }
            PowerWindowType.POLYGON, PowerWindowType.CUSTOM_MASK -> {
                val pts = if (pw.polygonPoints.size >= 3) pw.polygonPoints else listOf(
                    PowerWindowPoint(0.5f, 0.25f), PowerWindowPoint(0.75f, 0.75f), PowerWindowPoint(0.25f, 0.75f)
                )
                // Transform UV relative to polygon centroid (0.5, 0.5) using center/size/rotation
                val px = 0.5f + rx / (pw.width.coerceAtLeast(0.08f) * 1.4f)
                val py = 0.5f + ry / (pw.height.coerceAtLeast(0.08f) * 1.4f)
                val inside = pointInPolygon(px, py, pts)
                val edgeDist = distanceToPolygonEdges(px, py, pts)
                val fDist = (feather * 0.22f).coerceAtLeast(0.005f)
                if (inside) smoothstep(0f, fDist, edgeDist).coerceIn(0.35f, 1f)
                else (1f - smoothstep(0f, fDist, edgeDist)) * 0.35f
            }
        }
        return if (pw.invert) (1f - insideMask).coerceIn(0f, 1f) else insideMask.coerceIn(0f, 1f)
    }

    fun resolveQualifier(g: ColorGradeState): HslQualifierState {
        return if (g.qualifier.enabled) {
            g.qualifier
        } else if (g.qualifierEnabled) {
            g.qualifier.copy(
                enabled = true,
                hueCenter = g.qualifierHueCenter,
                hueWidth = g.qualifierHueWidth,
                satMin = g.qualifierSatMin,
                lumMin = g.qualifierLumMin,
                satAdjust = g.qualifierSatAdjust
            )
        } else g.qualifier
    }

    fun evaluateQualifierMatte(r: Float, g: Float, b: Float, q: HslQualifierState): Float {
        val hsl = rgbToHsl(r, g, b)
        val h = hsl[0]; val s = hsl[1]; val l = hsl[2]
        val softBoost = q.edgeSoftness.coerceIn(0f, 1f) * 0.12f

        var matte = evaluateSingleHslRange(
            h, s, l,
            q.hueCenter, q.hueWidth, q.hueSoftness + softBoost * 60f,
            q.satMin, q.satMax, q.satSoftness + softBoost,
            q.lumMin, q.lumMax, q.lumSoftness + softBoost
        )

        for (extra in q.extraRanges) {
            val em = evaluateSingleHslRange(
                h, s, l,
                extra.hueCenter, extra.hueWidth, q.hueSoftness + 10f,
                extra.satMin, extra.satMax, q.satSoftness + 0.06f,
                extra.lumMin, extra.lumMax, q.lumSoftness + 0.06f
            )
            matte = if (extra.subtract) (matte * (1f - em)).coerceIn(0f, 1f) else max(matte, em)
        }

        // Clean Black / Clean White matte refinement
        val cb = q.cleanBlack.coerceIn(0f, 0.85f)
        val cw = (1f - q.cleanWhite.coerceIn(0f, 0.85f)).coerceAtLeast(cb + 0.02f)
        return ((matte - cb) / (cw - cb)).coerceIn(0f, 1f)
    }

    private fun evaluateSingleHslRange(
        h: Float, s: Float, l: Float,
        hueCenter: Float, hueWidth: Float, hueSoft: Float,
        satMin: Float, satMax: Float, satSoft: Float,
        lumMin: Float, lumMax: Float, lumSoft: Float
    ): Float {
        var hDist = abs(h - hueCenter) % 360f
        if (hDist > 180f) hDist = 360f - hDist
        val halfW = (hueWidth * 0.5f).coerceAtLeast(2f)
        val hM = 1f - smoothstep(halfW, halfW + hueSoft.coerceAtLeast(2f), hDist)
        val sSoft = satSoft.coerceAtLeast(0.01f)
        val sM = smoothstep(satMin - sSoft, satMin + sSoft, s) * (1f - smoothstep(satMax - sSoft, satMax + sSoft, s))
        val lSoft = lumSoft.coerceAtLeast(0.01f)
        val lM = smoothstep(lumMin - lSoft, lumMin + lSoft, l) * (1f - smoothstep(lumMax - lSoft, lumMax + lSoft, l))
        return (hM * sM * lM).coerceIn(0f, 1f)
    }

    private fun applySecondaryQualifierGrade(r0: Float, g0: Float, b0: Float, q: HslQualifierState): FloatArray {
        val hsl = rgbToHsl(r0, g0, b0)
        var h = (hsl[0] + q.hueShift) % 360f
        if (h < 0f) h += 360f
        val s = (hsl[1] * (1f + q.satAdjust)).coerceIn(0f, 1f)
        val l = (hsl[2] + q.lumAdjust * 0.45f).coerceIn(0f, 1f)
        val rgb = hslToRgb(h, s, l)
        return floatArrayOf(
            (rgb[0] * (1f + q.gainR * 0.6f) + q.tempAdjust * 0.14f + q.tintAdjust * 0.05f).coerceIn(0f, 1f),
            (rgb[1] * (1f + q.gainG * 0.6f) - q.tintAdjust * 0.10f).coerceIn(0f, 1f),
            (rgb[2] * (1f + q.gainB * 0.6f) - q.tempAdjust * 0.14f + q.tintAdjust * 0.05f).coerceIn(0f, 1f)
        )
    }

    /**
     * Evaluates the Color Correction Node DAG supporting Serial, Parallel, Layer Mixer,
     * Corrector, RGB Curves, HDR, Qualifier, LUT, Color Space Transform, Alpha Output, and Bypass.
     */
    private fun evaluateColorNodeDag(
        rIn: Float,
        gIn: Float,
        bIn: Float,
        u: Float,
        v: Float,
        compiled: ColorPipelineCompiled
    ): FloatArray {
        val nodes = compiled.grade.colorNodes
        var curR = rIn
        var curG = gIn
        var curB = bIn

        var i = 0
        while (i < nodes.size) {
            val node = nodes[i]
            if (!node.enabled) {
                i++
                continue
            }
            val type = runCatching { ColorNodeType.valueOf(node.nodeType) }.getOrDefault(
                if (node.parallel) ColorNodeType.PARALLEL else ColorNodeType.SERIAL
            )

            // Collect consecutive Parallel / Parallel Mixer nodes so they evaluate from the SAME branch input and blend equally
            if (type == ColorNodeType.PARALLEL || type == ColorNodeType.PARALLEL_MIXER || node.parallel) {
                val branchInR = curR; val branchInG = curG; val branchInB = curB
                var accR = 0f; var accG = 0f; var accB = 0f
                var count = 0
                while (i < nodes.size) {
                    val pn = nodes[i]
                    val pt = runCatching { ColorNodeType.valueOf(pn.nodeType) }.getOrDefault(ColorNodeType.SERIAL)
                    if (pt != ColorNodeType.PARALLEL && pt != ColorNodeType.PARALLEL_MIXER && !pn.parallel) break
                    if (pn.enabled) {
                        val out = evaluateSingleColorNode(branchInR, branchInG, branchInB, u, v, pn, pt, compiled)
                        accR += out[0]; accG += out[1]; accB += out[2]
                        count++
                    }
                    i++
                }
                if (count > 0) {
                    curR = (accR / count).coerceIn(0f, 1f)
                    curG = (accG / count).coerceIn(0f, 1f)
                    curB = (accB / count).coerceIn(0f, 1f)
                }
                continue
            }

            // Layer / Layer Mixer: evaluates node against original input and composites on top with mixAmount priority
            if (type == ColorNodeType.LAYER_MIXER || type == ColorNodeType.LAYER) {
                val top = evaluateSingleColorNode(rIn, gIn, bIn, u, v, node, type, compiled)
                val alpha = node.mixAmount.coerceIn(0f, 1f)
                curR = lerp(curR, top[0], alpha)
                curG = lerp(curG, top[1], alpha)
                curB = lerp(curB, top[2], alpha)
                i++
                continue
            }

            val next = evaluateSingleColorNode(curR, curG, curB, u, v, node, type, compiled)
            val mix = node.mixAmount.coerceIn(0f, 1f)
            curR = lerp(curR, next[0], mix)
            curG = lerp(curG, next[1], mix)
            curB = lerp(curB, next[2], mix)
            i++
        }
        return floatArrayOf(curR, curG, curB)
    }

    private fun evaluateSingleColorNode(
        r: Float,
        g: Float,
        b: Float,
        u: Float,
        v: Float,
        node: ColorCorrectionNode,
        type: ColorNodeType,
        compiled: ColorPipelineCompiled
    ): FloatArray {
        return when (type) {
            ColorNodeType.SERIAL, ColorNodeType.PARALLEL, ColorNodeType.PARALLEL_MIXER,
            ColorNodeType.LAYER_MIXER, ColorNodeType.LAYER, ColorNodeType.CORRECTOR -> {
                applyPrimaryCorrector(
                    r, g, b,
                    lift = node.lift,
                    gamma = node.gamma,
                    gain = node.gain,
                    offset = node.offset,
                    exposure = node.exposure,
                    contrast = node.contrast,
                    pivot = node.pivot,
                    saturation = node.saturation,
                    temperature = node.temperature,
                    tint = node.tint
                )
            }
            ColorNodeType.RGB_CURVES -> {
                val boost = node.curveMidBoost
                val nr = (r + boost * 0.35f * 4f * r * (1f - r)).coerceIn(0f, 1f)
                val ng = (g + boost * 0.35f * 4f * g * (1f - g)).coerceIn(0f, 1f)
                val nb = (b + boost * 0.35f * 4f * b * (1f - b)).coerceIn(0f, 1f)
                applyPrimaryCorrector(nr, ng, nb, node.lift, node.gamma, node.gain, node.offset, node.exposure, node.contrast, node.pivot, node.saturation, node.temperature, node.tint)
            }
            ColorNodeType.HDR -> {
                val l = luma(r, g, b)
                val hiW = smoothstep(0.55f, 1f, l)
                val exp = 2f.pow(node.hdrZoneBoost * 0.9f * hiW + node.exposure * 0.7f)
                floatArrayOf((r * exp).coerceIn(0f, 1f), (g * exp).coerceIn(0f, 1f), (b * exp).coerceIn(0f, 1f))
            }
            ColorNodeType.COLOR_BALANCE -> {
                val l = luma(r, g, b)
                val shW = 1f - smoothstep(0f, 0.45f, l)
                val hiW = smoothstep(0.55f, 1f, l)
                val midW = (1f - shW - hiW).coerceIn(0f, 1f)
                val nr = (r + node.balanceShadows * 0.18f * shW + node.balanceMidtones * 0.18f * midW + node.balanceHighlights * 0.18f * hiW).coerceIn(0f, 1f)
                val ng = (g + node.balanceMidtones * 0.14f * midW).coerceIn(0f, 1f)
                val nb = (b - node.balanceShadows * 0.16f * shW + node.balanceHighlights * 0.12f * hiW).coerceIn(0f, 1f)
                applyPrimaryCorrector(nr, ng, nb, node.lift, node.gamma, node.gain, node.offset, node.exposure, node.contrast, node.pivot, node.saturation, node.temperature, node.tint)
            }
            ColorNodeType.QUALIFIER -> {
                val q = resolveQualifier(compiled.grade)
                val m = evaluateQualifierMatte(r, g, b, q)
                val graded = applyPrimaryCorrector(r, g, b, node.lift, node.gamma, node.gain, node.offset, node.exposure, node.contrast, node.pivot, node.saturation, node.temperature, node.tint)
                floatArrayOf(lerp(r, graded[0], m), lerp(g, graded[1], m), lerp(b, graded[2], m))
            }
            ColorNodeType.RECTANGLE_MASK, ColorNodeType.CIRCLE_MASK,
            ColorNodeType.POLYGON_MASK, ColorNodeType.GRADIENT_MASK -> {
                val dx = u - node.maskCenterX
                val dy = v - node.maskCenterY
                val rad = node.maskRadius.coerceAtLeast(0.05f)
                val f = node.maskFeather.coerceIn(0.01f, 0.8f)
                var m = when (type) {
                    ColorNodeType.RECTANGLE_MASK -> 1f - smoothstep(1f - f, 1f + f * 0.5f, max(abs(dx), abs(dy)) / rad)
                    ColorNodeType.CIRCLE_MASK -> 1f - smoothstep(1f - f, 1f + f * 0.5f, hypot(dx, dy) / rad)
                    ColorNodeType.POLYGON_MASK -> 1f - smoothstep(1f - f, 1f + f * 0.5f, (abs(dx) + abs(dy)) / (rad * 1.25f))
                    else -> smoothstep(-rad, rad, -dy)
                }.coerceIn(0f, 1f)
                if (node.maskInvert) m = 1f - m
                val graded = applyPrimaryCorrector(r, g, b, node.lift, node.gamma, node.gain, node.offset, node.exposure, node.contrast, node.pivot, node.saturation, node.temperature, node.tint)
                floatArrayOf(lerp(r, graded[0], m), lerp(g, graded[1], m), lerp(b, graded[2], m))
            }
            ColorNodeType.LUT -> {
                val lut3d = compiled.nodeLuts[node.id]
                if (lut3d != null) {
                    val out = FloatArray(3)
                    lut3d.sample(r, g, b, out)
                    val k = node.lutIntensity.coerceIn(0f, 1f)
                    floatArrayOf(lerp(r, out[0], k), lerp(g, out[1], k), lerp(b, out[2], k))
                } else floatArrayOf(r, g, b)
            }
            ColorNodeType.COLOR_SPACE_TRANSFORM -> {
                applyColorSpaceTransform(r, g, b, node.sourceColorSpace, node.targetColorSpace)
            }
            ColorNodeType.ALPHA_OUTPUT -> {
                val a = node.alphaGain.coerceIn(0f, 2f)
                floatArrayOf((r * a).coerceIn(0f, 1f), (g * a).coerceIn(0f, 1f), (b * a).coerceIn(0f, 1f))
            }
            ColorNodeType.GLOW -> {
                val gAmt = node.glowAmount.coerceIn(0f, 1f)
                val br = (r - 0.55f).coerceAtLeast(0f) * gAmt * 1.15f
                val bg = (g - 0.55f).coerceAtLeast(0f) * gAmt * 1.15f
                val bb = (b - 0.55f).coerceAtLeast(0f) * gAmt * 1.15f
                floatArrayOf((r + br).coerceIn(0f, 1f), (g + bg).coerceIn(0f, 1f), (b + bb).coerceIn(0f, 1f))
            }
            ColorNodeType.NOISE_REDUCTION -> {
                // Soft chroma-noise attenuation in per-pixel path (spatial bilateral denoising runs in GPU shader)
                val nr = node.noiseReduction.coerceIn(0f, 1f)
                val l = luma(r, g, b)
                val chromaSoft = 1f - nr * 0.14f
                floatArrayOf(
                    (l + (r - l) * chromaSoft).coerceIn(0f, 1f),
                    (l + (g - l) * chromaSoft).coerceIn(0f, 1f),
                    (l + (b - l) * chromaSoft).coerceIn(0f, 1f)
                )
            }
            ColorNodeType.BLUR, ColorNodeType.SHARPEN,
            ColorNodeType.MAGIC_MASK, ColorNodeType.DELTA_KEYER,
            ColorNodeType.TRANSFORM, ColorNodeType.TRACKER -> {
                // Spatial/keying/mask/transform stages execute in dedicated pipeline passes; preserve tonal adjustments on the node
                applyPrimaryCorrector(r, g, b, node.lift, node.gamma, node.gain, node.offset, node.exposure, node.contrast, node.pivot, node.saturation, node.temperature, node.tint)
            }
        }
    }

    private fun applyFilmEmulation(r: Float, g: Float, b: Float, film: String): FloatArray {
        return when (film) {
            "Kodak 2383" -> floatArrayOf(
                sCurve(r, 0.16f) * 1.03f,
                sCurve(g, 0.14f),
                sCurve(b, 0.14f) * 0.93f
            )
            "Fuji 3513" -> floatArrayOf(
                sCurve(r, 0.15f) * 0.96f,
                sCurve(g, 0.16f) * 1.04f,
                sCurve(b, 0.15f) * 1.02f
            )
            "CineStill 800T" -> floatArrayOf(
                sCurve(r, 0.18f) * 1.02f,
                sCurve(g, 0.14f) * 0.98f,
                sCurve(b, 0.14f) * 1.08f
            )
            "B&W Tri-X" -> {
                val bw = sCurve((0.299f * r + 0.587f * g + 0.114f * b), 0.30f)
                floatArrayOf(bw, bw, bw)
            }
            else -> floatArrayOf(r, g, b)
        }.also { arr ->
            arr[0] = arr[0].coerceIn(0f, 1f)
            arr[1] = arr[1].coerceIn(0f, 1f)
            arr[2] = arr[2].coerceIn(0f, 1f)
        }
    }

    fun applyColorSpaceTransform(r: Float, g: Float, b: Float, src: String, dst: String): FloatArray {
        if (src == dst) return floatArrayOf(r, g, b)
        // Step 1: Linearize approximate source transfer
        var lr = when (src) {
            "Log-C" -> ((r - 0.0928f) / 0.247f).coerceAtLeast(0f).let { (10f.pow(it) - 1f) / 10f }.coerceIn(0f, 1.5f)
            "ACEScct" -> r.coerceAtLeast(1e-5f).pow(2.4f)
            else -> r.coerceAtLeast(1e-5f).pow(2.2f)
        }
        var lg = when (src) {
            "Log-C" -> ((g - 0.0928f) / 0.247f).coerceAtLeast(0f).let { (10f.pow(it) - 1f) / 10f }.coerceIn(0f, 1.5f)
            "ACEScct" -> g.coerceAtLeast(1e-5f).pow(2.4f)
            else -> g.coerceAtLeast(1e-5f).pow(2.2f)
        }
        var lb = when (src) {
            "Log-C" -> ((b - 0.0928f) / 0.247f).coerceAtLeast(0f).let { (10f.pow(it) - 1f) / 10f }.coerceIn(0f, 1.5f)
            "ACEScct" -> b.coerceAtLeast(1e-5f).pow(2.4f)
            else -> b.coerceAtLeast(1e-5f).pow(2.2f)
        }

        // Step 2: Apply target gamut/OETF character
        return when (dst) {
            "Display P3" -> {
                val or = (lr * 1.06f - lg * 0.05f).coerceIn(0f, 1f).pow(1f / 2.2f)
                val og = (lg * 1.03f - lr * 0.02f).coerceIn(0f, 1f).pow(1f / 2.2f)
                val ob = (lb * 1.05f - lg * 0.03f).coerceIn(0f, 1f).pow(1f / 2.2f)
                floatArrayOf(or, og, ob)
            }
            "Rec.2020" -> {
                val or = (lr * 1.12f - lg * 0.08f - lb * 0.02f).coerceIn(0f, 1f).pow(1f / 2.4f)
                val og = (lg * 1.06f - lr * 0.04f).coerceIn(0f, 1f).pow(1f / 2.4f)
                val ob = (lb * 1.09f - lg * 0.06f).coerceIn(0f, 1f).pow(1f / 2.4f)
                floatArrayOf(or, og, ob)
            }
            "Log-C" -> {
                fun toLogC(x: Float) = (0.0928f + 0.247f * kotlin.math.log10((x * 10f + 1f).coerceAtLeast(1f))).coerceIn(0f, 1f)
                floatArrayOf(toLogC(lr), toLogC(lg), toLogC(lb))
            }
            "ACEScct" -> {
                // Filmic ACES roll-off tone curve
                fun aces(x: Float) = ((x * (2.51f * x + 0.03f)) / (x * (2.43f * x + 0.59f) + 0.14f)).coerceIn(0f, 1f)
                floatArrayOf(aces(lr * 1.25f).pow(1f / 2.2f), aces(lg * 1.25f).pow(1f / 2.2f), aces(lb * 1.25f).pow(1f / 2.2f))
            }
            else -> floatArrayOf(
                lr.coerceIn(0f, 1f).pow(1f / 2.2f),
                lg.coerceIn(0f, 1f).pow(1f / 2.2f),
                lb.coerceIn(0f, 1f).pow(1f / 2.2f)
            )
        }
    }

    // ---- Color Space & Geometry Helpers ----

    fun rgbToHsl(r: Float, g: Float, b: Float): FloatArray {
        val mx = maxOf(r, g, b)
        val mn = minOf(r, g, b)
        val d = mx - mn
        val l = (mx + mn) * 0.5f
        var h = 0f
        var s = 0f
        if (d > 1e-5f) {
            s = d / (1f - abs(2f * l - 1f)).coerceAtLeast(1e-5f)
            h = when (mx) {
                r -> 60f * (((g - b) / d) % 6f)
                g -> 60f * (((b - r) / d) + 2f)
                else -> 60f * (((r - g) / d) + 4f)
            }
            if (h < 0f) h += 360f
        }
        return floatArrayOf(h, s.coerceIn(0f, 1f), l.coerceIn(0f, 1f))
    }

    fun hslToRgb(hDeg: Float, s: Float, l: Float): FloatArray {
        val h = ((hDeg % 360f) + 360f) % 360f
        val c = (1f - abs(2f * l - 1f)) * s
        val x = c * (1f - abs((h / 60f) % 2f - 1f))
        val m = l - c * 0.5f
        val (r1, g1, b1) = when {
            h < 60f -> Triple(c, x, 0f)
            h < 120f -> Triple(x, c, 0f)
            h < 180f -> Triple(0f, c, x)
            h < 240f -> Triple(0f, x, c)
            h < 300f -> Triple(x, 0f, c)
            else -> Triple(c, 0f, x)
        }
        return floatArrayOf((r1 + m).coerceIn(0f, 1f), (g1 + m).coerceIn(0f, 1f), (b1 + m).coerceIn(0f, 1f))
    }

    private fun hdrZoneWeight(l: Float, rangeMin: Float, rangeMax: Float): Float {
        val lo = rangeMin.coerceIn(0f, 0.98f)
        val hi = rangeMax.coerceIn(lo + 0.02f, 1f)
        val center = (lo + hi) * 0.5f
        val halfSpan = ((hi - lo) * 0.5f).coerceAtLeast(0.04f)
        val dist = abs(l - center) / (halfSpan * 1.45f)
        if (dist >= 1f) return 0f
        val c = cos(dist * PI * 0.5).toFloat()
        return (c * c).coerceIn(0f, 1f)
    }

    private fun isHdrZoneActive(z: HdrZoneValue): Boolean =
        abs(z.r) > 0.002f || abs(z.g) > 0.002f || abs(z.b) > 0.002f ||
            abs(z.exposure) > 0.002f || abs(z.temperature) > 0.002f || abs(z.saturation - 1f) > 0.002f

    private fun isWheelActive(w: ColorWheelValue): Boolean =
        abs(w.r) > 0.002f || abs(w.g) > 0.002f || abs(w.b) > 0.002f || abs(w.master) > 0.002f

    private fun mergeWheel(a: ColorWheelValue, b: ColorWheelValue): ColorWheelValue =
        ColorWheelValue(a.r + b.r, a.g + b.g, a.b + b.b, a.master + b.master)

    private fun pointInPolygon(x: Float, y: Float, pts: List<PowerWindowPoint>): Boolean {
        var inside = false
        var j = pts.size - 1
        for (i in pts.indices) {
            val xi = pts[i].x; val yi = pts[i].y
            val xj = pts[j].x; val yj = pts[j].y
            val intersect = ((yi > y) != (yj > y)) &&
                (x < (xj - xi) * (y - yi) / ((yj - yi).let { if (abs(it) < 1e-6f) 1e-6f else it }) + xi)
            if (intersect) inside = !inside
            j = i
        }
        return inside
    }

    private fun distanceToPolygonEdges(x: Float, y: Float, pts: List<PowerWindowPoint>): Float {
        var minDist = Float.MAX_VALUE
        for (i in pts.indices) {
            val a = pts[i]
            val b = pts[(i + 1) % pts.size]
            val vx = b.x - a.x; val vy = b.y - a.y
            val len2 = (vx * vx + vy * vy).coerceAtLeast(1e-6f)
            val t = (((x - a.x) * vx + (y - a.y) * vy) / len2).coerceIn(0f, 1f)
            val px = a.x + t * vx; val py = a.y + t * vy
            minDist = min(minDist, hypot(x - px, y - py))
        }
        return minDist
    }

    private fun boxBlurFloatPlane(src: FloatArray, w: Int, h: Int, radius: Int): FloatArray {
        val dst = FloatArray(src.size)
        for (y in 0 until h) {
            for (x in 0 until w) {
                var sum = 0f; var cnt = 0
                for (dy in -radius..radius) {
                    val sy = (y + dy).coerceIn(0, h - 1)
                    for (dx in -radius..radius) {
                        val sx = (x + dx).coerceIn(0, w - 1)
                        sum += src[sy * w + sx]
                        cnt++
                    }
                }
                dst[y * w + x] = sum / cnt
            }
        }
        return dst
    }

    private fun applySpatialBlur(pixels: IntArray, w: Int, h: Int, radius: Int) {
        val copy = pixels.clone()
        for (y in 0 until h) {
            for (x in 0 until w) {
                var rs = 0; var gs = 0; var bs = 0; var cnt = 0
                for (dy in -radius..radius) {
                    val sy = (y + dy).coerceIn(0, h - 1)
                    for (dx in -radius..radius) {
                        val sx = (x + dx).coerceIn(0, w - 1)
                        val p = copy[sy * w + sx]
                        rs += (p shr 16) and 0xFF
                        gs += (p shr 8) and 0xFF
                        bs += p and 0xFF
                        cnt++
                    }
                }
                val a = (copy[y * w + x] ushr 24) and 0xFF
                pixels[y * w + x] = (a shl 24) or ((rs / cnt) shl 16) or ((gs / cnt) shl 8) or (bs / cnt)
            }
        }
    }

    private fun applySpatialSharpen(pixels: IntArray, w: Int, h: Int, amount: Float) {
        val copy = pixels.clone()
        for (y in 1 until h - 1) {
            for (x in 1 until w - 1) {
                val c = copy[y * w + x]
                val u = copy[(y - 1) * w + x]
                val d = copy[(y + 1) * w + x]
                val l = copy[y * w + x - 1]
                val ri = copy[y * w + x + 1]
                val a = (c ushr 24) and 0xFF
                val cr = (c shr 16) and 0xFF; val cg = (c shr 8) and 0xFF; val cb = c and 0xFF
                val ar = (((u shr 16) and 0xFF) + ((d shr 16) and 0xFF) + ((l shr 16) and 0xFF) + ((ri shr 16) and 0xFF)) * 0.25f
                val ag = (((u shr 8) and 0xFF) + ((d shr 8) and 0xFF) + ((l shr 8) and 0xFF) + ((ri shr 8) and 0xFF)) * 0.25f
                val ab = ((u and 0xFF) + (d and 0xFF) + (l and 0xFF) + (ri and 0xFF)) * 0.25f
                val nr = (cr + (cr - ar) * amount).toInt().coerceIn(0, 255)
                val ng = (cg + (cg - ag) * amount).toInt().coerceIn(0, 255)
                val nb = (cb + (cb - ab) * amount).toInt().coerceIn(0, 255)
                pixels[y * w + x] = (a shl 24) or (nr shl 16) or (ng shl 8) or nb
            }
        }
    }

    private fun luma(r: Float, g: Float, b: Float): Float = 0.2126f * r + 0.7152f * g + 0.0722f * b
    private fun lerp(a: Float, b: Float, t: Float): Float = a + (b - a) * t
    private fun smoothstep(edge0: Float, edge1: Float, x: Float): Float {
        val t = ((x - edge0) / (edge1 - edge0).coerceAtLeast(1e-5f)).coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }
    private fun sCurve(x: Float, s: Float): Float {
        val c = x.coerceIn(0f, 1f)
        return (c + (c * c * (3f - 2f * c) - c) * s).coerceIn(0f, 1f)
    }
}
