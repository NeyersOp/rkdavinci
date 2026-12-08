package com.example.ui.editor

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.ProjectData
import com.example.model.TimelineClip
import com.example.model.formatDurationShort
import com.example.model.formatTimecode
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.RkBackground
import com.example.ui.theme.RkBorder
import com.example.ui.theme.RkNeonRed
import com.example.ui.theme.RkPanelElevated
import com.example.ui.theme.RkTextPrimary
import com.example.ui.theme.RkTextSecondary
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.math.roundToLong

/**
 * Explicit gesture ownership state machine so playhead scrubbing, timeline scrolling,
 * pinch-to-zoom, clip dragging, clip trimming, and track header clicks never conflict.
 */
enum class TimelineInteractionMode {
    IDLE,
    SCRUBBING_PLAYHEAD,
    SCROLLING_TIMELINE,
    PINCH_ZOOM_PAN,
    DRAGGING_CLIP,
    TRIMMING_CLIP_LEFT,
    TRIMMING_CLIP_RIGHT,
    TRACK_HEADER
}

/**
 * Pure-JVM testable timeline coordinate, scrubbing, zoom, fit, center, and trim math.
 */
object TimelineMath {
    const val MIN_ZOOM = 0.15f
    const val MAX_ZOOM = 8.0f
    const val BASE_DP_PER_SEC = 56f
    const val MIN_CLIP_DURATION_MS = 200L

    fun clampZoom(zoom: Float): Float = zoom.coerceIn(MIN_ZOOM, MAX_ZOOM)

    fun frameDurationMs(frameRate: Int): Long {
        val fps = frameRate.coerceIn(15, 120)
        return (1000.0 / fps.toDouble()).roundToLong().coerceAtLeast(8L)
    }

    fun stepByFrames(
        currentMs: Long,
        deltaFrames: Int,
        frameRate: Int,
        maxDurationMs: Long
    ): Long {
        val safeMax = maxDurationMs.coerceAtLeast(1000L)
        val frameMs = frameDurationMs(frameRate)
        return (currentMs + deltaFrames.toLong() * frameMs).coerceIn(0L, safeMax)
    }

    fun timeToPx(timeMs: Long, pxPerMs: Float): Float {
        if (pxPerMs <= 0f) return 0f
        return (timeMs.coerceAtLeast(0L) * pxPerMs)
    }

    fun pxToTimeMs(px: Float, pxPerMs: Float, maxDurationMs: Long): Long {
        if (pxPerMs <= 0f) return 0L
        val safeMax = maxDurationMs.coerceAtLeast(1000L)
        return (px / pxPerMs).roundToLong().coerceIn(0L, safeMax)
    }

    fun computeFitToScreenZoom(
        projectDurationMs: Long,
        viewportWidthDp: Float,
        baseDpPerSec: Float = BASE_DP_PER_SEC
    ): Float {
        if (viewportWidthDp <= 32f || baseDpPerSec <= 0f) return 1f
        val durationSec = (projectDurationMs.coerceAtLeast(4000L) / 1000f) * 1.08f
        val neededDpPerSec = (viewportWidthDp - 16f).coerceAtLeast(24f) / durationSec
        return clampZoom(neededDpPerSec / baseDpPerSec)
    }

    fun computeCenterPlayheadScrollPx(
        playheadMs: Long,
        pxPerMs: Float,
        viewportWidthPx: Float,
        maxScrollPx: Float
    ): Float {
        if (viewportWidthPx <= 0f || maxScrollPx <= 0f) return 0f
        val playheadPx = timeToPx(playheadMs, pxPerMs)
        return (playheadPx - viewportWidthPx * 0.5f).coerceIn(0f, maxScrollPx)
    }

    fun computePinchZoomScrollPx(
        oldScrollPx: Float,
        centroidViewportX: Float,
        oldPxPerMs: Float,
        newPxPerMs: Float,
        maxScrollPx: Float
    ): Float {
        if (oldPxPerMs <= 0f || newPxPerMs <= 0f) return oldScrollPx.coerceIn(0f, maxScrollPx.coerceAtLeast(0f))
        val anchorTimeMs = (oldScrollPx + centroidViewportX) / oldPxPerMs
        val newAnchorPx = anchorTimeMs * newPxPerMs
        return (newAnchorPx - centroidViewportX).coerceIn(0f, maxScrollPx.coerceAtLeast(0f))
    }

