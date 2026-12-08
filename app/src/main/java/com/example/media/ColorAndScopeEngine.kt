package com.example.media

import android.graphics.Bitmap
import android.graphics.ColorMatrix
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix as ComposeColorMatrix
import com.example.model.AppliedEffectInstance
import com.example.model.ColorGradeState
import com.example.model.EasingType
import com.example.model.FusionGraphState
import com.example.model.FusionNode
import com.example.model.FusionNodeType
import com.example.model.Keyframe
import com.example.model.TimelineClip
import com.example.model.VideoEffectType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin

data class EvaluatedFusionResult(
    val scale: Float = 1f,
    val scaleX: Float = 1f,
    val scaleY: Float = 1f,
    val rotationDeg: Float = 0f,
    val offsetX: Float = 0f,
    val offsetY: Float = 0f,
    val opacity: Float = 1f,
    val blurRadiusDp: Float = 0f,
    val glowIntensity: Float = 0f,
    val grainIntensity: Float = 0f,
    val sharpenIntensity: Float = 0f,
    val distortionAmount: Float = 0f,
    val lensFlareIntensity: Float = 0f,
    val chromaKeyStrength: Float = 0f,
    val lumaKeyStrength: Float = 0f,
    val maskType: String = "",
    val maskVignette: Float = 0f,
    val maskInvert: Boolean = false,
    val colorExposureBoost: Float = 0f,
    val colorContrastBoost: Float = 0f,
    val colorSatBoost: Float = 0f,
    val colorHueShift: Float = 0f,
    val colorTempShift: Float = 0f,
    val backgroundArgb: Long? = null,
    val overlayText: String? = null,
    val overlayTextColorArgb: Long = 0xFFFFFFFFL,
    val overlayTextScale: Float = 1f,
    val activeNodeCount: Int = 0
)

data class ScopeData(
    val redParade: List<Float> = List(32) { 0.25f },
    val greenParade: List<Float> = List(32) { 0.25f },
    val blueParade: List<Float> = List(32) { 0.25f },
    val lumaWaveform: List<Float> = List(32) { 0.25f },
    val redHist: List<Float> = List(24) { 0.1f },
    val greenHist: List<Float> = List(24) { 0.1f },
    val blueHist: List<Float> = List(24) { 0.1f },
    val vectorPoints: List<Pair<Float, Float>> = emptyList()
)

data class InterpolatedTransform(
    val posX: Float = 0f,
    val posY: Float = 0f,
    val scale: Float = 1f,
    val scaleX: Float = 1f,
    val scaleY: Float = 1f,
    val rotationDeg: Float = 0f,
    val opacity: Float = 1f,
    val volume: Float = 1f,
    val speed: Float = 1f,
    val cropInset: Float = 0f,
    val effectIntensity: Float = 0.6f,
    val exposureOffset: Float = 0f,
    val textScale: Float = 1f,
    val maskFeather: Float = 0.3f
)

object ColorAndScopeEngine {

    /**
     * Evaluates Linear, Ease-In, Ease-Out, Ease-In-Out, and Custom Cubic Bezier easing curves.
     */
    fun applyEasing(
        t: Float,
        easingName: String,
        x1: Float = 0.42f,
        y1: Float = 0f,
        x2: Float = 0.58f,
        y2: Float = 1f
    ): Float {
        val u = t.coerceIn(0f, 1f)
        val easing = runCatching { EasingType.valueOf(easingName) }.getOrDefault(EasingType.LINEAR)
        return when (easing) {
            EasingType.LINEAR -> u
            EasingType.EASE_IN -> u * u * u
            EasingType.EASE_OUT -> 1f - (1f - u).pow(3)
            EasingType.EASE_IN_OUT -> if (u < 0.5f) 4f * u * u * u else 1f - (-2f * u + 2f).pow(3) / 2f
            EasingType.CUBIC_BEZIER -> evaluateCubicBezier(u, x1.coerceIn(0f, 1f), y1, x2.coerceIn(0f, 1f), y2)
        }
    }

    fun evaluateCubicBezier(x: Float, x1: Float, y1: Float, x2: Float, y2: Float): Float {
        if (x <= 0f) return 0f
        if (x >= 1f) return 1f
        // Newton-Raphson solve for parameter t where Bx(t) = x
        var t = x
        for (i in 0 until 6) {
            val inv = 1f - t
            val bx = 3f * inv * inv * t * x1 + 3f * inv * t * t * x2 + t * t * t
            val dbx = 3f * inv * inv * x1 + 6f * inv * t * (x2 - x1) + 3f * t * t * (1f - x2)
            if (abs(dbx) < 1e-5f) break
            t = (t - (bx - x) / dbx).coerceIn(0f, 1f)
        }
        val inv = 1f - t
        return (3f * inv * inv * t * y1 + 3f * inv * t * t * y2 + t * t * t).coerceIn(-0.4f, 1.4f)
    }

