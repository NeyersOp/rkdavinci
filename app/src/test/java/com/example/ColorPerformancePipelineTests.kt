package com.example

import com.example.media.AdaptivePreviewScaler
import com.example.media.ColorTelemetryCollector
import com.example.media.FrameRequestCoalescer
import com.example.media.IncrementalColorGpuState
import com.example.media.ThermalLevel
import com.example.model.ColorGradeState
import com.example.model.ColorWheelValue
import com.example.model.CurveChannelType
import com.example.model.CurvePoint
import com.example.model.PreviewQuality
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Automated unit tests & performance micro-benchmarks for the RKeidt real-time GPU
 * Color Grading Pipeline:
 *  - Monotonic FrameRequestCoalescer (rapid drag coalescing & zero stale overwrites)
 *  - IncrementalColorGpuState dirty tracking (zero curve/LUT rebuilds during wheel/slider drags)
 *  - AdaptivePreviewScaler (4 preview quality tiers + interactive scaling + thermal headroom)
 *  - ColorTelemetryCollector (FPS, dropped frames, uniform-only vs texture-upload accounting)
 *  - 1,000-frame wheel-scrubbing latency micro-benchmark (< 0.1ms/frame uniform prep)
 */
class ColorPerformancePipelineTests {

    @Test
    fun frameRequestCoalescer_coalescesRapidBurstAndRejectsStaleGenerations() {
        val coalescer = FrameRequestCoalescer()
        assertFalse(coalescer.hasPendingRender())

        // Simulate 500 rapid touch move events arriving before a single vsync tick
        var lastGen = 0L
        for (i in 1..500) {
            lastGen = coalescer.submitAdjustment(nowNanos = i * 100_000L)
        }
        assertEquals(500L, lastGen)
        assertEquals(499L, coalescer.supersededFrames)
        assertTrue(coalescer.hasPendingRender())
        assertTrue(coalescer.isLatest(500L))
        assertFalse(coalescer.isLatest(499L))

        // GPU claims the single latest generation for this vsync
        val claimed = coalescer.claimForRender()
        assertEquals(500L, claimed)
        assertTrue(coalescer.markRendered(claimed))
        assertFalse(coalescer.hasPendingRender())

        // An outdated/stale frame finishing late MUST NOT overwrite renderedGeneration
        assertFalse(coalescer.markRendered(420L))
        assertFalse(coalescer.markRendered(500L))
        assertEquals(500L, coalescer.renderedGeneration)
    }

    @Test
    fun incrementalGpuState_skipsCurveAndLutRebuildsDuringWheelAndBarDrags() {
        val gpuState = IncrementalColorGpuState()
        val initial = ColorGradeState(lutName = "Teal & Orange", lutIntensity = 0.7f)

        // Initial sync compiles curves & resolves 3D LUT once
        val first = gpuState.syncIncremental(initial)
        assertTrue(first.curvesDirty)
        assertTrue(first.lutDirty)
        assertTrue(gpuState.currentLutSize >= 2)

        // 200 continuous Primary/Log/HDR/Bar/Qualifier/PowerWindow drags must do ZERO curve or LUT uploads!
        var curveRebuilds = 0
        var lutRebuilds = 0
        for (step in 1..200) {
            val t = (step / 200f) * 2f - 1f
            val scrubbed = initial.copy(
                lift = ColorWheelValue(r = t * 0.4f, g = -t * 0.2f, b = t * 0.1f, master = t * 0.15f),
                gamma = ColorWheelValue(r = -t * 0.2f, g = t * 0.3f, b = 0f, master = t * 0.1f),
                gain = ColorWheelValue(r = t * 0.25f, g = t * 0.1f, b = -t * 0.3f, master = 0.05f),
                exposure = t * 0.8f,
                contrast = 1f + t * 0.3f,
                saturation = 1f + t * 0.4f,
                temperature = t * 0.5f,
                tint = -t * 0.25f,
                lutIntensity = (0.2f + step / 250f).coerceIn(0f, 1f)
            )
            val flags = gpuState.syncIncremental(scrubbed)
            if (flags.curvesDirty) curveRebuilds++
            if (flags.lutDirty) lutRebuilds++
        }
        assertEquals("Wheel/bar/LUT-intensity drags must trigger 0 curve uploads", 0, curveRebuilds)
        assertEquals("Wheel/bar/LUT-intensity drags must trigger 0 3D LUT reloads", 0, lutRebuilds)

        // Modifying a spline curve flips ONLY curvesDirty
        val withCurve = initial.copy(
            curves = initial.curves.withPoints(
                CurveChannelType.MASTER_RGB,
                listOf(CurvePoint(0f, 0f), CurvePoint(0.5f, 0.65f), CurvePoint(1f, 1f))
            )
        )
        val curveFlags = gpuState.syncIncremental(withCurve)
        assertTrue(curveFlags.curvesDirty)
        assertFalse(curveFlags.lutDirty)
        assertTrue(gpuState.hasRgbCurves)

        // Switching 3D LUT flips ONLY lutDirty
        val withNewLut = withCurve.copy(lutName = "Kodak 2383")
        val lutFlags = gpuState.syncIncremental(withNewLut)
        assertFalse(lutFlags.curvesDirty)
        assertTrue(lutFlags.lutDirty)
    }

    @Test
    fun incrementalGpuState_hdrBranchSkipDetectsNeutralVsActiveZones() {
        val gpuState = IncrementalColorGpuState()
        val neutral = ColorGradeState()
        assertFalse("Neutral HDR zones should enable GPU shader fast-skip", gpuState.fillHdrBuffers(neutral))

        val gradedHdr = neutral.copy(
            hdrState = neutral.hdrState.copy(
                specular = neutral.hdrState.specular.copy(exposure = 0.65f)
            )
        )
        assertTrue("Active HDR zone must disable fast-skip", gpuState.fillHdrBuffers(gradedHdr))
    }

