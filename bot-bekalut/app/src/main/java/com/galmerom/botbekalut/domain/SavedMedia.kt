package com.galmerom.botbekalut.domain

import java.security.MessageDigest

enum class SavedType(val wire: String) {
    TEXT("text"),
    IMAGE("image"),
    VIDEO("video"),
    ;

    companion object {
        fun fromWire(raw: String?): SavedType = when (raw?.lowercase()) {
            IMAGE.wire -> IMAGE
            VIDEO.wire -> VIDEO
            else -> TEXT
        }
    }
}

/** Firestore `type` field; missing means text (old documents). */
fun parseSavedType(raw: String?): SavedType = SavedType.fromWire(raw)

fun defaultSnippetForType(type: SavedType): String = when (type) {
    SavedType.TEXT -> ""
    SavedType.IMAGE -> "תמונה"
    SavedType.VIDEO -> "סרטון"
}

fun generateSavedMediaFileName(type: SavedType, messageId: String, url: String): String {
    val digest = MessageDigest.getInstance("SHA-256")
        .digest("$messageId\n$url".toByteArray())
        .joinToString("") { "%02x".format(it) }
        .take(16)
    val ext = extensionForSavedMedia(type, url)
    val prefix = when (type) {
        SavedType.IMAGE -> "img"
        SavedType.VIDEO -> "vid"
        SavedType.TEXT -> "txt"
    }
    return "${prefix}_$digest$ext"
}

fun extensionForSavedMedia(type: SavedType, url: String): String {
    val path = url.substringBefore('?').substringBefore('#').lowercase()
    when (type) {
        SavedType.IMAGE -> {
            return when {
                path.endsWith(".png") -> ".png"
                path.endsWith(".webp") -> ".webp"
                path.endsWith(".gif") -> ".gif"
                path.endsWith(".jpeg") -> ".jpeg"
                path.endsWith(".jpg") -> ".jpg"
                else -> ".jpg"
            }
        }
        SavedType.VIDEO -> {
            return when {
                path.endsWith(".webm") -> ".webm"
                path.endsWith(".m3u8") -> ".m3u8"
                path.endsWith(".mov") -> ".mov"
                path.endsWith(".mp4") -> ".mp4"
                else -> ".mp4"
            }
        }
        SavedType.TEXT -> return ""
    }
}

fun mimeForSavedMedia(type: SavedType, url: String): String = when (type) {
    SavedType.IMAGE -> {
        val path = url.substringBefore('?').substringBefore('#').lowercase()
        when {
            path.endsWith(".png") -> "image/png"
            path.endsWith(".webp") -> "image/webp"
            path.endsWith(".gif") -> "image/gif"
            else -> "image/jpeg"
        }
    }
    SavedType.VIDEO -> {
        val path = url.substringBefore('?').substringBefore('#').lowercase()
        when {
            path.endsWith(".webm") -> "video/webm"
            path.endsWith(".m3u8") -> "application/vnd.apple.mpegurl"
            path.endsWith(".mov") -> "video/quicktime"
            else -> "video/mp4"
        }
    }
    SavedType.TEXT -> "text/plain"
}

/** Direct file URLs can be saved to שמורים; page links (YouTube, etc.) cannot. */
fun canSaveVideoUrlToSaved(url: String): Boolean = url.isNotBlank() && isDirectVideo(url)