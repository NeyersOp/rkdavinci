package com.example.ui.editor

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.CompareArrows
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.AcUnit
import androidx.compose.material.icons.rounded.Animation
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.CenterFocusStrong
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.Crop
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Diamond
import androidx.compose.material.icons.rounded.FastRewind
import androidx.compose.material.icons.rounded.FilterVintage
import androidx.compose.material.icons.rounded.Flip
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.PersonRemove
import androidx.compose.material.icons.rounded.RotateRight
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.TimelineClip
import com.example.model.TransitionType
import com.example.model.ViewerToolMode
import com.example.model.WorkspacePage
import com.example.ui.theme.RkBackground
import com.example.ui.theme.RkBorder
import com.example.ui.theme.RkDeepRedGlow
import com.example.ui.theme.RkNeonRed
import com.example.ui.theme.RkPanel
import com.example.ui.theme.RkPanelElevated
import com.example.ui.theme.RkProGold
import com.example.ui.theme.RkSoftRed
import com.example.ui.theme.RkTextPrimary
import com.example.ui.theme.RkTextSecondary
import com.example.viewmodel.EditorViewModel
import kotlin.math.roundToInt

private data class QuickEditToolSpec(
    val id: String,
    val label: String,
    val icon: ImageVector,
    val keywords: String
)

private val ALL_CAPCUT_QUICK_TOOLS = listOf(
    QuickEditToolSpec("split", "Split", Icons.Rounded.ContentCut, "cut razor slice"),
    QuickEditToolSpec("trim", "Trim", Icons.Rounded.Tune, "shorten in out"),
    QuickEditToolSpec("crop", "Crop", Icons.Rounded.Crop, "aspect frame ratio"),
    QuickEditToolSpec("rotate", "Rotate", Icons.Rounded.RotateRight, "angle turn 90"),
    QuickEditToolSpec("flip", "Flip", Icons.Rounded.Flip, "mirror horizontal vertical"),
    QuickEditToolSpec("speed", "Speed", Icons.Rounded.Speed, "slow fast ramp"),
    QuickEditToolSpec("reverse", "Reverse", Icons.Rounded.FastRewind, "backward rewind"),
    QuickEditToolSpec("freeze", "Freeze", Icons.Rounded.AcUnit, "still frame hold"),
    QuickEditToolSpec("duplicate", "Duplicate", Icons.Rounded.ContentCopy, "clone copy"),
    QuickEditToolSpec("delete", "Delete", Icons.Rounded.Delete, "remove ripple"),
    QuickEditToolSpec("volume", "Volume", Icons.AutoMirrored.Rounded.VolumeUp, "audio gain mute"),
    QuickEditToolSpec("fade", "Fade", Icons.Rounded.GraphicEq, "audio fade in out"),
    QuickEditToolSpec("text", "Text", Icons.Rounded.TextFields, "title caption overlay"),
    QuickEditToolSpec("filters", "Filters", Icons.Rounded.FilterVintage, "color look lut"),
    QuickEditToolSpec("transitions", "Transitions", Icons.AutoMirrored.Rounded.CompareArrows, "dissolve wipe zoom"),
    QuickEditToolSpec("animation", "Animation", Icons.Rounded.Animation, "in out combo motion"),
    QuickEditToolSpec("keyframes", "Keyframes", Icons.Rounded.Diamond, "animate curve"),
    QuickEditToolSpec("stabilization", "Stabilization", Icons.Rounded.CenterFocusStrong, "smooth steady"),
    QuickEditToolSpec("bg_removal", "BG Remove", Icons.Rounded.PersonRemove, "background removal magic mask chroma key")
)

