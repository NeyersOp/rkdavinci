package com.example.ui.editor

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Brush
import androidx.compose.material.icons.rounded.CenterFocusStrong
import androidx.compose.material.icons.rounded.Colorize
import androidx.compose.material.icons.rounded.Crop
import androidx.compose.material.icons.rounded.DragIndicator
import androidx.compose.material.icons.rounded.FilterTiltShift
import androidx.compose.material.icons.rounded.GridOn
import androidx.compose.material.icons.rounded.NearMe
import androidx.compose.material.icons.rounded.OpenWith
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.ColorGradeState
import com.example.model.MaskBrushStroke
import com.example.model.PowerWindowPoint
import com.example.model.PowerWindowState
import com.example.model.PowerWindowType
import com.example.model.QualifierSelectionMode
import com.example.model.TimelineClip
import com.example.model.ViewerToolMode
import com.example.ui.theme.RkBorder
import com.example.ui.theme.RkNeonRed
import com.example.ui.theme.RkPanel
import com.example.ui.theme.RkTextPrimary
import com.example.ui.theme.RkTextSecondary
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

private enum class CropDragHandle { NONE, LEFT, RIGHT, TOP, BOTTOM, TL, TR, BL, BR, MOVE }
private enum class TransformDragHandle { NONE, MOVE, SCALE, ROTATE }
private enum class PowerWindowDragHandle { NONE, CENTER, WIDTH, HEIGHT, ROTATE, FEATHER, VERTEX }

/**
 * Centralized Interactive Viewer Overlay mounted over the Preview Window.
 *
 * Gesture priority rules:
 * - When [ViewerToolMode.SELECT] is active, normal preview pinch-zoom & pan gestures run unobstructed.
 * - When any active editing tool (`TRANSFORM`, `CROP`, `QUALIFIER`, `MAGIC_MASK`, `DELTA_KEYER`,
 *   `POWER_WINDOW`, `TRACKER`, `BRUSH_MASK`, `OBJECT_SELECTION`) is active, single-pointer touch /
 *   stylus / mouse input drives the tool directly without conflicting with preview pan/zoom.
 */
