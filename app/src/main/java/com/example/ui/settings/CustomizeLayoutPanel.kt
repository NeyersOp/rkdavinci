package com.example.ui.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DashboardCustomize
import androidx.compose.material.icons.filled.DragIndicator
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.preferences.EditorSettings
import com.example.ui.components.RkLabeledSlider
import com.example.ui.components.UI_DENSITY_OPTIONS
import com.example.ui.components.UI_SCALE_PRESETS
import com.example.ui.editor.NavBarPosition
import com.example.ui.editor.SidePanelSide
import com.example.ui.editor.ToolbarPosition
import com.example.ui.editor.WorkspaceLayoutPreset
import com.example.ui.theme.RkBackground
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
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Full Customize Layout System Dialog accessible from BOTH Settings ("Customize Layout")
 * and the Editor top bar.
 *
 * Includes:
 * - Presets: Compact Mobile, Standard Mobile, Professional Landscape, Color, Fusion, Custom Workspace
 * - Interactive Visual Layout Editor Mode (touch-drag toolbar, sidebar, nav bar, and divider live!)
 * - Panel repositioning, resizing, show/hide toggles
 * - Save Custom Workspace, Rename Custom Workspace, Load Saved Custom, Restore Previous Layout, Reset to Default
 */
@Composable
fun CustomizeLayoutDialog(
    settings: EditorSettings,
    onApplyPreset: (WorkspaceLayoutPreset) -> Unit,
    onSaveCustomLayout: (customName: String) -> Unit,
    onLoadCustomLayout: () -> Unit,
    onRestorePreviousLayout: () -> Unit,
    onResetLayout: () -> Unit,
    onSetUiScale: (Float) -> Unit,
    onSetUiDensity: (String) -> Unit,
    onSetPreviewWeight: (Float) -> Unit,
    onSetTimelineHeightFactor: (Float) -> Unit,
    onSetLeftPanelWeight: (Float) -> Unit,
    onSetInspectorWeight: (Float) -> Unit,
    onSetSidebarWidthDp: (Int) -> Unit,
    onSetToolbarPosition: (String) -> Unit,
    onSetSidePanelSide: (String) -> Unit,
    onSetNavBarPosition: (String) -> Unit,
    onSetShowSidebar: (Boolean) -> Unit,
    onSetShowInspector: (Boolean) -> Unit,
    onSetShowMediaBrowser: (Boolean) -> Unit,
    onSetShowTimeline: (Boolean) -> Unit,
    onSetShowToolbar: (Boolean) -> Unit,
    onSetShowTopUndoRedo: (Boolean) -> Unit,
    onSetShowOrientationChip: (Boolean) -> Unit,
    onSetShowFloatingWindowBar: (Boolean) -> Unit,
    onRenameCustomWorkspace: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var visualEditorMode by remember { mutableStateOf(true) }
    var customNameDraft by remember(settings.customWorkspaceName) {
        mutableStateOf(settings.customWorkspaceName.ifBlank { "My Custom Workspace" })
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = RkPanel,
            border = BorderStroke(1.dp, RkNeonRed.copy(0.65f)),
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .heightIn(max = 680.dp)
                .testTag("customize_layout_dialog")
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Filled.DashboardCustomize, contentDescription = null, tint = RkNeonRed, modifier = Modifier.size(20.dp))
                        Column {
                            Text("Customize Workspace Layout", style = MaterialTheme.typography.titleMedium, color = RkTextPrimary)
                            Text("Active: ${settings.activeLayoutPreset} • Drag blocks or pick presets", fontSize = 11.sp, color = RkSoftRed)
                        }
                    }
                    IconButton(onClick = onDismiss, modifier = Modifier.size(34.dp).testTag("customize_layout_close")) {
                        Icon(Icons.Filled.Close, "Close customize layout", tint = RkTextSecondary)
                    }
                }

                // Mode Switch: Visual Drag Editor vs Precision Controls
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                    FilterChip(
                        selected = visualEditorMode,
                        onClick = { visualEditorMode = true },
                        label = { Text("Visual Layout Editor", fontSize = 11.sp) },
                        colors = FilterChipDefaults.filterChipColors(selectedContainerColor = RkPrimaryRed, selectedLabelColor = Color.White),
                        modifier = Modifier.weight(1f).testTag("layout_tab_visual")
                    )
                    FilterChip(
                        selected = !visualEditorMode,
                        onClick = { visualEditorMode = false },
                        label = { Text("Panel Sizes & Visibility", fontSize = 11.sp) },
                        colors = FilterChipDefaults.filterChipColors(selectedContainerColor = RkPrimaryRed, selectedLabelColor = Color.White),
                        modifier = Modifier.weight(1f).testTag("layout_tab_controls")
                    )
                }

                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // Presets Row (Compact Mobile, Standard Mobile, Professional Landscape, Custom, Color, Fusion)
                    Text("Workspace Presets", style = MaterialTheme.typography.labelMedium, color = RkSoftRed)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(WorkspaceLayoutPreset.entries) { preset ->
                            val sel = settings.activeLayoutPreset == preset.name
                            FilterChip(
                                selected = sel,
                                onClick = { onApplyPreset(preset) },
                                label = {
                                    Text(
                                        if (preset == WorkspaceLayoutPreset.CUSTOM) settings.customWorkspaceName.take(18) else preset.label,
                                        fontSize = 11.sp
                                    )
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = RkPrimaryRed,
                                    selectedLabelColor = Color.White,
                                    containerColor = RkBackground,
                                    labelColor = RkTextSecondary
                                ),
                                modifier = Modifier.testTag("layout_preset_${preset.name.lowercase()}")
                            )
                        }
                    }

                    if (visualEditorMode) {
                        // Interactive Touch-Draggable Visual Layout Editor Canvas
                        InteractiveVisualLayoutPreview(
                            settings = settings,
                            onSetSidePanelSide = onSetSidePanelSide,
                            onSetNavBarPosition = onSetNavBarPosition,
                            onSetToolbarPosition = onSetToolbarPosition,
                            onSetPreviewWeight = onSetPreviewWeight
                        )

                        // Quick Position Chips
                        Text("Toolbar Position", style = MaterialTheme.typography.labelSmall, color = RkTextSecondary)
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                            ToolbarPosition.entries.forEach { pos ->
                                FilterChip(
                                    selected = settings.toolbarPosition == pos.name,
                                    onClick = { onSetToolbarPosition(pos.name) },
                                    label = { Text(pos.label, fontSize = 10.5.sp) },
                                    colors = FilterChipDefaults.filterChipColors(selectedContainerColor = RkDeepRedGlow, selectedLabelColor = RkTextPrimary),
                                    modifier = Modifier.weight(1f).testTag("toolbar_pos_${pos.name.lowercase()}")
                                )
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text("Side Panel Side", style = MaterialTheme.typography.labelSmall, color = RkTextSecondary)
                                Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                    SidePanelSide.entries.forEach { side ->
                                        FilterChip(
                                            selected = settings.sidePanelSide == side.name,
                                            onClick = { onSetSidePanelSide(side.name) },
                                            label = { Text(side.label, fontSize = 10.5.sp) },
                                            colors = FilterChipDefaults.filterChipColors(selectedContainerColor = RkDeepRedGlow, selectedLabelColor = RkTextPrimary),
                                            modifier = Modifier.weight(1f).testTag("sidebar_side_${side.name.lowercase()}")
                                        )
                                    }
                                }
                            }
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text("Workspace Nav Bar", style = MaterialTheme.typography.labelSmall, color = RkTextSecondary)
                                Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                    NavBarPosition.entries.forEach { pos ->
                                        FilterChip(
                                            selected = settings.navBarPosition == pos.name,
                                            onClick = { onSetNavBarPosition(pos.name) },
                                            label = { Text(pos.label, fontSize = 10.5.sp) },
                                            colors = FilterChipDefaults.filterChipColors(selectedContainerColor = RkDeepRedGlow, selectedLabelColor = RkTextPrimary),
                                            modifier = Modifier.weight(1f).testTag("navbar_pos_${pos.name.lowercase()}")
                                        )
                                    }
                                }
                            }
                        }
                    } else {
                        // Precision Scaling, Proportions & Panel Visibility Switches
                        Text("UI Scale (70% – 140%)", style = MaterialTheme.typography.labelMedium, color = RkSoftRed)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(UI_SCALE_PRESETS) { preset ->
                                val pct = (preset * 100).roundToInt()
                                FilterChip(
                                    selected = abs(settings.uiScale - preset) < 0.025f,
                                    onClick = { onSetUiScale(preset) },
                                    label = { Text("$pct%", fontSize = 11.sp) },
                                    colors = FilterChipDefaults.filterChipColors(selectedContainerColor = RkPrimaryRed, selectedLabelColor = Color.White)
                                )
                            }
                        }
                        RkLabeledSlider("Fine UI Scale", settings.uiScale, 0.70f..1.40f, "${(settings.uiScale * 100).roundToInt()}%") { onSetUiScale(it) }

                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            UI_DENSITY_OPTIONS.forEach { d ->
                                FilterChip(
                                    selected = settings.uiDensity == d,
                                    onClick = { onSetUiDensity(d) },
                                    label = { Text(d, fontSize = 11.sp) },
                                    colors = FilterChipDefaults.filterChipColors(selectedContainerColor = RkPrimaryRed, selectedLabelColor = Color.White)
                                )
                            }
                        }

                        HorizontalDivider(color = RkBorder)
                        Text("Panel Sizes", style = MaterialTheme.typography.labelMedium, color = RkSoftRed)
                        RkLabeledSlider("Preview Height", settings.previewWeight, 0.28f..0.60f, "${(settings.previewWeight * 100).roundToInt()}%") { onSetPreviewWeight(it) }
                        RkLabeledSlider("Timeline Height", settings.timelineHeightFactor, 0.32f..0.66f, "${(settings.timelineHeightFactor * 100).roundToInt()}%") { onSetTimelineHeightFactor(it) }
                        RkLabeledSlider("Media Browser Width", settings.leftPanelWeight, 0.20f..0.38f, "${(settings.leftPanelWeight * 100).roundToInt()}%") { onSetLeftPanelWeight(it) }
                        RkLabeledSlider("Inspector Width", settings.inspectorWeight, 0.20f..0.40f, "${(settings.inspectorWeight * 100).roundToInt()}%") { onSetInspectorWeight(it) }
                        RkLabeledSlider("Tool Sidebar Width", settings.sidebarWidthDp.toFloat(), 54f..84f, "${settings.sidebarWidthDp}dp") { onSetSidebarWidthDp(it.roundToInt()) }

                        HorizontalDivider(color = RkBorder)
                        Text("Show / Hide Panels & Controls", style = MaterialTheme.typography.labelMedium, color = RkSoftRed)
                        LayoutToggleRow("Tool Sidebar", settings.showSidebar, onSetShowSidebar)
                        LayoutToggleRow("Media Browser (Landscape)", settings.showMediaBrowser, onSetShowMediaBrowser)
                        LayoutToggleRow("Inspector Panel (Landscape)", settings.showInspector, onSetShowInspector)
                        LayoutToggleRow("Timeline Area", settings.showTimeline, onSetShowTimeline)
                        LayoutToggleRow("Editing Toolbar", settings.showToolbar, onSetShowToolbar)
                        LayoutToggleRow("Top Bar Undo / Redo", settings.showTopUndoRedo, onSetShowTopUndoRedo)
                        LayoutToggleRow("Orientation Switch Chip", settings.showOrientationChip, onSetShowOrientationChip)
                        LayoutToggleRow("Floating PiP Bar", settings.showFloatingWindowBar, onSetShowFloatingWindowBar)
                    }

                    HorizontalDivider(color = RkBorder)

                    // Custom Workspace Name + Save / Load / Restore Previous / Reset
                    Text("Custom Workspace Profile", style = MaterialTheme.typography.labelMedium, color = RkProGold)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = customNameDraft,
                            onValueChange = {
                                customNameDraft = it.take(26)
                                onRenameCustomWorkspace(customNameDraft)
                            },
                            label = { Text("Rename Custom Workspace", fontSize = 10.sp) },
                            singleLine = true,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = RkProGold,
                                unfocusedBorderColor = RkBorder,
                                focusedTextColor = RkTextPrimary,
                                unfocusedTextColor = RkTextPrimary
                            ),
                            modifier = Modifier.weight(1f).testTag("custom_workspace_name_input")
                        )
                        Button(
                            onClick = { onSaveCustomLayout(customNameDraft) },
                            colors = ButtonDefaults.buttonColors(containerColor = RkPrimaryRed),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 12.dp),
                            modifier = Modifier.testTag("save_custom_layout_button")
                        ) {
                            Icon(Icons.Filled.Save, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Save", fontSize = 11.sp)
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(
                            onClick = onLoadCustomLayout,
                            border = BorderStroke(1.dp, RkProGold.copy(0.75f)),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                            modifier = Modifier.weight(1f).testTag("load_custom_layout_button")
                        ) {
                            Text("Load Custom", fontSize = 10.5.sp, color = RkProGold)
                        }
                        OutlinedButton(
                            onClick = onRestorePreviousLayout,
                            border = BorderStroke(1.dp, RkSuccess.copy(0.75f)),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                            modifier = Modifier.weight(1f).testTag("restore_previous_layout_button")
                        ) {
                            Icon(Icons.Filled.History, null, tint = RkSuccess, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(3.dp))
                            Text("Restore Prev", fontSize = 10.5.sp, color = RkSuccess)
                        }
                        OutlinedButton(
                            onClick = onResetLayout,
                            border = BorderStroke(1.dp, RkSoftRed.copy(0.75f)),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                            modifier = Modifier.weight(1f).testTag("reset_default_layout_button")
                        ) {
                            Icon(Icons.Filled.Refresh, null, tint = RkSoftRed, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(3.dp))
                            Text("Reset", fontSize = 10.5.sp, color = RkSoftRed)
                        }
                    }
                }
            }
        }
    }
}