    fun interpolateKeyframes(clip: TimelineClip, playheadMs: Long): InterpolatedTransform {
        val relMs = (playheadMs - clip.startMs).coerceIn(0L, clip.durationMs)
        val sorted = clip.keyframes.sortedBy { it.timeMs }
        if (sorted.isEmpty()) {
            return InterpolatedTransform(
                posX = clip.offsetX,
                posY = clip.offsetY,
                scale = clip.scale,
                scaleX = clip.scaleX,
                scaleY = clip.scaleY,
                rotationDeg = clip.rotationDeg,
                opacity = clip.opacity,
                volume = clip.audio.volume,
                speed = clip.speed,
                cropInset = clip.cropLeft,
                effectIntensity = clip.effectIntensity
            )
        }
        if (relMs <= sorted.first().timeMs) return sorted.first().toTransform()
        if (relMs >= sorted.last().timeMs) return sorted.last().toTransform()
        for (i in 0 until sorted.lastIndex) {
            val a = sorted[i]
            val b = sorted[i + 1]
            if (relMs in a.timeMs..b.timeMs) {
                val rawF = (relMs - a.timeMs).toFloat() / (b.timeMs - a.timeMs).coerceAtLeast(1L)
                val f = applyEasing(rawF, b.easing, b.bezierX1, b.bezierY1, b.bezierX2, b.bezierY2)
                return InterpolatedTransform(
                    posX = lerp(a.posX, b.posX, f),
                    posY = lerp(a.posY, b.posY, f),
                    scale = lerp(a.scale, b.scale, f),
                    scaleX = lerp(a.scaleX, b.scaleX, f),
                    scaleY = lerp(a.scaleY, b.scaleY, f),
                    rotationDeg = lerp(a.rotationDeg, b.rotationDeg, f),
                    opacity = lerp(a.opacity, b.opacity, f).coerceIn(0f, 1f),
                    volume = lerp(a.volume, b.volume, f).coerceIn(0f, 1.5f),
                    speed = lerp(a.speed, b.speed, f).coerceIn(0.25f, 4f),
                    cropInset = lerp(a.cropInset, b.cropInset, f).coerceIn(0f, 0.4f),
                    effectIntensity = lerp(a.effectIntensity, b.effectIntensity, f).coerceIn(0f, 1f),
                    exposureOffset = lerp(a.exposureOffset, b.exposureOffset, f),
                    textScale = lerp(a.textScale, b.textScale, f).coerceIn(0.4f, 3f),
                    maskFeather = lerp(a.maskFeather, b.maskFeather, f).coerceIn(0f, 1f)
                )
            }
        }
        return sorted.last().toTransform()
    }

    private fun Keyframe.toTransform() = InterpolatedTransform(
        posX = posX,
        posY = posY,
        scale = scale,
        scaleX = scaleX,
        scaleY = scaleY,
        rotationDeg = rotationDeg,
        opacity = opacity,
        volume = volume,
        speed = speed,
        cropInset = cropInset,
        effectIntensity = effectIntensity,
        exposureOffset = exposureOffset,
        textScale = textScale,
        maskFeather = maskFeather
    )

    fun interpolateNodeKeyframes(node: FusionNode, playheadMs: Long): Keyframe? {
        val sorted = node.keyframes.sortedBy { it.timeMs }
        if (sorted.isEmpty()) return null
        if (playheadMs <= sorted.first().timeMs) return sorted.first()
        if (playheadMs >= sorted.last().timeMs) return sorted.last()
        for (i in 0 until sorted.lastIndex) {
            val a = sorted[i]
            val b = sorted[i + 1]
            if (playheadMs in a.timeMs..b.timeMs) {
                val rawF = (playheadMs - a.timeMs).toFloat() / (b.timeMs - a.timeMs).coerceAtLeast(1L)
                val f = applyEasing(rawF, b.easing, b.bezierX1, b.bezierY1, b.bezierX2, b.bezierY2)
                return Keyframe(
                    timeMs = playheadMs,
                    posX = lerp(a.posX, b.posX, f),
                    posY = lerp(a.posY, b.posY, f),
                    scale = lerp(a.scale, b.scale, f),
                    scaleX = lerp(a.scaleX, b.scaleX, f),
                    scaleY = lerp(a.scaleY, b.scaleY, f),
                    rotationDeg = lerp(a.rotationDeg, b.rotationDeg, f),
                    opacity = lerp(a.opacity, b.opacity, f).coerceIn(0f, 1f),
                    effectIntensity = lerp(a.effectIntensity, b.effectIntensity, f)
                )
            }
        }
        return sorted.last()
    }

    /**
     * Validates Fusion DAG for cycles or disconnected processing nodes.
     * Returns map of nodeId -> error description.
     */
    fun validateFusionGraph(graph: FusionGraphState): Map<String, String> {
        val errors = mutableMapOf<String, String>()
        val mediaOut = graph.nodes.firstOrNull { it.type == FusionNodeType.MEDIA_OUT.name }
        if (mediaOut == null) {
            graph.nodes.firstOrNull()?.let { errors[it.id] = "Missing Media Out node" }
            return errors
        }

        val reachableFromOut = mutableSetOf<String>()
        val visiting = mutableSetOf<String>()

        fun dfs(nodeId: String) {
            if (!visiting.add(nodeId)) {
                errors[nodeId] = "Cycle detected in node connection"
                return
            }
            reachableFromOut.add(nodeId)
            graph.connections.filter { it.toNodeId == nodeId }.forEach { conn ->
                dfs(conn.fromNodeId)
            }
            visiting.remove(nodeId)
        }
        dfs(mediaOut.id)

        val hasMediaInUpstream = graph.nodes.any {
            it.id in reachableFromOut &&
                (it.type == FusionNodeType.MEDIA_IN.name ||
                    it.type == FusionNodeType.IMAGE_SOURCE.name ||
                    it.type == FusionNodeType.VIDEO_SOURCE.name ||
                    it.type == FusionNodeType.BACKGROUND.name)
        }
        if (!hasMediaInUpstream) {
            errors[mediaOut.id] = "No media or generator connected to Media Out"
        }

        graph.nodes.forEach { node ->
            if (node.id !in reachableFromOut && node.viewerChannel == 0) {
                errors[node.id] = "Disconnected from Media Out pipeline"
            }
        }
        return errors
    }

