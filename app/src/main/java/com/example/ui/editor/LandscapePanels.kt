package com.example.ui.editor

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Diamond
import androidx.compose.material.icons.filled.Flip
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.RotateRight
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.BlendModeOption
import com.example.model.ProjectData
import com.example.model.TextAnimationPreset
import com.example.model.TimelineClip
import com.example.ui.components.RkLabeledSlider
import com.example.ui.theme.RkBackground
import com.example.ui.theme.RkBorder
import com.example.ui.theme.RkDeepRedGlow
import com.example.ui.theme.RkNeonRed
import com.example.ui.theme.RkPanel
import com.example.ui.theme.RkPanelElevated
import com.example.ui.theme.RkPrimaryRed
import com.example.ui.theme.RkProGold
import com.example.ui.theme.RkSoftRed
import com.example.ui.theme.RkTextPrimary
import com.example.ui.theme.RkTextSecondary
import com.example.viewmodel.EditorViewModel

enum class LandscapeLeftTab(val label: String, val icon: ImageVector) {
    MEDIA("Media", Icons.Filled.Folder),
    EFFECTS("Effects", Icons.Filled.AutoFixHigh),
    TRANSITIONS("Trans.", Icons.Filled.SwapHoriz),
    AUDIO("Audio", Icons.Filled.MusicNote),
    TEXT("Text", Icons.Filled.TextFields),
    AI("AI Tools", Icons.Filled.AutoAwesome)
}

enum class LandscapeInspectorTab(val label: String) {
    TRANSFORM("Transform"),
    EFFECTS_STACK("FX Stack"),
    KEYFRAMES("Keyframes"),
    CLIP("Clip")
}

/**
 * Desktop-style Left Library Panel for Landscape 16:9 Workspace:
 * Media Browser, Massive Effects Library, Transitions Library, Audio Library, Text Library, AI Tools.
 */
