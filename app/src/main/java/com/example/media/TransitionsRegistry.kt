package com.example.media

import com.example.model.TransitionDirection
import com.example.model.TransitionType
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

enum class TransitionCategory(val label: String) {
    BASIC("Basic"),
    SMOOTH("Smooth"),
    ZOOM("Zoom"),
    SLIDE("Slide"),
    PUSH("Push"),
    WIPE("Wipe"),
    SPIN("Spin"),
    ROTATION("Rotation"),
    BLUR("Blur"),
    GLITCH("Glitch"),
    FLASH("Flash"),
    LIGHT_LEAK("Light Leak"),
    LIGHT("Light"),
    CINEMATIC("Cinematic"),
    CAMERA_MOVEMENT("Camera Move"),
    STYLE_3D("3D Style"),
    CREATIVE("Creative")
}

enum class TransitionKernel {
    CUT,
    FADE,
    CROSS_DISSOLVE,
    DIP_TO_BLACK,
    DIP_TO_WHITE,
    ZOOM_IN,
    ZOOM_OUT,
    SMOOTH_ZOOM,
    DYNAMIC_ZOOM,
    ZOOM_BLUR,
    SLIDE_LEFT,
    SLIDE_RIGHT,
    SLIDE_UP,
    SLIDE_DOWN,
    SPIN,
    ROTATE_IN,
    ROTATE_OUT,
    ROTATION_3D,
    GLITCH_TRANSITION,
    RGB_GLITCH,
    DIGITAL_DISTORTION,
    FLASH,
    LIGHT_LEAK,
    FILM_BURN,
    WHITE_FLASH,
    BLUR_IN,
    BLUR_OUT,
    MOTION_BLUR,
    WARP,
    MORPH,
    MASK_REVEAL,
    RADIAL_WIPE,
    SHAPE_REVEAL,
    LIQUID,
    // Expanded RK DaVinci real frame-evaluated transition kernels
    SMOOTH_DISSOLVE,
    SMOOTH_PULL,
    PUSH_LEFT,
    PUSH_RIGHT,
    PUSH_UP,
    PUSH_DOWN,
    WIPE_LEFT,
    WIPE_RIGHT,
    WIPE_UP,
    WIPE_DOWN,
    BARN_DOORS,
    IRIS_CIRCLE,
    WHIP_PAN,
    CAMERA_SHAKE_CUT,
    DOLLY_ZOOM,
    TILT_SWEEP,
    CUBE_3D,
    FLIP_3D,
    PAGE_TURN_3D,
    CINEMA_BARS,
    CHROMATIC_FLASH,
    PRISM_SPLIT,
    LENS_FLARE_SWEEP
}

data class TransitionDefinition(
    val id: String,
    val name: String,
    val category: TransitionCategory,
    val kernel: TransitionKernel,
    val accentArgb: Long,
    val defaultDurationMs: Long = 600L,
    val defaultDirection: TransitionDirection = TransitionDirection.LEFT,
    val packId: String = "core",
    val description: String = "",
    val supportsDirection: Boolean = true,
    val worksOffline: Boolean = true,
    val featured: Boolean = false
)

data class TransitionPackDefinition(
    val id: String,
    val name: String,
    val description: String,
    val transitions: List<TransitionDefinition>
)

data class EvaluatedTransitionFrame(
    val scaleX: Float = 1f,
    val scaleY: Float = 1f,
    val translateXFrac: Float = 0f,
    val translateYFrac: Float = 0f,
    val rotationDeg: Float = 0f,
    val rotationYDeg: Float = 0f,
    val alpha: Float = 1f,
    val blurDp: Float = 0f,
    val flashWhiteAlpha: Float = 0f,
    val dipBlackAlpha: Float = 0f,
    val warmLeakAlpha: Float = 0f,
    val glitchShiftPx: Float = 0f,
    val wipeRevealFraction: Float = 1f,
    val radialRevealFraction: Float = 1f
)

/**
 * Modular, expandable RK DaVinci Transitions Registry supporting 65+ real transitions
 * across 17 categories, installable packs, real usage tracking, favorites, recents,
 * and identical math across Preview Player, Live Timeline, and Media3 Hardware Export.
 */
object TransitionsRegistry {

