package com.example.ui.editor

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Colorize
import androidx.compose.material.icons.filled.Diamond
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.media.SampledPixelColor
import com.example.model.ColorGradeState
import com.example.model.HslQualifierState
import com.example.model.PowerWindowState
import com.example.model.PowerWindowType
import com.example.model.QualifierSelectionMode
import com.example.ui.components.NeonGlassPanel
import com.example.ui.components.RkLabeledSlider
import com.example.ui.theme.RkBackground
import com.example.ui.theme.RkBorder
import com.example.ui.theme.RkDeepRedGlow
import com.example.ui.theme.RkNeonRed
import com.example.ui.theme.RkPrimaryRed
import com.example.ui.theme.RkProGold
import com.example.ui.theme.RkSoftRed
import com.example.ui.theme.RkTextPrimary
import com.example.ui.theme.RkTextSecondary
import com.example.viewmodel.EditorViewModel

/**
 * Secondary HSL Qualifier panel:
 * - Hue, Saturation, and Luminance selection ranges + softness
 * - Real Eyedropper color picker sampling pixels directly from the live video preview
 * - Pick / + Add / - Subtract selection modes
 * - Matte Preview toggle (B&W alpha matte)
 * - Matte Refinement (Denoise, Blur, Clean Black, Clean White, Edge Softness)
 * - Secondary color grade adjustments restricted to qualified pixels
 */
