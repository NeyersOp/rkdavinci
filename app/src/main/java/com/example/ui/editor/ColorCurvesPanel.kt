package com.example.ui.editor

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.media.CurveInterpolator
import com.example.model.ColorGradeState
import com.example.model.CurveChannelType
import com.example.model.CurvePoint
import com.example.model.CurvesState
import com.example.ui.components.NeonGlassPanel
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.RkBackground
import com.example.ui.theme.RkBorder
import com.example.ui.theme.RkDeepRedGlow
import com.example.ui.theme.RkNeonRed
import com.example.ui.theme.RkSoftRed
import com.example.ui.theme.RkTextPrimary
import com.example.ui.theme.RkTextSecondary
import com.example.viewmodel.EditorViewModel
import kotlin.math.hypot

/**
 * Interactive multi-point spline Curves Editor supporting all 9 professional grading curves:
 * Master RGB, Red, Green, Blue, Hue vs Hue, Hue vs Sat, Hue vs Lum, Lum vs Sat, Lum vs Hue.
 *
 * Touch interactions:
 * - Tap anywhere on curve canvas to add a new control point
 * - Drag any control point smoothly (real-time preview + scopes update)
 * - Select a point and tap "Delete Point" to remove it
 * - Reset active curve or Reset all curves
 */
