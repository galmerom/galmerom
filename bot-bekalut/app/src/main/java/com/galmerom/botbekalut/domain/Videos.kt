package com.galmerom.botbekalut.domain

import java.net.URI
import java.net.URLDecoder
import java.nio.charset.StandardCharsets

/** YouTube watch id, or null when [url] is not a YouTube link we can thumbnail. */
fun youtubeVideoId(url: String): String? {
    val uri = runCatching { URI(url.trim()) }.getOrNull() ?: return null
    val host = uri.host?.lowercase()?.removePrefix("www.") ?: return null
    val path = uri.path.orEmpty()
    val id = when {
        host == "youtu.be" -> path.trim('/').substringBefore('/').substringBefore('?')
        host == "youtube.com" || host == "m.youtube.com" || host == "music.youtube.com" ||
            host.endsWith(".youtube.com") -> when {
            path.startsWith("/watch") -> queryParam(uri.rawQuery, "v")
            path.startsWith("/shorts/") -> path.removePrefix("/shorts/").substringBefore('/')
            path.startsWith("/embed/") -> path.removePrefix("/embed/").substringBefore('/')
            path.startsWith("/live/") -> path.removePrefix("/live/").substringBefore('/')
            else -> null
        }
        else -> null
    }
    val cleaned = id?.substringBefore('?')?.substringBefore('&')?.trim().orEmpty()
    return cleaned.takeIf { it.isNotEmpty() && it.length <= 64 && it.none { char -> char.isWhitespace() } }
}

fun youtubeThumbnailUrl(videoId: String): String = "https://img.youtube.com/vi/$videoId/hqdefault.jpg"

private fun queryParam(query: String?, key: String): String? {
    if (query.isNullOrBlank()) return null
    return query.split('&').firstNotNullOfOrNull { part ->
        val pieces = part.split('=', limit = 2)
        if (pieces[0] == key) {
            URLDecoder.decode(pieces.getOrElse(1) { "" }, StandardCharsets.UTF_8)
        } else {
            null
        }
    }
}
