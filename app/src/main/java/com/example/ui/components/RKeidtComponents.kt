package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.WorkspacePremium
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.ColorWheelValue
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
import com.example.ui.theme.RkTextPrimary
import com.example.ui.theme.RkTextSecondary
import com.example.ui.theme.RkTrackAudioWave
import com.example.ui.theme.SpaceGroteskFontFamily
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Custom RKeidt geometric red glowing R emblem matching brand identity.
 */
@Composable
fun RKeidtLogoMark(
    modifier: Modifier = Modifier,
    size: Dp = 32.dp
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height

        // Subtle outer neon crimson bloom
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(RkNeonRed.copy(alpha = 0.32f), Color.Transparent),
                center = Offset(w * 0.5f, h * 0.5f),
                radius = w * 0.72f
            ),
            radius = w * 0.72f,
            center = Offset(w * 0.5f, h * 0.5f)
        )

        val rPath = Path().apply {
            moveTo(w * 0.16f, h * 0.14f)
            lineTo(w * 0.76f, h * 0.14f)
            lineTo(w * 0.88f, h * 0.34f)
            lineTo(w * 0.74f, h * 0.55f)
            lineTo(w * 0.54f, h * 0.55f)
            lineTo(w * 0.86f, h * 0.88f)
            lineTo(w * 0.60f, h * 0.88f)
            lineTo(w * 0.34f, h * 0.57f)
            lineTo(w * 0.34f, h * 0.88f)
            lineTo(w * 0.16f, h * 0.88f)
            close()
        }

        drawPath(
            path = rPath,
            brush = Brush.linearGradient(
                colors = listOf(RkSoftRed, RkPrimaryRed, RkNeonRed),
                start = Offset(0f, 0f),
                end = Offset(w, h)
            )
        )

        // Inner cutout cinema notch
        val innerCut = Path().apply {
            moveTo(w * 0.34f, h * 0.28f)
            lineTo(w * 0.64f, h * 0.28f)
            lineTo(w * 0.69f, h * 0.36f)
            lineTo(w * 0.62f, h * 0.43f)
            lineTo(w * 0.34f, h * 0.43f)
            close()
        }
        drawPath(path = innerCut, color = RkBackground)
    }
}

@Composable
fun RKeidtWordmark(
    modifier: Modifier = Modifier,
    logoSize: Dp = 28.dp,
    fontSizeSp: Float = 20f,
    showAttribution: Boolean = false
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        RKeidtLogoMark(size = logoSize)
        Column {
            Text(
                text = buildAnnotatedString {
                    withStyle(SpanStyle(color = RkPrimaryRed, fontWeight = FontWeight.ExtraBold)) {
                        append("RK")
                    }
                    withStyle(SpanStyle(color = RkTextPrimary, fontWeight = FontWeight.Bold)) {
                        append(" DaVinci")
                    }
                },
                fontFamily = SpaceGroteskFontFamily,
                fontSize = fontSizeSp.sp,
                letterSpacing = (-0.4).sp
            )
            if (showAttribution) {
                Text(
                    text = "Made by RKB",
                    style = MaterialTheme.typography.labelSmall,
                    color = RkSoftRed.copy(alpha = 0.85f),
                    letterSpacing = 1.2.sp
                )
            }
        }
    }
}

@Composable
fun ProBadgePill(
    isPro: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        modifier = modifier.testTag("pro_badge_button"),
        shape = RoundedCornerShape(50),
        color = if (isPro) RkDeepRedGlow.copy(alpha = 0.85f) else RkPanel,
        border = BorderStroke(
            width = 1.dp,
            brush = Brush.horizontalGradient(
                listOf(RkNeonRed.copy(alpha = 0.9f), RkSoftRed.copy(alpha = 0.45f))
            )
        )
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(
                imageVector = Icons.Filled.WorkspacePremium,
                contentDescription = "Pro",
                tint = RkProGold,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = if (isPro) "PRO" else "Pro",
                style = MaterialTheme.typography.labelLarge,
                color = RkTextPrimary
            )
        }
    }
}

