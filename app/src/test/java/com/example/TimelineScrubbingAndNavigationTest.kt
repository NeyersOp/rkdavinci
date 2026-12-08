package com.example

import com.example.model.TimelineClip
import com.example.model.TrackType
import com.example.ui.editor.TimelineInteractionMode
import com.example.ui.editor.TimelineMath
import com.example.ui.editor.TimelineViewportState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TimelineScrubbingAndNavigationTest {

    @Test
    fun pxToTimeMs_and_timeToPx_roundTripForwardAndBackwardSmoothly() {
        val pxPerMs = 0.12f // 120 px/sec
        val maxMs = 30_000L

        val forwardPx = TimelineMath.timeToPx(4_500L, pxPerMs)
        assertEquals(540f, forwardPx, 0.01f)
        assertEquals(4_500L, TimelineMath.pxToTimeMs(forwardPx, pxPerMs, maxMs))

        // Dragging backward past 0 clamps cleanly to 0ms
        assertEquals(0L, TimelineMath.pxToTimeMs(-120f, pxPerMs, maxMs))
        // Dragging forward past timeline end clamps cleanly to maxMs
        assertEquals(maxMs, TimelineMath.pxToTimeMs(999_999f, pxPerMs, maxMs))
    }

    @Test
    fun frameByFrameStepping_movesExactlyOneFrameAt30And60Fps() {
        // 30fps -> 33ms per frame
        val step1 = TimelineMath.stepByFrames(1_000L, deltaFrames = 1, frameRate = 30, maxDurationMs = 10_000L)
        assertEquals(1_033L, step1)
        val back1 = TimelineMath.stepByFrames(step1, deltaFrames = -1, frameRate = 30, maxDurationMs = 10_000L)
        assertEquals(1_000L, back1)

        // 60fps -> 17ms per frame
        val step60 = TimelineMath.stepByFrames(500L, deltaFrames = 1, frameRate = 60, maxDurationMs = 10_000L)
        assertEquals(517L, step60)

        // Clamps cleanly at start & end
        assertEquals(0L, TimelineMath.stepByFrames(10L, deltaFrames = -1, frameRate = 30, maxDurationMs = 10_000L))
        assertEquals(10_000L, TimelineMath.stepByFrames(9_990L, deltaFrames = 1, frameRate = 30, maxDurationMs = 10_000L))
    }

    @Test
    fun fitToScreenZoom_fitsLongAndShortProjectsWithinValidBounds() {
        // 60s project on a 320dp viewport should zoom out below 1x to fit completely
        val fitLong = TimelineMath.computeFitToScreenZoom(projectDurationMs = 60_000L, viewportWidthDp = 320f)
        assertTrue("Long project fit zoom ($fitLong) should be < 0.5x", fitLong < 0.5f)
        assertTrue("Fit zoom must stay >= MIN_ZOOM", fitLong >= TimelineMath.MIN_ZOOM)

        // Short 4s project on a wide tablet 900dp viewport zooms in safely up to MAX_ZOOM
        val fitShort = TimelineMath.computeFitToScreenZoom(projectDurationMs = 4_000L, viewportWidthDp = 900f)
        assertTrue("Short project fit zoom ($fitShort) should be > 1.5x", fitShort > 1.5f)
        assertTrue("Fit zoom must stay <= MAX_ZOOM", fitShort <= TimelineMath.MAX_ZOOM)
    }

    @Test
    fun centerPlayhead_and_pinchZoomAnchor_preserveExpectedViewportCoordinates() {
        val viewportWidth = 600f
        val maxScroll = 3000f
        val pxPerMs = 0.2f // 200 px/sec -> 10s is at 2000px

        val centeredScroll = TimelineMath.computeCenterPlayheadScrollPx(
            playheadMs = 10_000L,
            pxPerMs = pxPerMs,
            viewportWidthPx = viewportWidth,
            maxScrollPx = maxScroll
        )
        assertEquals(1700f, centeredScroll, 0.5f)

        // Pinching in 2x around viewport centroid x=250 keeps the exact timestamp anchored under centroid
        val oldScroll = 400f
        val centroidX = 250f
        val oldPxPerMs = 0.1f // anchor time = (400+250)/0.1 = 6500ms
        val newPxPerMs = 0.2f // new anchor px = 6500 * 0.2 = 1300px -> new scroll = 1300 - 250 = 1050px
        val anchoredScroll = TimelineMath.computePinchZoomScrollPx(
            oldScrollPx = oldScroll,
            centroidViewportX = centroidX,
            oldPxPerMs = oldPxPerMs,
            newPxPerMs = newPxPerMs,
            maxScrollPx = 5000f
        )
        assertEquals(1050f, anchoredScroll, 0.5f)
    }

    @Test
    fun autoScrollEdgeDelta_scrollsLeftNearLeftEdgeAndRightNearRightEdge() {
        val leftDelta = TimelineMath.computeAutoScrollEdgeDeltaPx(pointerViewportX = 10f, viewportWidthPx = 400f)
        val midDelta = TimelineMath.computeAutoScrollEdgeDeltaPx(pointerViewportX = 200f, viewportWidthPx = 400f)
        val rightDelta = TimelineMath.computeAutoScrollEdgeDeltaPx(pointerViewportX = 390f, viewportWidthPx = 400f)

        assertTrue("Near left edge should produce negative scroll delta", leftDelta < 0f)
        assertEquals(0f, midDelta, 0.001f)
        assertTrue("Near right edge should produce positive scroll delta", rightDelta > 0f)
    }

    @Test
    fun applyTrimDelta_trimsLeftAndRightHandlesSafelyWithoutInvertingClip() {
        val clip = TimelineClip(
            id = "c1",
            trackId = "v1",
            trackType = TrackType.VIDEO.name,
            title = "Clip A",
            startMs = 2_000L,
            durationMs = 5_000L,
            sourceDurationMs = 8_000L,
            sourceTrimStartMs = 1_000L
        )

        // Left trim inward +1000ms -> start moves to 3000, duration shrinks to 4000, sourceTrimStart moves to 2000
        val leftIn = TimelineMath.applyTrimDelta(clip, isLeftHandle = true, deltaMs = 1_000L)
        assertEquals(3_000L, leftIn.startMs)
        assertEquals(4_000L, leftIn.durationMs)
        assertEquals(2_000L, leftIn.sourceTrimStartMs)

        // Left trim past end clamps to MIN_CLIP_DURATION_MS
        val leftOver = TimelineMath.applyTrimDelta(clip, isLeftHandle = true, deltaMs = 20_000L)
        assertEquals(TimelineMath.MIN_CLIP_DURATION_MS, leftOver.durationMs)

        // Right trim outward +1500ms -> extends up to source limit (8000 - 1000 = 7000ms)
        val rightOut = TimelineMath.applyTrimDelta(clip, isLeftHandle = false, deltaMs = 1_500L)
        assertEquals(6_500L, rightOut.durationMs)
        val rightClamp = TimelineMath.applyTrimDelta(clip, isLeftHandle = false, deltaMs = 10_000L)
        assertEquals(7_000L, rightClamp.durationMs)
    }

    @Test
    fun viewportState_scrollJumpCenterAndModeSeparationWorkCleanly() {
        val vp = TimelineViewportState().apply {
            viewportWidthPx = 400f
        }
        vp.scrollBy(250f, contentWidthPx = 2000f)
        assertEquals(250f, vp.scrollOffsetPx, 0.1f)

        vp.scrollToEnd(contentWidthPx = 2000f)
        assertEquals(1600f, vp.scrollOffsetPx, 0.1f)

        vp.scrollToStart()
        assertEquals(0f, vp.scrollOffsetPx, 0.1f)

        vp.interactionMode = TimelineInteractionMode.SCRUBBING_PLAYHEAD
        assertEquals(TimelineInteractionMode.SCRUBBING_PLAYHEAD, vp.interactionMode)
    }
}