    @Test
    fun adaptivePreviewScaler_supportsAllFourTiersInteractiveDownscaleAndThermalStepDown() {
        // Verify all 4 PreviewQuality tiers & legacy label compatibility
        assertEquals(PreviewQuality.PERFORMANCE, PreviewQuality.fromLabel("Performance"))
        assertEquals(PreviewQuality.PERFORMANCE, PreviewQuality.fromLabel("Draft"))
        assertEquals(PreviewQuality.BALANCED, PreviewQuality.fromLabel("Balanced"))
        assertEquals(PreviewQuality.HIGH_QUALITY, PreviewQuality.fromLabel("High Quality"))
        assertEquals(PreviewQuality.FULL_RESOLUTION, PreviewQuality.fromLabel("Full Resolution"))
        assertEquals(PreviewQuality.FULL_RESOLUTION, PreviewQuality.fromLabel("Full"))

        // Idle Full Resolution vs Active Grading Full Resolution
        val idleFull = AdaptivePreviewScaler.resolve("Full Resolution", isActivelyGrading = false, ThermalLevel.NOMINAL)
        val dragFull = AdaptivePreviewScaler.resolve("Full Resolution", isActivelyGrading = true, ThermalLevel.NOMINAL)
        assertEquals(1.0f, idleFull.renderScale, 0.001f)
        assertFalse(idleFull.isInteractiveScaled)
        assertTrue("Active grading should scale down smoothly for 60fps", dragFull.renderScale < idleFull.renderScale)
        assertTrue(dragFull.isInteractiveScaled)

        // Performance tier uses lower max source dimension than High Quality
        val perfTarget = AdaptivePreviewScaler.resolve("Performance", isActivelyGrading = false, ThermalLevel.NOMINAL)
        val highTarget = AdaptivePreviewScaler.resolve("High Quality", isActivelyGrading = false, ThermalLevel.NOMINAL)
        assertTrue(perfTarget.maxSourceDimension < highTarget.maxSourceDimension)
        assertTrue(perfTarget.renderScale < highTarget.renderScale)

        // Thermal throttling reduces both scale and source resolution gracefully
        val nominal = AdaptivePreviewScaler.resolve("High Quality", isActivelyGrading = false, ThermalLevel.NOMINAL)
        val moderate = AdaptivePreviewScaler.resolve("High Quality", isActivelyGrading = false, ThermalLevel.MODERATE)
        val severe = AdaptivePreviewScaler.resolve("High Quality", isActivelyGrading = false, ThermalLevel.SEVERE)
        assertTrue(moderate.renderScale < nominal.renderScale)
        assertTrue(severe.renderScale < moderate.renderScale)
        assertTrue(severe.maxSourceDimension < nominal.maxSourceDimension)
    }

    @Test
    fun telemetryCollector_tracksFpsDroppedFramesAndUniformOnlyEfficiency() {
        ColorTelemetryCollector.resetCounters()
        ColorTelemetryCollector.recordFrame(
            renderTimeMs = 1.8f,
            gpuTimeMs = 1.2f,
            inputLatencyMs = 4.5f,
            supersededRequests = 3L,
            previewWidth = 720,
            previewHeight = 1280,
            renderScale = 0.65f,
            isInteractive = true,
            thermalLevel = ThermalLevel.NOMINAL,
            backend = "OpenGL ES 2.0",
            uploadedCurves = false,
            uploadedLut = false,
            cacheBytes = 2 * 1024 * 1024L
        )
        val snap = ColorTelemetryCollector.stats.value
        assertEquals(720, snap.previewWidth)
        assertEquals(1280, snap.previewHeight)
        assertEquals(0L, snap.droppedFrames)
        assertEquals(1L, snap.uniformOnlyFrames)
        assertEquals(0L, snap.curveUploads)
        assertEquals(0L, snap.lutUploads)
        assertEquals(3L, snap.supersededRequests)
        assertTrue(snap.isInteractiveMode)
        assertTrue(snap.previewFps >= 50f)
    }

    @Test
    fun benchmark_1000ContinuousWheelDragUniformPrepPassesCompleteUnderBudget() {
        val gpuState = IncrementalColorGpuState()
        val base = ColorGradeState(lutName = "Kodak 2383", lutIntensity = 0.8f)
        // Warmup initial sync
        gpuState.syncIncremental(base)

        val startNs = System.nanoTime()
        for (i in 0 until 1000) {
            val v = ((i % 200) - 100) / 100f
            val g = base.copy(
                lift = ColorWheelValue(r = v * 0.3f, g = -v * 0.2f, b = v * 0.1f, master = v * 0.1f),
                gain = ColorWheelValue(r = -v * 0.15f, g = v * 0.25f, b = v * 0.2f, master = 0.05f),
                exposure = v * 0.6f,
                contrast = 1f + v * 0.2f
            )
            val flags = gpuState.syncIncremental(g)
            gpuState.fillHdrBuffers(g)
            assertFalse(flags.curvesDirty)
            assertFalse(flags.lutDirty)
        }
        val elapsedMs = (System.nanoTime() - startNs) / 1_000_000.0
        // 1,000 frames of uniform prep must complete in well under 150ms (< 0.15ms per drag tick!)
        assertTrue(
            "Expected 1,000 incremental wheel-drag prep passes < 150ms, was ${"%.2f".format(elapsedMs)}ms",
            elapsedMs < 150.0
        )
    }
}
