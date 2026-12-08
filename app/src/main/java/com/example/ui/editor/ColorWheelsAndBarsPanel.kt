package com.example.ui.editor

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.ColorGradeState
import com.example.model.ColorWheelValue
import com.example.model.HdrZoneValue
import com.example.model.HdrZonesState
import com.example.model.LogWheelsState
import com.example.ui.components.NeonGlassPanel
import com.example.ui.components.RkLabeledSlider
import com.example.ui.theme.JetBrainsMonoFontFamily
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
import com.example.viewmodel.EditorViewModel
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/**
 * Primary Color Wheels (Lift, Gamma, Gain, Offset) with interactive 2D color wheel dragging,
 * master luminance slider, individual R/G/B channel controls, numeric readouts, and per-wheel reset.
 */
@Composable
fun PrimaryColorWheelsSection(
    grade: ColorGradeState,
    viewModel: EditorViewModel
) {
    var expandedRgbWheel by remember { mutableIntStateOf(0) } // 0=Lift, 1=Gamma, 2=Gain, 3=Offset

    NeonGlassPanel(glowActive = false) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Primary Wheels (Lift / Gamma / Gain / Offset)", style = MaterialTheme.typography.titleSmall, color = RkTextPrimary)
                TextButton(
                    onClick = {
                        viewModel.updateActiveColorGrade {
                            it.copy(
                                lift = ColorWheelValue(),
                                gamma = ColorWheelValue(),
                                gain = ColorWheelValue(),
                                offset = ColorWheelValue()
                            )
                        }
                    },
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                    modifier = Modifier.testTag("color_reset_primary_wheels")
                ) {
                    Text("Reset All", fontSize = 11.sp, color = RkSoftRed)
                }
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ProColorWheelCard(
                    title = "LIFT",
                    value = grade.lift,
                    selected = expandedRgbWheel == 0,
                    onSelect = { expandedRgbWheel = 0 },
                    onDragStart = { viewModel.beginInteractiveGrade() },
                    onChange = { v -> viewModel.scrubActiveColorGrade { it.copy(lift = v) } },
                    onDragEnd = { viewModel.commitInteractiveGrade() },
                    onReset = { viewModel.updateActiveColorGrade { it.copy(lift = ColorWheelValue()) } },
                    modifier = Modifier.weight(1f)
                )
                ProColorWheelCard(
                    title = "GAMMA",
                    value = grade.gamma,
                    selected = expandedRgbWheel == 1,
                    onSelect = { expandedRgbWheel = 1 },
                    onDragStart = { viewModel.beginInteractiveGrade() },
                    onChange = { v -> viewModel.scrubActiveColorGrade { it.copy(gamma = v) } },
                    onDragEnd = { viewModel.commitInteractiveGrade() },
                    onReset = { viewModel.updateActiveColorGrade { it.copy(gamma = ColorWheelValue()) } },
                    modifier = Modifier.weight(1f)
                )
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ProColorWheelCard(
                    title = "GAIN",
                    value = grade.gain,
                    selected = expandedRgbWheel == 2,
                    onSelect = { expandedRgbWheel = 2 },
                    onDragStart = { viewModel.beginInteractiveGrade() },
                    onChange = { v -> viewModel.scrubActiveColorGrade { it.copy(gain = v) } },
                    onDragEnd = { viewModel.commitInteractiveGrade() },
                    onReset = { viewModel.updateActiveColorGrade { it.copy(gain = ColorWheelValue()) } },
                    modifier = Modifier.weight(1f)
                )
                ProColorWheelCard(
                    title = "OFFSET",
                    value = grade.offset,
                    selected = expandedRgbWheel == 3,
                    onSelect = { expandedRgbWheel = 3 },
                    onDragStart = { viewModel.beginInteractiveGrade() },
                    onChange = { v -> viewModel.scrubActiveColorGrade { it.copy(offset = v) } },
                    onDragEnd = { viewModel.commitInteractiveGrade() },
                    onReset = { viewModel.updateActiveColorGrade { it.copy(offset = ColorWheelValue()) } },
                    modifier = Modifier.weight(1f)
                )
            }

            // Individual RGB + Master numeric fine-tuning for selected wheel
            val wheelNames = listOf("Lift", "Gamma", "Gain", "Offset")
            val activeVal = when (expandedRgbWheel) {
                0 -> grade.lift
                1 -> grade.gamma
                2 -> grade.gain
                else -> grade.offset
            }
            val scrubWheel: (ColorWheelValue) -> Unit = { updated ->
                viewModel.scrubActiveColorGrade {
                    when (expandedRgbWheel) {
                        0 -> it.copy(lift = updated)
                        1 -> it.copy(gamma = updated)
                        2 -> it.copy(gain = updated)
                        else -> it.copy(offset = updated)
                    }
                }
            }
            val commitGrade = { viewModel.commitInteractiveGrade() }
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = RkBackground,
                border = BorderStroke(1.dp, RkBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        "${wheelNames[expandedRgbWheel]} RGB & Luminance Channels",
                        style = MaterialTheme.typography.labelMedium,
                        color = RkSoftRed
                    )
                    RgbChannelSlider("Red", activeVal.r, Color(0xFFFF4D5A), onValueChangeFinished = commitGrade) { scrubWheel(activeVal.copy(r = it)) }
                    RgbChannelSlider("Green", activeVal.g, Color(0xFF4ADE80), onValueChangeFinished = commitGrade) { scrubWheel(activeVal.copy(g = it)) }
                    RgbChannelSlider("Blue", activeVal.b, Color(0xFF60A5FA), onValueChangeFinished = commitGrade) { scrubWheel(activeVal.copy(b = it)) }
                    RgbChannelSlider("Master Y", activeVal.master, Color.White, onValueChangeFinished = commitGrade) { scrubWheel(activeVal.copy(master = it)) }
                }
            }
        }
    }
}

