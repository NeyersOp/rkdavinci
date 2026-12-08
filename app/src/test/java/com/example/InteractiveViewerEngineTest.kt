package com.example

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import com.example.media.ColorProcessingEngine
import com.example.media.DeltaKeyerEngine
import com.example.media.EffectCategory
import com.example.media.EffectsRegistry
import com.example.media.InteractiveSegmentationEngine
import com.example.media.MotionPatchTrackerEngine
import com.example.model.ColorNodeType
import com.example.model.DeltaKeyerState
import com.example.model.FusionNodeType
import com.example.model.MagicMaskState
import com.example.model.MaskBrushStroke
import com.example.model.PowerWindowPoint
import com.example.model.ViewerToolMode
import com.example.ui.editor.ViewerInteractionManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class InteractiveViewerEngineTest {

    @Test
    fun viewerManager_resolvesColorAndFusionNodesToExpectedTools() {
        assertEquals(ViewerToolMode.QUALIFIER, ViewerInteractionManager.resolveModeForColorNode(ColorNodeType.QUALIFIER))
        assertEquals(ViewerToolMode.MAGIC_MASK, ViewerInteractionManager.resolveModeForColorNode(ColorNodeType.MAGIC_MASK))
        assertEquals(ViewerToolMode.DELTA_KEYER, ViewerInteractionManager.resolveModeForColorNode(ColorNodeType.DELTA_KEYER))
        assertEquals(ViewerToolMode.POWER_WINDOW, ViewerInteractionManager.resolveModeForColorNode(ColorNodeType.CIRCLE_MASK))
        assertEquals(ViewerToolMode.POWER_WINDOW, ViewerInteractionManager.resolveModeForColorNode(ColorNodeType.POLYGON_MASK))
        assertEquals(ViewerToolMode.TRANSFORM, ViewerInteractionManager.resolveModeForColorNode(ColorNodeType.TRANSFORM))
        assertEquals(ViewerToolMode.TRACKER, ViewerInteractionManager.resolveModeForColorNode(ColorNodeType.TRACKER))

        assertEquals(ViewerToolMode.DELTA_KEYER, ViewerInteractionManager.resolveModeForFusionNode(FusionNodeType.DELTA_KEYER))
        assertEquals(ViewerToolMode.DELTA_KEYER, ViewerInteractionManager.resolveModeForFusionNode(FusionNodeType.CHROMA_KEY))
        assertEquals(ViewerToolMode.MAGIC_MASK, ViewerInteractionManager.resolveModeForFusionNode(FusionNodeType.MAGIC_MASK))
        assertEquals(ViewerToolMode.BRUSH_MASK, ViewerInteractionManager.resolveModeForFusionNode(FusionNodeType.PAINT_MASK))
        assertEquals(ViewerToolMode.POWER_WINDOW, ViewerInteractionManager.resolveModeForFusionNode(FusionNodeType.POLYGON_MASK))
        assertEquals(ViewerToolMode.TRANSFORM, ViewerInteractionManager.resolveModeForFusionNode(FusionNodeType.TRANSFORM))
        assertEquals(ViewerToolMode.TRACKER, ViewerInteractionManager.resolveModeForFusionNode(FusionNodeType.TRACKER))

        val manager = ViewerInteractionManager()
        manager.syncForColorNode("n1", "Magic Mask", ColorNodeType.MAGIC_MASK)
        assertEquals(ViewerToolMode.MAGIC_MASK, manager.state.value.activeMode)
        assertEquals("COLOR:n1", manager.state.value.activeNodeSource)
    }

    @Test
    fun viewerManager_screenAndVideoUvRoundTripAndCropAspectLock() {
        val sz = Size(1000f, 500f)
        val zoom = 2.0f
        val pan = Offset(45f, -30f)
        val uIn = 0.37f
        val vIn = 0.64f

        val screen = ViewerInteractionManager.videoUvToScreen(uIn, vIn, sz, zoom, pan)
        val (uOut, vOut) = ViewerInteractionManager.screenToVideoUv(screen, sz, zoom, pan)
        assertEquals(uIn, uOut, 0.002f)
        assertEquals(vIn, vOut, 0.002f)

        val lockedSquare = ViewerInteractionManager.enforceCropBounds(0.1f, 0.1f, 0.9f, 0.5f, "1:1")
        val w = lockedSquare[2] - lockedSquare[0]
        val h = lockedSquare[3] - lockedSquare[1]
        assertEquals(1f, w / h, 0.03f)
    }

    @Test
    fun interactiveSegmentation_separatesForegroundSubjectFromBackgroundAndInverts() {
        val w = 64
        val h = 64
        val pixels = IntArray(w * h) { idx ->
            val x = idx % w
            val y = idx / w
            val inSubject = x in 20..44 && y in 18..46
            if (inSubject) {
                (0xFF shl 24) or (225 shl 16) or (165 shl 8) or 130
            } else {
                (0xFF shl 24) or (15 shl 16) or (25 shl 8) or 40
            }
        }
        val fgStroke = MaskBrushStroke(
            points = listOf(PowerWindowPoint(0.5f, 0.5f), PowerWindowPoint(0.52f, 0.52f)),
            isForeground = true,
            radius = 0.06f
        )
        val bgStroke = MaskBrushStroke(
            points = listOf(PowerWindowPoint(0.06f, 0.06f), PowerWindowPoint(0.14f, 0.08f)),
            isForeground = false,
            radius = 0.06f
        )
        val state = MagicMaskState(
            enabled = true,
            targetMode = "Object",
            strokes = listOf(fgStroke, bgStroke),
            feather = 0.1f,
            edgeRefine = 0.25f,
            invert = false
        )
        val matte = InteractiveSegmentationEngine.segmentPixels(pixels, w, h, state)
        val centerAlpha = matte.sampleBilinear(0.5f, 0.5f)
        val cornerAlpha = matte.sampleBilinear(0.06f, 0.06f)
        assertTrue("Expected subject center matte > 0.70, got $centerAlpha", centerAlpha > 0.70f)
        assertTrue("Expected background corner matte < 0.30, got $cornerAlpha", cornerAlpha < 0.30f)

        val invertedMatte = InteractiveSegmentationEngine.segmentPixels(pixels, w, h, state.copy(invert = true))
        val invCenter = invertedMatte.sampleBilinear(0.5f, 0.5f)
        val invCorner = invertedMatte.sampleBilinear(0.06f, 0.06f)
        assertTrue("Expected inverted center matte < 0.30, got $invCenter", invCenter < 0.30f)
        assertTrue("Expected inverted corner matte > 0.70, got $invCorner", invCorner > 0.70f)
    }

    @Test
    fun deltaKeyer_keysGreenScreenPreservesForegroundAndSuppressesSpill() {
        val state = DeltaKeyerState(
            enabled = true,
            preset = "Green Screen",
            keyColorR = 0.05f,
            keyColorG = 0.80f,
            keyColorB = 0.10f,
            threshold = 0.28f,
            softness = 0.10f,
            spillSuppression = 0.8f,
            despill = 0.7f,
            cleanBlack = 0.05f,
            cleanWhite = 0.05f
        )
        val greenOut = FloatArray(3)
        val greenAlpha = DeltaKeyerEngine.evaluatePixel(0.06f, 0.78f, 0.12f, state, greenOut)
        assertTrue("Expected green background alpha < 0.10, got $greenAlpha", greenAlpha < 0.10f)

        val skinOut = FloatArray(3)
        val skinAlpha = DeltaKeyerEngine.evaluatePixel(0.84f, 0.56f, 0.44f, state, skinOut)
        assertTrue("Expected foreground skin alpha > 0.90, got $skinAlpha", skinAlpha > 0.90f)

        // Spill-contaminated gray-green edge pixel: green excess should be suppressed
        val spillOut = FloatArray(3)
        DeltaKeyerEngine.evaluatePixel(0.55f, 0.75f, 0.52f, state.copy(threshold = 0.05f, softness = 0.02f), spillOut)
        assertTrue("Expected green spill reduced below 0.70, got ${spillOut[1]}", spillOut[1] < 0.70f)
    }

    @Test
    fun motionPatchTracker_tracksShiftedSyntheticFeatureAccurately() {
        val w = 96
        val h = 64
        fun renderFrameWithTarget(cx: Int, cy: Int): IntArray = IntArray(w * h) { idx ->
            val x = idx % w
            val y = idx / w
            val dx = x - cx
            val dy = y - cy
            val v = if (dx * dx + dy * dy <= 25) 240 else 20
            (0xFF shl 24) or (v shl 16) or (v shl 8) or v
        }
        val frameA = renderFrameWithTarget(40, 32)
        val frameB = renderFrameWithTarget(48, 36)
        val res = MotionPatchTrackerEngine.trackPatchBetweenFrames(
            prevPixels = frameA,
            nextPixels = frameB,
            w = w,
            h = h,
            anchorU = 40f / (w - 1),
            anchorV = 32f / (h - 1),
            boxRadiusNorm = 0.10f
        )
        val expectedU = 48f / (w - 1)
        val expectedV = 36f / (h - 1)
        assertTrue("Expected tracked U near $expectedU, got ${res.newU}", abs(res.newU - expectedU) < 0.03f)
        assertTrue("Expected tracked V near $expectedV, got ${res.newV}", abs(res.newV - expectedV) < 0.04f)
        assertTrue("Expected high tracker confidence > 0.75, got ${res.confidence}", res.confidence > 0.75f)
    }

    @Test
    fun cropMappingAndEffectsLibraryCategories_areComplete() {
        val (cu, cv) = ColorProcessingEngine.evaluateCroppedUv(0.5f, 0.5f, 0.2f, 0.1f, 0.8f, 0.9f)
        assertEquals(0.5f, cu, 0.001f)
        assertEquals(0.5f, cv, 0.001f)
        val (cu0, cv0) = ColorProcessingEngine.evaluateCroppedUv(0f, 0f, 0.2f, 0.1f, 0.8f, 0.9f)
        assertEquals(0.2f, cu0, 0.001f)
        assertEquals(0.1f, cv0, 0.001f)

        val requiredCategories = listOf(
            EffectCategory.COLOR,
            EffectCategory.KEYING,
            EffectCategory.MASKING,
            EffectCategory.BLUR,
            EffectCategory.DISTORTION,
            EffectCategory.GLOW,
            EffectCategory.LIGHT,
            EffectCategory.STYLIZATION,
            EffectCategory.TRACKING,
            EffectCategory.COMPOSITING,
            EffectCategory.AUDIO
        )
        requiredCategories.forEach { cat ->
            val items = EffectsRegistry.effects.value.filter { it.category == cat }
            assertTrue("Expected at least 1 effect in category ${cat.label}", items.isNotEmpty())
        }
    }
}