    private val coreTransitions: List<TransitionDefinition> = listOf(
        // BASIC (5)
        TransitionDefinition("cut", "Hard Cut", TransitionCategory.BASIC, TransitionKernel.CUT, 0xFF94A3B8L, 100L, supportsDirection = false, description = "Instant frame-accurate cut between clips."),
        TransitionDefinition("fade", "Fade", TransitionCategory.BASIC, TransitionKernel.FADE, 0xFFE2E8F0L, 650L, supportsDirection = false, description = "Classic smooth opacity fade into incoming shot.", featured = true),
        TransitionDefinition("cross_dissolve", "Cross Dissolve", TransitionCategory.BASIC, TransitionKernel.CROSS_DISSOLVE, 0xFFCBD5E1L, 700L, supportsDirection = false, description = "Seamless broadcast blend between two scenes.", featured = true),
        TransitionDefinition("dip_to_black", "Dip to Black", TransitionCategory.BASIC, TransitionKernel.DIP_TO_BLACK, 0xFF475569L, 800L, supportsDirection = false, description = "Cinematic fade through pure black between story acts."),
        TransitionDefinition("dip_to_white", "Dip to White", TransitionCategory.BASIC, TransitionKernel.DIP_TO_WHITE, 0xFFFFFFFFL, 750L, supportsDirection = false, description = "Dreamy luminous dip through soft white."),

        // SMOOTH (4)
        TransitionDefinition("smooth_dissolve", "Silk Dissolve", TransitionCategory.SMOOTH, TransitionKernel.SMOOTH_DISSOLVE, 0xFF60A5FAL, 750L, supportsDirection = false, description = "Velvety S-curve blend with micro scale settle.", featured = true),
        TransitionDefinition("smooth_pull", "Smooth Pull", TransitionCategory.SMOOTH, TransitionKernel.SMOOTH_PULL, 0xFF38BDF8L, 650L, TransitionDirection.IN, description = "Gentle inertial camera pull linking continuous motion."),
        TransitionDefinition("smooth_zoom", "Smooth Zoom", TransitionCategory.SMOOTH, TransitionKernel.SMOOTH_ZOOM, 0xFFF43F5EL, 650L, TransitionDirection.IN, description = "Fluid optical zoom transition with soft opacity ramp.", featured = true),
        TransitionDefinition("smooth_morph", "Organic Morph", TransitionCategory.SMOOTH, TransitionKernel.MORPH, 0xFF10B981L, 650L, supportsDirection = false, description = "Soft aspect-stretch morph with brief motion blur peak."),

        // ZOOM (5)
        TransitionDefinition("zoom_in", "Zoom In", TransitionCategory.ZOOM, TransitionKernel.ZOOM_IN, 0xFFFF003CL, 550L, TransitionDirection.IN, description = "Energetic forward punch-in zoom into incoming clip.", featured = true),
        TransitionDefinition("zoom_out", "Zoom Out", TransitionCategory.ZOOM, TransitionKernel.ZOOM_OUT, 0xFFFF455EL, 550L, TransitionDirection.OUT, description = "Wide pullback zoom revealing the next scene."),
        TransitionDefinition("dynamic_zoom", "Dynamic Bounce Zoom", TransitionCategory.ZOOM, TransitionKernel.DYNAMIC_ZOOM, 0xFFFF102AL, 500L, TransitionDirection.IN, description = "Overshoot zoom pulse with subtle Dutch-angle snap."),
        TransitionDefinition("zoom_blur", "Hyper Zoom Blur", TransitionCategory.ZOOM, TransitionKernel.ZOOM_BLUR, 0xFFFB7185L, 600L, TransitionDirection.IN, description = "High-velocity radial zoom paired with optical motion blur."),
        TransitionDefinition("dolly_zoom", "Vertigo Dolly Zoom", TransitionCategory.ZOOM, TransitionKernel.DOLLY_ZOOM, 0xFFE11D48L, 700L, TransitionDirection.IN, description = "Dramatic cinema dolly-zoom perspective surge."),

        // SLIDE (4)
        TransitionDefinition("slide_left", "Slide Left", TransitionCategory.SLIDE, TransitionKernel.SLIDE_LEFT, 0xFF38BDF8L, 500L, TransitionDirection.LEFT, description = "Clean directional slide entering from the right edge."),
        TransitionDefinition("slide_right", "Slide Right", TransitionCategory.SLIDE, TransitionKernel.SLIDE_RIGHT, 0xFF0EA5E9L, 500L, TransitionDirection.RIGHT, description = "Clean directional slide entering from the left edge."),
        TransitionDefinition("slide_up", "Slide Up", TransitionCategory.SLIDE, TransitionKernel.SLIDE_UP, 0xFF22D3EEL, 500L, TransitionDirection.UP, description = "Vertical swipe-up reveal ideal for Reels and Shorts."),
        TransitionDefinition("slide_down", "Slide Down", TransitionCategory.SLIDE, TransitionKernel.SLIDE_DOWN, 0xFF06B6D4L, 500L, TransitionDirection.DOWN, description = "Vertical drop-down slide with smooth deceleration."),

        // PUSH (4)
        TransitionDefinition("push_left", "Push Left", TransitionCategory.PUSH, TransitionKernel.PUSH_LEFT, 0xFF0284C7L, 520L, TransitionDirection.LEFT, description = "Incoming clip physically pushes outgoing frame off left."),
        TransitionDefinition("push_right", "Push Right", TransitionCategory.PUSH, TransitionKernel.PUSH_RIGHT, 0xFF0369A1L, 520L, TransitionDirection.RIGHT, description = "Incoming clip physically pushes outgoing frame off right."),
        TransitionDefinition("push_up", "Push Up", TransitionCategory.PUSH, TransitionKernel.PUSH_UP, 0xFF0891B2L, 520L, TransitionDirection.UP, description = "Vertical upward push matching social feed gestures."),
        TransitionDefinition("push_down", "Push Down", TransitionCategory.PUSH, TransitionKernel.PUSH_DOWN, 0xFF0E7490L, 520L, TransitionDirection.DOWN, description = "Vertical downward push between full-screen shots."),

        // WIPE (6)
        TransitionDefinition("wipe_left", "Linear Wipe Left", TransitionCategory.WIPE, TransitionKernel.WIPE_LEFT, 0xFF14B8A6L, 600L, TransitionDirection.LEFT, description = "Crisp editorial wipe sweeping across the frame."),
        TransitionDefinition("wipe_right", "Linear Wipe Right", TransitionCategory.WIPE, TransitionKernel.WIPE_RIGHT, 0xFF0D9488L, 600L, TransitionDirection.RIGHT, description = "Reverse editorial linear wipe revealing Clip B."),
        TransitionDefinition("wipe_up", "Vertical Wipe Up", TransitionCategory.WIPE, TransitionKernel.WIPE_UP, 0xFF2DD4BFL, 600L, TransitionDirection.UP, description = "Rising curtain wipe uncovering the next shot."),
        TransitionDefinition("wipe_down", "Vertical Wipe Down", TransitionCategory.WIPE, TransitionKernel.WIPE_DOWN, 0xFF5EEAD4L, 600L, TransitionDirection.DOWN, description = "Descending curtain wipe for chapter transitions."),
        TransitionDefinition("barn_doors", "Cinema Barn Doors", TransitionCategory.WIPE, TransitionKernel.BARN_DOORS, 0xFFF59E0BL, 680L, supportsDirection = false, description = "Symmetrical center split opening like theatrical curtains."),
        TransitionDefinition("iris_circle", "Iris Circle Wipe", TransitionCategory.WIPE, TransitionKernel.IRIS_CIRCLE, 0xFFFB923CL, 650L, supportsDirection = false, description = "Classic cinema circular iris expanding from center."),

        // SPIN & ROTATION (5)
        TransitionDefinition("spin", "360° Whip Spin", TransitionCategory.SPIN, TransitionKernel.SPIN, 0xFFA855F7L, 550L, TransitionDirection.RIGHT, description = "High-energy rotational spin with slight zoom surge.", featured = true),
        TransitionDefinition("spin_ccw", "Reverse Spin", TransitionCategory.SPIN, TransitionKernel.SPIN, 0xFF9333EAL, 550L, TransitionDirection.LEFT, description = "Counter-clockwise kinetic whip rotation."),
        TransitionDefinition("rotate_in", "Rotate In", TransitionCategory.ROTATION, TransitionKernel.ROTATE_IN, 0xFFC084FCL, 550L, TransitionDirection.IN, description = "Quarter-turn swing inward settling onto horizon."),
        TransitionDefinition("rotate_out", "Rotate Out", TransitionCategory.ROTATION, TransitionKernel.ROTATE_OUT, 0xFF8B5CF6L, 550L, TransitionDirection.OUT, description = "Wide expanding rotational cut into next beat."),
        TransitionDefinition("rotation_3d", "3D Swivel Flip", TransitionCategory.ROTATION, TransitionKernel.ROTATION_3D, 0xFFE879F9L, 650L, TransitionDirection.LEFT, description = "3D Y-axis card rotation between scenes."),

        // BLUR (4)
        TransitionDefinition("blur_in", "Focus Blur In", TransitionCategory.BLUR, TransitionKernel.BLUR_IN, 0xFF60A5FAL, 600L, supportsDirection = false, description = "Rack-focus blur resolving crisply into the incoming clip."),
        TransitionDefinition("blur_out", "Defocus Blur Out", TransitionCategory.BLUR, TransitionKernel.BLUR_OUT, 0xFF818CF8L, 600L, supportsDirection = false, description = "Soft optical defocus swell across the cut point."),
        TransitionDefinition("motion_blur_trans", "Motion Blur Whip", TransitionCategory.BLUR, TransitionKernel.MOTION_BLUR, 0xFF34D399L, 520L, TransitionDirection.LEFT, description = "Directional shutter smear bridging fast action cuts."),
        TransitionDefinition("prism_split_blur", "Prism Blur Split", TransitionCategory.BLUR, TransitionKernel.PRISM_SPLIT, 0xFF8B5CF6L, 580L, TransitionDirection.RIGHT, description = "Refracted prism blur burst between contrasting scenes."),

        // GLITCH (4)
        TransitionDefinition("glitch_transition", "Glitch Cut", TransitionCategory.GLITCH, TransitionKernel.GLITCH_TRANSITION, 0xFFFF003CL, 450L, description = "High-frequency horizontal signal tear between clips.", featured = true),
        TransitionDefinition("rgb_glitch", "RGB Split Glitch", TransitionCategory.GLITCH, TransitionKernel.RGB_GLITCH, 0xFF00E5FFL, 450L, description = "Aggressive chromatic channel jitter and scale snap."),
        TransitionDefinition("digital_distortion", "Signal Corruption", TransitionCategory.GLITCH, TransitionKernel.DIGITAL_DISTORTION, 0xFFEC4899L, 500L, description = "Broadcast frame-drop distortion burst."),
        TransitionDefinition("chromatic_flash_glitch", "Chromatic Flash Cut", TransitionCategory.GLITCH, TransitionKernel.CHROMATIC_FLASH, 0xFFE040FBL, 420L, description = "Glitch offset combined with bright strobe exposure peak."),

        // FLASH (3)
        TransitionDefinition("flash", "Camera Strobe Flash", TransitionCategory.FLASH, TransitionKernel.FLASH, 0xFFFFC107L, 380L, supportsDirection = false, description = "Sharp paparazzi flash bridging beat-synced cuts.", featured = true),
        TransitionDefinition("white_flash", "Pure White Flash", TransitionCategory.FLASH, TransitionKernel.WHITE_FLASH, 0xFFFFFFFFL, 350L, supportsDirection = false, description = "Clean full-exposure white flash spike."),
        TransitionDefinition("chromatic_flash", "Neon Pulse Flash", TransitionCategory.FLASH, TransitionKernel.CHROMATIC_FLASH, 0xFFFF102AL, 420L, supportsDirection = false, description = "Flash pop paired with micro glitch impact."),

        // LIGHT LEAK & LIGHT (4)
        TransitionDefinition("light_leak", "Warm Light Leak", TransitionCategory.LIGHT_LEAK, TransitionKernel.LIGHT_LEAK, 0xFFFF6D00L, 650L, supportsDirection = false, description = "Organic golden 35mm film gate light bleed.", featured = true),
        TransitionDefinition("film_burn", "Analog Film Burn", TransitionCategory.LIGHT_LEAK, TransitionKernel.FILM_BURN, 0xFFFF4500L, 700L, supportsDirection = false, description = "fiery amber-red celluloid burn across the edit point."),
        TransitionDefinition("lens_flare_sweep", "Anamorphic Flare Sweep", TransitionCategory.LIGHT, TransitionKernel.LENS_FLARE_SWEEP, 0xFF38BDF8L, 620L, TransitionDirection.LEFT, description = "Luminous optical flare gliding across the frame."),
        TransitionDefinition("golden_leak_soft", "Golden Hour Wash", TransitionCategory.LIGHT, TransitionKernel.LIGHT_LEAK, 0xFFF59E0BL, 780L, supportsDirection = false, description = "Gentle sunset amber wash for travel and wedding edits."),

        // CINEMATIC (4)
        TransitionDefinition("cinema_bars", "Widescreen Cinema Cut", TransitionCategory.CINEMATIC, TransitionKernel.CINEMA_BARS, 0xFFFF102AL, 720L, supportsDirection = false, description = "Dramatic letterbox dip transitioning between movie scenes.", featured = true),
        TransitionDefinition("cinema_fade_noir", "Noir Dip Dissolve", TransitionCategory.CINEMATIC, TransitionKernel.DIP_TO_BLACK, 0xFF1E293BL, 900L, supportsDirection = false, description = "Slow theatrical dip to obsidian black."),
        TransitionDefinition("cinema_rack_focus", "Cinema Rack Focus", TransitionCategory.CINEMATIC, TransitionKernel.BLUR_IN, 0xFFD4AF37L, 720L, supportsDirection = false, description = "Optical lens focus pull from blurry to razor sharp."),
        TransitionDefinition("cinema_burn_splice", "35mm Splice Burn", TransitionCategory.CINEMATIC, TransitionKernel.FILM_BURN, 0xFFFF3D00L, 650L, supportsDirection = false, description = "Authentic projector reel splice warm flash."),

        // CAMERA MOVEMENT (4)
        TransitionDefinition("whip_pan", "Whip Pan Swipe", TransitionCategory.CAMERA_MOVEMENT, TransitionKernel.WHIP_PAN, 0xFF38BDF8L, 420L, TransitionDirection.LEFT, description = "Rapid horizontal camera whip with heavy shutter blur.", featured = true),
        TransitionDefinition("camera_shake_cut", "Impact Camera Shake", TransitionCategory.CAMERA_MOVEMENT, TransitionKernel.CAMERA_SHAKE_CUT, 0xFFFF3D00L, 450L, supportsDirection = false, description = "Punchy handheld impact jolt masking aggressive action cuts."),
        TransitionDefinition("tilt_sweep", "Vertical Tilt Sweep", TransitionCategory.CAMERA_MOVEMENT, TransitionKernel.TILT_SWEEP, 0xFF22D3EEL, 480L, TransitionDirection.UP, description = "Fast vertical gimbal tilt sweep between locations."),
        TransitionDefinition("dolly_push_cam", "Gimbal Dolly Push", TransitionCategory.CAMERA_MOVEMENT, TransitionKernel.DOLLY_ZOOM, 0xFF0EA5E9L, 580L, TransitionDirection.IN, description = "Smooth forward gimbal rush entering the next shot."),

        // 3D STYLE (4)
        TransitionDefinition("cube_3d", "3D Cube Rotate", TransitionCategory.STYLE_3D, TransitionKernel.CUBE_3D, 0xFFA855F7L, 680L, TransitionDirection.LEFT, description = "3D perspective cube rotation between Clip A and Clip B.", featured = true),
        TransitionDefinition("flip_3d", "3D Card Flip", TransitionCategory.STYLE_3D, TransitionKernel.FLIP_3D, 0xFFE879F9L, 640L, TransitionDirection.RIGHT, description = "Crisp 180-degree 3D card turn revealing next clip."),
        TransitionDefinition("page_turn_3d", "3D Page Turn", TransitionCategory.STYLE_3D, TransitionKernel.PAGE_TURN_3D, 0xFF6366F1L, 720L, TransitionDirection.LEFT, description = "Editorial 3D page-peel perspective reveal."),
        TransitionDefinition("swivel_3d", "3D Swivel Door", TransitionCategory.STYLE_3D, TransitionKernel.ROTATION_3D, 0xFFC084FCL, 660L, TransitionDirection.LEFT, description = "Hinged 3D spatial door swing transition."),

        // CREATIVE (6)
        TransitionDefinition("warp", "Kinetic Warp", TransitionCategory.CREATIVE, TransitionKernel.WARP, 0xFFF59E0BL, 600L, description = "Elastic lens stretch and twist across the cut."),
        TransitionDefinition("morph", "Fluid Morph", TransitionCategory.CREATIVE, TransitionKernel.MORPH, 0xFF10B981L, 650L, description = "Smooth organic stretch-and-blur morph."),
        TransitionDefinition("mask_reveal", "Mask Reveal", TransitionCategory.CREATIVE, TransitionKernel.MASK_REVEAL, 0xFF14B8A6L, 650L, description = "Clean directional mask edge uncover."),
        TransitionDefinition("radial_wipe", "Radial Sweep", TransitionCategory.CREATIVE, TransitionKernel.RADIAL_WIPE, 0xFFFB923CL, 650L, description = "Expanding circular spotlight reveal."),
        TransitionDefinition("shape_reveal", "Geometric Reveal", TransitionCategory.CREATIVE, TransitionKernel.SHAPE_REVEAL, 0xFFEC4899L, 650L, description = "Dynamic radial geometric mask expansion."),
        TransitionDefinition("liquid", "Liquid Ripple", TransitionCategory.CREATIVE, TransitionKernel.LIQUID, 0xFF38BDF8L, 700L, description = "Fluid oscillating liquid distortion blend.")
    )

