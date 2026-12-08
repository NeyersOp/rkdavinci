package com.example.ui.editor

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.material.icons.filled.AccountTree
import androidx.compose.material.icons.filled.Flip
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.LinkOff
import androidx.compose.material.icons.filled.RotateRight
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Warning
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.BlendModeOption
import com.example.model.ProjectData
import com.example.model.TextAnimationPreset
import com.example.model.TimelineClip
import com.example.model.TrackType
import com.example.model.TransitionDirection
import com.example.model.WorkspacePage
import com.example.ui.components.RkLabeledSlider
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
import com.example.ui.theme.RkWarning
import com.example.viewmodel.EditorViewModel
import java.io.File

private enum class UniversalInspectorSection(val label: String) {
    AUTO("Context"),
    EFFECTS("Effects"),
    KEY_MASK("Key & Mask"),
    TRANSITION("Transition"),
    KEYFRAMES("Keyframes"),
    NODE("Fusion Node")
}

private val TEXT_SWATCHES = listOf(
    0xFFFFFFFFL, 0xFFFF102AL, 0xFFFFD54FL, 0xFF38BDF8L, 0xFF22C55EL, 0xFFF472B6L
)

/**
 * Universal Context-Adaptive Inspector usable both docked in Landscape and
 * detached inside a Floating PiP Window.
 * Adapts automatically to Video/Image Clip, Text Clip, Effect Stack, Transition, or Fusion Node.
 */
