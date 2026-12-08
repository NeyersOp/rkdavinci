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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Diamond
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.PlayCircleOutline
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.media.EffectCategory
import com.example.media.EffectDefinition
import com.example.media.EffectsRegistry
import com.example.model.AppliedEffectInstance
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
import com.example.ui.theme.RkSuccess
import com.example.ui.theme.RkTextPrimary
import com.example.ui.theme.RkTextSecondary
import com.example.viewmodel.EditorViewModel

private enum class EffectsBrowserFilter(val label: String) {
    ALL("All"),
    FEATURED("Featured"),
    FAVORITES("Favorites"),
    RECENTS("Recents"),
    MOST_USED("Most Used"),
    STACK("Clip Stack"),
    PACKS("VFX Packs")
}

@Composable
fun EffectsLibraryPanel(
    selectedClip: TimelineClip?,
    viewModel: EditorViewModel,
    compact: Boolean = false,
    onClose: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val allEffects by EffectsRegistry.effects.collectAsStateWithLifecycle()
    val favoriteIds by EffectsRegistry.favoriteIds.collectAsStateWithLifecycle()
    val recentIds by EffectsRegistry.recentIds.collectAsStateWithLifecycle()
    val usageCounts by EffectsRegistry.usageCounts.collectAsStateWithLifecycle()
    val installedPacks by EffectsRegistry.installedPackIds.collectAsStateWithLifecycle()

    var searchQuery by remember { mutableStateOf("") }
    var activeFilter by remember { mutableStateOf(EffectsBrowserFilter.ALL) }
    var selectedCategory by remember { mutableStateOf<EffectCategory?>(null) }
    var offlineOnly by remember { mutableStateOf(false) }

    var previewEffect by remember { mutableStateOf<EffectDefinition?>(null) }
    var previewIntensity by remember(previewEffect?.id) {
        mutableFloatStateOf(previewEffect?.defaultIntensity ?: 0.65f)
    }
    var previewParam1 by remember(previewEffect?.id) { mutableFloatStateOf(0.5f) }
    var previewParam2 by remember(previewEffect?.id) { mutableFloatStateOf(0.5f) }
    var showFullScreenPreview by remember { mutableStateOf(false) }

    var showImportDialog by remember { mutableStateOf(false) }
    var customJsonText by remember {
        mutableStateOf("""{"name":"Neon Pulse Pro","category":"NEON","kernel":"NEON_GLOW","intensity":0.8,"description":"Custom glowing crimson aura"}""")
    }

    val filteredEffects = remember(
        allEffects, favoriteIds, recentIds, usageCounts,
        searchQuery, activeFilter, selectedCategory, offlineOnly
    ) {
        val base = when (activeFilter) {
            EffectsBrowserFilter.FEATURED -> allEffects.filter { it.featured }
            EffectsBrowserFilter.FAVORITES -> allEffects.filter { it.id in favoriteIds }
            EffectsBrowserFilter.RECENTS -> recentIds.mapNotNull { id -> allEffects.firstOrNull { it.id == id } }
            EffectsBrowserFilter.MOST_USED -> EffectsRegistry.mostUsedEffects()
            else -> allEffects
        }
        val byOffline = if (offlineOnly) base.filter { it.worksOffline } else base
        val byCat = if (selectedCategory != null && activeFilter == EffectsBrowserFilter.ALL) {
            byOffline.filter { it.category == selectedCategory }
        } else byOffline
        if (searchQuery.isBlank()) byCat
        else byCat.filter {
            it.name.contains(searchQuery, ignoreCase = true) ||
                it.category.label.contains(searchQuery, ignoreCase = true) ||
                it.description.contains(searchQuery, ignoreCase = true)
        }
    }

    val stack = selectedClip?.effectsStack.orEmpty()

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
                Icon(Icons.Filled.AutoFixHigh, contentDescription = null, tint = RkNeonRed, modifier = Modifier.size(18.dp))
                Column {
                    Text(
                        "Effects Library (${allEffects.size})",
                        style = MaterialTheme.typography.titleSmall,
                        color = RkTextPrimary
                    )
                    Text(
                        if (selectedClip != null) "Target: ${selectedClip.title} (${stack.size} stacked)"
                        else "Tap any effect to preview Before/After or apply",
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
                    border = BorderStroke(1.dp, if (offlineOnly) RkNeonRed else RkBorder),
                    modifier = Modifier.testTag("effects_offline_filter_toggle")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Icon(
                            Icons.Filled.CloudOff,
                            contentDescription = "Offline Effects Only",
                            tint = if (offlineOnly) RkNeonRed else RkTextSecondary,
                            modifier = Modifier.size(12.dp)
                        )
                        Text(
                            "Offline",
                            fontSize = 10.sp,
                            color = if (offlineOnly) RkTextPrimary else RkTextSecondary
                        )
                    }
                }
                IconButton(
                    onClick = { showImportDialog = true },
                    modifier = Modifier
                        .size(34.dp)
                        .testTag("effects_import_custom_button")
                ) {
                    Icon(Icons.Filled.UploadFile, contentDescription = "Import Custom Effect", tint = RkSoftRed, modifier = Modifier.size(18.dp))
                }
                if (onClose != null) {
                    IconButton(onClick = onClose, modifier = Modifier.size(34.dp)) {
                        Icon(Icons.Filled.Close, contentDescription = "Close Effects", tint = RkTextSecondary, modifier = Modifier.size(18.dp))
                    }
                }
            }
        }

        // Inline Live Before/After Effect Preview when user selects an effect to inspect
        previewEffect?.let { fx ->
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = RkPanel,
                border = BorderStroke(1.dp, RkNeonRed.copy(alpha = 0.55f)),
                modifier = Modifier.fillMaxWidth().testTag("effect_live_preview_card")
            ) {
                Column(
                    modifier = Modifier.padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(fx.name, style = MaterialTheme.typography.titleSmall, color = RkTextPrimary)
                            Text(
                                fx.description.ifBlank { "${fx.category.label} real-time video effect" },
                                style = MaterialTheme.typography.labelSmall,
                                color = RkTextSecondary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        IconButton(onClick = { previewEffect = null }, modifier = Modifier.size(30.dp)) {
                            Icon(Icons.Filled.Close, contentDescription = "Dismiss Effect Preview", tint = RkTextSecondary, modifier = Modifier.size(16.dp))
                        }
                    }

                    UnifiedAssetPreviewPlayer(
                        target = AssetPreviewTarget.Effect(
                            definition = fx,
                            intensity = previewIntensity,
                            param1 = previewParam1,
                            param2 = previewParam2
                        ),
                        onRequestFullScreen = { showFullScreenPreview = true }
                    )

                    RkLabeledSlider(
                        label = "Intensity",
                        value = previewIntensity,
                        valueRange = 0f..1f,
                        displayValue = "${(previewIntensity * 100).toInt()}%",
                        onValueChange = { previewIntensity = it }
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = {
                                viewModel.addEffectToSelectedClip(fx.copy(defaultIntensity = previewIntensity))
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = RkPrimaryRed),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            modifier = Modifier.weight(1f).testTag("effect_preview_apply_clip")
                        ) {
                            Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Apply to Clip", fontSize = 11.sp)
                        }
                        Surface(
                            onClick = { viewModel.applyEffectToActiveNode(fx.id) },
                            shape = RoundedCornerShape(10.dp),
                            color = RkBackground,
                            border = BorderStroke(1.dp, RkProGold.copy(alpha = 0.7f)),
                            modifier = Modifier.weight(0.75f).testTag("effect_preview_apply_node")
                        ) {
                            Text(
                                "Apply to Node",
                                fontSize = 11.sp,
                                color = RkProGold,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(vertical = 9.dp, horizontal = 8.dp)
                            )
                        }
                    }
                }
            }
        }

        // Search box
        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            placeholder = { Text("Search ${allEffects.size}+ effects & categories...", style = MaterialTheme.typography.bodySmall) },
            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null, tint = RkTextSecondary, modifier = Modifier.size(16.dp)) },
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("effects_search_field")
        )

        // Mode Filter Row
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(EffectsBrowserFilter.entries) { mode ->
                val label = when (mode) {
                    EffectsBrowserFilter.STACK -> "Stack (${stack.size})"
                    EffectsBrowserFilter.FAVORITES -> "Favorites (${favoriteIds.size})"
                    else -> mode.label
                }
                FilterChip(
                    selected = activeFilter == mode,
                    onClick = {
                        activeFilter = mode
                        if (mode != EffectsBrowserFilter.ALL) selectedCategory = null
                    },
                    label = { Text(label, style = MaterialTheme.typography.labelSmall) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = RkDeepRedGlow,
                        selectedLabelColor = RkTextPrimary,
                        containerColor = RkPanelElevated,
                        labelColor = RkTextSecondary
                    )
                )
            }
        }

        // Category Row when browsing All
        if (activeFilter == EffectsBrowserFilter.ALL) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                item {
                    CategoryPill(
                        label = "All",
                        selected = selectedCategory == null,
                        onClick = { selectedCategory = null }
                    )
                }
                items(EffectCategory.entries) { cat ->
                    CategoryPill(
                        label = cat.label,
                        selected = selectedCategory == cat,
                        onClick = { selectedCategory = cat }
                    )
                }
            }
        }

        // Main Content Body
        when (activeFilter) {
            EffectsBrowserFilter.STACK -> {
                if (stack.isEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = RkPanelElevated,
                        border = BorderStroke(1.dp, RkBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text("No Effects Stacked on Selected Clip", style = MaterialTheme.typography.labelMedium, color = RkTextPrimary)
                            Text("Switch to 'All' to preview and stack multiple real-time effects with keyframes.", style = MaterialTheme.typography.bodySmall, color = RkTextSecondary)
                        }
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = if (compact) 230.dp else 420.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(stack, key = { it.id }) { fx ->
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
            }

            EffectsBrowserFilter.PACKS -> {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = if (compact) 230.dp else 420.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(EffectsRegistry.expandablePacks, key = { it.id }) { pack ->
                        val isInstalled = pack.id in installedPacks
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = RkPanelElevated,
                            border = BorderStroke(1.dp, if (isInstalled) RkSuccess.copy(0.55f) else RkNeonRed.copy(0.45f)),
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
                                    Text(
                                        if (pack.worksOfflineAfterInstall) "Works offline after install" else "Requires internet",
                                        fontSize = 10.sp,
                                        color = RkSuccess
                                    )
                                }
                                Spacer(Modifier.width(8.dp))
                                Button(
                                    onClick = { viewModel.installEffectPack(pack.id) },
                                    enabled = !isInstalled,
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = RkPrimaryRed),
                                    modifier = Modifier.testTag("install_fx_pack_${pack.id}")
                                ) {
                                    Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(14.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text(if (isInstalled) "Installed" else "Install (${pack.effectCount})", fontSize = 11.sp)
                                }
                            }
                        }
                    }
                }
            }

            else -> {
                if (filteredEffects.isEmpty()) {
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
                                when (activeFilter) {
                                    EffectsBrowserFilter.MOST_USED -> "No Usage History Yet"
                                    EffectsBrowserFilter.FAVORITES -> "No Favorite Effects Yet"
                                    EffectsBrowserFilter.RECENTS -> "No Recently Used Effects"
                                    else -> "No Matching Effects"
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = RkTextPrimary
                            )
                            Text(
                                when (activeFilter) {
                                    EffectsBrowserFilter.MOST_USED -> "Your real most-used effects appear here automatically as you edit."
                                    else -> "Try clearing your search or category filter."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = RkTextSecondary
                            )
                        }
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = if (compact) 230.dp else 440.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(filteredEffects, key = { it.id }) { effect ->
                            val isFav = effect.id in favoriteIds
                            val isApplied = stack.any { it.effectId == effect.id }
                            val uses = usageCounts[effect.id] ?: 0
                            EffectCatalogRow(
                                definition = effect,
                                isFavorite = isFav,
                                isApplied = isApplied,
                                usageCount = uses,
                                onPreview = {
                                    previewEffect = effect
                                    EffectsRegistry.recordRecent(effect.id)
                                },
                                onToggleFavorite = { EffectsRegistry.toggleFavorite(effect.id) },
                                onApply = { viewModel.addEffectToSelectedClip(effect) },
                                onApplyToNode = { viewModel.applyEffectToActiveNode(effect.id) }
                            )
                        }
                    }
                }
            }
        }
    }

    if (showFullScreenPreview && previewEffect != null) {
        val fx = previewEffect!!
        FullScreenAssetPreviewDialog(
            target = AssetPreviewTarget.Effect(
                definition = fx,
                intensity = previewIntensity,
                param1 = previewParam1,
                param2 = previewParam2
            ),
            title = fx.name,
            subtitle = fx.description.ifBlank { "${fx.category.label} • Real-time GPU/Export effect" },
            primaryActionLabel = "Apply Effect to Selected Clip",
            onPrimaryAction = { viewModel.addEffectToSelectedClip(fx.copy(defaultIntensity = previewIntensity)) },
            secondaryActionLabel = "Apply Effect to Active Color Node",
            onSecondaryAction = { viewModel.applyEffectToActiveNode(fx.id) },
            onDismiss = { showFullScreenPreview = false }
        )
    }

    if (showImportDialog) {
        AlertDialog(
            onDismissRequest = { showImportDialog = false },
            containerColor = RkPanel,
            title = { Text("Import Custom Effect Asset (JSON)", color = RkTextPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Register a validated custom effect definition into the RK DaVinci Effects Registry.",
                        style = MaterialTheme.typography.bodySmall,
                        color = RkTextSecondary
                    )
                    OutlinedTextField(
                        value = customJsonText,
                        onValueChange = { customJsonText = it },
                        minLines = 3,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.importCustomEffectAsset(customJsonText)
                        showImportDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = RkPrimaryRed)
                ) {
                    Text("Import Effect")
                }
            },
            dismissButton = {
                TextButton(onClick = { showImportDialog = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun CategoryPill(label: String, selected: Boolean, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(999.dp),
        color = if (selected) RkPrimaryRed else RkBackground,
        border = BorderStroke(1.dp, if (selected) RkNeonRed else RkBorder)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = if (selected) RkTextPrimary else RkTextSecondary,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
        )
    }
}

@Composable
private fun EffectCatalogRow(
    definition: EffectDefinition,
    isFavorite: Boolean,
    isApplied: Boolean,
    usageCount: Int,
    onPreview: () -> Unit,
    onToggleFavorite: () -> Unit,
    onApply: () -> Unit,
    onApplyToNode: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = if (isApplied) RkDeepRedGlow.copy(alpha = 0.55f) else RkPanelElevated,
        border = BorderStroke(1.dp, if (isApplied) RkNeonRed else RkBorder),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onPreview)
            .testTag("effect_item_${definition.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Downsampled real footage thumbnail with live effect look
            Box(modifier = Modifier.size(46.dp, 36.dp)) {
                AssetSampleThumbnail(
                    sampleSceneKey = definition.sampleSceneKey,
                    accentArgb = definition.accentArgb,
                    effectDefinition = definition,
                    modifier = Modifier.matchParentSize()
                )
                Icon(
                    Icons.Filled.PlayCircleOutline,
                    contentDescription = "Preview ${definition.name}",
                    tint = Color.White.copy(alpha = 0.88f),
                    modifier = Modifier
                        .align(Alignment.Center)
                        .size(16.dp)
                )
            }

            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        definition.name,
                        style = MaterialTheme.typography.labelMedium,
                        color = RkTextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (definition.featured) {
                        Icon(
                            Icons.Filled.Star,
                            contentDescription = "Featured",
                            tint = RkProGold,
                            modifier = Modifier.size(11.dp)
                        )
                    }
                }
                Text(
                    definition.description.ifBlank { "${definition.category.label} • ${definition.param1Label}" },
                    style = MaterialTheme.typography.labelSmall,
                    color = RkTextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(definition.category.label, fontSize = 9.sp, color = RkSoftRed)
                    Text(
                        if (definition.worksOffline) "• Offline" else "• Online",
                        fontSize = 9.sp,
                        color = if (definition.worksOffline) RkSuccess else RkProGold
                    )
                    if (usageCount > 0) {
                        Text("• Used ${usageCount}x", fontSize = 9.sp, color = RkTextSecondary)
                    }
                }
            }

            IconButton(onClick = onToggleFavorite, modifier = Modifier.size(28.dp)) {
                Icon(
                    imageVector = if (isFavorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                    contentDescription = "Favorite ${definition.name}",
                    tint = if (isFavorite) RkNeonRed else RkTextSecondary,
                    modifier = Modifier.size(15.dp)
                )
            }

            Surface(
                onClick = onApplyToNode,
                shape = RoundedCornerShape(8.dp),
                color = RkBackground,
                border = BorderStroke(1.dp, RkProGold.copy(alpha = 0.65f)),
                modifier = Modifier.testTag("effect_apply_node_${definition.id}")
            ) {
                Text(
                    "Node",
                    fontSize = 10.sp,
                    color = RkProGold,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 5.dp)
                )
            }

            Surface(
                onClick = onApply,
                shape = RoundedCornerShape(8.dp),
                color = RkPrimaryRed
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Filled.Add, contentDescription = null, tint = Color.White, modifier = Modifier.size(12.dp))
                    Text("Clip", fontSize = 10.sp, color = Color.White, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
fun AppliedEffectStackCard(
    instance: AppliedEffectInstance,
    onToggleEnabled: () -> Unit,
    onIntensityChange: (Float) -> Unit,
    onParam1Change: (Float) -> Unit,
    onParam2Change: (Float) -> Unit,
    onParam3Change: (Float) -> Unit,
    onKeyframe: () -> Unit,
    onReset: () -> Unit,
    onRemove: () -> Unit
) {
    val def = remember(instance.effectId) { EffectsRegistry.findById(instance.effectId) }
    var expanded by remember { mutableStateOf(true) }

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = RkPanelElevated,
        border = BorderStroke(1.dp, if (instance.enabled) RkNeonRed.copy(0.6f) else RkBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { expanded = !expanded },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .clip(CircleShape)
                            .background(Color(def?.accentArgb ?: 0xFFFF003CL))
                    )
                    Text(
                        instance.name.ifBlank { def?.name ?: "Effect" },
                        style = MaterialTheme.typography.labelMedium,
                        color = if (instance.enabled) RkTextPrimary else RkTextSecondary
                    )
                    if (instance.keyframes.isNotEmpty()) {
                        Text(
                            "${instance.keyframes.size} KF",
                            fontSize = 10.sp,
                            color = RkProGold,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onKeyframe, modifier = Modifier.size(30.dp)) {
                        Icon(Icons.Filled.Diamond, contentDescription = "Keyframe Effect", tint = RkProGold, modifier = Modifier.size(15.dp))
                    }
                    IconButton(onClick = onReset, modifier = Modifier.size(30.dp)) {
                        Icon(Icons.Filled.Refresh, contentDescription = "Reset Effect", tint = RkTextSecondary, modifier = Modifier.size(15.dp))
                    }
                    IconButton(onClick = onRemove, modifier = Modifier.size(30.dp)) {
                        Icon(Icons.Filled.Delete, contentDescription = "Remove Effect", tint = RkSoftRed, modifier = Modifier.size(15.dp))
                    }
                    Switch(
                        checked = instance.enabled,
                        onCheckedChange = { onToggleEnabled() },
                        colors = SwitchDefaults.colors(checkedThumbColor = RkNeonRed, checkedTrackColor = RkDeepRedGlow)
                    )
                }
            }

            if (expanded && instance.enabled) {
                RkLabeledSlider(
                    label = "Intensity",
                    value = instance.intensity,
                    valueRange = 0f..1f,
                    displayValue = "${(instance.intensity * 100).toInt()}%",
                    onValueChange = onIntensityChange
                )
                RkLabeledSlider(
                    label = def?.param1Label ?: "Param 1",
                    value = instance.param1,
                    valueRange = 0f..1f,
                    displayValue = "${(instance.param1 * 100).toInt()}%",
                    onValueChange = onParam1Change
                )
                RkLabeledSlider(
                    label = def?.param2Label ?: "Param 2",
                    value = instance.param2,
                    valueRange = 0f..1f,
                    displayValue = "${(instance.param2 * 100).toInt()}%",
                    onValueChange = onParam2Change
                )
                RkLabeledSlider(
                    label = def?.param3Label ?: "Param 3",
                    value = instance.param3,
                    valueRange = 0f..1f,
                    displayValue = "${(instance.param3 * 100).toInt()}%",
                    onValueChange = onParam3Change
                )
            }
        }
    }
}
