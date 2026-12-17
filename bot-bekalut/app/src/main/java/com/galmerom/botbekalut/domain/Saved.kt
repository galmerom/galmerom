package com.galmerom.botbekalut.domain

/** One row in the Firestore `saved` collection. There is no TTL. */
data class SavedSnippet(
    val id: String,
    val snippet: String,
    val botId: String,
    val botName: String,
    val savedAt: Long,
    val publishedAt: Long,
    val messageId: String,
    val type: SavedType = SavedType.TEXT,
    val mediaUrl: String? = null,
    val localFileName: String? = null,
    val mime: String? = null,
    val owner: String? = null,
)