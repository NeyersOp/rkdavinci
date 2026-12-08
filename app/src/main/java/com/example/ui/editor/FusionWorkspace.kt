package com.example.ui.editor

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.offset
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
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.AccountTree
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Diamond
import androidx.compose.material.icons.filled.FolderZip
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.LinkOff
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Splitscreen
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material.icons.filled.ZoomOut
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
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.media.ColorAndScopeEngine
import com.example.model.BlendModeOption
import com.example.model.FusionGraphState
import com.example.model.FusionNode
import com.example.model.FusionNodeType
import com.example.ui.components.NeonGlassPanel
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
import kotlin.math.roundToInt

private val FUSION_CATEGORIES = listOf("All", "Media", "Compositing", "Color", "Blur", "Masks", "Text", "Keying", "Effects")
private val FUSION_SLOTS = listOf("Input", "Background", "Foreground", "Mask")

@Composable
fun FusionWorkspace(
    graph: FusionGraphState,
    selectedNodeId: String?,
    viewModel: EditorViewModel,
    isLandscape: Boolean = false,
    modifier: Modifier = Modifier
) {
    val dualViewerEnabled by viewModel.dualViewerEnabled.collectAsStateWithLifecycle()
    val canUndo by viewModel.canUndo.collectAsStateWithLifecycle()
    val canRedo by viewModel.canRedo.collectAsStateWithLifecycle()
    val selectedNode = remember(graph.nodes, selectedNodeId) {
        graph.nodes.firstOrNull { it.id == selectedNodeId } ?: graph.nodes.firstOrNull()
    }
    val validationErrors = remember(graph) { ColorAndScopeEngine.validateFusionGraph(graph) }

    var connectFromId by remember { mutableStateOf<String?>(null) }
    var targetInputSlot by remember { mutableStateOf("Input") }
    var canvasZoom by remember { mutableFloatStateOf(1f) }
    var panOffset by remember { mutableStateOf(Offset.Zero) }
    var nodeSearch by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf("All") }

    val filteredNodeTypes = remember(nodeSearch, selectedCategory) {
        FusionNodeType.entries.filter { nt ->
            val catOk = selectedCategory == "All" || nt.category.equals(selectedCategory, ignoreCase = true)
            val queryOk = nodeSearch.isBlank() ||
                nt.label.contains(nodeSearch, ignoreCase = true) ||
                nt.category.contains(nodeSearch, ignoreCase = true)
            catOk && queryOk
        }
    }

    if (isLandscape) {
        // Desktop-style 2-pane Fusion layout: Left/Center Node Canvas + Right 35-Node Library & Inspector
        Row(
            modifier = modifier.fillMaxSize(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Column(
                modifier = Modifier
                    .weight(1.35f)
                    .fillMaxHeight(),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                FusionCanvasToolbar(
                    nodeCount = graph.nodes.size,
                    errorCount = validationErrors.size,
                    canvasZoom = canvasZoom,
                    dualViewerEnabled = dualViewerEnabled,
                    canUndo = canUndo,
                    canRedo = canRedo,
                    connectFromId = connectFromId,
                    targetInputSlot = targetInputSlot,
                    onUndo = { viewModel.undo() },
                    onRedo = { viewModel.redo() },
                    onToggleDualViewer = { viewModel.toggleDualViewer() },
                    onZoomChange = { canvasZoom = it.coerceIn(0.6f, 1.8f) },
                    onResetView = { canvasZoom = 1f; panOffset = Offset.Zero },
                    onCycleSlot = {
                        val nextIdx = (FUSION_SLOTS.indexOf(targetInputSlot) + 1) % FUSION_SLOTS.size
                        targetInputSlot = FUSION_SLOTS[nextIdx]
                    },
                    onCancelConnect = { connectFromId = null }
                )
                FusionNodeCanvas(
                    graph = graph,
                    selectedNodeId = selectedNode?.id,
                    validationErrors = validationErrors,
                    connectFromId = connectFromId,
                    canvasZoom = canvasZoom,
                    panOffset = panOffset,
                    onPanDelta = { delta -> panOffset += delta },
                    onNodeClicked = { node ->
                        if (connectFromId != null) {
                            viewModel.connectFusionNodes(connectFromId!!, node.id, targetInputSlot)
                            connectFromId = null
                        } else {
                            viewModel.selectFusionNode(node.id)
                        }
                    },
                    onNodeDragged = { id, dx, dy -> viewModel.moveFusionNode(id, dx / canvasZoom, dy / canvasZoom) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                )
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FusionNodeBrowserPanel(
                    nodeSearch = nodeSearch,
                    selectedCategory = selectedCategory,
                    filteredNodeTypes = filteredNodeTypes,
                    onSearchChange = { nodeSearch = it },
                    onCategorySelect = { selectedCategory = it },
                    onAddNode = { viewModel.addFusionNode(it) }
                )
                if (selectedNode != null) {
                    FusionNodeInspectorPanel(
                        node = selectedNode,
                        graph = graph,
                        errorText = validationErrors[selectedNode.id],
                        isConnectingFrom = connectFromId == selectedNode.id,
                        viewModel = viewModel,
                        onStartConnect = {
                            connectFromId = if (connectFromId == selectedNode.id) null else selectedNode.id
                        }
                    )
                }
            }
        }
    } else {
        // Portrait Mobile Fusion Layout
        Column(
            modifier = modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FusionCanvasToolbar(
                nodeCount = graph.nodes.size,
                errorCount = validationErrors.size,
                canvasZoom = canvasZoom,
                dualViewerEnabled = dualViewerEnabled,
                canUndo = canUndo,
                canRedo = canRedo,
                connectFromId = connectFromId,
                targetInputSlot = targetInputSlot,
                onUndo = { viewModel.undo() },
                onRedo = { viewModel.redo() },
                onToggleDualViewer = { viewModel.toggleDualViewer() },
                onZoomChange = { canvasZoom = it.coerceIn(0.6f, 1.8f) },
                onResetView = { canvasZoom = 1f; panOffset = Offset.Zero },
                onCycleSlot = {
                    val nextIdx = (FUSION_SLOTS.indexOf(targetInputSlot) + 1) % FUSION_SLOTS.size
                    targetInputSlot = FUSION_SLOTS[nextIdx]
                },
                onCancelConnect = { connectFromId = null }
            )

            FusionNodeCanvas(
                graph = graph,
                selectedNodeId = selectedNode?.id,
                validationErrors = validationErrors,
                connectFromId = connectFromId,
                canvasZoom = canvasZoom,
                panOffset = panOffset,
                onPanDelta = { delta -> panOffset += delta },
                onNodeClicked = { node ->
                    if (connectFromId != null) {
                        viewModel.connectFusionNodes(connectFromId!!, node.id, targetInputSlot)
                        connectFromId = null
                    } else {
                        viewModel.selectFusionNode(node.id)
                    }
                },
                onNodeDragged = { id, dx, dy -> viewModel.moveFusionNode(id, dx / canvasZoom, dy / canvasZoom) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(215.dp)
            )

            FusionNodeBrowserPanel(
                nodeSearch = nodeSearch,
                selectedCategory = selectedCategory,
                filteredNodeTypes = filteredNodeTypes,
                onSearchChange = { nodeSearch = it },
                onCategorySelect = { selectedCategory = it },
                onAddNode = { viewModel.addFusionNode(it) }
            )

            if (selectedNode != null) {
                FusionNodeInspectorPanel(
                    node = selectedNode,
                    graph = graph,
                    errorText = validationErrors[selectedNode.id],
                    isConnectingFrom = connectFromId == selectedNode.id,
                    viewModel = viewModel,
                    onStartConnect = {
                        connectFromId = if (connectFromId == selectedNode.id) null else selectedNode.id
                    }
                )
            }
        }
    }
}

@Composable
private fun FusionCanvasToolbar(
    nodeCount: Int,
    errorCount: Int,
    canvasZoom: Float,
    dualViewerEnabled: Boolean,
    canUndo: Boolean,
    canRedo: Boolean,
    connectFromId: String?,
    targetInputSlot: String,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onToggleDualViewer: () -> Unit,
    onZoomChange: (Float) -> Unit,
    onResetView: () -> Unit,
    onCycleSlot: () -> Unit,
    onCancelConnect: () -> Unit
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
                .padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                Icon(Icons.Filled.AccountTree, contentDescription = null, tint = RkNeonRed, modifier = Modifier.size(16.dp))
                Text("Fusion ($nodeCount)", style = MaterialTheme.typography.labelMedium, color = RkTextPrimary)
                if (errorCount > 0) {
                    Surface(shape = RoundedCornerShape(6.dp), color = Color(0xFF451A03)) {
                        Row(
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Filled.Warning, contentDescription = null, tint = RkProGold, modifier = Modifier.size(12.dp))
                            Spacer(Modifier.width(2.dp))
                            Text("$errorCount", fontSize = 10.sp, color = RkProGold)
                        }
                    }
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                if (connectFromId != null) {
                    Surface(
                        onClick = onCycleSlot,
                        shape = RoundedCornerShape(6.dp),
                        color = RkDeepRedGlow,
                        border = BorderStroke(1.dp, RkNeonRed)
                    ) {
                        Text("Slot: $targetInputSlot", fontSize = 10.sp, color = RkTextPrimary, modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp))
                    }
                    Surface(
                        onClick = onCancelConnect,
                        shape = RoundedCornerShape(6.dp),
                        color = RkPanelElevated
                    ) {
                        Text("Cancel", fontSize = 10.sp, color = RkSoftRed, modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp))
                    }
                }
                IconButton(onClick = onUndo, enabled = canUndo, modifier = Modifier.size(26.dp).testTag("fusion_undo")) {
                    Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = "Undo Node Edit", tint = if (canUndo) RkTextPrimary else RkTextSecondary.copy(0.35f), modifier = Modifier.size(14.dp))
                }
                IconButton(onClick = onRedo, enabled = canRedo, modifier = Modifier.size(26.dp).testTag("fusion_redo")) {
                    Icon(Icons.AutoMirrored.Filled.Redo, contentDescription = "Redo Node Edit", tint = if (canRedo) RkTextPrimary else RkTextSecondary.copy(0.35f), modifier = Modifier.size(14.dp))
                }
                Surface(
                    onClick = onToggleDualViewer,
                    shape = RoundedCornerShape(8.dp),
                    color = if (dualViewerEnabled) RkDeepRedGlow else RkPanelElevated,
                    border = BorderStroke(1.dp, if (dualViewerEnabled) RkNeonRed else RkBorder),
                    modifier = Modifier.testTag("fusion_dual_viewer_toggle")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Icon(Icons.Filled.Splitscreen, contentDescription = "Dual Viewer", tint = if (dualViewerEnabled) RkNeonRed else RkTextSecondary, modifier = Modifier.size(13.dp))
                        Text("Dual", fontSize = 10.sp, color = RkTextPrimary)
                    }
                }
                IconButton(onClick = { onZoomChange(canvasZoom - 0.2f) }, modifier = Modifier.size(26.dp)) {
                    Icon(Icons.Filled.ZoomOut, contentDescription = "Zoom Out Nodes", tint = RkTextSecondary, modifier = Modifier.size(15.dp))
                }
                IconButton(onClick = { onZoomChange(canvasZoom + 0.2f) }, modifier = Modifier.size(26.dp)) {
                    Icon(Icons.Filled.ZoomIn, contentDescription = "Zoom In Nodes", tint = RkTextSecondary, modifier = Modifier.size(15.dp))
                }
                IconButton(onClick = onResetView, modifier = Modifier.size(26.dp)) {
                    Icon(Icons.Filled.Refresh, contentDescription = "Reset Graph View", tint = RkTextSecondary, modifier = Modifier.size(15.dp))
                }
            }
        }
    }
}