    fun computeAutoScrollEdgeDeltaPx(
        pointerViewportX: Float,
        viewportWidthPx: Float,
        edgeZonePx: Float = 56f,
        maxStepPx: Float = 18f
    ): Float {
        if (viewportWidthPx <= edgeZonePx * 2f) return 0f
        return when {
            pointerViewportX < edgeZonePx -> {
                val ratio = ((edgeZonePx - pointerViewportX) / edgeZonePx).coerceIn(0f, 1f)
                -maxStepPx * ratio
            }
            pointerViewportX > viewportWidthPx - edgeZonePx -> {
                val ratio = ((pointerViewportX - (viewportWidthPx - edgeZonePx)) / edgeZonePx).coerceIn(0f, 1f)
                maxStepPx * ratio
            }
            else -> 0f
        }
    }

    /**
     * Computes adaptive major and minor tick intervals (in milliseconds) so ruler labels
     * stay clean and readable across extreme zoom-out (0.15x) to frame-level zoom-in (8x).
     */
    fun computeRulerStepMs(dpPerSec: Float): Pair<Long, Long> {
        return when {
            dpPerSec < 16f -> 30_000L to 5_000L
            dpPerSec < 32f -> 10_000L to 2_000L
            dpPerSec < 68f -> 5_000L to 1_000L
            dpPerSec < 140f -> 2_000L to 500L
            dpPerSec < 260f -> 1_000L to 200L
            else -> 500L to 100L
        }
    }

    /**
     * Frame-safe non-destructive clip edge trimming (left or right handle).
     */
    fun applyTrimDelta(
        clip: TimelineClip,
        isLeftHandle: Boolean,
        deltaMs: Long
    ): TimelineClip {
        val maxSourceDur = if (clip.isImage || clip.trackType == "TEXT" || clip.trackType == "EFFECT") {
            120_000L
        } else {
            clip.sourceDurationMs.coerceAtLeast(clip.sourceTrimStartMs + clip.durationMs)
        }
        return if (isLeftHandle) {
            val minDelta = -clip.startMs.coerceAtMost(clip.sourceTrimStartMs)
            val maxDelta = (clip.durationMs - MIN_CLIP_DURATION_MS).coerceAtLeast(0L)
            val clampedDelta = deltaMs.coerceIn(minDelta, maxDelta)
            clip.copy(
                startMs = (clip.startMs + clampedDelta).coerceAtLeast(0L),
                durationMs = (clip.durationMs - clampedDelta).coerceAtLeast(MIN_CLIP_DURATION_MS),
                sourceTrimStartMs = (clip.sourceTrimStartMs + clampedDelta).coerceAtLeast(0L)
            )
        } else {
            val maxDur = (maxSourceDur - clip.sourceTrimStartMs).coerceAtLeast(MIN_CLIP_DURATION_MS)
            val newDur = (clip.durationMs + deltaMs).coerceIn(MIN_CLIP_DURATION_MS, maxDur)
            clip.copy(durationMs = newDur)
        }
    }
}

/**
 * Shared viewport controller for horizontal timeline scrolling, pinch-to-zoom,
 * playhead centering, fit-to-screen, and active gesture arbitration.
 */
class TimelineViewportState {
    var scrollOffsetPx by mutableFloatStateOf(0f)
    var viewportWidthPx by mutableFloatStateOf(0f)
    var interactionMode by mutableStateOf(TimelineInteractionMode.IDLE)

    fun clampScroll(contentWidthPx: Float) {
        val maxScroll = (contentWidthPx - viewportWidthPx).coerceAtLeast(0f)
        scrollOffsetPx = scrollOffsetPx.coerceIn(0f, maxScroll)
    }

    fun scrollBy(deltaPx: Float, contentWidthPx: Float) {
        val maxScroll = (contentWidthPx - viewportWidthPx).coerceAtLeast(0f)
        scrollOffsetPx = (scrollOffsetPx + deltaPx).coerceIn(0f, maxScroll)
    }

    fun scrollToStart() {
        scrollOffsetPx = 0f
    }