/**
 * Log Color Wheels (Shadow, Midtone, Highlight) with RGB balance, Exposure, Saturation,
 * custom tonal range controls, and individual resets.
 */
@Composable
fun LogColorWheelsSection(
    grade: ColorGradeState,
    viewModel: EditorViewModel
) {
    val ls = grade.logState
    var selectedWheel by remember { mutableIntStateOf(0) }

    NeonGlassPanel(glowActive = false) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Log Wheels (Tonal Zone Isolation)", style = MaterialTheme.typography.titleSmall, color = RkTextPrimary)
                TextButton(
                    onClick = {
                        viewModel.updateActiveColorGrade {
                            it.copy(
                                logShadow = ColorWheelValue(),
                                logMidtone = ColorWheelValue(),
                                logHighlight = ColorWheelValue(),
                                logState = LogWheelsState()
                            )
                        }
                    },
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                    modifier = Modifier.testTag("color_reset_log_wheels")
                ) {
                    Text("Reset Log", fontSize = 11.sp, color = RkSoftRed)
                }
            }

            val commitGrade = { viewModel.commitInteractiveGrade() }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                ProColorWheelCard(
                    title = "SHADOW",
                    value = ls.shadow,
                    selected = selectedWheel == 0,
                    onSelect = { selectedWheel = 0 },
                    onDragStart = { viewModel.beginInteractiveGrade() },
                    onChange = { v -> viewModel.scrubActiveColorGrade { it.copy(logState = it.logState.copy(shadow = v)) } },
                    onDragEnd = commitGrade,
                    onReset = { viewModel.updateActiveColorGrade { it.copy(logShadow = ColorWheelValue(), logState = it.logState.copy(shadow = ColorWheelValue())) } },
                    compact = true,
                    modifier = Modifier.weight(1f)
                )
                ProColorWheelCard(
                    title = "MIDTONE",
                    value = ls.midtone,
                    selected = selectedWheel == 1,
                    onSelect = { selectedWheel = 1 },
                    onDragStart = { viewModel.beginInteractiveGrade() },
                    onChange = { v -> viewModel.scrubActiveColorGrade { it.copy(logState = it.logState.copy(midtone = v)) } },
                    onDragEnd = commitGrade,
                    onReset = { viewModel.updateActiveColorGrade { it.copy(logMidtone = ColorWheelValue(), logState = it.logState.copy(midtone = ColorWheelValue())) } },
                    compact = true,
                    modifier = Modifier.weight(1f)
                )
                ProColorWheelCard(
                    title = "HIGHLIGHT",
                    value = ls.highlight,
                    selected = selectedWheel == 2,
                    onSelect = { selectedWheel = 2 },
                    onDragStart = { viewModel.beginInteractiveGrade() },
                    onChange = { v -> viewModel.scrubActiveColorGrade { it.copy(logState = it.logState.copy(highlight = v)) } },
                    onDragEnd = commitGrade,
                    onReset = { viewModel.updateActiveColorGrade { it.copy(logHighlight = ColorWheelValue(), logState = it.logState.copy(highlight = ColorWheelValue())) } },
                    compact = true,
                    modifier = Modifier.weight(1f)
                )
            }

            // RGB Balance for selected Log Wheel
            val activeLogWheel = when (selectedWheel) {
                0 -> ls.shadow
                1 -> ls.midtone
                else -> ls.highlight
            }
            val logLabels = listOf("Shadow", "Midtone", "Highlight")
            val scrubLogWheel: (ColorWheelValue) -> Unit = { updated ->
                viewModel.scrubActiveColorGrade {
                    val nextLs = when (selectedWheel) {
                        0 -> it.logState.copy(shadow = updated)
                        1 -> it.logState.copy(midtone = updated)
                        else -> it.logState.copy(highlight = updated)
                    }
                    it.copy(logState = nextLs)
                }
            }
            Surface(shape = RoundedCornerShape(10.dp), color = RkBackground, border = BorderStroke(1.dp, RkBorder)) {
                Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text("${logLabels[selectedWheel]} RGB Balance", style = MaterialTheme.typography.labelSmall, color = RkSoftRed)
                    RgbChannelSlider("R", activeLogWheel.r, Color(0xFFFF4D5A), onValueChangeFinished = commitGrade) { scrubLogWheel(activeLogWheel.copy(r = it)) }
                    RgbChannelSlider("G", activeLogWheel.g, Color(0xFF4ADE80), onValueChangeFinished = commitGrade) { scrubLogWheel(activeLogWheel.copy(g = it)) }
                    RgbChannelSlider("B", activeLogWheel.b, Color(0xFF60A5FA), onValueChangeFinished = commitGrade) { scrubLogWheel(activeLogWheel.copy(b = it)) }
                }
            }

            RkLabeledSlider("Log Exposure", ls.exposure, -2f..2f, "${"%.2f".format(ls.exposure)} EV", onValueChangeFinished = commitGrade) { v ->
                viewModel.scrubActiveColorGrade { it.copy(logState = it.logState.copy(exposure = v)) }
            }
            RkLabeledSlider("Log Saturation", ls.saturation, 0f..2f, "${(ls.saturation * 100).toInt()}%", onValueChangeFinished = commitGrade) { v ->
                viewModel.scrubActiveColorGrade { it.copy(logState = it.logState.copy(saturation = v)) }
            }
            RkLabeledSlider("Low Range Pivot", ls.shadowRange, 0.12f..0.46f, "${(ls.shadowRange * 100).toInt()}%", onValueChangeFinished = commitGrade) { v ->
                viewModel.scrubActiveColorGrade { it.copy(logState = it.logState.copy(shadowRange = v)) }
            }
            RkLabeledSlider("High Range Pivot", ls.highlightRange, 0.54f..0.90f, "${(ls.highlightRange * 100).toInt()}%", onValueChangeFinished = commitGrade) { v ->
                viewModel.scrubActiveColorGrade { it.copy(logState = it.logState.copy(highlightRange = v)) }
            }
        }
    }
}

