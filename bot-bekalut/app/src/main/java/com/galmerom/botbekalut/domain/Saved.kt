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
)
