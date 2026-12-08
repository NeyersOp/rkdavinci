package com.example.ui.editor

import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddToQueue
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Queue
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.RocketLaunch
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.media.ExportQueueEstimator
import com.example.media.ExportState
import com.example.model.ExportQueueJob
import com.example.model.ExportQueueStatus
import com.example.model.ProjectData
import com.example.model.ResolutionPreset
import com.example.model.formatDurationShort
import com.example.ui.components.NeonGlassPanel
import com.example.ui.components.RkLabeledSlider
import com.example.ui.components.formatFileSize
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.RkBackground
import com.example.ui.theme.RkBorder
import com.example.ui.theme.RkDeepRedGlow
import com.example.ui.theme.RkError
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
import java.io.File

private enum class ExportWindowTab(val label: String) {
    SETTINGS("Settings"),
    QUEUE("Queue"),
    HISTORY("History")
}

private val STORAGE_DESTINATIONS = listOf(
    "Movies/RKeidt",
    "DCIM/RKeidt",
    "Movies/RKeidt/Master"
)

/**
 * Floating Deliver & Export Window Content (also used if DeliverWorkspace is opened directly).
 * Supports full Export Settings, Render Queue (Pause/Resume/Remove), Progress + ETA,
 * Export History (Open/Share), and Failed Export Recovery (Retry).
 */
