package com.wifiauditor.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

private val DarkScheme = darkColorScheme(
    primary = CyberGreen,
    onPrimary = Navy950,
    primaryContainer = CyberGreenDim,
    onPrimaryContainer = Navy950,
    secondary = CyberCyan,
    onSecondary = Navy950,
    secondaryContainer = Navy500,
    onSecondaryContainer = Slate100,
    tertiary = CyberViolet,
    background = Navy800,
    onBackground = Slate100,
    surface = Navy800,
    onSurface = Slate100,
    surfaceVariant = Navy600,
    onSurfaceVariant = Slate300,
    surfaceContainerLowest = Navy900,
    surfaceContainerLow = Navy700,
    surfaceContainer = Navy700,
    surfaceContainerHigh = Navy600,
    surfaceContainerHighest = Navy500,
    outline = Navy400,
    outlineVariant = Navy500,
    error = CyberRed,
    onError = Navy950,
)

/** O app usa sempre o tema escuro (visual de ferramenta de cibersegurança). */
@Composable
fun WiFiAuditorTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = DarkScheme, typography = AppTypography, content = content)
}