@Composable
fun ColorCurvesEditorSection(
    grade: ColorGradeState,
    viewModel: EditorViewModel
) {
    var activeChannel by remember { mutableStateOf(CurveChannelType.MASTER_RGB) }
    var selectedPointIdx by remember(activeChannel) { mutableIntStateOf(-1) }

    val points = grade.curves.pointsFor(activeChannel)
    val compiledLut = remember(points, activeChannel) {
        CurveInterpolator.compileLut256(points, activeChannel.isDeltaCurve)
    }

    val curveColor = when (activeChannel) {
        CurveChannelType.MASTER_RGB -> Color.White
        CurveChannelType.RED -> Color(0xFFFF4D5A)
        CurveChannelType.GREEN -> Color(0xFF4ADE80)
        CurveChannelType.BLUE -> Color(0xFF60A5FA)
        CurveChannelType.HUE_VS_HUE -> Color(0xFFE879F9)
        CurveChannelType.HUE_VS_SAT -> Color(0xFFFBBF24)
        CurveChannelType.HUE_VS_LUM -> Color(0xFF38BDF8)
        CurveChannelType.LUM_VS_SAT -> Color(0xFFFB923C)
        CurveChannelType.LUM_VS_HUE -> Color(0xFFA78BFA)
    }

    fun commitPoints(next: List<CurvePoint>) {
        viewModel.updateActiveColorGrade { g ->
            g.copy(curves = g.curves.withPoints(activeChannel, next))
        }
    }

    fun scrubPoints(next: List<CurvePoint>) {
        viewModel.scrubActiveColorGrade { g ->
            g.copy(curves = g.curves.withPoints(activeChannel, next))
        }
    }

    val latestPoints by rememberUpdatedState(points)

    NeonGlassPanel(glowActive = false) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Spline Curves Editor", style = MaterialTheme.typography.titleSmall, color = RkTextPrimary)
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(
                        onClick = {
                            selectedPointIdx = -1
                            viewModel.updateActiveColorGrade { it.copy(curves = it.curves.resetChannel(activeChannel)) }
                        },
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                        modifier = Modifier.testTag("curves_reset_channel")
                    ) {
                        Text("Reset ${activeChannel.shortLabel}", fontSize = 11.sp, color = RkSoftRed)
                    }
                    TextButton(
                        onClick = {
                            selectedPointIdx = -1
                            viewModel.updateActiveColorGrade {
                                it.copy(
                                    curveLuma = 0f,
                                    curveRed = 0f,
                                    curveGreen = 0f,
                                    curveBlue = 0f,
                                    hueShift = 0f,
                                    hueSatBoost = 0f,
                                    hueLumBoost = 0f,
                                    lumVsSat = 0f,
                                    satVsSat = 0f,
                                    curves = CurvesState()
                                )
                            }
                        },
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                        modifier = Modifier.testTag("curves_reset_all")
                    ) {
                        Text("Reset All", fontSize = 11.sp, color = RkTextSecondary)
                    }
                }
            }

            // All 9 Curve Channel Selector Chips
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                CurveChannelType.entries.forEach { channel ->
                    FilterChip(
                        selected = activeChannel == channel,
                        onClick = { activeChannel = channel },
                        label = { Text(channel.shortLabel, fontSize = 11.sp) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = RkDeepRedGlow,
                            selectedLabelColor = RkTextPrimary,
                            containerColor = RkBackground,
                            labelColor = RkTextSecondary
                        ),
                        modifier = Modifier.testTag("curve_tab_${channel.name.lowercase()}")
                    )
                }
            }

            Text(
                text = "${activeChannel.label} • Tap to add point, drag to shape (${points.size} pts)",
                style = MaterialTheme.typography.labelSmall,
                color = RkTextSecondary
            )

            // Interactive Spline Canvas
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = RkBackground,
                border = BorderStroke(1.dp, RkBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                var draggingIdx by remember(activeChannel) { mutableIntStateOf(-1) }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(185.dp)
                        .padding(10.dp)
                        .testTag("curves_interactive_canvas")
                        .pointerInput(activeChannel) {
                            detectTapGestures { offset ->
                                val curPts = latestPoints
                                val nx = (offset.x / size.width.coerceAtLeast(1)).coerceIn(0.02f, 0.98f)
                                val ny = (1f - offset.y / size.height.coerceAtLeast(1)).coerceIn(0f, 1f)
                                val nearest = curPts.indices.minByOrNull { idx ->
                                    val px = curPts[idx].x * size.width
                                    val py = (1f - curPts[idx].y) * size.height
                                    hypot(px - offset.x, py - offset.y)
                                }
                                val hitDist = nearest?.let { idx ->
                                    hypot(curPts[idx].x * size.width - offset.x, (1f - curPts[idx].y) * size.height - offset.y)
                                } ?: Float.MAX_VALUE

                                if (nearest != null && hitDist < 34f) {
                                    selectedPointIdx = nearest
                                } else {
                                    val updated = (curPts + CurvePoint(nx, ny)).sortedBy { it.x }
                                    selectedPointIdx = updated.indexOfFirst { it.x == nx && it.y == ny }
                                    commitPoints(updated)
                                }
                            }
                        }
                        .pointerInput(activeChannel) {
                            detectDragGestures(
                                onDragStart = { offset ->
                                    val curPts = latestPoints
                                    val nearest = curPts.indices.minByOrNull { idx ->
                                        val px = curPts[idx].x * size.width
                                        val py = (1f - curPts[idx].y) * size.height
                                        hypot(px - offset.x, py - offset.y)
                                    }
                                    val hitDist = nearest?.let { idx ->
                                        hypot(curPts[idx].x * size.width - offset.x, (1f - curPts[idx].y) * size.height - offset.y)
                                    } ?: Float.MAX_VALUE
                                    if (nearest != null && hitDist < 48f) {
                                        draggingIdx = nearest
                                        selectedPointIdx = nearest
                                        viewModel.beginInteractiveGrade()
                                    } else {
                                        draggingIdx = -1
                                    }
                                },
                                onDragEnd = {
                                    draggingIdx = -1
                                    viewModel.commitInteractiveGrade()
                                },
                                onDragCancel = {
                                    draggingIdx = -1
                                    viewModel.commitInteractiveGrade()
                                },
                                onDrag = { change, _ ->
                                    val curPts = latestPoints
                                    if (draggingIdx in curPts.indices) {
                                        change.consume()
                                        val rawX = (change.position.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                                        val rawY = (1f - change.position.y / size.height.coerceAtLeast(1)).coerceIn(0f, 1f)
                                        val mutable = curPts.toMutableList()
                                        val clampedX = when (draggingIdx) {
                                            0 -> 0f
                                            mutable.lastIndex -> 1f
                                            else -> rawX.coerceIn(mutable[draggingIdx - 1].x + 0.02f, mutable[draggingIdx + 1].x - 0.02f)
                                        }
                                        mutable[draggingIdx] = CurvePoint(clampedX, rawY)
                                        scrubPoints(mutable)
                                    }
                                }
                            )
                        }
                ) {
                    Canvas(modifier = Modifier.matchParentSize()) {
                        val w = size.width
                        val h = size.height

                        // Subtle Hue spectrum strip at bottom for Hue-based curves
                        if (activeChannel == CurveChannelType.HUE_VS_HUE ||
                            activeChannel == CurveChannelType.HUE_VS_SAT ||
                            activeChannel == CurveChannelType.HUE_VS_LUM
                        ) {
                            drawRect(
                                brush = Brush.horizontalGradient(
                                    listOf(
                                        Color(0xFFFF1744), Color(0xFFFFEA00), Color(0xFF00E676),
                                        Color(0xFF00E5FF), Color(0xFF2979FF), Color(0xFFD500F9), Color(0xFFFF1744)
                                    )
                                ),
                                topLeft = Offset(0f, h - 8f),
                                size = androidx.compose.ui.geometry.Size(w, 8f),
                                alpha = 0.7f
                            )
                        }

                        // 4x4 Grid
                        for (i in 1..3) {
                            val gx = w * (i / 4f)
                            val gy = h * (i / 4f)
                            drawLine(RkBorder.copy(0.55f), Offset(gx, 0f), Offset(gx, h), 1f)
                            drawLine(RkBorder.copy(0.55f), Offset(0f, gy), Offset(w, gy), 1f)
                        }

                        // Reference baseline (diagonal for RGB, center line for Delta curves)
                        if (activeChannel.isDeltaCurve) {
                            drawLine(Color.White.copy(0.28f), Offset(0f, h * 0.5f), Offset(w, h * 0.5f), 1.2f)
                        } else {
                            drawLine(Color.White.copy(0.25f), Offset(0f, h), Offset(w, 0f), 1.2f)
                        }

                        // Smooth Monotone Spline path from compiled 256-sample LUT
                        val path = Path()
                        for (i in 0 until 256 step 2) {
                            val x = (i / 255f) * w
                            val y = (1f - compiledLut[i]) * h
                            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                        }
                        path.lineTo(w, (1f - compiledLut[255]) * h)
                        drawPath(path, color = curveColor, style = Stroke(width = 2.8f))

                        // Control Points
                        points.forEachIndexed { idx, pt ->
                            val cx = pt.x * w
                            val cy = (1f - pt.y) * h
                            val isSel = idx == selectedPointIdx
                            drawCircle(
                                color = if (isSel) RkNeonRed else curveColor,
                                radius = if (isSel) 8.5f else 6.5f,
                                center = Offset(cx, cy)
                            )
                            drawCircle(
                                color = Color.Black,
                                radius = 3f,
                                center = Offset(cx, cy)
                            )
                        }
                    }
                }
            }

            // Quick presets & Delete Selected Point row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    if (!activeChannel.isDeltaCurve) {
                        OutlinedButton(
                            onClick = {
                                commitPoints(
                                    listOf(
                                        CurvePoint(0f, 0f),
                                        CurvePoint(0.25f, 0.19f),
                                        CurvePoint(0.50f, 0.50f),
                                        CurvePoint(0.75f, 0.81f),
                                        CurvePoint(1f, 1f)
                                    )
                                )
                            },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                            border = BorderStroke(1.dp, RkBorder)
                        ) {
                            Text("S-Curve", fontSize = 10.sp, color = RkTextPrimary)
                        }
                        OutlinedButton(
                            onClick = {
                                commitPoints(
                                    listOf(
                                        CurvePoint(0f, 0.08f),
                                        CurvePoint(0.30f, 0.30f),
                                        CurvePoint(0.70f, 0.72f),
                                        CurvePoint(1f, 0.94f)
                                    )
                                )
                            },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                            border = BorderStroke(1.dp, RkBorder)
                        ) {
                            Text("Fade Film", fontSize = 10.sp, color = RkTextPrimary)
                        }
                    } else {
                        val ptText = if (selectedPointIdx in points.indices) {
                            val p = points[selectedPointIdx]
                            "Pt #${selectedPointIdx + 1}: x=${"%.2f".format(p.x)} y=${"%+.2f".format(p.y - 0.5f)}"
                        } else "Select a point to inspect"
                        Text(ptText, fontSize = 10.sp, fontFamily = JetBrainsMonoFontFamily, color = RkTextSecondary)
                    }
                }

                val canDelete = selectedPointIdx > 0 && selectedPointIdx < points.lastIndex
                OutlinedButton(
                    onClick = {
                        if (canDelete) {
                            val next = points.toMutableList().apply { removeAt(selectedPointIdx) }
                            selectedPointIdx = -1
                            commitPoints(next)
                        }
                    },
                    enabled = canDelete,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                    border = BorderStroke(1.dp, if (canDelete) RkNeonRed else RkBorder),
                    modifier = Modifier.testTag("curves_delete_point")
                ) {
                    Text("Delete Pt", fontSize = 10.sp, color = if (canDelete) RkSoftRed else RkTextSecondary)
                }
            }
        }
    }
}
