package com.example.model

import com.squareup.moshi.JsonClass
import java.util.UUID

enum class WorkspacePage(val label: String) {
    EDIT("Edit"),
    FUSION("Fusion"),
    COLOR("Color"),
    FAIRLIGHT("Fairlight"),
    DELIVER("Deliver");

    companion object {
        val primaryWorkspaces: List<WorkspacePage> = listOf(EDIT, FUSION, COLOR, FAIRLIGHT)
    }
}

enum class OrientationMode(val label: String) {
    AUTO("Auto"),
    PORTRAIT("Portrait"),
    LANDSCAPE("Landscape")
}

enum class TrackType(val label: String) {
    VIDEO("Video"),
    AUDIO("Audio"),
    IMAGE("Image"),
    TEXT("Text"),
    SUBTITLE("Subtitle"),
    OVERLAY("Overlay"),
    EFFECT("Effects")
}

enum class AspectRatioOption(val label: String, val ratio: Float) {
    LANDSCAPE_16_9("16:9", 16f / 9f),
    PORTRAIT_9_16("9:16", 9f / 16f),
    SQUARE_1_1("1:1", 1f),
    SOCIAL_4_5("4:5", 4f / 5f),
    PORTRAIT_3_4("3:4", 3f / 4f),
    CINEMA_21_9("21:9", 21f / 9f),
    CUSTOM("Custom", 16f / 9f)
}

enum class PreviewFitMode(val label: String) {
    FIT_SCREEN("Fit"),
    FIT_WIDTH("Fit Width"),
    FIT_HEIGHT("Fit Height"),
    ORIGINAL("Original")
}

enum class ResolutionPreset(val label: String, val shortSide: Int) {
    P480("480P", 480),
    P720("720P", 720),
    P1080("1080P", 1080),
    P1440("1440P", 1440),
    UHD_4K("4K", 2160)
}

enum class PreviewQuality(
    val label: String,
    val maxDimension: Int,
    val interactiveScale: Float
) {
    PERFORMANCE("Performance", maxDimension = 480, interactiveScale = 0.50f),
    BALANCED("Balanced", maxDimension = 720, interactiveScale = 0.65f),
    HIGH_QUALITY("High Quality", maxDimension = 1080, interactiveScale = 0.78f),
    FULL_RESOLUTION("Full Resolution", maxDimension = 2160, interactiveScale = 0.88f);

    companion object {
        fun fromLabel(label: String): PreviewQuality = when (label.trim().lowercase()) {
            "performance", "draft" -> PERFORMANCE
            "balanced" -> BALANCED
            "high quality", "high" -> HIGH_QUALITY
            "full resolution", "full" -> FULL_RESOLUTION
            else -> BALANCED
        }
    }
}

enum class BlendModeOption(val label: String) {
    NORMAL("Normal"),
    MULTIPLY("Multiply"),
    SCREEN("Screen"),
    OVERLAY("Overlay"),
    ADD("Add"),
    DARKEN("Darken"),
    LIGHTEN("Lighten"),
    DIFFERENCE("Difference")
}

enum class EasingType(val label: String) {
    LINEAR("Linear"),
    EASE_IN("Ease In"),
    EASE_OUT("Ease Out"),
    EASE_IN_OUT("Ease In-Out"),
    CUBIC_BEZIER("Custom Bezier")
}

enum class TransitionDirection(val label: String) {
    LEFT("Left"),
    RIGHT("Right"),
    UP("Up"),
    DOWN("Down"),
    IN("In"),
    OUT("Out")
}

// Legacy enum retained for backward compatibility with saved projects and templates
enum class TransitionType(val label: String) {
    NONE("None"),
    FADE("Fade"),
    DISSOLVE("Dissolve"),
    ZOOM("Zoom"),
    SLIDE("Slide"),
    BLUR("Blur"),
    SPIN("Spin"),
    WIPE("Wipe"),
    GLITCH("Glitch")
}

// Legacy enum retained for backward compatibility with saved projects
enum class VideoEffectType(val label: String, val category: String) {
    NONE("None", "Basic"),
    GLOW("Glow", "Light"),
    MOTION_BLUR("Motion Blur", "Blur"),
    GAUSSIAN_BLUR("Gaussian Blur", "Blur"),
    FILM_GRAIN("Film Grain", "Cinematic"),
    RGB_SPLIT("RGB Split", "Glitch"),
    VHS("VHS", "Glitch"),
    CHROMATIC_ABERRATION("Chromatic Aberration", "Glitch"),
    VIGNETTE("Vignette", "Cinematic"),
    SHARPEN("Sharpen", "Detail"),
    CINEMATIC_LOOK("Cinematic Look", "Cinematic")
}

enum class TextAnimationPreset(val label: String) {
    NONE("None"),
    FADE("Fade In"),
    TYPEWRITER("Typewriter"),
    POP("Pop Scale"),
    SLIDE_UP("Slide Up"),
    NEON_GLOW("Neon Pulse"),
    GLITCH("Glitch")
}

