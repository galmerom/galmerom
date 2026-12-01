package com.galmerom.botbekalut.domain

sealed interface VideoSegment {
    data class Text(val markdown: String) : VideoSegment
    /** Zero-based index into [ChatMessage.videos]. */
    data class Video(val index: Int) : VideoSegment
}

private val videoMarker = Regex("""^\s*<!--VIDEO:(\d+)-->\s*$""")

/**
 * Splits message markdown on lines that are exactly `<!--VIDEO:n-->` (1-based).
 * Out-of-range markers are dropped. Videos that never appear are appended, in order.
 */
fun splitByVideoMarkers(content: String, videoCount: Int): List<VideoSegment> {
    val lines = content.replace("\r\n", "\n").replace('\r', '\n').split('\n')
    val out = mutableListOf<VideoSegment>()
    val buffer = mutableListOf<String>()
    val used = mutableSetOf<Int>()
    fun flush() {
        if (buffer.isNotEmpty()) {
            out += VideoSegment.Text(buffer.joinToString("\n"))
            buffer.clear()
        }
    }
    for (line in lines) {
        val match = videoMarker.matchEntire(line)
        val number = match?.groupValues?.getOrNull(1)?.toIntOrNull()
        val index = number?.minus(1)
        if (match != null && index != null && index in 0 until videoCount) {
            flush()
            out += VideoSegment.Video(index)
            used += index
        } else if (match != null) {
            // Ignore a marker that does not point at a video.
        } else {
            buffer += line
        }
    }
    flush()
    for (index in 0 until videoCount) {
        if (index !in used) out += VideoSegment.Video(index)
    }
    return out
}

/** Marker lines removed so copy and «שמור» keep the visible text only. */
fun stripVideoMarkers(content: String): String =
    content.replace("\r\n", "\n").replace('\r', '\n')
        .lineSequence()
        .filterNot { videoMarker.matches(it) }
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
