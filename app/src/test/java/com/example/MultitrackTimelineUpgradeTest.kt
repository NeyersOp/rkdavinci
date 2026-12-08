package com.example

import com.example.data.local.ProjectJsonRecovery
import com.example.media.MultitrackTimelineEngine
import com.example.media.VisualLayerRole
import com.example.model.BlendModeOption
import com.example.model.MasterAudioBusState
import com.example.model.ProjectData
import com.example.model.TextStyleData
import com.example.model.TimelineClip
import com.example.model.TimelineMarker
import com.example.model.TimelineTrack
import com.example.model.TrackType
import com.example.model.defaultTracks
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pure-JVM unit tests verifying the Complete Multitrack Timeline Upgrade for RK DaVinci:
 * - Track management (Video, Audio, Overlay, Image, Text, Subtitle, Adjustment; add/delete/rename/duplicate/reorder/height)
 * - Horizontal & vertical cross-track clip movement, locked/incompatible track guards, cross-track snapping, grouping, magnetic packing
 * - Deterministic bottom-to-top Z-order visual compositing (Preview & Export)
 * - Independent synchronized multi-track audio resolution (Mute/Solo/Master Mute) & Export plan with leading silence gaps
 * - Moshi JSON save/reopen persistence preserving track order, heights, blend modes, and clip metadata
 */
class MultitrackTimelineUpgradeTest {

    private fun sampleProject(): ProjectData = ProjectData(
        id = "proj_mt_1",
        name = "Multitrack Test Project",
        tracks = defaultTracks(),
        clips = emptyList(),
        snapEnabled = true,
        magneticTimeline = false
    )

    @Test
    fun trackManagement_addAllSevenTypes_renameDuplicateReorderDeleteAndHeight() {
        var project = sampleProject()
        val initialCount = project.tracks.size

        // Add all 7 supported track types
        for (type in TrackType.entries) {
            val (nextProj, addedTrack) = MultitrackTimelineEngine.addTrack(project, type)
            project = nextProj
            assertEquals(type.name, addedTrack.type)
            assertTrue(addedTrack.id.isNotBlank())
        }
        assertEquals(initialCount + TrackType.entries.size, project.tracks.size)
        assertTrue(project.tracks.any { it.type == TrackType.SUBTITLE.name })
        assertTrue(project.tracks.any { it.type == TrackType.IMAGE.name })

        // Rename track
        val subTrack = project.tracks.first { it.type == TrackType.SUBTITLE.name }
        project = MultitrackTimelineEngine.renameTrack(project, subTrack.id, "EN Subtitles")
        assertEquals("EN Subtitles", project.tracks.first { it.id == subTrack.id }.name)

        // Attach a clip to subTrack and duplicate the track
        val subClip = TimelineClip(
            id = "clip_sub_1",
            trackId = subTrack.id,
            trackType = TrackType.SUBTITLE.name,
            title = "Hello World",
            startMs = 1000L,
            durationMs = 2500L,
            textStyle = TextStyleData(content = "Hello World")
        )
        project = project.copy(clips = listOf(subClip))

        val (dupProj, duplicatedTrack) = MultitrackTimelineEngine.duplicateTrack(project, subTrack.id)
        project = dupProj
        assertTrue(duplicatedTrack != null)
        assertNotEquals(subTrack.id, duplicatedTrack!!.id)
        assertEquals(2, project.clips.size)
        assertTrue(project.clips.any { it.trackId == duplicatedTrack.id && it.id != subClip.id })

        // Reorder track vertically
        val origIndex = project.tracks.sortedBy { it.orderIndex }.indexOfFirst { it.id == duplicatedTrack.id }
        val targetIndex = if (origIndex == 0) 3 else 0
        project = MultitrackTimelineEngine.reorderTrackToIndex(project, duplicatedTrack.id, targetIndex)
        assertEquals(duplicatedTrack.id, project.tracks.sortedBy { it.orderIndex }[targetIndex].id)
        assertNotEquals(targetIndex, origIndex)

        // Track height adjustment & clamping
        project = MultitrackTimelineEngine.setTrackHeight(project, duplicatedTrack.id, 88f)
        assertEquals(88f, project.tracks.first { it.id == duplicatedTrack.id }.heightDp, 0.01f)
        project = MultitrackTimelineEngine.setTrackHeight(project, duplicatedTrack.id, 999f)
        assertEquals(
            MultitrackTimelineEngine.MAX_TRACK_HEIGHT_DP,
            project.tracks.first { it.id == duplicatedTrack.id }.heightDp,
            0.01f
        )
        project = MultitrackTimelineEngine.adjustAllTrackHeights(project, -10f)
        assertTrue(project.tracks.all { it.heightDp in MultitrackTimelineEngine.MIN_TRACK_HEIGHT_DP..MultitrackTimelineEngine.MAX_TRACK_HEIGHT_DP })

        // Delete track removes track & its clips, while never deleting the very last track
        val countBeforeDel = project.tracks.size
        project = MultitrackTimelineEngine.deleteTrack(project, duplicatedTrack.id)
        assertEquals(countBeforeDel - 1, project.tracks.size)
        assertFalse(project.clips.any { it.trackId == duplicatedTrack.id })
    }

