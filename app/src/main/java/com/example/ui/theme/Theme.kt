package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val PixTraceDarkColorScheme = darkColorScheme(
    primary = StudioMint,
    onPrimary = Color(0xFF052E16),
    primaryContainer = StudioMintDark,
    onPrimaryContainer = Color(0xFFBBF7D0),
    secondary = StudioSky,
    onSecondary = Color(0xFF082F49),
    secondaryContainer = StudioSkyDark,
    onSecondaryContainer = Color(0xFFBAE6FD),
    tertiary = StudioCoral,
    onTertiary = Color(0xFF450A0A),
    tertiaryContainer = StudioCoralDark,
    onTertiaryContainer = Color(0xFFFECACA),
    error = StudioCoral,
    onError = Color.White,
    errorContainer = StudioCoralDark,
    onErrorContainer = Color(0xFFFECACA),
    background = StudioCanvasBg,
    onBackground = StudioInk,
    surface = StudioRailBg,
    onSurface = StudioInk,
    surfaceVariant = StudioCardBg,
    onSurfaceVariant = StudioMuted,
    outline = StudioHairline,
    outlineVariant = Color(0xFF232735)
)

@Composable
fun PixTraceTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = PixTraceDarkColorScheme,
        typography = PixTraceTypography,
        content = content
    )
}
