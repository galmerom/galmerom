package com.galmerom.botbekalut.domain

import kotlinx.serialization.Serializable

@Serializable
data class ChatImage(
    val url: String = "",
    val alt: String = "",
)

@Serializable
data class ChatVideo(
    val url: String = "",
    val driveId: String = "",
    val pageUrl: String = "",
    val thumbUrl: String = "",
    val name: String = "",
)

@Serializable
data class ChatMessage(
    val id: String = "",
    val botId: String = "",
    val botName: String = "",
    val botColor: String? = null,
    val routineId: String = "",
    val routineName: String = "",
    val publishedAt: Long = 0L,
    val content: String = "",
    val images: List<ChatImage> = emptyList(),
    /** Firestore `videos`. Empty on older documents; a direct `video_url` is mirrored into one item. */
    val videos: List<ChatVideo> = emptyList(),
    val sourceMessageId: String? = null,
    /** Firestore `video_url`. A link only (YouTube, X, or another https URL). */
    val videoUrl: String? = null,
    /** Firestore `publish_at`. Null means show immediately. */
    val publishAt: Long? = null,
    /** Firestore `group_id`. Parts of one long message share this. */
    val groupId: String? = null,
    /** Firestore `part_index`, 1-based when [partCount] is set. */
    val partIndex: Int? = null,
    /** Firestore `part_count`. */
    val partCount: Int? = null,
    /** Firestore `weather`. Null on older documents. */
    val weather: WeatherCard? = null,
    /** Firestore `extended_body`. Optional hidden expansion markdown. */
    val extendedBody: String? = null,
    /** Firestore `owner`. Null/blank = Gal; `rina` / mother's email = Rina. */
    val owner: String? = null,
)

@Serializable
data class WeatherNow(
    val temp: Double? = null,
    val feels: Double? = null,
    val humidity: Int? = null,
    val windKmh: Double? = null,
    val code: Int? = null,
)

@Serializable
data class WeatherDay(
    val max: Double? = null,
    val min: Double? = null,
    val rainPct: Int? = null,
)

@Serializable
data class WeatherDayForecast(
    val date: String = "",
    val code: Int? = null,
    val max: Double? = null,
    val min: Double? = null,
    val rainPct: Int? = null,
    /** Firestore `days[].hours`. Empty on older documents. */
    val hours: List<WeatherHour> = emptyList(),
)

@Serializable
data class WeatherHour(
    val h: Int = 0,
    val code: Int? = null,
    val temp: Double? = null,
    val rainPct: Int? = null,
    /** Firestore `mm`. Rain amount in millimetres. Null when the publisher omitted it. */
    val mm: Double? = null,
)

@Serializable
data class WeatherCard(
    val place: String = "",
    val now: WeatherNow = WeatherNow(),
    val day: WeatherDay = WeatherDay(),
    val hours: List<WeatherHour> = emptyList(),
    val days: List<WeatherDayForecast> = emptyList(),
)

@Serializable
data class PageEntry(
    val canvasId: String = "",
    val title: String = "",
    val description: String = "",
    val url: String = "",
    val botId: String = "",
    val botName: String = "",
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L,
    val owner: String? = null,
)

/** How far back the feed looks on a normal open. */
const val DISPLAY_WINDOW_MS = 24L * 60 * 60 * 1000

/**
 * How long bots keep `messages` documents before deleting them on the next publish.
 * This is not a Firestore TTL. «משוך הכל» / retention fetches read this far back.
 */
const val MESSAGE_RETENTION_MS = 48L * 60 * 60 * 1000

fun inDisplayWindow(publishedAt: Long, now: Long): Boolean = publishedAt > now - DISPLAY_WINDOW_MS

/** Time used to order the feed. A missing `publish_at` falls back to `publishedAt`. */
fun ChatMessage.displayAt(): Long = publishAt ?: publishedAt

/** Missing `publish_at` is visible immediately. */
fun ChatMessage.isReleased(now: Long): Boolean = publishAt == null || publishAt <= now

/** Dedupes by id / sourceMessageId and orders by display time, without a time window filter. */
fun mergeFetchedMessages(messages: List<ChatMessage>): List<ChatMessage> {
    val kept = LinkedHashMap<String, ChatMessage>()
    messages.sortedBy { it.displayAt() }.forEach { message ->
        if (message.id.isBlank() || message.botId.isBlank()) return@forEach
        val key = message.sourceMessageId?.takeIf { it.isNotBlank() }?.let { "src:$it" } ?: "id:${message.id}"
        kept[key] = message
    }
    return kept.values.sortedBy { it.displayAt() }
}

fun prepareMessages(
    messages: List<ChatMessage>,
    now: Long,
    windowMs: Long = DISPLAY_WINDOW_MS,
): List<ChatMessage> {
    val kept = LinkedHashMap<String, ChatMessage>()
    messages.sortedBy { it.displayAt() }.forEach { message ->
        if (message.publishedAt <= now - windowMs) return@forEach
        if (message.id.isBlank() || message.botId.isBlank()) return@forEach
        val key = message.sourceMessageId?.takeIf { it.isNotBlank() }?.let { "src:$it" } ?: "id:${message.id}"
        kept[key] = message
    }
    return kept.values.sortedBy { it.displayAt() }
}

