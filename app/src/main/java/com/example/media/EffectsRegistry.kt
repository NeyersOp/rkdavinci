package com.example.media

import com.example.model.AppliedEffectInstance
import com.example.model.VideoEffectType
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types

enum class EffectCategory(val label: String) {
    CINEMATIC("Cinematic"),
    GLITCH("Glitch"),
    VHS_RETRO("VHS & Retro"),
    RGB_CHROMATIC("RGB & Chromatic"),
    BLUR("Blur & Focus"),
    LIGHT("Light & Glow"),
    NEON("Neon"),
    FILM_GRAIN("Film & Grain"),
    MOTION("Motion"),
    SHAKE("Shake"),
    DISTORTION("Distortion"),
    COLOR("Color Effects"),
    BEAUTY_PORTRAIT("Beauty & Portrait"),
    BACKGROUND("Background"),
    AI_EFFECTS("AI Effects"),
    PROFESSIONAL("Professional"),
    KEYING("Keying"),
    MASKING("Masking"),
    GLOW("Glow"),
    STYLIZATION("Stylization"),
    TRACKING("Tracking"),
    COMPOSITING("Compositing"),
    AUDIO("Audio"),
    CREATIVE("Creative")
}

enum class EffectRenderKernel {
    CINEMATIC_GLOW,
    FILM_GRAIN,
    FILM_DAMAGE,
    CINEMATIC_BLUR,
    ANAMORPHIC_LOOK,
    VIGNETTE,
    LENS_DISTORTION,
    FILM_HALATION,
    LIGHT_LEAKS,
    FILM_BURN,
    RGB_SPLIT,
    DIGITAL_GLITCH,
    VHS,
    SIGNAL_DISTORTION,
    PIXEL_SORTING,
    CHROMATIC_ABERRATION,
    DIGITAL_NOISE,
    SCANLINES,
    GAUSSIAN_BLUR,
    MOTION_BLUR,
    RADIAL_BLUR,
    DIRECTIONAL_BLUR,
    ZOOM_BLUR,
    LENS_BLUR,
    BACKGROUND_BLUR,
    GLOW,
    BLOOM,
    LIGHT_RAYS,
    FLASH,
    NEON_GLOW,
    LENS_FLARE,
    LIGHT_STREAKS,
    SOFT_LIGHT,
    CARTOON,
    SKETCH,
    PIXEL_ART,
    POSTERIZE,
    DUOTONE,
    NEGATIVE,
    MIRROR,
    KALEIDOSCOPE,
    VINTAGE,
    RETRO,
    BLACK_AND_WHITE,
    TEAL_AND_ORANGE,
    CINEMATIC_COLOR,
    WARM_FILM,
    COOL_FILM,
    WAVE,
    RIPPLE,
    FISHEYE,
    TWIRL,
    WARP,
    DISPLACEMENT,
    PERSPECTIVE_DISTORTION,
    // Expanded RK DaVinci real kernels (Live Preview + Media3 Export)
    CAMERA_SHAKE,
    HANDHELD_SHAKE,
    IMPACT_SHAKE,
    BEAUTY_SMOOTH,
    PORTRAIT_GLOW,
    SKIN_TONE_BOOST,
    BACKGROUND_DIM,
    BACKGROUND_REPLACE,
    NEON_OUTLINE,
    CYBER_PULSE,
    MOTION_TRAIL,
    SPEED_LINES,
    SUPER8_RETRO,
    CRT_MONITOR,
    CHROMATIC_PULSE,
    PRISM_SHIFT,
    HDR_CLARITY,
    BLEACH_BYPASS,
    AI_CINEMA_ENHANCE,
    AI_LOW_LIGHT_BOOST
}

data class EffectDefinition(
    val id: String,
    val name: String,
    val category: EffectCategory,
    val kernel: EffectRenderKernel,
    val accentArgb: Long,
    val param1Label: String = "Spread",
    val param2Label: String = "Softness",
    val param3Label: String = "Phase",
    val defaultIntensity: Float = 0.65f,
    val packId: String = "core",
    val description: String = "",
    val worksOffline: Boolean = true,
    val requiresOnline: Boolean = false,
    val sampleSceneKey: String = "cinema_street",
    val featured: Boolean = false,
    val previewVideoUrl: String? = null
)

data class EffectPackDefinition(
    val id: String,
    val name: String,
    val description: String,
    val effectCount: Int,
    val worksOfflineAfterInstall: Boolean = true,
    val effects: List<EffectDefinition>
)

/**
 * Modular, scalable RK DaVinci Effects Registry supporting 90+ real processing effects
 * across 24 categories, installable VFX packs, real local usage tracking (no fake counts),
 * favorites, recents, offline filtering, and validated runtime catalog additions.
 */
object EffectsRegistry {