@Composable
fun InteractiveViewerOverlay(
    viewerState: ViewerInteractionState,
    viewerManager: ViewerInteractionManager,
    selectedClip: TimelineClip?,
    colorGrade: ColorGradeState,
    previewZoom: Float,
    previewPan: Offset,
    onTransformDelta: (dxNorm: Float, dyNorm: Float, scaleMul: Float, rotDeltaDeg: Float) -> Unit,
    onResetTransform: () -> Unit,
    onUpdateCrop: (left: Float, top: Float, right: Float, bottom: Float) -> Unit,
    onResetCrop: () -> Unit,
    onSampleQualifierAt: (u: Float, v: Float, mode: QualifierSelectionMode) -> Unit,
    onToggleQualifierMatte: () -> Unit,
    onSampleDeltaKeyerAt: (u: Float, v: Float) -> Unit,
    onApplyDeltaKeyerPreset: (String) -> Unit,
    onToggleDeltaKeyerMatte: () -> Unit,
    onCommitMagicMaskStroke: (MaskBrushStroke) -> Unit,
    onAutoMagicMask: (String) -> Unit,
    onClearMagicMask: () -> Unit,
    onToggleMagicMaskInvert: () -> Unit,
    onUpdatePowerWindow: ((PowerWindowState) -> PowerWindowState) -> Unit,
    onUpdateTrackerPoint: (u: Float, v: Float) -> Unit,
    onRunMotionTrack: () -> Unit,
    modifier: Modifier = Modifier
) {
    var containerSize by remember { mutableStateOf(IntSize(1, 1)) }
    val activeStrokePoints = remember { mutableStateListOf<Float>() }
    var activePolygonVertexIdx by remember { mutableStateOf(-1) }
    var hoverUv by remember { mutableStateOf<Pair<Float, Float>?>(null) }

    val mode = viewerState.activeMode
    val clip = selectedClip

    Box(
        modifier = modifier
            .fillMaxSize()
            .onSizeChanged { containerSize = it }
            // Mouse / Stylus hover tracking reticle
            .pointerInput(mode) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull()
                        if (change != null && (change.type == PointerType.Mouse || change.type == PointerType.Stylus)) {
                            if (event.type == PointerEventType.Move || event.type == PointerEventType.Enter) {
                                val uv = ViewerInteractionManager.screenToVideoUv(
                                    change.position,
                                    Size(containerSize.width.toFloat(), containerSize.height.toFloat()),
                                    previewZoom,
                                    previewPan
                                )
                                hoverUv = uv
                                viewerManager.updateCursor(uv.first, uv.second)
                            } else if (event.type == PointerEventType.Exit) {
                                hoverUv = null
                                viewerManager.updateCursor(null, null)
                            }
                        }
                    }
                }
            }
    ) {
        // 1. Optional Rule-of-Thirds Grid & Broadcast Safe Margins
        if (viewerState.showGridGuides || viewerState.showSafeMargins) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                if (viewerState.showGridGuides) {
                    val gridColor = Color.White.copy(alpha = 0.22f)
                    drawLine(gridColor, Offset(size.width / 3f, 0f), Offset(size.width / 3f, size.height), 1f)
                    drawLine(gridColor, Offset(size.width * 2f / 3f, 0f), Offset(size.width * 2f / 3f, size.height), 1f)
                    drawLine(gridColor, Offset(0f, size.height / 3f), Offset(size.width, size.height / 3f), 1f)
                    drawLine(gridColor, Offset(0f, size.height * 2f / 3f), Offset(size.width, size.height * 2f / 3f), 1f)
                }
                if (viewerState.showSafeMargins) {
                    val actionInsetX = size.width * 0.05f
                    val actionInsetY = size.height * 0.05f
                    drawRect(
                        color = Color(0xFFFFD54F).copy(alpha = 0.35f),
                        topLeft = Offset(actionInsetX, actionInsetY),
                        size = Size(size.width - actionInsetX * 2f, size.height - actionInsetY * 2f),
                        style = Stroke(width = 1.2f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f)))
                    )
                    val titleInsetX = size.width * 0.10f
                    val titleInsetY = size.height * 0.10f
                    drawRect(
                        color = Color(0xFF4FC3F7).copy(alpha = 0.35f),
                        topLeft = Offset(titleInsetX, titleInsetY),
                        size = Size(size.width - titleInsetX * 2f, size.height - titleInsetY * 2f),
                        style = Stroke(width = 1.2f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f)))
                    )
                }
            }
        }

        // 2. Mode-Specific Interactive Gesture Layer & Live Visual Handles
        if (viewerState.showOverlays) {
            when (mode) {
                ViewerToolMode.TRANSFORM -> {
                    TransformInteractiveLayer(
                        clip = clip,
                        containerSize = containerSize,
                        onTransformDelta = onTransformDelta,
                        onReset = onResetTransform
                    )
                }

                ViewerToolMode.CROP -> {
                    CropInteractiveLayer(
                        clip = clip,
                        aspectLock = viewerState.cropAspectLock,
                        containerSize = containerSize,
                        onUpdateCrop = onUpdateCrop,
                        onSelectAspect = { aspect ->
                            viewerManager.setCropAspectLock(aspect)
                            if (clip != null) {
                                val enforced = ViewerInteractionManager.enforceCropBounds(
                                    clip.cropLeft, clip.cropTop, clip.cropRight, clip.cropBottom, aspect
                                )
                                onUpdateCrop(enforced[0], enforced[1], enforced[2], enforced[3])
                            }
                        },
                        onResetCrop = onResetCrop
                    )
                }

                ViewerToolMode.QUALIFIER -> {
                    EyedropperInteractiveLayer(
                        title = "HSL QUALIFIER PICKER",
                        accentColor = Color(0xFF26C6DA),
                        containerSize = containerSize,
                        previewZoom = previewZoom,
                        previewPan = previewPan,
                        sampledRgb = viewerState.lastSampledRgb,
                        cursorUv = hoverUv ?: viewerState.cursorUv,
                        onPickUv = { u, v ->
                            viewerManager.updateCursor(u, v)
                            onSampleQualifierAt(u, v, viewerState.qualifierMode)
                        },
                        bottomQuickBar = {
                            QualifierQuickBar(
                                mode = viewerState.qualifierMode,
                                showMatte = colorGrade.qualifier.showMattePreview,
                                onSelectMode = { viewerManager.setQualifierMode(it) },
                                onToggleMatte = onToggleQualifierMatte
                            )
                        }
                    )
                }

                ViewerToolMode.DELTA_KEYER -> {
                    val dk = colorGrade.deltaKeyer
                    EyedropperInteractiveLayer(
                        title = "DELTA KEYER — TAP BACKGROUND TO KEY",
                        accentColor = Color(0xFF00E676),
                        containerSize = containerSize,
                        previewZoom = previewZoom,
                        previewPan = previewPan,
                        sampledRgb = Triple(dk.keyColorR, dk.keyColorG, dk.keyColorB),
                        cursorUv = hoverUv ?: (dk.sampledU to dk.sampledV),
                        onPickUv = { u, v ->
                            viewerManager.updateCursor(u, v)
                            onSampleDeltaKeyerAt(u, v)
                        },
                        bottomQuickBar = {
                            DeltaKeyerQuickBar(
                                activePreset = dk.preset,
                                showMatte = dk.mattePreview,
                                onSelectPreset = onApplyDeltaKeyerPreset,
                                onToggleMatte = onToggleDeltaKeyerMatte
                            )
                        }
                    )
                }

                ViewerToolMode.MAGIC_MASK,
                ViewerToolMode.BRUSH_MASK,
                ViewerToolMode.OBJECT_SELECTION -> {
                    MagicMaskBrushInteractiveLayer(
                        viewerState = viewerState,
                        colorGrade = colorGrade,
                        containerSize = containerSize,
                        previewZoom = previewZoom,
                        previewPan = previewPan,
                        activeStrokePoints = activeStrokePoints,
                        hoverUv = hoverUv,
                        onSetForeground = { viewerManager.setBrushForeground(it) },
                        onCommitStroke = onCommitMagicMaskStroke,
                        onAutoSegment = onAutoMagicMask,
                        onTrackMask = onRunMotionTrack,
                        onToggleInvert = onToggleMagicMaskInvert,
                        onClear = onClearMagicMask
                    )
                }

                ViewerToolMode.POWER_WINDOW -> {
                    PowerWindowInteractiveLayer(
                        pw = colorGrade.powerWindow,
                        containerSize = containerSize,
                        previewZoom = previewZoom,
                        previewPan = previewPan,
                        activeVertexIdx = activePolygonVertexIdx,
                        onActiveVertexChange = { activePolygonVertexIdx = it },
                        onUpdatePowerWindow = onUpdatePowerWindow
                    )
                }

                ViewerToolMode.TRACKER -> {
                    TrackerInteractiveLayer(
                        colorGrade = colorGrade,
                        containerSize = containerSize,
                        previewZoom = previewZoom,
                        previewPan = previewPan,
                        onUpdatePoint = onUpdateTrackerPoint,
                        onRunTrack = onRunMotionTrack
                    )
                }

                ViewerToolMode.SELECT -> {
                    // Passive subtle cursor reticle only for Mouse/Stylus hover
                    hoverUv?.let { (u, v) ->
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val pt = ViewerInteractionManager.videoUvToScreen(u, v, size, previewZoom, previewPan)
                            drawCircle(Color.White.copy(alpha = 0.55f), radius = 5.dp.toPx(), center = pt, style = Stroke(1.2f))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TransformInteractiveLayer(
    clip: TimelineClip?,
    containerSize: IntSize,
    onTransformDelta: (dxNorm: Float, dyNorm: Float, scaleMul: Float, rotDeltaDeg: Float) -> Unit,
    onReset: () -> Unit
) {
    var activeHandle by remember { mutableStateOf(TransformDragHandle.NONE) }
    val scale = (clip?.scale ?: 1f).coerceIn(0.2f, 4f)
    val rotDeg = clip?.rotationDeg ?: 0f
    val offX = clip?.offsetX ?: 0f
    val offY = clip?.offsetY ?: 0f

    Box(
        modifier = Modifier
            .fillMaxSize()
            .testTag("viewer_transform_overlay")
            // Multi-touch pinch + rotate + drag
            .pointerInput(Unit) {
                detectTransformGestures { _, pan, zoom, rotation ->
                    val w = containerSize.width.coerceAtLeast(1).toFloat()
                    val h = containerSize.height.coerceAtLeast(1).toFloat()
                    if (abs(pan.x) > 0.2f || abs(pan.y) > 0.2f || abs(zoom - 1f) > 0.002f || abs(rotation) > 0.05f) {
                        onTransformDelta(pan.x / w, pan.y / h, zoom, rotation)
                    }
                }
            }
            // Precision single-finger handle dragging (corner scale / top rotation knob / center drag)
            .pointerInput(offX, offY, scale, rotDeg) {
                detectDragGestures(
                    onDragStart = { pos ->
                        val w = containerSize.width.coerceAtLeast(1).toFloat()
                        val h = containerSize.height.coerceAtLeast(1).toFloat()
                        val cx = w * (0.5f + offX * 0.4f)
                        val cy = h * (0.5f + offY * 0.4f)
                        val boxW = (w * 0.62f * scale).coerceIn(w * 0.18f, w * 0.94f)
                        val boxH = (h * 0.62f * scale).coerceIn(h * 0.18f, h * 0.94f)
                        val rotKnob = Offset(cx, cy - boxH * 0.5f - 28f)
                        val corners = listOf(
                            Offset(cx - boxW * 0.5f, cy - boxH * 0.5f),
                            Offset(cx + boxW * 0.5f, cy - boxH * 0.5f),
                            Offset(cx - boxW * 0.5f, cy + boxH * 0.5f),
                            Offset(cx + boxW * 0.5f, cy + boxH * 0.5f)
                        )
                        activeHandle = when {
                            hypot(pos.x - rotKnob.x, pos.y - rotKnob.y) < 42f -> TransformDragHandle.ROTATE
                            corners.any { hypot(pos.x - it.x, pos.y - it.y) < 42f } -> TransformDragHandle.SCALE
                            else -> TransformDragHandle.MOVE
                        }
                    },
                    onDragEnd = { activeHandle = TransformDragHandle.NONE },
                    onDragCancel = { activeHandle = TransformDragHandle.NONE }
                ) { change, dragAmount ->
                    change.consume()
                    val w = containerSize.width.coerceAtLeast(1).toFloat()
                    val h = containerSize.height.coerceAtLeast(1).toFloat()
                    when (activeHandle) {
                        TransformDragHandle.ROTATE -> {
                            onTransformDelta(0f, 0f, 1f, dragAmount.x * 0.5f)
                        }
                        TransformDragHandle.SCALE -> {
                            val mul = (1f + (dragAmount.x - dragAmount.y) / (w * 0.85f)).coerceIn(0.85f, 1.15f)
                            onTransformDelta(0f, 0f, mul, 0f)
                        }
                        else -> {
                            onTransformDelta(dragAmount.x / w, dragAmount.y / h, 1f, 0f)
                        }
                    }
                }
            }
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val cx = size.width * (0.5f + offX * 0.4f)
            val cy = size.height * (0.5f + offY * 0.4f)
            val boxW = (size.width * 0.62f * scale).coerceIn(size.width * 0.18f, size.width * 0.94f)
            val boxH = (size.height * 0.62f * scale).coerceIn(size.height * 0.18f, size.height * 0.94f)
            val rad = Math.toRadians(rotDeg.toDouble())
            val cosR = cos(rad).toFloat()
            val sinR = sin(rad).toFloat()

            fun rotPt(lx: Float, ly: Float) = Offset(cx + lx * cosR - ly * sinR, cy + lx * sinR + ly * cosR)

            val tl = rotPt(-boxW * 0.5f, -boxH * 0.5f)
            val tr = rotPt(boxW * 0.5f, -boxH * 0.5f)
            val br = rotPt(boxW * 0.5f, boxH * 0.5f)
            val bl = rotPt(-boxW * 0.5f, boxH * 0.5f)
            val topMid = rotPt(0f, -boxH * 0.5f)
            val rotKnob = rotPt(0f, -boxH * 0.5f - 26.dp.toPx())

            val path = Path().apply {
                moveTo(tl.x, tl.y); lineTo(tr.x, tr.y); lineTo(br.x, br.y); lineTo(bl.x, bl.y); close()
            }
            drawPath(path, RkNeonRed, style = Stroke(width = 2.dp.toPx()))
            // Anchor crosshair
            drawLine(RkNeonRed, Offset(cx - 10.dp.toPx(), cy), Offset(cx + 10.dp.toPx(), cy), 1.5.dp.toPx())
            drawLine(RkNeonRed, Offset(cx, cy - 10.dp.toPx()), Offset(cx, cy + 10.dp.toPx()), 1.5.dp.toPx())
            drawCircle(Color.White, radius = 4.dp.toPx(), center = Offset(cx, cy))
            // Corner handles
            listOf(tl, tr, br, bl).forEach { pt ->
                drawCircle(Color.White, radius = 6.dp.toPx(), center = pt)
                drawCircle(RkNeonRed, radius = 6.dp.toPx(), center = pt, style = Stroke(2.dp.toPx()))
            }
            // Rotation stem & handle
            drawLine(Color(0xFF4FC3F7), topMid, rotKnob, 1.8.dp.toPx())
            drawCircle(Color(0xFF4FC3F7), radius = 7.dp.toPx(), center = rotKnob)
            drawCircle(Color.Black, radius = 2.5.dp.toPx(), center = rotKnob)
        }

        // Top HUD readout & Reset
        Row(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 6.dp)
                .clip(RoundedCornerShape(999.dp))
                .background(Color(0xCC0D0E12))
                .border(1.dp, RkNeonRed.copy(alpha = 0.45f), RoundedCornerShape(999.dp))
                .padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "TRANSFORM  ${(scale * 100).roundToInt()}%  ${rotDeg.roundToInt()}°",
                color = RkTextPrimary,
                fontSize = 10.sp,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = "Reset",
                color = RkNeonRed,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .clickable(onClick = onReset)
                    .padding(horizontal = 4.dp)
                    .testTag("viewer_transform_reset")
            )
        }
    }
}

@Composable
private fun CropInteractiveLayer(
    clip: TimelineClip?,
    aspectLock: String,
    containerSize: IntSize,
    onUpdateCrop: (left: Float, top: Float, right: Float, bottom: Float) -> Unit,
    onSelectAspect: (String) -> Unit,
    onResetCrop: () -> Unit
) {
    val l = clip?.cropLeft ?: 0f
    val t = clip?.cropTop ?: 0f
    val r = clip?.cropRight ?: 1f
    val b = clip?.cropBottom ?: 1f
    var dragHandle by remember { mutableStateOf(CropDragHandle.NONE) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .testTag("viewer_crop_overlay")
            .pointerInput(l, t, r, b, aspectLock) {
                detectDragGestures(
                    onDragStart = { pos ->
                        val w = containerSize.width.coerceAtLeast(1).toFloat()
                        val h = containerSize.height.coerceAtLeast(1).toFloat()
                        val lx = l * w; val rx = r * w; val ty = t * h; val by = b * h
                        val hit = 44f
                        dragHandle = when {
                            hypot(pos.x - lx, pos.y - ty) < hit -> CropDragHandle.TL
                            hypot(pos.x - rx, pos.y - ty) < hit -> CropDragHandle.TR
                            hypot(pos.x - lx, pos.y - by) < hit -> CropDragHandle.BL
                            hypot(pos.x - rx, pos.y - by) < hit -> CropDragHandle.BR
                            abs(pos.x - lx) < hit && pos.y in ty..by -> CropDragHandle.LEFT
                            abs(pos.x - rx) < hit && pos.y in ty..by -> CropDragHandle.RIGHT
                            abs(pos.y - ty) < hit && pos.x in lx..rx -> CropDragHandle.TOP
                            abs(pos.y - by) < hit && pos.x in lx..rx -> CropDragHandle.BOTTOM
                            pos.x in lx..rx && pos.y in ty..by -> CropDragHandle.MOVE
                            else -> CropDragHandle.NONE
                        }
                    },
                    onDragEnd = { dragHandle = CropDragHandle.NONE },
                    onDragCancel = { dragHandle = CropDragHandle.NONE }
                ) { change, dragAmount ->
                    if (dragHandle == CropDragHandle.NONE) return@detectDragGestures
                    change.consume()
                    val dx = dragAmount.x / containerSize.width.coerceAtLeast(1).toFloat()
                    val dy = dragAmount.y / containerSize.height.coerceAtLeast(1).toFloat()
                    var nl = l; var nt = t; var nr = r; var nb = b
                    when (dragHandle) {
                        CropDragHandle.LEFT -> nl += dx
                        CropDragHandle.RIGHT -> nr += dx
                        CropDragHandle.TOP -> nt += dy
                        CropDragHandle.BOTTOM -> nb += dy
                        CropDragHandle.TL -> { nl += dx; nt += dy }
                        CropDragHandle.TR -> { nr += dx; nt += dy }
                        CropDragHandle.BL -> { nl += dx; nb += dy }
                        CropDragHandle.BR -> { nr += dx; nb += dy }
                        CropDragHandle.MOVE -> {
                            val spanX = r - l
                            val spanY = b - t
                            nl = (l + dx).coerceIn(0f, 1f - spanX)
                            nr = nl + spanX
                            nt = (t + dy).coerceIn(0f, 1f - spanY)
                            nb = nt + spanY
                        }
                        CropDragHandle.NONE -> Unit
                    }
                    val bounds = ViewerInteractionManager.enforceCropBounds(nl, nt, nr, nb, aspectLock)
                    onUpdateCrop(bounds[0], bounds[1], bounds[2], bounds[3])
                }
            }
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val lx = l * size.width
            val rx = r * size.width
            val ty = t * size.height
            val by = b * size.height
            val cw = (rx - lx).coerceAtLeast(1f)
            val ch = (by - ty).coerceAtLeast(1f)
            val dim = Color.Black.copy(alpha = 0.58f)

            // Dimmed outside regions
            drawRect(dim, Offset(0f, 0f), Size(size.width, ty))
            drawRect(dim, Offset(0f, by), Size(size.width, (size.height - by).coerceAtLeast(0f)))
            drawRect(dim, Offset(0f, ty), Size(lx, ch))
            drawRect(dim, Offset(rx, ty), Size((size.width - rx).coerceAtLeast(0f), ch))

            // Rule of thirds inside crop box
            val gCol = Color.White.copy(alpha = 0.35f)
            drawLine(gCol, Offset(lx + cw / 3f, ty), Offset(lx + cw / 3f, by), 1f)
            drawLine(gCol, Offset(lx + cw * 2f / 3f, ty), Offset(lx + cw * 2f / 3f, by), 1f)
            drawLine(gCol, Offset(lx, ty + ch / 3f), Offset(rx, ty + ch / 3f), 1f)
            drawLine(gCol, Offset(lx, ty + ch * 2f / 3f), Offset(rx, ty + ch * 2f / 3f), 1f)

            // Crop frame
            drawRect(Color.White, Offset(lx, ty), Size(cw, ch), style = Stroke(2.dp.toPx()))
            // Corner brackets & midpoint bars
            val handleCol = RkNeonRed
            listOf(Offset(lx, ty), Offset(rx, ty), Offset(lx, by), Offset(rx, by)).forEach { pt ->
                drawCircle(handleCol, radius = 6.5.dp.toPx(), center = pt)
                drawCircle(Color.White, radius = 3.dp.toPx(), center = pt)
            }
            listOf(
                Offset((lx + rx) * 0.5f, ty),
                Offset((lx + rx) * 0.5f, by),
                Offset(lx, (ty + by) * 0.5f),
                Offset(rx, (ty + by) * 0.5f)
            ).forEach { pt ->
                drawCircle(Color.White, radius = 4.5.dp.toPx(), center = pt)
            }
        }

        // Aspect Ratio Lock & Reset bar
        Row(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 6.dp)
                .clip(RoundedCornerShape(999.dp))
                .background(Color(0xD80D0E12))
                .border(1.dp, RkBorder, RoundedCornerShape(999.dp))
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 8.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            listOf("Free", "16:9", "9:16", "1:1", "4:5").forEach { ratio ->
                val selected = aspectLock == ratio
                Text(
                    text = ratio,
                    color = if (selected) Color.White else RkTextSecondary,
                    fontSize = 10.sp,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(if (selected) RkNeonRed else Color.Transparent)
                        .clickable { onSelectAspect(ratio) }
                        .padding(horizontal = 7.dp, vertical = 2.dp)
                        .testTag("viewer_crop_aspect_$ratio")
                )
            }
            Text(
                text = "Reset",
                color = Color(0xFFFFB74D),
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .clickable(onClick = onResetCrop)
                    .padding(horizontal = 6.dp, vertical = 2.dp)
                    .testTag("viewer_crop_reset")
            )
        }
    }
}