enum class FusionNodeType(val label: String, val category: String, val maxInputs: Int = 1) {
    // Media
    MEDIA_IN("Media In", "Media", 0),
    MEDIA_OUT("Media Out", "Media", 1),
    IMAGE_SOURCE("Image Source", "Media", 0),
    VIDEO_SOURCE("Video Source", "Media", 0),
    // Compositing
    MERGE("Merge", "Compositing", 3),
    BACKGROUND("Background", "Compositing", 0),
    TRANSFORM("Transform", "Compositing", 2),
    COMPOSITE("Composite", "Compositing", 3),
    MATTE_CONTROL("Matte Control", "Compositing", 2),
    RESIZE("Resize", "Compositing", 1),
    // Color
    COLOR_CORRECTOR("Color Corrector", "Color", 2),
    BRIGHTNESS_CONTRAST("Brightness / Contrast", "Color", 2),
    HUE_SATURATION("Hue / Saturation", "Color", 2),
    COLOR_BALANCE("Color Balance", "Color", 2),
    LUT("LUT", "Color", 1),
    // Blur
    BLUR("Blur", "Blur", 2),
    GAUSSIAN_BLUR("Gaussian Blur", "Blur", 2),
    DIRECTIONAL_BLUR("Directional Blur", "Blur", 2),
    RADIAL_BLUR("Radial Blur", "Blur", 2),
    MOTION_BLUR("Motion Blur", "Blur", 2),
    // Masks
    MASK("Mask", "Masks", 1),
    RECTANGLE_MASK("Rectangle Mask", "Masks", 1),
    ELLIPSE_MASK("Ellipse Mask", "Masks", 1),
    POLYGON_MASK("Polygon Mask", "Masks", 1),
    BEZIER_MASK("Bezier Mask", "Masks", 1),
    PAINT_MASK("Paint Mask", "Masks", 1),
    // Text
    TEXT("Text", "Text", 0),
    TEXT_PLUS("Text+", "Text", 0),
    TEXT_TRANSFORM("Text Transform", "Text", 1),
    // Keying & Segmentation
    CHROMA_KEY("Chroma Key", "Keying", 2),
    LUMA_KEY("Luma Key", "Keying", 2),
    DELTA_KEYER("Delta Keyer", "Keying", 2),
    MAGIC_MASK("Magic Mask", "Masks", 1),
    TRACKER("Planar Tracker", "Tracking", 1),
    // Effects
    GLOW("Glow", "Effects", 2),
    FILM_GRAIN("Film Grain", "Effects", 1),
    SHARPEN("Sharpen", "Effects", 1),
    DISTORTION("Distortion", "Effects", 1),
    LENS_FLARE("Lens Flare", "Effects", 1),
    DISPLACEMENT("Displacement", "Effects", 2)
}

enum class ViewerToolMode(val label: String, val shortLabel: String, val hint: String) {
    SELECT("Select", "Select", "Tap to select clip/layer or pan/zoom preview"),
    TRANSFORM("Transform", "Trans.", "Drag to move, corner handles to scale, top knob to rotate"),
    CROP("Crop", "Crop", "Drag crop boundaries or corners to reframe"),
    QUALIFIER("Qualifier", "Qual.", "Tap preview to sample HSL color; +Add / -Sub refine"),
    MAGIC_MASK("Magic Mask", "Magic", "Paint foreground (+) or background (-) to segment subject"),
    DELTA_KEYER("Delta Keyer", "Keyer", "Tap green/blue screen on preview to sample & key"),
    POWER_WINDOW("Power Window", "Window", "Drag shape handles, rotate, feather, or edit polygon"),
    TRACKER("Tracker", "Track", "Place tracking target on subject & track motion across frames"),
    BRUSH_MASK("Brush Mask", "Brush", "Paint custom matte mask directly on video preview"),
    OBJECT_SELECTION("Object Select", "Object", "Tap or scribble on any object/person to isolate")
}

enum class ScopeMode(val label: String) {
    RGB_PARADE("Parade"),
    WAVEFORM("Waveform"),
    LUMA_WAVEFORM("Luma"),
    HISTOGRAM("Histogram"),
    VECTORSCOPE("Vectorscope")
}

enum class ColorCompareMode(val label: String) {
    OFF("Graded"),
    BEFORE_AFTER("Original"),
    SPLIT_SCREEN("Split Wipe")
}

enum class PowerWindowType(val label: String) {
    NONE("Off"),
    CIRCLE("Circle"),
    RECTANGLE("Rectangle"),
    LINEAR("Linear Grad"),
    POLYGON("Polygon"),
    CUSTOM_MASK("Custom Mask")
}

enum class CurveChannelType(val label: String, val shortLabel: String, val isDeltaCurve: Boolean = false) {
    MASTER_RGB("Master RGB", "RGB", false),
    RED("Red Curve", "R", false),
    GREEN("Green Curve", "G", false),
    BLUE("Blue Curve", "B", false),
    HUE_VS_HUE("Hue vs Hue", "HvH", true),
    HUE_VS_SAT("Hue vs Sat", "HvS", true),
    HUE_VS_LUM("Hue vs Lum", "HvL", true),
    LUM_VS_SAT("Lum vs Sat", "LvS", true),
    LUM_VS_HUE("Lum vs Hue", "LvH", true)
}

enum class ColorNodeCategory(val label: String) {
    SERIAL("Serial"),
    PARALLEL("Parallel"),
    LAYER("Layer"),
    COLOR("Color"),
    MASK("Mask"),
    EFFECT("Effect"),
    UTILITY("Utility")
}