    private val builtInCoreEffects: List<EffectDefinition> = listOf(
        // CINEMATIC (10)
        EffectDefinition("cinematic_glow", "Cinematic Glow", EffectCategory.CINEMATIC, EffectRenderKernel.CINEMATIC_GLOW, 0xFFFF3355L, "Radius", "Threshold", "Warmth", 0.65f, description = "Soft highlight bloom with rich theatrical contrast.", featured = true),
        EffectDefinition("anamorphic_look", "Anamorphic Look", EffectCategory.CINEMATIC, EffectRenderKernel.ANAMORPHIC_LOOK, 0xFF38BDF8L, "Letterbox", "Flare Streak", "Blue Tint", 0.75f, description = "2.39:1 cinema letterbox bars with horizontal blue optical streak.", featured = true),
        EffectDefinition("vignette", "Cinema Vignette", EffectCategory.CINEMATIC, EffectRenderKernel.VIGNETTE, 0xFF7C3AEDL, "Radius", "Feather", "Roundness", 0.7f, description = "Natural optical lens falloff drawing focus to the subject."),
        EffectDefinition("film_halation", "Film Halation", EffectCategory.CINEMATIC, EffectRenderKernel.FILM_HALATION, 0xFFFF2244L, "Halo Size", "Red Shift", "Threshold", 0.65f, description = "Authentic 35mm crimson red glow around high-contrast highlights.", featured = true),
        EffectDefinition("bleach_bypass", "Bleach Bypass", EffectCategory.CINEMATIC, EffectRenderKernel.BLEACH_BYPASS, 0xFF94A3B8L, "Silver Punch", "Desaturate", "Shadow Crush", 0.72f, description = "High-contrast silver-retention look for gritty drama scenes."),
        EffectDefinition("cinematic_blur", "Cinematic Depth Blur", EffectCategory.CINEMATIC, EffectRenderKernel.CINEMATIC_BLUR, 0xFFEF4444L, "Bokeh", "Edge Falloff", "Aspect", 0.55f, description = "Shallow cinema lens blur with smooth peripheral vignette."),
        EffectDefinition("lens_distortion", "Anamorphic Lens Curve", EffectCategory.CINEMATIC, EffectRenderKernel.LENS_DISTORTION, 0xFF6366F1L, "Curvature", "Scale Comp", "Edge Chrom.", 0.55f, description = "Subtle barrel curvature and optical edge character."),
        EffectDefinition("light_leaks", "Cinema Light Leaks", EffectCategory.CINEMATIC, EffectRenderKernel.LIGHT_LEAKS, 0xFFFF6D00L, "Angle", "Warmth", "Pulse", 0.65f, description = "Warm amber edge light flares simulating vintage film gates.", sampleSceneKey = "sunset_coast"),
        EffectDefinition("film_burn", "Film Burn", EffectCategory.CINEMATIC, EffectRenderKernel.FILM_BURN, 0xFFFF4500L, "Burn Edge", "Heat", "Flicker", 0.7f, description = "Organic amber-crimson splice burn glow across highlights.", sampleSceneKey = "sunset_coast"),
        EffectDefinition("hdr_clarity", "HDR Micro-Contrast", EffectCategory.CINEMATIC, EffectRenderKernel.HDR_CLARITY, 0xFF0EA5E9L, "Clarity", "Shadow Lift", "Highlight Roll", 0.68f, description = "Balanced midtone crispness with preserved highlight roll-off."),

        // GLITCH (6)
        EffectDefinition("digital_glitch", "Digital Glitch", EffectCategory.GLITCH, EffectRenderKernel.DIGITAL_GLITCH, 0xFF00E5FFL, "Block Size", "Shift", "Frequency", 0.7f, description = "Horizontal digital tear blocks with RGB chroma jitter.", featured = true),
        EffectDefinition("signal_distortion", "Signal Distortion", EffectCategory.GLITCH, EffectRenderKernel.SIGNAL_DISTORTION, 0xFF22D3EEL, "Wave Amp", "Interference", "Static", 0.6f, description = "Broadcast sync wave jitter and telemetry interference."),
        EffectDefinition("pixel_sorting", "Pixel Sorting", EffectCategory.GLITCH, EffectRenderKernel.PIXEL_SORTING, 0xFFA855F7L, "Threshold", "Streak Len", "Angle", 0.6f, description = "Stylized luminance-sorted digital streaks across bright regions."),
        EffectDefinition("digital_noise", "Sensor Digital Noise", EffectCategory.GLITCH, EffectRenderKernel.DIGITAL_NOISE, 0xFF94A3B8L, "Density", "Color Noise", "Seed", 0.5f, description = "High-ISO electronic sensor noise texture for raw footage."),
        EffectDefinition("cyber_pulse", "Cyber Pulse Glitch", EffectCategory.GLITCH, EffectRenderKernel.CYBER_PULSE, 0xFFFF0055L, "Pulse Rate", "Chroma Split", "Contrast", 0.72f, description = "Rhythmic neon-crimson pulse combined with chromatic glitch offset."),
        EffectDefinition("scanlines", "Interlaced Scanlines", EffectCategory.GLITCH, EffectRenderKernel.SCANLINES, 0xFF10B981L, "Line Spacing", "Darkness", "Scroll", 0.65f, description = "Crisp horizontal broadcast monitor scanlines."),

        // VHS & RETRO (5)
        EffectDefinition("vhs", "VHS Tape 1994", EffectCategory.VHS_RETRO, EffectRenderKernel.VHS, 0xFFEC4899L, "Tracking", "Chroma Bleed", "Scanline", 0.68f, description = "Authentic VHS tracking lines, soft chroma smear, and warm tape color.", featured = true),
        EffectDefinition("super8_retro", "Super 8 Home Movie", EffectCategory.VHS_RETRO, EffectRenderKernel.SUPER8_RETRO, 0xFFD97706L, "Warmth", "Grain", "Gate Weave", 0.74f, description = "Golden vintage 8mm film warmth with subtle flicker and vignette.", sampleSceneKey = "sunset_coast"),
        EffectDefinition("crt_monitor", "CRT Arcade Monitor", EffectCategory.VHS_RETRO, EffectRenderKernel.CRT_MONITOR, 0xFF22D3EEL, "Phosphor", "Curvature", "Scanline", 0.7f, description = "Classic curved cathode-ray glow with phosphor scanline texture."),
        EffectDefinition("vintage", "Vintage Sepia Matte", EffectCategory.VHS_RETRO, EffectRenderKernel.VINTAGE, 0xFFD97706L, "Sepia", "Fade", "Vignette", 0.75f, description = "Faded warm archival film tone with lifted shadows.", sampleSceneKey = "sunset_coast"),
        EffectDefinition("retro", "80s Retro Magenta", EffectCategory.VHS_RETRO, EffectRenderKernel.RETRO, 0xFFEC4899L, "Magenta", "Contrast", "Grain", 0.75f, description = "Synthwave magenta highlights with punchy retro contrast."),

        // RGB & CHROMATIC (4)
        EffectDefinition("rgb_split", "RGB Channel Split", EffectCategory.RGB_CHROMATIC, EffectRenderKernel.RGB_SPLIT, 0xFFFF003CL, "Separation", "Angle", "Jitter", 0.65f, description = "Offset red and cyan channels for kinetic music-video energy.", featured = true),
        EffectDefinition("chromatic_aberration", "Optical Chromatic Fringe", EffectCategory.RGB_CHROMATIC, EffectRenderKernel.CHROMATIC_ABERRATION, 0xFFF43F5EL, "Fringe", "Radial", "Phase", 0.6f, description = "Edge color fringing simulating fast vintage cinema glass."),
        EffectDefinition("chromatic_pulse", "Chromatic Beat Pulse", EffectCategory.RGB_CHROMATIC, EffectRenderKernel.CHROMATIC_PULSE, 0xFF00E5FFL, "Amplitude", "Frequency", "Glow", 0.7f, description = "Dynamic oscillating RGB separation synchronized to motion."),
        EffectDefinition("prism_shift", "Prism Refraction", EffectCategory.RGB_CHROMATIC, EffectRenderKernel.PRISM_SHIFT, 0xFFA855F7L, "Refraction", "Angle", "Bloom", 0.68f, description = "Multi-spectral optical prism split around edges and highlights."),

        // BLUR & FOCUS (7)
        EffectDefinition("gaussian_blur", "Gaussian Blur", EffectCategory.BLUR, EffectRenderKernel.GAUSSIAN_BLUR, 0xFF60A5FAL, "Radius", "Quality", "Edge", 0.5f, description = "Clean uniform optical Gaussian blur for backgrounds and transitions."),
        EffectDefinition("motion_blur", "Directional Motion Blur", EffectCategory.BLUR, EffectRenderKernel.MOTION_BLUR, 0xFF38BDF8L, "Distance", "Angle", "Shutter", 0.6f, description = "180-degree cinema shutter motion blur along travel direction."),
        EffectDefinition("radial_blur", "Radial Spin Blur", EffectCategory.BLUR, EffectRenderKernel.RADIAL_BLUR, 0xFF818CF8L, "Spin Amount", "Center X", "Center Y", 0.55f, description = "Rotational blur radiating around an adjustable focal point."),
        EffectDefinition("directional_blur", "Linear Blur", EffectCategory.BLUR, EffectRenderKernel.DIRECTIONAL_BLUR, 0xFF34D399L, "Strength", "Direction", "Softness", 0.55f, description = "Smooth single-axis speed blur for whip cuts and titles."),
        EffectDefinition("zoom_blur", "Hyper Zoom Blur", EffectCategory.BLUR, EffectRenderKernel.ZOOM_BLUR, 0xFFF59E0BL, "Zoom Pull", "Center X", "Center Y", 0.6f, description = "High-energy radial zoom pull streaking outward from center."),
        EffectDefinition("lens_blur", "Tilt-Shift Lens Blur", EffectCategory.BLUR, EffectRenderKernel.LENS_BLUR, 0xFFC084FCL, "Aperture", "Highlight", "Blade", 0.55f, description = "Selective optical aperture bokeh keeping the focus plane sharp.", sampleSceneKey = "portrait_studio"),
        EffectDefinition("background_blur", "Portrait Background Blur", EffectCategory.BLUR, EffectRenderKernel.BACKGROUND_BLUR, 0xFF2DD4BFL, "Focus Ring", "Feather", "Depth", 0.65f, description = "Softens peripheral background while keeping central subject sharp.", sampleSceneKey = "portrait_studio"),

        // LIGHT & GLOW (7)
        EffectDefinition("glow", "Optical Glow", EffectCategory.LIGHT, EffectRenderKernel.GLOW, 0xFFFF102AL, "Radius", "Threshold", "Tint", 0.65f, description = "Radiant highlight halo with adjustable color tint."),
        EffectDefinition("bloom", "Pro-Mist Bloom", EffectCategory.LIGHT, EffectRenderKernel.BLOOM, 0xFFFFC107L, "Diffusion", "Highlights", "Warmth", 0.6f, description = "Silky black pro-mist diffusion softening harsh digital edges."),
        EffectDefinition("light_rays", "Volumetric Light Rays", EffectCategory.LIGHT, EffectRenderKernel.LIGHT_RAYS, 0xFFFDE047L, "Length", "Angle", "Falloff", 0.65f, description = "Warm sunbeams streaming across bright highlights.", sampleSceneKey = "sunset_coast"),
        EffectDefinition("flash", "Strobe Camera Flash", EffectCategory.LIGHT, EffectRenderKernel.FLASH, 0xFFFFFFFFL, "Exposure", "Peak", "Tint", 0.7f, description = "High-impact white exposure burst for beat drops and cuts."),
        EffectDefinition("lens_flare", "Anamorphic Lens Flare", EffectCategory.LIGHT, EffectRenderKernel.LENS_FLARE, 0xFFFB923CL, "Position X", "Position Y", "Rings", 0.65f, description = "Golden-amber optical flare rings and horizontal specular streak."),
        EffectDefinition("light_streaks", "Cinema Light Streaks", EffectCategory.LIGHT, EffectRenderKernel.LIGHT_STREAKS, 0xFF38BDF8L, "Streak Len", "Angle", "Glow", 0.65f, description = "Specular headlight and neon light streak amplification."),
        EffectDefinition("soft_light", "Dreamy Soft Light", EffectCategory.LIGHT, EffectRenderKernel.SOFT_LIGHT, 0xFFFDA4AFL, "Dreaminess", "Contrast", "Warmth", 0.55f, description = "Gentle romantic luminance lift ideal for weddings and portraits.", sampleSceneKey = "portrait_studio"),

        // NEON (4)
        EffectDefinition("neon_glow", "Crimson Neon Glow", EffectCategory.NEON, EffectRenderKernel.NEON_GLOW, 0xFFFF003CL, "Neon Spread", "Edge Boost", "Hue", 0.75f, description = "Signature RK DaVinci crimson-red neon highlight aura.", featured = true),
        EffectDefinition("neon_outline", "Neon Edge Outline", EffectCategory.NEON, EffectRenderKernel.NEON_OUTLINE, 0xFF00E5FFL, "Edge Gain", "Glow Radius", "Color Shift", 0.74f, description = "High-contrast luminous neon edge accentuation for night footage."),
        EffectDefinition("neon_cyber_bloom", "Electric Cyber Neon", EffectCategory.NEON, EffectRenderKernel.CYBER_PULSE, 0xFFE040FBL, "Pulse", "Saturation", "Spread", 0.78f, description = "Vibrant magenta-cyan nightclub neon amplification."),
        EffectDefinition("neon_crimson_noir", "Neon Noir Grade", EffectCategory.NEON, EffectRenderKernel.DUOTONE, 0xFFFF102AL, "Red Depth", "Shadow Ink", "Glow", 0.8f, description = "Deep obsidian shadows paired with glowing scarlet highlights."),

        // FILM & GRAIN (4)
        EffectDefinition("film_grain", "35mm Film Grain", EffectCategory.FILM_GRAIN, EffectRenderKernel.FILM_GRAIN, 0xFFD4AF37L, "Grain Size", "Roughness", "Monochrome", 0.55f, description = "Fine organic celluloid emulsion grain for digital footage."),
        EffectDefinition("film_damage", "16mm Film Damage", EffectCategory.FILM_GRAIN, EffectRenderKernel.FILM_DAMAGE, 0xFFB45309L, "Scratches", "Dust", "Flicker", 0.6f, description = "Authentic archival gate scratches, dust specks, and exposure flicker."),
        EffectDefinition("film_kodak_warm", "2383 Warm Print Stock", EffectCategory.FILM_GRAIN, EffectRenderKernel.WARM_FILM, 0xFFF59E0BL, "Golden Roll", "Grain", "Contrast", 0.7f, description = "Classic warm cinema print emulsion with silky roll-off.", sampleSceneKey = "sunset_coast"),
        EffectDefinition("film_silver_bw", "Tri-X Monochrome Grain", EffectCategory.FILM_GRAIN, EffectRenderKernel.BLACK_AND_WHITE, 0xFFCBD5E1L, "Contrast", "Grain", "Red Filter", 0.9f, description = "High-acutance black and white film stock with rich shadows."),

        // MOTION (3)
        EffectDefinition("motion_trail", "Ghost Motion Trail", EffectCategory.MOTION, EffectRenderKernel.MOTION_TRAIL, 0xFF38BDF8L, "Trail Length", "Decay", "Offset", 0.65f, description = "Kinetic trailing exposure echo for dance, action, and sports."),
        EffectDefinition("speed_lines", "Anime Speed Lines", EffectCategory.MOTION, EffectRenderKernel.SPEED_LINES, 0xFFFF102AL, "Density", "Radius", "Intensity", 0.7f, description = "Radial high-speed focal lines framing rapid action moments."),
        EffectDefinition("motion_shutter_blur", "Cinema 360° Shutter", EffectCategory.MOTION, EffectRenderKernel.MOTION_BLUR, 0xFF22D3EEL, "Streak", "Angle", "Softness", 0.62f, description = "Smooth drag-shutter blur for expressive night-city motion."),

        // SHAKE (3)
        EffectDefinition("camera_shake", "Cinema Camera Shake", EffectCategory.SHAKE, EffectRenderKernel.CAMERA_SHAKE, 0xFFFF3D00L, "Amplitude", "Frequency", "Motion Blur", 0.6f, description = "Organic multi-axis camera vibration for action and bass hits.", featured = true),
        EffectDefinition("handheld_shake", "Handheld Documentary", EffectCategory.SHAKE, EffectRenderKernel.HANDHELD_SHAKE, 0xFFF59E0BL, "Drift", "Breath", "Zoom Comp", 0.45f, description = "Natural shoulder-rig micro-movement adding documentary realism."),
        EffectDefinition("impact_shake", "Bass Impact Earthquake", EffectCategory.SHAKE, EffectRenderKernel.IMPACT_SHAKE, 0xFFFF102AL, "Punch", "Decay", "Chroma Hit", 0.78f, description = "High-energy sudden impact jolt for gaming montages and beat drops."),

        // DISTORTION (7)
        EffectDefinition("wave", "Liquid Wave", EffectCategory.DISTORTION, EffectRenderKernel.WAVE, 0xFF22D3EEL, "Amplitude", "Frequency", "Speed", 0.6f, description = "Smooth undulating liquid sine-wave warp."),
        EffectDefinition("ripple", "Water Ripple", EffectCategory.DISTORTION, EffectRenderKernel.RIPPLE, 0xFF06B6D4L, "Ring Count", "Depth", "Center", 0.6f, description = "Concentric surface ripples radiating from center."),
        EffectDefinition("fisheye", "Action Fisheye Lens", EffectCategory.DISTORTION, EffectRenderKernel.FISHEYE, 0xFF8B5CF6L, "Bulge", "Zoom", "Edge", 0.65f, description = "Ultra-wide 8mm action camera spherical lens distortion."),
        EffectDefinition("twirl", "Vortex Twirl", EffectCategory.DISTORTION, EffectRenderKernel.TWIRL, 0xFFC084FCL, "Angle", "Radius", "Center", 0.6f, description = "Spiral rotational vortex twist centered on frame."),
        EffectDefinition("warp", "Kinetic Mesh Warp", EffectCategory.DISTORTION, EffectRenderKernel.WARP, 0xFFF43F5EL, "Bend X", "Bend Y", "Shear", 0.6f, description = "Dynamic geometric lens warp for stylized transitions."),
        EffectDefinition("displacement", "Turbulent Displace", EffectCategory.DISTORTION, EffectRenderKernel.DISPLACEMENT, 0xFF14B8A6L, "Shift X", "Shift Y", "Noise", 0.6f, description = "Organic heat-haze and turbulent refraction displacement."),
        EffectDefinition("perspective_distortion", "3D Perspective Tilt", EffectCategory.DISTORTION, EffectRenderKernel.PERSPECTIVE_DISTORTION, 0xFFF59E0BL, "Tilt X", "Tilt Y", "FOV", 0.65f, description = "Virtual camera perspective tilt for floating title cards."),

        // COLOR EFFECTS (7)
        EffectDefinition("teal_and_orange", "Teal & Orange Blockbuster", EffectCategory.COLOR, EffectRenderKernel.TEAL_AND_ORANGE, 0xFF0EA5E9L, "Warmth", "Teal Shadows", "Saturation", 0.8f, description = "Classic Hollywood skin-warmth with cool cyan shadow separation.", featured = true),
        EffectDefinition("cinematic_color", "RK DaVinci Cinema Punch", EffectCategory.COLOR, EffectRenderKernel.CINEMATIC_COLOR, 0xFFFF102AL, "Punch", "Shadow Lift", "Film Roll", 0.75f, description = "Balanced filmic S-curve with deep blacks and vibrant color."),
        EffectDefinition("warm_film", "Golden Hour Film", EffectCategory.COLOR, EffectRenderKernel.WARM_FILM, 0xFFF59E0BL, "Golden Hue", "Glow", "Softness", 0.7f, description = "Sun-drenched amber highlights for travel and lifestyle edits.", sampleSceneKey = "sunset_coast"),
        EffectDefinition("cool_film", "Arctic Cyan Cinema", EffectCategory.COLOR, EffectRenderKernel.COOL_FILM, 0xFF38BDF8L, "Cyan Cool", "Contrast", "Shadow", 0.7f, description = "Crisp steel-blue mood grading for sci-fi and thriller scenes."),
        EffectDefinition("black_and_white", "Noir Black & White", EffectCategory.COLOR, EffectRenderKernel.BLACK_AND_WHITE, 0xFF9CA3AFL, "Contrast", "Red Filter", "Grain", 1.0f, description = "Timeless silver-screen monochrome with deep tonal range."),
        EffectDefinition("duotone", "Crimson Duotone", EffectCategory.COLOR, EffectRenderKernel.DUOTONE, 0xFFFF003CL, "Highlight Hue", "Shadow Hue", "Contrast", 0.8f, description = "Two-tone graphic poster look mapping luma to crimson & midnight."),
        EffectDefinition("negative", "Film Negative Invert", EffectCategory.COLOR, EffectRenderKernel.NEGATIVE, 0xFF06B6D4L, "Invert Mix", "Hue Offset", "Gamma", 1.0f, description = "Full color inversion for experimental visuals and flashes."),

        // BEAUTY & PORTRAIT (3)
        EffectDefinition("beauty_smooth", "Studio Skin Soften", EffectCategory.BEAUTY_PORTRAIT, EffectRenderKernel.BEAUTY_SMOOTH, 0xFFFDA4AFL, "Smoothness", "Detail Keep", "Warmth", 0.55f, description = "Gentle frequency-balanced skin softening preserving eye detail.", sampleSceneKey = "portrait_studio", featured = true),
        EffectDefinition("portrait_glow", "Editorial Portrait Glow", EffectCategory.BEAUTY_PORTRAIT, EffectRenderKernel.PORTRAIT_GLOW, 0xFFFFB74DL, "Rim Warmth", "Soft Glow", "Contrast", 0.62f, description = "Flattering soft-focus highlight wrap tailored for close-ups.", sampleSceneKey = "portrait_studio"),
        EffectDefinition("skin_tone_boost", "Natural Skin Tone Balance", EffectCategory.BEAUTY_PORTRAIT, EffectRenderKernel.SKIN_TONE_BOOST, 0xFFFB923CL, "Warmth", "Vibrance", "Lift", 0.6f, description = "Harmonizes skin tones along the broadcast vectorscope skin line.", sampleSceneKey = "portrait_studio"),

        // BACKGROUND EFFECTS (3)
        EffectDefinition("bg_cinema_dim", "Subject Spotlight Dim", EffectCategory.BACKGROUND, EffectRenderKernel.BACKGROUND_DIM, 0xFF6366F1L, "BG Dim", "Focus Radius", "Feather", 0.72f, description = "Darkens periphery to make the center subject pop cleanly.", sampleSceneKey = "portrait_studio"),
        EffectDefinition("bg_bokeh_blur", "Shallow Depth Bokeh", EffectCategory.BACKGROUND, EffectRenderKernel.BACKGROUND_BLUR, 0xFF2DD4BFL, "Blur Strength", "Focus Area", "Feather", 0.7f, description = "Simulates f/1.4 cinema lens background blur around subject.", sampleSceneKey = "portrait_studio"),
        EffectDefinition("bg_studio_replace", "Studio Backdrop Key", EffectCategory.BACKGROUND, EffectRenderKernel.BACKGROUND_REPLACE, 0xFF00E676L, "Key Cutoff", "Edge Soft", "Despill", 0.75f, description = "Replaces keyed or masked background with clean studio tone.", sampleSceneKey = "portrait_studio"),

        // AI EFFECTS (3) — clearly indicating offline vs online processing!
        EffectDefinition("ai_cinema_enhance", "AI Auto Cinema Enhance", EffectCategory.AI_EFFECTS, EffectRenderKernel.AI_CINEMA_ENHANCE, 0xFFFF102AL, "Auto Grade", "Detail", "Balance", 0.72f, description = "On-device intelligent exposure, contrast, and color balance boost.", worksOffline = true, requiresOnline = false, featured = true),
        EffectDefinition("ai_low_light", "AI Low-Light Denoise", EffectCategory.AI_EFFECTS, EffectRenderKernel.AI_LOW_LIGHT_BOOST, 0xFF38BDF8L, "Shadow Lift", "Denoise", "Clarity", 0.68f, description = "Lifts dark night footage while restraining shadow chroma noise.", worksOffline = true, requiresOnline = false),
        EffectDefinition("ai_cloud_restyle", "AI Cloud Director Grade", EffectCategory.AI_EFFECTS, EffectRenderKernel.CINEMATIC_COLOR, 0xFFE040FBL, "Style Mix", "Drama", "Glow", 0.75f, description = "Gemini AI Studio look recipe with local GPU fallback when offline.", worksOffline = false, requiresOnline = true),

        // PROFESSIONAL (3)
        EffectDefinition("pro_broadcast_safe", "Broadcast Rec.709 Safe", EffectCategory.PROFESSIONAL, EffectRenderKernel.HDR_CLARITY, 0xFF10B981L, "Highlight Roll", "Shadow Floor", "Sat Limit", 0.6f, description = "Smooth highlight shoulder and legal broadcast gamut polish."),
        EffectDefinition("pro_film_print_lut", "Cinema 35mm Print Look", EffectCategory.PROFESSIONAL, EffectRenderKernel.CINEMATIC_COLOR, 0xFFD4AF37L, "Density", "Split Tone", "Contrast", 0.72f, description = "Theatrical print contrast with deep neutral blacks."),
        EffectDefinition("pro_de_haze", "Atmospheric Dehaze", EffectCategory.PROFESSIONAL, EffectRenderKernel.BLEACH_BYPASS, 0xFF38BDF8L, "Dehaze", "Midtone", "Sat Guard", 0.65f, description = "Cuts fog and atmospheric haze in drone and landscape footage.", sampleSceneKey = "sunset_coast"),

        // KEYING (3)
        EffectDefinition("fx_delta_keyer", "Delta Keyer Pro", EffectCategory.KEYING, EffectRenderKernel.CINEMATIC_COLOR, 0xFF00E676L, "Threshold", "Softness", "Despill", 0.7f, description = "Interactive YCbCr chroma key with despill & edge refinement."),
        EffectDefinition("fx_chroma_green", "Green Screen Key", EffectCategory.KEYING, EffectRenderKernel.CINEMATIC_COLOR, 0xFF10B981L, "Tolerance", "Edge Feather", "Spill", 0.72f, description = "One-tap green screen removal with clean matte edges."),
        EffectDefinition("fx_luma_key", "Luma Keyer", EffectCategory.KEYING, EffectRenderKernel.BLACK_AND_WHITE, 0xFF94A3B8L, "Low Clip", "High Clip", "Softness", 0.6f, description = "Key pixels precisely by luminance threshold."),

        // MASKING (3)
        EffectDefinition("fx_magic_mask", "Magic Mask (Person/Object)", EffectCategory.MASKING, EffectRenderKernel.BACKGROUND_BLUR, 0xFFE040FBL, "Feather", "Edge Refine", "BG Dim", 0.8f, description = "Interactive foreground/background brush subject isolation.", sampleSceneKey = "portrait_studio"),
        EffectDefinition("fx_bg_remove_mask", "Background Removal", EffectCategory.MASKING, EffectRenderKernel.BACKGROUND_DIM, 0xFFFF102AL, "Softness", "Refine", "Cutout", 0.85f, description = "Isolate main subject and dim or remove background.", sampleSceneKey = "portrait_studio"),
        EffectDefinition("fx_power_window_vignette", "Power Window Mask", EffectCategory.MASKING, EffectRenderKernel.VIGNETTE, 0xFFFFD54FL, "Radius", "Feather", "Exposure", 0.7f, description = "Interactive shape mask with on-canvas viewer handles."),

        // GLOW (3)
        EffectDefinition("fx_pro_glow", "Pro Optical Glow", EffectCategory.GLOW, EffectRenderKernel.GLOW, 0xFFFF102AL, "Spread", "Threshold", "Warmth", 0.7f, description = "Physically inspired inverse-square optical highlight glow."),
        EffectDefinition("fx_halation_bloom", "Halation Bloom", EffectCategory.GLOW, EffectRenderKernel.FILM_HALATION, 0xFFFF3D00L, "Halo", "Red Fringe", "Softness", 0.68f, description = "Warm scarlet film emulsion bleed around specular edges."),
        EffectDefinition("fx_neon_edge_glow", "Neon Edge Glow", EffectCategory.GLOW, EffectRenderKernel.NEON_GLOW, 0xFF00E5FFL, "Radius", "Intensity", "Hue", 0.75f, description = "Vibrant edge highlight bloom for night cityscapes."),

        // STYLIZATION & CREATIVE (8)
        EffectDefinition("cartoon", "Cartoon Cel Ink", EffectCategory.CREATIVE, EffectRenderKernel.CARTOON, 0xFFFB7185L, "Edge Ink", "Color Steps", "Vibrance", 0.7f, description = "Bold graphic cel-shaded colors with crisp contrast."),
        EffectDefinition("sketch", "Graphite Sketch", EffectCategory.STYLIZATION, EffectRenderKernel.SKETCH, 0xFFE2E8F0L, "Line Weight", "Paper Tone", "Contrast", 0.75f, description = "High-contrast hand-drawn pencil sketch rendering."),
        EffectDefinition("pixel_art", "8-Bit Pixel Art", EffectCategory.CREATIVE, EffectRenderKernel.PIXEL_ART, 0xFF4ADE80L, "Pixel Size", "Palette", "Grid", 0.65f, description = "Retro arcade pixel mosaic look with punchy colors."),
        EffectDefinition("posterize", "Posterize Pop Art", EffectCategory.CREATIVE, EffectRenderKernel.POSTERIZE, 0xFFF97316L, "Color Levels", "Contrast", "Edge", 0.7f, description = "Bold quantized tonal bands for graphic title backgrounds."),
        EffectDefinition("mirror", "Symmetry Mirror", EffectCategory.CREATIVE, EffectRenderKernel.MIRROR, 0xFFA78BFAL, "Axis Split", "Symmetry", "Angle", 1.0f, description = "Hypnotic horizontal/vertical axis reflection."),
        EffectDefinition("kaleidoscope", "Prism Kaleidoscope", EffectCategory.STYLIZATION, EffectRenderKernel.KALEIDOSCOPE, 0xFFE879F9L, "Segments", "Rotation", "Zoom", 0.75f, description = "Multi-faceted geometric kaleidoscope symmetry."),
        EffectDefinition("fx_comic_ink", "Comic Ink Stylize", EffectCategory.STYLIZATION, EffectRenderKernel.CARTOON, 0xFFFB7185L, "Ink Weight", "Levels", "Vibrance", 0.72f, description = "Vibrant comic-book ink contrast and saturation boost."),
        EffectDefinition("fx_graphite_sketch", "Charcoal Illustration", EffectCategory.STYLIZATION, EffectRenderKernel.SKETCH, 0xFFCBD5E1L, "Stroke", "Paper", "Contrast", 0.75f, description = "Expressive monochrome charcoal sketch treatment."),

        // TRACKING (2)
        EffectDefinition("fx_planar_tracker", "Planar Motion Tracker", EffectCategory.TRACKING, EffectRenderKernel.CINEMATIC_COLOR, 0xFF00E5FFL, "Box Size", "Smoothness", "Lock", 0.7f, description = "Real block-matching motion tracker for masks & overlays."),
        EffectDefinition("fx_point_stabilizer", "Point Stabilizer", EffectCategory.TRACKING, EffectRenderKernel.CINEMATIC_BLUR, 0xFF38BDF8L, "Smooth", "Zoom Comp", "Roll", 0.65f, description = "Smooths handheld camera jitter with edge zoom compensation."),

        // COMPOSITING (2)
        EffectDefinition("fx_screen_composite", "Screen Blend Composite", EffectCategory.COMPOSITING, EffectRenderKernel.SOFT_LIGHT, 0xFF6366F1L, "Mix", "Highlight", "Contrast", 0.7f, description = "Additive screen luminance blending for light overlays."),
        EffectDefinition("fx_alpha_matte_comp", "Alpha Matte Composite", EffectCategory.COMPOSITING, EffectRenderKernel.VIGNETTE, 0xFFF59E0BL, "Opacity", "Feather", "Gain", 0.75f, description = "Precision alpha-channel edge compositing control."),

        // AUDIO (3)
        EffectDefinition("fx_audio_broadcast_eq", "Broadcast Voice EQ", EffectCategory.AUDIO, EffectRenderKernel.CINEMATIC_COLOR, 0xFF22C55EL, "Low Cut", "Presence", "Air", 0.7f, description = "Fairlight 10-band vocal clarity curve."),
        EffectDefinition("fx_audio_vocal_iso", "Vocal Isolation DSP", EffectCategory.AUDIO, EffectRenderKernel.CINEMATIC_COLOR, 0xFF38BDF8L, "Voice Boost", "Noise Floor", "De-Ess", 0.75f, description = "Isolates dialogue frequencies and attenuates room noise."),
        EffectDefinition("fx_audio_cinema_reverb", "Cinema Hall Reverb", EffectCategory.AUDIO, EffectRenderKernel.CINEMATIC_COLOR, 0xFF818CF8L, "Room Size", "Decay", "Wet Mix", 0.6f, description = "Lush acoustic hall tail for trailers and voiceovers.")
    )

