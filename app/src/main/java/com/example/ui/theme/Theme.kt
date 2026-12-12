package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val LiquidGlassDarkColorScheme = darkColorScheme(
    primary = AppleBlue,
    onPrimary = Color.White,
    primaryContainer = Color(0xFF10243E),
    onPrimaryContainer = Color(0xFFD6EAFF),
    secondary = IndigoTrack,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFF211E42),
    onSecondaryContainer = Color(0xFFE4D6FF),
    tertiary = PrismMagenta,
    onTertiary = Color(0xFF3A0024),
    background = ObsidianVoid,
    onBackground = ChromeSilver,
    surface = ObsidianSurface,
    onSurface = ChromeSilver,
    surfaceVariant = ObsidianCard,
    onSurfaceVariant = ChromeMuted,
    surfaceContainerHigh = ObsidianCardElevated,
    outline = ChromeBorder,
    outlineVariant = Color(0xFF1C1C22),
    error = CrimsonAlert,
    onError = Color(0xFF33000B)
)

@Composable
fun LiquidGlassGeminiTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = LiquidGlassDarkColorScheme,
        typography = Typography,
        content = content
    )
}
