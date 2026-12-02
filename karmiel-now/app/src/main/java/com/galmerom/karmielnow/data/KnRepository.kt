package com.galmerom.karmielnow.data

import com.galmerom.karmielnow.domain.AlertItem
import com.galmerom.karmielnow.domain.EventItem
import com.galmerom.karmielnow.domain.Film
import com.galmerom.karmielnow.domain.MetaRow
import com.galmerom.karmielnow.domain.NewsItem
import com.galmerom.karmielnow.domain.WeatherSnapshot
import com.galmerom.karmielnow.domain.parseAlert
import com.galmerom.karmielnow.domain.parseEvent
import com.galmerom.karmielnow.domain.parseFilm
import com.galmerom.karmielnow.domain.parseMeta
import com.galmerom.karmielnow.domain.parseNews
import com.galmerom.karmielnow.domain.YnetArticle
import com.galmerom.karmielnow.domain.parseWeatherSnapshot
import com.galmerom.karmielnow.domain.parseYnetArticle
import com.google.firebase.Timestamp
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.tasks.await

data class RemoteSettings(
    val themeId: String? = null,
    val fontScale: String? = null,
    val homeArea: String? = null,
    val updatedAt: Long = 0L,
)

data class KnBundle(
    /** Null means that collection was not read (denied or failed). An empty list is a real empty result. */
    val news: List<NewsItem>? = null,
    val alerts: List<AlertItem>? = null,
    val events: List<EventItem>? = null,
    val cinema: List<Film>? = null,
    val weather: WeatherSnapshot? = null,
    val weatherLoaded: Boolean = false,
    val meta: Map<String, MetaRow>? = null,
    val cursors: Map<String, Long>? = null,
    val denied: Boolean = false,
    val failed: Boolean = false,
)

class KnRepository {
    private val db by lazy { FirebaseFirestore.getInstance() }

    suspend fun load(uid: String): KnBundle {
        var denied = false
        var failed = false
        val news = readCollection("kn_news") { id, map -> parseNews(id, map) }.also {
            denied = denied || it is Read.Denied
            failed = failed || it is Read.Failed
        }
        val alerts = readCollection("kn_alerts") { id, map -> parseAlert(id, map) }.also {
            denied = denied || it is Read.Denied
            failed = failed || it is Read.Failed
        }
        val events = readCollection("kn_events") { id, map -> parseEvent(id, map) }.also {
            denied = denied || it is Read.Denied
            failed = failed || it is Read.Failed
        }
        val cinema = readCollection("kn_cinema") { id, map -> parseFilm(id, map) }.also {
            denied = denied || it is Read.Denied
            failed = failed || it is Read.Failed
        }
        val meta = readCollection("kn_meta") { id, map -> parseMeta(id, map) }.also {
            denied = denied || it is Read.Denied
            failed = failed || it is Read.Failed
        }
        val weather = readDocument("kn_weather", "current") { map -> parseWeatherSnapshot(map) }.also {
            denied = denied || it is Read.Denied
            failed = failed || it is Read.Failed
        }
        val cursors = readCursors(uid).also {
            denied = denied || it is Read.Denied
            failed = failed || it is Read.Failed
        }
        return KnBundle(
            news = news.listOrNull(),
            alerts = alerts.listOrNull(),
            events = events.listOrNull(),
            cinema = cinema.listOrNull(),
            weather = weather.docOrNull(),
            weatherLoaded = weather is Read.Ok,
            meta = meta.listOrNull()?.associateBy { it.source },
            cursors = cursors.mapOrNull(),
            denied = denied,
            failed = failed,
        )
    }

    suspend fun loadSettings(uid: String): RemoteSettings? {
        return try {
            val snap = db.collection("users").document(uid).collection("kn_settings").document("app").get().await()
            if (!snap.exists()) return null
            RemoteSettings(
                themeId = snap.getString("theme"),
                fontScale = snap.getString("font_scale"),
                homeArea = snap.getString("home_area"),
                updatedAt = snap.getTimestamp("updated_at")?.toDate()?.time ?: 0L,
            )
        } catch (_: Exception) {
            null
        }
    }

    suspend fun saveSettings(uid: String, themeId: String, fontScale: String, updatedAt: Long) {
        db.collection("users").document(uid).collection("kn_settings").document("app")
            .set(
                mapOf(
                    "theme" to themeId,
                    "font_scale" to fontScale,
                    "updated_at" to Timestamp(java.util.Date(updatedAt)),
                ),
                SetOptions.merge(),
            )
            .await()
    }

    suspend fun newsByIds(ids: List<String>): List<YnetArticle> = ids.map { id ->
        try {
            val snap = db.collection("kn_news").document(id).get().await()
            val data = snap.data
            if (data == null) YnetArticle(id = id, title = "", text = "", url = "") else parseYnetArticle(id, data)
        } catch (_: Exception) {
            YnetArticle(id = id, title = "", text = "", url = "")
        }
    }

    suspend fun saveCursor(uid: String, feed: String, readAt: Long, itemId: String) {
        db.collection("users").document(uid).collection("kn_cursor").document(feed)
            .set(
                mapOf(
                    "read_at" to Timestamp(java.util.Date(readAt)),
                    "item_id" to itemId,
                ),
                SetOptions.merge(),
            )
            .await()
    }

    private suspend fun readCursors(uid: String): Read<Map<String, Long>> {
        return try {
            val snap = db.collection("users").document(uid).collection("kn_cursor").get().await()
            val map = snap.documents.associate { doc ->
                val readAt = doc.getTimestamp("read_at")?.toDate()?.time
                    ?: (doc.get("read_at") as? Number)?.toLong()
                    ?: 0L
                doc.id to readAt
            }
            Read.Ok(map)
        } catch (error: FirebaseFirestoreException) {
            if (error.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) Read.Denied else Read.Failed
        } catch (_: Exception) {
            Read.Failed
        }
    }

    private suspend fun <T> readCollection(name: String, parse: (String, Map<String, Any?>) -> T?): Read<List<T>> {
        return try {
            val snap = db.collection(name).get().await()
            Read.Ok(snap.documents.mapNotNull { doc -> doc.data?.let { parse(doc.id, it) } })
        } catch (error: FirebaseFirestoreException) {
            if (error.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) Read.Denied else Read.Failed
        } catch (_: Exception) {
            Read.Failed
        }
    }

    private suspend fun <T> readDocument(
        collection: String,
        id: String,
        parse: (Map<String, Any?>) -> T?,
    ): Read<T?> {
        return try {
            val snap = db.collection(collection).document(id).get().await()
            Read.Ok(snap.data?.let(parse))
        } catch (error: FirebaseFirestoreException) {
            if (error.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) Read.Denied else Read.Failed
        } catch (_: Exception) {
            Read.Failed
        }
    }
}

private sealed interface Read<out T> {
    data class Ok<T>(val value: T) : Read<T>
    data object Denied : Read<Nothing>
    data object Failed : Read<Nothing>
}

private fun <T> Read<List<T>>.listOrNull(): List<T>? = (this as? Read.Ok)?.value

private fun <T> Read<T?>.docOrNull(): T? = (this as? Read.Ok)?.value

private fun Read<Map<String, Long>>.mapOrNull(): Map<String, Long>? = (this as? Read.Ok)?.value