/** Disk cache: 24h window plus unread messages pulled from the 24–48h retention band. */
fun prepareMessagesForCache(
    messages: List<ChatMessage>,
    settings: AppSettings,
    now: Long,
): List<ChatMessage> {
    val displayCutoff = now - DISPLAY_WINDOW_MS
    val retentionCutoff = now - MESSAGE_RETENTION_MS
    val kept = LinkedHashMap<String, ChatMessage>()
    messages.sortedBy { it.displayAt() }.forEach { message ->
        if (message.id.isBlank() || message.botId.isBlank()) return@forEach
        val inDisplayWindow = message.publishedAt > displayCutoff
        val retainedPull =
            message.publishedAt > retentionCutoff &&
                message.publishedAt <= displayCutoff &&
                message.id !in settings.locallyDeletedMessageIds &&
                message.displayAt() > (settings.readCursors[message.botId] ?: 0L)
        if (!inDisplayWindow && !retainedPull) return@forEach
        val key = message.sourceMessageId?.takeIf { it.isNotBlank() }?.let { "src:$it" } ?: "id:${message.id}"
        kept[key] = message
    }
    return kept.values.sortedBy { it.displayAt() }
}

/** True when an FCM `publish_at` value (epoch millis or ISO-8601) is still in the future. */
fun isPublishAtInFuture(raw: String?, now: Long): Boolean {
    if (raw.isNullOrBlank()) return false
    val millis = raw.toLongOrNull()
        ?: runCatching { java.time.Instant.parse(raw).toEpochMilli() }.getOrNull()
        ?: return false
    return millis > now
}

private val BROADCAST_CLOCK_LINE = Regex("^\\s*\uD83D\uDD50\\uFE0F?\\s*\\d{1,2}:\\d{2}\\s*$")

private fun isRuleLine(line: String): Boolean {
    val trimmed = line.trim()
    return trimmed.isNotEmpty() && trimmed.all { it == '\u2501' }
}

/**
 * Removes the temporary header some bots put before content: lines made only of the heavy
 * horizontal rule character, then an optional clock line like "\uD83D\uDD50 21:05".
 * The app draws its own divider and broadcast time instead.
 */
fun stripBroadcastHeader(content: String): String {
    val lines = content.split("\n")
    var index = 0
    while (index < lines.size && lines[index].isBlank()) index++
    if (index >= lines.size || !isRuleLine(lines[index])) return content
    while (index < lines.size && isRuleLine(lines[index])) index++
    var next = index
    while (next < lines.size && lines[next].isBlank()) next++
    if (next < lines.size && BROADCAST_CLOCK_LINE.matches(lines[next])) index = next + 1
    return lines.drop(index).dropWhile { it.isBlank() }.joinToString("\n")
}

/**
 * Due on the clock, or created at or before a «שחרר הודעות עתידיות» press.
 * [ChatMessage.publishedAt] is the creation time, so a part written after the press stays on its schedule.
 */
fun ChatMessage.releasedForFeed(now: Long, pulledBefore: Long): Boolean =
    isReleased(now) || publishedAt <= pulledBefore

/**
 * Latest [ChatMessage.displayAt] among messages of [botId] that are released at [now],
 * including parts a pull already released. «נקה» stores this. A later split part that was not
 * pulled and is not due yet is left out, so it can still appear.
 */
fun releasedClearCursor(
    messages: List<ChatMessage>,
    botId: String,
    now: Long,
    pulledBefore: Long = 0L,
): Long? =
    messages.filter { it.botId == botId && it.releasedForFeed(now, pulledBefore) }.maxOfOrNull { it.displayAt() }

/**
 * Hides messages the user cleared on this phone (`displayAt` at or before the cursor), hides parts
 * that are not yet due and were created after [pulledBefore], strips the temporary bot header,
 * and orders by [ChatMessage.displayAt]. Comparing `displayAt` (not `publishedAt`) keeps a later
 * split part visible: parts share a creation time, and part 2/3 carry a later `publish_at`.
 */
fun visibleMessages(
    messages: List<ChatMessage>,
    clearedBefore: Map<String, Long>,
    now: Long = System.currentTimeMillis(),
    pulledBefore: Long = 0L,
    hideLocallyDeleted: Boolean = true,
    locallyDeletedIds: Set<String> = emptySet(),
): List<ChatMessage> =
    messages
        .filter { message ->
            message.displayAt() > (clearedBefore[message.botId] ?: 0L) &&
                message.releasedForFeed(now, pulledBefore) &&
                (!hideLocallyDeleted || message.id !in locallyDeletedIds)
        }
        .map { message ->
            val stripped = stripBroadcastHeader(message.content)
            if (stripped == message.content) message else message.copy(content = stripped)
        }
        .sortedBy { it.displayAt() }

/** All database messages for full-history view: no cleared/local-delete filtering; still strips bot headers. */
fun fullHistoryMessages(
    messages: List<ChatMessage>,
    excludeIds: Set<String> = emptySet(),
): List<ChatMessage> =
    messages
        .filter { it.id.isNotBlank() && it.id !in excludeIds }
        .map { message ->
            val stripped = stripBroadcastHeader(message.content)
            if (stripped == message.content) message else message.copy(content = stripped)
        }
        .sortedBy { it.displayAt() }
