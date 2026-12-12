package com.galmerom.readar.data

import com.galmerom.readar.domain.imageLooksValid
import com.galmerom.readar.domain.isLatinTitle
import com.galmerom.readar.domain.normalizeCoverUrl
import com.galmerom.readar.domain.normalizeTitle
import com.galmerom.readar.domain.openLibraryCoverUrl
import com.galmerom.readar.domain.parseSteimatzkyPhotos
import com.galmerom.readar.domain.preferGenre
import com.galmerom.readar.domain.steimatzkyAltMatches
import com.galmerom.readar.domain.titleHintFromLink
import com.galmerom.readar.domain.upgradeItunesArtwork
import com.galmerom.readar.domain.wikipediaTitleAccepts
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import java.net.URLEncoder
import org.json.JSONObject

data class BookHit(
    val title: String,
    val author: String,
    val genre: String,
    val coverUrl: String?,
    val volumeKey: String?,
    val extraTitles: List<String>,
)

class BookLookup {
    fun search(query: String): List<BookHit> {
        val trimmed = query.trim()
        if (trimmed.length < 2) return emptyList()
        val library = runCatching { openLibrary(trimmed) }.getOrDefault(emptyList())
        if (library.isNotEmpty()) return library
        val cover = runCatching { findCover(trimmed) }.getOrNull()
        return listOf(
            BookHit(trimmed, "", "", cover, null, emptyList()),
        )
    }

    fun enrich(title: String, author: String, spokenGenre: String): BookHit? {
        val spoken = title.trim()
        if (spoken.isBlank()) return null
        val library = runCatching { openLibrary(spoken) }.getOrDefault(emptyList()).firstOrNull()
        val cover = runCatching { findCover(spoken) }.getOrNull() ?: library?.coverUrl
        val chosenTitle = library?.title?.ifBlank { spoken } ?: spoken
        val extras = buildList {
            if (library != null) addAll(library.extraTitles)
            if (normalizeTitle(spoken).isNotBlank() && normalizeTitle(spoken) != normalizeTitle(chosenTitle)) add(spoken)
        }
        return BookHit(
            title = chosenTitle,
            author = library?.author?.ifBlank { author } ?: author,
            genre = preferGenre(spokenGenre, library?.genre.orEmpty()),
            coverUrl = cover,
            volumeKey = library?.volumeKey,
            extraTitles = extras,
        )
    }

    fun findCover(title: String): String? {
        val query = title.trim()
        if (query.length < 2) return null
        steimatzky(query)?.let { return it }
        wikipedia(query)?.let { return it }
        openLibraryCover(query)?.let { return it }
        if (isLatinTitle(query)) itunes(query)?.let { return it }
        return null
    }

    fun pageTitle(url: String): String? {
        titleHintFromLink(url)?.let { if (it.length > 4 && it.any { ch -> ch == ' ' }) return it }
        return runCatching { openGraphTitle(url) }.getOrNull() ?: titleHintFromLink(url)
    }

    private fun steimatzky(query: String): String? {
        val html = get("https://www.steimatzky.co.il/catalogsearch/result/?q=${encode(query)}")
        for ((src, alt) in parseSteimatzkyPhotos(html)) {
            if (!steimatzkyAltMatches(query, alt)) continue
            val url = absoluteSteimatzky(src) ?: continue
            if (validateImage(url)) return url
        }
        return null
    }

    private fun wikipedia(query: String): String? {
        val search = get(
            "https://he.wikipedia.org/w/api.php?action=query&list=search&srsearch=${encode(query)}&srlimit=3&format=json",
            userAgent = WIKI_AGENT,
        )
        val hits = JSONObject(search).optJSONObject("query")?.optJSONArray("search") ?: return null
        for (index in 0 until hits.length()) {
            val page = hits.getJSONObject(index).optString("title")
            if (!wikipediaTitleAccepts(query, page)) continue
            val summary = get(
                "https://he.wikipedia.org/api/rest_v1/page/summary/${encode(page)}",
                userAgent = WIKI_AGENT,
            )
            val json = JSONObject(summary)
            val image = json.optJSONObject("originalimage")?.optString("source").orEmpty()
                .ifBlank { json.optJSONObject("thumbnail")?.optString("source").orEmpty() }
            val url = normalizeCoverUrl(image) ?: continue
            if (validateImage(url)) return url
        }
        return null
    }

    private fun openLibraryCover(query: String): String? {
        val docs = openLibrary(query, attempts = 2)
        val cover = docs.firstOrNull { !it.coverUrl.isNullOrBlank() }?.coverUrl ?: return null
        return if (validateImage(cover)) cover else null
    }