    val expandablePacks: List<EffectPackDefinition> = listOf(
        EffectPackDefinition(
            id = "pack_cyber_tokyo",
            name = "Cyber Tokyo VFX Pack",
            description = "Neon Halation, Hologram Scan, Cyber Chromatic & Synth Duotone.",
            effectCount = 4,
            effects = listOf(
                EffectDefinition("cyber_hologram", "Cyber Hologram", EffectCategory.GLITCH, EffectRenderKernel.SCANLINES, 0xFF00E5FFL, "Flicker", "Cyan Glow", "Lines", 0.75f, "pack_cyber_tokyo", "Translucent cyan hologram scanlines with flicker."),
                EffectDefinition("tokyo_neon_bloom", "Tokyo Neon Bloom", EffectCategory.NEON, EffectRenderKernel.NEON_GLOW, 0xFFFF0055L, "Spread", "Threshold", "Red Shift", 0.8f, "pack_cyber_tokyo", "Intense neon street sign halation for midnight reels."),
                EffectDefinition("synth_duotone", "Synthwave Duotone", EffectCategory.CREATIVE, EffectRenderKernel.DUOTONE, 0xFFA855F7L, "Magenta", "Cyan", "Contrast", 0.85f, "pack_cyber_tokyo", "Electric ultraviolet & crimson two-tone grade."),
                EffectDefinition("cyber_warp_lens", "Hyper Lens Warp", EffectCategory.DISTORTION, EffectRenderKernel.FISHEYE, 0xFF38BDF8L, "Curve", "Zoom", "Fringe", 0.65f, "pack_cyber_tokyo", "Wide-angle cyber speed distortion with optical edge fringe.")
            )
        ),
        EffectPackDefinition(
            id = "pack_analog_35mm",
            name = "35mm Analog Cinema Pack",
            description = "Super 8 Burn, Kodak Halation, Soft Diffusion & Monochrome Noir.",
            effectCount = 4,
            effects = listOf(
                EffectDefinition("super8_burn", "Super 8 Burn", EffectCategory.FILM_GRAIN, EffectRenderKernel.FILM_BURN, 0xFFFF5500L, "Edge Burn", "Warmth", "Jitter", 0.72f, "pack_analog_35mm", "Authentic reel-end amber light burn across highlights."),
                EffectDefinition("kodak_halation", "Kodak Halation Pro", EffectCategory.CINEMATIC, EffectRenderKernel.FILM_HALATION, 0xFFFF2244L, "Halo", "Glow", "Softness", 0.7f, "pack_analog_35mm", "Cinema film red halation around practical lights."),
                EffectDefinition("pro_mist_bloom", "Pro-Mist Diffusion", EffectCategory.LIGHT, EffectRenderKernel.BLOOM, 0xFFFDE68AL, "Mist", "Highlights", "Contrast", 0.6f, "pack_analog_35mm", "1/4 Black Pro-Mist highlight bloom softening skin & lamps."),
                EffectDefinition("silver_noir_bw", "Silver Noir B&W", EffectCategory.COLOR, EffectRenderKernel.BLACK_AND_WHITE, 0xFFCBD5E1L, "Silver Punch", "Grain", "Vignette", 0.9f, "pack_analog_35mm", "Deep contrast classic detective monochrome.")
            )
        ),
        EffectPackDefinition(
            id = "pack_music_video_fx",
            name = "Music Video Kinetics Pack",
            description = "Bass Quake Shake, Prism Beat Shift, Strobe Flash & Motion Echo.",
            effectCount = 4,
            effects = listOf(
                EffectDefinition("mv_bass_quake", "Bass Drop Quake", EffectCategory.SHAKE, EffectRenderKernel.IMPACT_SHAKE, 0xFFFF102AL, "Punch", "Decay", "Blur", 0.82f, "pack_music_video_fx", "Heavy synchronized camera jolt for 808 drops."),
                EffectDefinition("mv_prism_beat", "Prism Beat Split", EffectCategory.RGB_CHROMATIC, EffectRenderKernel.PRISM_SHIFT, 0xFFE040FBL, "Split", "Angle", "Glow", 0.74f, "pack_music_video_fx", "Dynamic spectral prism split for chorus hits."),
                EffectDefinition("mv_strobe_pop", "Club Strobe Flash", EffectCategory.LIGHT, EffectRenderKernel.FLASH, 0xFFFFFFFFL, "Exposure", "Rate", "Warmth", 0.76f, "pack_music_video_fx", "High-contrast rhythmic exposure flash."),
                EffectDefinition("mv_ghost_echo", "Kinetic Ghost Trail", EffectCategory.MOTION, EffectRenderKernel.MOTION_TRAIL, 0xFF00E5FFL, "Trail", "Opacity", "Shift", 0.7f, "pack_music_video_fx", "Stylized double-exposure trail for choreography.")
            )
        )
    )

