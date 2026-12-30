package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val JarvisColorScheme = darkColorScheme(
    primary = CyanCore,
    onPrimary = ObsidianVoid,
    primaryContainer = CyanContainer,
    onPrimaryContainer = CyanGlow,
    secondary = ElectricBlue,
    onSecondary = TextIce,
    secondaryContainer = ElectricBlueContainer,
    onSecondaryContainer = TextIce,
    tertiary = StatusEmerald,
    onTertiary = ObsidianVoid,
    tertiaryContainer = StatusEmeraldContainer,
    onTertiaryContainer = StatusEmerald,
    background = ObsidianVoid,
    onBackground = TextIce,
    surface = ObsidianSurface,
    onSurface = TextIce,
    surfaceVariant = ObsidianCard,
    onSurfaceVariant = TextMist,
    surfaceContainerLowest = ObsidianVoid,
    surfaceContainerLow = ObsidianSurface,
    surfaceContainer = ObsidianCard,
    surfaceContainerHigh = ObsidianElevated,
    surfaceContainerHighest = HudBorder,
    outline = HudBorderBright,
    outlineVariant = HudBorder,
    error = StatusCoral,
    onError = TextIce,
    errorContainer = StatusCoralContainer,
    onErrorContainer = StatusCoral,
)

private val JarvisShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun JarvisOfflineTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = JarvisColorScheme,
        typography = JarvisTypography,
        shapes = JarvisShapes,
        content = content,
    )
}