enum class ColorNodeType(
    val label: String,
    val shortTag: String,
    val category: ColorNodeCategory = ColorNodeCategory.COLOR
) {
    // SERIAL
    SERIAL("Serial Node", "SER", ColorNodeCategory.SERIAL),
    // PARALLEL
    PARALLEL("Parallel Node", "PAR", ColorNodeCategory.PARALLEL),
    PARALLEL_MIXER("Parallel Mixer", "PMX", ColorNodeCategory.PARALLEL),
    // LAYER
    LAYER_MIXER("Layer Mixer", "LMX", ColorNodeCategory.LAYER),
    LAYER("Layer Node", "LYR", ColorNodeCategory.LAYER),
    // COLOR
    CORRECTOR("Corrector Node", "COR", ColorNodeCategory.COLOR),
    RGB_CURVES("RGB Curves Node", "CRV", ColorNodeCategory.COLOR),
    HDR("HDR Node", "HDR", ColorNodeCategory.COLOR),
    COLOR_BALANCE("Color Balance Node", "BAL", ColorNodeCategory.COLOR),
    LUT("LUT Node", "LUT", ColorNodeCategory.COLOR),
    COLOR_SPACE_TRANSFORM("Color Space Transform", "CST", ColorNodeCategory.COLOR),
    // MASK & KEYING
    QUALIFIER("Qualifier Node", "HSL", ColorNodeCategory.MASK),
    MAGIC_MASK("Magic Mask Node", "MSK", ColorNodeCategory.MASK),
    DELTA_KEYER("Delta Keyer Node", "KEY", ColorNodeCategory.MASK),
    RECTANGLE_MASK("Rectangle Mask", "RMK", ColorNodeCategory.MASK),
    CIRCLE_MASK("Circle Mask", "CMK", ColorNodeCategory.MASK),
    POLYGON_MASK("Polygon Mask", "PMK", ColorNodeCategory.MASK),
    GRADIENT_MASK("Gradient Mask", "GMK", ColorNodeCategory.MASK),
    // EFFECT
    BLUR("Blur Node", "BLR", ColorNodeCategory.EFFECT),
    SHARPEN("Sharpen Node", "SHP", ColorNodeCategory.EFFECT),
    GLOW("Glow Node", "GLW", ColorNodeCategory.EFFECT),
    NOISE_REDUCTION("Noise Reduction Node", "DNR", ColorNodeCategory.EFFECT),
    // UTILITY / TRANSFORM / TRACKING
    TRANSFORM("Transform Node", "XFM", ColorNodeCategory.UTILITY),
    TRACKER("Tracker Node", "TRK", ColorNodeCategory.UTILITY),
    ALPHA_OUTPUT("Alpha Output", "ALP", ColorNodeCategory.UTILITY)
}

enum class QualifierSelectionMode(val label: String) {
    REPLACE("Pick"),
    ADD("+ Add"),
    SUBTRACT("- Sub")
}

@JsonClass(generateAdapter = true)
data class Keyframe(
    val id: String = UUID.randomUUID().toString(),
    val timeMs: Long = 0L,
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
    val maskFeather: Float = 0.3f,
    val easing: String = EasingType.EASE_IN_OUT.name,
    val bezierX1: Float = 0.42f,
    val bezierY1: Float = 0.0f,
    val bezierX2: Float = 0.58f,
    val bezierY2: Float = 1.0f
)

@JsonClass(generateAdapter = true)
data class AppliedEffectInstance(
    val id: String = UUID.randomUUID().toString(),
    val effectId: String = "",
    val name: String = "",
    val category: String = "CINEMATIC",
    val enabled: Boolean = true,
    val intensity: Float = 0.65f,
    val param1: Float = 0.5f,
    val param2: Float = 0.5f,
    val param3: Float = 0.5f,
    val keyframes: List<Keyframe> = emptyList()
)

@JsonClass(generateAdapter = true)
data class CustomTransitionPreset(
    val id: String = UUID.randomUUID().toString(),
    val name: String = "Custom Preset",
    val transitionId: String = "cross_dissolve",
    val durationMs: Long = 600L,
    val direction: String = TransitionDirection.LEFT.name,
    val intensity: Float = 0.85f
)

@JsonClass(generateAdapter = true)
data class TextStyleData(
    val content: String = "RK DaVinci Title",
    val presetName: String = "Title",
    val fontName: String = "Space Grotesk",
    val fontSizeSp: Float = 28f,
    val bold: Boolean = true,
    val colorArgb: Long = 0xFFFFFFFFL,
    val strokeColorArgb: Long = 0xFF080808L,
    val strokeWidth: Float = 2f,
    val shadowRadius: Float = 8f,
    val backgroundArgb: Long = 0x00000000L,
    val alignment: String = "CENTER",
    val letterSpacing: Float = 0f,
    val lineSpacing: Float = 1.2f,
    val animation: String = TextAnimationPreset.FADE.name
)

@JsonClass(generateAdapter = true)
data class AudioVolumePoint(
    val timeMs: Long = 0L,
    val volume: Float = 1f
)

@JsonClass(generateAdapter = true)
data class AudioSettingsData(
    val volume: Float = 1f,
    val gainDb: Float = 0f,
    val fadeInMs: Long = 0L,
    val fadeOutMs: Long = 0L,
    val noiseReduction: Float = 0f,
    val duckingEnabled: Boolean = false,
    val eqBassDb: Float = 0f,
    val eqMidDb: Float = 0f,
    val eqTrebleDb: Float = 0f,
    // 5-Band Graphic EQ (60Hz, 230Hz, 910Hz, 3.6kHz, 14kHz) in dB (-12..+12)
    val eq5BandDb: List<Float> = listOf(0f, 0f, 0f, 0f, 0f),
    // Parametric EQ Bell Band
    val parametricFreqHz: Float = 1000f,
    val parametricGainDb: Float = 0f,
    val parametricQ: Float = 1.4f,
    // Dynamics
    val compressorThresholdDb: Float = -18f,
    val compressorRatio: Float = 1.0f,
    val limiterCeilingDb: Float = -1f,
    val noiseGateThresholdDb: Float = -60f,
    val deEsserAmount: Float = 0f,
    // Creative Time/Modulation/Spatial Effects
    val reverbMix: Float = 0f,
    val delayMix: Float = 0f,
    val delayTimeMs: Int = 240,
    val chorusMix: Float = 0f,
    val flangerMix: Float = 0f,
    val distortionAmount: Float = 0f,
    val stereoWidth: Float = 1f,
    val voiceIsolation: Float = 0f,
    // Normalization & Signal Analysis Metadata
    val targetLufs: Float = -14f,
    val normalizedGainDb: Float = 0f,
    val measuredLufs: Float = -18f,
    val peakDb: Float = -6f,
    val detectedBpm: Float = 0f,
    val clippingCount: Int = 0,
    val silenceRegionCount: Int = 0,
    // Music & Loop Controls
    val loopEnabled: Boolean = false,
    val loopCount: Int = 2,
    val tempoScale: Float = 1f,
    val volumeAutomation: List<AudioVolumePoint> = emptyList(),
    // Stereo & Sync
    val stereoPan: Float = 0f,
    val audioSyncOffsetMs: Long = 0L,
    val beatMarkersMs: List<Long> = emptyList(),
    val waveformPeaks: List<Float> = emptyList()
)