@Composable
private fun EyedropperInteractiveLayer(
    title: String,
    accentColor: Color,
    containerSize: IntSize,
    previewZoom: Float,
    previewPan: Offset,
    sampledRgb: Triple<Float, Float, Float>?,
    cursorUv: Pair<Float, Float>?,
    onPickUv: (Float, Float) -> Unit,
    bottomQuickBar: @Composable () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .testTag("viewer_eyedropper_overlay")
            .pointerInput(previewZoom, previewPan) {
                detectTapGestures { pos ->
                    val (u, v) = ViewerInteractionManager.screenToVideoUv(
                        pos,
                        Size(containerSize.width.toFloat(), containerSize.height.toFloat()),
                        previewZoom,
                        previewPan
                    )
                    onPickUv(u, v)
                }
            }
            .pointerInput(previewZoom, previewPan) {
                detectDragGestures { change, _ ->
                    change.consume()
                    val (u, v) = ViewerInteractionManager.screenToVideoUv(
                        change.position,
                        Size(containerSize.width.toFloat(), containerSize.height.toFloat()),
                        previewZoom,
                        previewPan
                    )
                    onPickUv(u, v)
                }
            }
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val (u, v) = cursorUv ?: (0.5f to 0.5f)
            val pt = ViewerInteractionManager.videoUvToScreen(u, v, size, previewZoom, previewPan)
            val rPx = 14.dp.toPx()
            val swatchCol = sampledRgb?.let { Color(it.first.coerceIn(0f, 1f), it.second.coerceIn(0f, 1f), it.third.coerceIn(0f, 1f)) }
                ?: accentColor
            drawCircle(swatchCol.copy(alpha = 0.25f), radius = rPx, center = pt)
            drawCircle(accentColor, radius = rPx, center = pt, style = Stroke(2.dp.toPx()))
            drawLine(accentColor, Offset(pt.x - rPx - 6.dp.toPx(), pt.y), Offset(pt.x - 4.dp.toPx(), pt.y), 1.6.dp.toPx())
            drawLine(accentColor, Offset(pt.x + 4.dp.toPx(), pt.y), Offset(pt.x + rPx + 6.dp.toPx(), pt.y), 1.6.dp.toPx())
            drawLine(accentColor, Offset(pt.x, pt.y - rPx - 6.dp.toPx()), Offset(pt.x, pt.y - 4.dp.toPx()), 1.6.dp.toPx())
            drawLine(accentColor, Offset(pt.x, pt.y + 4.dp.toPx()), Offset(pt.x, pt.y + rPx + 6.dp.toPx()), 1.6.dp.toPx())
        }

        // Top mode banner with live sampled swatch
        Row(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 6.dp)
                .clip(RoundedCornerShape(999.dp))
                .background(Color(0xD80D0E12))
                .border(1.dp, accentColor.copy(alpha = 0.6f), RoundedCornerShape(999.dp))
                .padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            sampledRgb?.let { (r, g, b) ->
                Box(
                    modifier = Modifier
                        .size(12.dp)
                        .clip(CircleShape)
                        .background(Color(r.coerceIn(0f, 1f), g.coerceIn(0f, 1f), b.coerceIn(0f, 1f)))
                        .border(1.dp, Color.White, CircleShape)
                )
            }
            Text(title, color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
        }

        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(top = 34.dp, end = 8.dp)
        ) {
            bottomQuickBar()
        }
    }
}