    fun scrollToEnd(contentWidthPx: Float) {
        scrollOffsetPx = (contentWidthPx - viewportWidthPx).coerceAtLeast(0f)
    }

    fun centerOnPlayhead(playheadMs: Long, pxPerMs: Float, contentWidthPx: Float) {
        val maxScroll = (contentWidthPx - viewportWidthPx).coerceAtLeast(0f)
        scrollOffsetPx = TimelineMath.computeCenterPlayheadScrollPx(
            playheadMs = playheadMs,
            pxPerMs = pxPerMs,
            viewportWidthPx = viewportWidthPx,
            maxScrollPx = maxScroll
        )
    }

    fun ensurePlayheadVisible(playheadMs: Long, pxPerMs: Float, contentWidthPx: Float) {
        if (viewportWidthPx <= 0f) return
        val maxScroll = (contentWidthPx - viewportWidthPx).coerceAtLeast(0f)
        val px = TimelineMath.timeToPx(playheadMs, pxPerMs)
        val margin = (viewportWidthPx * 0.14f).coerceIn(24f, 80f)
        when {
            px < scrollOffsetPx + margin -> {
                scrollOffsetPx = (px - margin).coerceIn(0f, maxScroll)
            }
            px > scrollOffsetPx + viewportWidthPx - margin -> {
                scrollOffsetPx = (px - viewportWidthPx + margin).coerceIn(0f, maxScroll)
            }
        }
    }
}

@Composable
fun rememberTimelineViewportState(): TimelineViewportState = remember { TimelineViewportState() }

/**
 * Interactive Timecode Ruler supporting instant tap-to-seek AND continuous forward/backward
 * drag scrubbing with edge auto-scroll, adaptive zoom ticks, In/Out range highlight, and markers.
 */
