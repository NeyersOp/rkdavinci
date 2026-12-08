package com.example.media

import com.example.model.ColorGradeState
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.pow

/**
 * Full 3D .cube LUT representation with trilinear interpolation and disk caching.
 * Standard .cube indexing: R varies fastest, then G, then B -> idx = (r + g * size + b * size * size) * 3.
 */
data class CubeLut3D(
    val name: String,
    val size: Int,
    val data: FloatArray,
    val domainMin: FloatArray = floatArrayOf(0f, 0f, 0f),
    val domainMax: FloatArray = floatArrayOf(1f, 1f, 1f)
) {
    /**
     * Real trilinear interpolation in 3D RGB cube space.
     * Writes the interpolated (R, G, B) in [0, 1] into [outRgb].
     */
    fun sample(rIn: Float, gIn: Float, bIn: Float, outRgb: FloatArray) {
        val nr = ((rIn - domainMin[0]) / (domainMax[0] - domainMin[0]).coerceAtLeast(1e-5f)).coerceIn(0f, 1f)
        val ng = ((gIn - domainMin[1]) / (domainMax[1] - domainMin[1]).coerceAtLeast(1e-5f)).coerceIn(0f, 1f)
        val nb = ((bIn - domainMin[2]) / (domainMax[2] - domainMin[2]).coerceAtLeast(1e-5f)).coerceIn(0f, 1f)

        val maxIdx = (size - 1).toFloat()
        val rx = nr * maxIdx
        val gx = ng * maxIdx
        val bx = nb * maxIdx

        val r0 = floor(rx).toInt().coerceIn(0, size - 1)
        val g0 = floor(gx).toInt().coerceIn(0, size - 1)
        val b0 = floor(bx).toInt().coerceIn(0, size - 1)
        val r1 = (r0 + 1).coerceAtMost(size - 1)
        val g1 = (g0 + 1).coerceAtMost(size - 1)
        val b1 = (b0 + 1).coerceAtMost(size - 1)

        val fr = rx - r0
        val fg = gx - g0
        val fb = bx - b0

        val s2 = size * size
        val i000 = (r0 + g0 * size + b0 * s2) * 3
        val i100 = (r1 + g0 * size + b0 * s2) * 3
        val i010 = (r0 + g1 * size + b0 * s2) * 3
        val i110 = (r1 + g1 * size + b0 * s2) * 3
        val i001 = (r0 + g0 * size + b1 * s2) * 3
        val i101 = (r1 + g0 * size + b1 * s2) * 3
        val i011 = (r0 + g1 * size + b1 * s2) * 3
        val i111 = (r1 + g1 * size + b1 * s2) * 3

        for (c in 0 until 3) {
            val c00 = data[i000 + c] + (data[i100 + c] - data[i000 + c]) * fr
            val c10 = data[i010 + c] + (data[i110 + c] - data[i010 + c]) * fr
            val c01 = data[i001 + c] + (data[i101 + c] - data[i001 + c]) * fr
            val c11 = data[i011 + c] + (data[i111 + c] - data[i011 + c]) * fr
            val c0 = c00 + (c10 - c00) * fg
            val c1 = c01 + (c11 - c01) * fg
            outRgb[c] = (c0 + (c1 - c0) * fb).coerceIn(0f, 1f)
        }
    }

    /**
     * Packs the 3D LUT into a 2D RGBA byte array of dimensions (size * size) x size
     * for direct OpenGL ES 2.0/3.0 GL_TEXTURE_2D trilinear lookup.
     */
    fun toPacked2DRgbaBytes(): ByteArray {
        val width = size * size
        val height = size
        val bytes = ByteArray(width * height * 4)
        val s2 = size * size
        for (b in 0 until size) {
            for (g in 0 until size) {
                for (r in 0 until size) {
                    val src = (r + g * size + b * s2) * 3
                    val x = b * size + r
                    val y = g
                    val dst = (y * width + x) * 4
                    bytes[dst] = (data[src].coerceIn(0f, 1f) * 255f + 0.5f).toInt().toByte()
                    bytes[dst + 1] = (data[src + 1].coerceIn(0f, 1f) * 255f + 0.5f).toInt().toByte()
                    bytes[dst + 2] = (data[src + 2].coerceIn(0f, 1f) * 255f + 0.5f).toInt().toByte()
                    bytes[dst + 3] = 255.toByte()
                }
            }
        }
        return bytes
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is CubeLut3D) return false
        return name == other.name && size == other.size && data.contentEquals(other.data)
    }

    override fun hashCode(): Int {
        var result = name.hashCode()
        result = 31 * result + size
        result = 31 * result + data.contentHashCode()
        return result
    }
}