    /**
     * Evaluates the real Fusion DAG up to [targetNodeId] (or Media Out when null).
     * Enables real Dual Viewers (Viewer 1 / Viewer 2) inspecting intermediate branches!
     */
    fun evaluateFusionGraph(
        graph: FusionGraphState,
        playheadMs: Long,
        targetNodeId: String? = null
    ): EvaluatedFusionResult {
        val nodeMap = graph.nodes.associateBy { it.id }
        val sinkNode = targetNodeId?.let { nodeMap[it] }
            ?: graph.nodes.firstOrNull { it.type == FusionNodeType.MEDIA_OUT.name }
            ?: return EvaluatedFusionResult()

        val visited = LinkedHashSet<String>()
        val ordered = mutableListOf<FusionNode>()

        fun dfs(nodeId: String) {
            if (!visited.add(nodeId)) return
            val incoming = graph.connections.filter { it.toNodeId == nodeId }
            for (conn in incoming) {
                dfs(conn.fromNodeId)
            }
            nodeMap[nodeId]?.let { ordered.add(it) }
        }
        dfs(sinkNode.id)

        var scale = 1f
        var scaleX = 1f
        var scaleY = 1f
        var rotation = 0f
        var offsetX = 0f
        var offsetY = 0f
        var opacity = 1f
        var blurDp = 0f
        var glow = 0f
        var grain = 0f
        var sharpen = 0f
        var distortion = 0f
        var lensFlare = 0f
        var chromaKey = 0f
        var lumaKey = 0f
        var maskType = ""
        var maskVignette = 0f
        var maskInvert = false
        var exposureBoost = 0f
        var contrastBoost = 0f
        var satBoost = 0f
        var hueShift = 0f
        var tempShift = 0f
        var bgColor: Long? = null
        var overlayText: String? = null
        var overlayTextColor = 0xFFFFFFFFL
        var overlayTextScale = 1f
        var activeCount = 0

        for (node in ordered) {
            if (!node.enabled) continue
            activeCount++
            val kf = interpolateNodeKeyframes(node, playheadMs)
            when (node.type) {
                FusionNodeType.TRANSFORM.name -> {
                    scale *= (kf?.scale ?: (0.5f + node.param1)).coerceIn(0.2f, 3f)
                    scaleX *= (kf?.scaleX ?: 1f)
                    scaleY *= (kf?.scaleY ?: 1f)
                    rotation += kf?.rotationDeg ?: (node.param2 * 180f)
                    offsetX += kf?.posX ?: (node.param3 * 140f)
                    offsetY += kf?.posY ?: (node.param4 * 140f)
                }
                FusionNodeType.RESIZE.name -> {
                    scale *= (0.4f + node.param1 * 1.2f).coerceIn(0.25f, 2.5f)
                }
                FusionNodeType.BLUR.name,
                FusionNodeType.GAUSSIAN_BLUR.name,
                FusionNodeType.DIRECTIONAL_BLUR.name,
                FusionNodeType.RADIAL_BLUR.name,
                FusionNodeType.MOTION_BLUR.name -> {
                    blurDp += (node.param1 * 16f).coerceIn(0f, 24f)
                }
                FusionNodeType.GLOW.name -> {
                    glow = (glow + node.param1).coerceIn(0f, 1.5f)
                }
                FusionNodeType.FILM_GRAIN.name -> {
                    grain = (grain + node.param1).coerceIn(0f, 1f)
                }
                FusionNodeType.SHARPEN.name -> {
                    sharpen = (sharpen + node.param1).coerceIn(0f, 1f)
                    contrastBoost += node.param1 * 0.15f
                }
                FusionNodeType.DISTORTION.name, FusionNodeType.DISPLACEMENT.name -> {
                    distortion = (distortion + node.param1).coerceIn(0f, 1f)
                    scaleX *= (1f + node.param2 * 0.2f)
                }
                FusionNodeType.LENS_FLARE.name -> {
                    lensFlare = (lensFlare + node.param1).coerceIn(0f, 1.2f)
                }
                FusionNodeType.COLOR_CORRECTOR.name -> {
                    exposureBoost += (node.param1 - 0.5f) * 0.9f
                    satBoost += node.param2 * 0.8f
                    contrastBoost += node.param3 * 0.4f
                }
                FusionNodeType.BRIGHTNESS_CONTRAST.name -> {
                    exposureBoost += (node.param1 - 0.5f) * 1.2f
                    contrastBoost += node.param2 * 0.6f
                }
                FusionNodeType.HUE_SATURATION.name -> {
                    hueShift += node.param2 * 180f
                    satBoost += (node.param1 - 0.5f) * 1.2f
                }
                FusionNodeType.COLOR_BALANCE.name -> {
                    tempShift += node.param2 * 0.8f
                    exposureBoost += (node.param1 - 0.5f) * 0.5f
                }
                FusionNodeType.LUT.name -> {
                    contrastBoost += node.param1 * 0.25f
                    satBoost += node.param1 * 0.2f
                    tempShift += node.param2 * 0.35f
                }
                FusionNodeType.CHROMA_KEY.name, FusionNodeType.DELTA_KEYER.name -> {
                    chromaKey = (chromaKey + node.param1).coerceIn(0f, 1f)
                }
                FusionNodeType.LUMA_KEY.name, FusionNodeType.MATTE_CONTROL.name -> {
                    lumaKey = (lumaKey + node.param1).coerceIn(0f, 1f)
                }
                FusionNodeType.MASK.name,
                FusionNodeType.RECTANGLE_MASK.name,
                FusionNodeType.ELLIPSE_MASK.name,
                FusionNodeType.POLYGON_MASK.name,
                FusionNodeType.BEZIER_MASK.name,
                FusionNodeType.PAINT_MASK.name -> {
                    maskType = node.type
                    maskVignette = (maskVignette + node.param1).coerceIn(0f, 1f)
                    maskInvert = node.invertMask
                }
                FusionNodeType.MERGE.name, FusionNodeType.COMPOSITE.name -> {
                    opacity *= (kf?.opacity ?: node.param1.coerceIn(0.1f, 1f))
                }
                FusionNodeType.BACKGROUND.name -> {
                    bgColor = node.colorArgb
                }
                FusionNodeType.TEXT.name, FusionNodeType.TEXT_PLUS.name -> {
                    overlayText = node.textValue
                    overlayTextColor = node.colorArgb
                    overlayTextScale = (0.6f + node.param1).coerceIn(0.5f, 2.2f)
                    if (kf != null) {
                        offsetX += kf.posX
                        offsetY += kf.posY
                        rotation += kf.rotationDeg
                        opacity *= kf.opacity
                    }
                }
                FusionNodeType.TEXT_TRANSFORM.name -> {
                    overlayTextScale *= (0.6f + node.param1).coerceIn(0.4f, 2.5f)
                    rotation += node.param2 * 45f
                }
            }
        }

        return EvaluatedFusionResult(
            scale = scale,
            scaleX = scaleX,
            scaleY = scaleY,
            rotationDeg = rotation,
            offsetX = offsetX,
            offsetY = offsetY,
            opacity = opacity.coerceIn(0.05f, 1f),
            blurRadiusDp = blurDp,
            glowIntensity = glow,
            grainIntensity = grain,
            sharpenIntensity = sharpen,
            distortionAmount = distortion,
            lensFlareIntensity = lensFlare,
            chromaKeyStrength = chromaKey,
            lumaKeyStrength = lumaKey,
            maskType = maskType,
            maskVignette = maskVignette,
            maskInvert = maskInvert,
            colorExposureBoost = exposureBoost,
            colorContrastBoost = contrastBoost,
            colorSatBoost = satBoost,
            colorHueShift = hueShift,
            colorTempShift = tempShift,
            backgroundArgb = bgColor,
            overlayText = overlayText,
            overlayTextColorArgb = overlayTextColor,
            overlayTextScale = overlayTextScale,
            activeNodeCount = activeCount
        )
    }

