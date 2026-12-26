package com.galmerom.meetupspeakers

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

data class DisplayPreferences(
    val theme: AppThemeId = AppThemeId.DEFAULT,
    val fontSize: FontSizeLevel = FontSizeLevel.DEFAULT,
)

/** Saves the color theme and font size between launches (SharedPreferences). */
class DisplayPrefsStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("meetup_speakers_display", Context.MODE_PRIVATE)
    private val state = MutableStateFlow(read())

    val preferences: StateFlow<DisplayPreferences> = state

    private fun read() = DisplayPreferences(
        theme = AppThemeId.fromStored(prefs.getString(KEY_THEME, null)),
        fontSize = FontSizeLevel.fromStored(prefs.getString(KEY_FONT, null)),
    )

    fun setTheme(theme: AppThemeId) {
        prefs.edit().putString(KEY_THEME, theme.storedValue).apply()
        state.value = read()
    }

    fun setFontSize(level: FontSizeLevel) {
        prefs.edit().putString(KEY_FONT, level.storedValue).apply()
        state.value = read()
    }

    private companion object {
        const val KEY_THEME = "theme"
        const val KEY_FONT = "font_size"
    }
}