@Composable
private fun FusionNodeCanvas(
    graph: FusionGraphState,
    selectedNodeId: String?,
    validationErrors: Map<String, String>,
    connectFromId: String?,
    canvasZoom: Float,
    panOffset: Offset,
    onPanDelta: (Offset) -> Unit,
    onNodeClicked: (FusionNode) -> Unit,
    onNodeDragged: (String, Float, Float) -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .clipToBounds()
            .background(Color(0xFF07070B))
            .border(1.dp, RkNeonRed.copy(alpha = 0.35f), RoundedCornerShape(14.dp))
            .pointerInput(Unit) {
                detectDragGestures { change, dragAmount ->
                    change.consume()
                    onPanDelta(dragAmount)
                }
            }
            .testTag("fusion_node_canvas")
    ) {
        // Infinite Grid + Bezier Connections
        Canvas(modifier = Modifier.fillMaxSize()) {
            val grid = (28f * canvasZoom).coerceAtLeast(14f)
            val ox = panOffset.x % grid
            val oy = panOffset.y % grid
            var gx = ox
            while (gx < size.width) {
                drawLine(Color.White.copy(alpha = 0.045f), Offset(gx, 0f), Offset(gx, size.height), 1f)
                gx += grid
            }
            var gy = oy
            while (gy < size.height) {
                drawLine(Color.White.copy(alpha = 0.045f), Offset(0f, gy), Offset(size.width, gy), 1f)
                gy += grid
            }

            val nodeMap = graph.nodes.associateBy { it.id }
            val nodeW = 128f * canvasZoom
            val nodeH = 44f * canvasZoom
            graph.connections.forEach { conn ->
                val from = nodeMap[conn.fromNodeId] ?: return@forEach
                val to = nodeMap[conn.toNodeId] ?: return@forEach
                val startX = from.x * canvasZoom + panOffset.x + nodeW
                val startY = from.y * canvasZoom + panOffset.y + nodeH * 0.5f
                val endX = to.x * canvasZoom + panOffset.x
                val endY = to.y * canvasZoom + panOffset.y + when (conn.toInputSlot) {
                    "Mask" -> nodeH * 0.15f
                    "Foreground" -> nodeH * 0.75f
                    else -> nodeH * 0.5f
                }
                val midX = (startX + endX) * 0.5f
                val wireColor = when (conn.toInputSlot) {
                    "Mask" -> Color(0xFF38BDF8)
                    "Foreground" -> Color(0xFF22C55E)
                    "Background" -> RkProGold
                    else -> RkNeonRed.copy(alpha = 0.9f)
                }
                val path = Path().apply {
                    moveTo(startX, startY)
                    cubicTo(midX, startY, midX, endY, endX, endY)
                }
                drawPath(path, color = wireColor, style = Stroke(width = 2.6f))
                drawCircle(color = wireColor, radius = 4f, center = Offset(startX, startY))
                drawCircle(color = Color.White, radius = 3.5f, center = Offset(endX, endY))
            }
        }

        // Draggable Fusion Nodes
        graph.nodes.forEach { node ->
            val isSelected = node.id == selectedNodeId
            val isConnectSrc = node.id == connectFromId
            val hasError = validationErrors.containsKey(node.id)
            val nodeAccent = fusionNodeCategoryColor(node.type)

            val drawX = (node.x * canvasZoom + panOffset.x).roundToInt()
            val drawY = (node.y * canvasZoom + panOffset.y).roundToInt()

            Surface(
                shape = RoundedCornerShape(10.dp),
                color = when {
                    isConnectSrc -> RkPrimaryRed
                    isSelected -> RkDeepRedGlow
                    !node.enabled -> Color(0xFF141418)
                    else -> RkPanelElevated
                },
                border = BorderStroke(
                    width = if (isSelected || isConnectSrc) 1.6.dp else 1.dp,
                    color = when {
                        hasError -> RkProGold
                        isSelected || isConnectSrc -> RkNeonRed
                        else -> nodeAccent.copy(alpha = 0.55f)
                    }
                ),
                modifier = Modifier
                    .offset { IntOffset(drawX, drawY) }
                    .width((128f * canvasZoom).dp.coerceIn(96.dp, 165.dp))
                    .pointerInput(node.id, canvasZoom) {
                        detectDragGestures { change, dragAmount ->
                            change.consume()
                            onNodeDragged(node.id, dragAmount.x, dragAmount.y)
                        }
                    }
                    .clickable { onNodeClicked(node) }
                    .testTag("fusion_node_${node.id}")
            ) {
                Column(modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(if (node.enabled) nodeAccent else RkTextSecondary)
                            )
                            Text(
                                text = node.label,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (node.enabled) RkTextPrimary else RkTextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (node.viewerChannel in 1..2) {
                            Text(
                                "V${node.viewerChannel}",
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (node.viewerChannel == 1) Color(0xFF38BDF8) else RkNeonRed
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        val subLabel = when {
                            !node.enabled -> "Bypassed"
                            node.groupName.isNotBlank() -> "[${node.groupName}]"
                            else -> node.type.replace('_', ' ').take(14)
                        }
                        Text(
                            text = subLabel,
                            fontSize = 9.sp,
                            color = if (hasError) RkProGold else if (node.groupName.isNotBlank()) Color(0xFF38BDF8) else RkTextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (node.keyframes.isNotEmpty()) {
                            Icon(Icons.Filled.Diamond, contentDescription = null, tint = RkProGold, modifier = Modifier.size(10.dp))
                        }
                    }
                    if (node.comment.isNotBlank()) {
                        Text(
                            text = node.comment,
                            fontSize = 8.sp,
                            color = RkTextSecondary.copy(alpha = 0.8f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        // Live Node Graph Minimap (Bottom-Right Corner)
        Surface(
            shape = RoundedCornerShape(8.dp),
            color = RkBackground.copy(alpha = 0.85f),
            border = BorderStroke(1.dp, RkBorder),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(6.dp)
                .size(width = 88.dp, height = 52.dp)
                .testTag("fusion_minimap")
        ) {
            Canvas(modifier = Modifier.fillMaxSize().padding(4.dp)) {
                if (graph.nodes.isEmpty()) return@Canvas
                val minX = (graph.nodes.minOf { it.x } - 40f)
                val maxX = (graph.nodes.maxOf { it.x } + 180f).coerceAtLeast(minX + 200f)
                val minY = (graph.nodes.minOf { it.y } - 40f)
                val maxY = (graph.nodes.maxOf { it.y } + 100f).coerceAtLeast(minY + 120f)
                fun mapPt(x: Float, y: Float): Offset = Offset(
                    x = ((x - minX) / (maxX - minX)) * size.width,
                    y = ((y - minY) / (maxY - minY)) * size.height
                )
                val map = graph.nodes.associateBy { it.id }
                graph.connections.forEach { c ->
                    val a = map[c.fromNodeId] ?: return@forEach
                    val b = map[c.toNodeId] ?: return@forEach
                    drawLine(RkNeonRed.copy(alpha = 0.45f), mapPt(a.x, a.y), mapPt(b.x, b.y), 1f)
                }
                graph.nodes.forEach { n ->
                    val pt = mapPt(n.x, n.y)
                    drawCircle(
                        color = if (n.id == selectedNodeId) RkNeonRed else fusionNodeCategoryColor(n.type),
                        radius = if (n.id == selectedNodeId) 3.2f else 2.2f,
                        center = pt
                    )
                }
            }
        }
    }
}

@Composable
private fun FusionNodeBrowserPanel(
    nodeSearch: String,
    selectedCategory: String,
    filteredNodeTypes: List<FusionNodeType>,
    onSearchChange: (String) -> Unit,
    onCategorySelect: (String) -> Unit,
    onAddNode: (FusionNodeType) -> Unit
) {
    NeonGlassPanel(glowActive = false) {
        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Node Library (${FusionNodeType.entries.size} Nodes)", style = MaterialTheme.typography.titleSmall, color = RkTextPrimary)
                Text("Tap to Insert", style = MaterialTheme.typography.labelSmall, color = RkTextSecondary)
            }
            OutlinedTextField(
                value = nodeSearch,
                onValueChange = onSearchChange,
                placeholder = { Text("Search Blur, Mask, Keyer, Glow, Text+...", style = MaterialTheme.typography.bodySmall) },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null, tint = RkTextSecondary, modifier = Modifier.size(16.dp)) },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("fusion_node_search")
            )
            LazyRow(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                items(FUSION_CATEGORIES) { cat ->
                    Surface(
                        onClick = { onCategorySelect(cat) },
                        shape = RoundedCornerShape(999.dp),
                        color = if (selectedCategory == cat) RkPrimaryRed else RkBackground,
                        border = BorderStroke(1.dp, if (selectedCategory == cat) RkNeonRed else RkBorder)
                    ) {
                        Text(
                            cat,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (selectedCategory == cat) RkTextPrimary else RkTextSecondary,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                        )
                    }
                }
            }
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(filteredNodeTypes, key = { it.name }) { nt ->
                    Surface(
                        onClick = { onAddNode(nt) },
                        shape = RoundedCornerShape(8.dp),
                        color = RkPanelElevated,
                        border = BorderStroke(1.dp, fusionNodeCategoryColor(nt.name).copy(alpha = 0.5f)),
                        modifier = Modifier.testTag("fusion_add_${nt.name}")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(Icons.Filled.Add, contentDescription = null, tint = fusionNodeCategoryColor(nt.name), modifier = Modifier.size(13.dp))
                            Text(nt.label, style = MaterialTheme.typography.labelSmall, color = RkTextPrimary)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FusionNodeInspectorPanel(
    node: FusionNode,
    graph: FusionGraphState,
    errorText: String?,
    isConnectingFrom: Boolean,
    viewModel: EditorViewModel,
    onStartConnect: () -> Unit
) {
    val nodeType = remember(node.type) {
        runCatching { FusionNodeType.valueOf(node.type) }.getOrDefault(FusionNodeType.COLOR_CORRECTOR)
    }
    val connectedWires = remember(graph.connections, node.id) {
        graph.connections.filter { it.fromNodeId == node.id || it.toNodeId == node.id }
    }

    NeonGlassPanel(glowActive = true) {
        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("${node.label} Inspector", style = MaterialTheme.typography.titleSmall, color = RkTextPrimary)
                    Text(
                        "${nodeType.category} • ${connectedWires.size} wires • ${node.keyframes.size} KF",
                        style = MaterialTheme.typography.labelSmall,
                        color = RkTextSecondary
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    // Viewer 1 & Viewer 2 quick assignment pills
                    Surface(
                        onClick = { viewModel.assignFusionViewer(node.id, 1) },
                        shape = RoundedCornerShape(6.dp),
                        color = if (node.viewerChannel == 1) Color(0xFF0C4A6E) else RkBackground,
                        border = BorderStroke(1.dp, if (node.viewerChannel == 1) Color(0xFF38BDF8) else RkBorder)
                    ) {
                        Text("V1", fontSize = 10.sp, color = RkTextPrimary, modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp))
                    }
                    Spacer(Modifier.width(4.dp))
                    Surface(
                        onClick = { viewModel.assignFusionViewer(node.id, 2) },
                        shape = RoundedCornerShape(6.dp),
                        color = if (node.viewerChannel == 2) RkDeepRedGlow else RkBackground,
                        border = BorderStroke(1.dp, if (node.viewerChannel == 2) RkNeonRed else RkBorder)
                    ) {
                        Text("V2", fontSize = 10.sp, color = RkTextPrimary, modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp))
                    }
                    Spacer(Modifier.width(6.dp))
                    Switch(
                        checked = node.enabled,
                        onCheckedChange = { enabled -> viewModel.updateFusionNode(node.id) { it.copy(enabled = enabled) } },
                        colors = SwitchDefaults.colors(checkedThumbColor = RkNeonRed, checkedTrackColor = RkDeepRedGlow)
                    )
                }
            }

            if (errorText != null) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = Color(0xFF451A03),
                    border = BorderStroke(1.dp, RkProGold.copy(0.6f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(Icons.Filled.Warning, contentDescription = null, tint = RkProGold, modifier = Modifier.size(14.dp))
                        Text(errorText, style = MaterialTheme.typography.labelSmall, color = RkProGold)
                    }
                }
            }

            // Node Action Bar
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                item {
                    Button(
                        onClick = onStartConnect,
                        colors = ButtonDefaults.buttonColors(containerColor = if (isConnectingFrom) RkNeonRed else RkPanelElevated),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 5.dp)
                    ) {
                        Icon(Icons.Filled.Link, contentDescription = null, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(if (isConnectingFrom) "Tap Target..." else "Wire Out", fontSize = 11.sp)
                    }
                }
                item {
                    OutlinedButton(
                        onClick = { viewModel.disconnectAllFromFusionNode(node.id) },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 5.dp),
                        border = BorderStroke(1.dp, RkBorder)
                    ) {
                        Icon(Icons.Filled.LinkOff, contentDescription = null, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(3.dp))
                        Text("Unwire", fontSize = 11.sp)
                    }
                }
                item {
                    OutlinedButton(
                        onClick = { viewModel.addFusionNodeKeyframe(node.id) },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 5.dp),
                        border = BorderStroke(1.dp, RkProGold.copy(0.6f))
                    ) {
                        Icon(Icons.Filled.Diamond, contentDescription = null, tint = RkProGold, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(3.dp))
                        Text("KF", fontSize = 11.sp, color = RkProGold)
                    }
                }
                item {
                    OutlinedButton(
                        onClick = { viewModel.resetFusionNodeParams(node.id) },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 5.dp),
                        border = BorderStroke(1.dp, RkBorder)
                    ) {
                        Icon(Icons.Filled.Refresh, contentDescription = "Reset Node", modifier = Modifier.size(14.dp))
                    }
                }
                item {
                    OutlinedButton(
                        onClick = { viewModel.duplicateSelectedFusionNode() },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 5.dp),
                        border = BorderStroke(1.dp, RkBorder)
                    ) {
                        Icon(Icons.Filled.ContentCopy, contentDescription = "Duplicate Node", modifier = Modifier.size(14.dp))
                    }
                }
                item {
                    OutlinedButton(
                        onClick = { viewModel.deleteSelectedFusionNode() },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 5.dp),
                        border = BorderStroke(1.dp, RkSoftRed.copy(0.55f))
                    ) {
                        Icon(Icons.Filled.Delete, contentDescription = "Delete Node", tint = RkSoftRed, modifier = Modifier.size(14.dp))
                    }
                }
            }

            // Context-specific node controls
            val (p1Label, p2Label, p3Label) = when (nodeType) {
                FusionNodeType.TRANSFORM -> Triple("Scale", "Rotation", "Offset X")
                FusionNodeType.COLOR_CORRECTOR -> Triple("Exposure", "Saturation", "Contrast")
                FusionNodeType.BRIGHTNESS_CONTRAST -> Triple("Brightness", "Contrast", "Lift")
                FusionNodeType.HUE_SATURATION -> Triple("Saturation", "Hue Shift", "Lightness")
                FusionNodeType.COLOR_BALANCE -> Triple("Gain", "Warmth", "Tint")
                FusionNodeType.MERGE, FusionNodeType.COMPOSITE -> Triple("Blend Opacity", "Sub-Mix", "Gain")
                FusionNodeType.CHROMA_KEY, FusionNodeType.DELTA_KEYER -> Triple("Key Tolerance", "Spill Suppress", "Edge Softness")
                FusionNodeType.BLUR, FusionNodeType.GAUSSIAN_BLUR, FusionNodeType.MOTION_BLUR, FusionNodeType.RADIAL_BLUR, FusionNodeType.DIRECTIONAL_BLUR ->
                    Triple("Blur Radius", "Angle / Spread", "Edge Lock")
                else -> Triple("Strength", "Secondary", "Mix")
            }

            RkLabeledSlider(
                label = p1Label,
                value = node.param1,
                valueRange = 0f..1.5f,
                displayValue = "${"%.2f".format(node.param1)}",
                onValueChange = { v -> viewModel.updateFusionNode(node.id) { it.copy(param1 = v) } }
            )
            RkLabeledSlider(
                label = p2Label,
                value = node.param2,
                valueRange = -1f..1f,
                displayValue = "${"%.2f".format(node.param2)}",
                onValueChange = { v -> viewModel.updateFusionNode(node.id) { it.copy(param2 = v) } }
            )
            RkLabeledSlider(
                label = p3Label,
                value = node.param3,
                valueRange = -1f..1f,
                displayValue = "${"%.2f".format(node.param3)}",
                onValueChange = { v -> viewModel.updateFusionNode(node.id) { it.copy(param3 = v) } }
            )

            if (nodeType == FusionNodeType.TRANSFORM) {
                RkLabeledSlider(
                    label = "Offset Y",
                    value = node.param4,
                    valueRange = -1f..1f,
                    displayValue = "${"%.2f".format(node.param4)}",
                    onValueChange = { v -> viewModel.updateFusionNode(node.id) { it.copy(param4 = v) } }
                )
            }

            if (nodeType == FusionNodeType.MERGE || nodeType == FusionNodeType.COMPOSITE) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    items(BlendModeOption.entries) { bm ->
                        FilterChip(
                            selected = node.blendMode == bm.name,
                            onClick = { viewModel.updateFusionNode(node.id) { it.copy(blendMode = bm.name) } },
                            label = { Text(bm.label, style = MaterialTheme.typography.labelSmall) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = RkDeepRedGlow,
                                selectedLabelColor = RkTextPrimary,
                                containerColor = RkPanelElevated,
                                labelColor = RkTextSecondary
                            )
                        )
                    }
                }
            }

            if (nodeType.category == "Masks") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Invert Mask Alpha", style = MaterialTheme.typography.labelMedium, color = RkTextPrimary)
                    Switch(
                        checked = node.invertMask,
                        onCheckedChange = { inv -> viewModel.updateFusionNode(node.id) { it.copy(invertMask = inv) } },
                        colors = SwitchDefaults.colors(checkedThumbColor = RkNeonRed, checkedTrackColor = RkDeepRedGlow)
                    )
                }
            }

            if (nodeType == FusionNodeType.TEXT || nodeType == FusionNodeType.TEXT_PLUS) {
                OutlinedTextField(
                    value = node.textValue,
                    onValueChange = { txt -> viewModel.updateFusionNode(node.id) { it.copy(textValue = txt) } },
                    label = { Text("Fusion Text+ Content") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            if (nodeType == FusionNodeType.BACKGROUND || nodeType == FusionNodeType.TEXT || nodeType == FusionNodeType.TEXT_PLUS) {
                val swatches = listOf(0xFF0A0A0CL, 0xFFFF003CL, 0xFFFFFFFFL, 0xFF38BDF8L, 0xFFF59E0BL, 0xFF8B5CF6L)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Color", style = MaterialTheme.typography.labelSmall, color = RkTextSecondary)
                    swatches.forEach { argb ->
                        Box(
                            modifier = Modifier
                                .size(24.dp)
                                .clip(CircleShape)
                                .background(Color(argb))
                                .border(
                                    width = if (node.colorArgb == argb) 2.dp else 1.dp,
                                    color = if (node.colorArgb == argb) RkNeonRed else RkBorder,
                                    shape = CircleShape
                                )
                                .clickable { viewModel.updateFusionNode(node.id) { it.copy(colorArgb = argb) } }
                        )
                    }
                }
            }

            // Node Metadata: Rename, Group/Collapse & Comments
            var labelDraft by remember(node.id, node.label) { mutableStateOf(node.label) }
            var groupDraft by remember(node.id, node.groupName) { mutableStateOf(node.groupName) }
            var commentDraft by remember(node.id, node.comment) { mutableStateOf(node.comment) }

            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedTextField(
                    value = labelDraft,
                    onValueChange = {
                        labelDraft = it
                        viewModel.renameFusionNode(node.id, it)
                    },
                    label = { Text("Node Name", fontSize = 10.sp) },
                    singleLine = true,
                    modifier = Modifier.weight(1f).testTag("fusion_node_rename")
                )
                OutlinedTextField(
                    value = groupDraft,
                    onValueChange = {
                        groupDraft = it
                        viewModel.setFusionNodeGroup(node.id, it)
                    },
                    label = { Text("Group", fontSize = 10.sp) },
                    singleLine = true,
                    modifier = Modifier.weight(0.85f).testTag("fusion_node_group")
                )
            }
            if (groupDraft.isNotBlank()) {
                OutlinedButton(
                    onClick = { viewModel.toggleFusionNodeGroupCollapsed(groupDraft) },
                    border = BorderStroke(1.dp, Color(0xFF38BDF8).copy(alpha = 0.6f)),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    modifier = Modifier.testTag("fusion_group_collapse_btn")
                ) {
                    Icon(Icons.Filled.FolderZip, null, tint = Color(0xFF38BDF8), modifier = Modifier.size(13.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(if (node.collapsed) "Expand Group '$groupDraft'" else "Collapse Group '$groupDraft'", fontSize = 11.sp, color = Color(0xFF38BDF8))
                }
            }
            OutlinedTextField(
                value = commentDraft,
                onValueChange = {
                    commentDraft = it
                    viewModel.setFusionNodeComment(node.id, it)
                },
                label = { Text("Node Comment / Note", fontSize = 10.sp) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("fusion_node_comment")
            )

            // Honest AI / Magic Mask / Tracking Availability Interface
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = RkBackground,
                border = BorderStroke(1.dp, RkBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Icon(Icons.Filled.Info, contentDescription = null, tint = RkProGold, modifier = Modifier.size(16.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("Masking, Keying & Tracking Pipeline", style = MaterialTheme.typography.labelMedium, color = RkTextPrimary)
                        Text(
                            "On-Device Active: Chroma Key, Delta Keyer, Luma Key, Rectangle/Ellipse/Polygon/Bezier Masks & Keyframe Transform Tracking.",
                            style = MaterialTheme.typography.labelSmall,
                            color = RkTextSecondary
                        )
                        Text(
                            "External Model Required: Neural Magic Mask & Planar Optical-Flow Tracking require an external ONNX/MediaPipe segmentation model (not simulated).",
                            style = MaterialTheme.typography.labelSmall,
                            color = RkProGold.copy(alpha = 0.9f)
                        )
                    }
                }
            }
        }
    }
}

private fun fusionNodeCategoryColor(typeName: String): Color {
    val cat = runCatching { FusionNodeType.valueOf(typeName).category }.getOrDefault("Effects")
    return when (cat) {
        "Media" -> Color(0xFFFF003C)
        "Compositing" -> Color(0xFF38BDF8)
        "Color" -> Color(0xFFF59E0B)
        "Blur" -> Color(0xFFA855F7)
        "Masks" -> Color(0xFF06B6D4)
        "Text" -> Color(0xFF22C55E)
        "Keying" -> Color(0xFF10B981)
        else -> Color(0xFFFB7185)
    }
}
