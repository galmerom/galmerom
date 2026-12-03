package com.galmerom.botbekalut.domain

sealed interface VideoSegment {
    data class Text(val markdown: String) : VideoSegment
    /** Zero-based index into [ChatMessage.videos]. */
    data class Video(val index: Int) : VideoSegment
    /** Zero-based index into [ChatMessage.images]. */
    data class Image(val index: Int) : VideoSegment
}

private val videoMarker = Regex("""^\s*<!--VIDEO:(\d+)-->\s*$""")
private val imageMarker = Regex("""^\s*<!--IMG:(\d+)-->\s*$""")

/**
 * Splits message markdown on lines that are exactly `<!--VIDEO:n-->` or `<!--IMG:n-->` (1-based).
 * Out-of-range markers of either kind are dropped. Videos that never appear are appended, in order.
 * Images that never appear are not appended; the chat screen still draws those after the text.
 */
fun splitByVideoMarkers(content: String, videoCount: Int, imageCount: Int = 0): List<VideoSegment> {
    val lines = content.replace("\r\n", "\n").replace('\r', '\n').split('\n')
    val out = mutableListOf<VideoSegment>()
    val buffer = mutableListOf<String>()
    val usedVideos = mutableSetOf<Int>()
    fun flush() {
        if (buffer.isNotEmpty()) {
            out += VideoSegment.Text(buffer.joinToString("\n"))
            buffer.clear()
        }
    }
    for (line in lines) {
        val videoMatch = videoMarker.matchEntire(line)
        val imageMatch = imageMarker.matchEntire(line)
        val videoIndex = videoMatch?.groupValues?.getOrNull(1)?.toIntOrNull()?.minus(1)
        val imageIndex = imageMatch?.groupValues?.getOrNull(1)?.toIntOrNull()?.minus(1)
        when {
            videoMatch != null && videoIndex != null && videoIndex in 0 until videoCount -> {
                flush()
                out += VideoSegment.Video(videoIndex)
                usedVideos += videoIndex
            }
            imageMatch != null && imageIndex != null && imageIndex in 0 until imageCount -> {
                flush()
                out += VideoSegment.Image(imageIndex)
            }
            videoMatch != null || imageMatch != null -> {
                // Drop a marker that does not point at a video or image, but keep the break.
                flush()
            }
            else -> buffer += line
        }
    }
    flush()
    for (index in 0 until videoCount) {
        if (index !in usedVideos) out += VideoSegment.Video(index)
    }
    return out
}

/** Marker lines removed so copy and «שמור» keep the visible text only. */
fun stripVideoMarkers(content: String): String =
    content.replace("\r\n", "\n").replace('\r', '\n')
        .lineSequence()
        .filterNot { videoMarker.matches(it) || imageMarker.matches(it) }
        .joinToString("\n")

/** Direct file the in-app player can open. Page links (YouTube, X) are not direct. */
fun isDirectVideo(url: String): Boolean {
    val path = url.trim().substringBefore('?').substringBefore('#').lowercase()
    return path.endsWith(".mp4") || path.endsWith(".webm") || path.endsWith(".m3u8") || path.endsWith(".mov")
}

fun displayName(video: ChatVideo): String {
    val named = video.name.trim()
    if (named.isNotEmpty()) return named
    val file = video.url.substringBefore('?').substringBefore('#').substringAfterLast('/').trim()
    return file.ifBlank { "video.mp4" }
}
