package com.example

import com.example.media.BuiltInSfxLibrary
import com.example.media.ColorProcessingEngine
import com.example.media.ExportQueueEstimator
import com.example.media.FairlightAudioAnalyzer
import com.example.media.FairlightDspChain
import com.example.media.IncrementalColorGpuState
import com.example.media.VoiceoverRecorder
import com.example.model.AudioSettingsData
import com.example.model.ColorCorrectionNode
import com.example.model.ColorGradeState
import com.example.model.ColorNodeType
import com.example.model.ExportQueueJob
import com.example.model.ExportQueueStatus
import com.example.model.MasterAudioBusState
import com.example.model.WorkspacePage
import com.example.ui.editor.FloatingPanelType
import com.example.ui.editor.FloatingWindowManager
import com.example.ui.editor.NavBarPosition
import com.example.ui.editor.SavedWorkspaceLayout
import com.example.ui.editor.SidePanelSide
import com.example.ui.editor.ToolbarPosition
import com.example.ui.editor.WorkspaceLayoutPreset
import com.example.ui.editor.WorkspaceLayoutPresetEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlin.math.sqrt

class RKeidtFairlightAndUpgradeTests {

    @Test
    fun fairlightDspChain_masterMuteSilencesAudio() {
        val chain = FairlightDspChain(sampleRate = 44_100)
        val frames = 512
        val buf = FloatArray(frames * 2) { i -> sin(2.0 * PI * 440.0 * (i / 2) / 44_100.0).toFloat() * 0.5f }
        chain.processStereoInPlace(
            interleaved = buf,
            frameCount = frames,
            cfg = AudioSettingsData(),
            master = MasterAudioBusState(masterMuted = true)
        )
        assertTrue(buf.all { it == 0f })
        assertEquals(0f, chain.peakLeft, 1e-6f)
        assertEquals(0f, chain.peakRight, 1e-6f)
    }

    @Test
    fun fairlightDspChain_limiterClampsHotSignalAndProducesFiniteOutputWithAllEffects() {
        val chain = FairlightDspChain(sampleRate = 44_100)
        val frames = 2048
        val buf = FloatArray(frames * 2) { i ->
            val t = (i / 2).toFloat() / 44_100f
            val base = (sin(2.0 * PI * 220.0 * t) + 0.7 * sin(2.0 * PI * 1800.0 * t) + 0.4 * sin(2.0 * PI * 6800.0 * t)).toFloat()
            if (i % 2 == 0) base * 1.4f else base * 0.9f
        }
        val cfg = AudioSettingsData(
            volume = 1.4f,
            eqBassDb = 4f,
            eqMidDb = -2f,
            eqTrebleDb = 3f,
            eq5BandDb = listOf(2f, -1f, 1.5f, 2f, -1f),
            parametricGainDb = 3f,
            compressorThresholdDb = -18f,
            compressorRatio = 4f,
            limiterCeilingDb = -1f,
            noiseGateThresholdDb = -50f,
            deEsserAmount = 0.5f,
            reverbMix = 0.25f,
            delayMix = 0.2f,
            delayTimeMs = 120,
            chorusMix = 0.2f,
            flangerMix = 0.15f,
            distortionAmount = 0.25f,
            stereoWidth = 1.3f,
            noiseReduction = 0.4f,
            voiceIsolation = 0.5f
        )
        chain.processStereoInPlace(
            interleaved = buf,
            frameCount = frames,
            cfg = cfg,
            master = MasterAudioBusState(limiterCeilingDb = -1f, masterVolume = 1.0f)
        )
        val ceilingLin = FairlightDspChain.dbToLin(-1f) + 0.02f
        for (sample in buf) {
            assertTrue("Sample must be finite", sample.isFinite())
            assertTrue("Limiter ceiling violated: $sample", abs(sample) <= ceilingLin)
        }
        assertTrue("Live meter must report signal", chain.peakLeft > 0.05f && chain.peakRight > 0.05f)
    }

    @Test
    fun fairlightDspChain_stereoWidthZeroCollapsesToMono() {
        val chain = FairlightDspChain(sampleRate = 44_100)
        val frames = 256
        val buf = FloatArray(frames * 2)
        for (f in 0 until frames) {
            buf[f * 2] = 0.6f
            buf[f * 2 + 1] = -0.2f
        }
        chain.processStereoInPlace(
            interleaved = buf,
            frameCount = frames,
            cfg = AudioSettingsData(stereoWidth = 0f),
            master = MasterAudioBusState()
        )
        for (f in 0 until frames) {
            assertEquals(buf[f * 2], buf[f * 2 + 1], 1e-4f)
        }
    }

    @Test
    fun fairlightDspChain_noiseGateAttenuatesQuietFloor() {
        val chain = FairlightDspChain(sampleRate = 44_100)
        val frames = 4096
        val buf = FloatArray(frames * 2) { 0.0005f } // ~ -66 dB
        chain.processStereoInPlace(
            interleaved = buf,
            frameCount = frames,
            cfg = AudioSettingsData(noiseGateThresholdDb = -30f)
        )
        val tailRms = sqrt(buf.slice((frames * 2 - 200) until frames * 2).map { it * it }.average()).toFloat()
        assertTrue("Noise gate should attenuate quiet signal, got $tailRms", tailRms < 0.0002f)
    }