    @Test
    fun clipManagement_verticalMoveCompatibility_lockedTrackGuard_andCrossTrackSnap() {
        var project = sampleProject()
        val (p2, video2) = MultitrackTimelineEngine.addTrack(project, TrackType.VIDEO, "V2 B-Roll")
        val (p3, audio2) = MultitrackTimelineEngine.addTrack(p2, TrackType.AUDIO, "A2 SFX")
        val (p4, subTrack) = MultitrackTimelineEngine.addTrack(p3, TrackType.SUBTITLE, "S1 Subtitles")
        project = p4

        val v1 = project.tracks.first { it.type == TrackType.VIDEO.name }
        val o1 = project.tracks.first { it.type == TrackType.OVERLAY.name }
        val t1 = project.tracks.first { it.type == TrackType.TEXT.name }
        val a1 = project.tracks.first { it.type == TrackType.AUDIO.name }

        val clipV1 = TimelineClip(id = "v1_c", trackId = v1.id, trackType = TrackType.VIDEO.name, title = "Main", startMs = 0L, durationMs = 4000L, mediaPath = "/tmp/v1.mp4")
        val clipA1 = TimelineClip(id = "a1_c", trackId = a1.id, trackType = TrackType.AUDIO.name, title = "Music", startMs = 5000L, durationMs = 3000L, mediaPath = "/tmp/a1.wav")
        val clipT1 = TimelineClip(id = "t1_c", trackId = t1.id, trackType = TrackType.TEXT.name, title = "Title", startMs = 1000L, durationMs = 2000L, textStyle = TextStyleData("Title"))
        project = project.copy(
            clips = listOf(clipV1, clipA1, clipT1),
            markers = listOf(TimelineMarker(timeMs = 7500L, label = "Beat Drop"))
        )

        // Compatible vertical moves: VIDEO -> VIDEO2, VIDEO -> OVERLAY, TEXT -> SUBTITLE, AUDIO -> AUDIO2
        assertTrue(MultitrackTimelineEngine.canTrackAcceptClip(video2.type, clipV1))
        assertTrue(MultitrackTimelineEngine.canTrackAcceptClip(o1.type, clipV1))
        assertTrue(MultitrackTimelineEngine.canTrackAcceptClip(subTrack.type, clipT1))
        assertTrue(MultitrackTimelineEngine.canTrackAcceptClip(audio2.type, clipA1))

        // Incompatible moves blocked: AUDIO -> VIDEO, VIDEO -> AUDIO, TEXT -> AUDIO
        assertFalse(MultitrackTimelineEngine.canTrackAcceptClip(v1.type, clipA1))
        assertFalse(MultitrackTimelineEngine.canTrackAcceptClip(a1.type, clipV1))
        assertFalse(MultitrackTimelineEngine.canTrackAcceptClip(a1.type, clipT1))

        // Cross-track snapping: drag clipV1 near clipA1.startMs (5000L) within threshold (180ms) -> snaps to 5000L!
        project = MultitrackTimelineEngine.moveClip(
            project = project,
            clipId = clipV1.id,
            desiredStartMs = 4920L,
            targetTrackId = video2.id,
            playheadMs = 12_000L,
            applySnap = true
        )
        val movedV = project.clips.first { it.id == clipV1.id }
        assertEquals(video2.id, movedV.trackId)
        assertEquals(5000L, movedV.startMs)

        // Snap clip end to marker at 7500L (duration=2000L, desiredStart=5440 -> end=7440 within 180ms of 7500 -> snaps to 5500L!)
        project = MultitrackTimelineEngine.moveClip(
            project = project,
            clipId = clipT1.id,
            desiredStartMs = 5440L,
            targetTrackId = subTrack.id,
            playheadMs = 0L,
            applySnap = true
        )
        val movedT = project.clips.first { it.id == clipT1.id }
        assertEquals(subTrack.id, movedT.trackId)
        assertEquals(TrackType.SUBTITLE.name, movedT.trackType)
        assertEquals(5500L, movedT.startMs)

        // Locked target track prevents moving clip onto it
        val lockedProject = project.copy(
            tracks = project.tracks.map { if (it.id == audio2.id) it.copy(locked = true) else it }
        )
        val afterLockedMove = MultitrackTimelineEngine.moveClip(
            project = lockedProject,
            clipId = clipA1.id,
            desiredStartMs = 2000L,
            targetTrackId = audio2.id,
            playheadMs = 0L,
            applySnap = false
        )
        assertEquals(a1.id, afterLockedMove.clips.first { it.id == clipA1.id }.trackId)
    }