object CubeLutEngine {

    private val fileCache = ConcurrentHashMap<String, CubeLut3D>()
    private val builtInCache = ConcurrentHashMap<String, CubeLut3D>()

    data class BuiltInLutMeta(
        val name: String,
        val subtitle: String,
        val swatchStartHex: Long,
        val swatchMidHex: Long,
        val swatchEndHex: Long
    )

    val BUILT_IN_LUTS: List<BuiltInLutMeta> = listOf(
        BuiltInLutMeta("Teal & Orange", "Blockbuster dual-tone", 0xFF0E4D64L, 0xFF4A6B7CL, 0xFFE67E22L),
        BuiltInLutMeta("Kodak 2383", "35mm print film", 0xFF1A252FL, 0xFF8C6D46L, 0xFFF3D2A2L),
        BuiltInLutMeta("Neon Noir", "Deep shadow red/cyan", 0xFF0A0D18L, 0xFF7B1028L, 0xFFFF102AL),
        BuiltInLutMeta("Bleach Bypass", "High-contrast silver", 0xFF15171AL, 0xFF6B7075L, 0xFFD9DCE0L),
        BuiltInLutMeta("Golden Hour", "Warm sunset glow", 0xFF3A1F0DL, 0xFFB86B25L, 0xFFFFC971L),
        BuiltInLutMeta("Fuji Velvia", "Vivid emerald & sky", 0xFF0D2E22L, 0xFF287D56L, 0xFF64D8B4L),
        BuiltInLutMeta("Cyber Red", "RKeidt signature crimson", 0xFF18060AL, 0xFFA60D24L, 0xFFFF334BL),
        BuiltInLutMeta("Moody Forest", "Desaturated cinema green", 0xFF101C18L, 0xFF395248L, 0xFFA7B8A5L)
    )

    /**
     * Parses standard Adobe/Resolve .cube 3D LUT text (supports arbitrary LUT_3D_SIZE, DOMAIN_MIN/MAX).
     */
    fun parseCubeText(fallbackName: String, content: String): CubeLut3D? {
        var title = fallbackName
        var lutSize = 0
        val domainMin = floatArrayOf(0f, 0f, 0f)
        val domainMax = floatArrayOf(1f, 1f, 1f)
        val rawValues = ArrayList<Float>(17 * 17 * 17 * 3)

        content.lineSequence().forEach { rawLine ->
            val line = rawLine.trim()
            if (line.isEmpty() || line.startsWith("#")) return@forEach
            when {
                line.startsWith("TITLE", ignoreCase = true) -> {
                    title = line.substringAfter(' ', fallbackName).trim().trim('"').ifBlank { fallbackName }
                }
                line.startsWith("LUT_3D_SIZE", ignoreCase = true) -> {
                    lutSize = line.substringAfter(' ').trim().toIntOrNull() ?: 0
                }
                line.startsWith("DOMAIN_MIN", ignoreCase = true) -> {
                    val parts = line.split(Regex("\\s+"))
                    if (parts.size >= 4) {
                        domainMin[0] = parts[1].toFloatOrNull() ?: 0f
                        domainMin[1] = parts[2].toFloatOrNull() ?: 0f
                        domainMin[2] = parts[3].toFloatOrNull() ?: 0f
                    }
                }
                line.startsWith("DOMAIN_MAX", ignoreCase = true) -> {
                    val parts = line.split(Regex("\\s+"))
                    if (parts.size >= 4) {
                        domainMax[0] = parts[1].toFloatOrNull() ?: 1f
                        domainMax[1] = parts[2].toFloatOrNull() ?: 1f
                        domainMax[2] = parts[3].toFloatOrNull() ?: 1f
                    }
                }
                line.startsWith("LUT_1D_SIZE", ignoreCase = true) -> {
                    // Ignored for 3D LUT extraction
                }
                else -> {
                    val parts = line.split(Regex("\\s+"))
                    if (parts.size >= 3) {
                        val r = parts[0].toFloatOrNull()
                        val g = parts[1].toFloatOrNull()
                        val b = parts[2].toFloatOrNull()
                        if (r != null && g != null && b != null) {
                            rawValues.add(r.coerceIn(0f, 1f))
                            rawValues.add(g.coerceIn(0f, 1f))
                            rawValues.add(b.coerceIn(0f, 1f))
                        }
                    }
                }
            }
        }

        val tripletCount = rawValues.size / 3
        if (lutSize <= 1) {
            val inferred = Math.cbrt(tripletCount.toDouble()).toInt()
            if (inferred >= 2 && inferred * inferred * inferred == tripletCount) {
                lutSize = inferred
            }
        }
        val expected = lutSize * lutSize * lutSize * 3
        if (lutSize < 2 || rawValues.size < expected) return null

        val arr = FloatArray(expected)
        for (i in 0 until expected) arr[i] = rawValues[i]
        return CubeLut3D(title, lutSize, arr, domainMin, domainMax)
    }