/**
 * 6-Zone Professional HDR Color Wheels:
 * Black, Dark, Shadow, Light, Highlight, Specular — each with color wheel, exposure/luminance,
 * color temperature, saturation, custom tonal zone min/max range, and individual reset.
 */
@Composable
fun HdrZonesSection(
    grade: ColorGradeState,
    viewModel: EditorViewModel
) {
    val zones = listOf("Black", "Dark", "Shadow", "Light", "Highlight", "Specular")
    var activeZoneIdx by remember { mutableIntStateOf(2) }
    val hs = grade.hdrState
    val currentZone = when (activeZoneIdx) {
        0 -> hs.black
        1 -> hs.dark
        2 -> hs.shadow
        3 -> hs.light
        4 -> hs.highlight
        else -> hs.specular
    }

    fun scrubZone(transform: (HdrZoneValue) -> HdrZoneValue) {
        viewModel.scrubActiveColorGrade { g ->
            val cur = g.hdrState
            val next = when (activeZoneIdx) {
                0 -> cur.copy(black = transform(cur.black))
                1 -> cur.copy(dark = transform(cur.dark))
                2 -> cur.copy(shadow = transform(cur.shadow))
                3 -> cur.copy(light = transform(cur.light))
                4 -> cur.copy(highlight = transform(cur.highlight))
                else -> cur.copy(specular = transform(cur.specular))
            }
            g.copy(hdrState = next)
        }
    }

    fun updateZone(transform: (HdrZoneValue) -> HdrZoneValue) {
        viewModel.updateActiveColorGrade { g ->
            val cur = g.hdrState
            val next = when (activeZoneIdx) {
                0 -> cur.copy(black = transform(cur.black))
                1 -> cur.copy(dark = transform(cur.dark))
                2 -> cur.copy(shadow = transform(cur.shadow))
                3 -> cur.copy(light = transform(cur.light))
                4 -> cur.copy(highlight = transform(cur.highlight))
                else -> cur.copy(specular = transform(cur.specular))
            }
            g.copy(hdrState = next)
        }
    }

    fun defaultForZone(idx: Int): HdrZoneValue = when (idx) {
        0 -> HdrZonesState().black
        1 -> HdrZonesState().dark
        2 -> HdrZonesState().shadow
        3 -> HdrZonesState().light
        4 -> HdrZonesState().highlight
        else -> HdrZonesState().specular
    }

    val commitGrade = { viewModel.commitInteractiveGrade() }

    NeonGlassPanel(glowActive = false) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("HDR 6-Zone Grading", style = MaterialTheme.typography.titleSmall, color = RkTextPrimary)
                TextButton(
                    onClick = {
                        viewModel.updateActiveColorGrade {
                            it.copy(hdrDark = 0f, hdrLight = 0f, hdrSpecular = 0f, hdrState = HdrZonesState())
                        }
                    },
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                    modifier = Modifier.testTag("color_reset_hdr_all")
                ) {
                    Text("Reset HDR", fontSize = 11.sp, color = RkSoftRed)
                }
            }

            // 6 Zone selector pills
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                zones.forEachIndexed { idx, name ->
                    FilterChip(
                        selected = activeZoneIdx == idx,
                        onClick = { activeZoneIdx = idx },
                        label = { Text(name, fontSize = 11.sp) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = RkDeepRedGlow,
                            selectedLabelColor = RkTextPrimary,
                            containerColor = RkBackground,
                            labelColor = RkTextSecondary
                        ),
                        modifier = Modifier.testTag("hdr_zone_chip_${name.lowercase()}")
                    )
                }
            }

            // Active HDR Zone Wheel + Quick Exposure/Temp/Sat
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ProColorWheelCard(
                    title = zones[activeZoneIdx].uppercase(),
                    value = ColorWheelValue(currentZone.r, currentZone.g, currentZone.b, currentZone.exposure * 0.5f),
                    selected = true,
                    onSelect = {},
                    onDragStart = { viewModel.beginInteractiveGrade() },
                    onChange = { w ->
                        scrubZone { it.copy(r = w.r, g = w.g, b = w.b, exposure = (w.master * 2f).coerceIn(-2f, 2f)) }
                    },
                    onDragEnd = commitGrade,
                    onReset = { updateZone { defaultForZone(activeZoneIdx) } },
                    modifier = Modifier.weight(0.46f)
                )
                Column(modifier = Modifier.weight(0.54f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    RkLabeledSlider("Exposure", currentZone.exposure, -2f..2f, "${"%.2f".format(currentZone.exposure)} EV", onValueChangeFinished = commitGrade) { v ->
                        scrubZone { it.copy(exposure = v) }
                    }
                    RkLabeledSlider("Zone Temp", currentZone.temperature, -1f..1f, "${(currentZone.temperature * 100).toInt()}", onValueChangeFinished = commitGrade) { v ->
                        scrubZone { it.copy(temperature = v) }
                    }
                    RkLabeledSlider("Zone Sat", currentZone.saturation, 0f..2f, "${(currentZone.saturation * 100).toInt()}%", onValueChangeFinished = commitGrade) { v ->
                        scrubZone { it.copy(saturation = v) }
                    }
                }
            }

            // Custom Zone Tonal Range boundaries
            Surface(shape = RoundedCornerShape(10.dp), color = RkBackground, border = BorderStroke(1.dp, RkBorder)) {
                Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        "${zones[activeZoneIdx]} Tonal Zone Range (${(currentZone.rangeMin * 100).toInt()}% – ${(currentZone.rangeMax * 100).toInt()}%)",
                        style = MaterialTheme.typography.labelSmall,
                        color = RkProGold
                    )
                    RkLabeledSlider("Range Min", currentZone.rangeMin, 0f..0.90f, "${(currentZone.rangeMin * 100).toInt()}%", onValueChangeFinished = commitGrade) { v ->
                        scrubZone { it.copy(rangeMin = v.coerceAtMost(it.rangeMax - 0.05f)) }
                    }
                    RkLabeledSlider("Range Max", currentZone.rangeMax, 0.10f..1f, "${(currentZone.rangeMax * 100).toInt()}%", onValueChangeFinished = commitGrade) { v ->
                        scrubZone { it.copy(rangeMax = v.coerceAtLeast(it.rangeMin + 0.05f)) }
                    }
                }
            }
        }
    }
}