    val expandablePacks: List<TransitionPackDefinition> = listOf(
        TransitionPackDefinition(
            id = "tpack_speed_reels",
            name = "Hyper Reels Speed Pack",
            description = "Whip Zoom, Cyber Snap Glitch, and Cinema Flash Cut.",
            transitions = listOf(
                TransitionDefinition("whip_zoom_pro", "Whip Zoom Pro", TransitionCategory.ZOOM, TransitionKernel.ZOOM_BLUR, 0xFFFF003CL, 360L, TransitionDirection.IN, "tpack_speed_reels", "Ultra-fast beat-synced whip zoom."),
                TransitionDefinition("cyber_snap_glitch", "Cyber Snap", TransitionCategory.GLITCH, TransitionKernel.RGB_GLITCH, 0xFF00E5FFL, 320L, TransitionDirection.LEFT, "tpack_speed_reels", "Razor-sharp cyber RGB glitch snap."),
                TransitionDefinition("cinema_flash_cut", "Cinema Flash Cut", TransitionCategory.LIGHT_LEAK, TransitionKernel.LIGHT_LEAK, 0xFFFF6D00L, 420L, TransitionDirection.RIGHT, "tpack_speed_reels", "Warm film burn flash cut.")
            )
        ),
        TransitionPackDefinition(
            id = "tpack_director_3d",
            name = "Director 3D & Camera Pack",
            description = "Gimbal Whip Pro, 3D Prism Flip, and Anamorphic Flare Cut.",
            transitions = listOf(
                TransitionDefinition("gimbal_whip_pro", "Gimbal Whip Pro", TransitionCategory.CAMERA_MOVEMENT, TransitionKernel.WHIP_PAN, 0xFF38BDF8L, 380L, TransitionDirection.RIGHT, "tpack_director_3d", "High-shutter handheld gimbal whip."),
                TransitionDefinition("prism_flip_3d", "3D Prism Flip", TransitionCategory.STYLE_3D, TransitionKernel.CUBE_3D, 0xFFA855F7L, 580L, TransitionDirection.LEFT, "tpack_director_3d", "3D angular prism tumble between clips."),
                TransitionDefinition("flare_cut_pro", "Anamorphic Flare Cut", TransitionCategory.CINEMATIC, TransitionKernel.LENS_FLARE_SWEEP, 0xFFFF102AL, 540L, TransitionDirection.LEFT, "tpack_director_3d", "Blue-crimson cinema lens flare bridge.")
            )
        )
    )

