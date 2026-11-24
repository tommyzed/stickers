package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val DarkColorScheme = darkColorScheme(
    primary = WarmCoral,
    onPrimary = Obsidian950,
    primaryContainer = CoralDeep,
    onPrimaryContainer = Color.White,
    secondary = WarmAmber,
    onSecondary = Obsidian950,
    secondaryContainer = Obsidian800,
    onSecondaryContainer = Ink100,
    tertiary = NeonMint,
    onTertiary = Obsidian950,
    background = Obsidian950,
    onBackground = Ink100,
    surface = Obsidian900,
    onSurface = Ink100,
    surfaceVariant = Obsidian800,
    onSurfaceVariant = Ink300,
    outline = Obsidian700,
    outlineVariant = Obsidian800,
    error = RoseError,
    onError = Obsidian950
)

@Composable
fun StickerStudioTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = DarkColorScheme,
        typography = Typography,
        content = content
    )
}