    /**
     * Collects all active effects on a clip (both new stackable effectsStack and legacy effectType).
     */
    fun resolveActiveEffects(clip: TimelineClip?, effectTrackLayer: TimelineClip? = null): List<AppliedEffectInstance> {
        val list = mutableListOf<AppliedEffectInstance>()
        clip?.effectsStack?.filter { it.enabled }?.let { list.addAll(it) }
        if (list.isEmpty() && clip != null) {
            val legacy = runCatching { VideoEffectType.valueOf(clip.effectType) }.getOrDefault(VideoEffectType.NONE)
            EffectsRegistry.fromLegacyEnum(legacy)?.let { def ->
                list.add(
                    AppliedEffectInstance(
                        id = "legacy_${clip.id}",
                        effectId = def.id,
                        name = def.name,
                        category = def.category.name,
                        enabled = true,
                        intensity = clip.effectIntensity
                    )
                )
            }
        }
        if (effectTrackLayer != null) {
            if (effectTrackLayer.effectsStack.isNotEmpty()) {
                list.addAll(effectTrackLayer.effectsStack.filter { it.enabled })
            } else {
                val legacyLayer = runCatching { VideoEffectType.valueOf(effectTrackLayer.effectType) }.getOrDefault(VideoEffectType.NONE)
                EffectsRegistry.fromLegacyEnum(legacyLayer)?.let { def ->
                    list.add(
                        AppliedEffectInstance(
                            id = "layer_${effectTrackLayer.id}",
                            effectId = def.id,
                            name = def.name,
                            category = def.category.name,
                            enabled = true,
                            intensity = effectTrackLayer.effectIntensity
                        )
                    )
                }
            }
        }
        return list
    }

