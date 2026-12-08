package com.example.media

import com.example.model.AspectRatioOption
import com.example.model.TextAnimationPreset
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types

enum class TemplateCategory(val label: String) {
    CINEMATIC_INTRO("Cinematic Intro"),
    YOUTUBE("YouTube"),
    YOUTUBE_SHORTS("YouTube Shorts"),
    INSTAGRAM_REELS("Instagram Reels"),
    TIKTOK("TikTok"),
    TRAVEL("Travel"),
    WEDDING("Wedding"),
    BIRTHDAY("Birthday"),
    BUSINESS("Business"),
    PROMOTIONAL("Promotional"),
    MUSIC_VIDEO("Music Video"),
    GAMING("Gaming"),
    VLOG("Vlog"),
    SOCIAL_MEDIA("Social Media"),
    PHOTO_SLIDESHOW("Photo Slideshow"),
    BEAT_SYNC("Beat Sync"),
    DOCUMENTARY("Documentary"),
    PROFESSIONAL_TITLES("Pro Titles")
}

data class TemplateMediaSlot(
    val id: String,
    val label: String,
    val durationSec: Int,
    val colorStart: Int,
    val colorEnd: Int,
    val accent: Int,
    val sampleSceneKey: String = "cinema_street",
    val mediaHint: String = "Video or Photo"
)

data class TemplateTextSlot(
    val id: String,
    val label: String,
    val defaultText: String,
    val startMs: Long,
    val durationMs: Long,
    val presetName: String = "Neon Title",
    val fontSizeSp: Float = 30f,
    val animation: TextAnimationPreset = TextAnimationPreset.NEON_GLOW,
    val positionY: Float = 0.5f
)

data class StudioTemplateDefinition(
    val id: String,
    val title: String,
    val category: TemplateCategory,
    val description: String,
    val durationSec: Int,
    val aspectRatio: AspectRatioOption,
    val mediaSlots: List<TemplateMediaSlot>,
    val textOverlays: List<TemplateTextSlot>,
    val transitionId: String,
    val effectIds: List<String>,
    val colorPreset: String,
    val audioPreset: String = "Trap Beat 120BPM",
    val requiredAssets: List<String> = emptyList(),
    val worksOffline: Boolean = true,
    val featured: Boolean = false,
    val sampleSceneKey: String = "cinema_street",
    val accentArgb: Long = 0xFFFF102AL,
    val previewVideoUrl: String? = null,
    val packId: String = "core"
)

data class TemplatePackDefinition(
    val id: String,
    val name: String,
    val description: String,
    val templates: List<StudioTemplateDefinition>
)

/**
 * Modular, scalable RK DaVinci Templates Registry supporting 18+ categories and 24+
 * real multi-track editable project templates (replaceable media slots, editable text overlays,
 * transitions, stacked effects, color presets, and beat audio).
 * Tracks only real local user actions (favorites, recents, usage counts) — zero fake popularity data.
 */
object TemplatesRegistry {