@Composable
fun HslQualifierSection(
    grade: ColorGradeState,
    eyedropperActive: Boolean,
    lastPickedColor: SampledPixelColor?,
    viewModel: EditorViewModel
) {
    val q = grade.qualifier
    val selMode = runCatching { QualifierSelectionMode.valueOf(q.selectionMode) }.getOrDefault(QualifierSelectionMode.REPLACE)

    fun scrubQ(transform: (HslQualifierState) -> HslQualifierState) {
        viewModel.scrubActiveColorGrade { g ->
            val next = transform(g.qualifier)
            g.copy(
                qualifier = next,
                qualifierEnabled = next.enabled,
                qualifierHueCenter = next.hueCenter,
                qualifierHueWidth = next.hueWidth,
                qualifierSatMin = next.satMin,
                qualifierLumMin = next.lumMin,
                qualifierSatAdjust = next.satAdjust
            )
        }
    }

    fun updateQ(transform: (HslQualifierState) -> HslQualifierState) {
        viewModel.updateActiveColorGrade { g ->
            val next = transform(g.qualifier)
            g.copy(
                qualifier = next,
                qualifierEnabled = next.enabled,
                qualifierHueCenter = next.hueCenter,
                qualifierHueWidth = next.hueWidth,
                qualifierSatMin = next.satMin,
                qualifierLumMin = next.lumMin,
                qualifierSatAdjust = next.satAdjust
            )
        }
    }
    val commitGrade = { viewModel.commitInteractiveGrade() }

    NeonGlassPanel(glowActive = q.enabled) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Secondary HSL Qualifier", style = MaterialTheme.typography.titleSmall, color = RkTextPrimary)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    TextButton(
                        onClick = { updateQ { HslQualifierState() } },
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                        modifier = Modifier.testTag("qualifier_reset_button")
                    ) {
                        Text("Reset", fontSize = 11.sp, color = RkSoftRed)
                    }
                    Switch(
                        checked = q.enabled,
                        onCheckedChange = { on -> updateQ { it.copy(enabled = on) } },
                        colors = SwitchDefaults.colors(checkedTrackColor = RkPrimaryRed, checkedThumbColor = Color.White),
                        modifier = Modifier.testTag("qualifier_enable_switch")
                    )
                }
            }

            // Eyedropper + Matte Preview + Pick/+Add/-Sub bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(
                    onClick = { viewModel.toggleEyedropperMode() },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (eyedropperActive) RkNeonRed else RkDeepRedGlow
                    ),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("qualifier_eyedropper_button")
                ) {
                    Icon(Icons.Filled.Colorize, contentDescription = "Eyedropper picker", modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(if (eyedropperActive) "Tap Preview..." else "Eyedropper", fontSize = 11.sp)
                }

                OutlinedButton(
                    onClick = { updateQ { it.copy(enabled = true, showMattePreview = !it.showMattePreview) } },
                    border = BorderStroke(1.dp, if (q.showMattePreview) RkProGold else RkBorder),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("qualifier_matte_preview_button")
                ) {
                    Icon(
                        Icons.Filled.Visibility,
                        contentDescription = "Toggle matte preview",
                        tint = if (q.showMattePreview) RkProGold else RkTextPrimary,
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        if (q.showMattePreview) "Matte: ON" else "Matte View",
                        fontSize = 11.sp,
                        color = if (q.showMattePreview) RkProGold else RkTextPrimary
                    )
                }
            }

            // Pick / +Add / -Sub selection mode chips + sampled swatch
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    QualifierSelectionMode.entries.forEach { mode ->
                        FilterChip(
                            selected = selMode == mode,
                            onClick = { updateQ { it.copy(selectionMode = mode.name) } },
                            label = { Text(mode.label, fontSize = 10.sp) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = RkDeepRedGlow,
                                selectedLabelColor = RkTextPrimary,
                                containerColor = RkBackground,
                                labelColor = RkTextSecondary
                            ),
                            modifier = Modifier.testTag("qualifier_mode_${mode.name.lowercase()}")
                        )
                    }
                }

                if (lastPickedColor != null) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        Box(
                            modifier = Modifier
                                .size(18.dp)
                                .clip(CircleShape)
                                .background(Color(lastPickedColor.r, lastPickedColor.g, lastPickedColor.b))
                        )
                        Text(
                            "H:${lastPickedColor.hueDeg.toInt()}°",
                            fontSize = 10.sp,
                            color = RkTextSecondary
                        )
                    }
                }
            }

            if (q.extraRanges.isNotEmpty()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "${q.extraRanges.size} extra add/subtract strokes active",
                        style = MaterialTheme.typography.labelSmall,
                        color = RkProGold
                    )
                    TextButton(
                        onClick = { updateQ { it.copy(extraRanges = emptyList()) } },
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)
                    ) {
                        Text("Clear Strokes", fontSize = 10.sp, color = RkSoftRed)
                    }
                }
            }

            // H / S / L Range Selection
            Text("HSL Selection Range", style = MaterialTheme.typography.labelMedium, color = RkSoftRed)
            RkLabeledSlider("Hue Center", q.hueCenter, 0f..360f, "${q.hueCenter.toInt()}°", onValueChangeFinished = commitGrade) { v ->
                scrubQ { it.copy(enabled = true, hueCenter = v) }
            }
            RkLabeledSlider("Hue Width", q.hueWidth, 6f..180f, "±${(q.hueWidth / 2f).toInt()}°", onValueChangeFinished = commitGrade) { v ->
                scrubQ { it.copy(enabled = true, hueWidth = v) }
            }
            RkLabeledSlider("Saturation Min", q.satMin, 0f..0.95f, "${(q.satMin * 100).toInt()}%", onValueChangeFinished = commitGrade) { v ->
                scrubQ { it.copy(enabled = true, satMin = v.coerceAtMost(it.satMax - 0.03f)) }
            }
            RkLabeledSlider("Saturation Max", q.satMax, 0.05f..1f, "${(q.satMax * 100).toInt()}%", onValueChangeFinished = commitGrade) { v ->
                scrubQ { it.copy(enabled = true, satMax = v.coerceAtLeast(it.satMin + 0.03f)) }
            }
            RkLabeledSlider("Luminance Min", q.lumMin, 0f..0.95f, "${(q.lumMin * 100).toInt()}%", onValueChangeFinished = commitGrade) { v ->
                scrubQ { it.copy(enabled = true, lumMin = v.coerceAtMost(it.lumMax - 0.03f)) }
            }
            RkLabeledSlider("Luminance Max", q.lumMax, 0.05f..1f, "${(q.lumMax * 100).toInt()}%", onValueChangeFinished = commitGrade) { v ->
                scrubQ { it.copy(enabled = true, lumMax = v.coerceAtLeast(it.lumMin + 0.03f)) }
            }

            // Matte Refinement
            Surface(shape = RoundedCornerShape(10.dp), color = RkBackground, border = BorderStroke(1.dp, RkBorder)) {
                Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Matte Refinement", style = MaterialTheme.typography.labelMedium, color = RkProGold)
                    RkLabeledSlider("Denoise", q.denoise, 0f..1f, "${(q.denoise * 100).toInt()}%", onValueChangeFinished = commitGrade) { v ->
                        scrubQ { it.copy(denoise = v) }
                    }
                    RkLabeledSlider("Blur Radius", q.blur, 0f..1f, "${(q.blur * 100).toInt()}%", onValueChangeFinished = commitGrade) { v ->
                        scrubQ { it.copy(blur = v) }
                    }
                    RkLabeledSlider("Clean Black", q.cleanBlack, 0f..0.8f, "${(q.cleanBlack * 100).toInt()}%", onValueChangeFinished = commitGrade) { v ->
                        scrubQ { it.copy(cleanBlack = v) }
                    }
                    RkLabeledSlider("Clean White", q.cleanWhite, 0f..0.8f, "${(q.cleanWhite * 100).toInt()}%", onValueChangeFinished = commitGrade) { v ->
                        scrubQ { it.copy(cleanWhite = v) }
                    }
                    RkLabeledSlider("Edge Softness", q.edgeSoftness, 0f..1f, "${(q.edgeSoftness * 100).toInt()}%", onValueChangeFinished = commitGrade) { v ->
                        scrubQ { it.copy(edgeSoftness = v) }
                    }
                }
            }

            // Secondary Color Correction inside Qualified Matte
            Text("Qualified Secondary Grade", style = MaterialTheme.typography.labelMedium, color = RkSoftRed)
            RkLabeledSlider("Hue Shift", q.hueShift, -180f..180f, "${q.hueShift.toInt()}°", onValueChangeFinished = commitGrade) { v ->
                scrubQ { it.copy(enabled = true, hueShift = v) }
            }
            RkLabeledSlider("Saturation", q.satAdjust, -1f..1.5f, "%+.0f%%".format(q.satAdjust * 100), onValueChangeFinished = commitGrade) { v ->
                scrubQ { it.copy(enabled = true, satAdjust = v) }
            }
            RkLabeledSlider("Luminance", q.lumAdjust, -1f..1f, "%+.0f%%".format(q.lumAdjust * 100), onValueChangeFinished = commitGrade) { v ->
                scrubQ { it.copy(enabled = true, lumAdjust = v) }
            }
            RkLabeledSlider("Temp Shift", q.tempAdjust, -1f..1f, "${(q.tempAdjust * 100).toInt()}", onValueChangeFinished = commitGrade) { v ->
                scrubQ { it.copy(enabled = true, tempAdjust = v) }
            }
            RkLabeledSlider("Tint Shift", q.tintAdjust, -1f..1f, "${(q.tintAdjust * 100).toInt()}", onValueChangeFinished = commitGrade) { v ->
                scrubQ { it.copy(enabled = true, tintAdjust = v) }
            }
        }
    }
}