@JsonClass(generateAdapter = true)
data class MasterAudioBusState(
    val masterVolume: Float = 1f,
    val masterGainDb: Float = 0f,
    val masterPan: Float = 0f,
    val masterMuted: Boolean = false,
    val limiterCeilingDb: Float = -0.5f,
    val dialogueBusVolume: Float = 1f,
    val musicBusVolume: Float = 0.85f,
    val sfxBusVolume: Float = 1f,
    val autoDuckDepthDb: Float = -10f
)

@JsonClass(generateAdapter = true)
data class TimelineMarker(
    val id: String = UUID.randomUUID().toString(),
    val timeMs: Long = 0L,
    val label: String = "Marker",
    val colorArgb: Long = 0xFFFFD54FL
)

@JsonClass(generateAdapter = true)
data class TimelineClip(
    val id: String = UUID.randomUUID().toString(),
    val trackId: String = "",
    val trackType: String = TrackType.VIDEO.name,
    val title: String = "Clip",
    val mediaPath: String = "",
    val isImage: Boolean = false,
    val startMs: Long = 0L,
    val durationMs: Long = 5000L,
    val sourceTrimStartMs: Long = 0L,
    val sourceDurationMs: Long = 5000L,
    val speed: Float = 1f,
    val reversed: Boolean = false,
    val frozen: Boolean = false,
    val opacity: Float = 1f,
    val scale: Float = 1f,
    val scaleX: Float = 1f,
    val scaleY: Float = 1f,
    val offsetX: Float = 0f,
    val offsetY: Float = 0f,
    val rotationDeg: Float = 0f,
    val flipH: Boolean = false,
    val flipV: Boolean = false,
    val blendMode: String = BlendModeOption.NORMAL.name,
    val cropLeft: Float = 0f,
    val cropTop: Float = 0f,
    val cropRight: Float = 1f,
    val cropBottom: Float = 1f,
    val transitionIn: String = TransitionType.NONE.name,
    val transitionId: String = "none",
    val transitionDirection: String = TransitionDirection.LEFT.name,
    val transitionIntensity: Float = 1f,
    val transitionDurationMs: Long = 500L,
    val effectType: String = VideoEffectType.NONE.name,
    val effectIntensity: Float = 0.5f,
    val effectsStack: List<AppliedEffectInstance> = emptyList(),
    val stickerIcon: String = "",
    val textStyle: TextStyleData? = null,
    val audio: AudioSettingsData = AudioSettingsData(),
    val keyframes: List<Keyframe> = emptyList(),
    val thumbnailPaths: List<String> = emptyList(),
    val clipColorGrade: ColorGradeState? = null,
    val groupId: String? = null,
    val audioLinked: Boolean = true,
    val stabilizationStrength: Float = 0f,
    val proxyPath: String = ""
) {
    val endMs: Long get() = startMs + durationMs
}

@JsonClass(generateAdapter = true)
data class TimelineTrack(
    val id: String = UUID.randomUUID().toString(),
    val name: String = "Video 1",
    val type: String = TrackType.VIDEO.name,
    val visible: Boolean = true,
    val locked: Boolean = false,
    val muted: Boolean = false,
    val solo: Boolean = false,
    val groupName: String = "",
    val busRoute: String = "Master", // Master, Dialogue, Music, SFX
    val volume: Float = 1f,
    val pan: Float = 0f,
    val gainDb: Float = 0f,
    val heightDp: Float = 52f,
    val orderIndex: Int = 0
)

@JsonClass(generateAdapter = true)
data class ColorWheelValue(
    val r: Float = 0f,
    val g: Float = 0f,
    val b: Float = 0f,
    val master: Float = 0f
)

@JsonClass(generateAdapter = true)
data class CurvePoint(
    val x: Float = 0f,
    val y: Float = 0f
)

fun defaultIdentityCurve(): List<CurvePoint> = listOf(CurvePoint(0f, 0f), CurvePoint(1f, 1f))
fun defaultFlatDeltaCurve(): List<CurvePoint> = listOf(CurvePoint(0f, 0.5f), CurvePoint(0.5f, 0.5f), CurvePoint(1f, 0.5f))

