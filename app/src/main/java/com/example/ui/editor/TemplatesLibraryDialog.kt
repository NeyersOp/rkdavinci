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
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.AutoAwesomeMotion
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.PlayCircleOutline
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Title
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.media.StudioTemplateDefinition
import com.example.media.TemplateCategory
import com.example.media.TemplatesRegistry
import com.example.ui.theme.JetBrainsMonoFontFamily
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

private enum class TemplatesBrowseTab(val label: String) {
    ALL("All"),
    FEATURED("Featured"),
    FAVORITES("Favorites"),
    RECENTS("Recents"),
    MOST_USED("Most Used"),
    PACKS("Packs")
}

/**
 * Full RK DaVinci Templates Library Modal usable from BOTH Home (apply to new project)
 * and Editor (apply to current project OR create new project).
 */
@Composable
fun TemplatesLibraryDialog(
    onDismiss: () -> Unit,
    onApplyToNewProject: ((StudioTemplateDefinition) -> Unit)? = null,
    onApplyToCurrentProject: ((StudioTemplateDefinition) -> Unit)? = null
) {
    val catalogVersion by TemplatesRegistry.catalogVersion.collectAsStateWithLifecycle()
    val favoriteIds by TemplatesRegistry.favoriteIds.collectAsStateWithLifecycle()
    val recentIds by TemplatesRegistry.recentIds.collectAsStateWithLifecycle()
    val usageCounts by TemplatesRegistry.usageCounts.collectAsStateWithLifecycle()
    val installedPacks by TemplatesRegistry.installedPackIds.collectAsStateWithLifecycle()

    val allTemplates = remember(catalogVersion, installedPacks) { TemplatesRegistry.allTemplates() }

    var searchQuery by remember { mutableStateOf("") }
    var activeTab by remember { mutableStateOf(TemplatesBrowseTab.ALL) }
    var selectedCategory by remember { mutableStateOf<TemplateCategory?>(null) }
    var offlineOnly by remember { mutableStateOf(false) }
    var inspectedTemplate by remember { mutableStateOf<StudioTemplateDefinition?>(null) }
    var showFullScreenPreview by remember { mutableStateOf(false) }

    val filtered = remember(
        allTemplates, favoriteIds, recentIds, usageCounts,
        searchQuery, activeTab, selectedCategory, offlineOnly
    ) {
        val base = when (activeTab) {
            TemplatesBrowseTab.FEATURED -> allTemplates.filter { it.featured }
            TemplatesBrowseTab.FAVORITES -> allTemplates.filter { it.id in favoriteIds }
            TemplatesBrowseTab.RECENTS -> recentIds.mapNotNull { id -> allTemplates.firstOrNull { it.id == id } }
            TemplatesBrowseTab.MOST_USED -> TemplatesRegistry.mostUsedTemplates(24)
            else -> allTemplates
        }
        val byOffline = if (offlineOnly) base.filter { it.worksOffline } else base
        val byCat = if (selectedCategory != null && activeTab == TemplatesBrowseTab.ALL) {
            byOffline.filter { it.category == selectedCategory }
        } else byOffline
        if (searchQuery.isBlank()) byCat
        else byCat.filter {
            it.title.contains(searchQuery, ignoreCase = true) ||
                it.category.label.contains(searchQuery, ignoreCase = true) ||
                it.description.contains(searchQuery, ignoreCase = true)
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            color = RkBackground,
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .testTag("templates_library_dialog")
        ) {
            val detail = inspectedTemplate
            if (detail != null) {
                TemplateDetailView(
                    template = detail,
                    isFavorite = detail.id in favoriteIds,
                    onBack = { inspectedTemplate = null },
                    onClose = onDismiss,
                    onToggleFavorite = { TemplatesRegistry.toggleFavorite(detail.id) },
                    onOpenFullScreen = { showFullScreenPreview = true },
                    onApplyToNewProject = onApplyToNewProject?.let { cb ->
                        {
                            onDismiss()
                            cb(detail)
                        }
                    },
                    onApplyToCurrentProject = onApplyToCurrentProject?.let { cb ->
                        {
                            onDismiss()
                            cb(detail)
                        }
                    }
                )
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // Header
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Filled.AutoAwesomeMotion, contentDescription = null, tint = RkNeonRed, modifier = Modifier.size(22.dp))
                            Column {
                                Text(
                                    "RK DaVinci Templates (${allTemplates.size})",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = RkTextPrimary
                                )
                                Text(
                                    "18 Categories • Multi-slot editable video, text & audio",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = RkTextSecondary
                                )
                            }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            Surface(
                                onClick = { offlineOnly = !offlineOnly },
                                shape = RoundedCornerShape(8.dp),
                                color = if (offlineOnly) RkDeepRedGlow else RkPanelElevated,
                                border = BorderStroke(1.dp, if (offlineOnly) RkNeonRed else RkBorder),
                                modifier = Modifier.testTag("templates_offline_filter_toggle")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(Icons.Filled.CloudOff, contentDescription = null, tint = if (offlineOnly) RkNeonRed else RkTextSecondary, modifier = Modifier.size(13.dp))
                                    Text("Offline", fontSize = 11.sp, color = if (offlineOnly) RkTextPrimary else RkTextSecondary)
                                }
                            }
                            IconButton(onClick = onDismiss, modifier = Modifier.testTag("templates_close_button")) {
                                Icon(Icons.Filled.Close, contentDescription = "Close Templates", tint = RkTextSecondary)
                            }
                        }
                    }

                    // Search
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text("Search Reels, Shorts, Wedding, Cinema, Beat Sync...") },
                        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null, tint = RkTextSecondary) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("templates_search_field")
                    )

                    // Browse Tabs
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(TemplatesBrowseTab.entries) { tab ->
                            val label = when (tab) {
                                TemplatesBrowseTab.FAVORITES -> "Favorites (${favoriteIds.size})"
                                else -> tab.label
                            }
                            FilterChip(
                                selected = activeTab == tab,
                                onClick = {
                                    activeTab = tab
                                    if (tab != TemplatesBrowseTab.ALL) selectedCategory = null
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

                    // Categories Row
                    if (activeTab == TemplatesBrowseTab.ALL) {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            item {
                                TemplateCategoryChip("All Categories", selectedCategory == null) { selectedCategory = null }
                            }
                            items(TemplateCategory.entries) { cat ->
                                TemplateCategoryChip(cat.label, selectedCategory == cat) { selectedCategory = cat }
                            }
                        }
                    }

                    // Body
                    if (activeTab == TemplatesBrowseTab.PACKS) {
                        LazyColumn(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            items(TemplatesRegistry.downloadablePacks, key = { it.id }) { pack ->
                                val isInstalled = pack.id in installedPacks
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = RkPanel,
                                    border = BorderStroke(1.dp, if (isInstalled) RkSuccess.copy(0.6f) else RkNeonRed.copy(0.5f)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(14.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                            Text(pack.name, style = MaterialTheme.typography.titleSmall, color = RkTextPrimary)
                                            Text(pack.description, style = MaterialTheme.typography.bodySmall, color = RkTextSecondary)
                                        }
                                        Spacer(Modifier.width(10.dp))
                                        Button(
                                            onClick = { TemplatesRegistry.installPack(pack.id) },
                                            enabled = !isInstalled,
                                            colors = ButtonDefaults.buttonColors(containerColor = RkPrimaryRed),
                                            modifier = Modifier.testTag("install_template_pack_${pack.id}")
                                        ) {
                                            Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(15.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text(if (isInstalled) "Installed" else "Install (${pack.templates.size})", fontSize = 11.sp)
                                        }
                                    }
                                }
                            }
                        }
                    } else if (filtered.isEmpty()) {
                        Box(
                            modifier = Modifier.weight(1f).fillMaxWidth(),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    when (activeTab) {
                                        TemplatesBrowseTab.MOST_USED -> "No Templates Used Yet"
                                        TemplatesBrowseTab.FAVORITES -> "No Favorite Templates Yet"
                                        TemplatesBrowseTab.RECENTS -> "No Recently Viewed Templates"
                                        else -> "No Matching Templates"
                                    },
                                    style = MaterialTheme.typography.titleSmall,
                                    color = RkTextPrimary
                                )
                                Text(
                                    if (activeTab == TemplatesBrowseTab.MOST_USED)
                                        "Your real most-used templates appear here once you apply them."
                                    else "Try another search query or category.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = RkTextSecondary
                                )
                            }
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            contentPadding = PaddingValues(bottom = 16.dp)
                        ) {
                            items(filtered, key = { it.id }) { tpl ->
                                TemplateLibraryCard(
                                    template = tpl,
                                    isFavorite = tpl.id in favoriteIds,
                                    usageCount = usageCounts[tpl.id] ?: 0,
                                    onInspect = {
                                        TemplatesRegistry.markRecent(tpl.id)
                                        inspectedTemplate = tpl
                                    },
                                    onToggleFavorite = { TemplatesRegistry.toggleFavorite(tpl.id) }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showFullScreenPreview && inspectedTemplate != null) {
        val tpl = inspectedTemplate!!
        FullScreenAssetPreviewDialog(
            target = AssetPreviewTarget.Template(tpl),
            title = tpl.title,
            subtitle = "${tpl.category.label} • ${tpl.mediaSlots.size} media slots • ${tpl.durationSec}s • ${tpl.aspectRatio.label}",
            primaryActionLabel = if (onApplyToCurrentProject != null) "Apply to Current Project" else "Create Project from Template",
            onPrimaryAction = {
                onDismiss()
                if (onApplyToCurrentProject != null) onApplyToCurrentProject(tpl)
                else onApplyToNewProject?.invoke(tpl)
            },
            secondaryActionLabel = if (onApplyToCurrentProject != null && onApplyToNewProject != null) "Create New Project Instead" else null,
            onSecondaryAction = if (onApplyToCurrentProject != null && onApplyToNewProject != null) {
                {
                    onDismiss()
                    onApplyToNewProject(tpl)
                }
            } else null,
            onDismiss = { showFullScreenPreview = false }
        )
    }
}

@Composable
private fun TemplateCategoryChip(label: String, selected: Boolean, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(999.dp),
        color = if (selected) RkPrimaryRed else RkPanel,
        border = BorderStroke(1.dp, if (selected) RkNeonRed else RkBorder)
    ) {
        Text(
            label,
            style = MaterialTheme.typography.labelSmall,
            color = if (selected) Color.White else RkTextSecondary,
            modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp)
        )
    }
}

