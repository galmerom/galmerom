package com.galmerom.karmielnow.data

import android.content.Context
import com.galmerom.karmielnow.domain.AlertItem
import com.galmerom.karmielnow.domain.EventItem
import com.galmerom.karmielnow.domain.Film
import com.galmerom.karmielnow.domain.MetaRow
import com.galmerom.karmielnow.domain.NewsItem
import com.galmerom.karmielnow.domain.WeatherSnapshot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File

@Serializable
data class CacheFile(
    val savedAt: Long = 0L,
    val news: List<NewsItem> = emptyList(),
    val alerts: List<AlertItem> = emptyList(),
    val events: List<EventItem> = emptyList(),
    val cinema: List<Film> = emptyList(),
    val weather: WeatherSnapshot? = null,
    val meta: Map<String, MetaRow> = emptyMap(),
    val cursors: Map<String, Long> = emptyMap(),
)

class FeedCache(context: Context) {
    private val file = File(context.filesDir, "karmiel-now-cache.json")
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    suspend fun load(): CacheFile = withContext(Dispatchers.IO) {
        if (!file.exists()) return@withContext CacheFile()
        runCatching { json.decodeFromString(CacheFile.serializer(), file.readText()) }.getOrDefault(CacheFile())
    }

    suspend fun save(payload: CacheFile) = withContext(Dispatchers.IO) {
        file.writeText(json.encodeToString(CacheFile.serializer(), payload))
    }

    suspend fun clear() = withContext(Dispatchers.IO) {
        file.delete()
    }
}