@JsonClass(generateAdapter = true)
data class CurvesState(
    val masterRgb: List<CurvePoint> = defaultIdentityCurve(),
    val red: List<CurvePoint> = defaultIdentityCurve(),
    val green: List<CurvePoint> = defaultIdentityCurve(),
    val blue: List<CurvePoint> = defaultIdentityCurve(),
    val hueVsHue: List<CurvePoint> = defaultFlatDeltaCurve(),
    val hueVsSat: List<CurvePoint> = defaultFlatDeltaCurve(),
    val hueVsLum: List<CurvePoint> = defaultFlatDeltaCurve(),
    val lumVsSat: List<CurvePoint> = defaultFlatDeltaCurve(),
    val lumVsHue: List<CurvePoint> = defaultFlatDeltaCurve()
) {
    fun pointsFor(channel: CurveChannelType): List<CurvePoint> = when (channel) {
        CurveChannelType.MASTER_RGB -> masterRgb
        CurveChannelType.RED -> red
        CurveChannelType.GREEN -> green
        CurveChannelType.BLUE -> blue
        CurveChannelType.HUE_VS_HUE -> hueVsHue
        CurveChannelType.HUE_VS_SAT -> hueVsSat
        CurveChannelType.HUE_VS_LUM -> hueVsLum
        CurveChannelType.LUM_VS_SAT -> lumVsSat
        CurveChannelType.LUM_VS_HUE -> lumVsHue
    }

    fun withPoints(channel: CurveChannelType, points: List<CurvePoint>): CurvesState {
        val sorted = points.sortedBy { it.x }
        return when (channel) {
            CurveChannelType.MASTER_RGB -> copy(masterRgb = sorted)
            CurveChannelType.RED -> copy(red = sorted)
            CurveChannelType.GREEN -> copy(green = sorted)
            CurveChannelType.BLUE -> copy(blue = sorted)
            CurveChannelType.HUE_VS_HUE -> copy(hueVsHue = sorted)
            CurveChannelType.HUE_VS_SAT -> copy(hueVsSat = sorted)
            CurveChannelType.HUE_VS_LUM -> copy(hueVsLum = sorted)
            CurveChannelType.LUM_VS_SAT -> copy(lumVsSat = sorted)
            CurveChannelType.LUM_VS_HUE -> copy(lumVsHue = sorted)
        }
    }

    fun resetChannel(channel: CurveChannelType): CurvesState = withPoints(
        channel,
        if (channel.isDeltaCurve) defaultFlatDeltaCurve() else defaultIdentityCurve()
    )
}

@JsonClass(generateAdapter = true)
data class LogWheelsState(
    val shadow: ColorWheelValue = ColorWheelValue(),
    val midtone: ColorWheelValue = ColorWheelValue(),
    val highlight: ColorWheelValue = ColorWheelValue(),
    val exposure: Float = 0f,
    val saturation: Float = 1f,
    val shadowRange: Float = 0.34f,
    val highlightRange: Float = 0.66f
)

@JsonClass(generateAdapter = true)
data class HdrZoneValue(
    val r: Float = 0f,
    val g: Float = 0f,
    val b: Float = 0f,
    val exposure: Float = 0f,
    val temperature: Float = 0f,
    val saturation: Float = 1f,
    val rangeMin: Float = 0f,
    val rangeMax: Float = 1f
)

@JsonClass(generateAdapter = true)
data class HdrZonesState(
    val black: HdrZoneValue = HdrZoneValue(rangeMin = 0.00f, rangeMax = 0.14f),
    val dark: HdrZoneValue = HdrZoneValue(rangeMin = 0.08f, rangeMax = 0.30f),
    val shadow: HdrZoneValue = HdrZoneValue(rangeMin = 0.22f, rangeMax = 0.50f),
    val light: HdrZoneValue = HdrZoneValue(rangeMin = 0.48f, rangeMax = 0.74f),
    val highlight: HdrZoneValue = HdrZoneValue(rangeMin = 0.68f, rangeMax = 0.90f),
    val specular: HdrZoneValue = HdrZoneValue(rangeMin = 0.84f, rangeMax = 1.00f)
)

@JsonClass(generateAdapter = true)
data class QualifierSelectionRange(
    val hueCenter: Float = 0f,
    val hueWidth: Float = 24f,
    val satMin: Float = 0.15f,
    val satMax: Float = 1f,
    val lumMin: Float = 0.10f,
    val lumMax: Float = 0.95f,
    val subtract: Boolean = false
)

@JsonClass(generateAdapter = true)
data class HslQualifierState(
    val enabled: Boolean = false,
    val hueCenter: Float = 20f,
    val hueWidth: Float = 36f,
    val hueSoftness: Float = 12f,
    val satMin: Float = 0.15f,
    val satMax: Float = 1.0f,
    val satSoftness: Float = 0.08f,
    val lumMin: Float = 0.12f,
    val lumMax: Float = 0.95f,
    val lumSoftness: Float = 0.08f,
    val selectionMode: String = QualifierSelectionMode.REPLACE.name,
    val extraRanges: List<QualifierSelectionRange> = emptyList(),
    val showMattePreview: Boolean = false,
    val denoise: Float = 0f,
    val blur: Float = 0f,
    val cleanBlack: Float = 0f,
    val cleanWhite: Float = 0f,
    val edgeSoftness: Float = 0.15f,
    // Secondary grade applied inside qualified matte
    val hueShift: Float = 0f,
    val satAdjust: Float = 0f,
    val lumAdjust: Float = 0f,
    val tempAdjust: Float = 0f,
    val tintAdjust: Float = 0f,
    val gainR: Float = 0f,
    val gainG: Float = 0f,
    val gainB: Float = 0f
)

@JsonClass(generateAdapter = true)
data class PowerWindowPoint(
    val x: Float = 0.5f,
    val y: Float = 0.5f
)

@JsonClass(generateAdapter = true)
data class PowerWindowKeyframe(
    val timeMs: Long = 0L,
    val centerX: Float = 0.5f,
    val centerY: Float = 0.5f,
    val width: Float = 0.45f,
    val height: Float = 0.45f,
    val rotationDeg: Float = 0f
)

@JsonClass(generateAdapter = true)
data class PowerWindowState(
    val type: String = PowerWindowType.NONE.name,
    val centerX: Float = 0.5f,
    val centerY: Float = 0.5f,
    val width: Float = 0.45f,
    val height: Float = 0.45f,
    val rotationDeg: Float = 0f,
    val feather: Float = 0.25f,
    val invert: Boolean = false,
    val exposure: Float = 0.35f,
    val contrast: Float = 1.0f,
    val saturation: Float = 1.0f,
    val temperature: Float = 0f,
    val polygonPoints: List<PowerWindowPoint> = listOf(
        PowerWindowPoint(0.50f, 0.22f),
        PowerWindowPoint(0.76f, 0.46f),
        PowerWindowPoint(0.66f, 0.78f),
        PowerWindowPoint(0.34f, 0.78f),
        PowerWindowPoint(0.24f, 0.46f)
    ),
    val trackingEnabled: Boolean = false,
    val keyframes: List<PowerWindowKeyframe> = emptyList()
)

