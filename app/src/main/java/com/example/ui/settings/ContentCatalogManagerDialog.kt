package com.example.ui.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.LibraryAdd
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.local.ContentCatalogManager
import com.example.media.EffectsRegistry
import com.example.media.TemplatesRegistry
import com.example.media.TransitionsRegistry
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

private enum class CatalogManagerTab(val label: String) {
    IMPORT_JSON("Import JSON"),
    EFFECTS("Effects"),
    TRANSITIONS("Transitions"),
    TEMPLATES("Templates")
}

/**
 * RK DaVinci Content & Catalog Manager dialog.
 * Allows toggling Featured and Offline flags on Effects, Transitions, and Templates,
 * and importing validated JSON asset bundles persisted locally without an app update.
 */
@Composable
fun ContentCatalogManagerDialog(
    onFeedback: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val allEffects by EffectsRegistry.effects.collectAsStateWithLifecycle()
    val allTransitions by TransitionsRegistry.transitions.collectAsStateWithLifecycle()
    val tplVersion by TemplatesRegistry.catalogVersion.collectAsStateWithLifecycle()
    val allTemplates = remember(tplVersion) { TemplatesRegistry.allTemplates() }

    var activeTab by remember { mutableStateOf(CatalogManagerTab.IMPORT_JSON) }
    var jsonDraft by remember { mutableStateOf(ContentCatalogManager.sampleManifestJson()) }
    var validationMessage by remember { mutableStateOf<String?>(null) }
    var validationIsError by remember { mutableStateOf(false) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            color = RkBackground,
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .testTag("content_catalog_manager_dialog")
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
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Filled.LibraryAdd, contentDescription = null, tint = RkNeonRed, modifier = Modifier.size(22.dp))
                        Column {
                            Text(
                                "Content & Catalog Manager",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = RkTextPrimary
                            )
                            Text(
                                "${allEffects.size} Effects • ${allTransitions.size} Transitions • ${allTemplates.size} Templates",
                                style = MaterialTheme.typography.labelSmall,
                                color = RkTextSecondary
                            )
                        }
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Filled.Close, contentDescription = "Close Catalog Manager", tint = RkTextSecondary)
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    CatalogManagerTab.entries.forEach { tab ->
                        FilterChip(
                            selected = activeTab == tab,
                            onClick = { activeTab = tab },
                            label = { Text(tab.label, fontSize = 11.sp) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = RkDeepRedGlow,
                                selectedLabelColor = RkTextPrimary,
                                containerColor = RkPanelElevated,
                                labelColor = RkTextSecondary
                            )
                        )
                    }
                }

                when (activeTab) {
                    CatalogManagerTab.IMPORT_JSON -> {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                "Import new Effects, Transitions, or Templates as a validated JSON manifest. Remote URLs must use HTTPS; imported assets persist locally across restarts.",
                                style = MaterialTheme.typography.bodySmall,
                                color = RkTextSecondary
                            )
                            OutlinedTextField(
                                value = jsonDraft,
                                onValueChange = {
                                    jsonDraft = it
                                    validationMessage = null
                                },
                                label = { Text("Catalog Manifest JSON") },
                                textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f)
                                    .testTag("catalog_json_input")
                            )
                            validationMessage?.let { msg ->
                                Text(
                                    text = msg,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (validationIsError) RkNeonRed else RkSuccess
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Button(
                                    onClick = {
                                        val check = ContentCatalogManager.validateManifestJson(jsonDraft)
                                        if (check.valid) {
                                            validationIsError = false
                                            validationMessage = "Valid manifest: ${check.effectsCount} effect(s), ${check.transitionsCount} transition(s), ${check.templatesCount} template(s)."
                                        } else {
                                            validationIsError = true
                                            validationMessage = check.error ?: "Invalid manifest."
                                        }
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = RkPanelElevated),
                                    modifier = Modifier.weight(0.9f)
                                ) {
                                    Text("Validate", color = RkTextPrimary)
                                }
                                Button(
                                    onClick = {
                                        ContentCatalogManager.importManifestJson(context, jsonDraft)
                                            .onSuccess { summary ->
                                                validationIsError = false
                                                val msg = "Imported ${summary.effectsAdded} effect(s), ${summary.transitionsAdded} transition(s), ${summary.templatesAdded} template(s)."
                                                validationMessage = msg
                                                onFeedback(msg)
                                            }
                                            .onFailure { err ->
                                                validationIsError = true
                                                validationMessage = err.message ?: "Import failed."
                                            }
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = RkPrimaryRed),
                                    modifier = Modifier.weight(1.3f).testTag("catalog_import_apply_button")
                                ) {
                                    Icon(Icons.Filled.UploadFile, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Import & Persist")
                                }
                            }
                        }
                    }

                    CatalogManagerTab.EFFECTS -> {
                        LazyColumn(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            items(allEffects, key = { it.id }) { fx ->
                                CatalogAssetFlagRow(
                                    title = fx.name,
                                    subtitle = "${fx.category.label} • ${fx.packId}",
                                    featured = fx.featured,
                                    worksOffline = fx.worksOffline,
                                    onToggleFeatured = {
                                        EffectsRegistry.toggleFeatured(fx.id)
                                        ContentCatalogManager.persistCatalogState(context)
                                    },
                                    onToggleOffline = {
                                        EffectsRegistry.setOfflineAvailability(fx.id, !fx.worksOffline)
                                        ContentCatalogManager.persistCatalogState(context)
                                    }
                                )
                            }
                        }
                    }

                    CatalogManagerTab.TRANSITIONS -> {
                        LazyColumn(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            items(allTransitions, key = { it.id }) { tr ->
                                CatalogAssetFlagRow(
                                    title = tr.name,
                                    subtitle = "${tr.category.label} • ${tr.defaultDurationMs}ms",
                                    featured = tr.featured,
                                    worksOffline = tr.worksOffline,
                                    onToggleFeatured = {
                                        TransitionsRegistry.toggleFeatured(tr.id)
                                        ContentCatalogManager.persistCatalogState(context)
                                    },
                                    onToggleOffline = {
                                        TransitionsRegistry.setOfflineAvailability(tr.id, !tr.worksOffline)
                                        ContentCatalogManager.persistCatalogState(context)
                                    }
                                )
                            }
                        }
                    }

                    CatalogManagerTab.TEMPLATES -> {
                        LazyColumn(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            items(allTemplates, key = { it.id }) { tpl ->
                                CatalogAssetFlagRow(
                                    title = tpl.title,
                                    subtitle = "${tpl.category.label} • ${tpl.mediaSlots.size} slots • ${tpl.aspectRatio.label}",
                                    featured = tpl.featured,
                                    worksOffline = tpl.worksOffline,
                                    onToggleFeatured = {
                                        TemplatesRegistry.toggleFeatured(tpl.id)
                                        ContentCatalogManager.persistCatalogState(context)
                                    },
                                    onToggleOffline = {
                                        TemplatesRegistry.setOfflineAvailability(tpl.id, !tpl.worksOffline)
                                        ContentCatalogManager.persistCatalogState(context)
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CatalogAssetFlagRow(
    title: String,
    subtitle: String,
    featured: Boolean,
    worksOffline: Boolean,
    onToggleFeatured: () -> Unit,
    onToggleOffline: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = RkPanel,
        border = BorderStroke(1.dp, RkBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.labelMedium, color = RkTextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(subtitle, style = MaterialTheme.typography.labelSmall, color = RkTextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Surface(
                onClick = onToggleOffline,
                shape = RoundedCornerShape(8.dp),
                color = if (worksOffline) RkSuccess.copy(alpha = 0.16f) else RkPanelElevated,
                border = BorderStroke(1.dp, if (worksOffline) RkSuccess.copy(alpha = 0.6f) else RkBorder)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Icon(Icons.Filled.CloudOff, contentDescription = null, tint = if (worksOffline) RkSuccess else RkTextSecondary, modifier = Modifier.size(12.dp))
                    Text(if (worksOffline) "Offline" else "Online", fontSize = 10.sp, color = if (worksOffline) RkSuccess else RkTextSecondary)
                }
            }
            IconButton(onClick = onToggleFeatured, modifier = Modifier.size(32.dp)) {
                Icon(
                    imageVector = if (featured) Icons.Filled.Star else Icons.Filled.StarBorder,
                    contentDescription = "Toggle Featured",
                    tint = if (featured) RkProGold else RkTextSecondary,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}