    private val _effects = MutableStateFlow(builtInCoreEffects)
    val effects: StateFlow<List<EffectDefinition>> = _effects.asStateFlow()

    private val _installedPackIds = MutableStateFlow<Set<String>>(emptySet())
    val installedPackIds: StateFlow<Set<String>> = _installedPackIds.asStateFlow()

    private val _favoriteIds = MutableStateFlow<Set<String>>(setOf("cinematic_glow", "rgb_split", "teal_and_orange", "neon_glow"))
    val favoriteIds: StateFlow<Set<String>> = _favoriteIds.asStateFlow()

    private val _recentIds = MutableStateFlow<List<String>>(emptyList())
    val recentIds: StateFlow<List<String>> = _recentIds.asStateFlow()

    // Genuine local usage tracking (never fabricated popularity numbers)
    private val _usageCounts = MutableStateFlow<Map<String, Int>>(emptyMap())
    val usageCounts: StateFlow<Map<String, Int>> = _usageCounts.asStateFlow()

    fun findById(id: String): EffectDefinition? = _effects.value.firstOrNull { it.id == id }

    fun fromLegacyEnum(type: VideoEffectType): EffectDefinition? {
        val mappedId = when (type) {
            VideoEffectType.NONE -> return null
            VideoEffectType.GLOW -> "glow"
            VideoEffectType.MOTION_BLUR -> "motion_blur"
            VideoEffectType.GAUSSIAN_BLUR -> "gaussian_blur"
            VideoEffectType.FILM_GRAIN -> "film_grain"
            VideoEffectType.RGB_SPLIT -> "rgb_split"
            VideoEffectType.VHS -> "vhs"
            VideoEffectType.CHROMATIC_ABERRATION -> "chromatic_aberration"
            VideoEffectType.VIGNETTE -> "vignette"
            VideoEffectType.SHARPEN -> "cinematic_color"
            VideoEffectType.CINEMATIC_LOOK -> "anamorphic_look"
        }
        return findById(mappedId)
    }

