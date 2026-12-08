package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountTree
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.ColorLens
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.outlined.AccountTree
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.ColorLens
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.AspectRatioOption
import com.example.model.PreviewQuality
import com.example.model.ProjectData
import com.example.model.ResolutionPreset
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

/**
 * Primary 7-destination navigation model for RKeidt:
 * Home, Edit, Fusion, Color, Fairlight, AI Studio, Settings.
 */
enum class RKeidtDestination(
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
) {
    HOME("Home", Icons.Filled.Home, Icons.Outlined.Home, "nav_home"),
    EDIT("Edit", Icons.Filled.Movie, Icons.Outlined.Movie, "nav_edit"),
    FUSION("Fusion", Icons.Filled.AccountTree, Icons.Outlined.AccountTree, "nav_fusion"),
    COLOR("Color", Icons.Filled.ColorLens, Icons.Outlined.ColorLens, "nav_color"),
    FAIRLIGHT("Fairlight", Icons.Filled.GraphicEq, Icons.Outlined.GraphicEq, "nav_fairlight"),
    AI_STUDIO("AI Studio", Icons.Filled.AutoAwesome, Icons.Outlined.AutoAwesome, "nav_ai_studio"),
    SETTINGS("Settings", Icons.Filled.Settings, Icons.Outlined.Settings, "nav_settings")
}

/**
 * Adaptive navigation container: uses a left Studio Navigation Rail on tablets/landscape
 * screens (>= 640.dp wide) and a floating glassmorphic Studio Bottom Dock on handhelds.
 */
@Composable
fun RKeidtAdaptiveShell(
    currentDestination: RKeidtDestination,
    onSelectDestination: (RKeidtDestination) -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable (Modifier) -> Unit
) {
    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val useNavRail = maxWidth >= 640.dp
        if (useNavRail) {
            Row(modifier = Modifier.fillMaxSize()) {
                RKeidtStudioNavRail(
                    current = currentDestination,
                    onSelect = onSelectDestination
                )
                Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    content(Modifier.fillMaxSize())
                }
            }
        } else {
            Column(modifier = Modifier.fillMaxSize()) {
                Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    content(Modifier.fillMaxSize())
                }
                RKeidtStudioBottomBar(
                    current = currentDestination,
                    onSelect = onSelectDestination
                )
            }
        }
    }
}

/**
 * Compact, sleek glassmorphic 7-destination bottom navigation dock for handheld screens.
 * Respects system navigation bar insets and enforces >= 48.dp touch targets.
 */