@Composable
private fun QualifierQuickBar(
    mode: QualifierSelectionMode,
    showMatte: Boolean,
    onSelectMode: (QualifierSelectionMode) -> Unit,
    onToggleMatte: () -> Unit
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(Color(0xD8111319))
            .border(1.dp, RkBorder, RoundedCornerShape(10.dp))
            .padding(horizontal = 6.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        QualifierSelectionMode.entries.forEach { m ->
            val sel = mode == m
            Text(
                text = when (m) {
                    QualifierSelectionMode.REPLACE -> "Pick"
                    QualifierSelectionMode.ADD -> "+Add"
                    QualifierSelectionMode.SUBTRACT -> "-Sub"
                },
                color = if (sel) Color.White else RkTextSecondary,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(if (sel) Color(0xFF0097A7) else Color.Transparent)
                    .clickable { onSelectMode(m) }
                    .padding(horizontal = 6.dp, vertical = 3.dp)
            )
        }
        Text(
            text = if (showMatte) "Matte ON" else "Matte",
            color = if (showMatte) Color.Black else Color(0xFF80DEEA),
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier
                .clip(RoundedCornerShape(6.dp))
                .background(if (showMatte) Color(0xFF80DEEA) else Color.Transparent)
                .clickable(onClick = onToggleMatte)
                .padding(horizontal = 6.dp, vertical = 3.dp)
        )
    }
}

@Composable
private fun DeltaKeyerQuickBar(
    activePreset: String,
    showMatte: Boolean,
    onSelectPreset: (String) -> Unit,
    onToggleMatte: () -> Unit
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(Color(0xD8111319))
            .border(1.dp, RkBorder, RoundedCornerShape(10.dp))
            .padding(horizontal = 6.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        listOf("Green", "Blue", "Custom").forEach { preset ->
            val sel = activePreset.equals(preset, ignoreCase = true)
            Text(
                text = preset,
                color = if (sel) Color.Black else RkTextSecondary,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(
                        if (sel) {
                            when (preset) {
                                "Green" -> Color(0xFF00E676)
                                "Blue" -> Color(0xFF40C4FF)
                                else -> RkNeonRed
                            }
                        } else Color.Transparent
                    )
                    .clickable { onSelectPreset(preset) }
                    .padding(horizontal = 6.dp, vertical = 3.dp)
            )
        }
        Text(
            text = if (showMatte) "Matte ON" else "Matte",
            color = if (showMatte) Color.Black else Color(0xFFB9F6CA),
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier
                .clip(RoundedCornerShape(6.dp))
                .background(if (showMatte) Color(0xFFB9F6CA) else Color.Transparent)
                .clickable(onClick = onToggleMatte)
                .padding(horizontal = 6.dp, vertical = 3.dp)
        )
    }
}