    @Test
    fun fairlightAudioAnalyzer_detects120BpmBeatsClippingAndSilenceDeterministically() {
        val sr = 22_050
        val totalSec = 6
        val samples = FloatArray(sr * totalSec)
        // Sharp percussive bursts every 0.5s (= 120 BPM) for first 4s, leave 4..6s silent
        for (beatIdx in 0 until 8) {
            val start = (beatIdx * 0.5f * sr).toInt()
            val burstLen = (0.045f * sr).toInt()
            for (k in 0 until burstLen) {
                val idx = start + k
                if (idx < samples.size) {
                    val env = 1f - (k.toFloat() / burstLen)
                    val s = sin(2.0 * PI * 180.0 * k / sr).toFloat() * env * if (beatIdx == 0) 1.0f else 0.7f
                    samples[idx] = s
                }
            }
        }
        val a1 = FairlightAudioAnalyzer.analyzePcm(samples, sr, targetLufs = -14f)
        val a2 = FairlightAudioAnalyzer.analyzePcm(samples, sr, targetLufs = -14f)

        assertEquals("Analyzer must be 100% deterministic", a1.beatMarkersMs, a2.beatMarkersMs)
        assertTrue("Should detect multiple beats, got ${a1.beatMarkersMs.size}", a1.beatMarkersMs.size >= 5)
        assertTrue("BPM should be near 120, got ${a1.detectedBpm}", a1.detectedBpm in 110f..130f)
        assertTrue("Should detect trailing silence", a1.silenceRanges.isNotEmpty())
        assertTrue("Waveform peaks should be populated", a1.waveformPeaks.size == 64)
        assertTrue("Peak dB should be <= 0", a1.peakDb <= 0.1f)
        assertTrue("LUFS normalization gain should be finite", a1.recommendedLufsNormGainDb.isFinite())
    }