@Composable
fun NeonGlassPanel(
    modifier: Modifier = Modifier,
    glowActive: Boolean = false,
    cornerRadius: Dp = 16.dp,
    content: @Composable () -> Unit
) {
    val borderBrush = if (glowActive) {
        Brush.linearGradient(listOf(RkNeonRed.copy(alpha = 0.85f), RkSoftRed.copy(alpha = 0.35f), RkNeonRed.copy(alpha = 0.7f)))
    } else {
        Brush.linearGradient(listOf(RkBorder, RkBorder.copy(alpha = 0.5f)))
    }
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(cornerRadius))
            .background(RkPanel.copy(alpha = 0.92f))
            .border(width = 1.dp, brush = borderBrush, shape = RoundedCornerShape(cornerRadius))
    ) {
        content()
    }
}

@Composable
fun RkLabeledSlider(
    label: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    displayValue: String,
    onValueChange: (Float) -> Unit
) {
    RkLabeledSlider(
        label = label,
        value = value,
        valueRange = valueRange,
        displayValue = displayValue,
        onValueChange = onValueChange,
        modifier = Modifier,
        onValueChangeFinished = null
    )
}

@Composable
fun RkLabeledSlider(
    label: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    displayValue: String,
    onValueChangeFinished: () -> Unit,
    onValueChange: (Float) -> Unit
) {
    RkLabeledSlider(
        label = label,
        value = value,
        valueRange = valueRange,
        displayValue = displayValue,
        onValueChange = onValueChange,
        modifier = Modifier,
        onValueChangeFinished = onValueChangeFinished
    )
}

@Composable
fun RkLabeledSlider(
    label: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    displayValue: String,
    onValueChange: (Float) -> Unit,
    modifier: Modifier,
    onValueChangeFinished: (() -> Unit)? = null
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(label, style = MaterialTheme.typography.labelMedium, color = RkTextSecondary)
            Text(
                displayValue,
                style = MaterialTheme.typography.labelSmall,
                fontFamily = JetBrainsMonoFontFamily,
                color = RkTextPrimary
            )
        }
        Slider(
            value = value.coerceIn(valueRange.start, valueRange.endInclusive),
            onValueChange = onValueChange,
            onValueChangeFinished = onValueChangeFinished,
            valueRange = valueRange,
            colors = SliderDefaults.colors(
                thumbColor = RkPrimaryRed,
                activeTrackColor = RkNeonRed,
                inactiveTrackColor = RkBorder
            ),
            modifier = Modifier.height(30.dp)
        )
    }
}

/**
 * Interactive DaVinci-style Color Wheel (Lift / Gamma / Gain / Offset).
 */
