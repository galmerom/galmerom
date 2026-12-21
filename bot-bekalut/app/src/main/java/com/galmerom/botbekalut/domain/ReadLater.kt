package com.galmerom.botbekalut.domain

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * One «קריאה מאוחרת» entry. The whole message is snapshotted locally, so the queue
 * keeps working after the message leaves the 24-hour bot feed or the feed is cleared.
 * This state lives only on the device (see data/ReadLaterStore.kt); it is never
 * written to Firestore, unlike AppSettings which syncs to users/{uid}/settings.
 */
@Serializable
data class ReadLaterEntry(
    val message: ChatMessage,
    val markedAt: Long = 0L,
)

@Serializable
data class ReadLaterState(
    val entries: List<ReadLaterEntry> = emptyList(),
    /** Saved reading position in the combined feed. */
    val anchorMessageId: String = "",
    val anchorOffset: Int = 0,
)

fun ReadLaterState.isReadLaterMarked(messageId: String): Boolean =
    messageId.isNotBlank() && entries.any { it.message.id == messageId }

fun ReadLaterState.readLaterIds(): Set<String> = entries.map { it.message.id }.toSet()

/** Marks [message] for reading later, or removes the mark when it is already marked. */
fun toggleReadLater(state: ReadLaterState, message: ChatMessage, now: Long): ReadLaterState =
    if (state.isReadLaterMarked(message.id)) {
        removeReadLater(state, message.id)
    } else if (message.id.isBlank()) {
        state
    } else {
        state.copy(entries = state.entries + ReadLaterEntry(message, markedAt = now))
    }

/**
 * Removes one entry permanently. Also used when the same message is deleted from its
 * bot feed: deleting a message there removes its read-later entry too, so a deleted
 * message never resurfaces in «קריאה מאוחרת». Deleting from the read-later feed
 * itself only calls this, never the bot-feed local delete.
 */
fun removeReadLater(state: ReadLaterState, messageId: String): ReadLaterState {
    if (!state.isReadLaterMarked(messageId)) return state
    return state.copy(
        entries = state.entries.filterNot { it.message.id == messageId },
        anchorMessageId = if (state.anchorMessageId == messageId) "" else state.anchorMessageId,
        anchorOffset = if (state.anchorMessageId == messageId) 0 else state.anchorOffset,
    )
}

fun clearReadLater(): ReadLaterState = ReadLaterState()

fun withReadLaterAnchor(state: ReadLaterState, messageId: String, offset: Int): ReadLaterState =
    state.copy(anchorMessageId = messageId, anchorOffset = offset.coerceAtLeast(0))

/**
 * All marked messages from all bots as one feed, oldest first like a bot feed,
 * with the temporary broadcast header stripped. Bot names are not shown by the
 * read-later screen; routine headers are suppressed there as well.
 */
fun readLaterMessages(state: ReadLaterState): List<ChatMessage> =
    state.entries
        .map { entry ->
            val stripped = stripBroadcastHeader(entry.message.content)
            val message = if (stripped == entry.message.content) {
                entry.message
            } else {
                entry.message.copy(content = stripped)
            }
            message to entry.markedAt
        }
        .sortedWith(
            compareBy<Pair<ChatMessage, Long>> { it.first.displayAt() }
                .thenBy { it.first.publishedAt }
                .thenBy { it.second },
        )
        .map { it.first }

private val readLaterJson = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
    isLenient = true
}

fun encodeReadLaterState(state: ReadLaterState): String =
    readLaterJson.encodeToString(ReadLaterState.serializer(), state)

fun decodeReadLaterState(raw: String?): ReadLaterState {
    if (raw.isNullOrBlank()) return ReadLaterState()
    return runCatching {
        readLaterJson.decodeFromString(ReadLaterState.serializer(), raw)
    }.getOrDefault(ReadLaterState())
}