@Composable
private fun TemplateLibraryCard(
    template: StudioTemplateDefinition,
    isFavorite: Boolean,
    usageCount: Int,
    onInspect: () -> Unit,
    onToggleFavorite: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = RkPanel,
        border = BorderStroke(1.dp, if (template.featured) RkNeonRed.copy(alpha = 0.55f) else RkBorder),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onInspect)
            .testTag("template_card_${template.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .width(106.dp)
                    .aspectRatio(16f / 10f)
            ) {
                AssetSampleThumbnail(
                    sampleSceneKey = template.sampleSceneKey,
                    accentArgb = template.accentArgb,
                    modifier = Modifier.fillMaxSize()
                )
                Icon(
                    Icons.Filled.PlayCircleOutline,
                    contentDescription = "Preview ${template.title}",
                    tint = Color.White,
                    modifier = Modifier.align(Alignment.Center).size(26.dp)
                )
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = RkBackground.copy(alpha = 0.78f),
                    modifier = Modifier.align(Alignment.BottomEnd).padding(4.dp)
                ) {
                    Text(
                        "${template.durationSec}s",
                        fontSize = 9.sp,
                        fontFamily = JetBrainsMonoFontFamily,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                    )
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        template.title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = RkTextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (template.featured) {
                        Icon(Icons.Filled.Star, contentDescription = "Featured", tint = RkProGold, modifier = Modifier.size(13.dp))
                    }
                }
                Text(
                    template.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = RkTextSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(template.category.label, fontSize = 10.sp, color = RkSoftRed, fontWeight = FontWeight.SemiBold)
                    Text("• ${template.aspectRatio.label}", fontSize = 10.sp, color = RkTextSecondary)
                    Text("• ${template.mediaSlots.size} slots", fontSize = 10.sp, color = RkTextSecondary)
                    if (template.worksOffline) {
                        Text("• Offline", fontSize = 10.sp, color = RkSuccess)
                    }
                }
                if (usageCount > 0) {
                    Text("Used ${usageCount}x on this device", fontSize = 9.sp, color = RkTextSecondary)
                }
            }

            IconButton(onClick = onToggleFavorite, modifier = Modifier.size(34.dp)) {
                Icon(
                    imageVector = if (isFavorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                    contentDescription = "Favorite ${template.title}",
                    tint = if (isFavorite) RkNeonRed else RkTextSecondary,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
private fun TemplateDetailView(
    template: StudioTemplateDefinition,
    isFavorite: Boolean,
    onBack: () -> Unit,
    onClose: () -> Unit,
    onToggleFavorite: () -> Unit,
    onOpenFullScreen: () -> Unit,
    onApplyToNewProject: (() -> Unit)?,
    onApplyToCurrentProject: (() -> Unit)?
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                IconButton(onClick = onBack) {
                    Icon(Icons.Filled.ArrowBack, contentDescription = "Back to Templates", tint = RkTextPrimary)
                }
                Column {
                    Text(template.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = RkTextPrimary)
                    Text(
                        "${template.category.label} • ${template.aspectRatio.label} • ${template.durationSec}s",
                        style = MaterialTheme.typography.labelSmall,
                        color = RkSoftRed
                    )
                }
            }
            Row {
                IconButton(onClick = onToggleFavorite) {
                    Icon(
                        imageVector = if (isFavorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                        contentDescription = "Favorite Template",
                        tint = if (isFavorite) RkNeonRed else RkTextSecondary
                    )
                }
                IconButton(onClick = onClose) {
                    Icon(Icons.Filled.Close, contentDescription = "Close", tint = RkTextSecondary)
                }
            }
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            UnifiedAssetPreviewPlayer(
                target = AssetPreviewTarget.Template(template),
                onRequestFullScreen = onOpenFullScreen
            )

            Text(
                template.description,
                style = MaterialTheme.typography.bodyMedium,
                color = RkTextPrimary
            )

            // Replaceable Media Slots Breakdown
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = RkPanel,
                border = BorderStroke(1.dp, RkBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Filled.Movie, contentDescription = null, tint = RkNeonRed, modifier = Modifier.size(16.dp))
                        Text(
                            "Replaceable Media Slots (${template.mediaSlots.size})",
                            style = MaterialTheme.typography.labelLarge,
                            color = RkTextPrimary
                        )
                    }
                    template.mediaSlots.forEachIndexed { idx, slot ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(RkPanelElevated, RoundedCornerShape(8.dp))
                                .padding(horizontal = 10.dp, vertical = 7.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("${idx + 1}. ${slot.label}", style = MaterialTheme.typography.bodySmall, color = RkTextPrimary)
                            Text(
                                "${slot.durationSec}s • ${slot.mediaHint}",
                                fontSize = 10.sp,
                                fontFamily = JetBrainsMonoFontFamily,
                                color = RkTextSecondary
                            )
                        }
                    }
                }
            }

            // Editable Text Overlays & Effects Breakdown
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = RkPanel,
                border = BorderStroke(1.dp, RkBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Filled.Title, contentDescription = null, tint = RkSoftRed, modifier = Modifier.size(16.dp))
                        Text(
                            "Editable Titles, FX & Audio",
                            style = MaterialTheme.typography.labelLarge,
                            color = RkTextPrimary
                        )
                    }
                    template.textOverlays.forEach { txt ->
                        Text(
                            "• ${txt.label}: \"${txt.defaultText}\"",
                            style = MaterialTheme.typography.bodySmall,
                            color = RkTextSecondary
                        )
                    }
                    Spacer(Modifier.height(2.dp))
                    Text(
                        "Transition: ${template.transitionId.replace('_', ' ')}  •  Color: ${template.colorPreset}  •  Audio: ${template.audioPreset}",
                        style = MaterialTheme.typography.labelSmall,
                        color = RkSoftRed
                    )
                    if (template.requiredAssets.isNotEmpty()) {
                        Text(
                            "Includes: ${template.requiredAssets.joinToString(" • ")}",
                            style = MaterialTheme.typography.labelSmall,
                            color = RkTextSecondary
                        )
                    }
                }
            }
        }

        // Apply Actions
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (onApplyToCurrentProject != null) {
                Button(
                    onClick = onApplyToCurrentProject,
                    colors = ButtonDefaults.buttonColors(containerColor = RkPrimaryRed),
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("template_apply_current_project")
                ) {
                    Text("Apply to Current Project Timeline", fontWeight = FontWeight.Bold)
                }
            }
            if (onApplyToNewProject != null) {
                if (onApplyToCurrentProject != null) {
                    OutlinedButton(
                        onClick = onApplyToNewProject,
                        border = BorderStroke(1.dp, RkNeonRed),
                        modifier = Modifier.fillMaxWidth().height(46.dp).testTag("template_apply_new_project")
                    ) {
                        Text("Create New Project from Template", color = RkTextPrimary, fontWeight = FontWeight.SemiBold)
                    }
                } else {
                    Button(
                        onClick = onApplyToNewProject,
                        colors = ButtonDefaults.buttonColors(containerColor = RkPrimaryRed),
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("template_apply_new_project")
                    ) {
                        Text("Use Template (Create New Project)", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}