    @Test
    fun groupedClipsMoveTogether_ungroupDetaches_andMagneticTimelinePacksTrack() {
        val base = sampleProject()
        val v1 = base.tracks.first { it.type == TrackType.VIDEO.name }
        val a1 = base.tracks.first { it.type == TrackType.AUDIO.name }

        val c1 = TimelineClip(id = "c1", trackId = v1.id, trackType = TrackType.VIDEO.name, title = "A", startMs = 1000L, durationMs = 2000L, groupId = "G1")
        val c2 = TimelineClip(id = "c2", trackId = a1.id, trackType = TrackType.AUDIO.name, title = "B", startMs = 1500L, durationMs = 2000L, groupId = "G1")
        val c3 = TimelineClip(id = "c3", trackId = v1.id, trackType = TrackType.VIDEO.name, title = "C", startMs = 6000L, durationMs = 1500L)
        var project = base.copy(clips = listOf(c1, c2, c3))

        // Move c1 by +1000ms -> grouped companion c2 moves by +1000ms automatically
        project = MultitrackTimelineEngine.moveClip(project, "c1", 2000L, null, 0L, applySnap = false)
        assertEquals(2000L, project.clips.first { it.id == "c1" }.startMs)
        assertEquals(2500L, project.clips.first { it.id == "c2" }.startMs)

        // Ungroup c1 -> moving c1 no longer moves c2
        project = MultitrackTimelineEngine.ungroupClip(project, "c1")
        assertNull(project.clips.first { it.id == "c1" }.groupId)
        project = MultitrackTimelineEngine.moveClip(project, "c1", 3000L, null, 0L, applySnap = false)
        assertEquals(3000L, project.clips.first { it.id == "c1" }.startMs)
        assertEquals(2500L, project.clips.first { it.id == "c2" }.startMs)

        // Magnetic timeline packing closes gaps on track v1 cleanly
        val packedClips = MultitrackTimelineEngine.applyMagneticPackForTrack(project.clips, v1.id)
        val vClips = packedClips.filter { it.trackId == v1.id }.sortedBy { it.startMs }
        assertEquals(3000L, vClips[0].startMs)
        assertEquals(vClips[0].endMs, vClips[1].startMs)
    }