    private val coreTemplates: List<StudioTemplateDefinition> = listOf(
        // 1. CINEMATIC INTRO
        StudioTemplateDefinition(
            id = "tpl_cinema_neon_opener",
            title = "Neon Noir Cinema Opener",
            category = TemplateCategory.CINEMATIC_INTRO,
            description = "3-shot anamorphic opener with crimson halation, whip zoom cuts, and kinetic titles.",
            durationSec = 9,
            aspectRatio = AspectRatioOption.LANDSCAPE_16_9,
            mediaSlots = listOf(
                TemplateMediaSlot("s1", "Establishing City Shot", 3, 0xFF140308.toInt(), 0xFF450618.toInt(), 0xFFFF102A.toInt(), "cinema_street"),
                TemplateMediaSlot("s2", "Hero Close-Up", 3, 0xFF0A0D18.toInt(), 0xFF280614.toInt(), 0xFFFF3355.toInt(), "portrait_studio"),
                TemplateMediaSlot("s3", "Wide Reveal", 3, 0xFF1A0904.toInt(), 0xFF42180C.toInt(), 0xFFFF6D00.toInt(), "sunset_coast")
            ),
            textOverlays = listOf(
                TemplateTextSlot("t1", "Studio Credit", "RK DAVINCI PRESENTS", 350L, 2400L, "Cinema Sub", 22f, TextAnimationPreset.FADE, 0.25f),
                TemplateTextSlot("t2", "Main Feature Title", "MIDNIGHT HORIZON", 3300L, 3200L, "Neon Title", 34f, TextAnimationPreset.NEON_GLOW, 0.52f),
                TemplateTextSlot("t3", "Director Tag", "MADE BY RKB", 6600L, 2100L, "Minimal", 18f, TextAnimationPreset.SLIDE_UP, 0.78f)
            ),
            transitionId = "zoom_in",
            effectIds = listOf("anamorphic_look", "film_halation"),
            colorPreset = "Crimson Noir",
            audioPreset = "Cinematic Pulse 110BPM",
            requiredAssets = listOf("3 Video Clips", "Anamorphic & Halation VFX", "Title Font"),
            featured = true,
            sampleSceneKey = "cinema_street",
            accentArgb = 0xFFFF102AL
        ),
        StudioTemplateDefinition(
            id = "tpl_cinema_epic_trailer",
            title = "Blockbuster Action Trailer",
            category = TemplateCategory.CINEMATIC_INTRO,
            description = "High-impact teal & orange trailer with camera shake hits and dramatic dips to black.",
            durationSec = 8,
            aspectRatio = AspectRatioOption.LANDSCAPE_16_9,
            mediaSlots = listOf(
                TemplateMediaSlot("s1", "Act I Hook", 2, 0xFF060E1F.toInt(), 0xFF1F0A1B.toInt(), 0xFF00E5FF.toInt(), "cinema_street"),
                TemplateMediaSlot("s2", "Rising Action", 3, 0xFF1C0C08.toInt(), 0xFF45160E.toInt(), 0xFFFF3D00.toInt(), "sunset_coast"),
                TemplateMediaSlot("s3", "Climax Cut", 3, 0xFF090C14.toInt(), 0xFF330614.toInt(), 0xFFFF102A.toInt(), "portrait_studio")
            ),
            textOverlays = listOf(
                TemplateTextSlot("t1", "Teaser Hook", "THIS SUMMER", 400L, 1800L, "Bold", 26f, TextAnimationPreset.POP, 0.5f),
                TemplateTextSlot("t2", "Trailer Title", "BEYOND THE FRAME", 4800L, 2800L, "Neon Title", 34f, TextAnimationPreset.GLITCH, 0.5f)
            ),
            transitionId = "dip_to_black",
            effectIds = listOf("teal_and_orange", "camera_shake"),
            colorPreset = "Teal & Orange",
            audioPreset = "Trailer Hit 128BPM",
            requiredAssets = listOf("3 Action Clips", "Camera Shake VFX"),
            featured = true,
            sampleSceneKey = "cinema_street",
            accentArgb = 0xFF0EA5E9L
        ),

        // 2. YOUTUBE
        StudioTemplateDefinition(
            id = "tpl_youtube_tech_review",
            title = "YouTube Pro Review Opener",
            category = TemplateCategory.YOUTUBE,
            description = "Clean 16:9 creator intro with smooth zoom cuts, chapter lower-third, and HDR clarity.",
            durationSec = 8,
            aspectRatio = AspectRatioOption.LANDSCAPE_16_9,
            mediaSlots = listOf(
                TemplateMediaSlot("s1", "A-Roll Host Hook", 4, 0xFF0F131A.toInt(), 0xFF232C3D.toInt(), 0xFF38BDF8.toInt(), "portrait_studio"),
                TemplateMediaSlot("s2", "B-Roll Product Showcase", 4, 0xFF141118.toInt(), 0xFF2F1726.toInt(), 0xFFFF102A.toInt(), "cinema_street")
            ),
            textOverlays = listOf(
                TemplateTextSlot("t1", "Episode Title", "FULL STUDIO REVIEW", 450L, 2800L, "Lower Third", 26f, TextAnimationPreset.SLIDE_UP, 0.78f),
                TemplateTextSlot("t2", "Chapter Marker", "01 • FIRST IMPRESSIONS", 4300L, 3000L, "Minimal", 22f, TextAnimationPreset.FADE, 0.18f)
            ),
            transitionId = "smooth_zoom",
            effectIds = listOf("hdr_clarity"),
            colorPreset = "Studio Neutral",
            audioPreset = "Lo-Fi Creator Beat",
            requiredAssets = listOf("2 Landscape Clips", "Lower Third Title"),
            featured = true,
            sampleSceneKey = "portrait_studio",
            accentArgb = 0xFFFF003CL
        ),

        // 3. YOUTUBE SHORTS
        StudioTemplateDefinition(
            id = "tpl_shorts_fast_hook",
            title = "YouTube Shorts Viral Hook",
            category = TemplateCategory.YOUTUBE_SHORTS,
            description = "Vertical 9:16 punchy 3-clip sequence with hyper zoom blur and bold kinetic captions.",
            durationSec = 6,
            aspectRatio = AspectRatioOption.PORTRAIT_9_16,
            mediaSlots = listOf(
                TemplateMediaSlot("s1", "3-Second Hook", 2, 0xFF1A040C.toInt(), 0xFF4F071E.toInt(), 0xFFFF102A.toInt(), "portrait_studio"),
                TemplateMediaSlot("s2", "Main Proof Clip", 2, 0xFF081421.toInt(), 0xFF15324F.toInt(), 0xFF38BDF8.toInt(), "cinema_street"),
                TemplateMediaSlot("s3", "Payoff / CTA", 2, 0xFF1C1006.toInt(), 0xFF47250C.toInt(), 0xFFF59E0B.toInt(), "sunset_coast")
            ),
            textOverlays = listOf(
                TemplateTextSlot("t1", "Scroll Stopper", "WAIT FOR THE RESULT", 250L, 1800L, "Bold Caption", 30f, TextAnimationPreset.POP, 0.3f),
                TemplateTextSlot("t2", "CTA Overlay", "SUBSCRIBE FOR MORE", 4200L, 1600L, "Neon Title", 26f, TextAnimationPreset.POP, 0.75f)
            ),
            transitionId = "zoom_blur",
            effectIds = listOf("cinematic_color"),
            colorPreset = "Vibrant Punch",
            audioPreset = "Trap Beat 128BPM",
            requiredAssets = listOf("3 Vertical Clips", "Kinetic Captions"),
            featured = true,
            sampleSceneKey = "portrait_studio",
            accentArgb = 0xFFFF102AL
        ),

        // 4. INSTAGRAM REELS
        StudioTemplateDefinition(
            id = "tpl_reels_aesthetic_cut",
            title = "Aesthetic Crimson Reel",
            category = TemplateCategory.INSTAGRAM_REELS,
            description = "Silky vertical lifestyle reel with golden film warmth, light leak cuts, and minimal typography.",
            durationSec = 8,
            aspectRatio = AspectRatioOption.PORTRAIT_9_16,
            mediaSlots = listOf(
                TemplateMediaSlot("s1", "Scene 1 — Mood", 2, 0xFF21120B.toInt(), 0xFF522916.toInt(), 0xFFF59E0B.toInt(), "sunset_coast"),
                TemplateMediaSlot("s2", "Scene 2 — Detail", 3, 0xFF18080D.toInt(), 0xFF401222.toInt(), 0xFFFF3355.toInt(), "portrait_studio"),
                TemplateMediaSlot("s3", "Scene 3 — Night", 3, 0xFF0B0E1A.toInt(), 0xFF280B1C.toInt(), 0xFFFF102A.toInt(), "cinema_street")
            ),
            textOverlays = listOf(
                TemplateTextSlot("t1", "Mood Header", "GOLDEN HOUR DIARIES", 400L, 2800L, "Editorial", 28f, TextAnimationPreset.FADE, 0.22f),
                TemplateTextSlot("t2", "Location Tag", "SHOT ON MOBILE", 4800L, 2600L, "Minimal", 20f, TextAnimationPreset.SLIDE_UP, 0.80f)
            ),
            transitionId = "light_leak",
            effectIds = listOf("warm_film", "bloom"),
            colorPreset = "Warm Film",
            audioPreset = "Chill Groove 105BPM",
            requiredAssets = listOf("3 Vertical Clips", "Light Leak Transition"),
            featured = true,
            sampleSceneKey = "sunset_coast",
            accentArgb = 0xFFEC4899L
        ),

        // 5. TIKTOK
        StudioTemplateDefinition(
            id = "tpl_tiktok_glitch_drop",
            title = "TikTok RGB Beat Drop",
            category = TemplateCategory.TIKTOK,
            description = "Fast 9:16 social cut syncing RGB channel split and glitch flash cuts to the drop.",
            durationSec = 6,
            aspectRatio = AspectRatioOption.PORTRAIT_9_16,
            mediaSlots = listOf(
                TemplateMediaSlot("s1", "Build-Up Clip", 2, 0xFF0B0D18.toInt(), 0xFF1E1036.toInt(), 0xFF00E5FF.toInt(), "cinema_street"),
                TemplateMediaSlot("s2", "Drop Impact", 2, 0xFF210410.toInt(), 0xFF5C0823.toInt(), 0xFFFF0055.toInt(), "portrait_studio"),
                TemplateMediaSlot("s3", "Outro Pose", 2, 0xFF0A141C.toInt(), 0xFF163847.toInt(), 0xFF22D3EE.toInt(), "cinema_street")
            ),
            textOverlays = listOf(
                TemplateTextSlot("t1", "Hook Line", "POV: THE BEAT DROPS", 300L, 1800L, "Neon Title", 28f, TextAnimationPreset.GLITCH, 0.26f),
                TemplateTextSlot("t2", "Drop Stamp", "LEVEL UP", 2200L, 1800L, "Bold", 34f, TextAnimationPreset.POP, 0.52f)
            ),
            transitionId = "rgb_glitch",
            effectIds = listOf("rgb_split", "impact_shake"),
            colorPreset = "Neon Cyber",
            audioPreset = "Phonk Drop 140BPM",
            requiredAssets = listOf("3 Vertical Clips", "RGB Glitch VFX"),
            sampleSceneKey = "cinema_street",
            accentArgb = 0xFF00E5FFL
        ),

        // 6. TRAVEL
        StudioTemplateDefinition(
            id = "tpl_travel_coastal_film",
            title = "Wanderlust Travel Montage",
            category = TemplateCategory.TRAVEL,
            description = "Sweeping 3-location travel film with warm golden-hour grade, volumetric rays, and whip pans.",
            durationSec = 9,
            aspectRatio = AspectRatioOption.LANDSCAPE_16_9,
            mediaSlots = listOf(
                TemplateMediaSlot("s1", "Destination Arrival", 3, 0xFF241206.toInt(), 0xFF613112.toInt(), 0xFFF59E0B.toInt(), "sunset_coast"),
                TemplateMediaSlot("s2", "Street Exploration", 3, 0xFF0B1424.toInt(), 0xFF1D3B5E.toInt(), 0xFF38BDF8.toInt(), "cinema_street"),
                TemplateMediaSlot("s3", "Sunset Finale", 3, 0xFF2B100A.toInt(), 0xFF6E2618.toInt(), 0xFFFF6D00.toInt(), "sunset_coast")
            ),
            textOverlays = listOf(
                TemplateTextSlot("t1", "Destination Name", "AMALFI COAST", 500L, 3000L, "Cinema Title", 34f, TextAnimationPreset.FADE, 0.48f),
                TemplateTextSlot("t2", "Coordinates", "40.6333° N • 14.6029° E", 3800L, 2800L, "Minimal", 18f, TextAnimationPreset.TYPEWRITER, 0.80f)
            ),
            transitionId = "whip_pan",
            effectIds = listOf("warm_film", "light_rays"),
            colorPreset = "Golden Hour",
            audioPreset = "Acoustic Travel 115BPM",
            requiredAssets = listOf("3 Scenic Clips", "Whip Pan Transition"),
            featured = true,
            sampleSceneKey = "sunset_coast",
            accentArgb = 0xFFF59E0BL
        ),

        // 7. WEDDING
        StudioTemplateDefinition(
            id = "tpl_wedding_eternal_vows",
            title = "Eternal Wedding Highlight",
            category = TemplateCategory.WEDDING,
            description = "Romantic soft-light wedding highlight with silk dissolves, gentle bloom, and timeless serif titles.",
            durationSec = 9,
            aspectRatio = AspectRatioOption.LANDSCAPE_16_9,
            mediaSlots = listOf(
                TemplateMediaSlot("s1", "Ceremony Entrance", 3, 0xFF291D1C.toInt(), 0xFF5C423F.toInt(), 0xFFFDA4AF.toInt(), "portrait_studio"),
                TemplateMediaSlot("s2", "Golden Portraits", 3, 0xFF2E1E14.toInt(), 0xFF69432B.toInt(), 0xFFFDE047.toInt(), "sunset_coast"),
                TemplateMediaSlot("s3", "First Dance", 3, 0xFF22181E.toInt(), 0xFF4A3140.toInt(), 0xFFF9A8D4.toInt(), "portrait_studio")
            ),
            textOverlays = listOf(
                TemplateTextSlot("t1", "Couple Names", "AARAV & MEERA", 600L, 3400L, "Elegant", 32f, TextAnimationPreset.FADE, 0.50f),
                TemplateTextSlot("t2", "Wedding Date", "FOREVER BEGINS TODAY", 5200L, 3000L, "Minimal", 20f, TextAnimationPreset.FADE, 0.76f)
            ),
            transitionId = "smooth_dissolve",
            effectIds = listOf("soft_light", "portrait_glow"),
            colorPreset = "Romantic Soft",
            audioPreset = "Piano Strings 88BPM",
            requiredAssets = listOf("3 Couple Clips", "Soft Light Glow"),
            sampleSceneKey = "portrait_studio",
            accentArgb = 0xFFFDA4AFL
        ),

        // 8. BIRTHDAY
        StudioTemplateDefinition(
            id = "tpl_birthday_celebration",
            title = "Neon Birthday Reel",
            category = TemplateCategory.BIRTHDAY,
            description = "Festive 9:16 celebration montage with flash cuts, vibrant bloom, and animated wishes.",
            durationSec = 7,
            aspectRatio = AspectRatioOption.PORTRAIT_9_16,
            mediaSlots = listOf(
                TemplateMediaSlot("s1", "Birthday Star", 2, 0xFF240B1A.toInt(), 0xFF5E1740.toInt(), 0xFFF43F5E.toInt(), "portrait_studio"),
                TemplateMediaSlot("s2", "Best Memories", 3, 0xFF1F1406.toInt(), 0xFF57370E.toInt(), 0xFFFBBF24.toInt(), "sunset_coast"),
                TemplateMediaSlot("s3", "Cake & Cheers", 2, 0xFF130B29.toInt(), 0xFF3A1B70.toInt(), 0xFFA855F7.toInt(), "cinema_street")
            ),
            textOverlays = listOf(
                TemplateTextSlot("t1", "Greeting", "HAPPY BIRTHDAY!", 350L, 2600L, "Neon Title", 34f, TextAnimationPreset.POP, 0.30f),
                TemplateTextSlot("t2", "Wish Note", "WISHING YOU THE BEST YEAR", 3800L, 2600L, "Bold", 22f, TextAnimationPreset.SLIDE_UP, 0.76f)
            ),
            transitionId = "flash",
            effectIds = listOf("bloom", "cinematic_color"),
            colorPreset = "Festive Glow",
            audioPreset = "Party Pop 124BPM",
            requiredAssets = listOf("3 Celebration Photos/Videos"),
            sampleSceneKey = "portrait_studio",
            accentArgb = 0xFFFBBF24L
        ),

        // 9. BUSINESS
        StudioTemplateDefinition(
            id = "tpl_business_executive_deck",
            title = "Corporate Brand Showcase",
            category = TemplateCategory.BUSINESS,
            description = "Polished 16:9 executive brand story with linear wipes, clean HDR sharpness, and metric callouts.",
            durationSec = 8,
            aspectRatio = AspectRatioOption.LANDSCAPE_16_9,
            mediaSlots = listOf(
                TemplateMediaSlot("s1", "Office / Team Intro", 4, 0xFF0A1221.toInt(), 0xFF1A2D4F.toInt(), 0xFF38BDF8.toInt(), "portrait_studio"),
                TemplateMediaSlot("s2", "Product Innovation", 4, 0xFF0E141F.toInt(), 0xFF1E293B.toInt(), 0xFF10B981.toInt(), "cinema_street")
            ),
            textOverlays = listOf(
                TemplateTextSlot("t1", "Brand Headline", "BUILT FOR PERFORMANCE", 500L, 3000L, "Corporate", 28f, TextAnimationPreset.SLIDE_UP, 0.72f),
                TemplateTextSlot("t2", "Key Metric", "NEXT-GEN WORKFLOW", 4400L, 3000L, "Lower Third", 24f, TextAnimationPreset.FADE, 0.78f)
            ),
            transitionId = "wipe_left",
            effectIds = listOf("hdr_clarity"),
            colorPreset = "Clean Broadcast",
            audioPreset = "Corporate Tech 112BPM",
            requiredAssets = listOf("2 Brand Clips", "Lower-Third Titles"),
            sampleSceneKey = "portrait_studio",
            accentArgb = 0xFF38BDF8L
        ),

        // 10. PROMOTIONAL
        StudioTemplateDefinition(
            id = "tpl_promo_luxury_drop",
            title = "Luxury Dark Product Promo",
            category = TemplateCategory.PROMOTIONAL,
            description = "High-contrast obsidian & crimson square product launch with 3D flips and glowing highlights.",
            durationSec = 8,
            aspectRatio = AspectRatioOption.SQUARE_1_1,
            mediaSlots = listOf(
                TemplateMediaSlot("s1", "Silhouette Tease", 2, 0xFF0B0B0F.toInt(), 0xFF290812.toInt(), 0xFFFF102A.toInt(), "cinema_street"),
                TemplateMediaSlot("s2", "Feature Macro", 3, 0xFF140D06.toInt(), 0xFF3B240A.toInt(), 0xFFFFC107.toInt(), "portrait_studio"),
                TemplateMediaSlot("s3", "Hero Offer", 3, 0xFF0D080E.toInt(), 0xFF38091B.toInt(), 0xFFFF102A.toInt(), "cinema_street")
            ),
            textOverlays = listOf(
                TemplateTextSlot("t1", "Edition Tag", "LIMITED EDITION", 350L, 2200L, "Neon Title", 30f, TextAnimationPreset.POP, 0.24f),
                TemplateTextSlot("t2", "Promo CTA", "AVAILABLE NOW", 5200L, 2400L, "Bold", 28f, TextAnimationPreset.NEON_GLOW, 0.76f)
            ),
            transitionId = "cube_3d",
            effectIds = listOf("cinematic_glow", "vignette"),
            colorPreset = "Obsidian Gold",
            audioPreset = "Luxury Bass 118BPM",
            requiredAssets = listOf("3 Product Shots", "3D Cube Transition"),
            featured = true,
            sampleSceneKey = "cinema_street",
            accentArgb = 0xFFFFC107L
        ),

        // 11. MUSIC VIDEO
        StudioTemplateDefinition(
            id = "tpl_music_neon_performance",
            title = "Crimson Night Music Video",
            category = TemplateCategory.MUSIC_VIDEO,
            description = "Anamorphic night-street visual with neon edge glow, prism flare sweeps, and dynamic shake.",
            durationSec = 9,
            aspectRatio = AspectRatioOption.LANDSCAPE_16_9,
            mediaSlots = listOf(
                TemplateMediaSlot("s1", "Verse Performance", 3, 0xFF1A040E.toInt(), 0xFF520826.toInt(), 0xFFFF003C.toInt(), "cinema_street"),
                TemplateMediaSlot("s2", "Chorus Energy", 3, 0xFF080D24.toInt(), 0xFF281054.toInt(), 0xFF00E5FF.toInt(), "portrait_studio"),
                TemplateMediaSlot("s3", "Neon B-Roll", 3, 0xFF240514.toInt(), 0xFF66082E.toInt(), 0xFFFF102A.toInt(), "cinema_street")
            ),
            textOverlays = listOf(
                TemplateTextSlot("t1", "Track Title", "REDLINE NIGHTS", 600L, 3000L, "Neon Title", 34f, TextAnimationPreset.NEON_GLOW, 0.50f),
                TemplateTextSlot("t2", "Artist Name", "OFFICIAL VISUALIZER", 4200L, 2600L, "Minimal", 20f, TextAnimationPreset.GLITCH, 0.80f)
            ),
            transitionId = "lens_flare_sweep",
            effectIds = listOf("neon_glow", "chromatic_pulse"),
            colorPreset = "Neon Crimson",
            audioPreset = "Synthwave 126BPM",
            requiredAssets = listOf("3 Performance Clips", "Neon Glow VFX"),
            sampleSceneKey = "cinema_street",
            accentArgb = 0xFFFF003CL
        ),

        // 12. GAMING
        StudioTemplateDefinition(
            id = "tpl_gaming_clutch_montage",
            title = "Esports Clutch Montage",
            category = TemplateCategory.GAMING,
            description = "Aggressive 16:9 frag highlight with bass impact shake, anime speed lines, and strobe cuts.",
            durationSec = 6,
            aspectRatio = AspectRatioOption.LANDSCAPE_16_9,
            mediaSlots = listOf(
                TemplateMediaSlot("s1", "Setup Play", 2, 0xFF080F1F.toInt(), 0xFF102A4F.toInt(), 0xFF22D3EE.toInt(), "cinema_street"),
                TemplateMediaSlot("s2", "Clutch Kill #1", 2, 0xFF24040C.toInt(), 0xFF66081E.toInt(), 0xFFFF102A.toInt(), "cinema_street"),
                TemplateMediaSlot("s3", "Victory Moment", 2, 0xFF140724.toInt(), 0xFF3C106E.toInt(), 0xFFA855F7.toInt(), "portrait_studio")
            ),
            textOverlays = listOf(
                TemplateTextSlot("t1", "Montage Title", "CLUTCH MODE", 300L, 1800L, "Neon Title", 34f, TextAnimationPreset.GLITCH, 0.45f),
                TemplateTextSlot("t2", "Kill Feed Tag", "MVP HIGHLIGHT", 4100L, 1600L, "Bold", 24f, TextAnimationPreset.POP, 0.78f)
            ),
            transitionId = "camera_shake_cut",
            effectIds = listOf("impact_shake", "speed_lines"),
            colorPreset = "Hyper Contrast",
            audioPreset = "Cyber Trap 145BPM",
            requiredAssets = listOf("3 Gameplay Clips", "Impact Shake VFX"),
            sampleSceneKey = "cinema_street",
            accentArgb = 0xFFA855F7L
        ),

        // 13. VLOG
        StudioTemplateDefinition(
            id = "tpl_vlog_minimal_day",
            title = "Minimal Creator Daily Vlog",
            category = TemplateCategory.VLOG,
            description = "Warm handheld-feel vlog opener with Super 8 charm, smooth pull cuts, and timestamp captions.",
            durationSec = 8,
            aspectRatio = AspectRatioOption.PORTRAIT_9_16,
            mediaSlots = listOf(
                TemplateMediaSlot("s1", "Morning Coffee", 2, 0xFF1F1612.toInt(), 0xFF4A3126.toInt(), 0xFFF59E0B.toInt(), "sunset_coast"),
                TemplateMediaSlot("s2", "Talking Head", 3, 0xFF16151C.toInt(), 0xFF332E40.toInt(), 0xFFFDA4AF.toInt(), "portrait_studio"),
                TemplateMediaSlot("s3", "Evening Recap", 3, 0xFF12101A.toInt(), 0xFF301C2E.toInt(), 0xFFFF3355.toInt(), "cinema_street")
            ),
            textOverlays = listOf(
                TemplateTextSlot("t1", "Vlog Stamp", "DAY IN THE LIFE", 400L, 2600L, "Minimal", 28f, TextAnimationPreset.TYPEWRITER, 0.24f),
                TemplateTextSlot("t2", "Timecode", "08:30 AM • STUDIO", 3600L, 2800L, "Caption", 20f, TextAnimationPreset.FADE, 0.80f)
            ),
            transitionId = "smooth_pull",
            effectIds = listOf("super8_retro", "handheld_shake"),
            colorPreset = "Warm Film",
            audioPreset = "Lo-Fi Vlog 96BPM",
            requiredAssets = listOf("3 Daily Clips", "Super 8 Grain"),
            sampleSceneKey = "portrait_studio",
            accentArgb = 0xFFFF6D00L
        ),

        // 14. SOCIAL MEDIA
        StudioTemplateDefinition(
            id = "tpl_social_story_spotlight",
            title = "Social Spotlight Card",
            category = TemplateCategory.SOCIAL_MEDIA,
            description = "Crisp 4:5 social feed showcase with 3D flip transitions and studio portrait glow.",
            durationSec = 6,
            aspectRatio = AspectRatioOption.SOCIAL_4_5,
            mediaSlots = listOf(
                TemplateMediaSlot("s1", "Feature Visual", 3, 0xFF170B14.toInt(), 0xFF3D1633.toInt(), 0xFFE879F9.toInt(), "portrait_studio"),
                TemplateMediaSlot("s2", "Detail Follow-Up", 3, 0xFF0E1420.toInt(), 0xFF1E3252.toInt(), 0xFF38BDF8.toInt(), "sunset_coast")
            ),
            textOverlays = listOf(
                TemplateTextSlot("t1", "Headline", "NEW DROP ALERT", 350L, 2400L, "Bold", 30f, TextAnimationPreset.SLIDE_UP, 0.22f),
                TemplateTextSlot("t2", "Handle", "@RKDAVINCI.STUDIO", 3300L, 2300L, "Minimal", 20f, TextAnimationPreset.FADE, 0.82f)
            ),
            transitionId = "flip_3d",
            effectIds = listOf("portrait_glow"),
            colorPreset = "Editorial Clean",
            audioPreset = "Modern Pop 118BPM",
            requiredAssets = listOf("2 Feed Clips/Photos"),
            sampleSceneKey = "portrait_studio",
            accentArgb = 0xFFE879F9L
        ),

        // 15. PHOTO SLIDESHOW
        StudioTemplateDefinition(
            id = "tpl_slideshow_vintage_album",
            title = "Analog Film Photo Album",
            category = TemplateCategory.PHOTO_SLIDESHOW,
            description = "Nostalgic 4-photo slideshow with cross dissolves, 35mm grain, and archival captions.",
            durationSec = 8,
            aspectRatio = AspectRatioOption.LANDSCAPE_16_9,
            mediaSlots = listOf(
                TemplateMediaSlot("s1", "Photo 1 — Cover", 2, 0xFF26180D.toInt(), 0xFF57361C.toInt(), 0xFFD97706.toInt(), "sunset_coast", "Photo"),
                TemplateMediaSlot("s2", "Photo 2 — Portrait", 2, 0xFF1E1718.toInt(), 0xFF473336.toInt(), 0xFFFDA4AF.toInt(), "portrait_studio", "Photo"),
                TemplateMediaSlot("s3", "Photo 3 — Night", 2, 0xFF0E111D.toInt(), 0xFF291833.toInt(), 0xFFFF3355.toInt(), "cinema_street", "Photo"),
                TemplateMediaSlot("s4", "Photo 4 — Finale", 2, 0xFF21130A.toInt(), 0xFF4F2B14.toInt(), 0xFFF59E0B.toInt(), "sunset_coast", "Photo")
            ),
            textOverlays = listOf(
                TemplateTextSlot("t1", "Album Title", "MEMORIES ON 35MM", 400L, 3000L, "Editorial", 30f, TextAnimationPreset.FADE, 0.50f),
                TemplateTextSlot("t2", "Footer Date", "COLLECTION • 2026", 5400L, 2200L, "Minimal", 18f, TextAnimationPreset.FADE, 0.80f)
            ),
            transitionId = "cross_dissolve",
            effectIds = listOf("film_grain", "vintage"),
            colorPreset = "Vintage Sepia",
            audioPreset = "Warm Indie 98BPM",
            requiredAssets = listOf("4 Photos", "35mm Film Grain"),
            sampleSceneKey = "sunset_coast",
            accentArgb = 0xFFD97706L
        ),

        // 16. BEAT SYNC
        StudioTemplateDefinition(
            id = "tpl_beatsync_velocity_cuts",
            title = "128 BPM Velocity Beat Sync",
            category = TemplateCategory.BEAT_SYNC,
            description = "4 rapid beat-locked cuts with dynamic zoom bounce, strobe flash, and kinetic motion trails.",
            durationSec = 8,
            aspectRatio = AspectRatioOption.PORTRAIT_9_16,
            mediaSlots = listOf(
                TemplateMediaSlot("s1", "Beat 1", 2, 0xFF1F040C.toInt(), 0xFF540A20.toInt(), 0xFFFF102A.toInt(), "cinema_street"),
                TemplateMediaSlot("s2", "Beat 2", 2, 0xFF081426.toInt(), 0xFF153463.toInt(), 0xFF38BDF8.toInt(), "portrait_studio"),
                TemplateMediaSlot("s3", "Beat 3", 2, 0xFF261206.toInt(), 0xFF5E2B0D.toInt(), 0xFFF59E0B.toInt(), "sunset_coast"),
                TemplateMediaSlot("s4", "Beat 4 — Climax", 2, 0xFF1B0624.toInt(), 0xFF4D1066.toInt(), 0xFFE040FB.toInt(), "cinema_street")
            ),
            textOverlays = listOf(
                TemplateTextSlot("t1", "Beat Marker", "FEEL THE RHYTHM", 300L, 2200L, "Neon Title", 30f, TextAnimationPreset.POP, 0.32f),
                TemplateTextSlot("t2", "Climax Stamp", "SYNCED IN RK DAVINCI", 5800L, 1900L, "Bold", 24f, TextAnimationPreset.NEON_GLOW, 0.72f)
            ),
            transitionId = "dynamic_zoom",
            effectIds = listOf("motion_trail", "flash"),
            colorPreset = "Crimson Velocity",
            audioPreset = "Trap Beat 128BPM",
            requiredAssets = listOf("4 Short Clips", "128 BPM Beat Track"),
            featured = true,
            sampleSceneKey = "cinema_street",
            accentArgb = 0xFFFF102AL
        ),

        // 17. DOCUMENTARY
        StudioTemplateDefinition(
            id = "tpl_doc_story_opener",
            title = "Cinema Documentary Chapter",
            category = TemplateCategory.DOCUMENTARY,
            description = "Atmospheric silver-retention documentary look with handheld micro-drift and chapter cards.",
            durationSec = 9,
            aspectRatio = AspectRatioOption.LANDSCAPE_16_9,
            mediaSlots = listOf(
                TemplateMediaSlot("s1", "Subject Interview", 3, 0xFF14181F.toInt(), 0xFF2C3542.toInt(), 0xFF94A3B8.toInt(), "portrait_studio"),
                TemplateMediaSlot("s2", "Archival B-Roll", 3, 0xFF121212.toInt(), 0xFF2E2E2E.toInt(), 0xFFCBD5E1.toInt(), "cinema_street"),
                TemplateMediaSlot("s3", "Wide Environment", 3, 0xFF1A1610.toInt(), 0xFF3D3426.toInt(), 0xFFD4AF37.toInt(), "sunset_coast")
            ),
            textOverlays = listOf(
                TemplateTextSlot("t1", "Chapter Heading", "CHAPTER I — THE CRAFT", 500L, 3200L, "Editorial", 28f, TextAnimationPreset.FADE, 0.46f),
                TemplateTextSlot("t2", "Lower-Third Credit", "INTERVIEW • DIRECTOR'S CUT", 4200L, 3200L, "Lower Third", 20f, TextAnimationPreset.SLIDE_UP, 0.80f)
            ),
            transitionId = "fade",
            effectIds = listOf("bleach_bypass", "film_grain"),
            colorPreset = "Documentary Silver",
            audioPreset = "Ambient Score 84BPM",
            requiredAssets = listOf("3 Documentary Clips", "Chapter Title Card"),
            sampleSceneKey = "portrait_studio",
            accentArgb = 0xFF94A3B8L
        ),

        // 18. PROFESSIONAL TITLES
        StudioTemplateDefinition(
            id = "tpl_titles_kinetic_studio",
            title = "Studio Kinetic Title Pack",
            category = TemplateCategory.PROFESSIONAL_TITLES,
            description = "Bold broadcast title opener with cinema letterbox bars, neon glow typography, and clean wipes.",
            durationSec = 6,
            aspectRatio = AspectRatioOption.LANDSCAPE_16_9,
            mediaSlots = listOf(
                TemplateMediaSlot("s1", "Title Backdrop A", 3, 0xFF0A0A0E.toInt(), 0xFF26050D.toInt(), 0xFFFF102A.toInt(), "cinema_street"),
                TemplateMediaSlot("s2", "Title Backdrop B", 3, 0xFF0A0D16.toInt(), 0xFF1C2338.toInt(), 0xFF38BDF8.toInt(), "sunset_coast")
            ),
            textOverlays = listOf(
                TemplateTextSlot("t1", "Primary Title", "RK DAVINCI STUDIO", 300L, 2600L, "Neon Title", 36f, TextAnimationPreset.NEON_GLOW, 0.45f),
                TemplateTextSlot("t2", "Subtitle", "PRECISION COLOR • FUSION • AUDIO", 3100L, 2600L, "Minimal", 20f, TextAnimationPreset.TYPEWRITER, 0.60f)
            ),
            transitionId = "cinema_bars",
            effectIds = listOf("anamorphic_look", "vignette"),
            colorPreset = "Obsidian Red",
            audioPreset = "Studio Logo Stinger",
            requiredAssets = listOf("2 Background Clips", "Kinetic Title Presets"),
            featured = true,
            sampleSceneKey = "cinema_street",
            accentArgb = 0xFFFF102AL
        ),

        // EXTRA DEPTH ACROSS POPULAR CATEGORIES (Total 24 Core Templates)
        StudioTemplateDefinition(
            id = "tpl_retro_vhs_tape",
            title = "1994 VHS Camcorder Reel",
            category = TemplateCategory.INSTAGRAM_REELS,
            description = "Authentic VHS tracking lines, CRT phosphor texture, and warm tape color for nostalgic Reels.",
            durationSec = 6,
            aspectRatio = AspectRatioOption.PORTRAIT_9_16,
            mediaSlots = listOf(
                TemplateMediaSlot("s1", "Tape Clip 1", 3, 0xFF1E0B1A.toInt(), 0xFF4A183F.toInt(), 0xFFEC4899.toInt(), "cinema_street"),
                TemplateMediaSlot("s2", "Tape Clip 2", 3, 0xFF1F140A.toInt(), 0xFF4F3116.toInt(), 0xFFF59E0B.toInt(), "sunset_coast")
            ),
            textOverlays = listOf(
                TemplateTextSlot("t1", "Camcorder OSD", "PLAY ► 1994-08-14", 300L, 5200L, "Mono", 20f, TextAnimationPreset.TYPEWRITER, 0.14f)
            ),
            transitionId = "glitch_transition",
            effectIds = listOf("vhs", "crt_monitor"),
            colorPreset = "VHS Analog",
            audioPreset = "Synth Retro 112BPM",
            requiredAssets = listOf("2 Vertical Clips", "VHS & CRT VFX"),
            sampleSceneKey = "cinema_street",
            accentArgb = 0xFFEC4899L
        ),
        StudioTemplateDefinition(
            id = "tpl_portrait_fashion_editorial",
            title = "Editorial Fashion Lookbook",
            category = TemplateCategory.SOCIAL_MEDIA,
            description = "Flattering portrait softening, shallow bokeh focus, and iris circle reveals for fashion creators.",
            durationSec = 7,
            aspectRatio = AspectRatioOption.SOCIAL_4_5,
            mediaSlots = listOf(
                TemplateMediaSlot("s1", "Look 01", 3, 0xFF1A1216.toInt(), 0xFF3E2631.toInt(), 0xFFFDA4AF.toInt(), "portrait_studio"),
                TemplateMediaSlot("s2", "Look 02", 4, 0xFF141118.toInt(), 0xFF2E243B.toInt(), 0xFFC084FC.toInt(), "portrait_studio")
            ),
            textOverlays = listOf(
                TemplateTextSlot("t1", "Collection Name", "AUTUMN LOOKBOOK", 500L, 2800L, "Editorial", 30f, TextAnimationPreset.FADE, 0.22f),
                TemplateTextSlot("t2", "Issue Credit", "STUDIO SERIES • 01", 3900L, 2600L, "Minimal", 18f, TextAnimationPreset.SLIDE_UP, 0.80f)
            ),
            transitionId = "iris_circle",
            effectIds = listOf("beauty_smooth", "bg_bokeh_blur"),
            colorPreset = "Editorial Soft",
            audioPreset = "Runway House 120BPM",
            requiredAssets = listOf("2 Portrait Clips", "Beauty & Bokeh VFX"),
            sampleSceneKey = "portrait_studio",
            accentArgb = 0xFFC084FCL
        ),
        StudioTemplateDefinition(
            id = "tpl_youtube_podcast_clip",
            title = "YouTube Podcast Highlight",
            category = TemplateCategory.YOUTUBE,
            description = "Clean studio speaker spotlight with subtle background dim and bold headline banners.",
            durationSec = 8,
            aspectRatio = AspectRatioOption.LANDSCAPE_16_9,
            mediaSlots = listOf(
                TemplateMediaSlot("s1", "Host Angle", 4, 0xFF10131C.toInt(), 0xFF242B3D.toInt(), 0xFF6366F1.toInt(), "portrait_studio"),
                TemplateMediaSlot("s2", "Guest Reaction", 4, 0xFF181116.toInt(), 0xFF382230.toInt(), 0xFFFF102A.toInt(), "portrait_studio")
            ),
            textOverlays = listOf(
                TemplateTextSlot("t1", "Topic Banner", "THE FUTURE OF FILMMAKING", 400L, 3500L, "Lower Third", 24f, TextAnimationPreset.SLIDE_UP, 0.82f)
            ),
            transitionId = "cut",
            effectIds = listOf("bg_cinema_dim", "skin_tone_boost"),
            colorPreset = "Broadcast Studio",
            audioPreset = "Broadcast Bed",
            requiredAssets = listOf("2 Studio Angles"),
            sampleSceneKey = "portrait_studio",
            accentArgb = 0xFF6366F1L
        ),
        StudioTemplateDefinition(
            id = "tpl_travel_shorts_vertical",
            title = "Vertical Sunset Escape",
            category = TemplateCategory.TRAVEL,
            description = "Fast-paced 9:16 coastal getaway reel with lens flare sweeps and golden amber highlights.",
            durationSec = 6,
            aspectRatio = AspectRatioOption.PORTRAIT_9_16,
            mediaSlots = listOf(
                TemplateMediaSlot("s1", "Ocean Horizon", 2, 0xFF261206.toInt(), 0xFF663210.toInt(), 0xFFF59E0B.toInt(), "sunset_coast"),
                TemplateMediaSlot("s2", "City Dusk", 2, 0xFF0E1224.toInt(), 0xFF261845.toInt(), 0xFF38BDF8.toInt(), "cinema_street"),
                TemplateMediaSlot("s3", "Golden Portrait", 2, 0xFF24140E.toInt(), 0xFF572D1E.toInt(), 0xFFFF6D00.toInt(), "portrait_studio")
            ),
            textOverlays = listOf(
                TemplateTextSlot("t1", "Title", "CHASING SUNSETS", 350L, 2400L, "Cinema Title", 30f, TextAnimationPreset.FADE, 0.45f)
            ),
            transitionId = "lens_flare_sweep",
            effectIds = listOf("warm_film", "lens_flare"),
            colorPreset = "Golden Coast",
            audioPreset = "Tropical House 118BPM",
            requiredAssets = listOf("3 Vertical Travel Clips"),
            sampleSceneKey = "sunset_coast",
            accentArgb = 0xFFFB923CL
        ),
        StudioTemplateDefinition(
            id = "tpl_promo_app_launch",
            title = "Tech Product Launch Sizzle",
            category = TemplateCategory.PROMOTIONAL,
            description = "High-energy product sizzle reel with 3D page turns, chromatic highlights, and punchy copy.",
            durationSec = 7,
            aspectRatio = AspectRatioOption.LANDSCAPE_16_9,
            mediaSlots = listOf(
                TemplateMediaSlot("s1", "Problem Hook", 2, 0xFF0B0E17.toInt(), 0xFF1F273B.toInt(), 0xFF38BDF8.toInt(), "cinema_street"),
                TemplateMediaSlot("s2", "Solution Reveal", 3, 0xFF1B060F.toInt(), 0xFF4D0D26.toInt(), 0xFFFF102A.toInt(), "portrait_studio"),
                TemplateMediaSlot("s3", "Closing Brand Card", 2, 0xFF0B0B0F.toInt(), 0xFF290913.toInt(), 0xFFFF102A.toInt(), "cinema_street")
            ),
            textOverlays = listOf(
                TemplateTextSlot("t1", "Launch Copy", "REIMAGINE CREATIVITY", 400L, 2400L, "Neon Title", 32f, TextAnimationPreset.POP, 0.48f),
                TemplateTextSlot("t2", "Call to Action", "EXPERIENCE IT TODAY", 4600L, 2100L, "Bold", 24f, TextAnimationPreset.SLIDE_UP, 0.74f)
            ),
            transitionId = "page_turn_3d",
            effectIds = listOf("hdr_clarity", "chromatic_aberration"),
            colorPreset = "Tech Obsidian",
            audioPreset = "Future Bass 125BPM",
            requiredAssets = listOf("3 Product Clips"),
            sampleSceneKey = "cinema_street",
            accentArgb = 0xFFFF102AL
        ),
        StudioTemplateDefinition(
            id = "tpl_titles_end_credits",
            title = "Cinema End Credits Roll",
            category = TemplateCategory.PROFESSIONAL_TITLES,
            description = "Classic theatrical closing title card with soft vignette, subtle grain, and slow fade.",
            durationSec = 6,
            aspectRatio = AspectRatioOption.LANDSCAPE_16_9,
            mediaSlots = listOf(
                TemplateMediaSlot("s1", "Closing Atmosphere", 6, 0xFF08080A.toInt(), 0xFF1D070C.toInt(), 0xFFFF102A.toInt(), "sunset_coast")
            ),
            textOverlays = listOf(
                TemplateTextSlot("t1", "Role Line", "DIRECTED & EDITED IN", 400L, 2500L, "Minimal", 18f, TextAnimationPreset.FADE, 0.40f),
                TemplateTextSlot("t2", "Brand Credit", "RK DAVINCI • MADE BY RKB", 2800L, 2900L, "Neon Title", 30f, TextAnimationPreset.FADE, 0.54f)
            ),
            transitionId = "dip_to_black",
            effectIds = listOf("vignette", "film_grain"),
            colorPreset = "Cinema Noir",
            audioPreset = "Ambient Score 84BPM",
            requiredAssets = listOf("1 Closing Shot"),
            sampleSceneKey = "sunset_coast",
            accentArgb = 0xFFFF3355L
        )
    )