    fun loadFromFile(filePath: String): CubeLut3D? {
        if (filePath.isBlank()) return null
        fileCache[filePath]?.let { return it }
        val file = File(filePath)
        if (!file.exists() || !file.isFile) return null
        val text = runCatching { file.readText() }.getOrNull() ?: return null
        val parsed = parseCubeText(file.nameWithoutExtension, text) ?: return null
        fileCache[filePath] = parsed
        return parsed
    }

    fun resolveForGrade(grade: ColorGradeState): CubeLut3D? {
        if (grade.lutFilePath.isNotBlank()) {
            loadFromFile(grade.lutFilePath)?.let { return it }
        }
        if (grade.lutName.isNotBlank()) {
            return getOrCreateBuiltIn(grade.lutName)
        }
        return null
    }

    fun resolveForNode(lutName: String, lutFilePath: String): CubeLut3D? {
        if (lutFilePath.isNotBlank()) {
            loadFromFile(lutFilePath)?.let { return it }
        }
        if (lutName.isNotBlank()) {
            return getOrCreateBuiltIn(lutName)
        }
        return null
    }

    /**
     * Generates a true 17x17x17 non-linear 3D cinema LUT with tonal split-toning,
     * filmic S-curve contrast, and shadow/highlight chromatic shaping.
     */
    fun getOrCreateBuiltIn(name: String): CubeLut3D? {
        if (name.isBlank()) return null
        builtInCache[name]?.let { return it }
        val size = 17
        val data = FloatArray(size * size * size * 3)
        val s2 = size * size

        for (bi in 0 until size) {
            val b0 = bi / (size - 1f)
            for (gi in 0 until size) {
                val g0 = gi / (size - 1f)
                for (ri in 0 until size) {
                    val r0 = ri / (size - 1f)
                    val luma = 0.2126f * r0 + 0.7152f * g0 + 0.0722f * b0
                    val shadowMask = (1f - luma).pow(1.7f)
                    val highMask = luma.pow(1.5f)
                    var r = r0
                    var g = g0
                    var b = b0

                    when (name) {
                        "Teal & Orange" -> {
                            // Push shadows toward deep teal, highlights toward warm orange + S-curve
                            r = sCurve(r0, 0.16f) - shadowMask * 0.09f + highMask * 0.10f
                            g = sCurve(g0, 0.14f) + shadowMask * 0.04f + highMask * 0.02f
                            b = sCurve(b0, 0.16f) + shadowMask * 0.12f - highMask * 0.12f
                        }
                        "Kodak 2383" -> {
                            // Print film curve: rich blacks, warm gold highlights, subtle cyan shadows
                            r = sCurve(r0, 0.20f) * 1.04f + highMask * 0.05f - shadowMask * 0.03f
                            g = sCurve(g0, 0.18f) * 1.00f + highMask * 0.02f
                            b = sCurve(b0, 0.18f) * 0.92f + shadowMask * 0.06f - highMask * 0.06f
                        }
                        "Neon Noir" -> {
                            // Crushed blacks, cool shadows, punchy neon crimson reds
                            val redDom = (r0 - maxOf(g0, b0)).coerceAtLeast(0f)
                            r = sCurve(r0, 0.28f) + redDom * 0.22f - shadowMask * 0.04f
                            g = sCurve(g0, 0.24f) * 0.90f
                            b = sCurve(b0, 0.24f) * 1.06f + shadowMask * 0.08f
                        }
                        "Bleach Bypass" -> {
                            // High-contrast desaturated silver retention
                            val sc = sCurve(luma, 0.34f)
                            r = lerp(sCurve(r0, 0.28f), sc, 0.52f)
                            g = lerp(sCurve(g0, 0.28f), sc, 0.52f)
                            b = lerp(sCurve(b0, 0.28f), sc, 0.50f) + shadowMask * 0.02f
                        }
                        "Golden Hour" -> {
                            r = sCurve(r0, 0.12f) * 1.09f + highMask * 0.06f
                            g = sCurve(g0, 0.10f) * 1.02f + highMask * 0.02f
                            b = sCurve(b0, 0.10f) * 0.84f - highMask * 0.05f
                        }
                        "Fuji Velvia" -> {
                            // Vivid saturation, rich greens & deep blues
                            val l = 0.2126f * r0 + 0.7152f * g0 + 0.0722f * b0
                            r = sCurve(l + (r0 - l) * 1.24f, 0.16f) * 0.98f
                            g = sCurve(l + (g0 - l) * 1.28f, 0.16f) * 1.05f
                            b = sCurve(l + (b0 - l) * 1.26f, 0.16f) * 1.03f
                        }
                        "Cyber Red" -> {
                            val l = 0.2126f * r0 + 0.7152f * g0 + 0.0722f * b0
                            r = sCurve(l + (r0 - l) * 1.35f, 0.22f) * 1.12f
                            g = sCurve(l + (g0 - l) * 0.90f, 0.22f) * 0.88f
                            b = sCurve(l + (b0 - l) * 0.95f, 0.22f) * 0.94f
                        }
                        "Moody Forest" -> {
                            val l = 0.2126f * r0 + 0.7152f * g0 + 0.0722f * b0
                            r = sCurve(l + (r0 - l) * 0.82f, 0.18f) * 0.94f
                            g = sCurve(l + (g0 - l) * 0.92f, 0.18f) * 1.04f + shadowMask * 0.04f
                            b = sCurve(l + (b0 - l) * 0.84f, 0.18f) * 0.92f
                        }
                        else -> {
                            // Fallback gentle cinema curve if custom unknown name
                            r = sCurve(r0, 0.10f)
                            g = sCurve(g0, 0.10f)
                            b = sCurve(b0, 0.10f)
                        }
                    }

                    val idx = (ri + gi * size + bi * s2) * 3
                    data[idx] = r.coerceIn(0f, 1f)
                    data[idx + 1] = g.coerceIn(0f, 1f)
                    data[idx + 2] = b.coerceIn(0f, 1f)
                }
            }
        }
        val lut = CubeLut3D(name, size, data)
        builtInCache[name] = lut
        return lut
    }