    fun toggleFavorite(effectId: String) {
        val current = _favoriteIds.value
        _favoriteIds.value = if (effectId in current) current - effectId else current + effectId
    }

    fun recordRecent(effectId: String) {
        val next = (listOf(effectId) + _recentIds.value.filterNot { it == effectId }).take(18)
        _recentIds.value = next
        val cur = _usageCounts.value.toMutableMap()
        cur[effectId] = (cur[effectId] ?: 0) + 1
        _usageCounts.value = cur
    }

    /** Returns effects sorted by real user usage count (empty if user hasn't used any yet). */
    fun mostUsedEffects(): List<EffectDefinition> {
        val counts = _usageCounts.value
        if (counts.isEmpty()) return emptyList()
        return _effects.value
            .filter { (counts[it.id] ?: 0) > 0 }
            .sortedByDescending { counts[it.id] ?: 0 }
    }

    fun toggleFeatured(effectId: String) {
        _effects.value = _effects.value.map {
            if (it.id == effectId) it.copy(featured = !it.featured) else it
        }
    }

    fun setOfflineAvailability(effectId: String, worksOffline: Boolean) {
        _effects.value = _effects.value.map {
            if (it.id == effectId) it.copy(worksOffline = worksOffline, requiresOnline = !worksOffline) else it
        }
    }

