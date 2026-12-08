package com.example.ui.editor

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.CheckBox
import androidx.compose.material.icons.filled.CheckBoxOutlineBlank
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FolderCopy
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.LinkOff
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material.icons.filled.ZoomOut
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.media.CubeLutEngine
import com.example.model.ColorCorrectionNode
import com.example.model.ColorGradeState
import com.example.model.ColorNodeCategory
import com.example.model.ColorNodeType
import com.example.model.SavedColorGradePreset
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
import com.example.ui.theme.RkSuccess
import com.example.ui.theme.RkTextPrimary
import com.example.ui.theme.RkTextSecondary
import com.example.viewmodel.EditorViewModel
import kotlin.math.hypot
import kotlin.math.roundToInt

private val FILM_EMULATIONS_PRO = listOf("None", "Kodak 2383", "Fuji 3513", "CineStill 800T", "B&W Tri-X")
private val COLOR_SPACES_PRO = listOf("Rec.709", "Display P3", "Rec.2020", "Log-C", "ACEScct")

private const val NODE_CARD_W_DP = 112f
private const val NODE_CARD_H_DP = 56f

/**
 * Interactive Zoomable/Pannable 2D Color Node Graph supporting ALL 21 node types & 7 categories.
 * - Long-press empty canvas -> Categorized Add Node menu (Serial, Parallel, Layer, Color, Mask, Effect, Utility).
 * - Long-press any node -> Node Context Menu (Bypass/Enable, Disable, Duplicate, Rename, Delete, Add Before, Add After, Settings).
 * - Drag node to move, drag output port -> target node input port to wire connections, zoom/pan, multi-select, Undo/Redo.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ColorNodesGraphSection(
    grade: ColorGradeState,
    canUndo: Boolean,
    canRedo: Boolean,
    viewModel: EditorViewModel
) {
    var showAddNodeDialog by remember { mutableStateOf(false) }
    var addNodeInsertTargetId by remember { mutableStateOf<String?>(null) }
    var addNodeInsertBefore by remember { mutableStateOf(false) }
    var contextMenuNode by remember { mutableStateOf<ColorCorrectionNode?>(null) }
    var renameDialogNode by remember { mutableStateOf<ColorCorrectionNode?>(null) }
    var renameText by remember { mutableStateOf("") }
    var showInspector by remember { mutableStateOf(true) }

    // Interactive 2D graph viewport & wiring state
    var zoom by remember { mutableFloatStateOf(1f) }
    var panX by remember { mutableFloatStateOf(14f) }
    var panY by remember { mutableFloatStateOf(24f) }
    var connectSourceId by remember { mutableStateOf<String?>(null) }
    var wireDragSourceId by remember { mutableStateOf<String?>(null) }
    var wireDragTipCanvas by remember { mutableStateOf<Offset?>(null) }
    var multiSelectMode by remember { mutableStateOf(false) }
    var multiSelectedIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var showGroupDialog by remember { mutableStateOf(false) }
    var groupNameInput by remember { mutableStateOf("Look") }

    val selectedId = grade.activeNodeId.takeIf { id -> grade.colorNodes.any { it.id == id } }
        ?: grade.colorNodes.firstOrNull()?.id.orEmpty()
    val activeNode = grade.colorNodes.firstOrNull { it.id == selectedId }
    val density = LocalDensity.current

    NeonGlassPanel(glowActive = false) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            // Header toolbar: Node count, Undo/Redo, Zoom +/-/Fit, Multi-Select, Add Node
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("Color Node Graph (${grade.colorNodes.size})", style = MaterialTheme.typography.titleSmall, color = RkTextPrimary)
                    Text("Long-press canvas to add • Long-press node for menu", fontSize = 9.5.sp, color = RkTextSecondary)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { viewModel.undo() }, enabled = canUndo, modifier = Modifier.size(30.dp)) {
                        Icon(Icons.AutoMirrored.Filled.Undo, "Undo node edit", tint = if (canUndo) RkTextPrimary else RkTextSecondary.copy(0.35f), modifier = Modifier.size(16.dp))
                    }
                    IconButton(onClick = { viewModel.redo() }, enabled = canRedo, modifier = Modifier.size(30.dp)) {
                        Icon(Icons.AutoMirrored.Filled.Redo, "Redo node edit", tint = if (canRedo) RkTextPrimary else RkTextSecondary.copy(0.35f), modifier = Modifier.size(16.dp))
                    }
                    OutlinedButton(
                        onClick = {
                            addNodeInsertTargetId = null
                            showAddNodeDialog = true
                        },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                        border = BorderStroke(1.dp, RkNeonRed),
                        modifier = Modifier.testTag("color_nodes_add_button")
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(13.dp))
                        Spacer(Modifier.width(3.dp))
                        Text("Add Node", fontSize = 11.sp)
                    }
                }
            }

            // Zoom / Pan / Multi-select Control Strip
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = RkBackground,
                    border = BorderStroke(1.dp, RkBorder)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 4.dp)) {
                        IconButton(onClick = { zoom = (zoom - 0.15f).coerceIn(0.55f, 1.85f) }, modifier = Modifier.size(28.dp)) {
                            Icon(Icons.Filled.ZoomOut, "Zoom out graph", tint = RkTextPrimary, modifier = Modifier.size(15.dp))
                        }
                        Text("${(zoom * 100).roundToInt()}%", fontSize = 10.sp, color = RkTextSecondary)
                        IconButton(onClick = { zoom = (zoom + 0.15f).coerceIn(0.55f, 1.85f) }, modifier = Modifier.size(28.dp)) {
                            Icon(Icons.Filled.ZoomIn, "Zoom in graph", tint = RkTextPrimary, modifier = Modifier.size(15.dp))
                        }
                        IconButton(
                            onClick = { zoom = 1f; panX = 14f; panY = 24f },
                            modifier = Modifier.size(28.dp)
                        ) {
                            Icon(Icons.Filled.CenterFocusStrong, "Reset graph view", tint = RkSoftRed, modifier = Modifier.size(15.dp))
                        }
                    }
                }

                FilterChip(
                    selected = multiSelectMode,
                    onClick = {
                        multiSelectMode = !multiSelectMode
                        if (!multiSelectMode) multiSelectedIds = emptySet()
                    },
                    leadingIcon = {
                        Icon(
                            if (multiSelectMode) Icons.Filled.CheckBox else Icons.Filled.CheckBoxOutlineBlank,
                            contentDescription = null,
                            modifier = Modifier.size(14.dp)
                        )
                    },
                    label = { Text(if (multiSelectMode) "Multi (${multiSelectedIds.size})" else "Multi-Select", fontSize = 10.sp) },
                    modifier = Modifier.testTag("color_node_multiselect_toggle")
                )

                if (multiSelectMode && multiSelectedIds.isNotEmpty()) {
                    FilterChip(
                        selected = false,
                        onClick = { viewModel.batchBypassColorNodes(multiSelectedIds) },
                        label = { Text("Bypass", fontSize = 10.sp) }
                    )
                    FilterChip(
                        selected = false,
                        onClick = { showGroupDialog = true },
                        label = { Text("Group", fontSize = 10.sp) }
                    )
                    FilterChip(
                        selected = false,
                        onClick = {
                            viewModel.batchDeleteColorNodes(multiSelectedIds)
                            multiSelectedIds = emptySet()
                        },
                        label = { Text("Delete", fontSize = 10.sp, color = RkSoftRed) }
                    )
                }
            }

            if (connectSourceId != null) {
                Text(
                    "Tap any target node to connect from ${grade.colorNodes.firstOrNull { it.id == connectSourceId }?.label ?: "node"}...",
                    style = MaterialTheme.typography.labelSmall,
                    color = RkProGold
                )
            }

            // Interactive 2D Zoomable/Pannable Node Graph Canvas
            val cardWPx = with(density) { (NODE_CARD_W_DP * zoom).dp.toPx() }
            val cardHPx = with(density) { (NODE_CARD_H_DP * zoom).dp.toPx() }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(215.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(0xFF0A0A0D))
                    .clipToBounds()
                    .testTag("color_node_graph_canvas")
                    .pointerInput(Unit) {
                        detectTransformGestures { _, pan, gestureZoom, _ ->
                            zoom = (zoom * gestureZoom).coerceIn(0.55f, 1.85f)
                            panX += pan.x
                            panY += pan.y
                        }
                    }
                    .pointerInput(Unit) {
                        detectTapGestures(
                            onLongPress = {
                                addNodeInsertTargetId = null
                                showAddNodeDialog = true
                            },
                            onTap = {
                                connectSourceId = null
                            }
                        )
                    }
            ) {
                // Background Grid + Bezier Wires
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val gridStep = (26f * zoom).coerceAtLeast(14f)
                    val startX = ((panX % gridStep) + gridStep) % gridStep
                    val startY = ((panY % gridStep) + gridStep) % gridStep
                    var gx = startX
                    while (gx < size.width) {
                        drawLine(Color(0xFF1A1A22), Offset(gx, 0f), Offset(gx, size.height), strokeWidth = 1f)
                        gx += gridStep
                    }
                    var gy = startY
                    while (gy < size.height) {
                        drawLine(Color(0xFF1A1A22), Offset(0f, gy), Offset(size.width, gy), strokeWidth = 1f)
                        gy += gridStep
                    }

                    // Helper to compute node screen position
                    fun nodeOriginPx(node: ColorCorrectionNode, index: Int): Offset {
                        val nx = if (node.posX == 0f && index > 0) index * 145f else node.posX
                        val ny = if (node.posY == 0f) 40f + (index % 2) * 56f else node.posY
                        return Offset(panX + nx * zoom, panY + ny * zoom)
                    }

                    val posMap = grade.colorNodes.mapIndexed { idx, n -> n.id to nodeOriginPx(n, idx) }.toMap()

                    // Draw explicit connections (or sequential fallback wires if connections list empty)
                    val connections = if (grade.colorNodeConnections.isNotEmpty()) {
                        grade.colorNodeConnections.map { it.fromNodeId to it.toNodeId }
                    } else {
                        grade.colorNodes.zipWithNext { a, b -> a.id to b.id }
                    }

                    connections.forEach { (fromId, toId) ->
                        val p1 = posMap[fromId] ?: return@forEach
                        val p2 = posMap[toId] ?: return@forEach
                        val start = Offset(p1.x + cardWPx, p1.y + cardHPx * 0.5f)
                        val end = Offset(p2.x, p2.y + cardHPx * 0.5f)
                        val ctrlDx = ((end.x - start.x) * 0.5f).coerceIn(28f, 120f)
                        val path = Path().apply {
                            moveTo(start.x, start.y)
                            cubicTo(start.x + ctrlDx, start.y, end.x - ctrlDx, end.y, end.x, end.y)
                        }
                        val activeWire = fromId == selectedId || toId == selectedId
                        drawPath(
                            path = path,
                            color = if (activeWire) RkNeonRed else RkSoftRed.copy(alpha = 0.65f),
                            style = Stroke(width = if (activeWire) 3f else 2f, cap = StrokeCap.Round)
                        )
                    }

                    // Live wire while dragging from output port
                    val dragSrc = wireDragSourceId
                    val dragTip = wireDragTipCanvas
                    if (dragSrc != null && dragTip != null) {
                        val p1 = posMap[dragSrc]
                        if (p1 != null) {
                            val start = Offset(p1.x + cardWPx, p1.y + cardHPx * 0.5f)
                            val path = Path().apply {
                                moveTo(start.x, start.y)
                                cubicTo(start.x + 50f, start.y, dragTip.x - 50f, dragTip.y, dragTip.x, dragTip.y)
                            }
                            drawPath(path = path, color = RkProGold, style = Stroke(width = 3f, cap = StrokeCap.Round))
                        }
                    }
                }

                // Render draggable 2D Node Cards with Input/Output Port Handles
                grade.colorNodes.forEachIndexed { index, node ->
                    val baseX = if (node.posX == 0f && index > 0) index * 145f else node.posX
                    val baseY = if (node.posY == 0f) 40f + (index % 2) * 56f else node.posY
                    val screenX = panX + baseX * zoom
                    val screenY = panY + baseY * zoom
                    val sel = node.id == selectedId
                    val isMultiSel = node.id in multiSelectedIds
                    val isConnectSrc = node.id == connectSourceId || node.id == wireDragSourceId
                    val type = runCatching { ColorNodeType.valueOf(node.nodeType) }.getOrDefault(
                        if (node.parallel) ColorNodeType.PARALLEL else ColorNodeType.SERIAL
                    )
                    val categoryTint = when (type.category) {
                        ColorNodeCategory.SERIAL -> RkNeonRed
                        ColorNodeCategory.PARALLEL -> Color(0xFF38BDF8)
                        ColorNodeCategory.LAYER -> RkProGold
                        ColorNodeCategory.COLOR -> Color(0xFF4ADE80)
                        ColorNodeCategory.MASK -> Color(0xFFC084FC)
                        ColorNodeCategory.EFFECT -> Color(0xFFFB923C)
                        ColorNodeCategory.UTILITY -> RkTextSecondary
                    }

                    Box(
                        modifier = Modifier
                            .offset { IntOffset(screenX.roundToInt(), screenY.roundToInt()) }
                            .size(width = (NODE_CARD_W_DP * zoom).dp, height = (NODE_CARD_H_DP * zoom).dp)
                            .pointerInput(node.id, zoom) {
                                detectDragGestures { change, dragAmount ->
                                    change.consume()
                                    val newX = (baseX + dragAmount.x / zoom).coerceIn(-200f, 1800f)
                                    val newY = (baseY + dragAmount.y / zoom).coerceIn(-120f, 900f)
                                    viewModel.moveColorNodePosition(node.id, newX, newY)
                                }
                            }
                    ) {
                        Surface(
                            shape = RoundedCornerShape((10f * zoom).dp),
                            color = when {
                                isConnectSrc -> RkProGold.copy(alpha = 0.25f)
                                isMultiSel -> Color(0xFF1D3557)
                                sel -> RkDeepRedGlow
                                else -> RkPanelElevated
                            },
                            border = BorderStroke(
                                width = if (sel || isMultiSel || isConnectSrc) 1.6.dp else 1.dp,
                                color = when {
                                    isConnectSrc -> RkProGold
                                    isMultiSel -> Color(0xFF38BDF8)
                                    sel -> RkNeonRed
                                    node.enabled -> categoryTint.copy(alpha = 0.65f)
                                    else -> RkBorder.copy(alpha = 0.35f)
                                }
                            ),
                            modifier = Modifier
                                .fillMaxSize()
                                .testTag("color_node_card_${node.id}")
                                .combinedClickable(
                                    onClick = {
                                        val src = connectSourceId
                                        if (src != null && src != node.id) {
                                            viewModel.connectColorNodes(src, node.id)
                                            connectSourceId = null
                                        } else if (multiSelectMode) {
                                            multiSelectedIds = if (node.id in multiSelectedIds) {
                                                multiSelectedIds - node.id
                                            } else {
                                                multiSelectedIds + node.id
                                            }
                                            viewModel.selectActiveColorNode(node.id)
                                        } else {
                                            connectSourceId = null
                                            viewModel.selectActiveColorNode(node.id)
                                        }
                                    },
                                    onLongClick = {
                                        viewModel.selectActiveColorNode(node.id)
                                        contextMenuNode = node
                                    }
                                )
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = (8f * zoom).dp, vertical = (5f * zoom).dp),
                                verticalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        type.shortTag,
                                        fontSize = (8.5f * zoom).coerceIn(7f, 11f).sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (node.enabled) categoryTint else RkTextSecondary
                                    )
                                    if (!node.enabled) {
                                        Text("OFF", fontSize = (7.5f * zoom).coerceIn(6.5f, 10f).sp, color = RkTextSecondary)
                                    } else if (node.groupName.isNotBlank()) {
                                        Text(node.groupName.take(6), fontSize = (7.5f * zoom).coerceIn(6.5f, 10f).sp, color = RkProGold)
                                    }
                                }
                                Text(
                                    node.label,
                                    fontSize = (10f * zoom).coerceIn(8f, 13f).sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (node.enabled) RkTextPrimary else RkTextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        // Input port dot (left edge)
                        Box(
                            modifier = Modifier
                                .align(Alignment.CenterStart)
                                .offset(x = (-5).dp)
                                .size(10.dp)
                                .clip(CircleShape)
                                .background(RkSuccess)
                        )

                        // Draggable Output port dot (right edge) for drag-to-connect wiring!
                        Box(
                            modifier = Modifier
                                .align(Alignment.CenterEnd)
                                .offset(x = 5.dp)
                                .size(12.dp)
                                .clip(CircleShape)
                                .background(if (wireDragSourceId == node.id) RkProGold else RkNeonRed)
                                .pointerInput(node.id, grade.colorNodes, zoom, panX, panY) {
                                    detectDragGestures(
                                        onDragStart = {
                                            wireDragSourceId = node.id
                                            wireDragTipCanvas = Offset(screenX + cardWPx, screenY + cardHPx * 0.5f)
                                        },
                                        onDrag = { change, dragAmount ->
                                            change.consume()
                                            wireDragTipCanvas = (wireDragTipCanvas ?: Offset(screenX + cardWPx, screenY + cardHPx * 0.5f)) + dragAmount
                                        },
                                        onDragEnd = {
                                            val tip = wireDragTipCanvas
                                            if (tip != null) {
                                                // Find closest target node input port within hit threshold
                                                val target = grade.colorNodes.mapIndexedNotNull { idx, cand ->
                                                    if (cand.id == node.id) return@mapIndexedNotNull null
                                                    val cx = panX + (if (cand.posX == 0f && idx > 0) idx * 145f else cand.posX) * zoom
                                                    val cy = panY + (if (cand.posY == 0f) 40f + (idx % 2) * 56f else cand.posY) * zoom + cardHPx * 0.5f
                                                    val dist = hypot(tip.x - cx, tip.y - cy)
                                                    if (dist < 64f * zoom) cand to dist else null
                                                }.minByOrNull { it.second }?.first
                                                if (target != null) {
                                                    viewModel.connectColorNodes(node.id, target.id)
                                                }
                                            }
                                            wireDragSourceId = null
                                            wireDragTipCanvas = null
                                        },
                                        onDragCancel = {
                                            wireDragSourceId = null
                                            wireDragTipCanvas = null
                                        }
                                    )
                                }
                        )
                    }
                }
            }

            // Selected Node Inspector (collapsible, supports all 21 node types)
            if (activeNode != null && showInspector) {
                val nodeType = runCatching { ColorNodeType.valueOf(activeNode.nodeType) }.getOrDefault(ColorNodeType.SERIAL)
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = RkBackground,
                    border = BorderStroke(1.dp, RkBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(9.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("${nodeType.label} Inspector", style = MaterialTheme.typography.labelMedium, color = RkSoftRed)
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                Switch(
                                    checked = activeNode.enabled,
                                    onCheckedChange = { on -> viewModel.updateColorCorrectionNode(activeNode.id) { it.copy(enabled = on) } },
                                    colors = SwitchDefaults.colors(checkedTrackColor = RkSuccess, checkedThumbColor = Color.White),
                                    modifier = Modifier.testTag("color_node_bypass_switch")
                                )
                                IconButton(
                                    onClick = { connectSourceId = if (connectSourceId == activeNode.id) null else activeNode.id },
                                    modifier = Modifier.size(28.dp).testTag("color_node_connect_button")
                                ) {
                                    Icon(Icons.Filled.Link, "Connect node", tint = if (connectSourceId == activeNode.id) RkProGold else RkTextPrimary, modifier = Modifier.size(15.dp))
                                }
                                IconButton(
                                    onClick = { viewModel.disconnectColorNode(activeNode.id) },
                                    modifier = Modifier.size(28.dp).testTag("color_node_disconnect_button")
                                ) {
                                    Icon(Icons.Filled.LinkOff, "Disconnect node", tint = RkTextSecondary, modifier = Modifier.size(15.dp))
                                }
                                IconButton(
                                    onClick = { viewModel.duplicateColorNode(activeNode.id) },
                                    modifier = Modifier.size(28.dp).testTag("color_node_duplicate_button")
                                ) {
                                    Icon(Icons.Filled.ContentCopy, "Duplicate node", tint = RkTextPrimary, modifier = Modifier.size(15.dp))
                                }
                                IconButton(
                                    onClick = { viewModel.deleteColorCorrectionNode(activeNode.id) },
                                    modifier = Modifier.size(28.dp).testTag("color_node_delete_button")
                                ) {
                                    Icon(Icons.Filled.Delete, "Delete node", tint = RkSoftRed, modifier = Modifier.size(15.dp))
                                }
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                            OutlinedTextField(
                                value = activeNode.label,
                                onValueChange = { v -> viewModel.updateColorCorrectionNode(activeNode.id) { it.copy(label = v.take(24)) } },
                                label = { Text("Node Label", fontSize = 10.sp) },
                                singleLine = true,
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = RkNeonRed,
                                    unfocusedBorderColor = RkBorder,
                                    focusedTextColor = RkTextPrimary,
                                    unfocusedTextColor = RkTextPrimary
                                ),
                                modifier = Modifier.weight(1.3f)
                            )
                            OutlinedTextField(
                                value = activeNode.groupName,
                                onValueChange = { v -> viewModel.updateColorCorrectionNode(activeNode.id) { it.copy(groupName = v.take(14)) } },
                                label = { Text("Group", fontSize = 10.sp) },
                                singleLine = true,
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = RkProGold,
                                    unfocusedBorderColor = RkBorder,
                                    focusedTextColor = RkTextPrimary,
                                    unfocusedTextColor = RkTextPrimary
                                ),
                                modifier = Modifier.weight(0.9f)
                            )
                        }

                        val commitGrade = { viewModel.commitInteractiveGrade() }
                        when (nodeType) {
                            ColorNodeType.BLUR -> {
                                RkLabeledSlider("Blur Radius", activeNode.blurAmount, 0f..1f, "${(activeNode.blurAmount * 100).toInt()}%", onValueChangeFinished = commitGrade) { v ->
                                    viewModel.scrubColorCorrectionNode(activeNode.id) { it.copy(blurAmount = v) }
                                }
                            }
                            ColorNodeType.SHARPEN -> {
                                RkLabeledSlider("Sharpen Strength", activeNode.sharpenAmount, 0f..1f, "${(activeNode.sharpenAmount * 100).toInt()}%", onValueChangeFinished = commitGrade) { v ->
                                    viewModel.scrubColorCorrectionNode(activeNode.id) { it.copy(sharpenAmount = v) }
                                }
                            }
                            ColorNodeType.GLOW -> {
                                RkLabeledSlider("Glow Bloom", activeNode.glowAmount, 0f..1f, "${(activeNode.glowAmount * 100).toInt()}%", onValueChangeFinished = commitGrade) { v ->
                                    viewModel.scrubColorCorrectionNode(activeNode.id) { it.copy(glowAmount = v) }
                                }
                            }
                            ColorNodeType.NOISE_REDUCTION -> {
                                RkLabeledSlider("Denoise Strength", activeNode.noiseReduction, 0f..1f, "${(activeNode.noiseReduction * 100).toInt()}%", onValueChangeFinished = commitGrade) { v ->
                                    viewModel.scrubColorCorrectionNode(activeNode.id) { it.copy(noiseReduction = v) }
                                }
                            }
                            ColorNodeType.COLOR_BALANCE -> {
                                RkLabeledSlider("Shadow Balance", activeNode.balanceShadows, -1f..1f, "%+.2f".format(activeNode.balanceShadows), onValueChangeFinished = commitGrade) { v ->
                                    viewModel.scrubColorCorrectionNode(activeNode.id) { it.copy(balanceShadows = v) }
                                }
                                RkLabeledSlider("Midtone Balance", activeNode.balanceMidtones, -1f..1f, "%+.2f".format(activeNode.balanceMidtones), onValueChangeFinished = commitGrade) { v ->
                                    viewModel.scrubColorCorrectionNode(activeNode.id) { it.copy(balanceMidtones = v) }
                                }
                                RkLabeledSlider("Highlight Balance", activeNode.balanceHighlights, -1f..1f, "%+.2f".format(activeNode.balanceHighlights), onValueChangeFinished = commitGrade) { v ->
                                    viewModel.scrubColorCorrectionNode(activeNode.id) { it.copy(balanceHighlights = v) }
                                }
                            }
                            ColorNodeType.RECTANGLE_MASK, ColorNodeType.CIRCLE_MASK,
                            ColorNodeType.POLYGON_MASK, ColorNodeType.GRADIENT_MASK -> {
                                RkLabeledSlider("Mask Center X", activeNode.maskCenterX, 0f..1f, "${(activeNode.maskCenterX * 100).toInt()}%", onValueChangeFinished = commitGrade) { v ->
                                    viewModel.scrubColorCorrectionNode(activeNode.id) { it.copy(maskCenterX = v) }
                                }
                                RkLabeledSlider("Mask Center Y", activeNode.maskCenterY, 0f..1f, "${(activeNode.maskCenterY * 100).toInt()}%", onValueChangeFinished = commitGrade) { v ->
                                    viewModel.scrubColorCorrectionNode(activeNode.id) { it.copy(maskCenterY = v) }
                                }
                                RkLabeledSlider("Mask Radius", activeNode.maskRadius, 0.08f..0.9f, "${(activeNode.maskRadius * 100).toInt()}%", onValueChangeFinished = commitGrade) { v ->
                                    viewModel.scrubColorCorrectionNode(activeNode.id) { it.copy(maskRadius = v) }
                                }
                                RkLabeledSlider("Mask Feather", activeNode.maskFeather, 0.01f..0.6f, "${(activeNode.maskFeather * 100).toInt()}%", onValueChangeFinished = commitGrade) { v ->
                                    viewModel.scrubColorCorrectionNode(activeNode.id) { it.copy(maskFeather = v) }
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("Invert Mask", style = MaterialTheme.typography.labelSmall, color = RkTextSecondary)
                                    Switch(
                                        checked = activeNode.maskInvert,
                                        onCheckedChange = { inv -> viewModel.updateColorCorrectionNode(activeNode.id) { it.copy(maskInvert = inv) } },
                                        colors = SwitchDefaults.colors(checkedTrackColor = RkNeonRed, checkedThumbColor = Color.White)
                                    )
                                }
                            }
                            ColorNodeType.RGB_CURVES -> {
                                RkLabeledSlider("Midtone Curve Lift", activeNode.curveMidBoost, -1f..1f, "%+.2f".format(activeNode.curveMidBoost), onValueChangeFinished = commitGrade) { v ->
                                    viewModel.scrubColorCorrectionNode(activeNode.id) { it.copy(curveMidBoost = v) }
                                }
                            }
                            ColorNodeType.HDR -> {
                                RkLabeledSlider("HDR Highlight Boost", activeNode.hdrZoneBoost, -1.5f..1.5f, "%+.2f EV".format(activeNode.hdrZoneBoost), onValueChangeFinished = commitGrade) { v ->
                                    viewModel.scrubColorCorrectionNode(activeNode.id) { it.copy(hdrZoneBoost = v) }
                                }
                            }
                            ColorNodeType.LUT -> {
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                    items(CubeLutEngine.BUILT_IN_LUTS) { meta ->
                                        FilterChip(
                                            selected = activeNode.lutName == meta.name,
                                            onClick = { viewModel.updateColorCorrectionNode(activeNode.id) { it.copy(lutName = meta.name) } },
                                            label = { Text(meta.name, fontSize = 10.sp) }
                                        )
                                    }
                                }
                                RkLabeledSlider("Node LUT Mix", activeNode.lutIntensity, 0f..1f, "${(activeNode.lutIntensity * 100).toInt()}%", onValueChangeFinished = commitGrade) { v ->
                                    viewModel.scrubColorCorrectionNode(activeNode.id) { it.copy(lutIntensity = v) }
                                }
                            }
                            ColorNodeType.COLOR_SPACE_TRANSFORM -> {
                                Text("Target Color Space", style = MaterialTheme.typography.labelSmall, color = RkTextSecondary)
                                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                    COLOR_SPACES_PRO.forEach { cs ->
                                        FilterChip(
                                            selected = activeNode.targetColorSpace == cs,
                                            onClick = { viewModel.updateColorCorrectionNode(activeNode.id) { it.copy(targetColorSpace = cs) } },
                                            label = { Text(cs, fontSize = 10.sp) }
                                        )
                                    }
                                }
                            }
                            ColorNodeType.ALPHA_OUTPUT -> {
                                RkLabeledSlider("Alpha Output Gain", activeNode.alphaGain, 0f..2f, "${(activeNode.alphaGain * 100).toInt()}%", onValueChangeFinished = commitGrade) { v ->
                                    viewModel.scrubColorCorrectionNode(activeNode.id) { it.copy(alphaGain = v) }
                                }
                            }
                            ColorNodeType.DELTA_KEYER -> {
                                val dk = grade.deltaKeyer
                                Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                    listOf("Green", "Blue", "Custom").forEach { preset ->
                                        FilterChip(
                                            selected = dk.preset.equals(preset, ignoreCase = true),
                                            onClick = { viewModel.applyDeltaKeyerPreset(preset) },
                                            label = { Text(preset, fontSize = 10.sp) }
                                        )
                                    }
                                    FilterChip(
                                        selected = dk.mattePreview,
                                        onClick = { viewModel.updateDeltaKeyer { it.copy(enabled = true, mattePreview = !it.mattePreview) } },
                                        label = { Text("Matte", fontSize = 10.sp) }
                                    )
                                }
                                RkLabeledSlider("Key Threshold", dk.threshold, 0.05f..0.8f, "${(dk.threshold * 100).toInt()}%", onValueChangeFinished = commitGrade) { v ->
                                    viewModel.scrubDeltaKeyer { it.copy(enabled = true, threshold = v) }
                                }
                                RkLabeledSlider("Softness", dk.softness, 0.01f..0.6f, "${(dk.softness * 100).toInt()}%", onValueChangeFinished = commitGrade) { v ->
                                    viewModel.scrubDeltaKeyer { it.copy(enabled = true, softness = v) }
                                }
                                RkLabeledSlider("Spill Suppression", dk.spillSuppression, 0f..1f, "${(dk.spillSuppression * 100).toInt()}%", onValueChangeFinished = commitGrade) { v ->
                                    viewModel.scrubDeltaKeyer { it.copy(enabled = true, spillSuppression = v) }
                                }
                                RkLabeledSlider("Despill", dk.despill, 0f..1f, "${(dk.despill * 100).toInt()}%", onValueChangeFinished = commitGrade) { v ->
                                    viewModel.scrubDeltaKeyer { it.copy(enabled = true, despill = v) }
                                }
                                RkLabeledSlider("Edge Refine", dk.edgeRefinement, 0f..1f, "${(dk.edgeRefinement * 100).toInt()}%", onValueChangeFinished = commitGrade) { v ->
                                    viewModel.scrubDeltaKeyer { it.copy(enabled = true, edgeRefinement = v) }
                                }
                                RkLabeledSlider("Clean Black", dk.cleanBlack, 0f..0.75f, "${(dk.cleanBlack * 100).toInt()}%", onValueChangeFinished = commitGrade) { v ->
                                    viewModel.scrubDeltaKeyer { it.copy(enabled = true, cleanBlack = v) }
                                }
                                RkLabeledSlider("Clean White", dk.cleanWhite, 0f..0.75f, "${(dk.cleanWhite * 100).toInt()}%", onValueChangeFinished = commitGrade) { v ->
                                    viewModel.scrubDeltaKeyer { it.copy(enabled = true, cleanWhite = v) }
                                }
                            }
                            ColorNodeType.MAGIC_MASK -> {
                                val mm = grade.magicMask
                                Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                    FilterChip(
                                        selected = mm.targetMode == "Person",
                                        onClick = { viewModel.runAutoMagicMask("Person") },
                                        label = { Text("Person", fontSize = 10.sp) }
                                    )
                                    FilterChip(
                                        selected = mm.targetMode == "Object",
                                        onClick = { viewModel.runAutoMagicMask("Object") },
                                        label = { Text("Object", fontSize = 10.sp) }
                                    )
                                    FilterChip(
                                        selected = mm.showOverlay,
                                        onClick = { viewModel.updateMagicMask { it.copy(showOverlay = !it.showOverlay) } },
                                        label = { Text("Overlay", fontSize = 10.sp) }
                                    )
                                    FilterChip(
                                        selected = mm.invert,
                                        onClick = { viewModel.updateMagicMask { it.copy(invert = !it.invert) } },
                                        label = { Text("Invert", fontSize = 10.sp) }
                                    )
                                }
                                RkLabeledSlider("Feather", mm.feather, 0f..1f, "${(mm.feather * 100).toInt()}%", onValueChangeFinished = { viewModel.updateMagicMask { it } }) { v ->
                                    viewModel.scrubMagicMask { it.copy(enabled = true, feather = v) }
                                }
                                RkLabeledSlider("Edge Refine", mm.edgeRefine, 0f..1f, "${(mm.edgeRefine * 100).toInt()}%", onValueChangeFinished = { viewModel.updateMagicMask { it } }) { v ->
                                    viewModel.scrubMagicMask { it.copy(enabled = true, edgeRefine = v) }
                                }
                                RkLabeledSlider("Background Dim", mm.backgroundDim, 0f..1f, "${(mm.backgroundDim * 100).toInt()}%", onValueChangeFinished = commitGrade) { v ->
                                    viewModel.scrubMagicMask { it.copy(enabled = true, isolateSubject = true, backgroundDim = v) }
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    OutlinedButton(onClick = { viewModel.runRealMotionTrack() }, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)) {
                                        Text("Track Mask", fontSize = 10.sp)
                                    }
                                    OutlinedButton(onClick = { viewModel.clearMagicMaskStrokes() }, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)) {
                                        Text("Clear Strokes", fontSize = 10.sp, color = RkSoftRed)
                                    }
                                }
                            }
                            ColorNodeType.TRACKER -> {
                                val tr = grade.tracker
                                Text("Target (${(tr.anchorU * 100).toInt()}%, ${(tr.anchorV * 100).toInt()}%) • ${tr.keyframes.size} solved frames", fontSize = 11.sp, color = RkProGold)
                                Button(
                                    onClick = { viewModel.runRealMotionTrack() },
                                    colors = ButtonDefaults.buttonColors(containerColor = RkPrimaryRed),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                                ) {
                                    Text(if (tr.isTracking) "Tracking..." else "Track Motion Across Frames", fontSize = 11.sp)
                                }
                            }
                            ColorNodeType.TRANSFORM -> {
                                Text("Drag, pinch & rotate directly on Preview Window.", fontSize = 10.5.sp, color = RkProGold)
                                OutlinedButton(onClick = { viewModel.resetClipTransform() }, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)) {
                                    Text("Reset Transform", fontSize = 10.sp)
                                }
                            }
                            else -> Unit
                        }

                        // Core Node Corrector Sliders
                        RkLabeledSlider("Exposure", activeNode.exposure, -1.5f..1.5f, "%+.2f EV".format(activeNode.exposure), onValueChangeFinished = commitGrade) { v ->
                            viewModel.scrubColorCorrectionNode(activeNode.id) { it.copy(exposure = v) }
                        }
                        RkLabeledSlider("Contrast", activeNode.contrast, 0.4f..1.8f, "${"%.2f".format(activeNode.contrast)}", onValueChangeFinished = commitGrade) { v ->
                            viewModel.scrubColorCorrectionNode(activeNode.id) { it.copy(contrast = v) }
                        }
                        RkLabeledSlider("Saturation", activeNode.saturation, 0f..2f, "${(activeNode.saturation * 100).toInt()}%", onValueChangeFinished = commitGrade) { v ->
                            viewModel.scrubColorCorrectionNode(activeNode.id) { it.copy(saturation = v) }
                        }
                        RkLabeledSlider("Temp / Warmth", activeNode.temperature, -1f..1f, "${(activeNode.temperature * 100).toInt()}", onValueChangeFinished = commitGrade) { v ->
                            viewModel.scrubColorCorrectionNode(activeNode.id) { it.copy(temperature = v) }
                        }
                        RkLabeledSlider("Node Key Output (Mix)", activeNode.mixAmount, 0f..1f, "${(activeNode.mixAmount * 100).toInt()}%", onValueChangeFinished = commitGrade) { v ->
                            viewModel.scrubColorCorrectionNode(activeNode.id) { it.copy(mixAmount = v) }
                        }
                    }
                }
            }
        }
    }

    // =========================================================================
    // CATEGORIZED ADD NODE MENU (Long-Press Empty Graph Area or "+ Add Node")
    // =========================================================================
    if (showAddNodeDialog) {
        ColorNodeCategorizedAddDialog(
            hasSelectedNode = activeNode != null,
            insertRelativeHint = addNodeInsertTargetId?.let { if (addNodeInsertBefore) "Insert Before Node" else "Insert After Node" },
            onDismiss = {
                showAddNodeDialog = false
                addNodeInsertTargetId = null
            },
            onAddNodeType = { type ->
                val targetId = addNodeInsertTargetId
                if (targetId != null) {
                    viewModel.addColorNodeRelative(type, targetId, addNodeInsertBefore)
                } else {
                    viewModel.addColorNodeOfType(type)
                }
                showAddNodeDialog = false
                addNodeInsertTargetId = null
            },
            onAddSerialBefore = {
                activeNode?.let { viewModel.addColorNodeRelative(ColorNodeType.SERIAL, it.id, insertBefore = true) }
                    ?: viewModel.addColorNodeOfType(ColorNodeType.SERIAL)
                showAddNodeDialog = false
            },
            onAddSerialAfter = {
                activeNode?.let { viewModel.addColorNodeRelative(ColorNodeType.SERIAL, it.id, insertBefore = false) }
                    ?: viewModel.addColorNodeOfType(ColorNodeType.SERIAL)
                showAddNodeDialog = false
            },
            onUtilityAction = { action ->
                showAddNodeDialog = false
                val target = activeNode ?: return@ColorNodeCategorizedAddDialog
                when (action) {
                    "bypass" -> viewModel.updateColorCorrectionNode(target.id) { it.copy(enabled = !it.enabled) }
                    "disable" -> viewModel.updateColorCorrectionNode(target.id) { it.copy(enabled = false) }
                    "group" -> {
                        multiSelectedIds = multiSelectedIds + target.id
                        showGroupDialog = true
                    }
                    "rename" -> {
                        renameText = target.label
                        renameDialogNode = target
                    }
                    "duplicate" -> viewModel.duplicateColorNode(target.id)
                    "delete" -> viewModel.deleteColorCorrectionNode(target.id)
                }
            }
        )
    }

    // =========================================================================
    // EXISTING NODE LONG-PRESS CONTEXT MENU
    // =========================================================================
    contextMenuNode?.let { node ->
        Dialog(onDismissRequest = { contextMenuNode = null }) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = RkPanel,
                border = BorderStroke(1.dp, RkNeonRed.copy(0.65f)),
                modifier = Modifier.fillMaxWidth().testTag("color_node_context_menu")
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(node.label, style = MaterialTheme.typography.titleSmall, color = RkTextPrimary)
                            Text(if (node.enabled) "Active Node" else "Bypassed / Disabled", fontSize = 11.sp, color = RkSoftRed)
                        }
                        IconButton(onClick = { contextMenuNode = null }, modifier = Modifier.size(32.dp)) {
                            Icon(Icons.Filled.Close, "Close node menu", tint = RkTextSecondary)
                        }
                    }
                    HorizontalDivider(color = RkBorder)

                    @Composable
                    fun NodeCtxRow(label: String, icon: androidx.compose.ui.graphics.vector.ImageVector, tint: Color = RkTextPrimary, onClick: () -> Unit) {
                        Surface(
                            onClick = {
                                contextMenuNode = null
                                onClick()
                            },
                            shape = RoundedCornerShape(10.dp),
                            color = RkBackground,
                            border = BorderStroke(1.dp, RkBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(18.dp))
                                Text(label, style = MaterialTheme.typography.bodyMedium, color = tint)
                            }
                        }
                    }

                    NodeCtxRow(
                        if (node.enabled) "Bypass Node" else "Enable Node",
                        Icons.Filled.PowerSettingsNew,
                        if (node.enabled) RkProGold else RkSuccess
                    ) { viewModel.updateColorCorrectionNode(node.id) { it.copy(enabled = !it.enabled) } }

                    if (node.enabled) {
                        NodeCtxRow("Disable Node", Icons.Filled.Close, RkTextSecondary) {
                            viewModel.updateColorCorrectionNode(node.id) { it.copy(enabled = false) }
                        }
                    }
                    NodeCtxRow("Duplicate Node", Icons.Filled.ContentCopy) { viewModel.duplicateColorNode(node.id) }
                    NodeCtxRow("Rename Node", Icons.Filled.Edit) {
                        renameText = node.label
                        renameDialogNode = node
                    }
                    NodeCtxRow("Add Node Before", Icons.Filled.Add, RkSuccess) {
                        addNodeInsertTargetId = node.id
                        addNodeInsertBefore = true
                        showAddNodeDialog = true
                    }
                    NodeCtxRow("Add Node After", Icons.Filled.Add, RkSuccess) {
                        addNodeInsertTargetId = node.id
                        addNodeInsertBefore = false
                        showAddNodeDialog = true
                    }
                    NodeCtxRow("Node Settings", Icons.Filled.Tune, RkNeonRed) {
                        viewModel.selectActiveColorNode(node.id)
                        showInspector = true
                    }
                    NodeCtxRow("Delete Node", Icons.Filled.Delete, RkSoftRed) {
                        viewModel.deleteColorCorrectionNode(node.id)
                    }
                }
            }
        }
    }

    // Rename Node Dialog
    renameDialogNode?.let { target ->
        AlertDialog(
            onDismissRequest = { renameDialogNode = null },
            containerColor = RkPanel,
            title = { Text("Rename Color Node", color = RkTextPrimary) },
            text = {
                OutlinedTextField(
                    value = renameText,
                    onValueChange = { renameText = it.take(28) },
                    label = { Text("Node Name") },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = RkNeonRed,
                        unfocusedBorderColor = RkBorder,
                        focusedTextColor = RkTextPrimary,
                        unfocusedTextColor = RkTextPrimary
                    )
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.renameColorNode(target.id, renameText.trim().ifBlank { target.label })
                        renameDialogNode = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = RkPrimaryRed)
                ) { Text("Rename") }
            },
            dismissButton = {
                TextButton(onClick = { renameDialogNode = null }) { Text("Cancel", color = RkTextSecondary) }
            }
        )
    }

    // Group Nodes Dialog
    if (showGroupDialog) {
        AlertDialog(
            onDismissRequest = { showGroupDialog = false },
            containerColor = RkPanel,
            title = { Text("Group Selected Nodes", color = RkTextPrimary) },
            text = {
                OutlinedTextField(
                    value = groupNameInput,
                    onValueChange = { groupNameInput = it.take(16) },
                    label = { Text("Group Name") },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = RkProGold,
                        unfocusedBorderColor = RkBorder,
                        focusedTextColor = RkTextPrimary,
                        unfocusedTextColor = RkTextPrimary
                    )
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val ids = multiSelectedIds.ifEmpty { setOfNotNull(activeNode?.id) }
                        viewModel.groupColorNodes(ids, groupNameInput.trim().ifBlank { "Group" })
                        showGroupDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = RkPrimaryRed)
                ) { Text("Apply Group") }
            },
            dismissButton = {
                TextButton(onClick = { showGroupDialog = false }) { Text("Cancel", color = RkTextSecondary) }
            }
        )
    }
}

@Composable
private fun ColorNodeCategorizedAddDialog(
    hasSelectedNode: Boolean,
    insertRelativeHint: String?,
    onDismiss: () -> Unit,
    onAddNodeType: (ColorNodeType) -> Unit,
    onAddSerialBefore: () -> Unit,
    onAddSerialAfter: () -> Unit,
    onUtilityAction: (String) -> Unit
) {
    var selectedCategory by remember { mutableStateOf(ColorNodeCategory.SERIAL) }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = RkPanel,
            border = BorderStroke(1.dp, RkNeonRed.copy(0.75f)),
            modifier = Modifier.fillMaxWidth().heightIn(max = 520.dp).testTag("color_node_add_category_dialog")
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text("Add Color Node", style = MaterialTheme.typography.titleMedium, color = RkTextPrimary)
                        Text(insertRelativeHint ?: "Choose a category to insert into graph", fontSize = 11.sp, color = RkSoftRed)
                    }
                    IconButton(onClick = onDismiss, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.Filled.Close, "Close add node dialog", tint = RkTextSecondary)
                    }
                }

                // Category tabs
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(ColorNodeCategory.entries) { cat ->
                        FilterChip(
                            selected = selectedCategory == cat,
                            onClick = { selectedCategory = cat },
                            label = { Text(cat.label, fontSize = 11.sp) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = RkDeepRedGlow,
                                selectedLabelColor = RkTextPrimary,
                                containerColor = RkBackground,
                                labelColor = RkTextSecondary
                            )
                        )
                    }
                }

                HorizontalDivider(color = RkBorder)

                LazyColumn(
                    modifier = Modifier.weight(1f, fill = false),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (selectedCategory == ColorNodeCategory.SERIAL) {
                        item {
                            AddNodeRowItem("SER", "Serial Node", "Standard chained corrector", RkNeonRed) { onAddNodeType(ColorNodeType.SERIAL) }
                        }
                        item {
                            AddNodeRowItem("BEF", "Serial Before", "Insert serial node before active node", RkSuccess) { onAddSerialBefore() }
                        }
                        item {
                            AddNodeRowItem("AFT", "Serial After", "Insert serial node after active node", RkSuccess) { onAddSerialAfter() }
                        }
                    } else if (selectedCategory == ColorNodeCategory.UTILITY) {
                        item {
                            AddNodeRowItem("ALP", "Alpha Output", "External alpha gain / key output", RkProGold) { onAddNodeType(ColorNodeType.ALPHA_OUTPUT) }
                        }
                        if (hasSelectedNode) {
                            item { AddNodeRowItem("BYP", "Bypass Node", "Toggle bypass on active node", RkProGold) { onUtilityAction("bypass") } }
                            item { AddNodeRowItem("OFF", "Disable Node", "Turn off active node", RkTextSecondary) { onUtilityAction("disable") } }
                            item { AddNodeRowItem("GRP", "Group Nodes", "Assign group label to selection", Color(0xFF38BDF8)) { onUtilityAction("group") } }
                            item { AddNodeRowItem("REN", "Rename Node", "Rename active color node", RkTextPrimary) { onUtilityAction("rename") } }
                            item { AddNodeRowItem("DUP", "Duplicate Node", "Clone active node & parameters", RkSuccess) { onUtilityAction("duplicate") } }
                            item { AddNodeRowItem("DEL", "Delete Node", "Remove active node from graph", RkSoftRed) { onUtilityAction("delete") } }
                        }
                    } else {
                        val types = ColorNodeType.entries.filter { it.category == selectedCategory }
                        items(types) { nodeType ->
                            val badgeColor = when (selectedCategory) {
                                ColorNodeCategory.PARALLEL -> Color(0xFF38BDF8)
                                ColorNodeCategory.LAYER -> RkProGold
                                ColorNodeCategory.COLOR -> Color(0xFF4ADE80)
                                ColorNodeCategory.MASK -> Color(0xFFC084FC)
                                ColorNodeCategory.EFFECT -> Color(0xFFFB923C)
                                else -> RkNeonRed
                            }
                            AddNodeRowItem(nodeType.shortTag, nodeType.label, "${selectedCategory.label} processing node", badgeColor) {
                                onAddNodeType(nodeType)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AddNodeRowItem(
    tag: String,
    title: String,
    subtitle: String,
    badgeColor: Color,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(10.dp),
        color = RkBackground,
        border = BorderStroke(1.dp, RkBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(6.dp),
                color = badgeColor.copy(alpha = 0.16f),
                border = BorderStroke(1.dp, badgeColor.copy(alpha = 0.6f))
            ) {
                Text(
                    tag,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = badgeColor,
                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.bodyMedium, color = RkTextPrimary, fontWeight = FontWeight.SemiBold)
                Text(subtitle, fontSize = 10.5.sp, color = RkTextSecondary)
            }
            Icon(Icons.Filled.Add, contentDescription = null, tint = RkNeonRed, modifier = Modifier.size(16.dp))
        }
    }
}

/**
 * 3D .cube LUT System, Visual LUT Preview Swatches, Film Emulation, Color Space Transform,
 * and Custom Saved Grades.
 */
