package com.example

import com.example.data.local.ContentCatalogManager
import com.example.media.EffectCategory
import com.example.media.EffectsRegistry
import com.example.media.PreviewCachePolicy
import com.example.media.TemplateCategory
import com.example.media.TemplatesRegistry
import com.example.media.TransitionCategory
import com.example.media.TransitionDefinition
import com.example.media.TransitionKernel
import com.example.media.TransitionsRegistry
import com.example.model.TransitionDirection
import com.example.ui.components.SplashLaunchController
import com.example.ui.components.SplashPhase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RkDaVinciUpgradeTest {

    @Test
    fun splashLaunchController_exitsPromptlyOnFastInit_andShowsLivePreviewOnSlowInit() {
        // During crisp brand reveal window
        assertEquals(
            SplashPhase.BRAND_REVEAL,
            SplashLaunchController.evaluatePhase(isAppInitialized = true, elapsedMs = 200L)
        )
        // Immediately ready once initialized and minimum reveal window completes
        assertEquals(
            SplashPhase.READY_TO_ENTER,
            SplashLaunchController.evaluatePhase(
                isAppInitialized = true,
                elapsedMs = SplashLaunchController.MIN_BRAND_REVEAL_MS
            )
        )
        // If init is still running past slow threshold, seamlessly show live loading preview
        assertEquals(
            SplashPhase.LOADING_PREVIEW,
            SplashLaunchController.evaluatePhase(
                isAppInitialized = false,
                elapsedMs = SplashLaunchController.SLOW_INIT_PREVIEW_THRESHOLD_MS + 100L
            )
        )
        // Exits as soon as initialization finishes
        assertEquals(
            SplashPhase.READY_TO_ENTER,
            SplashLaunchController.evaluatePhase(
                isAppInitialized = true,
                elapsedMs = SplashLaunchController.SLOW_INIT_PREVIEW_THRESHOLD_MS + 350L
            )
        )
    }

    @Test
    fun previewCachePolicy_enforcesBoundsAndLruEviction() {
        assertEquals(25, PreviewCachePolicy.clampCacheLimitMb(5))
        assertEquals(500, PreviewCachePolicy.clampCacheLimitMb(2048))
        assertEquals(100, PreviewCachePolicy.clampCacheLimitMb(100))

        val files = listOf(
            PreviewCachePolicy.CacheEntryMeta("old.jpg", 400L, lastModifiedMs = 1000L),
            PreviewCachePolicy.CacheEntryMeta("mid.jpg", 400L, lastModifiedMs = 2000L),
            PreviewCachePolicy.CacheEntryMeta("new.jpg", 400L, lastModifiedMs = 3000L)
        )
        val victims = PreviewCachePolicy.selectKeysToEvict(files, maxBytes = 850L)
        assertEquals(listOf("old.jpg"), victims)
    }

    @Test
    fun effectsRegistry_coversAllRequestedCategoriesAndTracksRealUsageOnly() {
        val effects = EffectsRegistry.effects.value
        assertTrue("Expected at least 85 built-in effects, got ${effects.size}", effects.size >= 85)

        val requiredCategories = listOf(
            EffectCategory.CINEMATIC,
            EffectCategory.GLITCH,
            EffectCategory.VHS_RETRO,
            EffectCategory.RGB_CHROMATIC,
            EffectCategory.BLUR,
            EffectCategory.LIGHT,
            EffectCategory.NEON,
            EffectCategory.FILM_GRAIN,
            EffectCategory.MOTION,
            EffectCategory.SHAKE,
            EffectCategory.DISTORTION,
            EffectCategory.COLOR,
            EffectCategory.BEAUTY_PORTRAIT,
            EffectCategory.BACKGROUND,
            EffectCategory.AI_EFFECTS,
            EffectCategory.PROFESSIONAL
        )
        requiredCategories.forEach { cat ->
            assertTrue(
                "Category ${cat.label} should have built-in effects",
                effects.any { it.category == cat }
            )
        }

        // Verify offline availability & real usage tracking
        assertTrue(effects.any { it.worksOffline })
        val sampleId = effects.first().id
        val before = EffectsRegistry.usageCounts.value[sampleId] ?: 0
        EffectsRegistry.recordRecent(sampleId)
        assertEquals(before + 1, EffectsRegistry.usageCounts.value[sampleId])
    }

    @Test
    fun transitionsRegistry_coversAllRequestedCategoriesAndEvaluatesEveryKernelCleanly() {
        val transitions = TransitionsRegistry.transitions.value
        assertTrue("Expected at least 60 built-in transitions, got ${transitions.size}", transitions.size >= 60)

        val requiredCategories = listOf(
            TransitionCategory.BASIC,
            TransitionCategory.SMOOTH,
            TransitionCategory.ZOOM,
            TransitionCategory.SLIDE,
            TransitionCategory.PUSH,
            TransitionCategory.WIPE,
            TransitionCategory.SPIN,
            TransitionCategory.ROTATION,
            TransitionCategory.BLUR,
            TransitionCategory.GLITCH,
            TransitionCategory.FLASH,
            TransitionCategory.LIGHT_LEAK,
            TransitionCategory.CINEMATIC,
            TransitionCategory.CAMERA_MOVEMENT,
            TransitionCategory.STYLE_3D,
            TransitionCategory.CREATIVE
        )
        requiredCategories.forEach { cat ->
            assertTrue(
                "Transition category ${cat.label} should have entries",
                transitions.any { it.category == cat }
            )
        }

        // Every TransitionKernel must produce finite, non-NaN frame math across 0..1
        val checkpoints = listOf(0f, 0.25f, 0.5f, 0.75f, 1f)
        TransitionKernel.entries.forEach { kernel ->
            val probe = TransitionDefinition(
                id = "probe_${kernel.name.lowercase()}",
                name = kernel.name,
                category = TransitionCategory.CREATIVE,
                kernel = kernel,
                accentArgb = 0xFFFF102AL
            )
            checkpoints.forEach { p ->
                val frame = TransitionsRegistry.evaluateFrame(probe, p, TransitionDirection.LEFT, 1f)
                assertFalse("NaN scaleX for $kernel @ $p", frame.scaleX.isNaN())
                assertFalse("NaN scaleY for $kernel @ $p", frame.scaleY.isNaN())
                assertFalse("NaN alpha for $kernel @ $p", frame.alpha.isNaN())
                assertFalse("NaN rotationDeg for $kernel @ $p", frame.rotationDeg.isNaN())
                assertFalse("NaN translateXFrac for $kernel @ $p", frame.translateXFrac.isNaN())
            }
        }
    }

    @Test
    fun templatesRegistry_coversAll18CategoriesWithEditableMultiSlotStructure() {
        val templates = TemplatesRegistry.allTemplates()
        assertTrue("Expected at least 24 templates, got ${templates.size}", templates.size >= 24)

        TemplateCategory.entries.forEach { cat ->
            assertTrue(
                "Template category ${cat.label} must have at least one template",
                templates.any { it.category == cat }
            )
        }

        templates.forEach { tpl ->
            assertTrue("Template ${tpl.id} must have media slots", tpl.mediaSlots.isNotEmpty())
            assertTrue("Template ${tpl.id} must have editable text overlays", tpl.textOverlays.isNotEmpty())
            assertTrue("Template ${tpl.id} duration must be positive", tpl.durationSec > 0)
        }

        val packInstalled = TemplatesRegistry.installPack("pack_creator_pro_templates")
        assertTrue(packInstalled)
        assertTrue(TemplatesRegistry.allTemplates().size >= 27)
    }

    @Test
    fun contentCatalogManager_validatesStrictSchemaAndBlocksUnsafeUrls() {
        val valid = ContentCatalogManager.validateManifestJson(ContentCatalogManager.sampleManifestJson())
        assertTrue("Sample manifest must validate cleanly: ${valid.error}", valid.valid)
        assertEquals(1, valid.effectsCount)
        assertEquals(1, valid.transitionsCount)
        assertEquals(1, valid.templatesCount)

        // Block empty & malformed JSON
        assertFalse(ContentCatalogManager.validateManifestJson("").valid)
        assertFalse(ContentCatalogManager.validateManifestJson("{not-json}").valid)
        assertFalse(ContentCatalogManager.validateManifestJson("{}").valid)

        // Block unsafe HTTP / javascript URLs
        val unsafeHttp = """
            {"effects":[{"id":"bad_fx","name":"Bad","previewVideoUrl":"http://insecure.example.com/v.mp4"}]}
        """.trimIndent()
        assertFalse(ContentCatalogManager.validateManifestJson(unsafeHttp).valid)

        val unsafeJs = """
            {"templates":[{"id":"bad_tpl","title":"Bad","thumbnailUrl":"javascript:alert(1)"}]}
        """.trimIndent()
        assertFalse(ContentCatalogManager.validateManifestJson(unsafeJs).valid)

        // Accept valid HTTPS URL
        val safeHttps = """
            {"effects":[{"id":"safe_fx","name":"Safe HTTPS","category":"NEON","kernel":"NEON_GLOW","previewVideoUrl":"https://cdn.rkdavinci.app/previews/safe.mp4"}]}
        """.trimIndent()
        assertTrue(ContentCatalogManager.validateManifestJson(safeHttps).valid)

        val summary = ContentCatalogManager.ingestValidatedManifest(ContentCatalogManager.sampleManifestJson())
        assertEquals(3, summary.totalAdded)
        assertNotNull(EffectsRegistry.findById("rkb_crimson_bloom"))
        assertNotNull(TransitionsRegistry.findById("rkb_hyper_whip"))
        assertNotNull(TemplatesRegistry.byId("rkb_custom_reel"))
    }
}
