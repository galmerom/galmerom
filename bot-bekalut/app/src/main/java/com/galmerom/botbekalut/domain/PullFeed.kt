package com.galmerom.botbekalut.domain

data class PullUnreadResult(
    val mergedMessages: List<ChatMessage>,
    val pulledCount: Int,
    val clearedBefore: Map<String, Long>,
    val readCursors: Map<String, Long>,
)

/**
 * Merges [fetched] retention-window messages and pulls unread, non-deleted items into the feed
 * by lowering per-bot `clearedBefore` and `readCursors` (never raising either).
 */
fun applyPullUnreadFromDatabase(
    existingMessages: List<ChatMessage>,
    fetched: List<ChatMessage>,
    settings: AppSettings,
    now: Long,
): PullUnreadResult {
    val cutoff = now - MESSAGE_RETENTION_MS
    val kept = fetched.filter { it.publishedAt > cutoff && it.id.isNotBlank() }
    val merged = (existingMessages + kept)
        .associateBy { it.id }
        .values
        .sortedBy { it.displayAt() }
    val visibleNow = visibleMessages(
        messages = merged,
        clearedBefore = settings.clearedBefore,
        now = now,
        pulledBefore = settings.pulledBefore,
        locallyDeletedIds = settings.locallyDeletedMessageIds,
    )
    val visibleIds = visibleNow.map { it.id }.toSet()

    var clearedBefore = settings.clearedBefore
    var readCursors = settings.readCursors
    var pulledCount = 0

    kept
        .filter { message ->
            message.id !in settings.locallyDeletedMessageIds &&
                message.releasedForFeed(now, settings.pulledBefore) &&
                message.displayAt() > (settings.readCursors[message.botId] ?: 0L)
        }
        .groupBy { it.botId }
        .forEach { (botId, candidates) ->
            if (botId.isBlank() || candidates.isEmpty()) return@forEach
            val oldest = candidates.minOf { it.displayAt() }
            val target = (oldest - 1).coerceAtLeast(0L)
            val prevCleared = clearedBefore[botId] ?: 0L
            if (prevCleared == 0L || target < prevCleared) {
                clearedBefore = clearedBefore + (botId to target)
            }
            val prevRead = readCursors[botId] ?: 0L
            if (prevRead == 0L || target < prevRead) {
                readCursors = readCursors + (botId to target)
            }
            pulledCount += candidates.count { it.id !in visibleIds }
        }

    return PullUnreadResult(
        mergedMessages = merged,
        pulledCount = pulledCount,
        clearedBefore = clearedBefore,
        readCursors = readCursors,
    )
}

/**
 * After a normal 24h refresh, keeps unread messages the user pulled from the 24–48h window so they
 * stay in memory until read or locally deleted.
 */
fun mergeRetainedPulledMessages(
    refreshed: List<ChatMessage>,
    previous: List<ChatMessage>,
    settings: AppSettings,
    now: Long,
): List<ChatMessage> {
    val displayCutoff = now - DISPLAY_WINDOW_MS
    val retentionCutoff = now - MESSAGE_RETENTION_MS
    val retained = previous.filter { message ->
        message.publishedAt > retentionCutoff &&
            message.publishedAt <= displayCutoff &&
            message.id !in settings.locallyDeletedMessageIds &&
            message.displayAt() > (settings.readCursors[message.botId] ?: 0L)
    }
    if (retained.isEmpty()) return mergeFetchedMessages(refreshed)
    return mergeFetchedMessages(refreshed + retained)
}

/** Chooses which bot messages appear in the chat list (normal feed vs full-DB history mode). */
fun messagesForBotFeed(
    botId: String,
    allMessages: List<ChatMessage>,
    settings: AppSettings,
    databaseHistoryBotId: String?,
    sessionDeletedIds: Set<String>,
    now: Long = System.currentTimeMillis(),
): List<ChatMessage> {
    if (botId.isBlank()) return emptyList()
    val forBot = allMessages.filter { it.botId == botId }
    if (databaseHistoryBotId == botId) {
        return fullHistoryMessages(forBot, excludeIds = sessionDeletedIds)
    }
    return visibleMessages(
        messages = forBot,
        clearedBefore = settings.clearedBefore,
        now = now,
        pulledBefore = settings.pulledBefore,
        locallyDeletedIds = settings.locallyDeletedMessageIds,
    )
}