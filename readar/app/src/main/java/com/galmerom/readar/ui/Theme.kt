package com.galmerom.readar.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import com.galmerom.readar.domain.ThemeOption

private val Ink = Color(0xFF1A1A1A)

private fun mix(base: Color, tint: Color, amount: Float): Color = Color(
    red = base.red * (1f - amount) + tint.red * amount,
    green = base.green * (1f - amount) + tint.green * amount,
    blue = base.blue * (1f - amount) + tint.blue * amount,
    alpha = 1f,
)

@Composable
fun ReadarTheme(option: ThemeOption, content: @Composable () -> Unit) {
    val accent = Color(option.accent).copy(alpha = 1f)
    val background = Color(option.background).copy(alpha = 1f)
    val surface = Color(option.surface).copy(alpha = 1f)
    val highlight = Color(option.highlight).copy(alpha = 1f)
    MaterialTheme(
        colorScheme = lightColorScheme(
            primary = accent,
            onPrimary = Color.White,
            primaryContainer = mix(surface, highlight, 0.28f),
            onPrimaryContainer = accent,
            secondary = highlight,
            onSecondary = Color.White,
            background = background,
            onBackground = Ink,
            surface = surface,
            onSurface = Ink,
            surfaceVariant = mix(surface, background, 0.45f),
            onSurfaceVariant = Color(0xFF3A3A3A),
            surfaceContainerLowest = surface,
            surfaceContainerLow = mix(surface, background, 0.35f),
            surfaceContainer = mix(surface, background, 0.55f),
            surfaceContainerHigh = mix(surface, highlight, 0.14f),
            surfaceContainerHighest = mix(surface, accent, 0.08f),
            outline = mix(surface, accent, 0.45f),
            error = Color(0xFF9C3B2E),
            onError = Color.White,
        ),
        content = content,
    )
}