@Composable
fun TimelineInteractiveRuler(
    project: ProjectData,
    viewportState: TimelineViewportState,
    pxPerMs: Float,
    dpPerSec: Float,
    timelineMaxMs: Long,
    contentWidthPx: Float,
    onScrubStart: () -> Unit,
    onScrubTo: (Long) -> Unit,
    onScrubEnd: () -> Unit,
    modifier: Modifier = Modifier
) {
    val latestPxPerMs by rememberUpdatedState(pxPerMs)
    val latestMaxMs by rememberUpdatedState(timelineMaxMs)
    val latestContentWidthPx by rememberUpdatedState(contentWidthPx)
    val latestOnScrubStart by rememberUpdatedState(onScrubStart)
    val latestOnScrubTo by rememberUpdatedState(onScrubTo)
    val latestOnScrubEnd by rememberUpdatedState(onScrubEnd)

    val (majorStepMs, minorStepMs) = remember(dpPerSec) { TimelineMath.computeRulerStepMs(dpPerSec) }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(32.dp)
            .background(RkBackground.copy(alpha = 0.92f))
            .clipToBounds()
            .testTag("timeline_interactive_ruler")
            .pointerInput(viewportState) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    down.consume()
                    viewportState.interactionMode = TimelineInteractionMode.SCRUBBING_PLAYHEAD
                    latestOnScrubStart()

                    fun seekFromViewportX(viewportX: Float) {
                        val timelinePx = viewportState.scrollOffsetPx + viewportX
                        val ms = TimelineMath.pxToTimeMs(timelinePx, latestPxPerMs, latestMaxMs)
                        latestOnScrubTo(ms)
                    }

                    seekFromViewportX(down.position.x)

                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Main)
                        val active = event.changes.firstOrNull { it.id == down.id }
                        if (active == null || !active.pressed) {
                            break
                        }
                        if (active.positionChange() != Offset.Zero) {
                            active.consume()
                        }
                        val edgeDelta = TimelineMath.computeAutoScrollEdgeDeltaPx(
                            pointerViewportX = active.position.x,
                            viewportWidthPx = viewportState.viewportWidthPx
                        )
                        if (edgeDelta != 0f) {
                            viewportState.scrollBy(edgeDelta, latestContentWidthPx)
                        }
                        seekFromViewportX(active.position.x)
                    }

                    viewportState.interactionMode = TimelineInteractionMode.IDLE
                    latestOnScrubEnd()
                }
            }
    ) {
        val scrollPx = viewportState.scrollOffsetPx
        Canvas(modifier = Modifier.fillMaxSize()) {
            // Optional In/Out Range highlight
            val rIn = project.rangeInMs
            val rOut = project.rangeOutMs
            if (rIn != null && rOut != null && rOut > rIn) {
                val sx = TimelineMath.timeToPx(rIn, pxPerMs) - scrollPx
                val ex = TimelineMath.timeToPx(rOut, pxPerMs) - scrollPx
                drawRect(
                    color = RkNeonRed.copy(alpha = 0.28f),
                    topLeft = Offset(sx, 0f),
                    size = Size((ex - sx).coerceAtLeast(4f), size.height)
                )
            }

            // Draw only visible ruler ticks (high performance even on 10-minute timelines)
            val startVisMs = (floor((scrollPx / pxPerMs.coerceAtLeast(0.0001f)) / minorStepMs) * minorStepMs)
                .toLong().coerceAtLeast(0L)
            val endVisMs = (ceil(((scrollPx + size.width) / pxPerMs.coerceAtLeast(0.0001f)) / minorStepMs) * minorStepMs)
                .toLong().coerceAtMost(timelineMaxMs)

            var t = startVisMs
            while (t <= endVisMs) {
                val x = TimelineMath.timeToPx(t, pxPerMs) - scrollPx
                if (x in -2f..(size.width + 2f)) {
                    val isMajor = t % majorStepMs == 0L
                    drawLine(
                        color = if (isMajor) RkTextSecondary else RkBorder,
                        start = Offset(x, if (isMajor) 14f else 22f),
                        end = Offset(x, size.height),
                        strokeWidth = if (isMajor) 2f else 1f
                    )
                }
                t += minorStepMs
            }

            // Bottom subtle divider
            drawLine(
                color = RkBorder,
                start = Offset(0f, size.height - 1f),
                end = Offset(size.width, size.height - 1f),
                strokeWidth = 1f
            )

            // Timeline markers
            project.markers.forEach { marker ->
                val mx = TimelineMath.timeToPx(marker.timeMs, pxPerMs) - scrollPx
                if (mx in -12f..(size.width + 12f)) {
                    drawCircle(
                        color = Color(marker.colorArgb),
                        radius = 5f,
                        center = Offset(mx, 9f)
                    )
                    drawLine(
                        color = Color(marker.colorArgb),
                        start = Offset(mx, 11f),
                        end = Offset(mx, size.height),
                        strokeWidth = 2f
                    )
                }
            }
        }

        // Visible major timecode labels
        val startMajor = (floor((scrollPx / pxPerMs.coerceAtLeast(0.0001f)) / majorStepMs) * majorStepMs)
            .toLong().coerceAtLeast(0L)
        val endMajor = (ceil(((scrollPx + viewportState.viewportWidthPx.coerceAtLeast(400f)) / pxPerMs.coerceAtLeast(0.0001f)) / majorStepMs) * majorStepMs)
            .toLong().coerceAtMost(timelineMaxMs)

        var labelTime = startMajor
        while (labelTime <= endMajor) {
            val xPx = (TimelineMath.timeToPx(labelTime, pxPerMs) - scrollPx).roundToInt()
            Text(
                text = formatDurationShort(labelTime),
                fontSize = 9.5.sp,
                fontFamily = JetBrainsMonoFontFamily,
                color = RkTextSecondary,
                maxLines = 1,
                modifier = Modifier.offset { IntOffset(xPx + 4, 2) }
            )
            labelTime += majorStepMs
        }
    }
}

/**
 * Full-height Neon-Red Playhead Needle with a generous, directly grabbable top handle
 * AND vertical grab ribbon so the user can drag the playhead smoothly forward & backward
 * across both video and audio timeline areas with a live floating timecode readout.
 */