/**
 * Primary Bars: Lift RGB, Gamma RGB, Gain RGB, Offset RGB, Contrast, Pivot, Saturation,
 * Temperature, Tint, Highlights, Shadows, Whites, Blacks.
 */
@Composable
fun PrimaryBarsSection(
    grade: ColorGradeState,
    viewModel: EditorViewModel
) {
    val commitGrade = { viewModel.commitInteractiveGrade() }
    NeonGlassPanel(glowActive = false) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Primary Bars & Global Balance", style = MaterialTheme.typography.titleSmall, color = RkTextPrimary)

            RkLabeledSlider("Exposure", grade.exposure, -2f..2f, "${"%.2f".format(grade.exposure)} EV", onValueChangeFinished = commitGrade) { v ->
                viewModel.scrubActiveColorGrade { it.copy(exposure = v) }
            }
            RkLabeledSlider("Contrast", grade.contrast, 0.4f..2.0f, "${"%.2f".format(grade.contrast)}", onValueChangeFinished = commitGrade) { v ->
                viewModel.scrubActiveColorGrade { it.copy(contrast = v) }
            }
            RkLabeledSlider("Pivot", grade.pivot, 0.1f..0.9f, "${(grade.pivot * 100).toInt()}%", onValueChangeFinished = commitGrade) { v ->
                viewModel.scrubActiveColorGrade { it.copy(pivot = v) }
            }
            RkLabeledSlider("Saturation", grade.saturation, 0f..2f, "${(grade.saturation * 100).toInt()}%", onValueChangeFinished = commitGrade) { v ->
                viewModel.scrubActiveColorGrade { it.copy(saturation = v) }
            }
            RkLabeledSlider("Temperature", grade.temperature, -1f..1f, "${(grade.temperature * 100).toInt()}", onValueChangeFinished = commitGrade) { v ->
                viewModel.scrubActiveColorGrade { it.copy(temperature = v) }
            }
            RkLabeledSlider("Tint", grade.tint, -1f..1f, "${(grade.tint * 100).toInt()}", onValueChangeFinished = commitGrade) { v ->
                viewModel.scrubActiveColorGrade { it.copy(tint = v) }
            }

            // Lift / Gamma / Gain / Offset compact RGB bar groups
            PrimaryRgbBarGroup("Lift RGB", grade.lift, onCommit = commitGrade) { next -> viewModel.scrubActiveColorGrade { it.copy(lift = next) } }
            PrimaryRgbBarGroup("Gamma RGB", grade.gamma, onCommit = commitGrade) { next -> viewModel.scrubActiveColorGrade { it.copy(gamma = next) } }
            PrimaryRgbBarGroup("Gain RGB", grade.gain, onCommit = commitGrade) { next -> viewModel.scrubActiveColorGrade { it.copy(gain = next) } }
            PrimaryRgbBarGroup("Offset RGB", grade.offset, onCommit = commitGrade) { next -> viewModel.scrubActiveColorGrade { it.copy(offset = next) } }

            // Highlights / Shadows / Whites / Blacks
            RkLabeledSlider("Highlights", grade.highlights, -1f..1f, "${(grade.highlights * 100).toInt()}", onValueChangeFinished = commitGrade) { v ->
                viewModel.scrubActiveColorGrade { it.copy(highlights = v) }
            }
            RkLabeledSlider("Shadows", grade.shadows, -1f..1f, "${(grade.shadows * 100).toInt()}", onValueChangeFinished = commitGrade) { v ->
                viewModel.scrubActiveColorGrade { it.copy(shadows = v) }
            }
            RkLabeledSlider("Whites", grade.whites, -1f..1f, "${(grade.whites * 100).toInt()}", onValueChangeFinished = commitGrade) { v ->
                viewModel.scrubActiveColorGrade { it.copy(whites = v) }
            }
            RkLabeledSlider("Blacks", grade.blacks, -1f..1f, "${(grade.blacks * 100).toInt()}", onValueChangeFinished = commitGrade) { v ->
                viewModel.scrubActiveColorGrade { it.copy(blacks = v) }
            }
        }
    }
}

