package com.example.ui.editor

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Diamond
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.media.ColorAndScopeEngine
import com.example.model.EasingType
import com.example.model.Keyframe
import com.example.model.TimelineClip
import com.example.ui.components.RkLabeledSlider
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.RkBackground
import com.example.ui.theme.RkBorder
import com.example.ui.theme.RkDeepRedGlow
import com.example.ui.theme.RkNeonRed
import com.example.ui.theme.RkPanelElevated
import com.example.ui.theme.RkPrimaryRed
import com.example.ui.theme.RkProGold
import com.example.ui.theme.RkSoftRed
import com.example.ui.theme.RkTextPrimary
import com.example.ui.theme.RkTextSecondary
import com.example.viewmodel.EditorViewModel
import kotlin.math.hypot

private enum class KeyframePropertyGroup(val label: String) {
    TRANSFORM("Transform"),
    AUDIO_SPEED("Audio & Speed"),
    FX_COLOR("FX & Color")
}

@Composable
fun KeyframeGraphPanel(
    selectedClip: TimelineClip?,
    playheadMs: Long,
    viewModel: EditorViewModel,
    onClose: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val selectedKeyframeId by viewModel.selectedKeyframeId.collectAsStateWithLifecycle()
    var activeGroup by remember { mutableStateOf(KeyframePropertyGroup.TRANSFORM) }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(Icons.Filled.Diamond, contentDescription = null, tint = RkProGold, modifier = Modifier.size(18.dp))
                Column {
                    Text("Keyframe & Curve Graph Editor", style = MaterialTheme.typography.titleSmall, color = RkTextPrimary)
                    Text(
                        selectedClip?.let { "${it.title} • ${it.keyframes.size} keyframes" } ?: "Select a clip to animate",
                        style = MaterialTheme.typography.labelSmall,
                        color = RkTextSecondary
                    )
                }
            }
            if (onClose != null) {
                IconButton(onClick = onClose, modifier = Modifier.size(34.dp)) {
                    Icon(Icons.Filled.Close, contentDescription = "Close Keyframe Editor", tint = RkTextSecondary, modifier = Modifier.size(18.dp))
                }
            }
        }

        if (selectedClip == null) {
            Text(
                "Tap any clip on the timeline to add Position, Scale, Rotation, Opacity, Volume, Speed, and Effect Intensity keyframes.",
                style = MaterialTheme.typography.bodySmall,
                color = RkTextSecondary
            )
            return
        }

        val sortedKfs = remember(selectedClip.keyframes) { selectedClip.keyframes.sortedBy { it.timeMs } }
        val activeKf = sortedKfs.firstOrNull { it.id == selectedKeyframeId } ?: sortedKfs.lastOrNull()

        // Action Buttons Row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Button(
                onClick = { viewModel.addOrUpdateKeyframeOnSelectedClip() },
                colors = ButtonDefaults.buttonColors(containerColor = RkPrimaryRed),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                modifier = Modifier
                    .weight(1f)
                    .testTag("keyframe_add_button")
            ) {
                Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(14.dp))
                Spacer(Modifier.width(4.dp))
                Text("Set KF", fontSize = 11.sp)
            }
            OutlinedButton(
                onClick = { viewModel.copySelectedKeyframe() },
                enabled = activeKf != null,
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                border = BorderStroke(1.dp, RkBorder)
            ) {
                Icon(Icons.Filled.ContentCopy, contentDescription = "Copy Keyframe", modifier = Modifier.size(14.dp))
            }
            OutlinedButton(
                onClick = { viewModel.pasteKeyframeAtPlayhead() },
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                border = BorderStroke(1.dp, RkBorder)
            ) {
                Icon(Icons.Filled.ContentPaste, contentDescription = "Paste Keyframe", modifier = Modifier.size(14.dp))
            }
            OutlinedButton(
                onClick = { activeKf?.let { viewModel.removeKeyframeFromSelectedClip(it.id) } },
                enabled = activeKf != null,
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                border = BorderStroke(1.dp, RkSoftRed.copy(0.5f))
            ) {
                Icon(Icons.Filled.Delete, contentDescription = "Delete Keyframe", tint = RkSoftRed, modifier = Modifier.size(14.dp))
            }
        }

        // Keyframe Diamond Selector Strip
        if (sortedKfs.isNotEmpty()) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(sortedKfs, key = { it.id }) { kf ->
                    val isSel = kf.id == activeKf?.id
                    Surface(
                        onClick = {
                            viewModel.selectKeyframe(kf.id)
                            viewModel.seekTo(selectedClip.startMs + kf.timeMs)
                        },
                        shape = RoundedCornerShape(8.dp),
                        color = if (isSel) RkDeepRedGlow else RkPanelElevated,
                        border = BorderStroke(1.dp, if (isSel) RkProGold else RkBorder)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(Icons.Filled.Diamond, contentDescription = null, tint = RkProGold, modifier = Modifier.size(12.dp))
                            Text(
                                "${"%.2f".format(kf.timeMs / 1000f)}s",
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 11.sp,
                                color = RkTextPrimary
                            )
                        }
                    }
                }
            }
        }

        if (activeKf != null) {
            val currentEasing = runCatching { EasingType.valueOf(activeKf.easing) }.getOrDefault(EasingType.EASE_IN_OUT)

            // Interactive Cubic Bezier Curve Graph Canvas
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = RkBackground,
                border = BorderStroke(1.dp, RkBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "Easing Curve (${currentEasing.label})",
                            style = MaterialTheme.typography.labelSmall,
                            color = RkSoftRed,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            "P1(${"%.2f".format(activeKf.bezierX1)},${"%.2f".format(activeKf.bezierY1)}) P2(${"%.2f".format(activeKf.bezierX2)},${"%.2f".format(activeKf.bezierY2)})",
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 10.sp,
                            color = RkTextSecondary
                        )
                    }

                    BezierCurveCanvas(
                        keyframe = activeKf,
                        clip = selectedClip,
                        playheadMs = playheadMs,
                        onHandlesDragged = { x1, y1, x2, y2 ->
                            viewModel.setKeyframeEasing(activeKf.id, EasingType.CUBIC_BEZIER, x1, y1, x2, y2)
                        }
                    )

                    LazyRow(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        items(EasingType.entries) { easing ->
                            FilterChip(
                                selected = currentEasing == easing,
                                onClick = {
                                    val (x1, y1, x2, y2) = when (easing) {
                                        EasingType.LINEAR -> listOf(0.25f, 0.25f, 0.75f, 0.75f)
                                        EasingType.EASE_IN -> listOf(0.42f, 0f, 1f, 1f)
                                        EasingType.EASE_OUT -> listOf(0f, 0f, 0.58f, 1f)
                                        EasingType.EASE_IN_OUT -> listOf(0.42f, 0f, 0.58f, 1f)
                                        EasingType.CUBIC_BEZIER -> listOf(0.18f, 0.9f, 0.32f, 1.15f)
                                    }
                                    viewModel.setKeyframeEasing(activeKf.id, easing, x1, y1, x2, y2)
                                },
                                label = { Text(easing.label, style = MaterialTheme.typography.labelSmall) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = RkDeepRedGlow,
                                    selectedLabelColor = RkTextPrimary,
                                    containerColor = RkPanelElevated,
                                    labelColor = RkTextSecondary
                                )
                            )
                        }
                    }
                }
            }

            // Keyframe Time Nudge + Multi-Property Editor
            RkLabeledSlider(
                label = "Time Position",
                value = activeKf.timeMs.toFloat(),
                valueRange = 0f..selectedClip.durationMs.coerceAtLeast(200L).toFloat(),
                displayValue = "${"%.2f".format(activeKf.timeMs / 1000f)}s",
                onValueChange = { viewModel.moveKeyframeTime(activeKf.id, it.toLong()) }
            )

            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(KeyframePropertyGroup.entries) { group ->
                    FilterChip(
                        selected = activeGroup == group,
                        onClick = { activeGroup = group },
                        label = { Text(group.label, style = MaterialTheme.typography.labelSmall) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = RkDeepRedGlow,
                            selectedLabelColor = RkTextPrimary,
                            containerColor = RkPanelElevated,
                            labelColor = RkTextSecondary
                        )
                    )
                }
            }

            when (activeGroup) {
                KeyframePropertyGroup.TRANSFORM -> {
                    RkLabeledSlider("Pos X", activeKf.posX, -1f..1f, "${(activeKf.posX * 100).toInt()}%") { v ->
                        viewModel.updateKeyframeOnSelectedClip(activeKf.id) { it.copy(posX = v) }
                    }
                    RkLabeledSlider("Pos Y", activeKf.posY, -1f..1f, "${(activeKf.posY * 100).toInt()}%") { v ->
                        viewModel.updateKeyframeOnSelectedClip(activeKf.id) { it.copy(posY = v) }
                    }
                    RkLabeledSlider("Scale", activeKf.scale, 0.25f..3f, "${"%.2f".format(activeKf.scale)}x") { v ->
                        viewModel.updateKeyframeOnSelectedClip(activeKf.id) { it.copy(scale = v) }
                    }
                    RkLabeledSlider("Rotation", activeKf.rotationDeg, -180f..180f, "${activeKf.rotationDeg.toInt()}°") { v ->
                        viewModel.updateKeyframeOnSelectedClip(activeKf.id) { it.copy(rotationDeg = v) }
                    }
                    RkLabeledSlider("Opacity", activeKf.opacity, 0f..1f, "${(activeKf.opacity * 100).toInt()}%") { v ->
                        viewModel.updateKeyframeOnSelectedClip(activeKf.id) { it.copy(opacity = v) }
                    }
                }
                KeyframePropertyGroup.AUDIO_SPEED -> {
                    RkLabeledSlider("Volume", activeKf.volume, 0f..1.5f, "${(activeKf.volume * 100).toInt()}%") { v ->
                        viewModel.updateKeyframeOnSelectedClip(activeKf.id) { it.copy(volume = v) }
                    }
                    RkLabeledSlider("Speed", activeKf.speed, 0.25f..4f, "${"%.2f".format(activeKf.speed)}x") { v ->
                        viewModel.updateKeyframeOnSelectedClip(activeKf.id) { it.copy(speed = v) }
                    }
                }
                KeyframePropertyGroup.FX_COLOR -> {
                    RkLabeledSlider("FX Intensity", activeKf.effectIntensity, 0f..1f, "${(activeKf.effectIntensity * 100).toInt()}%") { v ->
                        viewModel.updateKeyframeOnSelectedClip(activeKf.id) { it.copy(effectIntensity = v) }
                    }
                    RkLabeledSlider("Exposure", activeKf.exposureOffset, -1.5f..1.5f, "${"%.2f".format(activeKf.exposureOffset)}") { v ->
                        viewModel.updateKeyframeOnSelectedClip(activeKf.id) { it.copy(exposureOffset = v) }
                    }
                    RkLabeledSlider("Mask Feather", activeKf.maskFeather, 0f..1f, "${(activeKf.maskFeather * 100).toInt()}%") { v ->
                        viewModel.updateKeyframeOnSelectedClip(activeKf.id) { it.copy(maskFeather = v) }
                    }
                }
            }
        }
    }
}