@Composable
fun UniversalInspectorPanel(
    project: ProjectData,
    activeWorkspace: WorkspacePage,
    selectedClip: TimelineClip?,
    selectedNodeId: String?,
    playheadMs: Long,
    viewModel: EditorViewModel,
    onRelinkMediaRequest: (String) -> Unit = {},
    modifier: Modifier = Modifier
) {
    var section by remember(activeWorkspace) {
        mutableStateOf(
            if (activeWorkspace == WorkspacePage.FUSION) UniversalInspectorSection.NODE
            else UniversalInspectorSection.AUTO
        )
    }

    val selectedNode = remember(project.fusionGraph.nodes, selectedNodeId) {
        project.fusionGraph.nodes.firstOrNull { it.id == selectedNodeId } ?: project.fusionGraph.nodes.firstOrNull()
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(4.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                Icon(Icons.Filled.Tune, contentDescription = null, tint = RkNeonRed, modifier = Modifier.size(15.dp))
                Text("Universal Inspector", style = MaterialTheme.typography.titleSmall, color = RkTextPrimary)
            }
            val badgeText = when {
                section == UniversalInspectorSection.NODE -> selectedNode?.label ?: "Node"
                selectedClip != null -> "${selectedClip.trackType} • ${selectedClip.title}"
                else -> "No Selection"
            }
            Text(
                badgeText,
                style = MaterialTheme.typography.labelSmall,
                color = RkSoftRed,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        LazyRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            items(UniversalInspectorSection.entries) { s ->
                val title = if (s == UniversalInspectorSection.EFFECTS && selectedClip != null) {
                    "FX (${selectedClip.effectsStack.size})"
                } else s.label
                FilterChip(
                    selected = section == s,
                    onClick = { section = s },
                    label = { Text(title, fontSize = 10.sp) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = RkDeepRedGlow,
                        selectedLabelColor = RkTextPrimary,
                        containerColor = RkBackground,
                        labelColor = RkTextSecondary
                    ),
                    modifier = Modifier.testTag("universal_inspector_${s.name.lowercase()}")
                )
            }
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            when (section) {
                UniversalInspectorSection.AUTO -> {
                    if (selectedClip == null) {
                        Text(
                            "Select any Video, Image, Text, Overlay, or Audio clip to inspect its adaptive properties.",
                            style = MaterialTheme.typography.bodySmall,
                            color = RkTextSecondary
                        )
                    } else if (selectedClip.trackType == TrackType.TEXT.name && selectedClip.textStyle != null) {
                        TextClipInspectorContent(clip = selectedClip, viewModel = viewModel)
                    } else {
                        VideoClipInspectorContent(
                            clip = selectedClip,
                            viewModel = viewModel,
                            onRelinkMediaRequest = onRelinkMediaRequest
                        )
                    }
                }

                UniversalInspectorSection.EFFECTS -> {
                    if (selectedClip == null || selectedClip.effectsStack.isEmpty()) {
                        Text(
                            "No stacked effects on the selected clip. Add effects from the Effects Library.",
                            style = MaterialTheme.typography.bodySmall,
                            color = RkTextSecondary
                        )
                    } else {
                        selectedClip.effectsStack.forEach { fx ->
                            AppliedEffectStackCard(
                                instance = fx,
                                onToggleEnabled = { viewModel.toggleEffectInStack(fx.id) },
                                onIntensityChange = { v -> viewModel.updateEffectInStack(fx.id) { it.copy(intensity = v) } },
                                onParam1Change = { v -> viewModel.updateEffectInStack(fx.id) { it.copy(param1 = v) } },
                                onParam2Change = { v -> viewModel.updateEffectInStack(fx.id) { it.copy(param2 = v) } },
                                onParam3Change = { v -> viewModel.updateEffectInStack(fx.id) { it.copy(param3 = v) } },
                                onKeyframe = { viewModel.addEffectKeyframe(fx.id) },
                                onReset = { viewModel.resetEffectInStack(fx.id) },
                                onRemove = { viewModel.removeEffectFromStack(fx.id) }
                            )
                        }
                    }
                }

                UniversalInspectorSection.KEY_MASK -> {
                    val grade = selectedClip?.clipColorGrade ?: project.colorGrade
                    val dk = grade.deltaKeyer
                    val mm = grade.magicMask
                    Text("Delta Keyer / Chroma Key", style = MaterialTheme.typography.labelMedium, color = RkNeonRed)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Enable Delta Keyer", style = MaterialTheme.typography.labelSmall, color = RkTextPrimary)
                        Switch(
                            checked = dk.enabled,
                            onCheckedChange = { en ->
                                viewModel.updateDeltaKeyer { it.copy(enabled = en) }
                                if (en) viewModel.activateViewerToolMode(com.example.model.ViewerToolMode.DELTA_KEYER)
                            },
                            colors = SwitchDefaults.colors(checkedTrackColor = RkPrimaryRed)
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        listOf("Green", "Blue", "Custom").forEach { p ->
                            FilterChip(
                                selected = dk.preset.equals(p, ignoreCase = true),
                                onClick = { viewModel.applyDeltaKeyerPreset(p) },
                                label = { Text(p, fontSize = 10.sp) }
                            )
                        }
                        FilterChip(
                            selected = dk.mattePreview,
                            onClick = { viewModel.updateDeltaKeyer { it.copy(enabled = true, mattePreview = !it.mattePreview) } },
                            label = { Text("Matte", fontSize = 10.sp) }
                        )
                    }
                    RkLabeledSlider("Threshold", dk.threshold, 0.05f..0.8f, "${(dk.threshold * 100).toInt()}%") { v ->
                        viewModel.scrubDeltaKeyer { it.copy(enabled = true, threshold = v) }
                    }
                    RkLabeledSlider("Softness", dk.softness, 0.01f..0.6f, "${(dk.softness * 100).toInt()}%") { v ->
                        viewModel.scrubDeltaKeyer { it.copy(enabled = true, softness = v) }
                    }
                    RkLabeledSlider("Spill Suppress", dk.spillSuppression, 0f..1f, "${(dk.spillSuppression * 100).toInt()}%") { v ->
                        viewModel.scrubDeltaKeyer { it.copy(enabled = true, spillSuppression = v) }
                    }
                    RkLabeledSlider("Despill", dk.despill, 0f..1f, "${(dk.despill * 100).toInt()}%") { v ->
                        viewModel.scrubDeltaKeyer { it.copy(enabled = true, despill = v) }
                    }
                    RkLabeledSlider("Edge Refine", dk.edgeRefinement, 0f..1f, "${(dk.edgeRefinement * 100).toInt()}%") { v ->
                        viewModel.scrubDeltaKeyer { it.copy(enabled = true, edgeRefinement = v) }
                    }
                    RkLabeledSlider("Clean Black", dk.cleanBlack, 0f..0.75f, "${(dk.cleanBlack * 100).toInt()}%") { v ->
                        viewModel.scrubDeltaKeyer { it.copy(enabled = true, cleanBlack = v) }
                    }
                    RkLabeledSlider("Clean White", dk.cleanWhite, 0f..0.75f, "${(dk.cleanWhite * 100).toInt()}%") { v ->
                        viewModel.scrubDeltaKeyer { it.copy(enabled = true, cleanWhite = v) }
                    }
                    RkLabeledSlider("FG Gain", dk.foregroundGain, 0.2f..2f, "${(dk.foregroundGain * 100).toInt()}%") { v ->
                        viewModel.scrubDeltaKeyer { it.copy(enabled = true, foregroundGain = v) }
                    }
                    RkLabeledSlider("BG Gain", dk.backgroundGain, 0f..2f, "${(dk.backgroundGain * 100).toInt()}%") { v ->
                        viewModel.scrubDeltaKeyer { it.copy(enabled = true, backgroundGain = v) }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        listOf("Studio Dark", "Solid Color", "Transparent").forEach { mode ->
                            FilterChip(
                                selected = dk.bgReplaceMode == mode,
                                onClick = { viewModel.updateDeltaKeyer { it.copy(enabled = true, bgReplaceMode = mode) } },
                                label = { Text(mode.substringBefore(" "), fontSize = 9.5.sp) }
                            )
                        }
                    }

                    HorizontalDivider(color = RkBorder)
                    Text("Magic Mask & Subject Isolation", style = MaterialTheme.typography.labelMedium, color = RkNeonRed)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Enable Magic Mask (${(mm.maskCoverageRatio * 100).toInt()}%)", style = MaterialTheme.typography.labelSmall, color = RkTextPrimary)
                        Switch(
                            checked = mm.enabled,
                            onCheckedChange = { en ->
                                viewModel.updateMagicMask { it.copy(enabled = en, showOverlay = en) }
                                if (en) viewModel.activateViewerToolMode(com.example.model.ViewerToolMode.MAGIC_MASK)
                            },
                            colors = SwitchDefaults.colors(checkedTrackColor = RkPrimaryRed)
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        OutlinedButton(onClick = { viewModel.runAutoMagicMask("Person") }, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 3.dp)) {
                            Text("Person", fontSize = 10.sp)
                        }
                        OutlinedButton(onClick = { viewModel.runAutoMagicMask("Object") }, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 3.dp)) {
                            Text("Object", fontSize = 10.sp)
                        }
                        OutlinedButton(onClick = { viewModel.runRealMotionTrack() }, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 3.dp)) {
                            Text("Track", fontSize = 10.sp)
                        }
                    }
                    RkLabeledSlider("Mask Feather", mm.feather, 0f..1f, "${(mm.feather * 100).toInt()}%") { v ->
                        viewModel.scrubMagicMask { it.copy(enabled = true, feather = v) }
                    }
                    RkLabeledSlider("Edge Refine", mm.edgeRefine, 0f..1f, "${(mm.edgeRefine * 100).toInt()}%") { v ->
                        viewModel.scrubMagicMask { it.copy(enabled = true, edgeRefine = v) }
                    }
                    RkLabeledSlider("BG Cutout Dim", mm.backgroundDim, 0f..1f, "${(mm.backgroundDim * 100).toInt()}%") { v ->
                        viewModel.scrubMagicMask { it.copy(enabled = true, isolateSubject = true, backgroundDim = v) }
                    }
                }

                UniversalInspectorSection.TRANSITION -> {
                    if (selectedClip == null) {
                        Text("Select a clip to edit its Transition duration, direction, and intensity.", style = MaterialTheme.typography.bodySmall, color = RkTextSecondary)
                    } else {
                        Text("Active Transition: ${selectedClip.transitionId.replace('_', ' ')}", style = MaterialTheme.typography.labelMedium, color = RkSoftRed)
                        RkLabeledSlider("Duration", selectedClip.transitionDurationMs.toFloat(), 150f..2500f, "${selectedClip.transitionDurationMs}ms") { v ->
                            viewModel.updateSelectedClip { it.copy(transitionDurationMs = v.toLong()) }
                        }
                        RkLabeledSlider("Intensity", selectedClip.transitionIntensity, 0.1f..1.5f, "${(selectedClip.transitionIntensity * 100).toInt()}%") { v ->
                            viewModel.updateSelectedClip { it.copy(transitionIntensity = v) }
                        }
                        Text("Direction", style = MaterialTheme.typography.labelSmall, color = RkTextSecondary)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                            items(TransitionDirection.entries) { dir ->
                                FilterChip(
                                    selected = selectedClip.transitionDirection == dir.name,
                                    onClick = { viewModel.updateSelectedClip { it.copy(transitionDirection = dir.name) } },
                                    label = { Text(dir.label, fontSize = 10.sp) },
                                    colors = FilterChipDefaults.filterChipColors(selectedContainerColor = RkPrimaryRed)
                                )
                            }
                        }
                    }
                }

                UniversalInspectorSection.KEYFRAMES -> {
                    KeyframeGraphPanel(
                        selectedClip = selectedClip,
                        playheadMs = playheadMs,
                        viewModel = viewModel
                    )
                }

                UniversalInspectorSection.NODE -> {
                    if (selectedNode == null) {
                        Text("Select a Fusion node to inspect its parameters, inputs, and outputs.", style = MaterialTheme.typography.bodySmall, color = RkTextSecondary)
                    } else {
                        val incoming = project.fusionGraph.connections.filter { it.toNodeId == selectedNode.id }
                        val outgoing = project.fusionGraph.connections.filter { it.fromNodeId == selectedNode.id }
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = RkPanelElevated,
                            border = BorderStroke(1.dp, RkBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Icon(Icons.Filled.AccountTree, null, tint = RkNeonRed, modifier = Modifier.size(15.dp))
                                    Text(selectedNode.label, style = MaterialTheme.typography.labelLarge, color = RkTextPrimary)
                                }
                                Text("Type: ${selectedNode.type.replace('_', ' ')}", style = MaterialTheme.typography.labelSmall, color = RkSoftRed)
                                Text("Inputs: ${incoming.size} • Outputs: ${outgoing.size} • Status: ${if (selectedNode.enabled) "Active" else "Bypassed"}", style = MaterialTheme.typography.labelSmall, color = RkTextSecondary)
                                if (selectedNode.groupName.isNotBlank()) {
                                    Text("Group: ${selectedNode.groupName}", style = MaterialTheme.typography.labelSmall, color = RkProGold)
                                }
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Enable Processing", style = MaterialTheme.typography.labelMedium, color = RkTextPrimary)
                            Switch(
                                checked = selectedNode.enabled,
                                onCheckedChange = { en -> viewModel.updateFusionNode(selectedNode.id) { it.copy(enabled = en) } },
                                colors = SwitchDefaults.colors(checkedTrackColor = RkPrimaryRed)
                            )
                        }
                        RkLabeledSlider("Primary Strength", selectedNode.param1, 0f..1f, "${(selectedNode.param1 * 100).toInt()}%") { v ->
                            viewModel.updateFusionNode(selectedNode.id) { it.copy(param1 = v) }
                        }
                        RkLabeledSlider("Secondary Param", selectedNode.param2, -1f..1f, "${"%+.2f".format(selectedNode.param2)}") { v ->
                            viewModel.updateFusionNode(selectedNode.id) { it.copy(param2 = v) }
                        }
                        RkLabeledSlider("Tertiary Param", selectedNode.param3, -1f..1f, "${"%+.2f".format(selectedNode.param3)}") { v ->
                            viewModel.updateFusionNode(selectedNode.id) { it.copy(param3 = v) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun VideoClipInspectorContent(
    clip: TimelineClip,
    viewModel: EditorViewModel,
    onRelinkMediaRequest: (String) -> Unit
) {
    val missingMedia = clip.mediaPath.isNotBlank() && !File(clip.mediaPath).exists()
    if (missingMedia) {
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = RkWarning.copy(alpha = 0.14f),
            border = BorderStroke(1.dp, RkWarning),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.padding(8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.weight(1f)) {
                    Icon(Icons.Filled.Warning, null, tint = RkWarning, modifier = Modifier.size(16.dp))
                    Text("Missing source media file", style = MaterialTheme.typography.labelSmall, color = RkWarning)
                }
                OutlinedButton(
                    onClick = { onRelinkMediaRequest(clip.id) },
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                    border = BorderStroke(1.dp, RkWarning)
                ) { Text("Relink", fontSize = 10.sp, color = RkWarning) }
            }
        }
    }

    Text("Transform", style = MaterialTheme.typography.labelSmall, color = RkSoftRed)
    RkLabeledSlider("Pos X", clip.offsetX, -1f..1f, "${(clip.offsetX * 100).toInt()}%") { v ->
        viewModel.updateSelectedClip { it.copy(offsetX = v) }
    }
    RkLabeledSlider("Pos Y", clip.offsetY, -1f..1f, "${(clip.offsetY * 100).toInt()}%") { v ->
        viewModel.updateSelectedClip { it.copy(offsetY = v) }
    }
    RkLabeledSlider("Scale", clip.scale, 0.2f..3.5f, "${"%.2f".format(clip.scale)}x") { v ->
        viewModel.updateSelectedClip { it.copy(scale = v) }
    }
    RkLabeledSlider("Rotation", clip.rotationDeg, -180f..180f, "${clip.rotationDeg.toInt()}°") { v ->
        viewModel.updateSelectedClip { it.copy(rotationDeg = v) }
    }
    RkLabeledSlider("Opacity", clip.opacity, 0f..1f, "${(clip.opacity * 100).toInt()}%") { v ->
        viewModel.updateSelectedClip { it.copy(opacity = v) }
    }

    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        OutlinedButton(
            onClick = { viewModel.updateSelectedClip { it.copy(rotationDeg = (it.rotationDeg + 90f) % 360f) } },
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
            border = BorderStroke(1.dp, RkBorder)
        ) {
            Icon(Icons.Filled.RotateRight, null, modifier = Modifier.size(13.dp))
            Spacer(Modifier.width(3.dp))
            Text("90°", fontSize = 10.sp)
        }
        OutlinedButton(
            onClick = { viewModel.updateSelectedClip { it.copy(flipH = !it.flipH) } },
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
            border = BorderStroke(1.dp, RkBorder)
        ) {
            Icon(Icons.Filled.Flip, null, modifier = Modifier.size(13.dp))
            Spacer(Modifier.width(3.dp))
            Text("Flip H", fontSize = 10.sp)
        }
        OutlinedButton(
            onClick = { viewModel.toggleSelectedClipAudioLink() },
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
            border = BorderStroke(1.dp, if (clip.audioLinked) RkNeonRed else RkBorder)
        ) {
            Icon(if (clip.audioLinked) Icons.Filled.Link else Icons.Filled.LinkOff, null, modifier = Modifier.size(13.dp))
            Spacer(Modifier.width(3.dp))
            Text(if (clip.audioLinked) "A/V Linked" else "Unlinked", fontSize = 10.sp)
        }
    }

    HorizontalDivider(color = RkBorder)
    Text("Crop", style = MaterialTheme.typography.labelSmall, color = RkSoftRed)
    RkLabeledSlider("Crop Left", clip.cropLeft, 0f..0.45f, "${(clip.cropLeft * 100).toInt()}%") { v ->
        viewModel.updateSelectedClip { it.copy(cropLeft = v) }
    }
    RkLabeledSlider("Crop Right", 1f - clip.cropRight, 0f..0.45f, "${((1f - clip.cropRight) * 100).toInt()}%") { v ->
        viewModel.updateSelectedClip { it.copy(cropRight = (1f - v).coerceAtLeast(clip.cropLeft + 0.1f)) }
    }
    RkLabeledSlider("Crop Top", clip.cropTop, 0f..0.45f, "${(clip.cropTop * 100).toInt()}%") { v ->
        viewModel.updateSelectedClip { it.copy(cropTop = v) }
    }
    RkLabeledSlider("Crop Bottom", 1f - clip.cropBottom, 0f..0.45f, "${((1f - clip.cropBottom) * 100).toInt()}%") { v ->
        viewModel.updateSelectedClip { it.copy(cropBottom = (1f - v).coerceAtLeast(clip.cropTop + 0.1f)) }
    }

    HorizontalDivider(color = RkBorder)
    Text("Speed, Stabilization & Volume", style = MaterialTheme.typography.labelSmall, color = RkSoftRed)
    RkLabeledSlider("Speed", clip.speed, 0.25f..4f, "${"%.2f".format(clip.speed)}x") { viewModel.setClipSpeed(it) }
    RkLabeledSlider("Stabilization", clip.stabilizationStrength, 0f..1f, "${(clip.stabilizationStrength * 100).toInt()}%") {
        viewModel.setSelectedClipStabilization(it)
    }
    RkLabeledSlider("Volume", clip.audio.volume, 0f..1.5f, "${(clip.audio.volume * 100).toInt()}%") { v ->
        viewModel.updateSelectedClip { it.copy(audio = it.audio.copy(volume = v)) }
    }

    Text("Blend Mode", style = MaterialTheme.typography.labelSmall, color = RkSoftRed)
    LazyRow(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        items(BlendModeOption.entries) { bm ->
            Surface(
                onClick = { viewModel.updateSelectedClip { it.copy(blendMode = bm.name) } },
                shape = RoundedCornerShape(6.dp),
                color = if (clip.blendMode == bm.name) RkDeepRedGlow else RkBackground,
                border = BorderStroke(1.dp, if (clip.blendMode == bm.name) RkNeonRed else RkBorder)
            ) {
                Text(bm.label, fontSize = 10.sp, color = RkTextPrimary, modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp))
            }
        }
    }

    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        OutlinedButton(
            onClick = { viewModel.generateProxyForSelectedClip() },
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
            border = BorderStroke(1.dp, RkBorder)
        ) {
            Text(if (clip.proxyPath.isNotBlank()) "Proxy Ready" else "Create Proxy", fontSize = 10.sp, color = RkTextPrimary)
        }
        OutlinedButton(
            onClick = { viewModel.groupSelectedWithPlayheadClips() },
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
            border = BorderStroke(1.dp, RkBorder)
        ) {
            Text(if (clip.groupId != null) "Grouped" else "Group Clips", fontSize = 10.sp, color = RkTextPrimary)
        }
    }
}

