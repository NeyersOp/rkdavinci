package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val RKeidtDarkColorScheme = darkColorScheme(
    primary = RkPrimaryRed,
    onPrimary = RkTextPrimary,
    primaryContainer = RkDeepRedGlow,
    onPrimaryContainer = RkSoftRed,
    secondary = RkNeonRed,
    onSecondary = RkTextPrimary,
    secondaryContainer = RkPanelElevated,
    onSecondaryContainer = RkTextPrimary,
    tertiary = RkProGold,
    onTertiary = RkBackground,
    background = RkBackground,
    onBackground = RkTextPrimary,
    surface = RkSurfaceSecondary,
    onSurface = RkTextPrimary,
    surfaceVariant = RkPanel,
    onSurfaceVariant = RkTextSecondary,
    surfaceContainerLowest = RkBackground,
    surfaceContainerLow = RkSurfaceSecondary,
    surfaceContainer = RkPanel,
    surfaceContainerHigh = RkPanelElevated,
    outline = RkBorder,
    outlineVariant = RkBorderSubtle,
    error = RkError,
    onError = RkTextPrimary
)

val RKeidtShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(18.dp),
    extraLarge = RoundedCornerShape(24.dp)
)

@Composable
fun RKeidtTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = RKeidtDarkColorScheme,
        typography = RKeidtTypography,
        shapes = RKeidtShapes,
        content = content
    )
}