    val downloadablePacks: List<TemplatePackDefinition> = listOf(
        TemplatePackDefinition(
            id = "pack_creator_pro_templates",
            name = "Creator Pro Multi-Cut Pack",
            description = "3 additional multi-slot Reels, Shorts, and Documentary openers stored locally after install.",
            templates = listOf(
                StudioTemplateDefinition(
                    id = "tpl_pack_cyber_shorts",
                    title = "Cyber City Hypercut",
                    category = TemplateCategory.YOUTUBE_SHORTS,
                    description = "Ultra-crisp cyberpunk hypercut with neon outlines and whip spins.",
                    durationSec = 6,
                    aspectRatio = AspectRatioOption.PORTRAIT_9_16,
                    mediaSlots = listOf(
                        TemplateMediaSlot("s1", "Night Street A", 2, 0xFF0A0D1C.toInt(), 0xFF281047.toInt(), 0xFF00E5FF.toInt(), "cinema_street"),
                        TemplateMediaSlot("s2", "Night Portrait", 2, 0xFF1E0410.toInt(), 0xFF590A2B.toInt(), 0xFFFF102A.toInt(), "portrait_studio"),
                        TemplateMediaSlot("s3", "Neon Skyline", 2, 0xFF081421.toInt(), 0xFF193554.toInt(), 0xFF38BDF8.toInt(), "cinema_street")
                    ),
                    textOverlays = listOf(
                        TemplateTextSlot("t1", "Cyber Tag", "NEON PROTOCOL", 300L, 2200L, "Neon Title", 30f, TextAnimationPreset.GLITCH, 0.30f)
                    ),
                    transitionId = "spin",
                    effectIds = listOf("neon_outline", "cyber_pulse"),
                    colorPreset = "Cyber Neon",
                    audioPreset = "Synthwave 130BPM",
                    requiredAssets = listOf("3 Vertical Clips"),
                    sampleSceneKey = "cinema_street",
                    accentArgb = 0xFF00E5FFL,
                    packId = "pack_creator_pro_templates"
                ),
                StudioTemplateDefinition(
                    id = "tpl_pack_noir_doc",
                    title = "Monochrome Cinema Profile",
                    category = TemplateCategory.DOCUMENTARY,
                    description = "Tri-X black-and-white biographical portrait template with barn-door reveals.",
                    durationSec = 8,
                    aspectRatio = AspectRatioOption.LANDSCAPE_16_9,
                    mediaSlots = listOf(
                        TemplateMediaSlot("s1", "Portrait Study", 4, 0xFF101012.toInt(), 0xFF29292E.toInt(), 0xFFCBD5E1.toInt(), "portrait_studio"),
                        TemplateMediaSlot("s2", "Workspace B-Roll", 4, 0xFF0D0D0F.toInt(), 0xFF242429.toInt(), 0xFF94A3B8.toInt(), "cinema_street")
                    ),
                    textOverlays = listOf(
                        TemplateTextSlot("t1", "Subject Name", "THE STORYTELLER", 500L, 3200L, "Editorial", 30f, TextAnimationPreset.FADE, 0.48f)
                    ),
                    transitionId = "barn_doors",
                    effectIds = listOf("film_silver_bw", "vignette"),
                    colorPreset = "Noir Monochrome",
                    audioPreset = "Piano Strings 88BPM",
                    requiredAssets = listOf("2 Portrait Clips"),
                    sampleSceneKey = "portrait_studio",
                    accentArgb = 0xFFCBD5E1L,
                    packId = "pack_creator_pro_templates"
                ),
                StudioTemplateDefinition(
                    id = "tpl_pack_beatsync_tiktok",
                    title = "Prism Flash Beat Edit",
                    category = TemplateCategory.BEAT_SYNC,
                    description = "Chromatic prism transitions synchronized to upbeat music cuts.",
                    durationSec = 6,
                    aspectRatio = AspectRatioOption.PORTRAIT_9_16,
                    mediaSlots = listOf(
                        TemplateMediaSlot("s1", "Intro Shot", 2, 0xFF1A0724.toInt(), 0xFF471263.toInt(), 0xFFA855F7.toInt(), "portrait_studio"),
                        TemplateMediaSlot("s2", "Beat Hit", 2, 0xFF26050F.toInt(), 0xFF6B0D27.toInt(), 0xFFFF102A.toInt(), "cinema_street"),
                        TemplateMediaSlot("s3", "Final Pose", 2, 0xFF211208.toInt(), 0xFF592D12.toInt(), 0xFFF59E0B.toInt(), "sunset_coast")
                    ),
                    textOverlays = listOf(
                        TemplateTextSlot("t1", "Headline", "PRISM RUSH", 300L, 2000L, "Neon Title", 32f, TextAnimationPreset.POP, 0.34f)
                    ),
                    transitionId = "prism_split_blur",
                    effectIds = listOf("prism_shift", "cinematic_glow"),
                    colorPreset = "Prism Vibrant",
                    audioPreset = "Trap Beat 132BPM",
                    requiredAssets = listOf("3 Vertical Clips"),
                    sampleSceneKey = "cinema_street",
                    accentArgb = 0xFFA855F7L,
                    packId = "pack_creator_pro_templates"
                )
            )
        )
    )