/**
 * CapCut-Style Accessible Basic Editing Quick Tools Bar displayed when a clip is selected.
 * Features all 19 core editing tools, instant search, favorites, recently used tracking,
 * and long-press contextual quick controls.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun CapCutQuickToolsBar(
    selectedClip: TimelineClip,
    viewModel: EditorViewModel,
    onOpenEffects: () -> Unit,
    onOpenTransitions: () -> Unit,
    onOpenKeyframes: () -> Unit,
    modifier: Modifier = Modifier
) {
    var showSearch by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var filterMode by remember { mutableStateOf("All") } // All, Favorites, Recents
    var expandedToolId by remember { mutableStateOf<String?>(null) }
    val favoriteIds = remember { mutableStateListOf("split", "crop", "speed", "bg_removal", "keyframes") }
    val recentIds = remember { mutableStateListOf<String>() }

    fun recordRecent(id: String) {
        recentIds.remove(id)
        recentIds.add(0, id)
        if (recentIds.size > 8) recentIds.removeAt(recentIds.lastIndex)
    }

    val visibleTools = remember(searchQuery, filterMode, favoriteIds.toList(), recentIds.toList()) {
        val base = when (filterMode) {
            "Favorites" -> ALL_CAPCUT_QUICK_TOOLS.filter { it.id in favoriteIds }
            "Recents" -> recentIds.mapNotNull { rid -> ALL_CAPCUT_QUICK_TOOLS.firstOrNull { it.id == rid } }
                .ifEmpty { ALL_CAPCUT_QUICK_TOOLS.take(6) }
            else -> ALL_CAPCUT_QUICK_TOOLS
        }
        if (searchQuery.isBlank()) base
        else base.filter {
            it.label.contains(searchQuery, ignoreCase = true) ||
                it.keywords.contains(searchQuery, ignoreCase = true)
        }
    }

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = RkPanel,
        border = BorderStroke(1.dp, RkBorder),
        modifier = modifier
            .fillMaxWidth()
            .testTag("capcut_quick_tools_bar")
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            // Compact header: Clip badge + All / Fav / Recents + Search Toggle
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "QUICK EDIT • ${selectedClip.title.take(14)}",
                        color = RkSoftRed,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold
                    )
                    listOf("All", "Favorites", "Recents").forEach { tab ->
                        val active = filterMode == tab
                        Text(
                            text = tab,
                            color = if (active) Color.White else RkTextSecondary,
                            fontSize = 9.5.sp,
                            fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(if (active) RkDeepRedGlow else Color.Transparent)
                                .clickable { filterMode = tab }
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                                .testTag("quick_tools_filter_${tab.lowercase()}")
                        )
                    }
                }
                Icon(
                    imageVector = Icons.Rounded.Search,
                    contentDescription = "Search Editing Tools",
                    tint = if (showSearch) RkNeonRed else RkTextSecondary,
                    modifier = Modifier
                        .size(18.dp)
                        .clickable { showSearch = !showSearch }
                        .testTag("quick_tools_search_toggle")
                )
            }

            AnimatedVisibility(visible = showSearch) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Search tools (Split, Crop, BG Remove, Speed...)", fontSize = 11.sp) },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = RkNeonRed,
                        unfocusedBorderColor = RkBorder,
                        focusedTextColor = RkTextPrimary,
                        unfocusedTextColor = RkTextPrimary
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(46.dp)
                        .testTag("quick_tools_search_input")
                )
            }

            // Contextual Inline Quick Drawer for Speed / Volume / Fade / Stabilization / BG Removal / Trim / Flip
            AnimatedVisibility(visible = expandedToolId != null) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = RkBackground,
                    border = BorderStroke(1.dp, RkNeonRed.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                        verticalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = ALL_CAPCUT_QUICK_TOOLS.firstOrNull { it.id == expandedToolId }?.label ?: "Tool",
                                color = RkTextPrimary,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Close",
                                color = RkNeonRed,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.clickable { expandedToolId = null }
                            )
                        }
                        when (expandedToolId) {
                            "speed" -> {
                                Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                    listOf(0.25f, 0.5f, 1f, 1.5f, 2f, 4f).forEach { spd ->
                                        QuickMiniChip("${spd}x", kotlin.math.abs(selectedClip.speed - spd) < 0.05f) {
                                            viewModel.setClipSpeed(spd)
                                        }
                                    }
                                }
                            }
                            "volume" -> {
                                Text("Volume: ${(selectedClip.audio.volume * 100).roundToInt()}%", color = RkTextSecondary, fontSize = 10.sp)
                                Slider(
                                    value = selectedClip.audio.volume,
                                    onValueChange = { v -> viewModel.updateSelectedClip { it.copy(audio = it.audio.copy(volume = v)) } },
                                    valueRange = 0f..1.5f,
                                    colors = SliderDefaults.colors(thumbColor = RkNeonRed, activeTrackColor = RkNeonRed),
                                    modifier = Modifier.height(24.dp)
                                )
                            }
                            "fade" -> {
                                Text("Fade In: ${selectedClip.audio.fadeInMs}ms • Fade Out: ${selectedClip.audio.fadeOutMs}ms", color = RkTextSecondary, fontSize = 10.sp)
                                Slider(
                                    value = selectedClip.audio.fadeInMs.toFloat(),
                                    onValueChange = { v -> viewModel.updateSelectedClip { it.copy(audio = it.audio.copy(fadeInMs = v.toLong())) } },
                                    valueRange = 0f..2000f,
                                    colors = SliderDefaults.colors(thumbColor = RkNeonRed, activeTrackColor = RkNeonRed),
                                    modifier = Modifier.height(22.dp)
                                )
                                Slider(
                                    value = selectedClip.audio.fadeOutMs.toFloat(),
                                    onValueChange = { v -> viewModel.updateSelectedClip { it.copy(audio = it.audio.copy(fadeOutMs = v.toLong())) } },
                                    valueRange = 0f..2000f,
                                    colors = SliderDefaults.colors(thumbColor = RkProGold, activeTrackColor = RkProGold),
                                    modifier = Modifier.height(22.dp)
                                )
                            }
                            "stabilization" -> {
                                Text("Stabilization: ${(selectedClip.stabilizationStrength * 100).roundToInt()}%", color = RkTextSecondary, fontSize = 10.sp)
                                Slider(
                                    value = selectedClip.stabilizationStrength,
                                    onValueChange = { viewModel.setSelectedClipStabilization(it) },
                                    valueRange = 0f..1f,
                                    colors = SliderDefaults.colors(thumbColor = RkNeonRed, activeTrackColor = RkNeonRed),
                                    modifier = Modifier.height(24.dp)
                                )
                            }
                            "trim" -> {
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    QuickMiniChip("Trim Start +250ms", false) { viewModel.trimSelectedClip(250L, -250L) }
                                    QuickMiniChip("Trim End -250ms", false) { viewModel.trimSelectedClip(0L, -250L) }
                                    QuickMiniChip("Extend +500ms", false) { viewModel.trimSelectedClip(0L, 500L) }
                                }
                            }
                            "flip" -> {
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    QuickMiniChip("Flip Horizontal", selectedClip.flipH) { viewModel.toggleFlipH() }
                                    QuickMiniChip("Flip Vertical", selectedClip.flipV) { viewModel.toggleFlipV() }
                                }
                            }
                            "bg_removal" -> {
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    QuickMiniChip("Magic Mask Person", false) {
                                        viewModel.activateViewerToolMode(ViewerToolMode.MAGIC_MASK)
                                        viewModel.runAutoMagicMask("Person")
                                    }
                                    QuickMiniChip("Magic Mask Object", false) {
                                        viewModel.activateViewerToolMode(ViewerToolMode.MAGIC_MASK)
                                        viewModel.runAutoMagicMask("Object")
                                    }
                                    QuickMiniChip("Chroma Key", false) {
                                        viewModel.activateViewerToolMode(ViewerToolMode.DELTA_KEYER)
                                        viewModel.applyDeltaKeyerPreset("Green")
                                    }
                                }
                            }
                            else -> Unit
                        }
                    }
                }
            }

            // Horizontal Scrollable 19-Tool Strip
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                visibleTools.forEach { tool ->
                    val isFav = tool.id in favoriteIds
                    val isExpanded = expandedToolId == tool.id
                    Column(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (isExpanded) RkDeepRedGlow else RkPanelElevated)
                            .combinedClickable(
                                onClick = {
                                    recordRecent(tool.id)
                                    when (tool.id) {
                                        "split" -> viewModel.splitSelectedOrPlayheadClip()
                                        "trim" -> expandedToolId = if (expandedToolId == "trim") null else "trim"
                                        "crop" -> viewModel.activateViewerToolMode(ViewerToolMode.CROP)
                                        "rotate" -> viewModel.rotateSelectedClip90()
                                        "flip" -> viewModel.toggleFlipH()
                                        "speed" -> expandedToolId = if (expandedToolId == "speed") null else "speed"
                                        "reverse" -> viewModel.toggleClipReverse()
                                        "freeze" -> viewModel.freezeFrameSelectedClip()
                                        "duplicate" -> viewModel.duplicateSelectedClip()
                                        "delete" -> viewModel.deleteSelectedClip()
                                        "volume" -> expandedToolId = if (expandedToolId == "volume") null else "volume"
                                        "fade" -> expandedToolId = if (expandedToolId == "fade") null else "fade"
                                        "text" -> viewModel.addTextClip("Title Overlay")
                                        "filters" -> {
                                            viewModel.selectWorkspace(WorkspacePage.COLOR)
                                            onOpenEffects()
                                        }
                                        "transitions" -> {
                                            viewModel.applyTransitionToSelectedClip(TransitionType.DISSOLVE, 600L)
                                            onOpenTransitions()
                                        }
                                        "animation" -> {
                                            viewModel.addOrUpdateKeyframeOnSelectedClip()
                                            viewModel.activateViewerToolMode(ViewerToolMode.TRANSFORM)
                                        }
                                        "keyframes" -> {
                                            viewModel.addOrUpdateKeyframeOnSelectedClip()
                                            onOpenKeyframes()
                                        }
                                        "stabilization" -> expandedToolId = if (expandedToolId == "stabilization") null else "stabilization"
                                        "bg_removal" -> {
                                            viewModel.activateViewerToolMode(ViewerToolMode.MAGIC_MASK)
                                            viewModel.runAutoMagicMask("Person")
                                            expandedToolId = "bg_removal"
                                        }
                                    }
                                },
                                onLongClick = {
                                    // Long-press toggles favorite or opens contextual drawer
                                    if (tool.id in listOf("speed", "volume", "fade", "stabilization", "trim", "flip", "bg_removal")) {
                                        expandedToolId = tool.id
                                    } else {
                                        if (isFav) favoriteIds.remove(tool.id) else favoriteIds.add(tool.id)
                                    }
                                }
                            )
                            .padding(horizontal = 10.dp, vertical = 7.dp)
                            .testTag("capcut_tool_${tool.id}"),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Box {
                            Icon(
                                imageVector = tool.icon,
                                contentDescription = tool.label,
                                tint = if (isExpanded) RkNeonRed else RkTextPrimary,
                                modifier = Modifier.size(18.dp)
                            )
                            if (isFav) {
                                Icon(
                                    imageVector = Icons.Rounded.Star,
                                    contentDescription = null,
                                    tint = RkProGold,
                                    modifier = Modifier
                                        .size(8.dp)
                                        .align(Alignment.TopEnd)
                                )
                            }
                        }
                        Text(
                            text = tool.label,
                            color = if (isExpanded) Color.White else RkTextSecondary,
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun QuickMiniChip(label: String, active: Boolean, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(8.dp),
        color = if (active) RkNeonRed else RkPanelElevated,
        border = BorderStroke(1.dp, if (active) RkNeonRed else RkBorder)
    ) {
        Text(
            text = label,
            color = if (active) Color.White else RkTextPrimary,
            fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}
