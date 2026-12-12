package com.galmerom.readar.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.galmerom.readar.domain.FontScale
import com.galmerom.readar.domain.Weights
import com.galmerom.readar.domain.decodeGenreColors
import com.galmerom.readar.domain.encodeGenreColors
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.store by preferencesDataStore("readar-settings")

data class AppSettings(
    val themeId: String = "classic",
    val fontScale: Float = 1f,
    val weights: Weights = Weights(),
    val lastFeedOpen: Long = 0L,
    val lastArchiveOpen: Long = 0L,
    val updatedAt: Long = 0L,
    val genreColors: Map<String, Long> = emptyMap(),
)

class SettingsStore(private val context: Context) {
    private val themeKey = stringPreferencesKey("theme")
    private val fontKey = floatPreferencesKey("font")
    private val weightsKey = stringPreferencesKey("weights")
    private val feedKey = longPreferencesKey("feed_open")
    private val archiveKey = longPreferencesKey("archive_open")
    private val updatedKey = longPreferencesKey("settings_updated")
    private val genresKey = stringPreferencesKey("genre_colors")

    val flow: Flow<AppSettings> = context.store.data.map { prefs ->
        AppSettings(
            themeId = prefs[themeKey] ?: "classic",
            fontScale = FontScale.clamp(prefs[fontKey] ?: 1f),
            weights = decodeWeights(prefs[weightsKey]),
            lastFeedOpen = prefs[feedKey] ?: 0L,
            lastArchiveOpen = prefs[archiveKey] ?: 0L,
            updatedAt = prefs[updatedKey] ?: 0L,
            genreColors = decodeGenreColors(prefs[genresKey]),
        )
    }

    suspend fun current(): AppSettings = flow.first()

    suspend fun setTheme(id: String) = edit(themeKey, id)

    suspend fun setFont(scale: Float) = edit(fontKey, FontScale.clamp(scale))

    suspend fun setWeights(weights: Weights) = edit(weightsKey, weights.values.joinToString(","))

    suspend fun setGenreColors(colors: Map<String, Long>) = edit(genresKey, encodeGenreColors(colors))

    private suspend fun <T> edit(key: androidx.datastore.preferences.core.Preferences.Key<T>, value: T) {
        context.store.edit {
            it[key] = value
            it[updatedKey] = System.currentTimeMillis()
        }
    }

    suspend fun setLastFeedOpen(time: Long) = context.store.edit { it[feedKey] = time }

    suspend fun setLastArchiveOpen(time: Long) = context.store.edit { it[archiveKey] = time }

    suspend fun replaceFromCloud(settings: AppSettings) {
        context.store.edit {
            it[themeKey] = settings.themeId
            it[fontKey] = FontScale.clamp(settings.fontScale)
            it[weightsKey] = settings.weights.values.joinToString(",")
            it[updatedKey] = settings.updatedAt
        }
    }
}

internal fun decodeWeights(raw: String?): Weights {
    val defaults = Weights.DEFAULT_WEIGHTS
    if (raw.isNullOrBlank()) return Weights()
    val parsed = raw.split(",").map { it.trim().toDoubleOrNull() }
    if (parsed.size != 5 || parsed.any { it == null || it <= 0.0 }) return Weights()
    return Weights(parsed.filterNotNull().ifEmpty { defaults })
}