@Composable
private fun MagicMaskBrushInteractiveLayer(
    viewerState: ViewerInteractionState,
    colorGrade: ColorGradeState,
    containerSize: IntSize,
    previewZoom: Float,
    previewPan: Offset,
    activeStrokePoints: MutableList<Float>,
    hoverUv: Pair<Float, Float>?,
    onSetForeground: (Boolean) -> Unit,
    onCommitStroke: (MaskBrushStroke) -> Unit,
    onAutoSegment: (String) -> Unit,
    onTrackMask: () -> Unit,
    onToggleInvert: () -> Unit,
    onClear: () -> Unit
) {
    val isFg = viewerState.brushIsForeground
    val brushRadius = viewerState.brushRadiusNorm

    Box(
        modifier = Modifier
            .fillMaxSize()
            .testTag("viewer_magic_mask_overlay")
            .pointerInput(isFg, brushRadius, previewZoom, previewPan) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    down.consume()
                    activeStrokePoints.clear()
                    val (u0, v0) = ViewerInteractionManager.screenToVideoUv(
                        down.position,
                        Size(containerSize.width.toFloat(), containerSize.height.toFloat()),
                        previewZoom,
                        previewPan
                    )
                    activeStrokePoints.add(u0)
                    activeStrokePoints.add(v0)

                    var pointerId = down.id
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == pointerId } ?: event.changes.firstOrNull()
                        if (change == null || !change.pressed) {
                            break
                        }
                        change.consume()
                        val (u, v) = ViewerInteractionManager.screenToVideoUv(
                            change.position,
                            Size(containerSize.width.toFloat(), containerSize.height.toFloat()),
                            previewZoom,
                            previewPan
                        )
                        val prevU = activeStrokePoints.getOrNull(activeStrokePoints.size - 2) ?: -1f
                        val prevV = activeStrokePoints.getOrNull(activeStrokePoints.size - 1) ?: -1f
                        if (hypot(u - prevU, v - prevV) > 0.008f) {
                            activeStrokePoints.add(u)
                            activeStrokePoints.add(v)
                        }
                    }

                    if (activeStrokePoints.size >= 2) {
                        val pts = mutableListOf<PowerWindowPoint>()
                        var idx = 0
                        while (idx + 1 < activeStrokePoints.size) {
                            pts.add(PowerWindowPoint(activeStrokePoints[idx], activeStrokePoints[idx + 1]))
                            idx += 2
                        }
                        onCommitStroke(
                            MaskBrushStroke(
                                isForeground = isFg,
                                radius = brushRadius,
                                points = pts
                            )
                        )
                    }
                    activeStrokePoints.clear()
                }
            }
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val strokeScale = minOf(size.width, size.height)
            // Committed strokes
            colorGrade.magicMask.strokes.forEach { st ->
                val col = if (st.isForeground) Color(0xFF00E676) else Color(0xFFFF1744)
                val wPx = (st.radius * strokeScale * 1.4f).coerceIn(4f, 46f)
                if (st.points.size == 1) {
                    val pt = ViewerInteractionManager.videoUvToScreen(st.points[0].x, st.points[0].y, size, previewZoom, previewPan)
                    drawCircle(col.copy(alpha = 0.72f), radius = wPx * 0.5f, center = pt)
                } else if (st.points.size >= 2) {
                    val path = Path()
                    val p0 = ViewerInteractionManager.videoUvToScreen(st.points[0].x, st.points[0].y, size, previewZoom, previewPan)
                    path.moveTo(p0.x, p0.y)
                    for (i in 1 until st.points.size) {
                        val p = ViewerInteractionManager.videoUvToScreen(st.points[i].x, st.points[i].y, size, previewZoom, previewPan)
                        path.lineTo(p.x, p.y)
                    }
                    drawPath(path, col.copy(alpha = 0.72f), style = Stroke(width = wPx))
                }
            }
            // Live in-progress stroke
            if (activeStrokePoints.size >= 2) {
                val col = if (isFg) Color(0xFF69F0AE) else Color(0xFFFF5252)
                val wPx = (brushRadius * strokeScale * 1.4f).coerceIn(4f, 46f)
                val path = Path()
                val p0 = ViewerInteractionManager.videoUvToScreen(activeStrokePoints[0], activeStrokePoints[1], size, previewZoom, previewPan)
                path.moveTo(p0.x, p0.y)
                var i = 2
                while (i + 1 < activeStrokePoints.size) {
                    val p = ViewerInteractionManager.videoUvToScreen(activeStrokePoints[i], activeStrokePoints[i + 1], size, previewZoom, previewPan)
                    path.lineTo(p.x, p.y)
                    i += 2
                }
                drawPath(path, col, style = Stroke(width = wPx))
            }
            // Brush cursor preview
            hoverUv?.let { (u, v) ->
                val pt = ViewerInteractionManager.videoUvToScreen(u, v, size, previewZoom, previewPan)
                val rPx = (brushRadius * strokeScale * 0.75f).coerceIn(6f, 48f)
                drawCircle(
                    color = if (isFg) Color(0xFF00E676) else Color(0xFFFF1744),
                    radius = rPx,
                    center = pt,
                    style = Stroke(width = 1.8.dp.toPx())
                )
            }
        }

        // Quick Magic Mask controls at top
        Row(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 6.dp)
                .clip(RoundedCornerShape(999.dp))
                .background(Color(0xDC0D0E12))
                .border(1.dp, RkNeonRed.copy(alpha = 0.5f), RoundedCornerShape(999.dp))
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 8.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            MiniPill("FG +", isFg, Color(0xFF00C853), "mm_fg_btn") { onSetForeground(true) }
            MiniPill("BG -", !isFg, Color(0xFFD50000), "mm_bg_btn") { onSetForeground(false) }
            MiniPill("Person", colorGrade.magicMask.targetMode == "Person", Color(0xFF7C4DFF), "mm_person_btn") { onAutoSegment("Person") }
            MiniPill("Object", colorGrade.magicMask.targetMode == "Object", Color(0xFF2979FF), "mm_object_btn") { onAutoSegment("Object") }
            MiniPill("Track", colorGrade.magicMask.trackingEnabled, Color(0xFFFFAB00), "mm_track_btn") { onTrackMask() }
            MiniPill("Invert", colorGrade.magicMask.invert, Color(0xFFE040FB), "mm_invert_btn") { onToggleInvert() }
            Text(
                text = "Clear",
                color = RkTextSecondary,
                fontSize = 10.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier
                    .clickable(onClick = onClear)
                    .padding(horizontal = 5.dp, vertical = 2.dp)
                    .testTag("mm_clear_btn")
            )
        }
    }
}

