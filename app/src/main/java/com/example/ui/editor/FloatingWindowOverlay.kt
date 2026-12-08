package com.example.ui.editor

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloseFullscreen
import androidx.compose.material.icons.filled.Dock
import androidx.compose.material.icons.filled.DragIndicator
import androidx.compose.material.icons.filled.FlipToBack
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Minimize
import androidx.compose.material.icons.filled.OpenInFull
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.example.ui.theme.RkBackground
import com.example.ui.theme.RkBorder
import com.example.ui.theme.RkDeepRedGlow
import com.example.ui.theme.RkNeonRed
import com.example.ui.theme.RkPanel
import com.example.ui.theme.RkPanelElevated
import com.example.ui.theme.RkPrimaryRed
import com.example.ui.theme.RkSoftRed
import com.example.ui.theme.RkTextPrimary
import com.example.ui.theme.RkTextSecondary
import kotlin.math.roundToInt

/**
 * Full-workspace overlay rendering all active Floating Picture-in-Picture panels.
 * Each window supports:
 *  - Free header drag (Up/Down/Left/Right) with screen edge snapping
 *  - Double-tap header to Maximize / Restore
 *  - Full 8-direction resize: Left, Right, Top, Bottom edges + all 4 corners (TL/TR/BL/BR)
 *  - Minimize, Maximize/Restore, Bring-to-Front, Send-Backward, Dock Back, Close
 */