    private val _installedPackIds = MutableStateFlow<Set<String>>(setOf("core"))
    val installedPackIds: StateFlow<Set<String>> = _installedPackIds.asStateFlow()

    private val _customTemplates = MutableStateFlow<List<StudioTemplateDefinition>>(emptyList())
    private val _featuredOverrides = MutableStateFlow<Map<String, Boolean>>(emptyMap())
    private val _offlineOverrides = MutableStateFlow<Map<String, Boolean>>(emptyMap())

    private val _favoriteIds = MutableStateFlow<Set<String>>(emptySet())
    val favoriteIds: StateFlow<Set<String>> = _favoriteIds.asStateFlow()

    private val _recentIds = MutableStateFlow<List<String>>(emptyList())
    val recentIds: StateFlow<List<String>> = _recentIds.asStateFlow()

    private val _usageCounts = MutableStateFlow<Map<String, Int>>(emptyMap())
    val usageCounts: StateFlow<Map<String, Int>> = _usageCounts.asStateFlow()

    private val _catalogVersion = MutableStateFlow(0)
    val catalogVersion: StateFlow<Int> = _catalogVersion.asStateFlow()

    fun allTemplates(): List<StudioTemplateDefinition> {
        val packTemplates = downloadablePacks
            .filter { it.id in _installedPackIds.value }
            .flatMap { it.templates }
        val featMap = _featuredOverrides.value
        val offMap = _offlineOverrides.value
        return (coreTemplates + packTemplates + _customTemplates.value)
            .distinctBy { it.id }
            .map { tpl ->
                tpl.copy(
                    featured = featMap[tpl.id] ?: tpl.featured,
                    worksOffline = offMap[tpl.id] ?: tpl.worksOffline
                )
            }
    }