@Composable
private fun TextClipInspectorContent(
    clip: TimelineClip,
    viewModel: EditorViewModel
) {
    val style = clip.textStyle ?: return
    OutlinedTextField(
        value = style.content,
        onValueChange = { txt -> viewModel.updateSelectedClip { it.copy(textStyle = style.copy(content = txt), title = txt.take(18)) } },
        label = { Text("Text Content") },
        singleLine = true,
        modifier = Modifier.fillMaxWidth()
    )

    Text("Font Family", style = MaterialTheme.typography.labelSmall, color = RkSoftRed)
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        listOf("Space Grotesk", "Inter", "JetBrains Mono").forEach { font ->
            FilterChip(
                selected = style.fontName == font,
                onClick = { viewModel.updateSelectedClip { it.copy(textStyle = style.copy(fontName = font)) } },
                label = { Text(font.substringBefore(' '), fontSize = 10.sp) },
                colors = FilterChipDefaults.filterChipColors(selectedContainerColor = RkPrimaryRed)
            )
        }
    }

    Text("Text Color", style = MaterialTheme.typography.labelSmall, color = RkSoftRed)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        TEXT_SWATCHES.forEach { argb ->
            Box(
                modifier = Modifier
                    .size(26.dp)
                    .clip(CircleShape)
                    .background(Color(argb))
                    .border(
                        width = if (style.colorArgb == argb) 2.dp else 1.dp,
                        color = if (style.colorArgb == argb) RkNeonRed else RkBorder,
                        shape = CircleShape
                    )
                    .clickable { viewModel.updateSelectedClip { it.copy(textStyle = style.copy(colorArgb = argb)) } }
            )
        }
    }

    RkLabeledSlider("Font Size", style.fontSizeSp, 12f..64f, "${style.fontSizeSp.toInt()}sp") { v ->
        viewModel.updateSelectedClip { it.copy(textStyle = style.copy(fontSizeSp = v)) }
    }
    RkLabeledSlider("Stroke Width", style.strokeWidth, 0f..10f, "${"%.1f".format(style.strokeWidth)}px") { v ->
        viewModel.updateSelectedClip { it.copy(textStyle = style.copy(strokeWidth = v)) }
    }
    RkLabeledSlider("Shadow Blur", style.shadowRadius, 0f..20f, "${style.shadowRadius.toInt()}px") { v ->
        viewModel.updateSelectedClip { it.copy(textStyle = style.copy(shadowRadius = v)) }
    }
    RkLabeledSlider("Position X", clip.offsetX, -1f..1f, "${(clip.offsetX * 100).toInt()}%") { v ->
        viewModel.updateSelectedClip { it.copy(offsetX = v) }
    }
    RkLabeledSlider("Position Y", clip.offsetY, -1f..1f, "${(clip.offsetY * 100).toInt()}%") { v ->
        viewModel.updateSelectedClip { it.copy(offsetY = v) }
    }

    Text("Text Animation", style = MaterialTheme.typography.labelSmall, color = RkSoftRed)
    LazyRow(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        items(TextAnimationPreset.entries) { anim ->
            FilterChip(
                selected = style.animation == anim.name,
                onClick = { viewModel.updateSelectedClip { it.copy(textStyle = style.copy(animation = anim.name)) } },
                label = { Text(anim.label, fontSize = 10.sp) },
                colors = FilterChipDefaults.filterChipColors(selectedContainerColor = RkPrimaryRed)
            )
        }
    }
}
