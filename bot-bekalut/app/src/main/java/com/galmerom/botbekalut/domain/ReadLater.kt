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

/** How long a «קריאה מאוחרת» entry lives after it was marked: 7 days. */
const val READ_LATER_EXPIRY_MS = 7L * 24 * 60 * 60 * 1000

private const val READ_LATER_DAY_MS = 24L * 60 * 60 * 1000

/**
 * True when an entry marked at [markedAt] has reached the 7-day expiry at [now]
 * (at or after exactly 7 days). Legacy entries with `markedAt <= 0` (written before
 * `markedAt` existed) never expire: there is no trustworthy mark time to count from,
 * so they stay until the user removes them. A future [markedAt] (clock skew) is not
 * expired either.
 */
fun isReadLaterExpired(markedAt: Long, now: Long): Boolean =
    markedAt > 0L && now - markedAt >= READ_LATER_EXPIRY_MS

fun isReadLaterExpired(entry: ReadLaterEntry, now: Long): Boolean =
    isReadLaterExpired(entry.markedAt, now)

/**
 * Drops entries that reached the 7-day expiry at [now]. Call this when the queue is
 * loaded (app start) before showing «קריאה מאוחרת» or hiding marked messages from
 * the main feed, so an expired message is neither listed nor hidden any more.
 * Legacy `markedAt <= 0` entries are kept (see [isReadLaterExpired]). The saved
 * anchor is cleared when the anchored entry expires, like [removeReadLater].
 */
fun pruneExpiredReadLater(state: ReadLaterState, now: Long): ReadLaterState {
    val kept = state.entries.filterNot { isReadLaterExpired(it, now) }
    if (kept.size == state.entries.size) return state
    val anchorGone = kept.none { it.message.id == state.anchorMessageId }
    return state.copy(
        entries = kept,
        anchorMessageId = if (anchorGone) "" else state.anchorMessageId,
        anchorOffset = if (anchorGone) 0 else state.anchorOffset,
    )
}

/**
 * Whole days left before the 7-day expiry, rounded up: a fresh entry has 7, an
 * entry in its last 24 hours has 1, and an expired entry has 0. Legacy
 * `markedAt <= 0` entries never expire, so they report the full 7; a future
 * [markedAt] is clamped to 7 as well.
 */
fun readLaterRemainingDays(markedAt: Long, now: Long): Int {
    if (markedAt <= 0L) return 7
    val remainingMs = markedAt + READ_LATER_EXPIRY_MS - now
    if (remainingMs <= 0L) return 0
    val days = (remainingMs + READ_LATER_DAY_MS - 1) / READ_LATER_DAY_MS
    return days.coerceIn(1L, 7L).toInt()
}

fun readLaterRemainingDays(entry: ReadLaterEntry, now: Long): Int =
    readLaterRemainingDays(entry.markedAt, now)

/** True on the entry's last day (the remaining-days tag is shown in red then). */
fun isReadLaterLastDay(markedAt: Long, now: Long): Boolean =
    readLaterRemainingDays(markedAt, now) == 1

fun isReadLaterLastDay(entry: ReadLaterEntry, now: Long): Boolean =
    isReadLaterLastDay(entry.markedAt, now)

/**
 * Remaining-days tag for «קריאה מאוחרת»: «נותרו N ימים», «נותר יום אחד» on the
 * last day, and «נותרו 0 ימים» once expired (before [pruneExpiredReadLater] ran).
 */
fun readLaterRemainingLabel(markedAt: Long, now: Long): String =
    when (val days = readLaterRemainingDays(markedAt, now)) {
        1 -> "נותר יום אחד"
        else -> "נותרו $days ימים"
    }

fun readLaterRemainingLabel(entry: ReadLaterEntry, now: Long): String =
    readLaterRemainingLabel(entry.markedAt, now)

/**
 * The main bot feed without the messages marked for «קריאה מאוחרת»: marking a
 * message hides its whole card from the feed immediately. Pure: order and the
 * messages themselves are untouched, and messages with a blank id are never
 * hidden. Prune expired entries first ([pruneExpiredReadLater]) so an expired
 * entry stops hiding its message.
 */
fun hideReadLaterFromFeed(messages: List<ChatMessage>, state: ReadLaterState): List<ChatMessage> {
    val markedIds = state.entries.map { it.message.id }.filter { it.isNotBlank() }.toSet()
    if (markedIds.isEmpty()) return messages
    return messages.filterNot { it.id.isNotBlank() && it.id in markedIds }
}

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