    fun byId(id: String): StudioTemplateDefinition? =
        allTemplates().firstOrNull { it.id.equals(id, ignoreCase = true) }

    fun byCategory(category: TemplateCategory): List<StudioTemplateDefinition> =
        allTemplates().filter { it.category == category }

    fun featuredTemplates(): List<StudioTemplateDefinition> =
        allTemplates().filter { it.featured }

    fun search(
        query: String,
        category: TemplateCategory? = null,
        offlineOnly: Boolean = false
    ): List<StudioTemplateDefinition> {
        val q = query.trim().lowercase()
        return allTemplates().filter { tpl ->
            (category == null || tpl.category == category) &&
                (!offlineOnly || tpl.worksOffline) &&
                (q.isEmpty() ||
                    tpl.title.lowercase().contains(q) ||
                    tpl.category.label.lowercase().contains(q) ||
                    tpl.description.lowercase().contains(q) ||
                    tpl.colorPreset.lowercase().contains(q))
        }
    }

    fun mostUsedTemplates(limit: Int = 10): List<StudioTemplateDefinition> {
        val counts = _usageCounts.value
        if (counts.isEmpty()) return emptyList()
        return allTemplates()
            .filter { (counts[it.id] ?: 0) > 0 }
            .sortedByDescending { counts[it.id] ?: 0 }
            .take(limit)
    }