    @Test
    fun visualCompositingOrder_respectsTrackOrder_visibility_andReorderingFlipsZOrder() {
        val v1 = TimelineTrack(id = "v1", name = "V1 Main", type = TrackType.VIDEO.name, orderIndex = 2)
        val v2 = TimelineTrack(id = "v2", name = "V2 PiP", type = TrackType.VIDEO.name, orderIndex = 1)
        val img = TimelineTrack(id = "img1", name = "I1 Logo", type = TrackType.IMAGE.name, orderIndex = 0)
        val txt = TimelineTrack(id = "t1", name = "T1 Title", type = TrackType.TEXT.name, orderIndex = 3)
        val sub = TimelineTrack(id = "s1", name = "S1 Subtitle", type = TrackType.SUBTITLE.name, orderIndex = 4)
        val adj = TimelineTrack(id = "fx1", name = "FX Adj", type = TrackType.EFFECT.name, orderIndex = 5)

        val clipV1 = TimelineClip(id = "c_v1", trackId = v1.id, trackType = TrackType.VIDEO.name, title = "Base", startMs = 0L, durationMs = 5000L, mediaPath = "/v1.mp4")
        val clipV2 = TimelineClip(id = "c_v2", trackId = v2.id, trackType = TrackType.VIDEO.name, title = "PiP", startMs = 0L, durationMs = 5000L, mediaPath = "/v2.mp4", blendMode = BlendModeOption.SCREEN.name)
        val clipImg = TimelineClip(id = "c_img", trackId = img.id, trackType = TrackType.IMAGE.name, title = "Logo", startMs = 0L, durationMs = 5000L, mediaPath = "/logo.png", isImage = true)
        val clipTxt = TimelineClip(id = "c_txt", trackId = txt.id, trackType = TrackType.TEXT.name, title = "Title", startMs = 0L, durationMs = 5000L, textStyle = TextStyleData("Title"))
        val clipSub = TimelineClip(id = "c_sub", trackId = sub.id, trackType = TrackType.SUBTITLE.name, title = "Sub", startMs = 0L, durationMs = 5000L, textStyle = TextStyleData("Caption"))
        val clipAdj = TimelineClip(id = "c_adj", trackId = adj.id, trackType = TrackType.EFFECT.name, title = "Adj", startMs = 0L, durationMs = 5000L)

        val project = ProjectData(
            tracks = listOf(img, v2, v1, txt, sub, adj),
            clips = listOf(clipV1, clipV2, clipImg, clipTxt, clipSub, clipAdj)
        )

        val layers = MultitrackTimelineEngine.resolveVisualLayersAt(project, 2500L)
        assertEquals(6, layers.size)
        // Bottom-most layer is BASE_VIDEO (v1, highest orderIndex among video tracks)
        assertEquals(VisualLayerRole.BASE_VIDEO, layers[0].role)
        assertEquals("c_v1", layers[0].clip.id)
        // V2 PiP is above V1; I1 Logo (orderIndex=0) is above V2 PiP (orderIndex=1)
        val idxV2 = layers.indexOfFirst { it.clip.id == "c_v2" }
        val idxImg = layers.indexOfFirst { it.clip.id == "c_img" }
        assertTrue("Logo on higher track must composite above V2 PiP", idxImg > idxV2)
        // Text & Subtitle sit above video/image layers
        val idxTxt = layers.indexOfFirst { it.clip.id == "c_txt" }
        val idxSub = layers.indexOfFirst { it.clip.id == "c_sub" }
        assertTrue(idxTxt > idxImg && idxSub > idxImg)
        // Adjustment layer is present and visible
        assertTrue(layers.any { it.role == VisualLayerRole.ADJUSTMENT_LAYER && it.clip.id == "c_adj" })

        // Hiding image track removes it from resolved layers
        val hiddenProj = project.copy(tracks = project.tracks.map { if (it.id == img.id) it.copy(visible = false) else it })
        assertFalse(MultitrackTimelineEngine.resolveVisualLayersAt(hiddenProj, 2500L).any { it.clip.id == "c_img" })

        // Swapping V1 and V2 flips which video clip is BASE_VIDEO vs SECONDARY_VIDEO!
        val swapped = MultitrackTimelineEngine.reorderTrackToIndex(project, v1.id, 1)
        val swappedLayers = MultitrackTimelineEngine.resolveVisualLayersAt(swapped, 2500L)
        assertEquals("c_v2", swappedLayers.first { it.role == VisualLayerRole.BASE_VIDEO }.clip.id)
    }

