package com.galmerom.seriesmovies

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "series_movies_prefs")

data class AppPreferences(
    val theme: AppThemeId = AppThemeId.DEFAULT,
    val fontSize: FontSizeLevel = FontSizeLevel.DEFAULT,
    val sortMode: SortMode = SortMode.RECENT,
    val lastSyncAt: Long? = null,
)

/** Local preferences in DataStore (SPEC 12.2); also mirrored to profile.preferences. */
class PrefsStore(private val context: Context) {
    private val themeKey = stringPreferencesKey("theme")
    private val fontKey = stringPreferencesKey("font_size")
    private val sortKey = stringPreferencesKey("sort_mode")
    private val lastSyncKey = longPreferencesKey("last_sync_at")

    val preferences: Flow<AppPreferences> = context.dataStore.data.map { prefs ->
        AppPreferences(
            theme = AppThemeId.fromStored(prefs[themeKey]),
            fontSize = FontSizeLevel.fromStored(prefs[fontKey]),
            sortMode = SortMode.fromFirestore(prefs[sortKey]),
            lastSyncAt = prefs[lastSyncKey],
        )
    }

    suspend fun setTheme(theme: AppThemeId) {
        context.dataStore.edit { it[themeKey] = theme.firestoreValue }
    }

    suspend fun setFontSize(level: FontSizeLevel) {
        context.dataStore.edit { it[fontKey] = level.firestoreValue }
    }

    suspend fun setSortMode(mode: SortMode) {
        context.dataStore.edit { it[sortKey] = mode.firestoreValue }
    }

    suspend fun setLastSyncAt(millis: Long) {
        context.dataStore.edit { it[lastSyncKey] = millis }
    }
}
