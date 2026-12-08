package com.example.ui.editor

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.Compare
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.media.ScopeData
import com.example.model.ColorCompareMode
import com.example.model.ColorGradeState
import com.example.model.SavedColorGradePreset
import com.example.model.ScopeMode
import com.example.ui.components.NeonGlassPanel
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
import kotlin.math.cos
import kotlin.math.sin

private val COLOR_TABS = listOf(
    "Primary",
    "Log",
    "HDR",
    "Bars",
    "Curves",
    "Qualifier",
    "Windows",
    "Nodes",
    "LUTs"
)

/**
 * Professional DaVinci Resolve-style Color Grading Workspace.
 * Every control modifies actual live GPU preview pixels, live scopes, and final exported video.
 */
@Composable
fun ColorWorkspace(
    grade: ColorGradeState,
    savedGrades: List<SavedColorGradePreset>,
    compareBeforeAfter: Boolean,
    scopeMode: ScopeMode,
    scopeData: ScopeData,
    viewModel: EditorViewModel,
    onImportCubeLut: () -> Unit,
    isLandscape: Boolean = false,
    modifier: Modifier = Modifier
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    var showSaveDialog by remember { mutableStateOf(false) }
    var saveName by remember { mutableStateOf("") }

    val colorCompareMode by viewModel.colorCompareMode.collectAsStateWithLifecycle()
    val gradeSelectedClip by viewModel.gradeSelectedClip.collectAsStateWithLifecycle()
    val eyedropperActive by viewModel.eyedropperActive.collectAsStateWithLifecycle()
    val lastPickedColor by viewModel.lastPickedColor.collectAsStateWithLifecycle()
    val canUndo by viewModel.canUndo.collectAsStateWithLifecycle()
    val canRedo by viewModel.canRedo.collectAsStateWithLifecycle()
    val project by viewModel.project.collectAsStateWithLifecycle()
    val selectedClipId by viewModel.selectedClipId.collectAsStateWithLifecycle()
    val selectedClip = remember(project.clips, selectedClipId) {
        project.clips.firstOrNull { it.id == selectedClipId }
    }

    val scroll = rememberScrollState()

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(scroll)
            .padding(horizontal = 4.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // ---- Grade Target Indicator (Selected Clip vs Master Timeline) ----
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                onClick = { viewModel.toggleGradeTarget() },
                shape = RoundedCornerShape(8.dp),
                color = if (gradeSelectedClip && selectedClip != null) RkDeepRedGlow else RkPanel,
                border = BorderStroke(1.dp, if (gradeSelectedClip && selectedClip != null) RkNeonRed else RkBorder),
                modifier = Modifier.testTag("color_grade_target_toggle")
            ) {
                Text(
                    text = if (gradeSelectedClip && selectedClip != null) {
                        "Target: Clip (${selectedClip.title.take(16)})"
                    } else {
                        "Target: Master Timeline"
                    },
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = RkTextPrimary,
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                )
            }
            if (grade.presetName.isNotBlank() && grade.presetName != "Neutral") {
                Text(
                    text = grade.presetName,
                    fontSize = 10.5.sp,
                    color = RkProGold,
                    fontWeight = FontWeight.Medium
                )
            }
        }

        // ---- Top Pro Action Bar ----
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ColorActionChip(
                label = when (colorCompareMode) {
                    ColorCompareMode.OFF -> "Compare"
                    ColorCompareMode.BEFORE_AFTER -> "Original"
                    ColorCompareMode.SPLIT_SCREEN -> "Split Wipe"
                },
                icon = Icons.Filled.Compare,
                active = colorCompareMode != ColorCompareMode.OFF,
                tag = "color_compare_button",
                onClick = {
                    val next = when (colorCompareMode) {
                        ColorCompareMode.OFF -> ColorCompareMode.SPLIT_SCREEN
                        ColorCompareMode.SPLIT_SCREEN -> ColorCompareMode.BEFORE_AFTER
                        ColorCompareMode.BEFORE_AFTER -> ColorCompareMode.OFF
                    }
                    viewModel.setColorCompareMode(next)
                }
            )
            ColorActionChip(
                label = if (grade.bypassAll) "Bypassed" else "Bypass",
                icon = Icons.Filled.VisibilityOff,
                active = grade.bypassAll,
                tag = "color_bypass_button",
                onClick = { viewModel.toggleColorBypass() }
            )
            ColorActionChip(
                label = "Auto Match",
                icon = Icons.Filled.AutoFixHigh,
                active = false,
                tag = "color_auto_match_button",
                onClick = { viewModel.applyAutoColorMatch() }
            )
            ColorActionChip(
                label = "Copy",
                icon = Icons.Filled.ContentCopy,
                active = false,
                tag = "color_copy_button",
                onClick = { viewModel.copyCurrentColorGrade() }
            )
            ColorActionChip(
                label = "Paste",
                icon = Icons.Filled.ContentPaste,
                active = false,
                tag = "color_paste_button",
                onClick = { viewModel.pasteColorGrade() }
            )
            ColorActionChip(
                label = "Apply All",
                icon = Icons.Filled.DoneAll,
                active = false,
                tag = "color_apply_all_button",
                onClick = { viewModel.applyCurrentGradeToAllClips() }
            )
            ColorActionChip(
                label = "Save",
                icon = Icons.Filled.BookmarkAdd,
                active = false,
                tag = "color_save_grade_button",
                onClick = { showSaveDialog = true }
            )
            ColorActionChip(
                label = "Reset",
                icon = Icons.Filled.RestartAlt,
                active = false,
                tag = "color_reset_button",
                onClick = { viewModel.resetColorGrade() }
            )
        }

        // ---- Live Graded Video Scopes (Parade / Waveform / Luma / Histogram / Vectorscope) ----
        VideoScopesPanel(
            scopeMode = scopeMode,
            scopeData = scopeData,
            onSelectScopeMode = { viewModel.setScopeMode(it) },
            scopeHeightDp = if (isLandscape) 114 else 94
        )

        // ---- Pro Grading Tool Tabs (All 9 Modules) ----
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            COLOR_TABS.forEachIndexed { idx, label ->
                FilterChip(
                    selected = selectedTab == idx,
                    onClick = { selectedTab = idx },
                    label = { Text(label, style = MaterialTheme.typography.labelSmall) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = RkDeepRedGlow,
                        selectedLabelColor = RkTextPrimary,
                        containerColor = RkPanel,
                        labelColor = RkTextSecondary
                    ),
                    modifier = Modifier.testTag("color_tab_${label.lowercase()}")
                )
            }
        }

        when (selectedTab) {
            0 -> PrimaryColorWheelsSection(grade = grade, viewModel = viewModel)
            1 -> LogColorWheelsSection(grade = grade, viewModel = viewModel)
            2 -> HdrZonesSection(grade = grade, viewModel = viewModel)
            3 -> PrimaryBarsSection(grade = grade, viewModel = viewModel)
            4 -> ColorCurvesEditorSection(grade = grade, viewModel = viewModel)
            5 -> HslQualifierSection(
                grade = grade,
                eyedropperActive = eyedropperActive,
                lastPickedColor = lastPickedColor,
                viewModel = viewModel
            )
            6 -> PowerWindowsSection(grade = grade, viewModel = viewModel)
            7 -> ColorNodesGraphSection(
                grade = grade,
                canUndo = canUndo,
                canRedo = canRedo,
                viewModel = viewModel
            )
            else -> LutsAndPresetsSection(
                grade = grade,
                savedGrades = savedGrades,
                viewModel = viewModel,
                onImportCubeLut = onImportCubeLut,
                onRequestSaveGrade = { showSaveDialog = true }
            )
        }

        Spacer(Modifier.height(14.dp))
    }

    if (showSaveDialog) {
        AlertDialog(
            onDismissRequest = { showSaveDialog = false },
            containerColor = RkPanelElevated,
            title = { Text("Save Custom Color Grade", color = RkTextPrimary) },
            text = {
                OutlinedTextField(
                    value = saveName,
                    onValueChange = { saveName = it },
                    label = { Text("Preset Name") },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = RkNeonRed,
                        unfocusedBorderColor = RkBorder,
                        focusedTextColor = RkTextPrimary,
                        unfocusedTextColor = RkTextPrimary
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.saveCurrentColorGrade(saveName)
                        saveName = ""
                        showSaveDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = RkPrimaryRed)
                ) {
                    Text("Save Grade")
                }
            },
            dismissButton = {
                TextButton(onClick = { showSaveDialog = false }) {
                    Text("Cancel", color = RkTextSecondary)
                }
            }
        )
    }
}