@Composable
private fun PrimaryRgbBarGroup(
    label: String,
    value: ColorWheelValue,
    onCommit: () -> Unit = {},
    onChange: (ColorWheelValue) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(9.dp),
        color = RkBackground,
        border = BorderStroke(1.dp, RkBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(label, style = MaterialTheme.typography.labelSmall, color = RkTextPrimary, fontWeight = FontWeight.SemiBold)
                Text(
                    "R:${"%.2f".format(value.r)} G:${"%.2f".format(value.g)} B:${"%.2f".format(value.b)}",
                    fontSize = 9.sp,
                    fontFamily = JetBrainsMonoFontFamily,
                    color = RkTextSecondary
                )
            }
            RgbChannelSlider("R", value.r, Color(0xFFFF4D5A), onValueChangeFinished = onCommit) { onChange(value.copy(r = it)) }
            RgbChannelSlider("G", value.g, Color(0xFF4ADE80), onValueChangeFinished = onCommit) { onChange(value.copy(g = it)) }
            RgbChannelSlider("B", value.b, Color(0xFF60A5FA), onValueChangeFinished = onCommit) { onChange(value.copy(b = it)) }
        }
    }
}

@Composable
private fun RgbChannelSlider(
    label: String,
    value: Float,
    tint: Color,
    onValueChangeFinished: (() -> Unit)? = null,
    onValueChange: (Float) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(
            text = label,
            fontSize = 10.sp,
            color = tint,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.width(52.dp)
        )
        Slider(
            value = value.coerceIn(-1f, 1f),
            onValueChange = onValueChange,
            onValueChangeFinished = onValueChangeFinished,
            valueRange = -1f..1f,
            colors = SliderDefaults.colors(
                thumbColor = tint,
                activeTrackColor = tint,
                inactiveTrackColor = RkPanelElevated
            ),
            modifier = Modifier
                .weight(1f)
                .height(26.dp)
        )
        Text(
            text = "%+.2f".format(value),
            fontSize = 10.sp,
            fontFamily = JetBrainsMonoFontFamily,
            color = RkTextSecondary,
            modifier = Modifier.width(40.dp)
        )
    }
}

