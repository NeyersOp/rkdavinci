package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.DisplaySettings
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.preferences.EditorSettings
import com.example.ui.editor.WorkspaceLayoutPreset
import com.example.ui.theme.RkBorder
import com.example.ui.theme.RkDeepRedGlow
import com.example.ui.theme.RkNeonRed
import com.example.ui.theme.RkPanel
import com.example.ui.theme.RkPanelElevated
import com.example.ui.theme.RkPrimaryRed
import com.example.ui.theme.RkProGold
import com.example.ui.theme.RkSoftRed
import com.example.ui.theme.RkSuccess
import com.example.ui.theme.RkTextPrimary
import com.example.ui.theme.RkTextSecondary
import com.example.ui.theme.RkWarning
import kotlin.math.roundToInt

val UI_SCALE_PRESETS = listOf(0.70f, 0.80f, 0.90f, 1.00f, 1.10f, 1.20f, 1.30f, 1.40f)
val UI_DENSITY_OPTIONS = listOf("Compact", "Standard", "Comfortable")

/**
 * Finger-draggable split-pane divider for CapCut/DaVinci-style docked panel resizing.
 * Set [isVertical] = true for a vertical bar separating left/right panes (drags horizontally),
 * or false for a horizontal bar separating top/bottom panes (drags vertically).
 */
@Composable
fun DraggableSplitHandle(
    isVertical: Boolean,
    onDragDeltaPx: (Float) -> Unit,
    tag: String = "split_pane_handle",
    modifier: Modifier = Modifier
) {
    var dragging by remember { mutableStateOf(false) }
    val pillColor = if (dragging) RkNeonRed else RkBorder.copy(alpha = 0.95f)

    Box(
        modifier = modifier
            .then(
                if (isVertical) {
                    Modifier
                        .width(12.dp)
                        .fillMaxHeight()
                } else {
                    Modifier
                        .height(12.dp)
                        .fillMaxWidth()
                }
            )
            .pointerInput(isVertical) {
                detectDragGestures(
                    onDragStart = { dragging = true },
                    onDragEnd = { dragging = false },
                    onDragCancel = { dragging = false }
                ) { change, dragAmount ->
                    change.consume()
                    val delta = if (isVertical) dragAmount.x else dragAmount.y
                    onDragDeltaPx(delta)
                }
            }
            .testTag(tag),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(50))
                .background(pillColor)
                .then(
                    if (isVertical) Modifier.width(3.5.dp).height(34.dp)
                    else Modifier.width(42.dp).height(3.5.dp)
                )
        )
    }
}

/**
 * Compact live Online / Offline indicator badge with optional queued sync counter.
 */
@Composable
fun OnlineStatusBadge(
    isOnline: Boolean,
    isSignedIn: Boolean = true,
    queuedCount: Int = 0,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val activeOnline = isOnline && isSignedIn
    val dotColor = when {
        activeOnline -> RkSuccess
        isOnline && !isSignedIn -> RkProGold
        else -> RkWarning
    }
    val label = when {
        activeOnline && queuedCount > 0 -> "Online ($queuedCount)"
        activeOnline -> "Online"
        isOnline && !isSignedIn -> "Guest"
        else -> "Offline"
    }

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(50),
        color = RkPanelElevated,
        border = BorderStroke(1.dp, dotColor.copy(alpha = 0.65f)),
        modifier = modifier.testTag("online_status_badge")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(dotColor)
            )
            Icon(
                imageVector = if (activeOnline) Icons.Filled.CloudDone else Icons.Filled.CloudOff,
                contentDescription = label,
                tint = dotColor,
                modifier = Modifier.size(13.dp)
            )
            Text(
                text = label,
                fontSize = 10.sp,
                fontWeight = FontWeight.SemiBold,
                color = RkTextPrimary
            )
        }
    }
}

