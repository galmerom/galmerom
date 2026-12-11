package com.galmerom.readar.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import com.galmerom.readar.domain.ThemeOption

@Composable
fun ReadarTheme(option: ThemeOption, content: @Composable () -> Unit) {
    val accent = Color(option.accent)
    val background = Color(option.background)
    val surface = Color(option.surface)
    val highlight = Color(option.highlight)
    MaterialTheme(
        colorScheme = lightColorScheme(
            primary = accent,
            onPrimary = Color.White,
            primaryContainer = highlight.copy(alpha = 0.28f),
            onPrimaryContainer = accent,
            secondary = highlight,
            onSecondary = Color(0xFF2A2118),
            background = background,
            onBackground = Color(0xFF1C1916),
            surface = surface,
            onSurface = Color(0xFF1C1916),
            surfaceVariant = background,
            onSurfaceVariant = Color(0xFF4A433C),
            surfaceContainerLowest = surface,
            surfaceContainerLow = background,
            surfaceContainer = background,
            surfaceContainerHigh = highlight.copy(alpha = 0.12f),
            surfaceContainerHighest = highlight.copy(alpha = 0.2f),
            outline = accent.copy(alpha = 0.35f),
            error = Color(0xFF9C3B2E),
            onError = Color.White,
        ),
        content = content,
    )
}