@Composable
private fun ColorActionChip(
    label: String,
    icon: ImageVector,
    active: Boolean,
    tag: String,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(9.dp),
        color = if (active) RkDeepRedGlow else RkPanel,
        border = BorderStroke(1.dp, if (active) RkNeonRed else RkBorder),
        modifier = Modifier.testTag(tag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(icon, contentDescription = label, tint = if (active) RkNeonRed else RkTextPrimary, modifier = Modifier.size(13.dp))
            Text(label, fontSize = 10.5.sp, color = RkTextPrimary)
        }
    }
}

/**
 * Live Video Scopes Panel (RGB Parade, Waveform, Luma, Histogram, Vectorscope with Skin Tone Line).
 * Reusable in both docked Color Page and Floating PiP Scopes window.
 */
@Composable
fun VideoScopesPanel(
    scopeMode: ScopeMode,
    scopeData: ScopeData,
    onSelectScopeMode: (ScopeMode) -> Unit,
    scopeHeightDp: Int = 96
) {
    NeonGlassPanel(glowActive = false) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ScopeMode.entries.forEach { mode ->
                    val sel = scopeMode == mode
                    Surface(
                        onClick = { onSelectScopeMode(mode) },
                        shape = RoundedCornerShape(7.dp),
                        color = if (sel) RkDeepRedGlow else RkBackground,
                        border = BorderStroke(1.dp, if (sel) RkNeonRed else RkBorder),
                        modifier = Modifier.testTag("scope_mode_${mode.name.lowercase()}")
                    ) {
                        Text(
                            text = mode.label,
                            fontSize = 10.sp,
                            color = if (sel) RkTextPrimary else RkTextSecondary,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                        )
                    }
                }
            }

            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(scopeHeightDp.dp)
                    .background(RkBackground, RoundedCornerShape(8.dp))
                    .padding(6.dp)
            ) {
                val w = size.width
                val h = size.height

                // IRE Reference Graticule (0, 25, 50, 75, 100%)
                listOf(0f, 0.25f, 0.5f, 0.75f, 1f).forEach { frac ->
                    val y = h * (1f - frac)
                    drawLine(RkBorder.copy(alpha = 0.5f), Offset(0f, y), Offset(w, y), 1f)
                }

                when (scopeMode) {
                    ScopeMode.RGB_PARADE -> {
                        val third = w / 3f
                        drawChannelTrace(scopeData.redParade, 0f, third - 4f, h, Color(0xFFFF3B4D))
                        drawChannelTrace(scopeData.greenParade, third + 2f, third - 4f, h, Color(0xFF34D399))
                        drawChannelTrace(scopeData.blueParade, third * 2f + 4f, third - 4f, h, Color(0xFF60A5FA))
                    }
                    ScopeMode.WAVEFORM -> {
                        drawChannelTrace(scopeData.redParade, 0f, w, h, Color(0xFFFF3B4D).copy(0.78f))
                        drawChannelTrace(scopeData.greenParade, 0f, w, h, Color(0xFF34D399).copy(0.78f))
                        drawChannelTrace(scopeData.blueParade, 0f, w, h, Color(0xFF60A5FA).copy(0.78f))
                        drawChannelTrace(scopeData.lumaWaveform, 0f, w, h, Color.White.copy(0.85f))
                    }
                    ScopeMode.LUMA_WAVEFORM -> {
                        drawChannelTrace(scopeData.lumaWaveform, 0f, w, h, Color(0xFFF8FAFC))
                    }
                    ScopeMode.HISTOGRAM -> {
                        drawHistogramOverlay(scopeData.redHist, w, h, Color(0xFFFF3B4D).copy(alpha = 0.45f))
                        drawHistogramOverlay(scopeData.greenHist, w, h, Color(0xFF34D399).copy(alpha = 0.45f))
                        drawHistogramOverlay(scopeData.blueHist, w, h, Color(0xFF60A5FA).copy(alpha = 0.45f))
                    }
                    ScopeMode.VECTORSCOPE -> {
                        val center = Offset(w / 2f, h / 2f)
                        val rad = (minOf(w, h) / 2f - 4f).coerceAtLeast(10f)
                        drawCircle(RkBorder, radius = rad, center = center, style = Stroke(1.2f))
                        drawCircle(RkBorder.copy(0.45f), radius = rad * 0.5f, center = center, style = Stroke(1f))
                        drawLine(RkBorder.copy(0.55f), Offset(center.x - rad, center.y), Offset(center.x + rad, center.y), 1f)
                        drawLine(RkBorder.copy(0.55f), Offset(center.x, center.y - rad), Offset(center.x, center.y + rad), 1f)
                        // Skin-tone I-line (123 deg)
                        val skinRad = Math.toRadians(-123.0)
                        drawLine(
                            color = RkProGold.copy(alpha = 0.72f),
                            start = center,
                            end = Offset(center.x + cos(skinRad).toFloat() * rad, center.y + sin(skinRad).toFloat() * rad),
                            strokeWidth = 1.4f
                        )
                        // Primary color targets (R, Mg, B, Cy, G, Yl)
                        val targetAngles = listOf(103.0 to Color(0xFFFF3B4D), 61.0 to Color(0xFFE879F9), 347.0 to Color(0xFF60A5FA), 283.0 to Color(0xFF22D3EE), 241.0 to Color(0xFF34D399), 167.0 to Color(0xFFFACC15))
                        targetAngles.forEach { (deg, col) ->
                            val a = Math.toRadians(-deg)
                            val tx = center.x + cos(a).toFloat() * rad * 0.75f
                            val ty = center.y + sin(a).toFloat() * rad * 0.75f
                            drawCircle(col.copy(0.75f), radius = 3.2f, center = Offset(tx, ty), style = Stroke(1.2f))
                        }
                        scopeData.vectorPoints.forEach { (cb, cr) ->
                            val px = center.x + (cb * 1.9f).coerceIn(-0.98f, 0.98f) * rad
                            val py = center.y - (cr * 1.9f).coerceIn(-0.98f, 0.98f) * rad
                            drawCircle(RkNeonRed.copy(alpha = 0.72f), radius = 2.1f, center = Offset(px, py))
                        }
                    }
                }
            }
        }
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawChannelTrace(
    values: List<Float>,
    startX: Float,
    width: Float,
    height: Float,
    color: Color
) {
    if (values.size < 2) return
    val path = Path()
    val step = width / (values.size - 1)
    values.forEachIndexed { idx, v ->
        val x = startX + idx * step
        val y = height * (1f - v.coerceIn(0f, 1f))
        if (idx == 0) path.moveTo(x, y) else path.lineTo(x, y)
    }
    drawPath(path, color = color, style = Stroke(width = 2.0f))
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawHistogramOverlay(
    bins: List<Float>,
    width: Float,
    height: Float,
    color: Color
) {
    if (bins.isEmpty()) return
    val barW = width / bins.size
    bins.forEachIndexed { idx, v ->
        val h = height * v.coerceIn(0f, 1f)
        drawRect(
            color = color,
            topLeft = Offset(idx * barW, height - h),
            size = androidx.compose.ui.geometry.Size((barW - 1f).coerceAtLeast(1f), h)
        )
    }
}