    private val _transitions = MutableStateFlow(coreTransitions)
    val transitions: StateFlow<List<TransitionDefinition>> = _transitions.asStateFlow()

    private val _installedPackIds = MutableStateFlow<Set<String>>(emptySet())
    val installedPackIds: StateFlow<Set<String>> = _installedPackIds.asStateFlow()

    private val _favoriteIds = MutableStateFlow<Set<String>>(setOf("cross_dissolve", "smooth_zoom", "rgb_glitch", "light_leak", "whip_pan"))
    val favoriteIds: StateFlow<Set<String>> = _favoriteIds.asStateFlow()

    private val _recentIds = MutableStateFlow<List<String>>(emptyList())
    val recentIds: StateFlow<List<String>> = _recentIds.asStateFlow()

    private val _usageCounts = MutableStateFlow<Map<String, Int>>(emptyMap())
    val usageCounts: StateFlow<Map<String, Int>> = _usageCounts.asStateFlow()

    fun findById(id: String): TransitionDefinition? = _transitions.value.firstOrNull { it.id == id }

    fun resolveForClip(transitionId: String, legacyType: String): TransitionDefinition? {
        if (transitionId.isNotBlank() && transitionId != "none") {
            findById(transitionId)?.let { return it }
        }
        val mapped = when (runCatching { TransitionType.valueOf(legacyType) }.getOrDefault(TransitionType.NONE)) {
            TransitionType.NONE -> return null
            TransitionType.FADE -> "fade"
            TransitionType.DISSOLVE -> "cross_dissolve"
            TransitionType.ZOOM -> "smooth_zoom"
            TransitionType.SLIDE -> "slide_left"
            TransitionType.BLUR -> "blur_in"
            TransitionType.SPIN -> "spin"
            TransitionType.WIPE -> "wipe_left"
            TransitionType.GLITCH -> "rgb_glitch"
        }
        return findById(mapped)
    }