@Composable
fun DeliverWorkspace(
    project: ProjectData,
    exportState: ExportState,
    isHevcSupported: Boolean,
    viewModel: EditorViewModel,
    compactFloating: Boolean = false,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val cfg = project.exportSettings
    val renderQueue by viewModel.renderQueue.collectAsStateWithLifecycle()
    val exportHistory by viewModel.exportHistory.collectAsStateWithLifecycle()
    val isQueuePaused by viewModel.isQueuePaused.collectAsStateWithLifecycle()

    var activeTab by remember { mutableStateOf(ExportWindowTab.SETTINGS) }

    NeonGlassPanel(
        glowActive = exportState is ExportState.Running || exportState is ExportState.Completed,
        modifier = modifier.fillMaxSize()
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Top Tab Strip: Settings | Queue (N) | History (N)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ExportWindowTab.entries.forEach { tab ->
                    val badge = when (tab) {
                        ExportWindowTab.QUEUE -> renderQueue.size
                        ExportWindowTab.HISTORY -> exportHistory.size
                        else -> 0
                    }
                    val sel = activeTab == tab
                    Surface(
                        onClick = { activeTab = tab },
                        shape = RoundedCornerShape(8.dp),
                        color = if (sel) RkPrimaryRed else RkBackground,
                        border = BorderStroke(1.dp, if (sel) RkNeonRed else RkBorder),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("export_tab_${tab.name.lowercase()}")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = when (tab) {
                                    ExportWindowTab.SETTINGS -> Icons.Filled.Tune
                                    ExportWindowTab.QUEUE -> Icons.Filled.Queue
                                    ExportWindowTab.HISTORY -> Icons.Filled.History
                                },
                                contentDescription = tab.label,
                                tint = if (sel) RkTextPrimary else RkTextSecondary,
                                modifier = Modifier.size(13.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = if (badge > 0) "${tab.label}($badge)" else tab.label,
                                fontSize = 11.sp,
                                fontWeight = if (sel) FontWeight.Bold else FontWeight.Medium,
                                color = if (sel) RkTextPrimary else RkTextSecondary,
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = if (compactFloating) 8.dp else 12.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Live Export Status Card (always visible at top regardless of tab)
                when (exportState) {
                    is ExportState.Running -> {
                        item {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = RkPanel,
                                border = BorderStroke(1.dp, RkNeonRed),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(7.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text("Rendering Video...", style = MaterialTheme.typography.titleSmall, color = RkTextPrimary)
                                        Text(
                                            "${(exportState.progress * 100).toInt()}% • ${ExportQueueEstimator.formatEta(exportState.etaSeconds)}",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontFamily = JetBrainsMonoFontFamily,
                                            color = RkNeonRed
                                        )
                                    }
                                    LinearProgressIndicator(
                                        progress = { exportState.progress },
                                        color = RkNeonRed,
                                        trackColor = RkBorder,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(7.dp)
                                            .clip(RoundedCornerShape(6.dp))
                                    )
                                    Text(exportState.statusMessage, style = MaterialTheme.typography.bodySmall, color = RkTextSecondary)
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        OutlinedButton(
                                            onClick = {
                                                if (isQueuePaused) viewModel.resumeExportQueue() else viewModel.pauseExportQueue()
                                            },
                                            border = BorderStroke(1.dp, RkBorder),
                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                            modifier = Modifier.testTag("deliver_pause_queue_button")
                                        ) {
                                            Icon(
                                                if (isQueuePaused) Icons.Filled.PlayArrow else Icons.Filled.Pause,
                                                null,
                                                tint = RkProGold,
                                                modifier = Modifier.size(14.dp)
                                            )
                                            Spacer(Modifier.width(4.dp))
                                            Text(if (isQueuePaused) "Resume Queue" else "Pause Queue", fontSize = 11.sp, color = RkTextPrimary)
                                        }
                                        OutlinedButton(
                                            onClick = { viewModel.cancelRealExport() },
                                            border = BorderStroke(1.dp, RkSoftRed),
                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                            modifier = Modifier.testTag("deliver_cancel_export_button")
                                        ) {
                                            Icon(Icons.Filled.Cancel, null, tint = RkSoftRed, modifier = Modifier.size(14.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("Cancel", fontSize = 11.sp, color = RkSoftRed)
                                        }
                                    }
                                }
                            }
                        }
                    }

                    is ExportState.Completed -> {
                        item {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = RkSuccess.copy(alpha = 0.12f),
                                border = BorderStroke(1.dp, RkSuccess),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(7.dp)
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Icon(Icons.Filled.CheckCircle, null, tint = RkSuccess, modifier = Modifier.size(18.dp))
                                        Text("Export Completed!", style = MaterialTheme.typography.titleSmall, color = RkTextPrimary)
                                    }
                                    Text(
                                        "${exportState.outputFile.name} • ${formatFileSize(exportState.fileSizeBytes)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = RkTextSecondary
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Button(
                                            onClick = {
                                                val viewIntent = Intent(Intent.ACTION_VIEW).apply {
                                                    setDataAndType(exportState.shareUri, "video/*")
                                                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                                }
                                                runCatching { context.startActivity(Intent.createChooser(viewIntent, "Open Exported Video")) }
                                            },
                                            colors = ButtonDefaults.buttonColors(containerColor = RkPrimaryRed),
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                            modifier = Modifier.testTag("deliver_open_video_button")
                                        ) {
                                            Icon(Icons.Filled.PlayArrow, null, modifier = Modifier.size(15.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("Open", fontSize = 11.sp)
                                        }
                                        OutlinedButton(
                                            onClick = {
                                                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                                    type = "video/*"
                                                    putExtra(Intent.EXTRA_STREAM, exportState.shareUri)
                                                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                                }
                                                runCatching { context.startActivity(Intent.createChooser(shareIntent, "Share RKeidt Video")) }
                                            },
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                            modifier = Modifier.testTag("deliver_share_video_button")
                                        ) {
                                            Icon(Icons.Filled.Share, null, tint = RkTextPrimary, modifier = Modifier.size(15.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("Share", fontSize = 11.sp, color = RkTextPrimary)
                                        }
                                    }
                                }
                            }
                        }
                    }

                    is ExportState.Failed -> {
                        item {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = RkError.copy(alpha = 0.14f),
                                border = BorderStroke(1.dp, RkError),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(Icons.Filled.Error, null, tint = RkError, modifier = Modifier.size(18.dp))
                                        Text(exportState.errorMessage, style = MaterialTheme.typography.bodySmall, color = RkSoftRed)
                                    }
                                    if (exportState.failedJobId != null) {
                                        Button(
                                            onClick = { viewModel.retryFailedExportJob(exportState.failedJobId) },
                                            colors = ButtonDefaults.buttonColors(containerColor = RkPrimaryRed),
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                            modifier = Modifier.testTag("deliver_retry_failed_button")
                                        ) {
                                            Icon(Icons.Filled.Refresh, null, modifier = Modifier.size(15.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("Recover & Retry Export", fontSize = 11.sp)
                                        }
                                    }
                                }
                            }
                        }
                    }

                    is ExportState.Cancelled -> {
                        item {
                            Text("Export cancelled by user.", style = MaterialTheme.typography.bodySmall, color = RkSoftRed)
                        }
                    }

                    ExportState.Idle -> Unit
                }

                when (activeTab) {
                    ExportWindowTab.SETTINGS -> {
                        item {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text("Export Settings", style = MaterialTheme.typography.titleSmall, color = RkTextPrimary)
                                    Text(
                                        "Duration ${formatDurationShort(project.totalDurationMs)} • GPU + Fairlight DSP",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = RkTextSecondary
                                    )
                                }
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = RkPanel,
                                    border = BorderStroke(1.dp, RkBorder)
                                ) {
                                    Text(
                                        text = if (isHevcSupported) "H.265 HW OK" else "H.264 HW",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = RkSoftRed,
                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                                    )
                                }
                            }
                        }

                        item {
                            OutlinedTextField(
                                value = cfg.fileName,
                                onValueChange = { name -> viewModel.updateExportSettings { it.copy(fileName = name) } },
                                label = { Text("Export File Name") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }

                        item {
                            Text("Storage Destination", style = MaterialTheme.typography.labelMedium, color = RkTextPrimary)
                            Spacer(Modifier.height(4.dp))
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                items(STORAGE_DESTINATIONS) { folder ->
                                    FilterChip(
                                        selected = cfg.exportFolder == folder,
                                        onClick = { viewModel.updateExportSettings { it.copy(exportFolder = folder) } },
                                        label = { Text(folder, fontSize = 10.sp) },
                                        colors = FilterChipDefaults.filterChipColors(selectedContainerColor = RkPrimaryRed)
                                    )
                                }
                            }
                        }

                        item {
                            Text("Format & Video Codec", style = MaterialTheme.typography.labelMedium, color = RkTextPrimary)
                            Spacer(Modifier.height(4.dp))
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                items(listOf("MP4", "MOV")) { fmt ->
                                    FilterChip(
                                        selected = cfg.format == fmt,
                                        onClick = { viewModel.updateExportSettings { it.copy(format = fmt) } },
                                        label = { Text(fmt, fontSize = 11.sp) },
                                        colors = FilterChipDefaults.filterChipColors(selectedContainerColor = RkPrimaryRed)
                                    )
                                }
                                items(listOf("H.264", "H.265")) { codec ->
                                    val enabled = codec == "H.264" || isHevcSupported
                                    FilterChip(
                                        selected = cfg.codec == codec,
                                        enabled = enabled,
                                        onClick = { viewModel.updateExportSettings { it.copy(codec = codec) } },
                                        label = { Text(if (enabled) codec else "$codec (N/A)", fontSize = 11.sp) },
                                        colors = FilterChipDefaults.filterChipColors(selectedContainerColor = RkPrimaryRed)
                                    )
                                }
                            }
                        }

                        item {
                            Text("Resolution", style = MaterialTheme.typography.labelMedium, color = RkTextPrimary)
                            Spacer(Modifier.height(4.dp))
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                items(ResolutionPreset.entries) { res ->
                                    FilterChip(
                                        selected = cfg.resolution == res.label,
                                        onClick = {
                                            viewModel.setResolution(res.label)
                                            viewModel.updateExportSettings { it.copy(resolution = res.label) }
                                        },
                                        label = { Text(res.label, fontSize = 11.sp) },
                                        colors = FilterChipDefaults.filterChipColors(selectedContainerColor = RkPrimaryRed)
                                    )
                                }
                            }
                        }

                        item {
                            Text("Frame Rate", style = MaterialTheme.typography.labelMedium, color = RkTextPrimary)
                            Spacer(Modifier.height(4.dp))
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                items(listOf(24, 25, 30, 50, 60)) { fps ->
                                    FilterChip(
                                        selected = cfg.frameRate == fps,
                                        onClick = { viewModel.updateExportSettings { it.copy(frameRate = fps) } },
                                        label = { Text("$fps FPS", fontSize = 11.sp) },
                                        colors = FilterChipDefaults.filterChipColors(selectedContainerColor = RkPrimaryRed)
                                    )
                                }
                            }
                        }

                        item {
                            RkLabeledSlider(
                                label = "Video Bitrate & Quality",
                                value = cfg.videoBitrateMbps,
                                valueRange = 2f..50f,
                                displayValue = "${"%.1f".format(cfg.videoBitrateMbps)} Mbps (${cfg.qualityPreset})",
                                onValueChange = { mbps ->
                                    val q = when {
                                        mbps < 8f -> "Compact"
                                        mbps < 20f -> "High"
                                        else -> "Master"
                                    }
                                    viewModel.updateExportSettings { it.copy(videoBitrateMbps = mbps, qualityPreset = q) }
                                }
                            )
                        }

                        item {
                            Text("Audio Settings", style = MaterialTheme.typography.labelMedium, color = RkTextPrimary)
                            Spacer(Modifier.height(4.dp))
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                items(listOf("AAC", "PCM")) { ac ->
                                    FilterChip(
                                        selected = cfg.audioCodec == ac,
                                        onClick = { viewModel.updateExportSettings { it.copy(audioCodec = ac) } },
                                        label = { Text(ac, fontSize = 10.sp) },
                                        colors = FilterChipDefaults.filterChipColors(selectedContainerColor = RkDeepRedGlow)
                                    )
                                }
                                items(listOf(128, 192, 256, 320)) { kbps ->
                                    FilterChip(
                                        selected = cfg.audioBitrateKbps == kbps,
                                        onClick = { viewModel.updateExportSettings { it.copy(audioBitrateKbps = kbps) } },
                                        label = { Text("${kbps}kbps", fontSize = 10.sp) },
                                        colors = FilterChipDefaults.filterChipColors(selectedContainerColor = RkPrimaryRed)
                                    )
                                }
                            }
                        }

                        item {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Button(
                                    onClick = { viewModel.startRealExport() },
                                    enabled = exportState !is ExportState.Running,
                                    shape = RoundedCornerShape(12.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = RkPrimaryRed),
                                    modifier = Modifier
                                        .weight(1.3f)
                                        .height(46.dp)
                                        .testTag("deliver_start_export_button")
                                ) {
                                    Icon(Icons.Filled.RocketLaunch, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(5.dp))
                                    Text("Export ${cfg.resolution}", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                }
                                OutlinedButton(
                                    onClick = {
                                        viewModel.enqueueRealExport()
                                        activeTab = ExportWindowTab.QUEUE
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(1.dp, RkNeonRed),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(46.dp)
                                        .testTag("deliver_add_queue_button")
                                ) {
                                    Icon(Icons.Filled.AddToQueue, contentDescription = null, tint = RkNeonRed, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Queue", fontSize = 12.sp, color = RkTextPrimary)
                                }
                            }
                        }
                    }

                    ExportWindowTab.QUEUE -> {
                        item {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Render Queue (${renderQueue.size})", style = MaterialTheme.typography.titleSmall, color = RkTextPrimary)
                                OutlinedButton(
                                    onClick = {
                                        if (isQueuePaused) viewModel.resumeExportQueue() else viewModel.pauseExportQueue()
                                    },
                                    border = BorderStroke(1.dp, RkBorder),
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 3.dp)
                                ) {
                                    Text(if (isQueuePaused) "Resume Queue" else "Pause Queue", fontSize = 11.sp, color = RkProGold)
                                }
                            }
                        }
                        if (renderQueue.isEmpty()) {
                            item {
                                Text(
                                    "Render queue is empty. Tap 'Queue' in Settings to batch multiple export presets.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = RkTextSecondary
                                )
                            }
                        } else {
                            items(renderQueue, key = { it.id }) { job ->
                                ExportQueueJobCard(
                                    job = job,
                                    onRetry = { viewModel.retryFailedExportJob(job.id) },
                                    onRemove = { viewModel.removeExportQueueJob(job.id) }
                                )
                            }
                        }
                    }

                    ExportWindowTab.HISTORY -> {
                        item {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Export History (${exportHistory.size})", style = MaterialTheme.typography.titleSmall, color = RkTextPrimary)
                                if (exportHistory.isNotEmpty()) {
                                    TextButton(onClick = { viewModel.clearExportHistory() }) {
                                        Text("Clear", color = RkSoftRed, fontSize = 11.sp)
                                    }
                                }
                            }
                        }
                        if (exportHistory.isEmpty()) {
                            item {
                                Text(
                                    "No completed or failed renders recorded in this session yet.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = RkTextSecondary
                                )
                            }
                        } else {
                            items(exportHistory, key = { it.id }) { job ->
                                ExportHistoryJobCard(
                                    job = job,
                                    onOpen = {
                                        val f = File(job.outputPath)
                                        if (f.exists()) {
                                            runCatching {
                                                val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", f)
                                                val intent = Intent(Intent.ACTION_VIEW).apply {
                                                    setDataAndType(uri, "video/*")
                                                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                                }
                                                context.startActivity(Intent.createChooser(intent, "Open Exported Video"))
                                            }
                                        }
                                    },
                                    onShare = {
                                        val f = File(job.outputPath)
                                        if (f.exists()) {
                                            runCatching {
                                                val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", f)
                                                val intent = Intent(Intent.ACTION_SEND).apply {
                                                    type = "video/*"
                                                    putExtra(Intent.EXTRA_STREAM, uri)
                                                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                                }
                                                context.startActivity(Intent.createChooser(intent, "Share Export"))
                                            }
                                        }
                                    },
                                    onRetry = { viewModel.retryFailedExportJob(job.id) }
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
private fun ExportQueueJobCard(
    job: ExportQueueJob,
    onRetry: () -> Unit,
    onRemove: () -> Unit
) {
    val st = runCatching { ExportQueueStatus.valueOf(job.status) }.getOrDefault(ExportQueueStatus.QUEUED)
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = RkPanelElevated,
        border = BorderStroke(
            1.dp,
            when (st) {
                ExportQueueStatus.RUNNING -> RkNeonRed
                ExportQueueStatus.COMPLETED -> RkSuccess
                ExportQueueStatus.FAILED -> RkError
                else -> RkBorder
            }
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(9.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "${job.settings.fileName} (${job.settings.resolution} ${job.settings.format})",
                        style = MaterialTheme.typography.labelMedium,
                        color = RkTextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        "${st.label} • ${job.settings.codec} • ${job.settings.frameRate}fps" +
                            if (st == ExportQueueStatus.RUNNING) " • ${ExportQueueEstimator.formatEta(job.etaSeconds)}" else "",
                        style = MaterialTheme.typography.labelSmall,
                        color = RkTextSecondary
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (st == ExportQueueStatus.FAILED || st == ExportQueueStatus.CANCELLED) {
                        IconButton(onClick = onRetry, modifier = Modifier.size(28.dp)) {
                            Icon(Icons.Filled.Refresh, "Retry job", tint = RkProGold, modifier = Modifier.size(16.dp))
                        }
                    }
                    IconButton(onClick = onRemove, modifier = Modifier.size(28.dp)) {
                        Icon(Icons.Filled.Delete, "Remove job", tint = RkSoftRed, modifier = Modifier.size(15.dp))
                    }
                }
            }
            if (st == ExportQueueStatus.RUNNING) {
                LinearProgressIndicator(
                    progress = { job.progress },
                    color = RkNeonRed,
                    trackColor = RkBorder,
                    modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(4.dp))
                )
            }
            if (job.errorMessage.isNotBlank()) {
                Text(job.errorMessage, style = MaterialTheme.typography.labelSmall, color = RkSoftRed)
            }
        }
    }
}