@Composable
fun ColorWheelControl(
    title: String,
    value: ColorWheelValue,
    onChange: (ColorWheelValue) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(RkPanelElevated)
            .border(1.dp, RkBorder, RoundedCornerShape(14.dp))
            .padding(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(title, style = MaterialTheme.typography.labelMedium, color = RkTextPrimary)
        Spacer(Modifier.height(6.dp))
        Box(
            modifier = Modifier
                .size(96.dp)
                .pointerInput(value) {
                    detectDragGestures { change, _ ->
                        change.consume()
                        val cx = size.width / 2f
                        val cy = size.height / 2f
                        val radius = min(cx, cy).coerceAtLeast(1f)
                        var nx = (change.position.x - cx) / radius
                        var ny = (change.position.y - cy) / radius
                        val dist = sqrt(nx * nx + ny * ny)
                        if (dist > 1f) {
                            nx /= dist
                            ny /= dist
                        }
                        // Map 2D color wheel coordinates to R/G/B tint vector
                        val r = (nx * 0.8f - ny * 0.35f).coerceIn(-1f, 1f)
                        val g = (-nx * 0.4f - ny * 0.75f).coerceIn(-1f, 1f)
                        val b = (-nx * 0.35f + ny * 0.85f).coerceIn(-1f, 1f)
                        onChange(value.copy(r = r, g = g, b = b))
                    }
                }
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val radius = size.minDimension / 2f - 4f
                val center = Offset(size.width / 2f, size.height / 2f)

                drawCircle(
                    brush = Brush.sweepGradient(
                        listOf(
                            Color(0xFFFF2244),
                            Color(0xFFFFD600),
                            Color(0xFF00E676),
                            Color(0xFF00E5FF),
                            Color(0xFF2979FF),
                            Color(0xFFD500F9),
                            Color(0xFFFF2244)
                        ),
                        center = center
                    ),
                    radius = radius,
                    center = center,
                    style = Stroke(width = 7f)
                )

                drawCircle(
                    color = RkBackground,
                    radius = radius - 5f,
                    center = center
                )

                // Crosshair
                drawLine(RkBorder, Offset(center.x - radius + 8f, center.y), Offset(center.x + radius - 8f, center.y), 1f)
                drawLine(RkBorder, Offset(center.x, center.y - radius + 8f), Offset(center.x, center.y + radius - 8f), 1f)

                // Puck position mapped back from R/G/B
                val px = ((value.r - value.b * 0.5f) * 0.65f).coerceIn(-0.85f, 0.85f)
                val py = ((value.b - value.g * 0.5f) * 0.65f).coerceIn(-0.85f, 0.85f)
                val puck = Offset(center.x + px * (radius - 10f), center.y + py * (radius - 10f))
                drawCircle(color = RkNeonRed, radius = 8f, center = puck)
                drawCircle(color = RkTextPrimary, radius = 4f, center = puck)
            }
        }
        Spacer(Modifier.height(4.dp))
        // Master luma wheel slider
        Slider(
            value = value.master.coerceIn(-1f, 1f),
            onValueChange = { onChange(value.copy(master = it)) },
            valueRange = -1f..1f,
            colors = SliderDefaults.colors(
                thumbColor = RkTextPrimary,
                activeTrackColor = RkPrimaryRed,
                inactiveTrackColor = RkBorder
            ),
            modifier = Modifier
                .width(96.dp)
                .height(22.dp)
        )
        Text(
            text = "Y ${"%+.2f".format(value.master)}",
            style = MaterialTheme.typography.labelSmall,
            color = RkTextSecondary,
            modifier = Modifier.clickable { onChange(ColorWheelValue()) }
        )
    }
}

@Composable
fun AudioWaveformCanvas(
    peaks: List<Float>,
    beatMarkersFraction: List<Float> = emptyList(),
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val count = peaks.size.coerceAtLeast(1)
        val barWidth = (size.width / count).coerceAtLeast(2f)
        val midY = size.height / 2f
        peaks.forEachIndexed { idx, peak ->
            val h = (peak.coerceIn(0.06f, 1f) * size.height * 0.85f)
            val x = idx * barWidth + barWidth / 2f
            drawLine(
                color = RkTrackAudioWave.copy(alpha = 0.88f),
                start = Offset(x, midY - h / 2f),
                end = Offset(x, midY + h / 2f),
                strokeWidth = (barWidth * 0.62f).coerceAtLeast(1.5f),
                cap = StrokeCap.Round
            )
        }
        beatMarkersFraction.forEach { frac ->
            val x = (frac.coerceIn(0f, 1f) * size.width)
            drawLine(
                color = RkNeonRed,
                start = Offset(x, 0f),
                end = Offset(x, size.height),
                strokeWidth = 2f
            )
            drawCircle(color = RkProGold, radius = 3.5f, center = Offset(x, 6f))
        }
    }
}

fun formatFileSize(bytes: Long): String {
    return when {
        bytes < 1024L -> "$bytes B"
        bytes < 1024L * 1024L -> "${"%.1f".format(bytes / 1024.0)} KB"
        bytes < 1024L * 1024L * 1024L -> "${"%.1f".format(bytes / (1024.0 * 1024.0))} MB"
        else -> "${"%.2f".format(bytes / (1024.0 * 1024.0 * 1024.0))} GB"
    }
}