@Composable
private fun PowerWindowInteractiveLayer(
    pw: PowerWindowState,
    containerSize: IntSize,
    previewZoom: Float,
    previewPan: Offset,
    activeVertexIdx: Int,
    onActiveVertexChange: (Int) -> Unit,
    onUpdatePowerWindow: ((PowerWindowState) -> PowerWindowState) -> Unit
) {
    var handle by remember { mutableStateOf(PowerWindowDragHandle.NONE) }
    val pwType = runCatching { PowerWindowType.valueOf(pw.type) }.getOrDefault(PowerWindowType.CIRCLE)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .testTag("viewer_power_window_overlay")
            .pointerInput(pw, previewZoom, previewPan) {
                detectDragGestures(
                    onDragStart = { pos ->
                        val sz = Size(containerSize.width.toFloat(), containerSize.height.toFloat())
                        val center = ViewerInteractionManager.videoUvToScreen(pw.centerX, pw.centerY, sz, previewZoom, previewPan)
                        val rightPt = ViewerInteractionManager.videoUvToScreen(
                            (pw.centerX + pw.width * 0.5f).coerceIn(0f, 1f),
                            pw.centerY, sz, previewZoom, previewPan
                        )
                        val bottomPt = ViewerInteractionManager.videoUvToScreen(
                            pw.centerX,
                            (pw.centerY + pw.height * 0.5f).coerceIn(0f, 1f),
                            sz, previewZoom, previewPan
                        )
                        val rotPt = ViewerInteractionManager.videoUvToScreen(
                            pw.centerX,
                            (pw.centerY - pw.height * 0.5f - 0.08f).coerceIn(0.02f, 0.98f),
                            sz, previewZoom, previewPan
                        )
                        val featherPt = ViewerInteractionManager.videoUvToScreen(
                            (pw.centerX + pw.width * 0.5f + pw.feather * 0.25f).coerceIn(0f, 1f),
                            (pw.centerY + pw.height * 0.5f).coerceIn(0f, 1f),
                            sz, previewZoom, previewPan
                        )
                        // Check polygon vertices if Polygon mode
                        var matchedVert = -1
                        if (pwType == PowerWindowType.POLYGON || pwType == PowerWindowType.CUSTOM_MASK) {
                            pw.polygonPoints.forEachIndexed { idx, pt ->
                                val vp = ViewerInteractionManager.videoUvToScreen(pt.x, pt.y, sz, previewZoom, previewPan)
                                if (matchedVert < 0 && hypot(pos.x - vp.x, pos.y - vp.y) < 38f) {
                                    matchedVert = idx
                                }
                            }
                        }
                        onActiveVertexChange(matchedVert)
                        handle = when {
                            matchedVert >= 0 -> PowerWindowDragHandle.VERTEX
                            hypot(pos.x - rotPt.x, pos.y - rotPt.y) < 40f -> PowerWindowDragHandle.ROTATE
                            hypot(pos.x - featherPt.x, pos.y - featherPt.y) < 40f -> PowerWindowDragHandle.FEATHER
                            hypot(pos.x - rightPt.x, pos.y - rightPt.y) < 42f -> PowerWindowDragHandle.WIDTH
                            hypot(pos.x - bottomPt.x, pos.y - bottomPt.y) < 42f -> PowerWindowDragHandle.HEIGHT
                            hypot(pos.x - center.x, pos.y - center.y) < 120f -> PowerWindowDragHandle.CENTER
                            else -> PowerWindowDragHandle.CENTER
                        }
                    },
                    onDragEnd = {
                        handle = PowerWindowDragHandle.NONE
                        onActiveVertexChange(-1)
                    },
                    onDragCancel = {
                        handle = PowerWindowDragHandle.NONE
                        onActiveVertexChange(-1)
                    }
                ) { change, dragAmount ->
                    change.consume()
                    val w = (containerSize.width.coerceAtLeast(1) * previewZoom).coerceAtLeast(1f)
                    val h = (containerSize.height.coerceAtLeast(1) * previewZoom).coerceAtLeast(1f)
                    val du = dragAmount.x / w
                    val dv = dragAmount.y / h
                    onUpdatePowerWindow { cur ->
                        val activeType = if (cur.type == PowerWindowType.NONE.name) PowerWindowType.CIRCLE.name else cur.type
                        when (handle) {
                            PowerWindowDragHandle.CENTER -> cur.copy(
                                type = activeType,
                                centerX = (cur.centerX + du).coerceIn(0.05f, 0.95f),
                                centerY = (cur.centerY + dv).coerceIn(0.05f, 0.95f)
                            )
                            PowerWindowDragHandle.WIDTH -> cur.copy(
                                type = activeType,
                                width = (cur.width + du * 2f).coerceIn(0.08f, 1.4f)
                            )
                            PowerWindowDragHandle.HEIGHT -> cur.copy(
                                type = activeType,
                                height = (cur.height + dv * 2f).coerceIn(0.08f, 1.4f)
                            )
                            PowerWindowDragHandle.ROTATE -> cur.copy(
                                type = activeType,
                                rotationDeg = (cur.rotationDeg + dragAmount.x * 0.45f) % 360f
                            )
                            PowerWindowDragHandle.FEATHER -> cur.copy(
                                type = activeType,
                                feather = (cur.feather + (du + dv) * 0.8f).coerceIn(0.01f, 0.85f)
                            )
                            PowerWindowDragHandle.VERTEX -> {
                                val pts = cur.polygonPoints.toMutableList()
                                if (activeVertexIdx in pts.indices) {
                                    val old = pts[activeVertexIdx]
                                    pts[activeVertexIdx] = PowerWindowPoint(
                                        x = (old.x + du).coerceIn(0.02f, 0.98f),
                                        y = (old.y + dv).coerceIn(0.02f, 0.98f)
                                    )
                                }
                                cur.copy(type = activeType, polygonPoints = pts)
                            }
                            PowerWindowDragHandle.NONE -> cur
                        }
                    }
                }
            }
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val c = ViewerInteractionManager.videoUvToScreen(pw.centerX, pw.centerY, size, previewZoom, previewPan)
            val hw = (pw.width * 0.5f * size.width * previewZoom).coerceAtLeast(18f)
            val hh = (pw.height * 0.5f * size.height * previewZoom).coerceAtLeast(18f)
            val fPx = (pw.feather * minOf(size.width, size.height) * 0.18f).coerceAtLeast(4f)
            val col = Color(0xFFFFD54F)
            val featherDash = Stroke(width = 1.4.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f)))

            when (pwType) {
                PowerWindowType.RECTANGLE -> {
                    drawRect(col, Offset(c.x - hw, c.y - hh), Size(hw * 2f, hh * 2f), style = Stroke(2.dp.toPx()))
                    drawRect(col.copy(alpha = 0.45f), Offset(c.x - hw - fPx, c.y - hh - fPx), Size((hw + fPx) * 2f, (hh + fPx) * 2f), style = featherDash)
                }
                PowerWindowType.LINEAR -> {
                    val rad = Math.toRadians(pw.rotationDeg.toDouble())
                    val dx = cos(rad).toFloat() * size.width * 0.4f
                    val dy = sin(rad).toFloat() * size.width * 0.4f
                    drawLine(col, Offset(c.x - dx, c.y - dy), Offset(c.x + dx, c.y + dy), 2.5.dp.toPx())
                    val nx = -sin(rad).toFloat() * fPx * 1.4f
                    val ny = cos(rad).toFloat() * fPx * 1.4f
                    drawLine(col.copy(alpha = 0.5f), Offset(c.x - dx + nx, c.y - dy + ny), Offset(c.x + dx + nx, c.y + dy + ny), 1.4.dp.toPx())
                }
                PowerWindowType.POLYGON, PowerWindowType.CUSTOM_MASK -> {
                    val pts = pw.polygonPoints
                    if (pts.size >= 3) {
                        val path = Path()
                        val p0 = ViewerInteractionManager.videoUvToScreen(pts[0].x, pts[0].y, size, previewZoom, previewPan)
                        path.moveTo(p0.x, p0.y)
                        for (i in 1 until pts.size) {
                            val p = ViewerInteractionManager.videoUvToScreen(pts[i].x, pts[i].y, size, previewZoom, previewPan)
                            path.lineTo(p.x, p.y)
                        }
                        path.close()
                        drawPath(path, col, style = Stroke(2.dp.toPx()))
                        pts.forEach { pt ->
                            val p = ViewerInteractionManager.videoUvToScreen(pt.x, pt.y, size, previewZoom, previewPan)
                            drawCircle(Color.White, radius = 5.5.dp.toPx(), center = p)
                            drawCircle(RkNeonRed, radius = 5.5.dp.toPx(), center = p, style = Stroke(1.8.dp.toPx()))
                        }
                    }
                }
                else -> {
                    drawOval(col, Offset(c.x - hw, c.y - hh), Size(hw * 2f, hh * 2f), style = Stroke(2.dp.toPx()))
                    drawOval(col.copy(alpha = 0.45f), Offset(c.x - hw - fPx, c.y - hh - fPx), Size((hw + fPx) * 2f, (hh + fPx) * 2f), style = featherDash)
                }
            }

            // Center, Width, Height, Rotation, Feather handles
            val rightPt = Offset(c.x + hw, c.y)
            val bottomPt = Offset(c.x, c.y + hh)
            val rotPt = Offset(c.x, (c.y - hh - 22.dp.toPx()).coerceAtLeast(16f))
            val featherPt = Offset(c.x + hw + fPx, c.y + hh)

            drawCircle(RkNeonRed, radius = 6.dp.toPx(), center = c)
            drawCircle(Color.White, radius = 5.5.dp.toPx(), center = rightPt)
            drawCircle(Color.White, radius = 5.5.dp.toPx(), center = bottomPt)
            drawLine(Color(0xFF4FC3F7), Offset(c.x, c.y - hh), rotPt, 1.5.dp.toPx())
            drawCircle(Color(0xFF4FC3F7), radius = 6.dp.toPx(), center = rotPt)
            drawCircle(Color(0xFFFFAB40), radius = 5.5.dp.toPx(), center = featherPt)
        }

        // Shape selector + Invert bar
        Row(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 6.dp)
                .clip(RoundedCornerShape(999.dp))
                .background(Color(0xDC0D0E12))
                .border(1.dp, Color(0xFFFFD54F).copy(alpha = 0.55f), RoundedCornerShape(999.dp))
                .padding(horizontal = 8.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            listOf(
                "Circle" to PowerWindowType.CIRCLE,
                "Rect" to PowerWindowType.RECTANGLE,
                "Grad" to PowerWindowType.LINEAR,
                "Poly" to PowerWindowType.POLYGON
            ).forEach { (label, t) ->
                MiniPill(label, pwType == t, Color(0xFFFFB300), "pw_shape_$label") {
                    onUpdatePowerWindow { it.copy(type = t.name) }
                }
            }
            MiniPill("Invert", pw.invert, RkNeonRed, "pw_invert_btn") {
                onUpdatePowerWindow { it.copy(invert = !it.invert) }
            }
        }
    }
}

