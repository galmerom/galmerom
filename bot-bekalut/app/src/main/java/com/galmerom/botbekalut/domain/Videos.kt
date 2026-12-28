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

/**
 * Thumbnail image URL for a video preview card, or null when there is none.
 * An explicit [thumbUrl] (for example the Firestore `thumb_url` of an X post)
 * wins; otherwise a YouTube link falls back to its YouTube thumbnail.
 */
fun resolveVideoPreviewThumbUrl(url: String, thumbUrl: String): String? {
    val explicit = thumbUrl.trim()
    if (explicit.isNotEmpty()) return explicit
    val videoId = youtubeVideoId(url) ?: return null
    return youtubeThumbnailUrl(videoId)
}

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

/**
 * Width/height ratio for the inline video frame.
 *
 * Landscape and square-ish videos keep the classic 16:9 frame (the player fits the
 * whole picture inside it, with black bars if needed). Portrait videos get a taller
 * frame matching their own ratio, capped so the frame height is at most
 * [maxHeightToWidth] times its width (the caller derives that from about 60% of the
 * screen height). Unknown or invalid sizes fall back to 16:9.
 */
fun inlineVideoFrameRatio(
    videoWidth: Int,
    videoHeight: Int,
    maxHeightToWidth: Float,
    pixelWidthHeightRatio: Float = 1f,
    rotationDegrees: Int = 0,
): Float {
    val landscape = 16f / 9f
    if (videoWidth <= 0 || videoHeight <= 0) return landscape
    if (!pixelWidthHeightRatio.isFinite() || pixelWidthHeightRatio <= 0f) return landscape
    var width = videoWidth * pixelWidthHeightRatio
    var height = videoHeight.toFloat()
    val rotation = ((rotationDegrees % 360) + 360) % 360
    if (rotation == 90 || rotation == 270) {
        val swap = width
        width = height
        height = swap
    }
    if (width <= 0f || height <= 0f) return landscape
    val ratio = width / height
    if (ratio >= 1f) return landscape
    val cap = if (maxHeightToWidth.isFinite() && maxHeightToWidth > 0f) maxHeightToWidth else 1.4f
    return maxOf(ratio, 1f / cap)
}

/** Embed URL of a YouTube video id, autoplaying inline (1.0.22). */
fun youtubeEmbedUrlForId(videoId: String): String =
    "https://www.youtube.com/embed/$videoId?autoplay=1&playsinline=1&rel=0"

/** Embed URL for a YouTube link, or null when [url] is not a YouTube link. */
fun youtubeEmbedUrl(url: String): String? =
    youtubeVideoId(url)?.let { youtubeEmbedUrlForId(it) }

/** True when tapping this preview should play inline instead of leaving the app. */
fun shouldPlayYoutubeInline(url: String): Boolean = youtubeVideoId(url) != null

/**
 * Minimal page hosting the embed iframe. Loaded with a `https://www.youtube.com`
 * base URL so the embed gets a YouTube referrer and is not rejected.
 */
fun youtubeEmbedHtml(videoId: String): String =
    "<!DOCTYPE html><html><head><meta name=\"viewport\" " +
        "content=\"width=device-width, initial-scale=1\"></head>" +
        "<body style=\"margin:0;background:#000\">" +
        "<iframe src=\"" + youtubeEmbedUrlForId(videoId) + "\" " +
        "style=\"width:100%;height:100%;border:0;position:absolute;inset:0\" " +
        "allow=\"autoplay; encrypted-media; picture-in-picture; fullscreen\" " +
        "allowfullscreen></iframe></body></html>"