/**
 * Interactive Visual Layout Editor Canvas:
 * Users drag the Sidebar left/right, drag the Preview/Timeline divider up/down,
 * drag the Nav Bar up/down, or drag the Toolbar to Top/Bottom/Left/Right with live snapping.
 */
@Composable
private fun InteractiveVisualLayoutPreview(
    settings: EditorSettings,
    onSetSidePanelSide: (String) -> Unit,
    onSetNavBarPosition: (String) -> Unit,
    onSetToolbarPosition: (String) -> Unit,
    onSetPreviewWeight: (Float) -> Unit
) {
    val sideIsRight = settings.sidePanelSide == SidePanelSide.RIGHT.name
    val navIsTop = settings.navBarPosition == NavBarPosition.TOP.name
    val toolbarPos = runCatching { ToolbarPosition.valueOf(settings.toolbarPosition) }.getOrDefault(ToolbarPosition.BOTTOM)

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = Color(0xFF0A0A0D),
        border = BorderStroke(1.dp, RkBorder),
        modifier = Modifier
            .fillMaxWidth()
            .height(190.dp)
            .testTag("visual_layout_editor_canvas")
    ) {
        Column(modifier = Modifier.fillMaxSize().padding(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                "Drag Sidebar (L/R), Nav Bar (Top/Bottom), Toolbar (4 sides), or Divider",
                fontSize = 9.5.sp,
                color = RkTextSecondary
            )
            if (toolbarPos == ToolbarPosition.TOP && settings.showToolbar) {
                DraggableToolbarChip("TOOLBAR (TOP — drag)", onSetToolbarPosition, Modifier.fillMaxWidth().height(22.dp))
            }
            Row(modifier = Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                if (toolbarPos == ToolbarPosition.LEFT && settings.showToolbar) {
                    DraggableToolbarChip("T\nB", onSetToolbarPosition, Modifier.width(26.dp).fillMaxHeight())
                }
                if (!sideIsRight && settings.showSidebar) {
                    DraggableSidebarBlock("SIDEBAR\n(L)", onSetSidePanelSide)
                }

                // Center Preview + Nav + Timeline Column
                Column(modifier = Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    if (navIsTop) {
                        DraggableNavBlock("WORKSPACES (TOP — drag down)", onSetNavBarPosition)
                    }
                    // Preview Block
                    Box(
                        modifier = Modifier
                            .weight(settings.previewWeight.coerceIn(0.28f, 0.62f))
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(6.dp))
                            .background(RkDeepRedGlow.copy(0.45f))
                            .border(1.dp, RkNeonRed.copy(0.75f), RoundedCornerShape(6.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("VIDEO PREVIEW (${(settings.previewWeight * 100).roundToInt()}%)", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = RkTextPrimary)
                    }

                    // Draggable Horizontal Divider to resize Preview vs Timeline
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(12.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(RkPanelElevated)
                            .pointerInput(settings.previewWeight) {
                                detectDragGestures { change, dragAmount ->
                                    change.consume()
                                    val next = (settings.previewWeight + dragAmount.y / 220f).coerceIn(0.28f, 0.60f)
                                    onSetPreviewWeight(next)
                                }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Box(modifier = Modifier.width(36.dp).height(3.dp).clip(RoundedCornerShape(2.dp)).background(RkNeonRed))
                    }

                    if (settings.showTimeline) {
                        Box(
                            modifier = Modifier
                                .weight((1f - settings.previewWeight).coerceIn(0.32f, 0.70f))
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(6.dp))
                                .background(RkPanelElevated)
                                .border(1.dp, RkBorder, RoundedCornerShape(6.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("MULTITRACK TIMELINE", fontSize = 9.5.sp, color = RkTextSecondary)
                        }
                    }

                    if (!navIsTop) {
                        DraggableNavBlock("WORKSPACES (BOTTOM — drag up)", onSetNavBarPosition)
                    }
                }

                if (sideIsRight && settings.showSidebar) {
                    DraggableSidebarBlock("SIDEBAR\n(R)", onSetSidePanelSide)
                }
                if (toolbarPos == ToolbarPosition.RIGHT && settings.showToolbar) {
                    DraggableToolbarChip("T\nB", onSetToolbarPosition, Modifier.width(26.dp).fillMaxHeight())
                }
            }
            if (toolbarPos == ToolbarPosition.BOTTOM && settings.showToolbar) {
                DraggableToolbarChip("TOOLBAR (BOTTOM — drag)", onSetToolbarPosition, Modifier.fillMaxWidth().height(22.dp))
            }
        }
    }
}

@Composable
private fun DraggableSidebarBlock(label: String, onSetSide: (String) -> Unit) {
    var totalDx = remember { 0f }
    Box(
        modifier = Modifier
            .width(46.dp)
            .fillMaxHeight()
            .clip(RoundedCornerShape(6.dp))
            .background(Color(0xFF1E293B))
            .border(1.dp, Color(0xFF38BDF8), RoundedCornerShape(6.dp))
            .pointerInput(Unit) {
                detectDragGestures(
                    onDragStart = { totalDx = 0f },
                    onDrag = { change, drag ->
                        change.consume()
                        totalDx += drag.x
                    },
                    onDragEnd = {
                        if (totalDx > 32f) onSetSide(SidePanelSide.RIGHT.name)
                        else if (totalDx < -32f) onSetSide(SidePanelSide.LEFT.name)
                    }
                )
            },
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(Icons.Filled.DragIndicator, null, tint = Color(0xFF38BDF8), modifier = Modifier.size(12.dp))
            Text(label, fontSize = 8.sp, color = RkTextPrimary, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun DraggableNavBlock(label: String, onSetNav: (String) -> Unit) {
    var totalDy = remember { 0f }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(20.dp)
            .clip(RoundedCornerShape(5.dp))
            .background(RkProGold.copy(0.2f))
            .border(1.dp, RkProGold.copy(0.75f), RoundedCornerShape(5.dp))
            .pointerInput(Unit) {
                detectDragGestures(
                    onDragStart = { totalDy = 0f },
                    onDrag = { change, drag ->
                        change.consume()
                        totalDy += drag.y
                    },
                    onDragEnd = {
                        if (totalDy > 24f) onSetNav(NavBarPosition.BOTTOM.name)
                        else if (totalDy < -24f) onSetNav(NavBarPosition.TOP.name)
                    }
                )
            },
        contentAlignment = Alignment.Center
    ) {
        Text(label, fontSize = 8.5.sp, color = RkProGold, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun DraggableToolbarChip(
    label: String,
    onSetPos: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var totalDx = remember { 0f }
    var totalDy = remember { 0f }
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(5.dp))
            .background(RkSuccess.copy(0.2f))
            .border(1.dp, RkSuccess.copy(0.8f), RoundedCornerShape(5.dp))
            .pointerInput(Unit) {
                detectDragGestures(
                    onDragStart = { totalDx = 0f; totalDy = 0f },
                    onDrag = { change, drag ->
                        change.consume()
                        totalDx += drag.x
                        totalDy += drag.y
                    },
                    onDragEnd = {
                        if (abs(totalDx) > abs(totalDy) && abs(totalDx) > 28f) {
                            onSetPos(if (totalDx > 0f) ToolbarPosition.RIGHT.name else ToolbarPosition.LEFT.name)
                        } else if (abs(totalDy) > 24f) {
                            onSetPos(if (totalDy > 0f) ToolbarPosition.BOTTOM.name else ToolbarPosition.TOP.name)
                        }
                    }
                )
            },
        contentAlignment = Alignment.Center
    ) {
        Text(label, fontSize = 8.5.sp, color = RkSuccess, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun LayoutToggleRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(title, style = MaterialTheme.typography.bodySmall, color = RkTextPrimary)
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(checkedTrackColor = RkPrimaryRed, checkedThumbColor = Color.White)
        )
    }
}