/**
 * Power Windows Panel:
 * Circle, Rectangle, Linear Gradient, Polygon, Custom Mask —
 * Position X/Y, Size W/H, Rotation, Feather, Invert, Window Exposure/Contrast/Sat/Temp,
 * and Motion-Tracking Keyframes.
 */
@Composable
fun PowerWindowsSection(
    grade: ColorGradeState,
    viewModel: EditorViewModel
) {
    val pw = grade.powerWindow
    val activeType = runCatching { PowerWindowType.valueOf(pw.type) }.getOrDefault(PowerWindowType.NONE)

    fun scrubPw(transform: (PowerWindowState) -> PowerWindowState) {
        viewModel.scrubActiveColorGrade { g ->
            val next = transform(g.powerWindow)
            g.copy(
                powerWindow = next,
                powerWindowType = next.type,
                powerWindowCenterX = next.centerX,
                powerWindowCenterY = next.centerY,
                powerWindowRadius = (next.width * 0.5f).coerceIn(0.08f, 0.9f),
                powerWindowFeather = next.feather,
                powerWindowInvert = next.invert,
                powerWindowExposure = next.exposure,
                powerWindowTracking = next.trackingEnabled
            )
        }
    }

    fun updatePw(transform: (PowerWindowState) -> PowerWindowState) {
        viewModel.updateActiveColorGrade { g ->
            val next = transform(g.powerWindow)
            g.copy(
                powerWindow = next,
                powerWindowType = next.type,
                powerWindowCenterX = next.centerX,
                powerWindowCenterY = next.centerY,
                powerWindowRadius = (next.width * 0.5f).coerceIn(0.08f, 0.9f),
                powerWindowFeather = next.feather,
                powerWindowInvert = next.invert,
                powerWindowExposure = next.exposure,
                powerWindowTracking = next.trackingEnabled
            )
        }
    }
    val commitGrade = { viewModel.commitInteractiveGrade() }

    NeonGlassPanel(glowActive = activeType != PowerWindowType.NONE) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Power Windows & Masking", style = MaterialTheme.typography.titleSmall, color = RkTextPrimary)
                TextButton(
                    onClick = { updatePw { PowerWindowState() } },
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                    modifier = Modifier.testTag("power_window_reset")
                ) {
                    Text("Reset", fontSize = 11.sp, color = RkSoftRed)
                }
            }

            // All 6 Power Window Shapes
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                PowerWindowType.entries.forEach { t ->
                    FilterChip(
                        selected = activeType == t,
                        onClick = { updatePw { it.copy(type = t.name) } },
                        label = { Text(t.label, fontSize = 11.sp) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = RkDeepRedGlow,
                            selectedLabelColor = RkTextPrimary,
                            containerColor = RkBackground,
                            labelColor = RkTextSecondary
                        ),
                        modifier = Modifier.testTag("pw_shape_${t.name.lowercase()}")
                    )
                }
            }

            if (activeType != PowerWindowType.NONE) {
                RkLabeledSlider("Position X", pw.centerX, 0.05f..0.95f, "${(pw.centerX * 100).toInt()}%", onValueChangeFinished = commitGrade) { v ->
                    scrubPw { it.copy(centerX = v) }
                }
                RkLabeledSlider("Position Y", pw.centerY, 0.05f..0.95f, "${(pw.centerY * 100).toInt()}%", onValueChangeFinished = commitGrade) { v ->
                    scrubPw { it.copy(centerY = v) }
                }
                RkLabeledSlider("Width", pw.width, 0.10f..1.40f, "${(pw.width * 100).toInt()}%", onValueChangeFinished = commitGrade) { v ->
                    scrubPw { it.copy(width = v) }
                }
                RkLabeledSlider("Height", pw.height, 0.10f..1.40f, "${(pw.height * 100).toInt()}%", onValueChangeFinished = commitGrade) { v ->
                    scrubPw { it.copy(height = v) }
                }
                RkLabeledSlider("Rotation", pw.rotationDeg, -180f..180f, "${pw.rotationDeg.toInt()}°", onValueChangeFinished = commitGrade) { v ->
                    scrubPw { it.copy(rotationDeg = v) }
                }
                RkLabeledSlider("Feather Softness", pw.feather, 0.02f..0.85f, "${(pw.feather * 100).toInt()}%", onValueChangeFinished = commitGrade) { v ->
                    scrubPw { it.copy(feather = v) }
                }

                // Invert + Motion Track Keyframe controls
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Invert Mask", style = MaterialTheme.typography.labelMedium, color = RkTextPrimary)
                        Switch(
                            checked = pw.invert,
                            onCheckedChange = { inv -> updatePw { it.copy(invert = inv) } },
                            colors = SwitchDefaults.colors(checkedTrackColor = RkPrimaryRed, checkedThumbColor = Color.White),
                            modifier = Modifier.testTag("pw_invert_switch")
                        )
                    }
                    OutlinedButton(
                        onClick = { viewModel.addPowerWindowKeyframe() },
                        border = BorderStroke(1.dp, RkProGold.copy(0.75f)),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                        modifier = Modifier.testTag("pw_add_keyframe_button")
                    ) {
                        Icon(Icons.Filled.Diamond, contentDescription = "Add window tracking keyframe", tint = RkProGold, modifier = Modifier.size(13.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Track KF (${pw.keyframes.size})", fontSize = 10.sp, color = RkProGold)
                    }
                }

                // Window Grade Adjustments
                Text("Window Grade", style = MaterialTheme.typography.labelMedium, color = RkSoftRed)
                RkLabeledSlider("Exposure", pw.exposure, -2f..2f, "${"%.2f".format(pw.exposure)} EV", onValueChangeFinished = commitGrade) { v ->
                    scrubPw { it.copy(exposure = v) }
                }
                RkLabeledSlider("Contrast", pw.contrast, 0.4f..2f, "${"%.2f".format(pw.contrast)}", onValueChangeFinished = commitGrade) { v ->
                    scrubPw { it.copy(contrast = v) }
                }
                RkLabeledSlider("Saturation", pw.saturation, 0f..2f, "${(pw.saturation * 100).toInt()}%", onValueChangeFinished = commitGrade) { v ->
                    scrubPw { it.copy(saturation = v) }
                }
                RkLabeledSlider("Temperature", pw.temperature, -1f..1f, "${(pw.temperature * 100).toInt()}", onValueChangeFinished = commitGrade) { v ->
                    scrubPw { it.copy(temperature = v) }
                }
            } else {
                Text(
                    "Select Circle, Rectangle, Linear Grad, Polygon, or Custom Mask to isolate grading spatially with feathering, invert, and keyframe motion tracking.",
                    style = MaterialTheme.typography.labelSmall,
                    color = RkTextSecondary
                )
            }
        }
    }
}
