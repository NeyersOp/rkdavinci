package com.example

import com.example.data.network.QueuedOnlineAction
import com.example.data.preferences.EditorSettings
import com.example.media.ColorAndScopeEngine
import com.example.media.EffectsRegistry
import com.example.media.TransitionsRegistry
import com.example.model.AudioSettingsData
import com.example.model.EasingType
import com.example.model.FusionConnection
import com.example.model.FusionGraphState
import com.example.model.FusionNode
import com.example.model.FusionNodeType
import com.example.model.Keyframe
import com.example.model.ProjectData
import com.example.model.TimelineClip
import com.example.model.TimelineMarker
import com.example.model.TrackType
import com.example.ui.editor.FloatingPanelType
import com.example.ui.editor.FloatingWindowManager
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RKeidtProductionTests {

    @Test
    fun `floating window manager supports open move snap resize minimize maximize z-order tile and json restore`() {
        val manager = FloatingWindowManager()
        assertEquals(16, FloatingPanelType.entries.size)

        // Open two floating panels
        manager.openWindow(FloatingPanelType.VIDEO_PREVIEW, containerWidthDp = 800f, containerHeightDp = 450f)
        manager.openWindow(FloatingPanelType.INSPECTOR, containerWidthDp = 800f, containerHeightDp = 450f)
        assertTrue(manager.isOpen(FloatingPanelType.VIDEO_PREVIEW))
        assertTrue(manager.isOpen(FloatingPanelType.INSPECTOR))

        // Bring to front & send backward z-order
        manager.bringToFront(FloatingPanelType.VIDEO_PREVIEW)
        val previewZ = manager.windows.value[FloatingPanelType.VIDEO_PREVIEW]!!.zIndex
        val inspectorZ = manager.windows.value[FloatingPanelType.INSPECTOR]!!.zIndex
        assertTrue(previewZ > inspectorZ)

        manager.sendBackward(FloatingPanelType.VIDEO_PREVIEW)
        val previewZAfter = manager.windows.value[FloatingPanelType.VIDEO_PREVIEW]!!.zIndex
        assertTrue(previewZAfter < inspectorZ)

        // Edge snap near left/top boundary (within 14dp)
        manager.moveWindow(FloatingPanelType.VIDEO_PREVIEW, dxDp = -500f, dyDp = -500f, containerWidthDp = 800f, containerHeightDp = 450f)
        val snapped = manager.windows.value[FloatingPanelType.VIDEO_PREVIEW]!!
        assertEquals(4f, snapped.xDp, 0.5f)
        assertEquals(4f, snapped.yDp, 0.5f)

        // Resize within min/max constraints
        manager.resizeWindow(FloatingPanelType.VIDEO_PREVIEW, dWidthDp = 60f, dHeightDp = 40f, containerWidthDp = 800f, containerHeightDp = 450f)
        val resized = manager.windows.value[FloatingPanelType.VIDEO_PREVIEW]!!
        assertTrue(resized.widthDp >= FloatingPanelType.VIDEO_PREVIEW.minWidthDp)
        assertTrue(resized.heightDp >= FloatingPanelType.VIDEO_PREVIEW.minHeightDp)

        // Maximize & restore remembers previous geometry
        val prevW = resized.widthDp
        manager.toggleMaximize(FloatingPanelType.VIDEO_PREVIEW, containerWidthDp = 800f, containerHeightDp = 450f)
        assertTrue(manager.windows.value[FloatingPanelType.VIDEO_PREVIEW]!!.isMaximized)
        manager.toggleMaximize(FloatingPanelType.VIDEO_PREVIEW, containerWidthDp = 800f, containerHeightDp = 450f)
        assertFalse(manager.windows.value[FloatingPanelType.VIDEO_PREVIEW]!!.isMaximized)
        assertEquals(prevW, manager.windows.value[FloatingPanelType.VIDEO_PREVIEW]!!.widthDp, 0.5f)

        // Minimize toggle
        manager.toggleMinimize(FloatingPanelType.INSPECTOR)
        assertTrue(manager.windows.value[FloatingPanelType.INSPECTOR]!!.isMinimized)

        // Tile open windows
        manager.tileOpenWindows(containerWidthDp = 800f, containerHeightDp = 450f)
        assertFalse(manager.windows.value[FloatingPanelType.INSPECTOR]!!.isMinimized)

        // JSON persistence round-trip
        val json = manager.toJson()
        val restored = FloatingWindowManager()
        restored.restoreFromJson(json)
        assertTrue(restored.isOpen(FloatingPanelType.VIDEO_PREVIEW))
        assertTrue(restored.isOpen(FloatingPanelType.INSPECTOR))

        // Dock all
        restored.dockAll()
        assertFalse(restored.isOpen(FloatingPanelType.VIDEO_PREVIEW))
        assertFalse(restored.isOpen(FloatingPanelType.INSPECTOR))
    }

    @Test
    fun `effects and transitions registries load scalable catalogs`() {
        val effects = EffectsRegistry.effects.value
        val transitions = TransitionsRegistry.transitions.value
        assertTrue("Expected 55+ effects, got ${effects.size}", effects.size >= 55)
        assertTrue("Expected 34+ transitions, got ${transitions.size}", transitions.size >= 34)
        assertNotNull(EffectsRegistry.findById(effects.first().id))
        assertNotNull(TransitionsRegistry.findById(transitions.first().id))
    }

    @Test
    fun `color engine interpolates keyframes evaluates cubic bezier and validates fusion dag`() {
        val bezierMid = ColorAndScopeEngine.evaluateCubicBezier(0.5f, 0.42f, 0f, 0.58f, 1f)
        assertEquals(0.5f, bezierMid, 0.05f)

        val clip = TimelineClip(
            trackId = "v1",
            trackType = TrackType.VIDEO.name,
            title = "Test Clip",
            startMs = 0L,
            durationMs = 2000L,
            sourceDurationMs = 2000L,
            keyframes = listOf(
                Keyframe(timeMs = 0L, scale = 1f, opacity = 0f, easing = EasingType.LINEAR.name),
                Keyframe(timeMs = 2000L, scale = 2f, opacity = 1f, easing = EasingType.EASE_IN_OUT.name)
            )
        )
        val mid = ColorAndScopeEngine.interpolateKeyframes(clip, 1000L)
        assertEquals(1.5f, mid.scale, 0.05f)
        assertEquals(0.5f, mid.opacity, 0.05f)

        val nIn = FusionNode(id = "in", type = FusionNodeType.MEDIA_IN.name, label = "Media In")
        val nGlow = FusionNode(id = "glow", type = FusionNodeType.GLOW.name, label = "Glow", param1 = 0.8f, groupName = "Lighting", comment = "Main bloom")
        val nOut = FusionNode(id = "out", type = FusionNodeType.MEDIA_OUT.name, label = "Media Out")
        val graph = FusionGraphState(
            nodes = listOf(nIn, nGlow, nOut),
            connections = listOf(
                FusionConnection(fromNodeId = "in", toNodeId = "glow"),
                FusionConnection(fromNodeId = "glow", toNodeId = "out")
            )
        )
        assertTrue(ColorAndScopeEngine.validateFusionGraph(graph).isEmpty())
        val eval = ColorAndScopeEngine.evaluateFusionGraph(graph, 500L)
        assertEquals(0.8f, eval.glowIntensity, 0.01f)
        assertEquals(3, eval.activeNodeCount)

        // Cycle detection catches invalid feedback loops
        val cyclic = graph.copy(
            connections = graph.connections + FusionConnection(fromNodeId = "out", toNodeId = "in")
        )
        assertTrue(ColorAndScopeEngine.validateFusionGraph(cyclic).isNotEmpty())
    }

    @Test
    fun `project data with markers audio mixer and fusion groups serializes cleanly`() {
        val moshi = Moshi.Builder().addLast(KotlinJsonAdapterFactory()).build()
        val adapter = moshi.adapter(ProjectData::class.java)
        val project = ProjectData(
            name = "Client Delivery Master",
            markers = listOf(TimelineMarker(timeMs = 1500L, label = "Beat Drop")),
            rangeInMs = 500L,
            rangeOutMs = 4500L,
            clips = listOf(
                TimelineClip(
                    trackId = "v1",
                    trackType = TrackType.VIDEO.name,
                    title = "Hero Shot",
                    groupId = "grp_1",
                    audioLinked = true,
                    stabilizationStrength = 0.45f,
                    audio = AudioSettingsData(
                        volume = 1.1f,
                        gainDb = 3.0f,
                        compressorThresholdDb = -16f,
                        compressorRatio = 3.5f,
                        limiterCeilingDb = -1.0f,
                        stereoPan = -0.2f,
                        audioSyncOffsetMs = 40L
                    )
                )
            )
        )
        val json = adapter.toJson(project)
        val decoded = adapter.fromJson(json)
        assertNotNull(decoded)
        assertEquals("Client Delivery Master", decoded!!.name)
        assertEquals(1, decoded.markers.size)
        assertEquals(500L, decoded.rangeInMs)
        assertEquals(4500L, decoded.rangeOutMs)
        assertEquals("grp_1", decoded.clips.first().groupId)
        assertEquals(3.0f, decoded.clips.first().audio.gainDb, 0.01f)
        assertEquals(40L, decoded.clips.first().audio.audioSyncOffsetMs)
    }

    @Test
    fun `editor settings defaults and queued online action metadata are valid`() {
        val defaults = EditorSettings()
        assertEquals(1.0f, defaults.uiScale, 0.001f)
        assertEquals("Standard", defaults.uiDensity)
        assertTrue(defaults.showTopUndoRedo)
        assertTrue(defaults.showFloatingWindowBar)

        val action = QueuedOnlineAction(
            id = "sync_p1",
            type = "CLOUD_SYNC",
            label = "Sync Project",
            projectId = "p1"
        )
        assertEquals("CLOUD_SYNC", action.type)
        assertEquals("p1", action.projectId)
        assertFalse(defaults.guestSessionActive)
        assertEquals("", defaults.guestId)
        assertEquals("", defaults.linkedFromGuestId)
    }

    @Test
    fun `guest session policy generates unique guest ids and enforces cloud ai quota and cooldown`() {
        val id1 = com.example.data.preferences.GuestSessionPolicy.generateGuestId()
        val id2 = com.example.data.preferences.GuestSessionPolicy.generateGuestId()
        assertTrue(id1.startsWith("guest_"))
        assertTrue(id2.startsWith("guest_"))
        assertTrue(id1 != id2)

        assertTrue(com.example.data.preferences.GuestSessionPolicy.isGuestUserId(id1))
        assertTrue(com.example.data.preferences.GuestSessionPolicy.isGuestUserId("offline_local"))
        assertFalse(com.example.data.preferences.GuestSessionPolicy.isGuestUserId("firebase_uid_abc123"))

        val displayCode = com.example.data.preferences.GuestSessionPolicy.shortDisplayCode(id1)
        assertTrue(displayCode.startsWith("GUEST-"))

        // First cloud AI call succeeds and decrements remaining quota
        val d1 = com.example.data.preferences.GuestSessionPolicy.evaluateCloudAiQuota(
            currentCount = 0,
            savedDay = "2026-12-07",
            todayDay = "2026-12-07",
            lastCallMs = 0L,
            nowMs = 100_000L
        )
        assertTrue(d1.allowed)
        assertEquals(1, d1.nextDailyCount)
        assertEquals(4, d1.remainingToday)

        // Rapid burst within cooldown window is blocked
        val burst = com.example.data.preferences.GuestSessionPolicy.evaluateCloudAiQuota(
            currentCount = 1,
            savedDay = "2026-12-07",
            todayDay = "2026-12-07",
            lastCallMs = 100_000L,
            nowMs = 101_000L
        )
        assertFalse(burst.allowed)
        assertNotNull(burst.blockReason)

        // Exceeding daily limit is blocked
        val maxed = com.example.data.preferences.GuestSessionPolicy.evaluateCloudAiQuota(
            currentCount = 5,
            savedDay = "2026-12-07",
            todayDay = "2026-12-07",
            lastCallMs = 100_000L,
            nowMs = 200_000L
        )
        assertFalse(maxed.allowed)
        assertEquals(0, maxed.remainingToday)

        // Next UTC day resets daily quota cleanly
        val nextDay = com.example.data.preferences.GuestSessionPolicy.evaluateCloudAiQuota(
            currentCount = 5,
            savedDay = "2026-12-07",
            todayDay = "2026-12-08",
            lastCallMs = 100_000L,
            nowMs = 200_000L
        )
        assertTrue(nextDay.allowed)
        assertEquals(1, nextDay.nextDailyCount)
        assertEquals(4, nextDay.remainingToday)
    }
}