@Composable
private fun BezierCurveCanvas(
    keyframe: Keyframe,
    clip: TimelineClip,
    playheadMs: Long,
    onHandlesDragged: (Float, Float, Float, Float) -> Unit
) {
    var draggingHandle by remember { mutableStateOf(0) } // 1 = P1, 2 = P2

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(110.dp)
            .background(Color(0xFF07070A), RoundedCornerShape(8.dp))
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(110.dp)
                .pointerInput(keyframe.id, keyframe.bezierX1, keyframe.bezierY1, keyframe.bezierX2, keyframe.bezierY2) {
                    detectDragGestures(
                        onDragStart = { start ->
                            val pad = 16f
                            val w = (size.width - pad * 2).coerceAtLeast(1f)
                            val h = (size.height - pad * 2).coerceAtLeast(1f)
                            val p1 = Offset(pad + keyframe.bezierX1 * w, pad + (1f - keyframe.bezierY1.coerceIn(0f, 1f)) * h)
                            val p2 = Offset(pad + keyframe.bezierX2 * w, pad + (1f - keyframe.bezierY2.coerceIn(0f, 1f)) * h)
                            val d1 = hypot(start.x - p1.x, start.y - p1.y)
                            val d2 = hypot(start.x - p2.x, start.y - p2.y)
                            draggingHandle = if (d1 <= d2) 1 else 2
                        },
                        onDragEnd = { draggingHandle = 0 },
                        onDrag = { change, _ ->
                            change.consume()
                            val pad = 16f
                            val w = (size.width - pad * 2).coerceAtLeast(1f)
                            val h = (size.height - pad * 2).coerceAtLeast(1f)
                            val nx = ((change.position.x - pad) / w).coerceIn(0.02f, 0.98f)
                            val ny = (1f - (change.position.y - pad) / h).coerceIn(-0.2f, 1.2f)
                            if (draggingHandle == 1) {
                                onHandlesDragged(nx, ny, keyframe.bezierX2, keyframe.bezierY2)
                            } else if (draggingHandle == 2) {
                                onHandlesDragged(keyframe.bezierX1, keyframe.bezierY1, nx, ny)
                            }
                        }
                    )
                }
        ) {
            val pad = 16f
            val w = (size.width - pad * 2).coerceAtLeast(1f)
            val h = (size.height - pad * 2).coerceAtLeast(1f)

            // Subtle grid
            for (i in 0..4) {
                val gx = pad + w * (i / 4f)
                val gy = pad + h * (i / 4f)
                drawLine(Color.White.copy(alpha = 0.08f), Offset(gx, pad), Offset(gx, pad + h), 1f)
                drawLine(Color.White.copy(alpha = 0.08f), Offset(pad, gy), Offset(pad + w, gy), 1f)
            }

            val startPt = Offset(pad, pad + h)
            val endPt = Offset(pad + w, pad)
            val p1 = Offset(pad + keyframe.bezierX1 * w, pad + (1f - keyframe.bezierY1.coerceIn(0f, 1f)) * h)
            val p2 = Offset(pad + keyframe.bezierX2 * w, pad + (1f - keyframe.bezierY2.coerceIn(0f, 1f)) * h)

            // Tangent handles
            drawLine(RkProGold.copy(alpha = 0.65f), startPt, p1, 1.5f)
            drawLine(Color(0xFF38BDF8).copy(alpha = 0.65f), endPt, p2, 1.5f)

            // Evaluated Easing Curve
            val path = Path()
            val steps = 40
            for (s in 0..steps) {
                val u = s / steps.toFloat()
                val yVal = ColorAndScopeEngine.applyEasing(
                    u,
                    keyframe.easing,
                    keyframe.bezierX1,
                    keyframe.bezierY1,
                    keyframe.bezierX2,
                    keyframe.bezierY2
                ).coerceIn(-0.15f, 1.15f)
                val px = pad + u * w
                val py = pad + (1f - yVal) * h
                if (s == 0) path.moveTo(px, py) else path.lineTo(px, py)
            }
            drawPath(path, color = RkNeonRed, style = Stroke(width = 3f, cap = StrokeCap.Round))

            // Playhead dot on curve
            val relFrac = ((playheadMs - clip.startMs).toFloat() / clip.durationMs.coerceAtLeast(100L)).coerceIn(0f, 1f)
            val curY = ColorAndScopeEngine.applyEasing(
                relFrac, keyframe.easing, keyframe.bezierX1, keyframe.bezierY1, keyframe.bezierX2, keyframe.bezierY2
            ).coerceIn(0f, 1f)
            drawCircle(Color.White, radius = 4f, center = Offset(pad + relFrac * w, pad + (1f - curY) * h))

            // Control handle knobs
            drawCircle(RkProGold, radius = 6.5f, center = p1)
            drawCircle(Color(0xFF38BDF8), radius = 6.5f, center = p2)
            drawCircle(Color.White, radius = 4f, center = startPt)
            drawCircle(Color.White, radius = 4f, center = endPt)
        }
    }
}
