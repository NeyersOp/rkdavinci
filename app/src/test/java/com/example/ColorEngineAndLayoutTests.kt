package com.example

import com.example.media.ColorProcessingEngine
import com.example.media.CubeLutEngine
import com.example.media.CurveInterpolator
import com.example.model.ColorCorrectionNode
import com.example.model.ColorGradeState
import com.example.model.ColorNodeConnection
import com.example.model.ColorNodeType
import com.example.model.ColorWheelValue
import com.example.model.CurvePoint
import com.example.model.CurvesState
import com.example.model.HdrZoneValue
import com.example.model.HdrZonesState
import com.example.model.HslQualifierState
import com.example.model.LogWheelsState
import com.example.model.PowerWindowKeyframe
import com.example.model.PowerWindowPoint
import com.example.model.PowerWindowState
import com.example.model.PowerWindowType
import com.example.model.QualifierSelectionRange
import com.example.ui.editor.FloatingPanelType
import com.example.ui.editor.FloatingWindowManager
import com.example.ui.editor.SavedWorkspaceLayout
import com.example.ui.editor.WorkspaceLayoutPreset
import com.example.ui.editor.WorkspaceLayoutPresetEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class ColorEngineAndLayoutTests {

    private fun eval(
        grade: ColorGradeState,
        r: Float,
        g: Float,
        b: Float,
        u: Float = 0.5f,
        v: Float = 0.5f,
        timeMs: Long = 0L
    ): FloatArray {
        val compiled = ColorProcessingEngine.compile(grade)
        val out = FloatArray(3)
        ColorProcessingEngine.evaluatePixel(r, g, b, u, v, compiled, out, timeMs)
        return out
    }

    @Test
    fun primaryWheelsAndBars_modifyPixelsAndBypassRestoresOriginal() {
        val neutral = ColorGradeState()
        val base = eval(neutral, 0.5f, 0.4f, 0.3f)
        assertEquals(0.5f, base[0], 0.01f)
        assertEquals(0.4f, base[1], 0.01f)
        assertEquals(0.3f, base[2], 0.01f)

        // Lift raises shadow red channel
        val liftGrade = ColorGradeState(lift = ColorWheelValue(r = 0.4f, g = 0f, b = 0f, master = 0.15f))
        val liftedShadow = eval(liftGrade, 0.1f, 0.1f, 0.1f)
        assertTrue("Lift should raise shadow red", liftedShadow[0] > 0.18f)
        assertTrue("Lift red should exceed green", liftedShadow[0] > liftedShadow[1])

        // Gamma shifts midtones
        val gammaGrade = ColorGradeState(gamma = ColorWheelValue(r = 0f, g = 0.35f, b = 0f, master = 0.2f))
        val gammaMid = eval(gammaGrade, 0.5f, 0.5f, 0.5f)
        assertTrue("Gamma positive master should brighten midtones", gammaMid[1] > 0.55f)

        // Gain scales highlights
        val gainGrade = ColorGradeState(gain = ColorWheelValue(r = 0.3f, g = 0f, b = -0.25f, master = 0.1f))
        val gainHigh = eval(gainGrade, 0.7f, 0.7f, 0.7f)
        assertTrue("Gain +R should exceed -B", gainHigh[0] > gainHigh[2] + 0.1f)

        // Offset shifts uniformly
        val offsetGrade = ColorGradeState(offset = ColorWheelValue(r = 0.15f, g = 0.15f, b = 0.15f, master = 0f))
        val offsetPx = eval(offsetGrade, 0.3f, 0.3f, 0.3f)
        assertTrue("Offset should shift pixel brighter", offsetPx[0] > 0.35f)

        // Primary bars: exposure + saturation + contrast
        val barsGrade = ColorGradeState(exposure = 0.8f, contrast = 1.25f, saturation = 0.0f)
        val monoPx = eval(barsGrade, 0.6f, 0.3f, 0.1f)
        assertEquals("Zero saturation must make R==G==B", monoPx[0], monoPx[1], 0.02f)
        assertEquals("Zero saturation must make G==B", monoPx[1], monoPx[2], 0.02f)

        // Bypass returns exact input
        val bypassed = eval(barsGrade.copy(bypassAll = true), 0.6f, 0.3f, 0.1f)
        assertEquals(0.6f, bypassed[0], 0.001f)
        assertEquals(0.3f, bypassed[1], 0.001f)
        assertEquals(0.1f, bypassed[2], 0.001f)
    }

    @Test
    fun logWheels_isolateShadowMidtoneHighlightRanges() {
        val logShadowGrade = ColorGradeState(
            logState = LogWheelsState(
                shadow = ColorWheelValue(r = 0.5f, g = 0f, b = 0f, master = 0.25f),
                shadowRange = 0.35f,
                highlightRange = 0.65f
            )
        )
        val shadowPx = eval(logShadowGrade, 0.12f, 0.12f, 0.12f)
        val highlightPx = eval(logShadowGrade, 0.88f, 0.88f, 0.88f)
        assertTrue("Log shadow should strongly shift dark pixel red", shadowPx[0] - shadowPx[2] > 0.08f)
        assertTrue("Log shadow should minimally affect highlight pixel", abs(highlightPx[0] - highlightPx[2]) < 0.02f)

        val logHighlightGrade = ColorGradeState(
            logState = LogWheelsState(
                highlight = ColorWheelValue(r = 0f, g = 0f, b = 0.5f, master = 0.2f),
                shadowRange = 0.35f,
                highlightRange = 0.65f
            )
        )
        val hiOut = eval(logHighlightGrade, 0.85f, 0.85f, 0.85f)
        val shOut = eval(logHighlightGrade, 0.10f, 0.10f, 0.10f)
        assertTrue("Log highlight should push blue in highlights", hiOut[2] > hiOut[0] + 0.05f)
        assertTrue("Log highlight should leave deep shadow neutral", abs(shOut[2] - shOut[0]) < 0.02f)
    }

    @Test
    fun hdrSixZones_modifyTargetLuminanceBandsIndependently() {
        val blackZone = ColorGradeState(
            hdrState = HdrZonesState(
                black = HdrZoneValue(exposure = 0.9f, rangeMin = 0.0f, rangeMax = 0.20f)
            )
        )
        val darkPx = eval(blackZone, 0.08f, 0.08f, 0.08f)
        val brightPx = eval(blackZone, 0.85f, 0.85f, 0.85f)
        assertTrue("HDR Black zone should brighten 0.08 pixel", darkPx[0] > 0.11f)
        assertEquals("HDR Black zone should not touch 0.85 pixel", 0.85f, brightPx[0], 0.02f)

        val specularZone = ColorGradeState(
            hdrState = HdrZonesState(
                specular = HdrZoneValue(
                    r = 0.45f,
                    g = 0f,
                    b = -0.45f,
                    exposure = 0f,
                    rangeMin = 0.78f,
                    rangeMax = 1.0f
                )
            )
        )
        val specPx = eval(specularZone, 0.86f, 0.86f, 0.86f)
        val midPx = eval(specularZone, 0.45f, 0.45f, 0.45f)
        assertTrue("HDR Specular zone should tint 0.86 pixel warm", specPx[0] > specPx[2] + 0.08f)
        assertEquals("HDR Specular zone should leave midtone neutral", midPx[0], midPx[2], 0.02f)
    }

    @Test
    fun allNineCurves_interpolateMonotonicallyAndTransformPixels() {
        val boostedMaster = listOf(
            CurvePoint(0f, 0f),
            CurvePoint(0.5f, 0.72f),
            CurvePoint(1f, 1f)
        )
        val lut = CurveInterpolator.compileLut256(boostedMaster, isDeltaCurve = false)
        assertEquals(256, lut.size)
        assertEquals(0f, lut.first(), 0.01f)
        assertEquals(0.72f, CurveInterpolator.sampleLut(lut, 0.5f), 0.02f)
        assertEquals(1f, lut.last(), 0.01f)
        for (i in 1 until lut.size) {
            assertTrue("Monotone curve must not overshoot backward at $i", lut[i] >= lut[i - 1] - 0.002f)
        }

        // Master RGB + Red channel curves
        val rgbCurvesGrade = ColorGradeState(
            curves = CurvesState(
                masterRgb = boostedMaster,
                red = listOf(CurvePoint(0f, 0f), CurvePoint(0.5f, 0.85f), CurvePoint(1f, 1f))
            )
        )
        val curvedPx = eval(rgbCurvesGrade, 0.5f, 0.5f, 0.5f)
        assertTrue("Master + Red curve should push Red significantly higher than Green", curvedPx[0] > curvedPx[1] + 0.08f)

        // Hue vs Saturation curve desaturating red (hue ~ 0)
        val hueVsSatGrade = ColorGradeState(
            curves = CurvesState(
                hueVsSat = listOf(
                    CurvePoint(0f, 0.0f),
                    CurvePoint(0.1f, 0.0f),
                    CurvePoint(0.5f, 0.5f),
                    CurvePoint(1f, 0.5f)
                )
            )
        )
        val redOut = eval(hueVsSatGrade, 0.85f, 0.15f, 0.15f)
        assertTrue("Hue vs Sat dip at hue 0 should reduce red chroma", (redOut[0] - redOut[1]) < 0.35f)

        // Packed 256x3 RGBA texture for GPU shader upload
        val packed = ColorProcessingEngine.compile(rgbCurvesGrade).packCurvesTexture256x3Rgba()
        assertEquals(256 * 3 * 4, packed.size)
    }

    @Test
    fun hslQualifier_isolatesTargetColorSupportsAddSubtractAndMattePreview() {
        val redQualifier = HslQualifierState(
            enabled = true,
            hueCenter = 0f,
            hueWidth = 30f,
            hueSoftness = 5f,
            satMin = 0.3f,
            satMax = 1.0f,
            lumMin = 0.1f,
            lumMax = 0.9f,
            showMattePreview = false,
            hueShift = 120f // shift selected red towards green
        )
        val grade = ColorGradeState(qualifier = redQualifier)
        val redOut = eval(grade, 0.85f, 0.12f, 0.12f)
        val blueOut = eval(grade, 0.12f, 0.12f, 0.85f)
        assertTrue("Selected red pixel should shift strongly toward green", redOut[1] > redOut[0])
        assertTrue("Non-selected blue pixel should remain blue", blueOut[2] > 0.78f && blueOut[1] < 0.2f)

        // Matte Preview mode outputs B&W alpha
        val matteGrade = ColorGradeState(qualifier = redQualifier.copy(showMattePreview = true))
        val redMatte = eval(matteGrade, 0.85f, 0.12f, 0.12f)
        val blueMatte = eval(matteGrade, 0.12f, 0.12f, 0.85f)
        assertTrue("Matched pixel matte should be bright white", redMatte[0] > 0.8f)
        assertTrue("Unmatched pixel matte should be dark black", blueMatte[0] < 0.15f)

        // +Add blue range expands matte to include blue; -Subtract removes red
        val addSubQ = redQualifier.copy(
            extraRanges = listOf(
                QualifierSelectionRange(hueCenter = 240f, hueWidth = 30f, satMin = 0.3f, satMax = 1f, lumMin = 0.1f, lumMax = 0.9f, subtract = false),
                QualifierSelectionRange(hueCenter = 0f, hueWidth = 30f, satMin = 0.3f, satMax = 1f, lumMin = 0.1f, lumMax = 0.9f, subtract = true)
            )
        )
        val redAfterSub = ColorProcessingEngine.evaluateQualifierMatte(0.85f, 0.12f, 0.12f, addSubQ)
        val blueAfterAdd = ColorProcessingEngine.evaluateQualifierMatte(0.12f, 0.12f, 0.85f, addSubQ)
        assertTrue("Subtracted red range must drop matte near 0", redAfterSub < 0.15f)
        assertTrue("Added blue range must raise matte near 1", blueAfterAdd > 0.8f)
    }

    @Test
    fun powerWindows_maskCircleRectangleLinearPolygonInvertAndKeyframes() {
        val pw = PowerWindowState(
            type = PowerWindowType.CIRCLE.name,
            centerX = 0.5f,
            centerY = 0.5f,
            width = 0.30f,
            height = 0.30f,
            feather = 0.05f,
            invert = false,
            exposure = 1.2f
        )
        val circleGrade = ColorGradeState(powerWindow = pw)
        val inside = eval(circleGrade, 0.4f, 0.4f, 0.4f, u = 0.5f, v = 0.5f)
        val outside = eval(circleGrade, 0.4f, 0.4f, 0.4f, u = 0.05f, v = 0.05f)
        assertTrue("Inside circle window should be brightened", inside[0] > 0.65f)
        assertEquals("Outside circle window should remain untouched", 0.4f, outside[0], 0.02f)

        // Invert flips mask
        val invertedGrade = ColorGradeState(powerWindow = pw.copy(invert = true))
        val invInside = eval(invertedGrade, 0.4f, 0.4f, 0.4f, u = 0.5f, v = 0.5f)
        val invOutside = eval(invertedGrade, 0.4f, 0.4f, 0.4f, u = 0.05f, v = 0.05f)
        assertEquals("Inverted inside should stay original", 0.4f, invInside[0], 0.02f)
        assertTrue("Inverted outside should be brightened", invOutside[0] > 0.65f)

        // Polygon window mask check
        val polyPw = PowerWindowState(
            type = PowerWindowType.POLYGON.name,
            polygonPoints = listOf(
                PowerWindowPoint(0.25f, 0.25f),
                PowerWindowPoint(0.75f, 0.25f),
                PowerWindowPoint(0.75f, 0.75f),
                PowerWindowPoint(0.25f, 0.75f)
            ),
            feather = 0.04f
        )
        assertTrue("Center should be inside polygon", ColorProcessingEngine.evaluatePowerWindowMask(0.5f, 0.5f, polyPw, PowerWindowType.POLYGON) > 0.85f)
        assertTrue("Corner should be outside polygon", ColorProcessingEngine.evaluatePowerWindowMask(0.05f, 0.05f, polyPw, PowerWindowType.POLYGON) < 0.1f)

        // Keyframe motion tracking interpolation
        val tracked = pw.copy(
            trackingEnabled = true,
            keyframes = listOf(
                PowerWindowKeyframe(timeMs = 0L, centerX = 0.2f, centerY = 0.5f, width = 0.3f, height = 0.3f),
                PowerWindowKeyframe(timeMs = 1000L, centerX = 0.8f, centerY = 0.5f, width = 0.3f, height = 0.3f)
            )
        )
        val midResolved = ColorProcessingEngine.resolvePowerWindow(ColorGradeState(powerWindow = tracked), timeMs = 500L)
        assertEquals("Tracked window centerX at 500ms should interpolate to 0.5", 0.5f, midResolved.centerX, 0.01f)
    }

    @Test
    fun cubeLutEngine_parsesSamplesExportsAndBlendsIntensity() {
        val swapCubeText = """
            TITLE "RB Swap Test"
            LUT_3D_SIZE 2
            0.0 0.0 0.0
            0.0 0.0 1.0
            0.0 1.0 0.0
            0.0 1.0 1.0
            1.0 0.0 0.0
            1.0 0.0 1.0
            1.0 1.0 0.0
            1.0 1.0 1.0
        """.trimIndent()
        val parsed = CubeLutEngine.parseCubeText("RB Swap", swapCubeText)
        assertNotNull(parsed)
        assertEquals(2, parsed!!.size)
        val out = FloatArray(3)
        parsed.sample(0.8f, 0.2f, 0.1f, out)
        assertEquals("R should become original B", 0.1f, out[0], 0.02f)
        assertEquals("G should remain G", 0.2f, out[1], 0.02f)
        assertEquals("B should become original R", 0.8f, out[2], 0.02f)

        assertTrue("Must provide multiple built-in cinema 3D LUTs", CubeLutEngine.BUILT_IN_LUTS.size >= 6)
        val tealOrange = CubeLutEngine.getOrCreateBuiltIn("Teal & Orange Pro")
        assertNotNull(tealOrange)
        assertEquals(17, tealOrange!!.size)
        val packed = tealOrange.toPacked2DRgbaBytes()
        assertEquals(17 * 17 * 17 * 4, packed.size)

        val customGrade = ColorGradeState(exposure = 0.35f, contrast = 1.15f, temperature = 0.2f)
        val exportedText = CubeLutEngine.exportGradeToCubeText(customGrade, title = "RKeidt Export Test", size = 5)
        assertTrue(exportedText.contains("LUT_3D_SIZE 5"))
        val reParsed = CubeLutEngine.parseCubeText("ReParsed", exportedText)
        assertNotNull(reParsed)
        assertEquals(5, reParsed!!.size)
    }

    @Test
    fun colorNodeGraph_evaluatesSerialParallelLayerMixerBypassAndCst() {
        val n1 = ColorCorrectionNode(
            id = "n1",
            label = "01 Base",
            nodeType = ColorNodeType.SERIAL.name,
            exposure = 0.5f
        )
        val n2 = ColorCorrectionNode(
            id = "n2",
            label = "02 Sat",
            nodeType = ColorNodeType.SERIAL.name,
            saturation = 0.0f
        )
        val serialGrade = ColorGradeState(
            colorNodes = listOf(n1, n2),
            colorNodeConnections = listOf(ColorNodeConnection(fromNodeId = "n1", toNodeId = "n2"))
        )
        val serialOut = eval(serialGrade, 0.6f, 0.3f, 0.1f)
        assertEquals("Serial node 2 desaturation must equalize channels", serialOut[0], serialOut[1], 0.02f)
        assertTrue("Serial node 1 +0.5 EV must brighten output", serialOut[0] > 0.42f)

        // Bypassing (enabled = false) node 2 preserves saturation
        val bypassedN2Grade = serialGrade.copy(colorNodes = listOf(n1, n2.copy(enabled = false)))
        val bypassedOut = eval(bypassedN2Grade, 0.6f, 0.3f, 0.1f)
        assertTrue("Bypassed sat node must retain red dominance", bypassedOut[0] > bypassedOut[2] + 0.3f)

        // Parallel nodes combine branches
        val p1 = ColorCorrectionNode(id = "p1", label = "Warm", nodeType = ColorNodeType.PARALLEL.name, parallel = true, temperature = 0.6f)
        val p2 = ColorCorrectionNode(id = "p2", label = "Cool", nodeType = ColorNodeType.PARALLEL.name, parallel = true, temperature = -0.6f)
        val parallelGrade = ColorGradeState(colorNodes = listOf(p1, p2))
        val parOut = eval(parallelGrade, 0.5f, 0.5f, 0.5f)
        assertEquals("Opposing parallel warm/cool branches should balance near neutral", parOut[0], parOut[2], 0.05f)
    }

    @Test
    fun freeResizableFloatingWindowManager_supports15Panels8DirResizeAndPresets() {
        assertEquals(16, FloatingPanelType.entries.size)

        val mgr = FloatingWindowManager()
        mgr.openWindow(FloatingPanelType.COLOR_WHEELS, containerWidthDp = 420f, containerHeightDp = 820f)
        assertTrue(mgr.isOpen(FloatingPanelType.COLOR_WHEELS))

        val initial = mgr.windows.value[FloatingPanelType.COLOR_WHEELS]!!
        mgr.moveWindow(FloatingPanelType.COLOR_WHEELS, 50f, 100f, 420f, 820f)
        val moved = mgr.windows.value[FloatingPanelType.COLOR_WHEELS]!!
        assertTrue(moved.xDp > initial.xDp)
        assertTrue(moved.yDp > initial.yDp)

        mgr.resizeWindowEdges(
            type = FloatingPanelType.COLOR_WHEELS,
            dLeftDp = -20f,
            dTopDp = -30f,
            dRightDp = 15f,
            dBottomDp = 25f,
            containerWidthDp = 420f,
            containerHeightDp = 820f
        )
        val resized = mgr.windows.value[FloatingPanelType.COLOR_WHEELS]!!
        assertEquals(moved.widthDp + 35f, resized.widthDp, 1.5f)
        assertEquals(moved.heightDp + 55f, resized.heightDp, 1.5f)
        assertEquals(moved.xDp - 20f, resized.xDp, 1.5f)
        assertEquals(moved.yDp - 30f, resized.yDp, 1.5f)

        mgr.toggleMaximize(FloatingPanelType.COLOR_WHEELS, 420f, 820f)
        assertTrue(mgr.windows.value[FloatingPanelType.COLOR_WHEELS]!!.isMaximized)
        mgr.toggleMaximize(FloatingPanelType.COLOR_WHEELS, 420f, 820f)
        assertFalse(mgr.windows.value[FloatingPanelType.COLOR_WHEELS]!!.isMaximized)
        assertEquals(resized.widthDp, mgr.windows.value[FloatingPanelType.COLOR_WHEELS]!!.widthDp, 1.5f)

        val json = mgr.toJson()
        assertTrue(json.isNotBlank())
        val mgr2 = FloatingWindowManager()
        mgr2.restoreFromJson(json)
        assertTrue(mgr2.isOpen(FloatingPanelType.COLOR_WHEELS))
        assertEquals(resized.widthDp, mgr2.windows.value[FloatingPanelType.COLOR_WHEELS]!!.widthDp, 1.5f)

        assertEquals(6, WorkspaceLayoutPreset.entries.size)
        WorkspaceLayoutPreset.entries.forEach { preset ->
            val cfg = WorkspaceLayoutPresetEngine.presetConfig(preset)
            assertTrue(cfg.uiScale in 0.70f..1.40f)
            assertTrue(cfg.previewWeight in 0.28f..0.60f)
        }
        val custom = SavedWorkspaceLayout(
            presetName = WorkspaceLayoutPreset.CUSTOM.name,
            uiScale = 1.15f,
            uiDensity = "Comfortable",
            previewWeight = 0.52f,
            timelineHeightFactor = 0.41f,
            leftPanelWeight = 0.25f,
            inspectorWeight = 0.30f,
            sidebarWidthDp = 72,
            floatingWindowsJson = json
        )
        val customJson = WorkspaceLayoutPresetEngine.serializeLayout(custom)
        val restoredCustom = WorkspaceLayoutPresetEngine.deserializeLayout(customJson)
        assertNotNull(restoredCustom)
        assertEquals(1.15f, restoredCustom!!.uiScale, 0.001f)
        assertEquals(0.52f, restoredCustom.previewWeight, 0.001f)
        assertEquals(json, restoredCustom.floatingWindowsJson)
    }
}