    @Test
    fun builtInSfxLibrary_synthesizesReadableWavFile() {
        val tempDir = File(System.getProperty("java.io.tmpdir"), "rkeidt_sfx_test_${System.currentTimeMillis()}")
        tempDir.mkdirs()
        try {
            val item = BuiltInSfxLibrary.ITEMS.first()
            val wav = BuiltInSfxLibrary.ensureWavFile(tempDir, item)
            assertTrue(wav.exists())
            assertTrue(wav.length() > 44)
            val decoded = FairlightAudioAnalyzer.readWavPcm(wav)
            assertNotNull("WAV file must decode cleanly", decoded)
            assertTrue("Decoded PCM must contain audio samples", decoded!!.first.isNotEmpty())
            val header = VoiceoverRecorder.buildWavHeader(1000, 44_100, 1)
            assertEquals(44, header.size)
            assertEquals('R'.code.toByte(), header[0])
            assertEquals('W'.code.toByte(), header[8])
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun exportQueueEstimator_calculatesEtaAndRetryTransition() {
        assertEquals(30L, ExportQueueEstimator.estimateRemainingSeconds(0.5f, 30_000L))
        assertEquals("30s left", ExportQueueEstimator.formatEta(30L))
        assertEquals("2m 5s left", ExportQueueEstimator.formatEta(125L))
        assertEquals("Estimating...", ExportQueueEstimator.formatEta(null))

        val failedJob = ExportQueueJob(
            id = "job_1",
            projectName = "Demo",
            status = ExportQueueStatus.FAILED.name,
            progress = 0.42f,
            errorMessage = "Codec interrupted"
        )
        val retried = ExportQueueEstimator.markJobRetry(failedJob)
        assertEquals(ExportQueueStatus.QUEUED.name, retried.status)
        assertEquals(0f, retried.progress, 1e-6f)
        assertEquals("", retried.errorMessage)
    }

    @Test
    fun colorNodeGraph_allNewNodeTypesProcessOnCpuAndSyncToGpuState() {
        val baseCompiled = ColorProcessingEngine.compile(ColorGradeState())
        val basePixel = FloatArray(3)
        ColorProcessingEngine.evaluatePixel(
            rIn = 0.5f,
            gIn = 0.5f,
            bIn = 0.5f,
            u = 0.5f,
            v = 0.5f,
            compiled = baseCompiled,
            outRgb = basePixel
        )
        val nodes = listOf(
            ColorCorrectionNode(
                id = "n_balance",
                label = "Warm Balance",
                nodeType = ColorNodeType.COLOR_BALANCE.name,
                temperature = 0.5f,
                balanceHighlights = 0.4f,
                mixAmount = 1f
            ),
            ColorCorrectionNode(
                id = "n_parallel",
                label = "Parallel Lift",
                nodeType = ColorNodeType.PARALLEL.name,
                exposure = 0.4f,
                mixAmount = 0.8f
            ),
            ColorCorrectionNode(
                id = "n_mask_circle",
                label = "Center Vignette Mask",
                nodeType = ColorNodeType.CIRCLE_MASK.name,
                maskRadius = 0.25f,
                maskFeather = 0.05f,
                maskCenterX = 0.5f,
                maskCenterY = 0.5f,
                exposure = 0.6f
            ),
            ColorCorrectionNode(
                id = "n_glow",
                label = "Halation Glow",
                nodeType = ColorNodeType.GLOW.name,
                glowAmount = 0.5f
            ),
            ColorCorrectionNode(
                id = "n_nr",
                label = "Denoise",
                nodeType = ColorNodeType.NOISE_REDUCTION.name,
                noiseReduction = 0.4f
            )
        )
        val connections = listOf(
            com.example.model.ColorNodeConnection("c1", "n_balance", "n_parallel"),
            com.example.model.ColorNodeConnection("c2", "n_parallel", "n_mask_circle"),
            com.example.model.ColorNodeConnection("c3", "n_mask_circle", "n_glow"),
            com.example.model.ColorNodeConnection("c4", "n_glow", "n_nr")
        )
        val gradedGrade = ColorGradeState(colorNodes = nodes, colorNodeConnections = connections)
        val gradedCompiled = ColorProcessingEngine.compile(gradedGrade)
        val centerPixel = FloatArray(3)
        ColorProcessingEngine.evaluatePixel(
            rIn = 0.5f,
            gIn = 0.5f,
            bIn = 0.5f,
            u = 0.5f,
            v = 0.5f,
            compiled = gradedCompiled,
            outRgb = centerPixel
        )
        val cornerPixel = FloatArray(3)
        ColorProcessingEngine.evaluatePixel(
            rIn = 0.5f,
            gIn = 0.5f,
            bIn = 0.5f,
            u = 0.02f,
            v = 0.02f,
            compiled = gradedCompiled,
            outRgb = cornerPixel
        )
        assertTrue("Warm balance + exposure should brighten red channel at center", centerPixel[0] > basePixel[0])
        assertTrue("Circle mask should apply stronger boost inside center than corner", centerPixel[0] > cornerPixel[0])

        val gpuState = IncrementalColorGpuState()
        gpuState.syncIncremental(gradedGrade)
        assertTrue("GPU glow uniform should be positive", gpuState.nodeAgg.glowAmount > 0f)
        assertTrue("GPU noise reduction uniform should be positive", gpuState.nodeAgg.noiseReduction > 0f)
        assertTrue("GPU mask type should reflect circle mask", gpuState.nodeAgg.maskType > 0)
    }

    @Test
    fun workspaceLayoutAndFloatingExportWindow_roundTripAndPrimaryWorkspaces() {
        assertEquals(
            listOf(WorkspacePage.EDIT, WorkspacePage.FUSION, WorkspacePage.COLOR, WorkspacePage.FAIRLIGHT),
            WorkspacePage.primaryWorkspaces
        )
        assertFalse(WorkspacePage.primaryWorkspaces.contains(WorkspacePage.DELIVER))

        val manager = FloatingWindowManager()
        manager.openWindow(FloatingPanelType.EXPORT_DELIVER, 412f, 800f)
        val win = manager.windows.value[FloatingPanelType.EXPORT_DELIVER]
        assertNotNull(win)
        assertTrue(win!!.isOpen)
        manager.toggleMinimize(FloatingPanelType.EXPORT_DELIVER)
        assertTrue(manager.windows.value[FloatingPanelType.EXPORT_DELIVER]!!.isMinimized)
        val json = manager.toJson()

        val restoredManager = FloatingWindowManager()
        restoredManager.restoreFromJson(json)
        val restoredWin = restoredManager.windows.value[FloatingPanelType.EXPORT_DELIVER]
        assertNotNull(restoredWin)
        assertTrue(restoredWin!!.isOpen)
        assertTrue(restoredWin.isMinimized)

        // All layout presets & serialization round-trip
        WorkspaceLayoutPreset.entries.forEach { preset ->
            val cfg = WorkspaceLayoutPresetEngine.presetConfig(preset)
            assertTrue(cfg.previewWeight in 0.25f..0.70f)
        }
        val custom = SavedWorkspaceLayout(
            presetName = WorkspaceLayoutPreset.CUSTOM.name,
            customName = "Studio Audio Rig",
            uiScale = 1.05f,
            toolbarPosition = ToolbarPosition.TOP.name,
            sidePanelSide = SidePanelSide.RIGHT.name,
            navBarPosition = NavBarPosition.TOP.name,
            showSidebar = true,
            showInspector = false,
            showMediaBrowser = true,
            showTimeline = true,
            showToolbar = false,
            floatingWindowsJson = json
        )
        val serialized = WorkspaceLayoutPresetEngine.serializeLayout(custom)
        val deserialized = WorkspaceLayoutPresetEngine.deserializeLayout(serialized)
        assertEquals(custom, deserialized)
    }
}