/**
 * Responsive UI Scaling, Workspace Layout Presets, Save/Load Custom Layout,
 * Panel Proportions & Toolbar Customization Dialog.
 */
@Composable
fun LayoutScalingDialog(
    settings: EditorSettings,
    onApplyPreset: (WorkspaceLayoutPreset) -> Unit = {},
    onSaveCustomLayout: () -> Unit = {},
    onLoadCustomLayout: () -> Unit = {},
    onSetUiScale: (Float) -> Unit,
    onSetUiDensity: (String) -> Unit,
    onSetPreviewWeight: (Float) -> Unit,
    onSetTimelineHeightFactor: (Float) -> Unit,
    onSetLeftPanelWeight: (Float) -> Unit,
    onSetInspectorWeight: (Float) -> Unit,
    onSetSidebarWidthDp: (Int) -> Unit,
    onSetShowTopUndoRedo: (Boolean) -> Unit,
    onSetShowOrientationChip: (Boolean) -> Unit,
    onSetShowFloatingWindowBar: (Boolean) -> Unit,
    onResetLayout: () -> Unit,
    onDismiss: () -> Unit
) {
    val hasSavedCustom = settings.savedCustomLayoutJson.isNotBlank()

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = RkPanel,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Filled.DisplaySettings, contentDescription = null, tint = RkPrimaryRed, modifier = Modifier.size(20.dp))
                Column {
                    Text("Workspace Layout & UI Scaling", color = RkTextPrimary, style = MaterialTheme.typography.titleMedium)
                    Text("Drag pane dividers directly or pick a preset below", style = MaterialTheme.typography.labelSmall, color = RkTextSecondary)
                }
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Workspace Layout Presets", style = MaterialTheme.typography.labelMedium, color = RkSoftRed)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(WorkspaceLayoutPreset.entries) { preset ->
                        val selected = settings.activeLayoutPreset == preset.name
                        FilterChip(
                            selected = selected,
                            onClick = { onApplyPreset(preset) },
                            label = { Text(preset.label, fontSize = 11.sp) },
                            colors = FilterChipDefaults.filterChipColors(selectedContainerColor = RkPrimaryRed),
                            modifier = Modifier.testTag("layout_preset_${preset.name.lowercase()}")
                        )
                    }
                }

                // Save / Load Custom Workspace Layout
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    OutlinedButton(
                        onClick = onSaveCustomLayout,
                        border = BorderStroke(1.dp, RkNeonRed.copy(alpha = 0.7f)),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("save_custom_layout_button")
                    ) {
                        Icon(Icons.Filled.Save, contentDescription = null, tint = RkNeonRed, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Save Layout", fontSize = 11.sp, color = RkTextPrimary)
                    }
                    OutlinedButton(
                        onClick = onLoadCustomLayout,
                        enabled = hasSavedCustom,
                        border = BorderStroke(1.dp, if (hasSavedCustom) RkProGold.copy(alpha = 0.75f) else RkBorder),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("load_custom_layout_button")
                    ) {
                        Icon(Icons.Filled.FolderOpen, contentDescription = null, tint = if (hasSavedCustom) RkProGold else RkTextSecondary, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Load Saved", fontSize = 11.sp, color = if (hasSavedCustom) RkProGold else RkTextSecondary)
                    }
                }

                HorizontalDivider(color = RkBorder)
                Text("Interface Scale Presets (70% – 140%)", style = MaterialTheme.typography.labelMedium, color = RkSoftRed)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(UI_SCALE_PRESETS) { preset ->
                        val pct = (preset * 100).roundToInt()
                        val selected = kotlin.math.abs(settings.uiScale - preset) < 0.025f
                        FilterChip(
                            selected = selected,
                            onClick = { onSetUiScale(preset) },
                            label = { Text("$pct%", fontSize = 11.sp) },
                            colors = FilterChipDefaults.filterChipColors(selectedContainerColor = RkPrimaryRed),
                            modifier = Modifier.testTag("ui_scale_preset_$pct")
                        )
                    }
                }

                RkLabeledSlider(
                    label = "Custom UI Scale",
                    value = settings.uiScale,
                    valueRange = 0.70f..1.40f,
                    displayValue = "${(settings.uiScale * 100).roundToInt()}%"
                ) { onSetUiScale(it) }

                Text("UI Density", style = MaterialTheme.typography.labelMedium, color = RkTextSecondary)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    UI_DENSITY_OPTIONS.forEach { d ->
                        FilterChip(
                            selected = settings.uiDensity == d,
                            onClick = { onSetUiDensity(d) },
                            label = { Text(d, fontSize = 11.sp) },
                            colors = FilterChipDefaults.filterChipColors(selectedContainerColor = RkPrimaryRed),
                            modifier = Modifier.testTag("ui_density_${d.lowercase()}")
                        )
                    }
                }

                HorizontalDivider(color = RkBorder)
                Text("Workspace Panel Proportions", style = MaterialTheme.typography.labelMedium, color = RkSoftRed)

                RkLabeledSlider(
                    label = "Preview Window Height",
                    value = settings.previewWeight,
                    valueRange = 0.28f..0.60f,
                    displayValue = "${(settings.previewWeight * 100).roundToInt()}%"
                ) { onSetPreviewWeight(it) }

                RkLabeledSlider(
                    label = "Landscape Timeline Height",
                    value = settings.timelineHeightFactor,
                    valueRange = 0.32f..0.66f,
                    displayValue = "${(settings.timelineHeightFactor * 100).roundToInt()}%"
                ) { onSetTimelineHeightFactor(it) }

                RkLabeledSlider(
                    label = "Left Library Width",
                    value = settings.leftPanelWeight,
                    valueRange = 0.20f..0.38f,
                    displayValue = "${(settings.leftPanelWeight * 100).roundToInt()}%"
                ) { onSetLeftPanelWeight(it) }

                RkLabeledSlider(
                    label = "Right Inspector Width",
                    value = settings.inspectorWeight,
                    valueRange = 0.20f..0.40f,
                    displayValue = "${(settings.inspectorWeight * 100).roundToInt()}%"
                ) { onSetInspectorWeight(it) }

                RkLabeledSlider(
                    label = "Portrait Sidebar Width",
                    value = settings.sidebarWidthDp.toFloat(),
                    valueRange = 54f..84f,
                    displayValue = "${settings.sidebarWidthDp}dp"
                ) { onSetSidebarWidthDp(it.roundToInt()) }

                HorizontalDivider(color = RkBorder)
                Text("Toolbar Customization", style = MaterialTheme.typography.labelMedium, color = RkSoftRed)

                LayoutToggleRow("Show Top Undo / Redo", settings.showTopUndoRedo, onSetShowTopUndoRedo)
                LayoutToggleRow("Show Portrait/Landscape Toggle", settings.showOrientationChip, onSetShowOrientationChip)
                LayoutToggleRow("Show Floating PiP Manager Button", settings.showFloatingWindowBar, onSetShowFloatingWindowBar)

                OutlinedButton(
                    onClick = onResetLayout,
                    border = BorderStroke(1.dp, RkNeonRed.copy(alpha = 0.7f)),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("reset_layout_button")
                ) {
                    Icon(Icons.Filled.Refresh, contentDescription = null, tint = RkSoftRed, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Reset Layout to Defaults", color = RkSoftRed)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onDismiss,
                colors = ButtonDefaults.buttonColors(containerColor = RkPrimaryRed),
                modifier = Modifier.testTag("layout_dialog_done")
            ) {
                Text("Apply & Close")
            }
        }
    )
}

@Composable
private fun LayoutToggleRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = RkTextPrimary, modifier = Modifier.weight(1f))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(checkedTrackColor = RkPrimaryRed)
        )
    }
}
