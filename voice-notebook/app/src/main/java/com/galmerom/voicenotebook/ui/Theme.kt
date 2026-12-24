package com.galmerom.voicenotebook.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import com.galmerom.voicenotebook.domain.ThemeOption

/**
 * [fontScale] is the user's font-size level (APP_RULES 19/20): 1.0 is the
 * regular size and the minimum. It multiplies the system font scale through
 * [LocalDensity], so every sp text scales — screens, dialogs, menus, the
 * snackbar and the side drawer — while dp layout sizes stay unchanged.
 */
@Composable
fun NotebookTheme(option: ThemeOption, fontScale: Float = 1.0f, content: @Composable () -> Unit) {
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
    ) {
        val baseDensity = LocalDensity.current
        val scaledDensity = Density(
            density = baseDensity.density,
            fontScale = baseDensity.fontScale * fontScale.coerceAtLeast(1.0f),
        )
        CompositionLocalProvider(LocalDensity provides scaledDensity) {
            content()
        }
    }
}