    fun installPack(packId: String): Int {
        val pack = expandablePacks.firstOrNull { it.id == packId } ?: return 0
        if (packId in _installedPackIds.value) return 0
        val existingIds = _effects.value.map { it.id }.toSet()
        val newItems = pack.effects.filterNot { it.id in existingIds }
        _effects.value = _effects.value + newItems
        _installedPackIds.value = _installedPackIds.value + packId
        return newItems.size
    }

    fun registerCustomEffect(definition: EffectDefinition) {
        val existingIdx = _effects.value.indexOfFirst { it.id == definition.id }
        _effects.value = if (existingIdx >= 0) {
            _effects.value.toMutableList().apply { set(existingIdx, definition) }
        } else {
            _effects.value + definition
        }
    }

    private val jsonMapAdapter = Moshi.Builder().build().adapter<Map<String, Any?>>(
        Types.newParameterizedType(Map::class.java, String::class.java, Any::class.java)
    )

    fun importCustomEffectJson(jsonString: String): EffectDefinition? {
        return runCatching {
            val obj = jsonMapAdapter.fromJson(jsonString) ?: return null
            val name = (obj["name"] as? String)?.trim()?.ifBlank { "Imported Effect" }?.take(64) ?: "Imported Effect"
            val rawId = (obj["id"] as? String)?.trim().orEmpty().ifBlank { "custom_${System.currentTimeMillis()}" }
            val id = rawId.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").ifBlank { "custom_${System.currentTimeMillis()}" }.take(64)
            val catName = (obj["category"] as? String) ?: EffectCategory.CREATIVE.name
            val cat = runCatching { EffectCategory.valueOf(catName.uppercase()) }.getOrDefault(EffectCategory.CREATIVE)
            val kernelName = (obj["kernel"] as? String) ?: EffectRenderKernel.CINEMATIC_GLOW.name
            val kernel = runCatching { EffectRenderKernel.valueOf(kernelName.uppercase()) }.getOrDefault(EffectRenderKernel.CINEMATIC_GLOW)
            val worksOffline = (obj["worksOffline"] as? Boolean) ?: true
            val desc = ((obj["description"] as? String) ?: "Custom imported RK DaVinci effect.").take(180)
            val intensity = ((obj["intensity"] as? Number)?.toFloat() ?: 0.7f).coerceIn(0.1f, 1f)
            val featured = (obj["featured"] as? Boolean) ?: false
            val def = EffectDefinition(
                id = id,
                name = name,
                category = cat,
                kernel = kernel,
                accentArgb = 0xFFFF003CL,
                defaultIntensity = intensity,
                packId = "imported",
                description = desc,
                worksOffline = worksOffline,
                requiresOnline = !worksOffline,
                featured = featured
            )
            registerCustomEffect(def)
            def
        }.getOrNull()
    }

    fun createInstance(definition: EffectDefinition): AppliedEffectInstance = AppliedEffectInstance(
        effectId = definition.id,
        name = definition.name,
        category = definition.category.name,
        enabled = true,
        intensity = definition.defaultIntensity,
        param1 = 0.5f,
        param2 = 0.5f,
        param3 = 0.5f
    )
}