@Composable
private fun TrackerInteractiveLayer(
    colorGrade: ColorGradeState,
    containerSize: IntSize,
    previewZoom: Float,
    previewPan: Offset,
    onUpdatePoint: (u: Float, v: Float) -> Unit,
    onRunTrack: () -> Unit
) {
    val tr = colorGrade.tracker
    Box(
        modifier = Modifier
            .fillMaxSize()
            .testTag("viewer_tracker_overlay")
            .pointerInput(previewZoom, previewPan) {
                detectDragGestures { change, _ ->
                    change.consume()
                    val (u, v) = ViewerInteractionManager.screenToVideoUv(
                        change.position,
                        Size(containerSize.width.toFloat(), containerSize.height.toFloat()),
                        previewZoom,
                        previewPan
                    )
                    onUpdatePoint(u, v)
                }
            }
            .pointerInput(previewZoom, previewPan) {
                detectTapGestures { pos ->
                    val (u, v) = ViewerInteractionManager.screenToVideoUv(
                        pos,
                        Size(containerSize.width.toFloat(), containerSize.height.toFloat()),
                        previewZoom,
                        previewPan
                    )
                    onUpdatePoint(u, v)
                }
            }
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            // Draw tracked motion path if available
            if (tr.keyframes.size >= 2) {
                val path = Path()
                tr.keyframes.forEachIndexed { i, kf ->
                    val pt = ViewerInteractionManager.videoUvToScreen(kf.centerX, kf.centerY, size, previewZoom, previewPan)
                    if (i == 0) path.moveTo(pt.x, pt.y) else path.lineTo(pt.x, pt.y)
                    drawCircle(Color(0xFF40C4FF), radius = 3.dp.toPx(), center = pt)
                }
                drawPath(path, Color(0xFF40C4FF).copy(alpha = 0.8f), style = Stroke(2.dp.toPx()))
            }

            // Target tracker box + search window
            val pt = ViewerInteractionManager.videoUvToScreen(tr.anchorU, tr.anchorV, size, previewZoom, previewPan)
            val boxW = (tr.boxRadius * 2f * size.width * previewZoom).coerceIn(28f, 120f)
            val boxH = (tr.boxRadius * 2f * size.height * previewZoom).coerceIn(28f, 120f)
            val col = Color(0xFF00E5FF)
            drawRect(col, Offset(pt.x - boxW * 0.5f, pt.y - boxH * 0.5f), Size(boxW, boxH), style = Stroke(2.dp.toPx()))
            drawRect(
                col.copy(alpha = 0.35f),
                Offset(pt.x - boxW * 0.85f, pt.y - boxH * 0.85f),
                Size(boxW * 1.7f, boxH * 1.7f),
                style = Stroke(1.2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f)))
            )
            drawLine(col, Offset(pt.x - 10.dp.toPx(), pt.y), Offset(pt.x + 10.dp.toPx(), pt.y), 1.6.dp.toPx())
            drawLine(col, Offset(pt.x, pt.y - 10.dp.toPx()), Offset(pt.x, pt.y + 10.dp.toPx()), 1.6.dp.toPx())
        }

        Row(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 6.dp)
                .clip(RoundedCornerShape(999.dp))
                .background(Color(0xDC0D0E12))
                .border(1.dp, Color(0xFF00E5FF).copy(alpha = 0.55f), RoundedCornerShape(999.dp))
                .padding(horizontal = 10.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "TRACKER  (${(tr.anchorU * 100).roundToInt()}%, ${(tr.anchorV * 100).roundToInt()}%) • ${tr.keyframes.size} pts",
                color = Color.White,
                fontSize = 10.sp,
                fontWeight = FontWeight.SemiBold
            )
            MiniPill(if (tr.isTracking) "Tracking..." else "Track Forward", true, Color(0xFF00B8D4), "viewer_run_track_btn") {
                onRunTrack()
            }
        }
    }
}

@Composable
private fun MiniPill(
    label: String,
    active: Boolean,
    activeColor: Color,
    tag: String,
    onClick: () -> Unit
) {
    Text(
        text = label,
        color = if (active) Color.White else RkTextSecondary,
        fontSize = 10.sp,
        fontWeight = FontWeight.Bold,
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(if (active) activeColor else Color(0xFF1E212B))
            .clickable(onClick = onClick)
            .padding(horizontal = 7.dp, vertical = 3.dp)
            .testTag(tag)
    )
}