    @Test
    fun multiTrackAudioResolution_andExportPlan_preserveIndependentTracksAndSyncGaps() {
        val v1 = TimelineTrack(id = "v1", name = "V1", type = TrackType.VIDEO.name, orderIndex = 0)
        val ov1 = TimelineTrack(id = "o1", name = "O1", type = TrackType.OVERLAY.name, orderIndex = 1)
        val a1 = TimelineTrack(id = "a1", name = "A1 Dialogue", type = TrackType.AUDIO.name, orderIndex = 2)
        val a2 = TimelineTrack(id = "a2", name = "A2 Music", type = TrackType.AUDIO.name, orderIndex = 3)
        val a3 = TimelineTrack(id = "a3", name = "A3 Muted", type = TrackType.AUDIO.name, orderIndex = 4, muted = true)

        val clipV = TimelineClip(id = "cv", trackId = v1.id, trackType = TrackType.VIDEO.name, title = "V", startMs = 0L, durationMs = 10_000L, mediaPath = "/v.mp4")
        val clipO = TimelineClip(id = "co", trackId = ov1.id, trackType = TrackType.OVERLAY.name, title = "Overlay", startMs = 2000L, durationMs = 3000L, mediaPath = "/logo.png", isImage = true)
        val clipA1 = TimelineClip(id = "ca1", trackId = a1.id, trackType = TrackType.AUDIO.name, title = "VO", startMs = 1500L, durationMs = 4000L, mediaPath = "/vo.wav")
        val clipA2a = TimelineClip(id = "ca2a", trackId = a2.id, trackType = TrackType.AUDIO.name, title = "BGM 1", startMs = 0L, durationMs = 3000L, mediaPath = "/bgm1.wav")
        val clipA2b = TimelineClip(id = "ca2b", trackId = a2.id, trackType = TrackType.AUDIO.name, title = "BGM 2", startMs = 5000L, durationMs = 4000L, mediaPath = "/bgm2.wav")
        val clipA3 = TimelineClip(id = "ca3", trackId = a3.id, trackType = TrackType.AUDIO.name, title = "Muted", startMs = 0L, durationMs = 5000L, mediaPath = "/m.wav")

        val project = ProjectData(
            tracks = listOf(v1, ov1, a1, a2, a3),
            clips = listOf(clipV, clipO, clipA1, clipA2a, clipA2b, clipA3)
        )

        // At 2000ms: both A1 Dialogue and A2 Music are audible; A3 Muted is excluded
        val audible = MultitrackTimelineEngine.resolveAudibleAudioClipsAt(project, 2000L)
        assertEquals(listOf("ca1", "ca2a"), audible.map { it.first.id })

        // Solo A1 -> only A1 is audible
        val soloProject = project.copy(tracks = project.tracks.map { if (it.id == a1.id) it.copy(solo = true) else it })
        assertEquals(listOf("ca1"), MultitrackTimelineEngine.resolveAudibleAudioClipsAt(soloProject, 2000L).map { it.first.id })

        // Master mute silences all audio tracks
        val masterMuted = project.copy(masterAudioBus = MasterAudioBusState(masterMuted = true))
        assertTrue(MultitrackTimelineEngine.resolveAudibleAudioClipsAt(masterMuted, 2000L).isEmpty())

        // Export plan separates base video, concurrent overlay, and 2 independent synchronized audio tracks with exact leading gaps!
        val plan = MultitrackTimelineEngine.buildExportPlan(project) { it.isNotBlank() }
        assertEquals(listOf("cv"), plan.baseVideoClips.map { it.id })
        assertEquals(listOf("co"), plan.overlayClips.map { it.clip.id })
        assertEquals(2, plan.audioTracks.size)

        val a1Plan = plan.audioTracks.first { it.track.id == a1.id }
        assertEquals(1, a1Plan.items.size)
        assertEquals(1500L, a1Plan.items[0].leadingGapMs)

        val a2Plan = plan.audioTracks.first { it.track.id == a2.id }
        assertEquals(2, a2Plan.items.size)
        assertEquals(0L, a2Plan.items[0].leadingGapMs)
        assertEquals(2000L, a2Plan.items[1].leadingGapMs) // 5000ms - 3000ms end of first clip
    }

    @Test
    fun projectPersistenceRoundTrip_preservesTrackOrderHeightsSubtitleAndBlendModes() {
        val moshi = Moshi.Builder().addLast(KotlinJsonAdapterFactory()).build()
        val adapter = moshi.adapter(ProjectData::class.java)

        var project = sampleProject()
        val (p2, subTrack) = MultitrackTimelineEngine.addTrack(project, TrackType.SUBTITLE, "Subtitles FR")
        project = MultitrackTimelineEngine.setTrackHeight(p2, subTrack.id, 78f)
        project = MultitrackTimelineEngine.reorderTrackToIndex(project, subTrack.id, 0)
        val clip = TimelineClip(
            id = "clip_blend",
            trackId = subTrack.id,
            trackType = TrackType.SUBTITLE.name,
            title = "Bonjour",
            startMs = 1200L,
            durationMs = 3400L,
            blendMode = BlendModeOption.OVERLAY.name,
            textStyle = TextStyleData(content = "Bonjour")
        )
        project = project.copy(clips = listOf(clip), magneticTimeline = true)

        val json = adapter.toJson(project)
        val restored = adapter.fromJson(json)!!

        assertEquals(project.tracks.size, restored.tracks.size)
        assertEquals(subTrack.id, restored.tracks.sortedBy { it.orderIndex }.first().id)
        assertEquals("Subtitles FR", restored.tracks.first { it.id == subTrack.id }.name)
        assertEquals(78f, restored.tracks.first { it.id == subTrack.id }.heightDp, 0.01f)
        assertEquals(TrackType.SUBTITLE.name, restored.tracks.first { it.id == subTrack.id }.type)
        assertEquals(BlendModeOption.OVERLAY.name, restored.clips.first { it.id == "clip_blend" }.blendMode)
        assertTrue(restored.magneticTimeline)
    }
}