@JsonClass(generateAdapter = true)
data class DeltaKeyerState(
    val enabled: Boolean = false,
    val preset: String = "Green Screen", // Green Screen, Blue Screen, Custom
    val keyColorR: Float = 0.08f,
    val keyColorG: Float = 0.72f,
    val keyColorB: Float = 0.16f,
    val threshold: Float = 0.36f,
    val softness: Float = 0.14f,
    val spillSuppression: Float = 0.55f,
    val despill: Float = 0.45f,
    val edgeRefinement: Float = 0.0f, // -0.5 shrink .. +0.5 grow
    val cleanBlack: Float = 0.08f,
    val cleanWhite: Float = 0.08f,
    val foregroundGain: Float = 1.0f,
    val backgroundGain: Float = 1.0f,
    val mattePreview: Boolean = false,
    val bgReplaceMode: String = "Studio Dark", // Transparent, Solid Color, Blur BG, Studio Dark
    val bgColorR: Float = 0.05f,
    val bgColorG: Float = 0.06f,
    val bgColorB: Float = 0.09f,
    val sampledU: Float = 0.5f,
    val sampledV: Float = 0.5f,
    val hasSampledPoint: Boolean = false
)

@JsonClass(generateAdapter = true)
data class MaskBrushStroke(
    val id: String = UUID.randomUUID().toString(),
    val points: List<PowerWindowPoint> = emptyList(),
    val isForeground: Boolean = true,
    val radius: Float = 0.045f
)

@JsonClass(generateAdapter = true)
data class MagicMaskState(
    val enabled: Boolean = false,
    val targetMode: String = "Person", // Person, Object, Brush
    val strokes: List<MaskBrushStroke> = emptyList(),
    val feather: Float = 0.18f,
    val edgeRefine: Float = 0.35f,
    val invert: Boolean = false,
    val showOverlay: Boolean = true,
    val isolateSubject: Boolean = true,
    val backgroundDim: Float = 0.75f, // 0..1 background removal/dimming strength
    val trackingEnabled: Boolean = false,
    val trackedCenterX: Float = 0.5f,
    val trackedCenterY: Float = 0.5f,
    val trackedVelocityX: Float = 0f,
    val trackedVelocityY: Float = 0f,
    val maskCoverageRatio: Float = 0f,
    val matteVersion: Int = 0
)

@JsonClass(generateAdapter = true)
data class TrackerPointState(
    val enabled: Boolean = false,
    val isTracking: Boolean = false,
    val anchorU: Float = 0.5f,
    val anchorV: Float = 0.5f,
    val boxRadius: Float = 0.09f,
    val confidence: Float = 1f,
    val attachToPowerWindow: Boolean = true,
    val attachToMagicMask: Boolean = true,
    val keyframes: List<PowerWindowKeyframe> = emptyList()
)

@JsonClass(generateAdapter = true)
data class ColorNodeConnection(
    val id: String = UUID.randomUUID().toString(),
    val fromNodeId: String = "",
    val toNodeId: String = "",
    val inputIndex: Int = 0
)

@JsonClass(generateAdapter = true)
data class ColorCorrectionNode(
    val id: String = UUID.randomUUID().toString(),
    val label: String = "Primary",
    val enabled: Boolean = true,
    val parallel: Boolean = false,
    val nodeType: String = ColorNodeType.SERIAL.name,
    val groupName: String = "",
    val posX: Float = 0f,
    val posY: Float = 0f,
    val exposure: Float = 0f,
    val contrast: Float = 1f,
    val pivot: Float = 0.5f,
    val saturation: Float = 1f,
    val temperature: Float = 0f,
    val tint: Float = 0f,
    val lift: ColorWheelValue = ColorWheelValue(),
    val gamma: ColorWheelValue = ColorWheelValue(),
    val gain: ColorWheelValue = ColorWheelValue(),
    val offset: ColorWheelValue = ColorWheelValue(),
    val blurAmount: Float = 0f,
    val sharpenAmount: Float = 0f,
    val lutName: String = "",
    val lutFilePath: String = "",
    val lutIntensity: Float = 1f,
    val sourceColorSpace: String = "Rec.709",
    val targetColorSpace: String = "Rec.709",
    val alphaGain: Float = 1f,
    val mixAmount: Float = 1f,
    val curveMidBoost: Float = 0f,
    val hdrZoneBoost: Float = 0f,
    val glowAmount: Float = 0f,
    val noiseReduction: Float = 0f,
    val maskCenterX: Float = 0.5f,
    val maskCenterY: Float = 0.5f,
    val maskRadius: Float = 0.35f,
    val maskFeather: Float = 0.2f,
    val maskInvert: Boolean = false,
    val balanceShadows: Float = 0f,
    val balanceMidtones: Float = 0f,
    val balanceHighlights: Float = 0f
)

@JsonClass(generateAdapter = true)
data class SavedColorGradePreset(
    val id: String = UUID.randomUUID().toString(),
    val name: String = "Custom Look",
    val grade: ColorGradeState = ColorGradeState()
)