/**
 * Interactive professional Color Wheel with uninterrupted 60fps 2D drag, dedicated master luminance slider,
 * numeric RGB readout, and individual reset button.
 *
 * Uses [rememberUpdatedState] with a stable [pointerInput] key (`title`) so dragging NEVER restarts
 * the gesture coroutine when [value] updates on every frame.
 */
@Composable
fun ProColorWheelCard(
    title: String,
    value: ColorWheelValue,
    selected: Boolean,
    onSelect: () -> Unit,
    onChange: (ColorWheelValue) -> Unit,
    onReset: () -> Unit,
    onDragStart: () -> Unit = {},
    onDragEnd: () -> Unit = {},
    compact: Boolean = false,
    modifier: Modifier = Modifier
) {
    val wheelSize = if (compact) 86.dp else 108.dp
    // Project RGB tint to 2D wheel vector (x, y)
    val initX = ((value.r - (value.g + value.b) * 0.5f) * 0.9f).coerceIn(-0.92f, 0.92f)
    val initY = (((value.b - value.g) * 0.866f) * 0.9f).coerceIn(-0.92f, 0.92f)

    // Keep latest callbacks & master value without restarting pointerInput during drag!
    val latestValue by rememberUpdatedState(value)
    val latestOnSelect by rememberUpdatedState(onSelect)
    val latestOnChange by rememberUpdatedState(onChange)
    val latestOnDragStart by rememberUpdatedState(onDragStart)
    val latestOnDragEnd by rememberUpdatedState(onDragEnd)

    Surface(
        onClick = onSelect,
        shape = RoundedCornerShape(12.dp),
        color = RkBackground,
        border = BorderStroke(1.dp, if (selected) RkNeonRed else RkBorder),
        modifier = modifier.testTag("color_wheel_${title.lowercase()}")
    ) {
        Column(
            modifier = Modifier.padding(7.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    title,
                    fontSize = if (compact) 9.5.sp else 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (selected) RkSoftRed else RkTextPrimary
                )
                IconButton(
                    onClick = onReset,
                    modifier = Modifier
                        .size(22.dp)
                        .testTag("reset_wheel_${title.lowercase()}")
                ) {
                    Icon(Icons.Filled.RestartAlt, contentDescription = "Reset $title wheel", tint = RkTextSecondary, modifier = Modifier.size(13.dp))
                }
            }

            // Interactive 2D Color Wheel (stable key = title -> uninterrupted continuous drag!)
            Box(
                modifier = Modifier
                    .size(wheelSize)
                    .pointerInput(title) {
                        detectDragGestures(
                            onDragStart = { offset ->
                                latestOnSelect()
                                latestOnDragStart()
                                val cx = size.width / 2f
                                val cy = size.height / 2f
                                val rad = (minOf(size.width, size.height) / 2f).coerceAtLeast(1f)
                                val nx = ((offset.x - cx) / rad).coerceIn(-1f, 1f)
                                val ny = ((offset.y - cy) / rad).coerceIn(-1f, 1f)
                                val clamped = clampUnitDisk(nx, ny)
                                latestOnChange(wheelVectorToRgb(clamped.first, clamped.second, latestValue.master))
                            },
                            onDrag = { change, _ ->
                                change.consume()
                                val cx = size.width / 2f
                                val cy = size.height / 2f
                                val rad = (minOf(size.width, size.height) / 2f).coerceAtLeast(1f)
                                val nx = ((change.position.x - cx) / rad).coerceIn(-1f, 1f)
                                val ny = ((change.position.y - cy) / rad).coerceIn(-1f, 1f)
                                val clamped = clampUnitDisk(nx, ny)
                                latestOnChange(wheelVectorToRgb(clamped.first, clamped.second, latestValue.master))
                            },
                            onDragEnd = { latestOnDragEnd() },
                            onDragCancel = { latestOnDragEnd() }
                        )
                    }
            ) {
                Canvas(modifier = Modifier.matchParentSize()) {
                    val c = Offset(size.width / 2f, size.height / 2f)
                    val radius = size.minDimension / 2f - 4f

                    // Sweep hue wheel ring + soft radial chroma interior
                    drawCircle(
                        brush = Brush.sweepGradient(
                            colors = listOf(
                                Color(0xFFFF1744),
                                Color(0xFFFFEA00),
                                Color(0xFF00E676),
                                Color(0xFF00E5FF),
                                Color(0xFF2979FF),
                                Color(0xFFD500F9),
                                Color(0xFFFF1744)
                            ),
                            center = c
                        ),
                        radius = radius,
                        center = c,
                        alpha = 0.42f
                    )
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(Color(0xFF141418), Color.Transparent),
                            center = c,
                            radius = radius
                        ),
                        radius = radius,
                        center = c
                    )
                    // Crosshairs
                    drawLine(Color.White.copy(0.18f), Offset(c.x - radius, c.y), Offset(c.x + radius, c.y), 1f)
                    drawLine(Color.White.copy(0.18f), Offset(c.x, c.y - radius), Offset(c.x, c.y + radius), 1f)
                    drawCircle(
                        color = if (selected) RkNeonRed.copy(0.85f) else RkBorder,
                        radius = radius,
                        center = c,
                        style = Stroke(width = 1.6f)
                    )

                    // Handle puck
                    val px = c.x + initX * (radius - 6f)
                    val py = c.y + initY * (radius - 6f)
                    drawLine(RkNeonRed.copy(0.65f), c, Offset(px, py), 1.5f)
                    drawCircle(Color.White, radius = 6.5f, center = Offset(px, py))
                    drawCircle(RkNeonRed, radius = 4f, center = Offset(px, py))
                }
            }

            // Master Luminance Ring Slider below wheel
            Slider(
                value = value.master.coerceIn(-1f, 1f),
                onValueChange = { m -> onChange(value.copy(master = m)) },
                onValueChangeFinished = onDragEnd,
                valueRange = -1f..1f,
                colors = SliderDefaults.colors(
                    thumbColor = Color.White,
                    activeTrackColor = RkNeonRed,
                    inactiveTrackColor = RkPanelElevated
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(22.dp)
            )
            Text(
                text = "Y %+.2f".format(value.master),
                fontSize = 9.sp,
                fontFamily = JetBrainsMonoFontFamily,
                color = RkTextSecondary
            )
        }
    }
}

private fun clampUnitDisk(x: Float, y: Float): Pair<Float, Float> {
    val d = hypot(x, y)
    return if (d > 1f) (x / d) to (y / d) else x to y
}

private fun wheelVectorToRgb(x: Float, y: Float, master: Float): ColorWheelValue {
    val mag = hypot(x, y).coerceIn(0f, 1f)
    val angle = atan2(y.toDouble(), x.toDouble())
    // 0 rad = Red, 2pi/3 = Blue, -2pi/3 = Green
    val r = (cos(angle) * mag).toFloat().coerceIn(-1f, 1f)
    val g = (cos(angle + 2.0 * PI / 3.0) * mag).toFloat().coerceIn(-1f, 1f)
    val b = (cos(angle - 2.0 * PI / 3.0) * mag).toFloat().coerceIn(-1f, 1f)
    return ColorWheelValue(r = r, g = g, b = b, master = master)
}