@Composable
fun LutsAndPresetsSection(
    grade: ColorGradeState,
    savedGrades: List<SavedColorGradePreset>,
    viewModel: EditorViewModel,
    onImportCubeLut: () -> Unit,
    onRequestSaveGrade: () -> Unit
) {
    NeonGlassPanel(glowActive = grade.lutName.isNotBlank()) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("3D .cube LUT Engine", style = MaterialTheme.typography.titleSmall, color = RkTextPrimary)
                Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    OutlinedButton(
                        onClick = onImportCubeLut,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                        border = BorderStroke(1.dp, RkNeonRed),
                        modifier = Modifier.testTag("color_import_lut_button")
                    ) {
                        Icon(Icons.Filled.UploadFile, contentDescription = null, modifier = Modifier.size(13.dp))
                        Spacer(Modifier.width(3.dp))
                        Text("Import .cube", fontSize = 10.sp)
                    }
                    OutlinedButton(
                        onClick = { viewModel.exportCubeLutFile() },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                        border = BorderStroke(1.dp, RkProGold.copy(0.75f)),
                        modifier = Modifier.testTag("color_export_lut_button")
                    ) {
                        Icon(Icons.Filled.Download, contentDescription = null, tint = RkProGold, modifier = Modifier.size(13.dp))
                        Spacer(Modifier.width(3.dp))
                        Text("Export", fontSize = 10.sp, color = RkProGold)
                    }
                }
            }

            // Active LUT banner with Remove LUT button
            if (grade.lutName.isNotBlank()) {
                Surface(
                    shape = RoundedCornerShape(9.dp),
                    color = RkDeepRedGlow.copy(0.45f),
                    border = BorderStroke(1.dp, RkNeonRed.copy(0.75f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Active 3D LUT: ${grade.lutName}", style = MaterialTheme.typography.labelMedium, color = RkTextPrimary)
                            Text(
                                if (grade.lutFilePath.isNotBlank()) "Custom .cube 3D Table" else "17×17×17 Cinema 3D LUT",
                                style = MaterialTheme.typography.labelSmall,
                                color = RkSoftRed
                            )
                        }
                        IconButton(
                            onClick = { viewModel.removeLut() },
                            modifier = Modifier.size(28.dp).testTag("color_remove_lut_button")
                        ) {
                            Icon(Icons.Filled.Close, contentDescription = "Remove active LUT", tint = RkTextPrimary, modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }

            // Visual 3D LUT Preview Cards
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(CubeLutEngine.BUILT_IN_LUTS) { meta ->
                    val active = grade.lutName == meta.name && grade.lutFilePath.isBlank()
                    Surface(
                        onClick = { viewModel.applyBuiltIn3DLut(meta.name) },
                        shape = RoundedCornerShape(10.dp),
                        color = if (active) RkDeepRedGlow else RkBackground,
                        border = BorderStroke(1.dp, if (active) RkNeonRed else RkBorder),
                        modifier = Modifier.width(106.dp).testTag("lut_card_${meta.name.lowercase().replace(" ", "_")}")
                    ) {
                        Column(modifier = Modifier.padding(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(26.dp)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(
                                        Brush.horizontalGradient(
                                            listOf(Color(meta.swatchStartHex), Color(meta.swatchMidHex), Color(meta.swatchEndHex))
                                        )
                                    )
                            )
                            Text(meta.name, style = MaterialTheme.typography.labelSmall, color = RkTextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.SemiBold)
                            Text(meta.subtitle, fontSize = 9.sp, color = RkTextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }

            RkLabeledSlider(
                "LUT Intensity",
                grade.lutIntensity,
                0f..1f,
                "${(grade.lutIntensity * 100).toInt()}%",
                onValueChangeFinished = { viewModel.commitInteractiveGrade() }
            ) { v ->
                viewModel.scrubActiveColorGrade { it.copy(lutIntensity = v) }
            }

            Text("Film Stock Emulation", style = MaterialTheme.typography.labelMedium, color = RkSoftRed)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(FILM_EMULATIONS_PRO) { film ->
                    FilterChip(
                        selected = grade.filmEmulation == film,
                        onClick = { viewModel.updateActiveColorGrade { it.copy(filmEmulation = film) } },
                        label = { Text(film, style = MaterialTheme.typography.labelSmall) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = RkDeepRedGlow,
                            selectedLabelColor = RkTextPrimary,
                            containerColor = RkBackground,
                            labelColor = RkTextSecondary
                        )
                    )
                }
            }

            Text("Output Color Space", style = MaterialTheme.typography.labelMedium, color = RkSoftRed)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(COLOR_SPACES_PRO) { cs ->
                    FilterChip(
                        selected = grade.colorSpace == cs,
                        onClick = { viewModel.updateActiveColorGrade { it.copy(colorSpace = cs) } },
                        label = { Text(cs, style = MaterialTheme.typography.labelSmall) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = RkDeepRedGlow,
                            selectedLabelColor = RkTextPrimary,
                            containerColor = RkBackground,
                            labelColor = RkTextSecondary
                        )
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Saved Custom Grades (${savedGrades.size})", style = MaterialTheme.typography.labelMedium, color = RkTextPrimary)
                TextButton(onClick = onRequestSaveGrade, modifier = Modifier.testTag("color_save_custom_grade")) {
                    Text("+ Save Current", color = RkNeonRed, fontSize = 11.sp)
                }
            }
            if (savedGrades.isNotEmpty()) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(savedGrades, key = { it.id }) { preset ->
                        Surface(
                            onClick = { viewModel.applySavedColorGrade(preset) },
                            shape = RoundedCornerShape(8.dp),
                            color = RkPanelElevated,
                            border = BorderStroke(1.dp, RkProGold.copy(0.55f))
                        ) {
                            Text(preset.name, style = MaterialTheme.typography.labelSmall, color = RkTextPrimary, modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp))
                        }
                    }
                }
            }
        }
    }
}