@Composable
fun TimelinePlayheadOverlay(
    playheadMs: Long,
    frameRate: Int,
    viewportState: TimelineViewportState,
    pxPerMs: Float,
    timelineMaxMs: Long,
    contentWidthPx: Float,
    onScrubStart: () -> Unit,
    onScrubTo: (Long) -> Unit,
    onScrubEnd: () -> Unit,
    modifier: Modifier = Modifier
) {
    val latestPlayheadMs by rememberUpdatedState(playheadMs)
    val latestPxPerMs by rememberUpdatedState(pxPerMs)
    val latestMaxMs by rememberUpdatedState(timelineMaxMs)
    val latestContentWidthPx by rememberUpdatedState(contentWidthPx)
    val latestOnScrubStart by rememberUpdatedState(onScrubStart)
    val latestOnScrubTo by rememberUpdatedState(onScrubTo)
    val latestOnScrubEnd by rememberUpdatedState(onScrubEnd)

    val playheadViewportX = TimelineMath.timeToPx(playheadMs, pxPerMs) - viewportState.scrollOffsetPx
    val isScrubbing = viewportState.interactionMode == TimelineInteractionMode.SCRUBBING_PLAYHEAD

    Box(
        modifier = modifier
            .fillMaxSize()
            .clipToBounds()
    ) {
        if (playheadViewportX >= -40f && playheadViewportX <= viewportState.viewportWidthPx.coerceAtLeast(1600f) + 40f) {
            // 1. Vertical needle line (pure visual, zero clipping)
            Box(
                modifier = Modifier
                    .offset { IntOffset(playheadViewportX.roundToInt() - 1, 0) }
                    .fillMaxHeight()
                    .width(2.5.dp)
                    .background(RkNeonRed)
            )

            // 2. Generous 36dp-wide draggable top playhead handle + full-height thin grab strip
            Box(
                modifier = Modifier
                    .offset { IntOffset(playheadViewportX.roundToInt() - 18.dp.roundToPx(), 0) }
                    .width(36.dp)
                    .height(44.dp)
                    .testTag("timeline_playhead_handle")
                    .pointerInput(viewportState) {
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            down.consume()
                            viewportState.interactionMode = TimelineInteractionMode.SCRUBBING_PLAYHEAD
                            latestOnScrubStart()

                            var dragTimelinePx = TimelineMath.timeToPx(latestPlayheadMs, latestPxPerMs)
                            while (true) {
                                val event = awaitPointerEvent(PointerEventPass.Main)
                                val active = event.changes.firstOrNull { it.id == down.id }
                                if (active == null || !active.pressed) break
                                val dx = active.positionChange().x
                                if (dx != 0f) {
                                    active.consume()
                                    dragTimelinePx = (dragTimelinePx + dx).coerceAtLeast(0f)
                                    val viewportX = dragTimelinePx - viewportState.scrollOffsetPx
                                    val edgeDelta = TimelineMath.computeAutoScrollEdgeDeltaPx(
                                        pointerViewportX = viewportX,
                                        viewportWidthPx = viewportState.viewportWidthPx
                                    )
                                    if (edgeDelta != 0f) {
                                        viewportState.scrollBy(edgeDelta, latestContentWidthPx)
                                        dragTimelinePx = (dragTimelinePx + edgeDelta).coerceAtLeast(0f)
                                    }
                                    val nextMs = TimelineMath.pxToTimeMs(dragTimelinePx, latestPxPerMs, latestMaxMs)
                                    latestOnScrubTo(nextMs)
                                }
                            }
                            viewportState.interactionMode = TimelineInteractionMode.IDLE
                            latestOnScrubEnd()
                        }
                    },
                contentAlignment = Alignment.TopCenter
            ) {
                // DaVinci / CapCut style inverted-pentagon playhead cap
                Canvas(
                    modifier = Modifier
                        .padding(top = 1.dp)
                        .size(width = 20.dp, height = 24.dp)
                ) {
                    val w = size.width
                    val h = size.height
                    val capPath = Path().apply {
                        moveTo(2f, 0f)
                        lineTo(w - 2f, 0f)
                        lineTo(w - 2f, h * 0.56f)
                        lineTo(w * 0.5f, h)
                        lineTo(2f, h * 0.56f)
                        close()
                    }
                    drawPath(capPath, color = if (isScrubbing) Color(0xFFFF3358) else RkNeonRed)
                    // Crisp inner grip line
                    drawLine(
                        color = Color.White.copy(alpha = 0.85f),
                        start = Offset(w * 0.5f, h * 0.16f),
                        end = Offset(w * 0.5f, h * 0.52f),
                        strokeWidth = 2f
                    )
                }
            }

            // 3. Secondary grab ribbon along the lower playhead needle (20dp wide) so dragging anywhere on the needle works
            Box(
                modifier = Modifier
                    .offset { IntOffset(playheadViewportX.roundToInt() - 10.dp.roundToPx(), 44.dp.roundToPx()) }
                    .width(20.dp)
                    .fillMaxHeight()
                    .testTag("timeline_playhead_needle_drag")
                    .pointerInput(viewportState) {
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            var startedScrub = false
                            var dragTimelinePx = TimelineMath.timeToPx(latestPlayheadMs, latestPxPerMs)
                            var accumX = 0f
                            var accumY = 0f
                            val touchSlop = viewConfiguration.touchSlop * 0.6f

                            while (true) {
                                val event = awaitPointerEvent(PointerEventPass.Main)
                                // Yield immediately if second finger joins (pinch-to-zoom)
                                if (event.changes.count { it.pressed } >= 2) {
                                    break
                                }
                                val active = event.changes.firstOrNull { it.id == down.id }
                                if (active == null || !active.pressed) break
                                val delta = active.positionChange()
                                if (!startedScrub) {
                                    accumX += abs(delta.x)
                                    accumY += abs(delta.y)
                                    if (accumX > touchSlop && accumX >= accumY) {
                                        startedScrub = true
                                        viewportState.interactionMode = TimelineInteractionMode.SCRUBBING_PLAYHEAD
                                        latestOnScrubStart()
                                    } else if (accumY > touchSlop && accumY > accumX) {
                                        // Let vertical track scroll handle it cleanly
                                        break
                                    }
                                }
                                if (startedScrub && delta.x != 0f) {
                                    active.consume()
                                    dragTimelinePx = (dragTimelinePx + delta.x).coerceAtLeast(0f)
                                    val viewportX = dragTimelinePx - viewportState.scrollOffsetPx
                                    val edgeDelta = TimelineMath.computeAutoScrollEdgeDeltaPx(
                                        pointerViewportX = viewportX,
                                        viewportWidthPx = viewportState.viewportWidthPx
                                    )
                                    if (edgeDelta != 0f) {
                                        viewportState.scrollBy(edgeDelta, latestContentWidthPx)
                                        dragTimelinePx = (dragTimelinePx + edgeDelta).coerceAtLeast(0f)
                                    }
                                    val nextMs = TimelineMath.pxToTimeMs(dragTimelinePx, latestPxPerMs, latestMaxMs)
                                    latestOnScrubTo(nextMs)
                                }
                            }
                            if (startedScrub) {
                                viewportState.interactionMode = TimelineInteractionMode.IDLE
                                latestOnScrubEnd()
                            }
                        }
                    }
            )

            // 4. Floating live timecode readout badge while actively scrubbing
            if (isScrubbing) {
                val badgeX = playheadViewportX.roundToInt()
                    .coerceIn(48, (viewportState.viewportWidthPx.roundToInt() - 48).coerceAtLeast(48))
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = RkPanelElevated.copy(alpha = 0.96f),
                    border = BorderStroke(1.dp, RkNeonRed),
                    modifier = Modifier
                        .offset { IntOffset(badgeX - 42.dp.roundToPx(), 32.dp.roundToPx()) }
                        .testTag("timeline_scrub_timecode_pill")
                ) {
                    Text(
                        text = formatTimecode(playheadMs, frameRate),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = JetBrainsMonoFontFamily,
                        color = RkTextPrimary,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }
        }
    }
}