    fun usageCountOf(templateId: String): Int = _usageCounts.value[templateId] ?: 0

    fun toggleFavorite(templateId: String) {
        val cur = _favoriteIds.value
        _favoriteIds.value = if (templateId in cur) cur - templateId else cur + templateId
    }

    fun markRecent(templateId: String) {
        val next = listOf(templateId) + _recentIds.value.filterNot { it == templateId }
        _recentIds.value = next.take(16)
    }

    fun recordUsage(templateId: String) {
        markRecent(templateId)
        val map = _usageCounts.value.toMutableMap()
        map[templateId] = (map[templateId] ?: 0) + 1
        _usageCounts.value = map
    }

    fun installPack(packId: String): Boolean {
        val exists = downloadablePacks.any { it.id == packId }
        if (!exists) return false
        _installedPackIds.value = _installedPackIds.value + packId
        _catalogVersion.value += 1
        return true
    }

    fun uninstallPack(packId: String) {
        if (packId == "core") return
        _installedPackIds.value = _installedPackIds.value - packId
        _catalogVersion.value += 1
    }

    fun toggleFeatured(templateId: String) {
        val current = byId(templateId)?.featured ?: false
        _featuredOverrides.value = _featuredOverrides.value + (templateId to !current)
        _catalogVersion.value += 1
    }