@Composable
private fun ExportHistoryJobCard(
    job: ExportQueueJob,
    onOpen: () -> Unit,
    onShare: () -> Unit,
    onRetry: () -> Unit
) {
    val ok = job.status == ExportQueueStatus.COMPLETED.name
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = RkPanelElevated,
        border = BorderStroke(1.dp, if (ok) RkSuccess.copy(0.65f) else RkError.copy(0.65f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(9.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    job.settings.fileName,
                    style = MaterialTheme.typography.labelMedium,
                    color = RkTextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    if (ok) "${job.settings.resolution} ${job.settings.format} • ${formatFileSize(job.fileSizeBytes)}"
                    else "Failed: ${job.errorMessage.take(60)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (ok) RkTextSecondary else RkSoftRed
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                if (ok) {
                    IconButton(onClick = onOpen, modifier = Modifier.size(30.dp)) {
                        Icon(Icons.Filled.PlayArrow, "Open video", tint = RkSuccess, modifier = Modifier.size(17.dp))
                    }
                    IconButton(onClick = onShare, modifier = Modifier.size(30.dp)) {
                        Icon(Icons.Filled.Share, "Share video", tint = RkTextPrimary, modifier = Modifier.size(16.dp))
                    }
                } else {
                    IconButton(onClick = onRetry, modifier = Modifier.size(30.dp)) {
                        Icon(Icons.Filled.Refresh, "Retry failed export", tint = RkProGold, modifier = Modifier.size(17.dp))
                    }
                }
            }
        }
    }
}