    /**
     * Builds the unified 4x5 Android ColorMatrix from:
     * - Color Page (Primaries, Wheels, Log, HDR, Curves, Split Toning, Film Emulation, Color Space, Qualifier, Color Nodes)
     * - Fusion Color nodes
     * - Active Stacked Effects (Color, Creative, Cinematic, Glitch, Light)
     */
    fun buildAndroidColorMatrix(
        grade: ColorGradeState,
        fusion: EvaluatedFusionResult = EvaluatedFusionResult(),
        activeEffects: List<AppliedEffectInstance> = emptyList(),
        extraExposureOffset: Float = 0f
    ): ColorMatrix {
        val result = ColorMatrix()

        if (!grade.bypassAll) {
            // Aggregate serial/parallel Color Correction Nodes
            var nodeExp = 0f
            var nodeContrast = 1f
            var nodeSat = 1f
            var nodeTemp = 0f
            var nodeTint = 0f
            grade.colorNodes.filter { it.enabled }.forEach { cn ->
                nodeExp += cn.exposure
                nodeContrast *= cn.contrast.coerceIn(0.4f, 2f)
                nodeSat *= cn.saturation.coerceIn(0f, 2f)
                nodeTemp += cn.temperature
                nodeTint += cn.tint
            }

            // Film Emulation preset shifts
            val (filmR, filmG, filmB, filmContrast, filmSat) = when (grade.filmEmulation) {
                "Kodak 2383" -> FloatArray(5) { i -> listOf(1.08f, 1.01f, 0.91f, 1.12f, 1.08f)[i] }
                "Fuji 3513" -> FloatArray(5) { i -> listOf(0.95f, 1.06f, 1.04f, 1.08f, 1.05f)[i] }
                "CineStill 800T" -> FloatArray(5) { i -> listOf(1.10f, 0.96f, 1.14f, 1.10f, 1.12f)[i] }
                "Tri-X 400" -> FloatArray(5) { i -> listOf(1.02f, 1.02f, 1.02f, 1.24f, 0.0f)[i] }
                else -> floatArrayOf(1f, 1f, 1f, 1f, 1f)
            }

            // Color Space Conversion subtle gamut/gamma compensation
            val (csContrast, csSat) = when (grade.colorSpace) {
                "Rec.2020" -> 1.04f to 1.14f
                "DCI-P3" -> 1.05f to 1.10f
                "ACEScg" -> 1.08f to 1.06f
                "Log-C" -> 0.78f to 0.76f
                else -> 1f to 1f
            }

            // 1. Saturation (Primaries + Hue vs Sat + Lum/Sat vs Sat + Qualifier + Nodes + Fusion)
            val totalSat = (grade.saturation * nodeSat * filmSat * csSat +
                grade.hueSatBoost * 0.5f +
                grade.lumVsSat * 0.35f +
                grade.satVsSat * 0.35f +
                (if (grade.qualifierEnabled) grade.qualifierSatAdjust * 0.5f else 0f) +
                fusion.colorSatBoost).coerceIn(0f, 2.8f)
            result.postConcat(ColorMatrix().apply { setSaturation(totalSat) })

            // 2. Hue Rotation (Hue vs Hue + Fusion Hue)
            val totalHue = grade.hueShift + fusion.colorHueShift
            if (totalHue != 0f) {
                result.postConcat(buildHueMatrix(totalHue))
            }

            // 3. Split Toning RGB contributions
            val hiRad = grade.splitHighlightHue * PI.toFloat() / 180f
            val shRad = grade.splitShadowHue * PI.toFloat() / 180f
            val hiR = cos(hiRad) * grade.splitHighlightSat * 0.22f
            val hiG = cos(hiRad - 2.094f) * grade.splitHighlightSat * 0.22f
            val hiB = cos(hiRad + 2.094f) * grade.splitHighlightSat * 0.22f
            val shR = cos(shRad) * grade.splitShadowSat * 28f
            val shG = cos(shRad - 2.094f) * grade.splitShadowSat * 28f
            val shB = cos(shRad + 2.094f) * grade.splitShadowSat * 28f

            // 4. Primary Gain, Contrast (with Pivot), Exposure, HDR, Log, Whites, Blacks, LUT
            val totalExp = grade.exposure + nodeExp + fusion.colorExposureBoost + extraExposureOffset +
                grade.hueLumBoost * 0.25f + grade.curveLuma * 0.35f
            val expGain = 2.0.pow(totalExp.toDouble()).toFloat()
            val contrast = ((grade.contrast + fusion.colorContrastBoost) * nodeContrast * filmContrast * csContrast)
                .coerceIn(0.3f, 2.4f)
            val pivot = grade.pivot.coerceIn(0.15f, 0.85f)

            val lutMix = if (grade.lutName.isNotBlank()) grade.lutIntensity else 0f
            val lutR = 1f + (grade.lutRScale - 1f) * lutMix
            val lutG = 1f + (grade.lutGScale - 1f) * lutMix
            val lutB = 1f + (grade.lutBScale - 1f) * lutMix

            val temp = grade.temperature + nodeTemp + fusion.colorTempShift
            val tint = grade.tint + nodeTint
            val hiBoost = grade.highlights * 0.18f + grade.whites * 0.22f + grade.hdrLight * 0.16f + grade.hdrSpecular * 0.2f

            val rGain = (1f + grade.gain.r * 0.6f + grade.gain.master * 0.4f +
                grade.logHighlight.r * 0.35f + grade.balanceR * 0.3f + temp * 0.25f +
                hiBoost + grade.curveRed * 0.25f + hiR) * expGain * contrast * lutR * filmR
            val gGain = (1f + grade.gain.g * 0.6f + grade.gain.master * 0.4f +
                grade.logHighlight.g * 0.35f + grade.balanceG * 0.3f - tint * 0.22f +
                hiBoost + grade.curveGreen * 0.25f + hiG) * expGain * contrast * lutG * filmG
            val bGain = (1f + grade.gain.b * 0.6f + grade.gain.master * 0.4f +
                grade.logHighlight.b * 0.35f + grade.balanceB * 0.3f - temp * 0.25f + tint * 0.18f +
                hiBoost + grade.curveBlue * 0.25f + hiB) * expGain * contrast * lutB * filmB

            val contrastShift = (-pivot * contrast + pivot) * 255f
            val baseShadow = grade.shadows * 38f + grade.blacks * 34f + grade.hdrDark * 32f + grade.splitBalance * 12f
            val rOff = contrastShift + baseShadow + shR +
                (grade.lift.r * 55f + grade.lift.master * 40f +
                    grade.gamma.r * 35f + grade.gamma.master * 30f +
                    grade.logShadow.r * 38f + grade.logMidtone.r * 28f +
                    grade.offset.r * 60f + grade.offset.master * 45f)
            val gOff = contrastShift + baseShadow + shG +
                (grade.lift.g * 55f + grade.lift.master * 40f +
                    grade.gamma.g * 35f + grade.gamma.master * 30f +
                    grade.logShadow.g * 38f + grade.logMidtone.g * 28f +
                    grade.offset.g * 60f + grade.offset.master * 45f)
            val bOff = contrastShift + baseShadow + shB +
                (grade.lift.b * 55f + grade.lift.master * 40f +
                    grade.gamma.b * 35f + grade.gamma.master * 30f +
                    grade.logShadow.b * 38f + grade.logMidtone.b * 28f +
                    grade.offset.b * 60f + grade.offset.master * 45f)

            result.postConcat(
                ColorMatrix(
                    floatArrayOf(
                        rGain, 0f, 0f, 0f, rOff,
                        0f, gGain, 0f, 0f, gOff,
                        0f, 0f, bGain, 0f, bOff,
                        0f, 0f, 0f, 1f, 0f
                    )
                )
            )
        } else if (extraExposureOffset != 0f || fusion.colorExposureBoost != 0f) {
            val g = 2.0.pow((extraExposureOffset + fusion.colorExposureBoost).toDouble()).toFloat()
            result.postConcat(
                ColorMatrix(
                    floatArrayOf(
                        g, 0f, 0f, 0f, 0f,
                        0f, g, 0f, 0f, 0f,
                        0f, 0f, g, 0f, 0f,
                        0f, 0f, 0f, 1f, 0f
                    )
                )
            )
        }

        // 5. Apply Stacked Effects Color/Creative/Cinematic transforms (Real preview + Media3 export!)
        for (fx in activeEffects) {
            if (!fx.enabled) continue
            val def = EffectsRegistry.findById(fx.effectId) ?: continue
            val k = fx.intensity.coerceIn(0f, 1f)
            when (def.kernel) {
                EffectRenderKernel.BLACK_AND_WHITE -> {
                    result.postConcat(ColorMatrix().apply { setSaturation(1f - k) })
                    val c = 1f + k * 0.25f * fx.param1
                    val s = (-0.5f * c + 0.5f) * 255f
                    result.postConcat(ColorMatrix(floatArrayOf(c, 0f, 0f, 0f, s, 0f, c, 0f, 0f, s, 0f, 0f, c, 0f, s, 0f, 0f, 0f, 1f, 0f)))
                }
                EffectRenderKernel.VINTAGE -> {
                    result.postConcat(ColorMatrix().apply { setSaturation(1f - k * 0.55f) })
                    result.postConcat(
                        ColorMatrix(
                            floatArrayOf(
                                1f + 0.14f * k, 0f, 0f, 0f, 14f * k,
                                0f, 1f + 0.04f * k, 0f, 0f, 6f * k,
                                0f, 0f, 1f - 0.18f * k, 0f, -8f * k,
                                0f, 0f, 0f, 1f, 0f
                            )
                        )
                    )
                }
                EffectRenderKernel.RETRO -> {
                    result.postConcat(
                        ColorMatrix(
                            floatArrayOf(
                                1f + 0.16f * k, 0f, 0f, 0f, 10f * k,
                                0f, 1f - 0.06f * k, 0f, 0f, -4f * k,
                                0f, 0f, 1f + 0.18f * k, 0f, 12f * k,
                                0f, 0f, 0f, 1f, 0f
                            )
                        )
                    )
                }
                EffectRenderKernel.TEAL_AND_ORANGE -> {
                    result.postConcat(
                        ColorMatrix(
                            floatArrayOf(
                                1f + 0.22f * k, 0f, 0f, 0f, 8f * k,
                                0f, 1f + 0.02f * k, 0f, 0f, 4f * k,
                                0f, 0f, 1f + 0.18f * k, 0f, -12f * k,
                                0f, 0f, 0f, 1f, 0f
                            )
                        )
                    )
                }
                EffectRenderKernel.CINEMATIC_COLOR, EffectRenderKernel.CINEMATIC_GLOW -> {
                    val c = 1f + 0.22f * k
                    val s = (-0.5f * c + 0.5f) * 255f
                    result.postConcat(
                        ColorMatrix(
                            floatArrayOf(
                                c * (1f + 0.06f * k), 0f, 0f, 0f, s + 4f * k,
                                0f, c, 0f, 0f, s,
                                0f, 0f, c * (1f + 0.04f * k), 0f, s + 6f * k,
                                0f, 0f, 0f, 1f, 0f
                            )
                        )
                    )
                }
                EffectRenderKernel.WARM_FILM -> {
                    result.postConcat(
                        ColorMatrix(
                            floatArrayOf(
                                1f + 0.18f * k, 0f, 0f, 0f, 10f * k,
                                0f, 1f + 0.06f * k, 0f, 0f, 3f * k,
                                0f, 0f, 1f - 0.16f * k, 0f, -10f * k,
                                0f, 0f, 0f, 1f, 0f
                            )
                        )
                    )
                }
                EffectRenderKernel.COOL_FILM -> {
                    result.postConcat(
                        ColorMatrix(
                            floatArrayOf(
                                1f - 0.14f * k, 0f, 0f, 0f, -8f * k,
                                0f, 1f + 0.04f * k, 0f, 0f, 2f * k,
                                0f, 0f, 1f + 0.22f * k, 0f, 14f * k,
                                0f, 0f, 0f, 1f, 0f
                            )
                        )
                    )
                }
                EffectRenderKernel.NEGATIVE -> {
                    val inv = 1f - 2f * k
                    val off = 255f * k
                    result.postConcat(
                        ColorMatrix(
                            floatArrayOf(
                                inv, 0f, 0f, 0f, off,
                                0f, inv, 0f, 0f, off,
                                0f, 0f, inv, 0f, off,
                                0f, 0f, 0f, 1f, 0f
                            )
                        )
                    )
                }
                EffectRenderKernel.DUOTONE -> {
                    result.postConcat(ColorMatrix().apply { setSaturation(1f - k * 0.85f) })
                    result.postConcat(
                        ColorMatrix(
                            floatArrayOf(
                                1f + 0.32f * k, 0f, 0f, 0f, 18f * k,
                                0f, 1f - 0.24f * k, 0f, 0f, -12f * k,
                                0f, 0f, 1f + 0.24f * k, 0f, 22f * k,
                                0f, 0f, 0f, 1f, 0f
                            )
                        )
                    )
                }
                EffectRenderKernel.CARTOON, EffectRenderKernel.POSTERIZE -> {
                    result.postConcat(ColorMatrix().apply { setSaturation(1f + 0.55f * k) })
                    val c = 1f + 0.45f * k
                    val s = (-0.5f * c + 0.5f) * 255f
                    result.postConcat(ColorMatrix(floatArrayOf(c, 0f, 0f, 0f, s, 0f, c, 0f, 0f, s, 0f, 0f, c, 0f, s, 0f, 0f, 0f, 1f, 0f)))
                }
                EffectRenderKernel.SKETCH -> {
                    result.postConcat(ColorMatrix().apply { setSaturation(1f - k) })
                    val c = 1f + 0.85f * k
                    val s = (-0.42f * c + 0.55f) * 255f
                    result.postConcat(ColorMatrix(floatArrayOf(c, 0f, 0f, 0f, s, 0f, c, 0f, 0f, s, 0f, 0f, c, 0f, s, 0f, 0f, 0f, 1f, 0f)))
                }
                EffectRenderKernel.FLASH -> {
                    val lift = 110f * k
                    result.postConcat(ColorMatrix(floatArrayOf(1f + 0.35f * k, 0f, 0f, 0f, lift, 0f, 1f + 0.35f * k, 0f, 0f, lift, 0f, 0f, 1f + 0.35f * k, 0f, lift, 0f, 0f, 0f, 1f, 0f)))
                }
                EffectRenderKernel.FILM_BURN, EffectRenderKernel.LIGHT_LEAKS, EffectRenderKernel.FILM_HALATION -> {
                    result.postConcat(
                        ColorMatrix(
                            floatArrayOf(
                                1f + 0.28f * k, 0f, 0f, 0f, 24f * k,
                                0f, 1f + 0.08f * k, 0f, 0f, 8f * k,
                                0f, 0f, 1f - 0.1f * k, 0f, 0f,
                                0f, 0f, 0f, 1f, 0f
                            )
                        )
                    )
                }
                EffectRenderKernel.NEON_GLOW, EffectRenderKernel.BLOOM, EffectRenderKernel.GLOW, EffectRenderKernel.SOFT_LIGHT -> {
                    val b = 1f + 0.18f * k
                    result.postConcat(ColorMatrix().apply { setSaturation(1f + 0.25f * k) })
                    result.postConcat(ColorMatrix(floatArrayOf(b, 0f, 0f, 0f, 10f * k, 0f, b, 0f, 0f, 8f * k, 0f, 0f, b, 0f, 12f * k, 0f, 0f, 0f, 1f, 0f)))
                }
                EffectRenderKernel.BLEACH_BYPASS -> {
                    result.postConcat(ColorMatrix().apply { setSaturation(1f - 0.55f * k) })
                    val c = 1f + 0.42f * k
                    val s = (-0.5f * c + 0.5f) * 255f
                    result.postConcat(ColorMatrix(floatArrayOf(c, 0f, 0f, 0f, s, 0f, c, 0f, 0f, s, 0f, 0f, c * 1.04f, 0f, s, 0f, 0f, 0f, 1f, 0f)))
                }
                EffectRenderKernel.HDR_CLARITY, EffectRenderKernel.AI_CINEMA_ENHANCE -> {
                    result.postConcat(ColorMatrix().apply { setSaturation(1f + 0.22f * k) })
                    val c = 1f + 0.26f * k
                    val s = (-0.5f * c + 0.5f) * 255f + 5f * k
                    result.postConcat(ColorMatrix(floatArrayOf(c, 0f, 0f, 0f, s, 0f, c, 0f, 0f, s, 0f, 0f, c, 0f, s, 0f, 0f, 0f, 1f, 0f)))
                }
                EffectRenderKernel.AI_LOW_LIGHT_BOOST -> {
                    val lift = 28f * k
                    val gain = 1f + 0.28f * k
                    result.postConcat(ColorMatrix(floatArrayOf(gain, 0f, 0f, 0f, lift, 0f, gain, 0f, 0f, lift, 0f, 0f, gain * 1.02f, 0f, lift, 0f, 0f, 0f, 1f, 0f)))
                }
                EffectRenderKernel.BEAUTY_SMOOTH, EffectRenderKernel.PORTRAIT_GLOW, EffectRenderKernel.SKIN_TONE_BOOST -> {
                    result.postConcat(ColorMatrix().apply { setSaturation(1f + 0.10f * k) })
                    result.postConcat(
                        ColorMatrix(
                            floatArrayOf(
                                1f + 0.08f * k, 0.02f * k, 0f, 0f, 8f * k,
                                0f, 1f + 0.04f * k, 0f, 0f, 5f * k,
                                0f, 0f, 1f - 0.04f * k, 0f, 2f * k,
                                0f, 0f, 0f, 1f, 0f
                            )
                        )
                    )
                }
                EffectRenderKernel.SUPER8_RETRO -> {
                    result.postConcat(ColorMatrix().apply { setSaturation(1f - 0.28f * k) })
                    result.postConcat(
                        ColorMatrix(
                            floatArrayOf(
                                1f + 0.20f * k, 0f, 0f, 0f, 16f * k,
                                0f, 1f + 0.08f * k, 0f, 0f, 8f * k,
                                0f, 0f, 1f - 0.22f * k, 0f, -10f * k,
                                0f, 0f, 0f, 1f, 0f
                            )
                        )
                    )
                }
                EffectRenderKernel.CRT_MONITOR -> {
                    val c = 1f + 0.18f * k
                    val s = (-0.5f * c + 0.5f) * 255f
                    result.postConcat(
                        ColorMatrix(
                            floatArrayOf(
                                c * 0.96f, 0f, 0f, 0f, s,
                                0f, c * 1.08f, 0f, 0f, s + 4f * k,
                                0f, 0f, c * 1.12f, 0f, s + 6f * k,
                                0f, 0f, 0f, 1f, 0f
                            )
                        )
                    )
                }
                EffectRenderKernel.NEON_OUTLINE, EffectRenderKernel.CYBER_PULSE, EffectRenderKernel.CHROMATIC_PULSE, EffectRenderKernel.PRISM_SHIFT -> {
                    result.postConcat(ColorMatrix().apply { setSaturation(1f + 0.45f * k) })
                    val c = 1f + 0.30f * k
                    val s = (-0.5f * c + 0.5f) * 255f
                    result.postConcat(
                        ColorMatrix(
                            floatArrayOf(
                                c * 1.10f, 0f, 0f, 0f, s + 8f * k,
                                0f, c * 0.95f, 0f, 0f, s,
                                0f, 0f, c * 1.16f, 0f, s + 12f * k,
                                0f, 0f, 0f, 1f, 0f
                            )
                        )
                    )
                }
                EffectRenderKernel.BACKGROUND_DIM, EffectRenderKernel.BACKGROUND_REPLACE -> {
                    val c = 1f + 0.15f * k
                    val s = (-0.5f * c + 0.5f) * 255f - 10f * k
                    result.postConcat(ColorMatrix(floatArrayOf(c, 0f, 0f, 0f, s, 0f, c, 0f, 0f, s, 0f, 0f, c, 0f, s, 0f, 0f, 0f, 1f, 0f)))
                }
                else -> Unit
            }
        }

        return result
    }

