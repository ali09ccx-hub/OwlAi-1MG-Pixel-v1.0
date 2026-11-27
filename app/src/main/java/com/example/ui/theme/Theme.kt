package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val OwlAiDarkColorScheme = darkColorScheme(
    primary = EmeraldGlow,
    onPrimary = ObsidianBg,
    primaryContainer = ColorTokens.PrimaryContainer,
    onPrimaryContainer = EmeraldGlow,
    secondary = ElectricCyan,
    onSecondary = ObsidianBg,
    secondaryContainer = ColorTokens.SecondaryContainer,
    onSecondaryContainer = ElectricCyan,
    tertiary = AmberPulse,
    onTertiary = ObsidianBg,
    background = ObsidianBg,
    onBackground = IceWhite,
    surface = SlateCarbon,
    onSurface = IceWhite,
    surfaceVariant = ElevatedGlass,
    onSurfaceVariant = MutedSlate,
    surfaceContainerLowest = ObsidianBg,
    surfaceContainerLow = SlateCarbon,
    surfaceContainer = ElevatedGlass,
    surfaceContainerHigh = ColorTokens.ElevatedGlassHigh,
    outline = GlassBorder,
    outlineVariant = ColorTokens.GlassBorderSubtle,
    error = CoralCrimson,
    onError = ObsidianBg
)

private object ColorTokens {
    val PrimaryContainer = androidx.compose.ui.graphics.Color(0xFF0A2E24)
    val SecondaryContainer = androidx.compose.ui.graphics.Color(0xFF092836)
    val ElevatedGlassHigh = androidx.compose.ui.graphics.Color(0xFF1F2B3D)
    val GlassBorderSubtle = androidx.compose.ui.graphics.Color(0xFF1C2738)
}

val OwlAiShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun OwlAiTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = OwlAiDarkColorScheme,
        typography = OwlAiTypography,
        shapes = OwlAiShapes,
        content = content
    )
}
