package com.galmerom.readar.data

import com.galmerom.readar.domain.normalizeTitle
import com.galmerom.readar.domain.preferGenre
import com.galmerom.readar.domain.titleHintFromLink
import java.net.HttpURLConnection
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
        val google = runCatching { googleBooks(trimmed) }.getOrDefault(emptyList())
        if (google.isNotEmpty()) return google
        return runCatching { openLibrary(trimmed) }.getOrDefault(emptyList())
    }

    fun enrich(title: String, author: String, spokenGenre: String): BookHit? {
        val query = listOf(title, author).filter { it.isNotBlank() }.joinToString(" ")
        val hit = search(query).firstOrNull() ?: return null
        val extras = buildList {
            addAll(hit.extraTitles)
            if (normalizeTitle(title).isNotBlank() && normalizeTitle(title) != normalizeTitle(hit.title)) add(title)
        }
        return hit.copy(genre = preferGenre(spokenGenre, hit.genre), extraTitles = extras)
    }

    fun pageTitle(url: String): String? {
        titleHintFromLink(url)?.let { if (it.length > 4 && it.any { ch -> ch == ' ' }) return it }
        return runCatching { openGraphTitle(url) }.getOrNull() ?: titleHintFromLink(url)
    }

    private fun googleBooks(query: String): List<BookHit> {
        val encoded = URLEncoder.encode(query, "UTF-8")
        val body = get("https://www.googleapis.com/books/v1/volumes?q=$encoded&maxResults=5&printType=books")
        val items = JSONObject(body).optJSONArray("items") ?: return emptyList()
        return buildList {
            for (index in 0 until items.length()) {
                val volume = items.getJSONObject(index)
                val info = volume.optJSONObject("volumeInfo") ?: continue
                val title = info.optString("title").trim()
                if (title.isBlank()) continue
                val authors = info.optJSONArray("authors")
                val author = if (authors == null || authors.length() == 0) "" else authors.optString(0)
                val categories = info.optJSONArray("categories")
                val genre = if (categories == null || categories.length() == 0) {
                    ""
                } else {
                    categories.optString(0).substringAfterLast("/").trim()
                }
                val images = info.optJSONObject("imageLinks")
                val cover = https(images?.optString("thumbnail").orEmpty().ifBlank {
                    images?.optString("smallThumbnail").orEmpty()
                })
                val subtitle = info.optString("subtitle").trim()
                add(
                    BookHit(
                        title = title,
                        author = author,
                        genre = genre,
                        coverUrl = cover,
                        volumeKey = volume.optString("id").ifBlank { null }?.let { "g:$it" },
                        extraTitles = listOfNotNull(subtitle.ifBlank { null }),
                    ),
                )
            }
        }
    }

    private fun openLibrary(query: String): List<BookHit> {
        val encoded = URLEncoder.encode(query, "UTF-8")
        val body = get("https://openlibrary.org/search.json?q=$encoded&limit=5")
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
                val cover = doc.optInt("cover_i", 0).takeIf { it > 0 }?.let {
                    "https://covers.openlibrary.org/b/id/$it-L.jpg"
                }
                add(
                    BookHit(
                        title = title,
                        author = author,
                        genre = genre,
                        coverUrl = cover,
                        volumeKey = doc.optString("key").ifBlank { null }?.let { "ol:$it" },
                        extraTitles = emptyList(),
                    ),
                )
            }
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

    private fun get(url: String, limit: Int = 400_000): String {
        val connection = (URL(url).openConnection() as HttpURLConnection).apply {
            instanceFollowRedirects = true
            connectTimeout = 8_000
            readTimeout = 8_000
            setRequestProperty("User-Agent", "Readar/1.0 (com.galmerom.readar)")
            setRequestProperty("Accept", "application/json,text/html;q=0.8")
        }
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

    private fun https(url: String): String? {
        val trimmed = url.trim()
        if (trimmed.isBlank()) return null
        return trimmed.replace("http://", "https://").replace("&edge=curl", "").replace("zoom=1", "zoom=2")
    }
}
