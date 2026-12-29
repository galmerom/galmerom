package com.galmerom.botbekalut.domain

import java.net.URI
import java.security.MessageDigest

/** Folder name under Movies where downloaded videos are saved. */
const val VIDEO_DOWNLOAD_FOLDER = "בוט בקלות"

/**
 * `RELATIVE_PATH` for a downloaded video in `MediaStore.Video.Media`
 * (1.1.2): `Movies/בוט בקלות`. The video collection accepts only
 * `DCIM/` and `Movies/` paths (Downloads accepts only `Download/`,
 * which is why the old Downloads insert threw on Android 10+).
 */
fun videoDownloadRelativePath(): String = "Movies/$VIDEO_DOWNLOAD_FOLDER"

/** True when [relativePath] is a path the MediaStore video collection accepts. */
fun isValidVideoRelativePath(relativePath: String): Boolean {
    val normalized = relativePath.trim().trimStart('/')
    return normalized.startsWith("Movies/") || normalized == "Movies" ||
        normalized.startsWith("DCIM/") || normalized == "DCIM"
}

/** MIME type of a direct video URL by extension (mp4 by default). */
fun videoDownloadMimeType(url: String): String {
    val path = url.substringBefore('?').substringBefore('#').lowercase()
    return when {
        path.endsWith(".webm") -> "video/webm"
        path.endsWith(".m3u8") -> "application/vnd.apple.mpegurl"
        path.endsWith(".mov") -> "video/quicktime"
        path.endsWith(".3gp") -> "video/3gpp"
        else -> "video/mp4"
    }
}

/** Cache subdirectory (under cacheDir) holding videos prepared for sharing. */
const val SHARED_VIDEOS_DIR = "shared_videos"

/** How a video is shared (1.1.2). */
sealed class VideoSharePlan {
    /** A direct video file (or a saved local copy): share the file itself. */
    data class FileShare(val url: String, val mimeType: String, val cacheFileName: String) : VideoSharePlan()

    /** A YouTube / Vimeo / X / other video page: share the link as text. */
    data class LinkShare(val url: String) : VideoSharePlan()

    /** Nothing to share. */
    data object None : VideoSharePlan()
}

/**
 * Decides how to share [url]: a direct MP4/WebM/MOV file or a local
 * `file://` / `content://` copy is shared as a video file through the
 * FileProvider; a YouTube link (and any other non-file video page) is
 * shared as its URL in `text/plain`.
 */
fun videoSharePlan(url: String): VideoSharePlan {
    val clean = url.trim()
    if (clean.isEmpty()) return VideoSharePlan.None
    val local = clean.startsWith("file:") || clean.startsWith("content:")
    if (local || isDirectVideo(clean)) {
        return VideoSharePlan.FileShare(
            url = clean,
            mimeType = videoDownloadMimeType(clean),
            cacheFileName = sharedVideoCacheFileName(clean),
        )
    }
    return VideoSharePlan.LinkShare(clean)
}

/** True when [url] is a YouTube link (shared as text, never downloaded). */
fun isYoutubeShareLink(url: String): Boolean = youtubeVideoId(url) != null

/** Stable cache file name for the shared copy of [url]. */
fun sharedVideoCacheFileName(url: String): String {
    val digest = MessageDigest.getInstance("SHA-256")
        .digest(url.trim().toByteArray())
        .joinToString("") { "%02x".format(it) }
        .take(24)
    val path = url.substringBefore('?').substringBefore('#').lowercase()
    val ext = when {
        path.endsWith(".webm") -> ".webm"
        path.endsWith(".mov") -> ".mov"
        path.endsWith(".3gp") -> ".3gp"
        else -> ".mp4"
    }
    return "video_$digest$ext"
}

/** Local file path of a `file://` URL, or null when [url] is not one. */
fun localFilePathOf(url: String): String? {
    if (!url.startsWith("file:")) return null
    return runCatching { URI(url).path }.getOrNull()?.takeIf { it.isNotBlank() }
        ?: url.removePrefix("file://").takeIf { it.isNotBlank() }
}