@Composable
fun FloatingWindowOverlay(
    windows: Map<FloatingPanelType, FloatingWindowState>,
    onMove: (FloatingPanelType, Float, Float, Float, Float) -> Unit,
    onResize: (FloatingPanelType, Float, Float, Float, Float) -> Unit,
    onResizeEdges: (FloatingPanelType, Float, Float, Float, Float, Float, Float) -> Unit = { type, _, _, dR, dB, cw, ch ->
        onResize(type, dR, dB, cw, ch)
    },
    onBringToFront: (FloatingPanelType) -> Unit,
    onSendBackward: (FloatingPanelType) -> Unit,
    onToggleMinimize: (FloatingPanelType) -> Unit,
    onToggleMaximize: (FloatingPanelType, Float, Float) -> Unit,
    onDock: (FloatingPanelType) -> Unit,
    onClose: (FloatingPanelType) -> Unit,
    panelContent: @Composable (FloatingPanelType) -> Unit,
    modifier: Modifier = Modifier
) {
    val openWindows = windows.values.filter { it.isOpen }.sortedBy { it.zIndex }
    if (openWindows.isEmpty()) return

    val topZ = openWindows.maxOfOrNull { it.zIndex } ?: 0
    val density = LocalDensity.current

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val containerW = maxWidth.value
        val containerH = maxHeight.value

        openWindows.forEach { state ->
            val type = state.panelType
            val isFront = state.zIndex == topZ
            val effectiveW = if (state.isMaximized) {
                (containerW - 8f).coerceAtLeast(140f)
            } else {
                state.widthDp.coerceAtMost((containerW - 8f).coerceAtLeast(140f))
            }
            val effectiveH = when {
                state.isMinimized -> 40f
                state.isMaximized -> (containerH - 8f).coerceAtLeast(120f)
                else -> state.heightDp.coerceAtMost((containerH - 8f).coerceAtLeast(120f))
            }
            val drawX = if (state.isMaximized) 4f else state.xDp.coerceIn(4f, (containerW - effectiveW - 4f).coerceAtLeast(4f))
            val drawY = if (state.isMaximized) 4f else state.yDp.coerceIn(4f, (containerH - effectiveH - 4f).coerceAtLeast(4f))

            Box(
                modifier = Modifier
                    .zIndex(state.zIndex.toFloat())
                    .offset {
                        IntOffset(
                            with(density) { drawX.dp.roundToPx() },
                            with(density) { drawY.dp.roundToPx() }
                        )
                    }
                    .width(effectiveW.dp)
                    .height(effectiveH.dp)
                    .shadow(if (isFront) 14.dp else 6.dp, RoundedCornerShape(14.dp))
                    .clip(RoundedCornerShape(14.dp))
                    .background(RkPanel.copy(alpha = 0.96f))
                    .border(
                        width = if (isFront) 1.5.dp else 1.dp,
                        color = if (isFront) RkNeonRed.copy(alpha = 0.85f) else RkBorder,
                        shape = RoundedCornerShape(14.dp)
                    )
                    .clickable { onBringToFront(type) }
                    .testTag("floating_window_${type.name.lowercase()}")
            ) {
                Column(modifier = Modifier.fillMaxSize()) {
                    // Draggable & Double-Tappable Floating Window Header
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(38.dp)
                            .background(
                                if (isFront) {
                                    Brush.horizontalGradient(listOf(RkDeepRedGlow, RkPanelElevated))
                                } else {
                                    Brush.horizontalGradient(listOf(RkPanelElevated, RkPanel))
                                }
                            )
                            .pointerInput(type, containerW, containerH) {
                                detectTapGestures(
                                    onTap = { onBringToFront(type) },
                                    onDoubleTap = { onToggleMaximize(type, containerW, containerH) }
                                )
                            }
                            .pointerInput(type, containerW, containerH) {
                                detectDragGestures(
                                    onDragStart = { onBringToFront(type) }
                                ) { change, dragAmount ->
                                    change.consume()
                                    val dxDp = dragAmount.x / density.density
                                    val dyDp = dragAmount.y / density.density
                                    onMove(type, dxDp, dyDp, containerW, containerH)
                                }
                            }
                            .padding(horizontal = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                Icons.Filled.DragIndicator,
                                contentDescription = "Drag window",
                                tint = if (isFront) RkNeonRed else RkTextSecondary,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = type.title,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = RkTextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (openWindows.size > 1) {
                                IconButton(
                                    onClick = { onSendBackward(type) },
                                    modifier = Modifier
                                        .size(26.dp)
                                        .testTag("floating_send_back_${type.name.lowercase()}")
                                ) {
                                    Icon(Icons.Filled.FlipToBack, "Send backward", tint = RkTextSecondary, modifier = Modifier.size(14.dp))
                                }
                            }
                            IconButton(
                                onClick = { onToggleMinimize(type) },
                                modifier = Modifier
                                    .size(26.dp)
                                    .testTag("floating_minimize_${type.name.lowercase()}")
                            ) {
                                Icon(Icons.Filled.Minimize, "Minimize", tint = RkTextPrimary, modifier = Modifier.size(14.dp))
                            }
                            IconButton(
                                onClick = { onToggleMaximize(type, containerW, containerH) },
                                modifier = Modifier
                                    .size(26.dp)
                                    .testTag("floating_maximize_${type.name.lowercase()}")
                            ) {
                                Icon(
                                    if (state.isMaximized) Icons.Filled.CloseFullscreen else Icons.Filled.OpenInFull,
                                    if (state.isMaximized) "Restore" else "Maximize",
                                    tint = RkTextPrimary,
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                            IconButton(
                                onClick = { onDock(type) },
                                modifier = Modifier
                                    .size(26.dp)
                                    .testTag("floating_dock_${type.name.lowercase()}")
                            ) {
                                Icon(Icons.Filled.Dock, "Dock panel", tint = RkSoftRed, modifier = Modifier.size(14.dp))
                            }
                            IconButton(
                                onClick = { onClose(type) },
                                modifier = Modifier
                                    .size(26.dp)
                                    .testTag("floating_close_${type.name.lowercase()}")
                            ) {
                                Icon(Icons.Filled.Close, "Close panel", tint = RkTextSecondary, modifier = Modifier.size(14.dp))
                            }
                        }
                    }

                    if (!state.isMinimized) {
                        HorizontalDivider(color = RkBorder)
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .background(RkBackground.copy(alpha = 0.92f))
                                .padding(horizontal = 8.dp, vertical = 6.dp)
                        ) {
                            panelContent(type)
                        }
                    }
                }

                // =========================================================================
                // FULL 8-DIRECTION RESIZE HANDLES (4 Edges + 4 Corners)
                // =========================================================================
                if (!state.isMinimized && !state.isMaximized) {
                    // Left edge resize strip
                    Box(
                        modifier = Modifier
                            .align(Alignment.CenterStart)
                            .width(10.dp)
                            .fillMaxHeight()
                            .padding(vertical = 38.dp)
                            .pointerInput(type, containerW, containerH) {
                                detectDragGestures(onDragStart = { onBringToFront(type) }) { change, drag ->
                                    change.consume()
                                    onResizeEdges(type, drag.x / density.density, 0f, 0f, 0f, containerW, containerH)
                                }
                            }
                            .testTag("floating_resize_left_${type.name.lowercase()}")
                    )
                    // Right edge resize strip
                    Box(
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .width(10.dp)
                            .fillMaxHeight()
                            .padding(vertical = 38.dp)
                            .pointerInput(type, containerW, containerH) {
                                detectDragGestures(onDragStart = { onBringToFront(type) }) { change, drag ->
                                    change.consume()
                                    onResizeEdges(type, 0f, 0f, drag.x / density.density, 0f, containerW, containerH)
                                }
                            }
                            .testTag("floating_resize_right_${type.name.lowercase()}")
                    )
                    // Top edge resize strip (thin 7dp rim above header drag area)
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .height(7.dp)
                            .fillMaxWidth()
                            .padding(horizontal = 24.dp)
                            .pointerInput(type, containerW, containerH) {
                                detectDragGestures(onDragStart = { onBringToFront(type) }) { change, drag ->
                                    change.consume()
                                    onResizeEdges(type, 0f, drag.y / density.density, 0f, 0f, containerW, containerH)
                                }
                            }
                            .testTag("floating_resize_top_${type.name.lowercase()}")
                    )
                    // Bottom edge resize strip
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .height(10.dp)
                            .fillMaxWidth()
                            .padding(horizontal = 24.dp)
                            .pointerInput(type, containerW, containerH) {
                                detectDragGestures(onDragStart = { onBringToFront(type) }) { change, drag ->
                                    change.consume()
                                    onResizeEdges(type, 0f, 0f, 0f, drag.y / density.density, containerW, containerH)
                                }
                            }
                            .testTag("floating_resize_bottom_${type.name.lowercase()}")
                    )

                    // Top-Left corner grip
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .size(16.dp)
                            .pointerInput(type, containerW, containerH) {
                                detectDragGestures(onDragStart = { onBringToFront(type) }) { change, drag ->
                                    change.consume()
                                    onResizeEdges(type, drag.x / density.density, drag.y / density.density, 0f, 0f, containerW, containerH)
                                }
                            }
                            .testTag("floating_resize_tl_${type.name.lowercase()}")
                    )
                    // Top-Right corner grip
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .size(16.dp)
                            .pointerInput(type, containerW, containerH) {
                                detectDragGestures(onDragStart = { onBringToFront(type) }) { change, drag ->
                                    change.consume()
                                    onResizeEdges(type, 0f, drag.y / density.density, drag.x / density.density, 0f, containerW, containerH)
                                }
                            }
                            .testTag("floating_resize_tr_${type.name.lowercase()}")
                    )
                    // Bottom-Left corner grip
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .size(22.dp)
                            .clip(RoundedCornerShape(topEnd = 8.dp))
                            .background(RkPanelElevated.copy(alpha = 0.85f))
                            .pointerInput(type, containerW, containerH) {
                                detectDragGestures(onDragStart = { onBringToFront(type) }) { change, drag ->
                                    change.consume()
                                    onResizeEdges(type, drag.x / density.density, 0f, 0f, drag.y / density.density, containerW, containerH)
                                }
                            }
                            .testTag("floating_resize_bl_${type.name.lowercase()}"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("◣", color = RkSoftRed, fontSize = 10.sp)
                    }
                    // Bottom-Right corner resize grip
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .size(24.dp)
                            .clip(RoundedCornerShape(topStart = 8.dp))
                            .background(RkPrimaryRed.copy(alpha = 0.88f))
                            .pointerInput(type, containerW, containerH) {
                                detectDragGestures(onDragStart = { onBringToFront(type) }) { change, drag ->
                                    change.consume()
                                    onResizeEdges(type, 0f, 0f, drag.x / density.density, drag.y / density.density, containerW, containerH)
                                }
                            }
                            .testTag("floating_resize_${type.name.lowercase()}"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("◢", color = Color.White, fontSize = 11.sp)
                    }
                }
            }
        }
    }
}