    /**
     * Generates a complete 17x17x17 .cube text file by baking the full ColorProcessingEngine pipeline.
     */
    fun exportGradeToCubeText(grade: ColorGradeState, title: String = grade.presetName, size: Int = 17): String {
        val compiled = ColorProcessingEngine.compile(grade)
        val out = FloatArray(3)
        val sb = StringBuilder(size * size * size * 28)
        sb.appendLine("# Generated by RKeidt Pro Color Engine")
        sb.appendLine("TITLE \"${title.replace("\"", "'")}\"")
        sb.appendLine("LUT_3D_SIZE $size")
        sb.appendLine("DOMAIN_MIN 0.0 0.0 0.0")
        sb.appendLine("DOMAIN_MAX 1.0 1.0 1.0")
        val denom = (size - 1).toFloat()
        for (b in 0 until size) {
            val bf = b / denom
            for (g in 0 until size) {
                val gf = g / denom
                for (r in 0 until size) {
                    val rf = r / denom
                    ColorProcessingEngine.evaluatePixel(rf, gf, bf, 0.5f, 0.5f, compiled, out, 0L)
                    sb.append("%.6f %.6f %.6f\n".format(out[0], out[1], out[2]))
                }
            }
        }
        return sb.toString()
    }

    private fun sCurve(x: Float, strength: Float): Float {
        val c = x.coerceIn(0f, 1f)
        val smooth = c * c * (3f - 2f * c)
        return (c + (smooth - c) * strength).coerceIn(0f, 1f)
    }

    private fun lerp(a: Float, b: Float, t: Float): Float = a + (b - a) * t
}
