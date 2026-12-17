package com.galmerom.voicenotebook.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import com.galmerom.voicenotebook.domain.ThemeOption

@Composable
fun NotebookTheme(option: ThemeOption, content: @Composable () -> Unit) {
    val accent = Color(option.accent)
    val background = Color(option.background)
    val surface = Color(option.surface)
    MaterialTheme(
        colorScheme = lightColorScheme(
            primary = accent,
            onPrimary = Color.White,
            primaryContainer = accent.copy(alpha = 0.16f),
            onPrimaryContainer = accent,
            secondary = accent,
            onSecondary = Color.White,
            background = background,
            onBackground = Color(0xFF1C1B1F),
            surface = surface,
            onSurface = Color(0xFF1C1B1F),
            surfaceVariant = background,
            onSurfaceVariant = Color(0xFF3F3A44),
            surfaceContainerLowest = surface,
            surfaceContainerLow = background,
            surfaceContainer = background,
            surfaceContainerHigh = background,
            surfaceContainerHighest = accent.copy(alpha = 0.12f),
            outline = accent.copy(alpha = 0.45f),
        ),
        content = content,
    )
}