    private fun itunes(query: String): String? {
        val body = get("https://itunes.apple.com/search?term=${encode(query)}&media=ebook&limit=5")
        val results = JSONObject(body).optJSONArray("results") ?: return null
        for (index in 0 until results.length()) {
            val artwork = results.getJSONObject(index).optString("artworkUrl100")
            if (artwork.isBlank()) continue
            val url = upgradeItunesArtwork(normalizeCoverUrl(artwork) ?: artwork)
            if (validateImage(url)) return url
        }
        return null
    }

    private fun openLibrary(query: String, attempts: Int = 1): List<BookHit> {
        var last: Exception? = null
        var attempt = 0
        while (attempt < attempts) {
            try {
                val body = get("https://openlibrary.org/search.json?q=${encode(query)}&limit=5")
                val docs = JSONObject(body).optJSONArray("docs") ?: return emptyList()
                return buildList {
                    for (index in 0 until docs.length()) {
                        val doc = docs.getJSONObject(index)
                        val title = doc.optString("title").trim()
                        if (title.isBlank()) continue
                        val authors = doc.optJSONArray("author_name")
                        val author = if (authors == null || authors.length() == 0) "" else authors.optString(0)
                        val subjects = doc.optJSONArray("subject")
                        val genre = if (subjects == null || subjects.length() == 0) "" else subjects.optString(0)
                        add(
                            BookHit(
                                title = title,
                                author = author,
                                genre = genre,
                                coverUrl = openLibraryCoverUrl(doc.optInt("cover_i", 0)),
                                volumeKey = doc.optString("key").ifBlank { null }?.let { "ol:$it" },
                                extraTitles = emptyList(),
                            ),
                        )
                    }
                }
            } catch (error: Exception) {
                last = error
                val retry = error is SocketTimeoutException && attempt < attempts - 1
                if (!retry) break
            }
            attempt += 1
        }
        if (last != null && attempts == 1) throw last
        return emptyList()
    }

    private fun validateImage(url: String): Boolean {
        val connection = open(url, userAgent = APP_AGENT)
        return try {
            connection.requestMethod = "GET"
            val code = connection.responseCode
            val type = connection.contentType
            val length = connection.contentLengthLong
            val read = if (length > 2_048) 2_049 else connection.inputStream?.use { stream ->
                val buffer = ByteArray(2_400)
                stream.read(buffer).coerceAtLeast(0)
            } ?: 0
            imageLooksValid(code, type, read, length)
        } catch (_: Exception) {
            false
        } finally {
            connection.disconnect()
        }
    }

    private fun openGraphTitle(url: String): String? {
        val html = get(url, limit = 80_000)
        val patterns = listOf(
            Regex("""property=["']og:title["']\s+content=["']([^"']+)"""),
            Regex("""content=["']([^"']+)["']\s+property=["']og:title["']"""),
            Regex("""<title>([^<]{2,180})</title>""", RegexOption.IGNORE_CASE),
        )
        return patterns.firstNotNullOfOrNull { pattern ->
            pattern.find(html)?.groupValues?.get(1)?.trim()?.ifBlank { null }
        }
    }

    private fun get(url: String, limit: Int = 500_000, userAgent: String = APP_AGENT): String {
        val connection = open(url, userAgent)
        try {
            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val text = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
            if (code !in 200..299) error("lookup $code")
            return text.take(limit)
        } finally {
            connection.disconnect()
        }
    }

    private fun open(url: String, userAgent: String): HttpURLConnection =
        (URL(url).openConnection() as HttpURLConnection).apply {
            instanceFollowRedirects = true
            connectTimeout = 8_000
            readTimeout = 8_000
            setRequestProperty("User-Agent", userAgent)
            setRequestProperty("Accept", "application/json,text/html,image/*;q=0.8")
        }

    private fun absoluteSteimatzky(src: String): String? {
        val cleaned = src.trim()
        val absolute = when {
            cleaned.startsWith("//") -> "https:$cleaned"
            cleaned.startsWith("/") -> "https://www.steimatzky.co.il$cleaned"
            else -> cleaned
        }
        return normalizeCoverUrl(absolute)
    }

    private fun encode(value: String): String = URLEncoder.encode(value, "UTF-8").replace("+", "%20")

    private companion object {
        const val APP_AGENT = "Readar/1.0.2 (Android; com.galmerom.readar)"
        const val WIKI_AGENT = "Readar/1.0.2 (Android; com.galmerom.readar)"
    }
}