    fun setOfflineAvailability(templateId: String, worksOffline: Boolean) {
        _offlineOverrides.value = _offlineOverrides.value + (templateId to worksOffline)
        _catalogVersion.value += 1
    }

    fun registerCustomTemplate(template: StudioTemplateDefinition): Boolean {
        val cleanId = template.id.trim().lowercase().replace(Regex("[^a-z0-9_\\-]"), "_")
        if (cleanId.isBlank() || template.title.isBlank() || template.mediaSlots.isEmpty()) return false
        val normalized = template.copy(id = cleanId, packId = "custom_catalog")
        _customTemplates.value = _customTemplates.value.filterNot { it.id == cleanId } + normalized
        _catalogVersion.value += 1
        return true
    }

    private val jsonMapAdapter = Moshi.Builder().build().adapter<Map<String, Any?>>(
        Types.newParameterizedType(Map::class.java, String::class.java, Any::class.java)
    )

    fun importCustomTemplateJson(jsonText: String): Result<StudioTemplateDefinition> = runCatching {
        val obj = jsonMapAdapter.fromJson(jsonText) ?: error("Invalid template JSON")
        val rawId = ((obj["id"] as? String) ?: "").trim().lowercase().replace(Regex("[^a-z0-9_\\-]"), "_")
        require(rawId.isNotBlank()) { "Template id is required" }
        val title = ((obj["title"] as? String) ?: "").trim()
        require(title.isNotBlank()) { "Template title is required" }
        val category = runCatching {
            TemplateCategory.valueOf(((obj["category"] as? String) ?: "CINEMATIC_INTRO").uppercase())
        }.getOrDefault(TemplateCategory.CINEMATIC_INTRO)
        val aspect = runCatching {
            AspectRatioOption.valueOf(((obj["aspectRatio"] as? String) ?: "LANDSCAPE_16_9").uppercase())
        }.getOrDefault(AspectRatioOption.LANDSCAPE_16_9)
        val slotCount = ((obj["slotCount"] as? Number)?.toInt() ?: 2).coerceIn(1, 6)
        val slotDur = ((obj["slotDurationSec"] as? Number)?.toInt() ?: 3).coerceIn(1, 10)
        val sampleKey = (obj["sampleSceneKey"] as? String) ?: "cinema_street"
        val slots = (1..slotCount).map { idx ->
            TemplateMediaSlot(
                id = "s$idx",
                label = "Clip Slot $idx",
                durationSec = slotDur,
                colorStart = 0xFF14060D.toInt(),
                colorEnd = 0xFF3E0B1E.toInt(),
                accent = 0xFFFF102A.toInt(),
                sampleSceneKey = sampleKey
            )
        }
        val headline = (obj["headline"] as? String) ?: title.uppercase()
        val transitionId = (obj["transitionId"] as? String) ?: "smooth_zoom"
        val effectId = (obj["effectId"] as? String) ?: "cinematic_glow"
        val previewUrl = (obj["previewVideoUrl"] as? String)?.takeIf { it.startsWith("https://") }
        val def = StudioTemplateDefinition(
            id = rawId,
            title = title,
            category = category,
            description = ((obj["description"] as? String) ?: "Custom RK DaVinci multi-track template.").take(180),
            durationSec = slotCount * slotDur,
            aspectRatio = aspect,
            mediaSlots = slots,
            textOverlays = listOf(
                TemplateTextSlot(
                    id = "t1",
                    label = "Main Title",
                    defaultText = headline,
                    startMs = 350L,
                    durationMs = ((slotCount * slotDur * 1000L) - 700L).coerceAtLeast(1500L)
                )
            ),
            transitionId = transitionId,
            effectIds = listOf(effectId),
            colorPreset = (obj["colorPreset"] as? String) ?: "Crimson Noir",
            audioPreset = (obj["audioPreset"] as? String) ?: "Trap Beat 120BPM",
            requiredAssets = listOf("$slotCount Media Slots"),
            worksOffline = (obj["worksOffline"] as? Boolean) ?: true,
            featured = (obj["featured"] as? Boolean) ?: false,
            sampleSceneKey = sampleKey,
            previewVideoUrl = previewUrl,
            packId = "custom_catalog"
        )
        check(registerCustomTemplate(def)) { "Failed to register custom template" }
        def
    }

    fun customTemplatesSnapshot(): List<StudioTemplateDefinition> = _customTemplates.value
    fun featuredOverridesSnapshot(): Map<String, Boolean> = _featuredOverrides.value
    fun offlineOverridesSnapshot(): Map<String, Boolean> = _offlineOverrides.value

    fun applyPersistedOverrides(
        featured: Map<String, Boolean>,
        offline: Map<String, Boolean>
    ) {
        if (featured.isNotEmpty()) _featuredOverrides.value = _featuredOverrides.value + featured
        if (offline.isNotEmpty()) _offlineOverrides.value = _offlineOverrides.value + offline
        _catalogVersion.value += 1
    }
}