@Composable
fun LandscapeLeftLibraryPanel(
    project: ProjectData,
    selectedClip: TimelineClip?,
    activeTab: LandscapeLeftTab,
    onTabSelected: (LandscapeLeftTab) -> Unit,
    viewModel: EditorViewModel,
    onImportVisual: () -> Unit,
    onImportAudio: () -> Unit,
    onOpenAiStudio: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = RkPanel,
        border = BorderStroke(1.dp, RkBorder),
        modifier = modifier.fillMaxHeight()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Compact Tab Strip
            LazyRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                items(LandscapeLeftTab.entries) { tab ->
                    val active = activeTab == tab
                    Surface(
                        onClick = { onTabSelected(tab) },
                        shape = RoundedCornerShape(8.dp),
                        color = if (active) RkDeepRedGlow else RkBackground,
                        border = BorderStroke(1.dp, if (active) RkNeonRed else RkBorder),
                        modifier = Modifier.testTag("landscape_left_tab_${tab.name}")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(tab.icon, contentDescription = null, tint = if (active) RkNeonRed else RkTextSecondary, modifier = Modifier.size(13.dp))
                            Text(tab.label, fontSize = 10.sp, color = if (active) RkTextPrimary else RkTextSecondary)
                        }
                    }
                }
            }

            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                when (activeTab) {
                    LandscapeLeftTab.MEDIA -> {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = onImportVisual,
                                colors = ButtonDefaults.buttonColors(containerColor = RkPrimaryRed),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Import Video / Photo", fontSize = 12.sp)
                            }
                            Text("Stock Media Clips", style = MaterialTheme.typography.labelMedium, color = RkSoftRed)
                            listOf("Neon Cyberpunk Loop", "Sunset Cinema Horizon", "Studio Red Intro").forEach { title ->
                                Surface(
                                    onClick = { viewModel.addGeneratedStockClip(title, 0xFF1A0208.toInt(), 0xFF59041B.toInt(), 0xFFFF003C.toInt()) },
                                    shape = RoundedCornerShape(8.dp),
                                    color = RkPanelElevated,
                                    border = BorderStroke(1.dp, RkBorder),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(title, style = MaterialTheme.typography.labelSmall, color = RkTextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text("+ Add", fontSize = 10.sp, color = RkNeonRed)
                                    }
                                }
                            }
                            Text("Project Clips (${project.clips.size})", style = MaterialTheme.typography.labelMedium, color = RkTextSecondary)
                            project.clips.take(8).forEach { c ->
                                Surface(
                                    onClick = {
                                        viewModel.selectClip(c.id)
                                        viewModel.seekTo(c.startMs)
                                    },
                                    shape = RoundedCornerShape(8.dp),
                                    color = if (c.id == selectedClip?.id) RkDeepRedGlow else RkBackground,
                                    border = BorderStroke(1.dp, if (c.id == selectedClip?.id) RkNeonRed else RkBorder),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        "${c.title} (${"%.1f".format(c.durationMs / 1000f)}s)",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = RkTextPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.padding(8.dp)
                                    )
                                }
                            }
                        }
                    }

                    LandscapeLeftTab.EFFECTS -> {
                        EffectsLibraryPanel(
                            selectedClip = selectedClip,
                            viewModel = viewModel,
                            compact = false
                        )
                    }

                    LandscapeLeftTab.TRANSITIONS -> {
                        TransitionsLibraryPanel(
                            selectedClip = selectedClip,
                            customPresets = project.customTransitionPresets,
                            viewModel = viewModel,
                            compact = false
                        )
                    }

                    LandscapeLeftTab.AUDIO -> {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = onImportAudio,
                                colors = ButtonDefaults.buttonColors(containerColor = RkPrimaryRed),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Filled.MusicNote, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Import Audio / Music", fontSize = 12.sp)
                            }
                            Text("Built-In Sound FX & Music", style = MaterialTheme.typography.labelMedium, color = RkSoftRed)
                            listOf("Cinema Boom Drop", "Whoosh Transition", "Cyber Synth Pulse", "Lo-Fi Beat Loop").forEach { sfx ->
                                Surface(
                                    onClick = { viewModel.addBuiltInSoundFx(sfx, 3.5f) },
                                    shape = RoundedCornerShape(8.dp),
                                    color = RkPanelElevated,
                                    border = BorderStroke(1.dp, RkBorder),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(sfx, style = MaterialTheme.typography.labelSmall, color = RkTextPrimary)
                                        Text("+ Add", fontSize = 10.sp, color = RkNeonRed)
                                    }
                                }
                            }
                        }
                    }

                    LandscapeLeftTab.TEXT -> {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text("Title & Caption Presets", style = MaterialTheme.typography.labelMedium, color = RkSoftRed)
                            listOf(
                                Triple("Cinematic Title", "RKEIDT CINEMA", TextAnimationPreset.FADE),
                                Triple("Lower Third", "DIRECTOR CUT", TextAnimationPreset.SLIDE_UP),
                                Triple("Neon Headline", "NEON STUDIO", TextAnimationPreset.NEON_GLOW),
                                Triple("Typewriter", "SCENE 01 — LIVE", TextAnimationPreset.TYPEWRITER),
                                Triple("Viral Caption", "WATCH THIS!", TextAnimationPreset.POP)
                            ).forEach { (preset, sample, anim) ->
                                Surface(
                                    onClick = { viewModel.addTextClip(sample, preset, anim) },
                                    shape = RoundedCornerShape(8.dp),
                                    color = RkPanelElevated,
                                    border = BorderStroke(1.dp, RkBorder),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(preset, style = MaterialTheme.typography.labelSmall, color = RkTextPrimary)
                                        Text("+ Add", fontSize = 10.sp, color = RkNeonRed)
                                    }
                                }
                            }
                        }
                    }

                    LandscapeLeftTab.AI -> {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text("AI Studio Quick Actions", style = MaterialTheme.typography.labelMedium, color = RkSoftRed)
                            Button(
                                onClick = onOpenAiStudio,
                                colors = ButtonDefaults.buttonColors(containerColor = RkPrimaryRed),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Open Full AI Studio", fontSize = 12.sp)
                            }
                            OutlinedButton(
                                onClick = { viewModel.runAiAutoCaptions(project.name) },
                                border = BorderStroke(1.dp, RkBorder),
                                modifier = Modifier.fillMaxWidth()
                            ) { Text("AI Auto Captions", fontSize = 11.sp, color = RkTextPrimary) }
                            OutlinedButton(
                                onClick = { viewModel.runAiSmartCut() },
                                border = BorderStroke(1.dp, RkBorder),
                                modifier = Modifier.fillMaxWidth()
                            ) { Text("AI Smart Cut & Highlights", fontSize = 11.sp, color = RkTextPrimary) }
                            OutlinedButton(
                                onClick = { viewModel.runAiBeatSync() },
                                border = BorderStroke(1.dp, RkBorder),
                                modifier = Modifier.fillMaxWidth()
                            ) { Text("AI Beat Sync", fontSize = 11.sp, color = RkTextPrimary) }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Desktop-style Right Inspector Panel for Landscape 16:9 Workspace:
 * Transform, Position, Scale, Rotation, Opacity, Speed, Blend Mode, Active FX Stack, Keyframes, Clip Properties.
 */
@Composable
fun LandscapeRightInspectorPanel(
    selectedClip: TimelineClip?,
    playheadMs: Long,
    viewModel: EditorViewModel,
    modifier: Modifier = Modifier
) {
    var activeTab by remember { mutableStateOf(LandscapeInspectorTab.TRANSFORM) }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = RkPanel,
        border = BorderStroke(1.dp, RkBorder),
        modifier = modifier.fillMaxHeight()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    Icon(Icons.Filled.Tune, contentDescription = null, tint = RkNeonRed, modifier = Modifier.size(15.dp))
                    Text("Inspector", style = MaterialTheme.typography.titleSmall, color = RkTextPrimary)
                }
                Text(
                    selectedClip?.title ?: "No Clip",
                    style = MaterialTheme.typography.labelSmall,
                    color = RkTextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            LazyRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                items(LandscapeInspectorTab.entries) { tab ->
                    val label = if (tab == LandscapeInspectorTab.EFFECTS_STACK) {
                        "FX (${selectedClip?.effectsStack?.size ?: 0})"
                    } else tab.label
                    FilterChip(
                        selected = activeTab == tab,
                        onClick = { activeTab = tab },
                        label = { Text(label, fontSize = 10.sp) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = RkDeepRedGlow,
                            selectedLabelColor = RkTextPrimary,
                            containerColor = RkBackground,
                            labelColor = RkTextSecondary
                        )
                    )
                }
            }

            if (selectedClip == null) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        "Select a clip on the timeline to inspect Transform, Blend Mode, Speed, Effects & Keyframes.",
                        style = MaterialTheme.typography.bodySmall,
                        color = RkTextSecondary
                    )
                }
            } else {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    when (activeTab) {
                        LandscapeInspectorTab.TRANSFORM -> {
                            RkLabeledSlider("Position X", selectedClip.offsetX, -1f..1f, "${(selectedClip.offsetX * 100).toInt()}%") { v ->
                                viewModel.updateSelectedClip { it.copy(offsetX = v) }
                            }
                            RkLabeledSlider("Position Y", selectedClip.offsetY, -1f..1f, "${(selectedClip.offsetY * 100).toInt()}%") { v ->
                                viewModel.updateSelectedClip { it.copy(offsetY = v) }
                            }
                            RkLabeledSlider("Scale", selectedClip.scale, 0.25f..3f, "${"%.2f".format(selectedClip.scale)}x") { v ->
                                viewModel.updateSelectedClip { it.copy(scale = v) }
                            }
                            RkLabeledSlider("Rotation", selectedClip.rotationDeg, -180f..180f, "${selectedClip.rotationDeg.toInt()}°") { v ->
                                viewModel.updateSelectedClip { it.copy(rotationDeg = v) }
                            }
                            RkLabeledSlider("Opacity", selectedClip.opacity, 0f..1f, "${(selectedClip.opacity * 100).toInt()}%") { v ->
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
                            }
                            Text("Blend Mode", style = MaterialTheme.typography.labelSmall, color = RkSoftRed)
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                items(BlendModeOption.entries) { bm ->
                                    Surface(
                                        onClick = { viewModel.updateSelectedClip { it.copy(blendMode = bm.name) } },
                                        shape = RoundedCornerShape(6.dp),
                                        color = if (selectedClip.blendMode == bm.name) RkDeepRedGlow else RkBackground,
                                        border = BorderStroke(1.dp, if (selectedClip.blendMode == bm.name) RkNeonRed else RkBorder)
                                    ) {
                                        Text(bm.label, fontSize = 10.sp, color = RkTextPrimary, modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp))
                                    }
                                }
                            }
                        }

                        LandscapeInspectorTab.EFFECTS_STACK -> {
                            if (selectedClip.effectsStack.isEmpty()) {
                                Text("No stacked effects on this clip. Apply effects from the Left Panel.", style = MaterialTheme.typography.bodySmall, color = RkTextSecondary)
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

                        LandscapeInspectorTab.KEYFRAMES -> {
                            KeyframeGraphPanel(
                                selectedClip = selectedClip,
                                playheadMs = playheadMs,
                                viewModel = viewModel
                            )
                        }

                        LandscapeInspectorTab.CLIP -> {
                            RkLabeledSlider("Speed", selectedClip.speed, 0.25f..4f, "${"%.2f".format(selectedClip.speed)}x") {
                                viewModel.setClipSpeed(it)
                            }
                            RkLabeledSlider("Volume", selectedClip.audio.volume, 0f..1.5f, "${(selectedClip.audio.volume * 100).toInt()}%") { v ->
                                viewModel.updateSelectedClip { it.copy(audio = it.audio.copy(volume = v)) }
                            }
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = RkPanelElevated,
                                border = BorderStroke(1.dp, RkBorder),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Text("Clip Properties", style = MaterialTheme.typography.labelSmall, color = RkSoftRed, fontWeight = FontWeight.SemiBold)
                                    Text("Track: ${selectedClip.trackType}", style = MaterialTheme.typography.labelSmall, color = RkTextSecondary)
                                    Text("Duration: ${"%.2f".format(selectedClip.durationMs / 1000f)}s", style = MaterialTheme.typography.labelSmall, color = RkTextSecondary)
                                    Text("Transition: ${selectedClip.transitionId.replace('_', ' ')}", style = MaterialTheme.typography.labelSmall, color = RkTextSecondary)
                                    Text("Reversed: ${if (selectedClip.reversed) "Yes" else "No"} • Frozen: ${if (selectedClip.frozen) "Yes" else "No"}", style = MaterialTheme.typography.labelSmall, color = RkTextSecondary)
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                OutlinedButton(
                                    onClick = { viewModel.toggleClipReverse() },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                    border = BorderStroke(1.dp, RkBorder)
                                ) { Text("Reverse", fontSize = 10.sp) }
                                OutlinedButton(
                                    onClick = { viewModel.freezeFrameSelectedClip() },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                    border = BorderStroke(1.dp, RkBorder)
                                ) { Text("Freeze", fontSize = 10.sp) }
                                OutlinedButton(
                                    onClick = { viewModel.splitSelectedOrPlayheadClip() },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                    border = BorderStroke(1.dp, RkNeonRed)
                                ) { Text("Split", fontSize = 10.sp, color = RkSoftRed) }
                            }
                        }
                    }
                }
            }
        }
    }
}
