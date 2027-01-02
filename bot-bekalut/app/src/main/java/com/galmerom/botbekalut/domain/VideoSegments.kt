package com.galmerom.botbekalut.domain

sealed interface VideoSegment {
    data class Text(val markdown: String) : VideoSegment
    /** Zero-based index into [ChatMessage.videos]. [posterImageIndex] is into [ChatMessage.images]. */
    data class Video(val index: Int, val posterImageIndex: Int? = null) : VideoSegment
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
    val merged = mergePosterImages(out)
    for (index in 0 until videoCount) {
        if (index !in usedVideos) merged += VideoSegment.Video(index)
    }
    return merged
}

/** An image on the line just before a video is that video's poster, not a separate picture. */
private fun mergePosterImages(segments: List<VideoSegment>): MutableList<VideoSegment> {
    val merged = mutableListOf<VideoSegment>()
    var index = 0
    while (index < segments.size) {
        val segment = segments[index]
        if (segment is VideoSegment.Image) {
            var next = index + 1
            while (next < segments.size && segments[next].isBlankText()) next++
            val video = segments.getOrNull(next) as? VideoSegment.Video
            if (video != null) {
                merged += video.copy(posterImageIndex = segment.index)
                index = next + 1
                continue
            }
        }
        merged += segment
        index++
    }
    return merged
}

private fun VideoSegment.isBlankText(): Boolean =
    this is VideoSegment.Text && markdown.isBlank()

/** Marker lines removed so copy and «שמור» keep the visible text only. */
fun stripVideoMarkers(content: String): String =
    content.replace("\r\n", "\n").replace('\r', '\n')
        .lineSequence()
        .filterNot {
            videoMarker.matches(it) || imageMarker.matches(it) ||
                it.trim() == EXPANDED_OPEN_MARKER
        }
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
