package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val ComfyDeckDarkColorScheme = darkColorScheme(
    primary = ElectricCobalt,
    onPrimary = OnElectricCobalt,
    primaryContainer = DeepCobaltContainer,
    onPrimaryContainer = BrightCobaltText,
    secondary = CyberCyan,
    onSecondary = OnCyberCyan,
    secondaryContainer = DeepCyanContainer,
    onSecondaryContainer = BrightCyanText,
    tertiary = IndigoPulse,
    onTertiary = OnElectricCobalt,
    tertiaryContainer = DeepIndigoContainer,
    onTertiaryContainer = BrightIndigoText,
    background = MidnightVoid,
    onBackground = BlueprintInk,
    surface = DeepNavySurface,
    onSurface = BlueprintInk,
    surfaceVariant = SlateNavyContainer,
    onSurfaceVariant = BlueprintInkMuted,
    surfaceContainerLowest = MidnightVoid,
    surfaceContainerLow = SlateNavyContainerLow,
    surfaceContainer = SlateNavyContainer,
    surfaceContainerHigh = SlateNavyContainerHigh,
    surfaceContainerHighest = SlateNavyContainerHighest,
    outline = BlueprintOutline,
    outlineVariant = BlueprintOutlineSubtle,
    error = StatusRose,
    onError = OnStatusRose,
    errorContainer = StatusRoseContainer,
    onErrorContainer = OnStatusRose
)

val ComfyDeckShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun ComfyDeckTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = ComfyDeckDarkColorScheme,
        typography = ComfyDeckTypography,
        shapes = ComfyDeckShapes,
        content = content
    )
}