/**
 * Multi-touch Pinch-to-Zoom + Two-Finger Pan + One-Finger Horizontal Timeline Scroll modifier
 * applied to the timeline track canvas container. Yields vertical single-finger drags to the
 * track list LazyColumn and never fights playhead scrubbing or selected-clip dragging/trimming.
 */
@Composable
fun Modifier.timelineCanvasNavigation(
    viewportState: TimelineViewportState,
    currentZoom: Float,
    baseDpPerSec: Float,
    densityPxPerDp: Float,
    contentWidthPx: Float,
    onZoomChange: (Float) -> Unit
): Modifier {
    val latestZoom by rememberUpdatedState(currentZoom)
    val latestContentWidthPx by rememberUpdatedState(contentWidthPx)
    val latestOnZoomChange by rememberUpdatedState(onZoomChange)

    return this.pointerInput(viewportState, baseDpPerSec, densityPxPerDp) {
        awaitEachGesture {
            awaitFirstDown(requireUnconsumed = false)
            var mode = TimelineInteractionMode.IDLE
            var accumX = 0f
            var accumY = 0f
            val slop = viewConfiguration.touchSlop
            var liveZoom = latestZoom

            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Main)
                val pressed = event.changes.filter { it.pressed }
                if (pressed.isEmpty()) break

                // If playhead or clip interaction already owns the gesture, stay completely out of the way!
                if (viewportState.interactionMode == TimelineInteractionMode.SCRUBBING_PLAYHEAD ||
                    viewportState.interactionMode == TimelineInteractionMode.DRAGGING_CLIP ||
                    viewportState.interactionMode == TimelineInteractionMode.TRIMMING_CLIP_LEFT ||
                    viewportState.interactionMode == TimelineInteractionMode.TRIMMING_CLIP_RIGHT
                ) {
                    break
                }

                if (pressed.size >= 2) {
                    // Two-finger pinch-to-zoom + two-finger pan
                    if (mode != TimelineInteractionMode.PINCH_ZOOM_PAN) {
                        liveZoom = latestZoom
                    }
                    mode = TimelineInteractionMode.PINCH_ZOOM_PAN
                    viewportState.interactionMode = mode
                    val zoomChange = event.calculateZoom()
                    val pan = event.calculatePan()
                    val centroid = event.calculateCentroid(useCurrent = true)

                    if (zoomChange != 1f || pan.x != 0f) {
                        val oldPxPerMs = (baseDpPerSec * liveZoom * densityPxPerDp) / 1000f
                        val nextZoom = TimelineMath.clampZoom(liveZoom * zoomChange)
                        val newPxPerMs = (baseDpPerSec * nextZoom * densityPxPerDp) / 1000f
                        val currentContentW = latestContentWidthPx
                        val scaleRatio = if (oldPxPerMs > 0f) newPxPerMs / oldPxPerMs else 1f
                        val scaledContentWidth = currentContentW * scaleRatio
                        val maxScroll = (scaledContentWidth - viewportState.viewportWidthPx).coerceAtLeast(0f)

                        if (nextZoom != liveZoom) {
                            viewportState.scrollOffsetPx = TimelineMath.computePinchZoomScrollPx(
                                oldScrollPx = viewportState.scrollOffsetPx,
                                centroidViewportX = centroid.x,
                                oldPxPerMs = oldPxPerMs,
                                newPxPerMs = newPxPerMs,
                                maxScrollPx = maxScroll
                            )
                            liveZoom = nextZoom
                            latestOnZoomChange(nextZoom)
                        }
                        if (pan.x != 0f) {
                            viewportState.scrollBy(-pan.x, scaledContentWidth)
                        }
                        event.changes.forEach { it.consume() }
                    }
                } else {
                    // Single-finger drag: decide horizontal scroll vs vertical track list scroll
                    val change = pressed.first()
                    if (change.isConsumed) continue
                    val delta = change.positionChange()
                    if (mode == TimelineInteractionMode.IDLE) {
                        accumX += abs(delta.x)
                        accumY += abs(delta.y)
                        if (accumX > slop && accumX > accumY * 1.15f) {
                            mode = TimelineInteractionMode.SCROLLING_TIMELINE
                            viewportState.interactionMode = mode
                        } else if (accumY > slop && accumY >= accumX) {
                            // Vertical track scrolling belongs to LazyColumn
                            break
                        }
                    }
                    if (mode == TimelineInteractionMode.SCROLLING_TIMELINE && delta.x != 0f) {
                        change.consume()
                        viewportState.scrollBy(-delta.x, latestContentWidthPx)
                    }
                }
            }

            if (viewportState.interactionMode == TimelineInteractionMode.SCROLLING_TIMELINE ||
                viewportState.interactionMode == TimelineInteractionMode.PINCH_ZOOM_PAN
            ) {
                viewportState.interactionMode = TimelineInteractionMode.IDLE
            }
        }
    }
}
