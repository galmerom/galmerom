package com.galmerom.botbekalut.ui

import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.graphics.Color
import com.galmerom.botbekalut.domain.UiConfig
import com.galmerom.botbekalut.domain.parseHexColorOrNull

/**
 * The current remote UI config (`config/ui`, 1.0.21), provided once near the
 * root in `BotBekalutApp`. Defaults to the built-in values, so any composable
 * outside the provider still renders the 1.0.21 look. A config change
 * recomposes the glossary underlines and the scroll bubble in place.
 */
val LocalUiConfig = compositionLocalOf { UiConfig() }

/** Compose color for a config hex value, or [fallback] when it does not parse. */
fun uiConfigColor(hex: String, fallback: Color): Color =
    parseHexColorOrNull(hex)?.let { Color(it) } ?: fallback