    private fun buildHueMatrix(degrees: Float): ColorMatrix {
        val angle = degrees * PI.toFloat() / 180f
        val cosA = cos(angle)
        val sinA = sin(angle)
        val lumR = 0.213f
        val lumG = 0.715f
        val lumB = 0.072f
        return ColorMatrix(
            floatArrayOf(
                lumR + cosA * (1 - lumR) + sinA * (-lumR),
                lumG + cosA * (-lumG) + sinA * (-lumG),
                lumB + cosA * (-lumB) + sinA * (1 - lumB), 0f, 0f,
                lumR + cosA * (-lumR) + sinA * 0.143f,
                lumG + cosA * (1 - lumG) + sinA * 0.140f,
                lumB + cosA * (-lumB) + sinA * (-0.283f), 0f, 0f,
                lumR + cosA * (-lumR) + sinA * (-(1 - lumR)),
                lumG + cosA * (-lumG) + sinA * lumG,
                lumB + cosA * (1 - lumB) + sinA * lumB, 0f, 0f,
                0f, 0f, 0f, 1f, 0f
            )
        )
    }

    fun buildComposeColorFilter(
        grade: ColorGradeState,
        fusion: EvaluatedFusionResult = EvaluatedFusionResult(),
        activeEffects: List<AppliedEffectInstance> = emptyList(),
        extraExposureOffset: Float = 0f
    ): ColorFilter {
        val androidMat = buildAndroidColorMatrix(grade, fusion, activeEffects, extraExposureOffset)
        return ColorFilter.colorMatrix(ComposeColorMatrix(androidMat.array))
    }