    fun toggleFavorite(id: String) {
        val cur = _favoriteIds.value
        _favoriteIds.value = if (id in cur) cur - id else cur + id
    }

    fun recordRecent(id: String) {
        _recentIds.value = (listOf(id) + _recentIds.value.filterNot { it == id }).take(16)
        val counts = _usageCounts.value.toMutableMap()
        counts[id] = (counts[id] ?: 0) + 1
        _usageCounts.value = counts
    }

    fun mostUsedTransitions(): List<TransitionDefinition> {
        val counts = _usageCounts.value
        if (counts.isEmpty()) return emptyList()
        return _transitions.value
            .filter { (counts[it.id] ?: 0) > 0 }
            .sortedByDescending { counts[it.id] ?: 0 }
    }

    fun toggleFeatured(id: String) {
        _transitions.value = _transitions.value.map {
            if (it.id == id) it.copy(featured = !it.featured) else it
        }
    }

    fun setOfflineAvailability(id: String, worksOffline: Boolean) {
        _transitions.value = _transitions.value.map {
            if (it.id == id) it.copy(worksOffline = worksOffline) else it
        }
    }

    fun registerCustomTransition(definition: TransitionDefinition) {
        val idx = _transitions.value.indexOfFirst { it.id == definition.id }
        _transitions.value = if (idx >= 0) {
            _transitions.value.toMutableList().apply { set(idx, definition) }
        } else {
            _transitions.value + definition
        }
    }

