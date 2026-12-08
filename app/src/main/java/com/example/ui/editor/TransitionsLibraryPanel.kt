package com.example.ui.editor

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PlayCircleOutline
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.media.TransitionCategory
import com.example.media.TransitionDefinition
import com.example.media.TransitionsRegistry
import com.example.model.CustomTransitionPreset
import com.example.model.TimelineClip
import com.example.model.TransitionDirection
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
import com.example.ui.theme.RkSuccess
import com.example.ui.theme.RkTextPrimary
import com.example.ui.theme.RkTextSecondary
import com.example.viewmodel.EditorViewModel

private enum class TransitionsTab(val label: String) {
    ALL("All"),
    FEATURED("Featured"),
    FAVORITES("Favorites"),
    RECENTS("Recents"),
    MOST_USED("Most Used"),
    PRESETS("Presets"),
    PACKS("Packs")
}

@Composable
fun TransitionsLibraryPanel(
    selectedClip: TimelineClip?,
    customPresets: List<CustomTransitionPreset>,
    viewModel: EditorViewModel,
    compact: Boolean = false,
    onClose: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val allTransitions by TransitionsRegistry.transitions.collectAsStateWithLifecycle()
    val favoriteIds by TransitionsRegistry.favoriteIds.collectAsStateWithLifecycle()
    val recentIds by TransitionsRegistry.recentIds.collectAsStateWithLifecycle()
    val usageCounts by TransitionsRegistry.usageCounts.collectAsStateWithLifecycle()
    val installedPacks by TransitionsRegistry.installedPackIds.collectAsStateWithLifecycle()

    var searchQuery by remember { mutableStateOf("") }
    var activeTab by remember { mutableStateOf(TransitionsTab.ALL) }
    var selectedCategory by remember { mutableStateOf<TransitionCategory?>(null) }
    var offlineOnly by remember { mutableStateOf(false) }

    var durationMs by remember(selectedClip?.id, selectedClip?.transitionDurationMs) {
        mutableLongStateOf(selectedClip?.transitionDurationMs ?: 600L)
    }
    var selectedDirection by remember(selectedClip?.id, selectedClip?.transitionDirection) {
        mutableStateOf(
            runCatching { TransitionDirection.valueOf(selectedClip?.transitionDirection ?: "LEFT") }
                .getOrDefault(TransitionDirection.LEFT)
        )
    }
    var intensity by remember(selectedClip?.id, selectedClip?.transitionIntensity) {
        mutableFloatStateOf(selectedClip?.transitionIntensity ?: 1f)
    }

    var previewTransition by remember { mutableStateOf<TransitionDefinition?>(null) }
    var showFullScreenPreview by remember { mutableStateOf(false) }
    var showSavePresetDialog by remember { mutableStateOf(false) }
    var presetNameInput by remember { mutableStateOf("") }

    val filtered = remember(
        allTransitions, favoriteIds, recentIds, usageCounts,
        searchQuery, activeTab, selectedCategory, offlineOnly
    ) {
        val base = when (activeTab) {
            TransitionsTab.FEATURED -> allTransitions.filter { it.featured }
            TransitionsTab.FAVORITES -> allTransitions.filter { it.id in favoriteIds }
            TransitionsTab.RECENTS -> recentIds.mapNotNull { id -> allTransitions.firstOrNull { it.id == id } }
            TransitionsTab.MOST_USED -> TransitionsRegistry.mostUsedTransitions()
            else -> allTransitions
        }
        val byOffline = if (offlineOnly) base.filter { it.worksOffline } else base
        val byCat = if (selectedCategory != null && activeTab == TransitionsTab.ALL) {
            byOffline.filter { it.category == selectedCategory }
        } else byOffline
        if (searchQuery.isBlank()) byCat
        else byCat.filter {
            it.name.contains(searchQuery, ignoreCase = true) ||
                it.category.label.contains(searchQuery, ignoreCase = true) ||
                it.description.contains(searchQuery, ignoreCase = true)
        }
    }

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
                Icon(Icons.Filled.SwapHoriz, contentDescription = null, tint = RkNeonRed, modifier = Modifier.size(18.dp))
                Column {
                    Text("Transitions (${allTransitions.size})", style = MaterialTheme.typography.titleSmall, color = RkTextPrimary)
                    Text(
                        selectedClip?.let { "Clip: ${it.title} • ${it.transitionId.replace('_', ' ')}" }
                            ?: "Tap any transition for live two-clip preview",
                        style = MaterialTheme.typography.labelSmall,
                        color = RkTextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    onClick = { offlineOnly = !offlineOnly },
                    shape = RoundedCornerShape(8.dp),
                    color = if (offlineOnly) RkDeepRedGlow else RkPanelElevated,
                    border = BorderStroke(1.dp, if (offlineOnly) RkNeonRed else RkBorder)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Icon(
                            Icons.Filled.CloudOff,
                            contentDescription = "Offline Transitions",
                            tint = if (offlineOnly) RkNeonRed else RkTextSecondary,
                            modifier = Modifier.size(12.dp)
                        )
                        Text("Offline", fontSize = 10.sp, color = if (offlineOnly) RkTextPrimary else RkTextSecondary)
                    }
                }
                IconButton(
                    onClick = {
                        val activeDef = selectedClip?.transitionId?.let { TransitionsRegistry.findById(it) }
                            ?: allTransitions.firstOrNull { it.id == "smooth_zoom" }
                            ?: allTransitions.firstOrNull()
                        previewTransition = activeDef
                        viewModel.previewSelectedClipTransition()
                    },
                    modifier = Modifier
                        .size(34.dp)
                        .testTag("transition_preview_button")
                ) {
                    Icon(Icons.Filled.PlayArrow, contentDescription = "Live Preview Transition", tint = RkNeonRed, modifier = Modifier.size(18.dp))
                }
                IconButton(
                    onClick = {
                        presetNameInput = "My Transition ${customPresets.size + 1}"
                        showSavePresetDialog = true
                    },
                    modifier = Modifier.size(34.dp)
                ) {
                    Icon(Icons.Filled.BookmarkAdd, contentDescription = "Save Transition Preset", tint = RkSoftRed, modifier = Modifier.size(17.dp))
                }
                if (onClose != null) {
                    IconButton(onClick = onClose, modifier = Modifier.size(34.dp)) {
                        Icon(Icons.Filled.Close, contentDescription = "Close Transitions", tint = RkTextSecondary, modifier = Modifier.size(18.dp))
                    }
                }
            }
        }

        // Inline Live Two-Clip Transition Preview Card
        previewTransition?.let { def ->
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = RkPanel,
                border = BorderStroke(1.dp, RkNeonRed.copy(alpha = 0.55f)),
                modifier = Modifier.fillMaxWidth().testTag("transition_live_preview_card")
            ) {
                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(def.name, style = MaterialTheme.typography.titleSmall, color = RkTextPrimary)
                            Text(
                                def.description.ifBlank { "${def.category.label} transition" },
                                style = MaterialTheme.typography.labelSmall,
                                color = RkTextSecondary,
                                maxLines = 2
                            )
                        }
                        IconButton(onClick = { previewTransition = null }, modifier = Modifier.size(28.dp)) {
                            Icon(Icons.Filled.Close, contentDescription = "Dismiss Transition Preview", tint = RkTextSecondary, modifier = Modifier.size(16.dp))
                        }
                    }

                    UnifiedAssetPreviewPlayer(
                        target = AssetPreviewTarget.Transition(
                            definition = def,
                            durationMs = durationMs,
                            direction = selectedDirection,
                            intensity = intensity
                        ),
                        onRequestFullScreen = { showFullScreenPreview = true }
                    )

                    Button(
                        onClick = {
                            TransitionsRegistry.recordRecent(def.id)
                            viewModel.applyRegistryTransition(
                                definition = def,
                                durationMs = durationMs,
                                direction = selectedDirection,
                                intensity = intensity
                            )
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = RkPrimaryRed),
                        modifier = Modifier.fillMaxWidth().testTag("transition_preview_apply_button")
                    ) {
                        Text("Apply '${def.name}' to Timeline Clip", fontSize = 12.sp)
                    }
                }
            }
        }

        // Active Transition Tuning Controls
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = RkPanelElevated,
            border = BorderStroke(1.dp, RkBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                RkLabeledSlider(
                    label = "Duration",
                    value = durationMs.toFloat(),
                    valueRange = 150f..2200f,
                    displayValue = "${"%.2f".format(durationMs / 1000f)}s",
                    onValueChange = { v ->
                        durationMs = v.toLong()
                        selectedClip?.let { clip ->
                            val curDef = TransitionsRegistry.findById(clip.transitionId)
                            if (curDef != null) {
                                viewModel.applyRegistryTransition(curDef, durationMs, selectedDirection, intensity)
                            }
                        }
                    }
                )
                RkLabeledSlider(
                    label = "Intensity",
                    value = intensity,
                    valueRange = 0.25f..1.5f,
                    displayValue = "${(intensity * 100).toInt()}%",
                    onValueChange = { v ->
                        intensity = v
                        selectedClip?.let { clip ->
                            val curDef = TransitionsRegistry.findById(clip.transitionId)
                            if (curDef != null) {
                                viewModel.applyRegistryTransition(curDef, durationMs, selectedDirection, intensity)
                            }
                        }
                    }
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    items(TransitionDirection.entries) { dir ->
                        Surface(
                            onClick = {
                                selectedDirection = dir
                                selectedClip?.let { clip ->
                                    TransitionsRegistry.findById(clip.transitionId)?.let { def ->
                                        viewModel.applyRegistryTransition(def, durationMs, dir, intensity)
                                    }
                                }
                            },
                            shape = RoundedCornerShape(8.dp),
                            color = if (selectedDirection == dir) RkDeepRedGlow else RkBackground,
                            border = BorderStroke(1.dp, if (selectedDirection == dir) RkNeonRed else RkBorder)
                        ) {
                            Text(
                                dir.label,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (selectedDirection == dir) RkTextPrimary else RkTextSecondary,
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }
        }

        // Search + Tabs
        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            placeholder = { Text("Search ${allTransitions.size}+ transitions...", style = MaterialTheme.typography.bodySmall) },
            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null, tint = RkTextSecondary, modifier = Modifier.size(16.dp)) },
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("transitions_search_field")
        )

        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(TransitionsTab.entries) { tab ->
                FilterChip(
                    selected = activeTab == tab,
                    onClick = {
                        activeTab = tab
                        if (tab != TransitionsTab.ALL) selectedCategory = null
                    },
                    label = {
                        val txt = when (tab) {
                            TransitionsTab.PRESETS -> "Presets (${customPresets.size})"
                            TransitionsTab.FAVORITES -> "Favorites (${favoriteIds.size})"
                            else -> tab.label
                        }
                        Text(txt, style = MaterialTheme.typography.labelSmall)
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = RkDeepRedGlow,
                        selectedLabelColor = RkTextPrimary,
                        containerColor = RkPanelElevated,
                        labelColor = RkTextSecondary
                    )
                )
            }
        }

        if (activeTab == TransitionsTab.ALL) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                item {
                    TransitionCategoryChip("All", selectedCategory == null) { selectedCategory = null }
                }
                items(TransitionCategory.entries) { cat ->
                    TransitionCategoryChip(cat.label, selectedCategory == cat) { selectedCategory = cat }
                }
            }
        }

        when (activeTab) {
            TransitionsTab.PRESETS -> {
                if (customPresets.isEmpty()) {
                    Text(
                        "Apply a transition and tap the Bookmark icon above to save reusable custom transition presets.",
                        style = MaterialTheme.typography.bodySmall,
                        color = RkTextSecondary
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = if (compact) 180.dp else 340.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(customPresets, key = { it.id }) { preset ->
                            Surface(
                                onClick = { viewModel.applyCustomTransitionPreset(preset) },
                                shape = RoundedCornerShape(10.dp),
                                color = RkPanelElevated,
                                border = BorderStroke(1.dp, RkBorder),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column {
                                        Text(preset.name, style = MaterialTheme.typography.labelMedium, color = RkTextPrimary)
                                        Text(
                                            "${preset.transitionId.replace('_', ' ')} • ${preset.durationMs}ms • ${preset.direction}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = RkTextSecondary
                                        )
                                    }
                                    Text("Apply", style = MaterialTheme.typography.labelMedium, color = RkNeonRed)
                                }
                            }
                        }
                    }
                }
            }

            TransitionsTab.PACKS -> {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = if (compact) 180.dp else 340.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(TransitionsRegistry.expandablePacks, key = { it.id }) { pack ->
                        val isInstalled = pack.id in installedPacks
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = RkPanelElevated,
                            border = BorderStroke(1.dp, if (isInstalled) RkSuccess.copy(0.55f) else RkNeonRed.copy(0.5f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(pack.name, style = MaterialTheme.typography.titleSmall, color = RkTextPrimary)
                                    Text(pack.description, style = MaterialTheme.typography.bodySmall, color = RkTextSecondary)
                                }
                                Spacer(Modifier.width(8.dp))
                                Button(
                                    onClick = { viewModel.installTransitionPack(pack.id) },
                                    enabled = !isInstalled,
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = RkPrimaryRed)
                                ) {
                                    Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(14.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text(if (isInstalled) "Installed" else "Install (${pack.transitions.size})", fontSize = 11.sp)
                                }
                            }
                        }
                    }
                }
            }

            else -> {
                if (filtered.isEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = RkPanelElevated,
                        border = BorderStroke(1.dp, RkBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                when (activeTab) {
                                    TransitionsTab.MOST_USED -> "No Transition Usage Yet"
                                    TransitionsTab.FAVORITES -> "No Favorite Transitions"
                                    TransitionsTab.RECENTS -> "No Recent Transitions"
                                    else -> "No Matching Transitions"
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = RkTextPrimary
                            )
                            Text(
                                if (activeTab == TransitionsTab.MOST_USED)
                                    "Your real most-used transitions appear here automatically."
                                else "Adjust your search or category filter.",
                                style = MaterialTheme.typography.bodySmall,
                                color = RkTextSecondary
                            )
                        }
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = if (compact) 200.dp else 380.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(filtered, key = { it.id }) { item ->
                            val isSelected = selectedClip?.transitionId == item.id
                            val isFav = item.id in favoriteIds
                            val uses = usageCounts[item.id] ?: 0
                            TransitionCatalogRow(
                                definition = item,
                                isSelected = isSelected,
                                isFavorite = isFav,
                                usageCount = uses,
                                onPreview = {
                                    previewTransition = item
                                    durationMs = item.defaultDurationMs
                                    selectedDirection = item.defaultDirection
                                },
                                onToggleFavorite = { TransitionsRegistry.toggleFavorite(item.id) },
                                onApply = {
                                    TransitionsRegistry.recordRecent(item.id)
                                    viewModel.applyRegistryTransition(
                                        definition = item,
                                        durationMs = durationMs,
                                        direction = selectedDirection,
                                        intensity = intensity
                                    )
                                }
                            )
                        }
                    }
                }
            }
        }
    }

    if (showFullScreenPreview && previewTransition != null) {
        val def = previewTransition!!
        FullScreenAssetPreviewDialog(
            target = AssetPreviewTarget.Transition(
                definition = def,
                durationMs = durationMs,
                direction = selectedDirection,
                intensity = intensity
            ),
            title = def.name,
            subtitle = "${def.category.label} • ${durationMs}ms • ${def.description}",
            primaryActionLabel = "Apply Transition to Selected Clip",
            onPrimaryAction = {
                TransitionsRegistry.recordRecent(def.id)
                viewModel.applyRegistryTransition(def, durationMs, selectedDirection, intensity)
            },
            onDismiss = { showFullScreenPreview = false }
        )
    }

    if (showSavePresetDialog) {
        AlertDialog(
            onDismissRequest = { showSavePresetDialog = false },
            containerColor = RkPanel,
            title = { Text("Save Transition Preset", color = RkTextPrimary) },
            text = {
                OutlinedTextField(
                    value = presetNameInput,
                    onValueChange = { presetNameInput = it },
                    label = { Text("Preset Name") },
                    singleLine = true
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.saveCustomTransitionPreset(presetNameInput)
                        showSavePresetDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = RkPrimaryRed)
                ) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { showSavePresetDialog = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun TransitionCategoryChip(label: String, selected: Boolean, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(999.dp),
        color = if (selected) RkPrimaryRed else RkBackground,
        border = BorderStroke(1.dp, if (selected) RkNeonRed else RkBorder)
    ) {
        Text(
            label,
            style = MaterialTheme.typography.labelSmall,
            color = if (selected) RkTextPrimary else RkTextSecondary,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
        )
    }
}

@Composable
private fun TransitionCatalogRow(
    definition: TransitionDefinition,
    isSelected: Boolean,
    isFavorite: Boolean,
    usageCount: Int,
    onPreview: () -> Unit,
    onToggleFavorite: () -> Unit,
    onApply: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = if (isSelected) RkDeepRedGlow else RkPanelElevated,
        border = BorderStroke(1.dp, if (isSelected) RkNeonRed else RkBorder),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onPreview)
            .testTag("transition_item_${definition.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(modifier = Modifier.size(46.dp, 36.dp)) {
                AssetSampleThumbnail(
                    sampleSceneKey = "cinema_street",
                    accentArgb = definition.accentArgb,
                    modifier = Modifier.matchParentSize()
                )
                Icon(
                    Icons.Filled.PlayCircleOutline,
                    contentDescription = "Preview ${definition.name}",
                    tint = Color.White.copy(alpha = 0.9f),
                    modifier = Modifier.align(Alignment.Center).size(16.dp)
                )
            }

            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        definition.name,
                        style = MaterialTheme.typography.labelMedium,
                        color = RkTextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (definition.featured) {
                        Icon(Icons.Filled.Star, contentDescription = "Featured", tint = RkProGold, modifier = Modifier.size(11.dp))
                    }
                }
                Text(
                    definition.description.ifBlank { "${definition.category.label} • ${definition.defaultDurationMs}ms" },
                    style = MaterialTheme.typography.labelSmall,
                    color = RkTextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    Text("${definition.category.label} • ${definition.defaultDurationMs}ms", fontSize = 9.sp, color = RkSoftRed)
                    if (usageCount > 0) {
                        Text("• Used ${usageCount}x", fontSize = 9.sp, color = RkTextSecondary)
                    }
                }
            }

            IconButton(onClick = onToggleFavorite, modifier = Modifier.size(30.dp)) {
                Icon(
                    imageVector = if (isFavorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                    contentDescription = "Favorite ${definition.name}",
                    tint = if (isFavorite) RkNeonRed else RkTextSecondary,
                    modifier = Modifier.size(15.dp)
                )
            }

            OutlinedButton(
                onClick = onApply,
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                border = BorderStroke(1.dp, if (isSelected) RkNeonRed else RkBorder)
            ) {
                Text(if (isSelected) "Active" else "Apply", fontSize = 11.sp, color = RkTextPrimary)
            }
        }
    }
}