    /**
     * Converts 4x5 Android ColorMatrix into a 4x4 column-major OpenGL RGBA matrix for Media3 RgbMatrix!
     */
    fun buildGl4x4Matrix(
        grade: ColorGradeState,
        fusion: EvaluatedFusionResult = EvaluatedFusionResult(),
        activeEffects: List<AppliedEffectInstance> = emptyList(),
        extraExposureOffset: Float = 0f,
        fadeAlpha: Float = 1f,
        dipBlackAlpha: Float = 0f,
        flashWhiteAlpha: Float = 0f,
        warmLeakAlpha: Float = 0f
    ): FloatArray {
        val m = buildAndroidColorMatrix(grade, fusion, activeEffects, extraExposureOffset).array
        val blackMul = (1f - dipBlackAlpha.coerceIn(0f, 1f)) * fadeAlpha.coerceIn(0.05f, 1f)
        val whiteAdd = flashWhiteAlpha.coerceIn(0f, 1f)
        val warmR = warmLeakAlpha.coerceIn(0f, 1f) * 0.65f
        val warmG = warmLeakAlpha.coerceIn(0f, 1f) * 0.24f

        return floatArrayOf(
            m[0] * blackMul, m[5] * blackMul, m[10] * blackMul, 0f,
            m[1] * blackMul, m[6] * blackMul, m[11] * blackMul, 0f,
            m[2] * blackMul, m[7] * blackMul, m[12] * blackMul, 0f,
            (m[4] / 255f) * blackMul + whiteAdd + warmR,
            (m[9] / 255f) * blackMul + whiteAdd + warmG,
            (m[14] / 255f) * blackMul + whiteAdd,
            1f
        )
    }

    suspend fun computeScopesFromBitmap(
        source: Bitmap?,
        grade: ColorGradeState,
        fusion: EvaluatedFusionResult = EvaluatedFusionResult(),
        activeEffects: List<AppliedEffectInstance> = emptyList(),
        timeMs: Long = 0L
    ): ScopeData = withContext(Dispatchers.Default) {
        ColorProcessingEngine.computeAccurateScopes(
            sourceBitmap = source,
            grade = grade,
            fusion = fusion,
            activeEffects = activeEffects,
            timeMs = timeMs
        )
    }

    fun generateCubeLutText(grade: ColorGradeState, title: String = grade.presetName, size: Int = 17): String {
        return CubeLutEngine.exportGradeToCubeText(grade, title, size)
    }

    private fun lerp(a: Float, b: Float, f: Float): Float = a + (b - a) * f
}