    private val jsonMapAdapter = Moshi.Builder().build().adapter<Map<String, Any?>>(
        Types.newParameterizedType(Map::class.java, String::class.java, Any::class.java)
    )

    fun importCustomTransitionJson(jsonString: String): TransitionDefinition? {
        return runCatching {
            val obj = jsonMapAdapter.fromJson(jsonString) ?: return null
            val name = (obj["name"] as? String)?.trim()?.ifBlank { "Custom Transition" }?.take(64) ?: "Custom Transition"
            val rawId = (obj["id"] as? String)?.trim().orEmpty().ifBlank { "custom_tr_${System.currentTimeMillis()}" }
            val id = rawId.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").ifBlank { "custom_tr_${System.currentTimeMillis()}" }.take(64)
            val cat = runCatching { TransitionCategory.valueOf(((obj["category"] as? String) ?: "CREATIVE").uppercase()) }
                .getOrDefault(TransitionCategory.CREATIVE)
            val kernel = runCatching { TransitionKernel.valueOf(((obj["kernel"] as? String) ?: "SMOOTH_ZOOM").uppercase()) }
                .getOrDefault(TransitionKernel.SMOOTH_ZOOM)
            val durationMs = ((obj["defaultDurationMs"] as? Number) ?: (obj["durationMs"] as? Number))
                ?.toLong()?.coerceIn(150L, 2500L) ?: 600L
            val def = TransitionDefinition(
                id = id,
                name = name,
                category = cat,
                kernel = kernel,
                accentArgb = 0xFFFF102AL,
                defaultDurationMs = durationMs,
                packId = "imported",
                description = ((obj["description"] as? String) ?: "Custom imported transition.").take(180),
                worksOffline = (obj["worksOffline"] as? Boolean) ?: true,
                featured = (obj["featured"] as? Boolean) ?: false
            )
            registerCustomTransition(def)
            def
        }.getOrNull()
    }

    fun installPack(packId: String): Int {
        val pack = expandablePacks.firstOrNull { it.id == packId } ?: return 0
        if (packId in _installedPackIds.value) return 0
        val existing = _transitions.value.map { it.id }.toSet()
        val added = pack.transitions.filterNot { it.id in existing }
        _transitions.value = _transitions.value + added
        _installedPackIds.value = _installedPackIds.value + packId
        return added.size
    }