/**
 * Compact, draggable Viewer Floating Toolbar anchored near the lower-left of the Preview Window.
 *
 * Includes all 10 required buttons:
 * 1. Crop
 * 2. Transform
 * 3. Select
 * 4. Magic Mask
 * 5. Qualifier
 * 6. Brush
 * 7. Power Window
 * 8. Tracker
 * 9. Effects
 * 10. Viewer Options
 *
 * Supports active tool highlight, tooltip indicator, long-press additional tool settings,
 * compact mode, hide/show toggle, and smooth dragging in both portrait and landscape layouts.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ViewerFloatingToolbar(
    viewerState: ViewerInteractionState,
    viewerManager: ViewerInteractionManager,
    onOpenEffectsLibrary: () -> Unit,
    onActivateModeWithAutoEnable: (ViewerToolMode) -> Unit,
    modifier: Modifier = Modifier
) {
    var settingsMenuForTool by remember { mutableStateOf<String?>(null) }
    var tooltipText by remember { mutableStateOf<String?>(null) }

    Box(
        modifier = modifier
            .offset {
                IntOffset(
                    viewerState.toolbarOffsetX.roundToInt(),
                    viewerState.toolbarOffsetY.roundToInt()
                )
            }
    ) {
        if (!viewerState.showToolbar) {
            // Minimal restore chip at lower-left when hidden
            Surface(
                color = Color(0xD812141A),
                shape = RoundedCornerShape(999.dp),
                border = BorderStroke(1.dp, RkNeonRed.copy(alpha = 0.6f)),
                modifier = Modifier
                    .clickable { viewerManager.toggleToolbarVisibility() }
                    .testTag("viewer_toolbar_show_btn")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(Icons.Rounded.Visibility, contentDescription = "Show Viewer Tools", tint = RkNeonRed, modifier = Modifier.size(14.dp))
                    Text("Tools", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                }
            }
            return@Box
        }

        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            // Long-press contextual settings popover (or Viewer Options)
            AnimatedVisibility(visible = settingsMenuForTool != null) {
                Surface(
                    color = Color(0xEC11131A),
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, RkNeonRed.copy(alpha = 0.45f)),
                    modifier = Modifier.widthIn(max = 260.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.widthIn(min = 190.dp)
                        ) {
                            Text(
                                text = settingsMenuForTool ?: "Tool Settings",
                                color = Color.White,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Done",
                                color = RkNeonRed,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.clickable { settingsMenuForTool = null }
                            )
                        }

                        when (settingsMenuForTool) {
                            "Viewer Options" -> {
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    MiniPill("Overlays", viewerState.showOverlays, RkNeonRed, "vo_overlays") {
                                        viewerManager.toggleOverlays()
                                    }
                                    MiniPill("Grid", viewerState.showGridGuides, Color(0xFF4FC3F7), "vo_grid") {
                                        viewerManager.toggleGridGuides()
                                    }
                                    MiniPill("Safe", viewerState.showSafeMargins, Color(0xFFFFD54F), "vo_safe") {
                                        viewerManager.toggleSafeMargins()
                                    }
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    MiniPill(
                                        if (viewerState.compactToolbar) "Expanded Bar" else "Compact Bar",
                                        viewerState.compactToolbar,
                                        Color(0xFF7C4DFF),
                                        "vo_compact"
                                    ) {
                                        viewerManager.toggleCompactToolbar()
                                    }
                                    MiniPill("Reset Pos", false, RkPanel, "vo_reset_pos") {
                                        viewerManager.resetToolbarPosition()
                                    }
                                    MiniPill("Hide Bar", false, Color(0xFF424242), "vo_hide_bar") {
                                        settingsMenuForTool = null
                                        viewerManager.toggleToolbarVisibility()
                                    }
                                }
                            }
                            "Magic Mask", "Brush" -> {
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    MiniPill("FG (+)", viewerState.brushIsForeground, Color(0xFF00C853), "ts_fg") {
                                        viewerManager.setBrushForeground(true)
                                    }
                                    MiniPill("BG (-)", !viewerState.brushIsForeground, Color(0xFFD50000), "ts_bg") {
                                        viewerManager.setBrushForeground(false)
                                    }
                                }
                                Text(
                                    text = "Brush Size: ${(viewerState.brushRadiusNorm * 1000).roundToInt()}px",
                                    color = RkTextSecondary,
                                    fontSize = 10.sp
                                )
                                Slider(
                                    value = viewerState.brushRadiusNorm,
                                    onValueChange = { viewerManager.setBrushRadius(it) },
                                    valueRange = 0.015f..0.14f,
                                    colors = SliderDefaults.colors(thumbColor = RkNeonRed, activeTrackColor = RkNeonRed),
                                    modifier = Modifier.height(22.dp)
                                )
                            }
                            "Crop" -> {
                                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    listOf("Free", "16:9", "9:16", "1:1", "4:5").forEach { r ->
                                        MiniPill(r, viewerState.cropAspectLock == r, RkNeonRed, "ts_crop_$r") {
                                            viewerManager.setCropAspectLock(r)
                                        }
                                    }
                                }
                            }
                            else -> {
                                Text(
                                    text = "Active Mode: ${viewerState.activeMode.label}. Tap or drag directly on preview.",
                                    color = RkTextSecondary,
                                    fontSize = 10.sp
                                )
                            }
                        }
                    }
                }
            }

            // Tooltip indicator strip
            if (tooltipText != null || viewerState.activeMode != ViewerToolMode.SELECT) {
                Surface(
                    color = Color(0xCC0D0E12),
                    shape = RoundedCornerShape(6.dp),
                    border = BorderStroke(1.dp, RkBorder)
                ) {
                    Text(
                        text = tooltipText ?: "${viewerState.activeMode.label}${if (viewerState.activeNodeLabel.isNotBlank()) " • ${viewerState.activeNodeLabel}" else ""}",
                        color = RkTextPrimary,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                    )
                }
            }

            // Main Draggable Floating Toolbar Strip
            Surface(
                color = Color(0xDD0F1117),
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f)),
                shadowElevation = 6.dp
            ) {
                Row(
                    modifier = Modifier
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 4.dp, vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    // Drag handle
                    Box(
                        modifier = Modifier
                            .size(width = 18.dp, height = 32.dp)
                            .pointerInput(Unit) {
                                detectDragGestures { change, dragAmount ->
                                    change.consume()
                                    viewerManager.dragToolbar(dragAmount.x, dragAmount.y)
                                }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DragIndicator,
                            contentDescription = "Drag Viewer Toolbar",
                            tint = RkTextSecondary,
                            modifier = Modifier.size(14.dp)
                        )
                    }

                    val buttons = listOf(
                        ToolbarActionSpec("Crop", Icons.Rounded.Crop, ViewerToolMode.CROP, "viewer_tool_crop"),
                        ToolbarActionSpec("Transform", Icons.Rounded.OpenWith, ViewerToolMode.TRANSFORM, "viewer_tool_transform"),
                        ToolbarActionSpec("Select", Icons.Rounded.NearMe, ViewerToolMode.SELECT, "viewer_tool_select"),
                        ToolbarActionSpec("Magic Mask", Icons.Rounded.AutoFixHigh, ViewerToolMode.MAGIC_MASK, "viewer_tool_magic_mask"),
                        ToolbarActionSpec("Qualifier", Icons.Rounded.Colorize, ViewerToolMode.QUALIFIER, "viewer_tool_qualifier"),
                        ToolbarActionSpec("Brush", Icons.Rounded.Brush, ViewerToolMode.BRUSH_MASK, "viewer_tool_brush"),
                        ToolbarActionSpec("Power Window", Icons.Rounded.FilterTiltShift, ViewerToolMode.POWER_WINDOW, "viewer_tool_power_window"),
                        ToolbarActionSpec("Tracker", Icons.Rounded.CenterFocusStrong, ViewerToolMode.TRACKER, "viewer_tool_tracker")
                    )

                    buttons.forEach { btn ->
                        val isActive = viewerState.activeMode == btn.mode
                        ViewerToolbarButton(
                            label = btn.label,
                            icon = btn.icon,
                            active = isActive,
                            compact = viewerState.compactToolbar,
                            testTag = btn.tag,
                            onClick = {
                                tooltipText = btn.label
                                onActivateModeWithAutoEnable(btn.mode)
                            },
                            onLongClick = {
                                tooltipText = "${btn.label} Settings"
                                settingsMenuForTool = btn.label
                            }
                        )
                    }

                    // 9. Effects Button
                    ViewerToolbarButton(
                        label = "Effects",
                        icon = Icons.Rounded.Tune,
                        active = false,
                        compact = viewerState.compactToolbar,
                        testTag = "viewer_tool_effects",
                        onClick = {
                            tooltipText = "Open Effects & Inspector"
                            onOpenEffectsLibrary()
                        },
                        onLongClick = {
                            onOpenEffectsLibrary()
                        }
                    )

                    // 10. Viewer Options Button
                    ViewerToolbarButton(
                        label = "Options",
                        icon = Icons.Rounded.GridOn,
                        active = settingsMenuForTool == "Viewer Options" || viewerState.showGridGuides || viewerState.showSafeMargins,
                        compact = viewerState.compactToolbar,
                        testTag = "viewer_tool_options",
                        onClick = {
                            settingsMenuForTool = if (settingsMenuForTool == "Viewer Options") null else "Viewer Options"
                        },
                        onLongClick = {
                            viewerManager.toggleOverlays()
                            tooltipText = if (viewerState.showOverlays) "Overlays Hidden" else "Overlays Shown"
                        }
                    )

                    // Quick Hide button
                    Box(
                        modifier = Modifier
                            .size(26.dp)
                            .clip(RoundedCornerShape(7.dp))
                            .clickable { viewerManager.toggleToolbarVisibility() }
                            .testTag("viewer_toolbar_hide_btn"),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.VisibilityOff,
                            contentDescription = "Hide Viewer Toolbar",
                            tint = RkTextSecondary,
                            modifier = Modifier.size(13.dp)
                        )
                    }
                }
            }
        }
    }
}

private data class ToolbarActionSpec(
    val label: String,
    val icon: ImageVector,
    val mode: ViewerToolMode,
    val tag: String
)

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ViewerToolbarButton(
    label: String,
    icon: ImageVector,
    active: Boolean,
    compact: Boolean,
    testTag: String,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(if (active) RkNeonRed else Color.Transparent)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(horizontal = if (compact) 6.dp else 7.dp, vertical = 4.dp)
            .testTag(testTag),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = if (active) Color.White else RkTextPrimary.copy(alpha = 0.85f),
            modifier = Modifier.size(if (compact) 15.dp else 16.dp)
        )
        if (!compact) {
            Text(
                text = label.substringBefore(" "),
                color = if (active) Color.White else RkTextSecondary,
                fontSize = 8.sp,
                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                maxLines = 1
            )
        }
    }
}