/**
 * Floating Window Manager dialog to detach, dock, tile, or manage all 15 independently resizable panels.
 */
@Composable
fun FloatingWindowManagerDialog(
    windows: Map<FloatingPanelType, FloatingWindowState>,
    onTogglePanel: (FloatingPanelType) -> Unit,
    onTileAll: () -> Unit,
    onDockAll: () -> Unit,
    onDismiss: () -> Unit
) {
    val openCount = windows.values.count { it.isOpen }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = RkPanel,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Filled.PictureInPictureAlt, contentDescription = null, tint = RkPrimaryRed, modifier = Modifier.size(20.dp))
                Column {
                    Text("Floating Panels (${FloatingPanelType.entries.size})", color = RkTextPrimary, style = MaterialTheme.typography.titleMedium)
                    Text("$openCount active • Drag header, double-tap to maximize, resize any edge/corner", style = MaterialTheme.typography.labelSmall, color = RkTextSecondary)
                }
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = onTileAll,
                        enabled = openCount > 0,
                        border = BorderStroke(1.dp, RkBorder),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("floating_tile_all_button")
                    ) {
                        Icon(Icons.Filled.GridView, null, tint = RkTextPrimary, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Tile Open", fontSize = 11.sp, color = RkTextPrimary)
                    }
                    OutlinedButton(
                        onClick = onDockAll,
                        enabled = openCount > 0,
                        border = BorderStroke(1.dp, RkNeonRed.copy(alpha = 0.7f)),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("floating_dock_all_button")
                    ) {
                        Icon(Icons.Filled.Dock, null, tint = RkSoftRed, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Dock All", fontSize = 11.sp, color = RkSoftRed)
                    }
                }

                HorizontalDivider(color = RkBorder)

                FloatingPanelType.entries.forEach { panelType ->
                    val st = windows[panelType]
                    val isOpen = st?.isOpen == true
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (isOpen) RkDeepRedGlow.copy(alpha = 0.55f) else RkPanelElevated,
                        border = BorderStroke(1.dp, if (isOpen) RkNeonRed.copy(alpha = 0.7f) else RkBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onTogglePanel(panelType) }
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(panelType.title, style = MaterialTheme.typography.labelLarge, color = RkTextPrimary)
                                Text(
                                    if (isOpen) "Floating (${st.widthDp.roundToInt()}×${st.heightDp.roundToInt()}dp)" else "Docked in workspace",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = RkTextSecondary
                                )
                            }
                            Switch(
                                checked = isOpen,
                                onCheckedChange = { onTogglePanel(panelType) },
                                colors = SwitchDefaults.colors(checkedTrackColor = RkPrimaryRed),
                                modifier = Modifier.testTag("floating_switch_${panelType.name.lowercase()}")
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onDismiss,
                colors = ButtonDefaults.buttonColors(containerColor = RkPrimaryRed),
                modifier = Modifier.testTag("floating_manager_done")
            ) {
                Text("Done")
            }
        }
    )
}