@Composable
fun RKeidtStudioBottomBar(
    current: RKeidtDestination,
    onSelect: (RKeidtDestination) -> Unit,
    modifier: Modifier = Modifier
) {
    val scrollState = rememberScrollState()
    Surface(
        color = RkPanel.copy(alpha = 0.96f),
        border = BorderStroke(1.dp, RkBorder),
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(scrollState)
                .padding(horizontal = 8.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            RKeidtDestination.entries.forEach { dest ->
                val selected = dest == current
                val tint by animateColorAsState(
                    targetValue = if (selected) Color.White else RkTextSecondary,
                    animationSpec = tween(180),
                    label = "nav_tint_${dest.name}"
                )
                val borderCol by animateColorAsState(
                    targetValue = if (selected) RkNeonRed else Color.Transparent,
                    animationSpec = tween(180),
                    label = "nav_border_${dest.name}"
                )
                Box(
                    modifier = Modifier
                        .widthIn(min = 56.dp)
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(
                            if (selected) {
                                Brush.verticalGradient(
                                    listOf(RkPrimaryRed.copy(alpha = 0.88f), RkDeepRedGlow)
                                )
                            } else {
                                Brush.verticalGradient(listOf(Color.Transparent, Color.Transparent))
                            }
                        )
                        .border(
                            width = if (selected) 1.dp else 0.dp,
                            color = borderCol,
                            shape = RoundedCornerShape(12.dp)
                        )
                        .clickable { onSelect(dest) }
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                        .testTag(dest.testTag),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Icon(
                            imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                            contentDescription = dest.label,
                            tint = tint,
                            modifier = Modifier.size(19.dp)
                        )
                        Text(
                            text = dest.label,
                            fontSize = 10.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            color = tint,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

/**
 * Wide-screen / tablet Studio Navigation Rail for all 7 RKeidt destinations.
 */
@Composable
fun RKeidtStudioNavRail(
    current: RKeidtDestination,
    onSelect: (RKeidtDestination) -> Unit,
    modifier: Modifier = Modifier
) {
    val scrollState = rememberScrollState()
    Surface(
        color = RkPanel.copy(alpha = 0.96f),
        border = BorderStroke(1.dp, RkBorder),
        modifier = modifier
            .width(80.dp)
            .fillMaxHeight()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(scrollState)
                .padding(vertical = 10.dp, horizontal = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            RKeidtLogoMark(size = 28.dp)
            Spacer(Modifier.height(4.dp))
            RKeidtDestination.entries.forEach { dest ->
                val selected = dest == current
                val tint by animateColorAsState(
                    targetValue = if (selected) Color.White else RkTextSecondary,
                    animationSpec = tween(180),
                    label = "rail_tint_${dest.name}"
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(
                            if (selected) {
                                Brush.verticalGradient(
                                    listOf(RkPrimaryRed.copy(alpha = 0.88f), RkDeepRedGlow)
                                )
                            } else {
                                Brush.verticalGradient(listOf(Color.Transparent, Color.Transparent))
                            }
                        )
                        .border(
                            width = if (selected) 1.dp else 0.dp,
                            color = if (selected) RkNeonRed else Color.Transparent,
                            shape = RoundedCornerShape(12.dp)
                        )
                        .clickable { onSelect(dest) }
                        .padding(vertical = 6.dp, horizontal = 4.dp)
                        .testTag("${dest.testTag}_rail"),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Icon(
                            imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                            contentDescription = dest.label,
                            tint = tint,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = dest.label,
                            fontSize = 10.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            color = tint,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

/**
 * Interactive Project Settings dialog available directly inside the RKeidt Editor.
 */
@Composable
fun ProjectSettingsDialog(
    project: ProjectData,
    onDismiss: () -> Unit,
    onRename: (String) -> Unit,
    onSetResolution: (String) -> Unit,
    onSetAspectRatio: (String) -> Unit,
    onSetFrameRate: (Int) -> Unit,
    onSetPreviewQuality: (String) -> Unit,
    onToggleSnap: () -> Unit,
    onToggleMagnetic: () -> Unit,
    onOpenAppSettings: () -> Unit
) {
    var nameDraft by remember(project.id, project.name) { mutableStateOf(project.name) }
    val scrollState = rememberScrollState()

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = RkPanel,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Tune,
                    contentDescription = "Project settings",
                    tint = RkPrimaryRed,
                    modifier = Modifier.size(20.dp)
                )
                Text("Project Settings", color = RkTextPrimary, style = MaterialTheme.typography.titleMedium)
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(scrollState),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedTextField(
                    value = nameDraft,
                    onValueChange = { nameDraft = it },
                    singleLine = true,
                    label = { Text("Project Title") },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("project_settings_name_input")
                )

                Text("Timeline Resolution", style = MaterialTheme.typography.labelMedium, color = RkTextSecondary)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(ResolutionPreset.entries) { preset ->
                        FilterChip(
                            selected = project.resolution == preset.label,
                            onClick = { onSetResolution(preset.label) },
                            label = { Text(preset.label) },
                            colors = FilterChipDefaults.filterChipColors(selectedContainerColor = RkPrimaryRed),
                            modifier = Modifier.testTag("project_res_${preset.label.lowercase()}")
                        )
                    }
                }

                Text("Canvas Aspect Ratio", style = MaterialTheme.typography.labelMedium, color = RkTextSecondary)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(AspectRatioOption.entries) { option ->
                        FilterChip(
                            selected = project.aspectRatio == option.label,
                            onClick = { onSetAspectRatio(option.label) },
                            label = { Text(option.label) },
                            colors = FilterChipDefaults.filterChipColors(selectedContainerColor = RkPrimaryRed),
                            modifier = Modifier.testTag("project_aspect_${option.name.lowercase()}")
                        )
                    }
                }

                Text("Frame Rate (FPS)", style = MaterialTheme.typography.labelMedium, color = RkTextSecondary)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(listOf(24, 25, 30, 50, 60)) { fps ->
                        FilterChip(
                            selected = project.frameRate == fps,
                            onClick = { onSetFrameRate(fps) },
                            label = { Text("$fps") },
                            colors = FilterChipDefaults.filterChipColors(selectedContainerColor = RkPrimaryRed),
                            modifier = Modifier.testTag("project_fps_$fps")
                        )
                    }
                }

                Text("Preview Quality", style = MaterialTheme.typography.labelMedium, color = RkTextSecondary)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    PreviewQuality.entries.forEach { quality ->
                        FilterChip(
                            selected = project.previewQuality == quality.label,
                            onClick = { onSetPreviewQuality(quality.label) },
                            label = { Text(quality.label) },
                            colors = FilterChipDefaults.filterChipColors(selectedContainerColor = RkPrimaryRed),
                            modifier = Modifier.testTag("project_quality_${quality.label.lowercase()}")
                        )
                    }
                }

                HorizontalDivider(color = RkBorder)

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Snap Playhead & Clips", style = MaterialTheme.typography.bodyMedium, color = RkTextPrimary)
                        Text("Magnetically align edits to clip edges", style = MaterialTheme.typography.labelSmall, color = RkTextSecondary)
                    }
                    Switch(
                        checked = project.snapEnabled,
                        onCheckedChange = { onToggleSnap() },
                        colors = SwitchDefaults.colors(checkedThumbColor = RkTextPrimary, checkedTrackColor = RkPrimaryRed),
                        modifier = Modifier.testTag("project_snap_switch")
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Magnetic Timeline", style = MaterialTheme.typography.bodyMedium, color = RkTextPrimary)
                        Text("Auto-close gaps when deleting clips", style = MaterialTheme.typography.labelSmall, color = RkTextSecondary)
                    }
                    Switch(
                        checked = project.magneticTimeline,
                        onCheckedChange = { onToggleMagnetic() },
                        colors = SwitchDefaults.colors(checkedThumbColor = RkTextPrimary, checkedTrackColor = RkPrimaryRed),
                        modifier = Modifier.testTag("project_magnetic_switch")
                    )
                }

                OutlinedButton(
                    onClick = {
                        onDismiss()
                        onOpenAppSettings()
                    },
                    border = BorderStroke(1.dp, RkBorder),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("project_settings_app_settings_button")
                ) {
                    Icon(Icons.Filled.Settings, contentDescription = null, tint = RkSoftRed, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Open Global App Settings", color = RkTextPrimary)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (nameDraft.isNotBlank() && nameDraft.trim() != project.name) {
                        onRename(nameDraft.trim())
                    }
                    onDismiss()
                },
                colors = ButtonDefaults.buttonColors(containerColor = RkPrimaryRed),
                modifier = Modifier.testTag("project_settings_save_button")
            ) {
                Text("Done")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Close", color = RkTextSecondary)
            }
        }
    )
}