    /**
     * Evaluates real frame-accurate transition parameters for unified two-clip preview,
     * live editor timeline, and Media3 Transformer hardware export.
     * @param progress 0f (start of clip) .. 1f (transition complete)
     */
    fun evaluateFrame(
        definition: TransitionDefinition?,
        progress: Float,
        direction: TransitionDirection,
        intensity: Float
    ): EvaluatedTransitionFrame {
        if (definition == null || progress >= 0.999f) return EvaluatedTransitionFrame()
        val p = progress.coerceIn(0f, 1f)
        val eased = p * p * (3f - 2f * p) // Smoothstep
        val safeIntensity = intensity.coerceIn(0.2f, 1.5f)
        val inv = (1f - eased) * safeIntensity
        val dirSignX = when (direction) {
            TransitionDirection.LEFT -> 1f
            TransitionDirection.RIGHT -> -1f
            else -> 1f
        }
        val dirSignY = when (direction) {
            TransitionDirection.UP -> 1f
            TransitionDirection.DOWN -> -1f
            else -> 1f
        }

        return when (definition.kernel) {
            TransitionKernel.CUT -> EvaluatedTransitionFrame()
            TransitionKernel.FADE, TransitionKernel.CROSS_DISSOLVE ->
                EvaluatedTransitionFrame(alpha = (1f - inv).coerceIn(0.05f, 1f))
            TransitionKernel.SMOOTH_DISSOLVE ->
                EvaluatedTransitionFrame(
                    scaleX = 1.04f - 0.04f * eased,
                    scaleY = 1.04f - 0.04f * eased,
                    alpha = (0.1f + 0.9f * eased).coerceIn(0.05f, 1f)
                )
            TransitionKernel.SMOOTH_PULL ->
                EvaluatedTransitionFrame(
                    scaleX = (1.30f - 0.30f * eased).coerceAtLeast(0.5f),
                    scaleY = (1.30f - 0.30f * eased).coerceAtLeast(0.5f),
                    blurDp = sin(p * PI).toFloat() * 6f * safeIntensity,
                    alpha = (0.25f + 0.75f * eased)
                )
            TransitionKernel.DIP_TO_BLACK ->
                EvaluatedTransitionFrame(dipBlackAlpha = inv.coerceIn(0f, 1f))
            TransitionKernel.DIP_TO_WHITE ->
                EvaluatedTransitionFrame(flashWhiteAlpha = inv.coerceIn(0f, 1f))
            TransitionKernel.ZOOM_IN ->
                EvaluatedTransitionFrame(scaleX = 1f + inv * 0.9f, scaleY = 1f + inv * 0.9f, alpha = (0.35f + 0.65f * eased))
            TransitionKernel.ZOOM_OUT ->
                EvaluatedTransitionFrame(scaleX = (1f - inv * 0.45f).coerceAtLeast(0.4f), scaleY = (1f - inv * 0.45f).coerceAtLeast(0.4f), alpha = (0.35f + 0.65f * eased))
            TransitionKernel.SMOOTH_ZOOM ->
                EvaluatedTransitionFrame(scaleX = 0.65f + 0.35f * eased, scaleY = 0.65f + 0.35f * eased, alpha = (0.4f + 0.6f * eased))
            TransitionKernel.DYNAMIC_ZOOM -> {
                val overshoot = 1f + sin(eased * PI).toFloat() * 0.35f * safeIntensity
                EvaluatedTransitionFrame(scaleX = overshoot, scaleY = overshoot, rotationDeg = inv * 12f)
            }
            TransitionKernel.ZOOM_BLUR ->
                EvaluatedTransitionFrame(scaleX = 1f + inv * 0.65f, scaleY = 1f + inv * 0.65f, blurDp = inv * 14f)
            TransitionKernel.DOLLY_ZOOM ->
                EvaluatedTransitionFrame(
                    scaleX = 1f + sin(eased * PI).toFloat() * 0.48f * safeIntensity,
                    scaleY = 1f + sin(eased * PI).toFloat() * 0.28f * safeIntensity,
                    blurDp = sin(p * PI).toFloat() * 8f * safeIntensity,
                    alpha = (0.25f + 0.75f * eased)
                )
            TransitionKernel.SLIDE_LEFT, TransitionKernel.PUSH_LEFT ->
                EvaluatedTransitionFrame(translateXFrac = inv * dirSignX)
            TransitionKernel.SLIDE_RIGHT, TransitionKernel.PUSH_RIGHT ->
                EvaluatedTransitionFrame(translateXFrac = -inv * dirSignX)
            TransitionKernel.SLIDE_UP, TransitionKernel.PUSH_UP ->
                EvaluatedTransitionFrame(translateYFrac = inv * dirSignY)
            TransitionKernel.SLIDE_DOWN, TransitionKernel.PUSH_DOWN ->
                EvaluatedTransitionFrame(translateYFrac = -inv * dirSignY)
            TransitionKernel.WIPE_LEFT, TransitionKernel.WIPE_RIGHT,
            TransitionKernel.WIPE_UP, TransitionKernel.WIPE_DOWN,
            TransitionKernel.MASK_REVEAL, TransitionKernel.BARN_DOORS ->
                EvaluatedTransitionFrame(wipeRevealFraction = eased)
            TransitionKernel.RADIAL_WIPE, TransitionKernel.SHAPE_REVEAL, TransitionKernel.IRIS_CIRCLE ->
                EvaluatedTransitionFrame(radialRevealFraction = eased)
            TransitionKernel.SPIN ->
                EvaluatedTransitionFrame(rotationDeg = inv * 180f * dirSignX, scaleX = 0.75f + 0.25f * eased, scaleY = 0.75f + 0.25f * eased)
            TransitionKernel.ROTATE_IN ->
                EvaluatedTransitionFrame(rotationDeg = inv * 90f, scaleX = 0.7f + 0.3f * eased, scaleY = 0.7f + 0.3f * eased)
            TransitionKernel.ROTATE_OUT ->
                EvaluatedTransitionFrame(rotationDeg = -inv * 90f, scaleX = 1f + inv * 0.4f, scaleY = 1f + inv * 0.4f)
            TransitionKernel.ROTATION_3D, TransitionKernel.FLIP_3D ->
                EvaluatedTransitionFrame(rotationYDeg = inv * 85f * dirSignX, scaleX = cos(inv * 1.1f).coerceAtLeast(0.25f))
            TransitionKernel.CUBE_3D ->
                EvaluatedTransitionFrame(
                    rotationYDeg = inv * 78f * dirSignX,
                    translateXFrac = inv * 0.65f * dirSignX,
                    scaleX = cos(inv * 0.9f).coerceAtLeast(0.32f),
                    scaleY = (1f - sin(p * PI).toFloat() * 0.08f).coerceAtLeast(0.75f)
                )
            TransitionKernel.PAGE_TURN_3D ->
                EvaluatedTransitionFrame(
                    rotationYDeg = inv * 62f * dirSignX,
                    wipeRevealFraction = eased,
                    scaleX = (0.86f + 0.14f * eased)
                )
            TransitionKernel.GLITCH_TRANSITION, TransitionKernel.RGB_GLITCH, TransitionKernel.DIGITAL_DISTORTION ->
                EvaluatedTransitionFrame(
                    glitchShiftPx = sin(p * 34f) * 26f * inv,
                    scaleX = 1f + inv * 0.14f,
                    scaleY = 1f - inv * 0.06f
                )
            TransitionKernel.CHROMATIC_FLASH ->
                EvaluatedTransitionFrame(
                    glitchShiftPx = sin(p * 28f) * 18f * inv,
                    flashWhiteAlpha = (sin(p * PI).toFloat() * 0.85f * safeIntensity).coerceIn(0f, 1f),
                    scaleX = 1f + inv * 0.18f,
                    scaleY = 1f + inv * 0.18f
                )
            TransitionKernel.FLASH, TransitionKernel.WHITE_FLASH ->
                EvaluatedTransitionFrame(flashWhiteAlpha = (sin(p * PI).toFloat() * 0.95f * safeIntensity).coerceIn(0f, 1f))
            TransitionKernel.LIGHT_LEAK, TransitionKernel.FILM_BURN ->
                EvaluatedTransitionFrame(
                    warmLeakAlpha = (sin(p * PI).toFloat() * 0.9f * safeIntensity).coerceIn(0f, 1f),
                    scaleX = 1f + inv * 0.08f,
                    scaleY = 1f + inv * 0.08f
                )
            TransitionKernel.LENS_FLARE_SWEEP ->
                EvaluatedTransitionFrame(
                    warmLeakAlpha = (sin(p * PI).toFloat() * 0.72f * safeIntensity).coerceIn(0f, 1f),
                    flashWhiteAlpha = (sin(p * PI).toFloat() * 0.35f * safeIntensity).coerceIn(0f, 1f),
                    translateXFrac = inv * 0.18f * dirSignX
                )
            TransitionKernel.CINEMA_BARS ->
                EvaluatedTransitionFrame(
                    dipBlackAlpha = (sin(p * PI).toFloat() * 0.78f * safeIntensity).coerceIn(0f, 1f),
                    scaleX = 1.06f - 0.06f * eased,
                    scaleY = 1.06f - 0.06f * eased
                )
            TransitionKernel.BLUR_IN ->
                EvaluatedTransitionFrame(blurDp = inv * 18f, alpha = (0.4f + 0.6f * eased))
            TransitionKernel.BLUR_OUT ->
                EvaluatedTransitionFrame(blurDp = inv * 14f, scaleX = 1f + inv * 0.2f, scaleY = 1f + inv * 0.2f)
            TransitionKernel.MOTION_BLUR, TransitionKernel.WHIP_PAN ->
                EvaluatedTransitionFrame(translateXFrac = inv * 0.85f * dirSignX, blurDp = inv * 18f)
            TransitionKernel.TILT_SWEEP ->
                EvaluatedTransitionFrame(translateYFrac = inv * 0.85f * dirSignY, blurDp = inv * 16f)
            TransitionKernel.CAMERA_SHAKE_CUT ->
                EvaluatedTransitionFrame(
                    translateXFrac = sin(p * 42f) * 0.14f * inv,
                    translateYFrac = cos(p * 37f) * 0.10f * inv,
                    rotationDeg = sin(p * 31f) * 7f * inv,
                    scaleX = 1f + inv * 0.22f,
                    scaleY = 1f + inv * 0.22f
                )
            TransitionKernel.PRISM_SPLIT ->
                EvaluatedTransitionFrame(
                    glitchShiftPx = sin(p * 18f) * 20f * inv,
                    blurDp = inv * 12f,
                    scaleX = 1f + inv * 0.2f,
                    scaleY = 1f + inv * 0.2f
                )
            TransitionKernel.WARP ->
                EvaluatedTransitionFrame(scaleX = 1f + inv * 0.55f, scaleY = (1f - inv * 0.35f).coerceAtLeast(0.5f), rotationDeg = inv * 18f)
            TransitionKernel.MORPH ->
                EvaluatedTransitionFrame(scaleX = 0.85f + 0.15f * eased, scaleY = 1.15f - 0.15f * eased, blurDp = sin(p * PI).toFloat() * 8f * safeIntensity, alpha = (0.3f + 0.7f * eased))
            TransitionKernel.LIQUID ->
                EvaluatedTransitionFrame(
                    scaleX = 1f + sin(p * 12f) * 0.12f * inv,
                    scaleY = 1f + cos(p * 12f) * 0.12f * inv,
                    blurDp = inv * 8f,
                    alpha = (0.35f + 0.65f * eased)
                )
        }
    }
}