@JsonClass(generateAdapter = true)
data class ColorGradeState(
    val presetName: String = "Neutral",
    val bypassAll: Boolean = false,
    // Primary Wheels
    val lift: ColorWheelValue = ColorWheelValue(),
    val gamma: ColorWheelValue = ColorWheelValue(),
    val gain: ColorWheelValue = ColorWheelValue(),
    val offset: ColorWheelValue = ColorWheelValue(),
    // Log Wheels (legacy + full LogWheelsState)
    val logShadow: ColorWheelValue = ColorWheelValue(),
    val logMidtone: ColorWheelValue = ColorWheelValue(),
    val logHighlight: ColorWheelValue = ColorWheelValue(),
    val logState: LogWheelsState = LogWheelsState(),
    // HDR Wheels (legacy + full 6-zone HdrZonesState)
    val hdrDark: Float = 0f,
    val hdrLight: Float = 0f,
    val hdrSpecular: Float = 0f,
    val hdrState: HdrZonesState = HdrZonesState(),
    // Primaries & Balance
    val exposure: Float = 0f,
    val contrast: Float = 1f,
    val pivot: Float = 0.5f,
    val saturation: Float = 1f,
    val temperature: Float = 0f,
    val tint: Float = 0f,
    val highlights: Float = 0f,
    val shadows: Float = 0f,
    val whites: Float = 0f,
    val blacks: Float = 0f,
    val balanceR: Float = 0f,
    val balanceG: Float = 0f,
    val balanceB: Float = 0f,
    // Curves & Color Warper (legacy scalars + full 9-curve multi-point CurvesState)
    val curveLuma: Float = 0f,
    val curveRed: Float = 0f,
    val curveGreen: Float = 0f,
    val curveBlue: Float = 0f,
    val hueShift: Float = 0f,
    val hueSatBoost: Float = 0f,
    val hueLumBoost: Float = 0f,
    val lumVsSat: Float = 0f,
    val satVsSat: Float = 0f,
    val curves: CurvesState = CurvesState(),
    // Split Toning
    val splitHighlightHue: Float = 35f,
    val splitHighlightSat: Float = 0f,
    val splitShadowHue: Float = 210f,
    val splitShadowSat: Float = 0f,
    val splitBalance: Float = 0f,
    // Secondary: HSL Qualifier (legacy + full HslQualifierState)
    val qualifierEnabled: Boolean = false,
    val qualifierHueCenter: Float = 15f,
    val qualifierHueWidth: Float = 30f,
    val qualifierSatMin: Float = 0.2f,
    val qualifierLumMin: Float = 0.15f,
    val qualifierSatAdjust: Float = 0f,
    val qualifier: HslQualifierState = HslQualifierState(),
    // Secondary: Power Windows (legacy + full PowerWindowState)
    val powerWindowType: String = PowerWindowType.NONE.name,
    val powerWindowCenterX: Float = 0.5f,
    val powerWindowCenterY: Float = 0.5f,
    val powerWindowRadius: Float = 0.45f,
    val powerWindowFeather: Float = 0.35f,
    val powerWindowInvert: Boolean = false,
    val powerWindowExposure: Float = 0.35f,
    val powerWindowTracking: Boolean = false,
    val powerWindow: PowerWindowState = PowerWindowState(),
    // Film Emulation & Color Space
    val filmEmulation: String = "None",
    val colorSpace: String = "Rec.709",
    // LUTs (built-in 3D LUT or imported .cube file)
    val lutName: String = "",
    val lutFilePath: String = "",
    val lutIntensity: Float = 0.8f,
    val lutRScale: Float = 1f,
    val lutGScale: Float = 1f,
    val lutBScale: Float = 1f,
    // Interactive Keying, Magic Mask Segmentation & Planar Tracker
    val deltaKeyer: DeltaKeyerState = DeltaKeyerState(),
    val magicMask: MagicMaskState = MagicMaskState(),
    val tracker: TrackerPointState = TrackerPointState(),
    // Node-based Color Correction DAG
    val colorNodes: List<ColorCorrectionNode> = defaultColorNodes(),
    val colorNodeConnections: List<ColorNodeConnection> = defaultColorNodeConnections(),
    val activeNodeId: String = "cn_base"
)

fun defaultColorNodes(): List<ColorCorrectionNode> = listOf(
    ColorCorrectionNode(id = "cn_base", label = "01 Base Balance", nodeType = ColorNodeType.CORRECTOR.name, enabled = true, posX = 24f, posY = 80f),
    ColorCorrectionNode(id = "cn_look", label = "02 Creative Look", nodeType = ColorNodeType.SERIAL.name, enabled = true, posX = 190f, posY = 80f),
    ColorCorrectionNode(id = "cn_finish", label = "03 Output Trim", nodeType = ColorNodeType.SERIAL.name, enabled = true, posX = 356f, posY = 80f)
)

fun defaultColorNodeConnections(): List<ColorNodeConnection> = listOf(
    ColorNodeConnection(id = "cnc_1", fromNodeId = "cn_base", toNodeId = "cn_look"),
    ColorNodeConnection(id = "cnc_2", fromNodeId = "cn_look", toNodeId = "cn_finish")
)

@JsonClass(generateAdapter = true)
data class FusionNode(
    val id: String = UUID.randomUUID().toString(),
    val type: String = FusionNodeType.MEDIA_IN.name,
    val label: String = "Media In",
    val x: Float = 80f,
    val y: Float = 120f,
    val enabled: Boolean = true,
    val param1: Float = 0.5f,
    val param2: Float = 0f,
    val param3: Float = 0f,
    val param4: Float = 0f,
    val param5: Float = 0f,
    val blendMode: String = BlendModeOption.NORMAL.name,
    val invertMask: Boolean = false,
    val textValue: String = "FUSION FX",
    val colorArgb: Long = 0xFFFF003CL,
    val viewerChannel: Int = 0, // 0 = None, 1 = Viewer 1, 2 = Viewer 2
    val keyframes: List<Keyframe> = emptyList(),
    val groupName: String = "",
    val comment: String = "",
    val collapsed: Boolean = false
)

@JsonClass(generateAdapter = true)
data class FusionConnection(
    val id: String = UUID.randomUUID().toString(),
    val fromNodeId: String = "",
    val toNodeId: String = "",
    val toInputSlot: String = "Input" // Input, Background, Foreground, Mask
)

@JsonClass(generateAdapter = true)
data class FusionGraphState(
    val nodes: List<FusionNode> = defaultFusionNodes(),
    val connections: List<FusionConnection> = defaultFusionConnections()
)

fun defaultFusionNodes(): List<FusionNode> {
    val inId = "node_media_in"
    val ccId = "node_cc_1"
    val outId = "node_media_out"
    return listOf(
        FusionNode(id = inId, type = FusionNodeType.MEDIA_IN.name, label = "Media In", x = 40f, y = 120f, param1 = 1f, viewerChannel = 1),
        FusionNode(id = ccId, type = FusionNodeType.COLOR_CORRECTOR.name, label = "Color Corrector", x = 250f, y = 120f, param1 = 0.5f, param2 = 0f),
        FusionNode(id = outId, type = FusionNodeType.MEDIA_OUT.name, label = "Media Out", x = 470f, y = 120f, param1 = 1f, viewerChannel = 2)
    )
}

fun defaultFusionConnections(): List<FusionConnection> = listOf(
    FusionConnection(id = "conn_1", fromNodeId = "node_media_in", toNodeId = "node_cc_1", toInputSlot = "Input"),
    FusionConnection(id = "conn_2", fromNodeId = "node_cc_1", toNodeId = "node_media_out", toInputSlot = "Input")
)

@JsonClass(generateAdapter = true)
data class ExportSettingsData(
    val fileName: String = "RK_DaVinci_Export",
    val format: String = "MP4",
    val codec: String = "H.264",
    val resolution: String = ResolutionPreset.P1080.label,
    val frameRate: Int = 30,
    val videoBitrateMbps: Float = 12f,
    val qualityPreset: String = "High",
    val audioBitrateKbps: Int = 192,
    val audioCodec: String = "AAC",
    val exportFolder: String = "Movies/RK_DaVinci"
)

enum class ExportQueueStatus(val label: String) {
    QUEUED("Queued"),
    RUNNING("Rendering"),
    PAUSED("Paused"),
    COMPLETED("Completed"),
    FAILED("Failed"),
    CANCELLED("Cancelled")
}

@JsonClass(generateAdapter = true)
data class ExportQueueJob(
    val id: String = UUID.randomUUID().toString(),
    val projectName: String = "RK_DaVinci_Export",
    val settings: ExportSettingsData = ExportSettingsData(),
    val status: String = ExportQueueStatus.QUEUED.name,
    val progress: Float = 0f,
    val etaSeconds: Long? = null,
    val outputPath: String = "",
    val fileSizeBytes: Long = 0L,
    val errorMessage: String = "",
    val createdAtMs: Long = System.currentTimeMillis(),
    val completedAtMs: Long = 0L
)

@JsonClass(generateAdapter = true)
data class ProjectData(
    val id: String = "proj_" + UUID.randomUUID().toString().replace("-", "").take(12),
    val name: String = "Untitled Project",
    val resolution: String = ResolutionPreset.P1080.label,
    val aspectRatio: String = AspectRatioOption.PORTRAIT_9_16.label,
    val frameRate: Int = 30,
    val previewQuality: String = PreviewQuality.BALANCED.label,
    val snapEnabled: Boolean = true,
    val magneticTimeline: Boolean = true,
    val tracks: List<TimelineTrack> = defaultTracks(),
    val clips: List<TimelineClip> = emptyList(),
    val colorGrade: ColorGradeState = ColorGradeState(),
    val savedColorGrades: List<SavedColorGradePreset> = emptyList(),
    val customTransitionPresets: List<CustomTransitionPreset> = emptyList(),
    val fusionGraph: FusionGraphState = FusionGraphState(),
    val masterAudioBus: MasterAudioBusState = MasterAudioBusState(),
    val exportSettings: ExportSettingsData = ExportSettingsData(),
    val markers: List<TimelineMarker> = emptyList(),
    val rangeInMs: Long? = null,
    val rangeOutMs: Long? = null,
    val customAspectWidth: Float = 16f,
    val customAspectHeight: Float = 9f,
    val thumbnailPath: String = "",
    val lastEditedAt: Long = System.currentTimeMillis()
) {
    val totalDurationMs: Long
        get() = (clips.maxOfOrNull { it.endMs } ?: 0L).coerceAtLeast(0L)
}

fun defaultTracks(): List<TimelineTrack> = listOf(
    TimelineTrack(id = "track_v1", name = "V1 Main", type = TrackType.VIDEO.name, orderIndex = 0),
    TimelineTrack(id = "track_t1", name = "T1 Titles", type = TrackType.TEXT.name, orderIndex = 1),
    TimelineTrack(id = "track_o1", name = "O1 Overlays", type = TrackType.OVERLAY.name, orderIndex = 2),
    TimelineTrack(id = "track_e1", name = "FX Effects", type = TrackType.EFFECT.name, orderIndex = 3),
    TimelineTrack(id = "track_a1", name = "A1 Audio", type = TrackType.AUDIO.name, orderIndex = 4)
)

fun formatTimecode(ms: Long, fps: Int = 30): String {
    val clamped = ms.coerceAtLeast(0L)
    val totalSeconds = clamped / 1000L
    val minutes = totalSeconds / 60L
    val seconds = totalSeconds % 60L
    val frames = ((clamped % 1000L) * fps / 1000L).coerceIn(0L, (fps - 1).toLong())
    return "%02d:%02d:%02d".format(minutes, seconds, frames)
}

fun formatDurationShort(ms: Long): String {
    val clamped = ms.coerceAtLeast(0L)
    val totalSec = clamped / 1000L
    val min = totalSec / 60L
    val sec = totalSec % 60L
    return "%02d:%02d".format(min, sec)
}
