package com.galmerom.botbekalut.domain

/** The single set of messages shown in the normal feed, used for cards, badges and bot switching. */
fun displayedFeedMessages(
    messages: List<ChatMessage>,
    settings: AppSettings,
    readLaterIds: Set<String>,
    now: Long,
    pulledOlderIds: Set<String> = emptySet(),
): List<ChatMessage> =
    visibleMessages(
        messages = messages.filter { message ->
            message.botId.isNotBlank() &&
                message.id !in readLaterIds &&
                message.id !in settings.movedToReadLaterMessageIds &&
                (
                    inDisplayWindow(message.publishedAt, now) ||
                        (message.id in pulledOlderIds && message.publishedAt > now - MESSAGE_RETENTION_MS)
                    )
        },
        clearedBefore = settings.clearedBefore,
        now = now,
        pulledBefore = settings.pulledBefore,
        locallyDeletedIds = settings.locallyDeletedMessageIds,
    )

fun displayedBotMessages(
    botId: String,
    displayed: List<ChatMessage>,
    allMessages: List<ChatMessage>,
    databaseHistoryBotId: String?,
    sessionDeletedIds: Set<String>,
): List<ChatMessage> =
    if (databaseHistoryBotId == botId) {
        fullHistoryMessages(allMessages.filter { it.botId == botId }, excludeIds = sessionDeletedIds)
    } else {
        displayed.filter { it.botId == botId }
    }

fun displayedBotButtons(
    displayed: List<ChatMessage>,
    allMessages: List<ChatMessage>,
    settings: AppSettings,
    databaseHistoryBotId: String?,
    sessionDeletedIds: Set<String>,
    now: Long,
): List<BotButton> {
    val historyId = databaseHistoryBotId?.takeIf { it.isNotBlank() }
    val history = if (historyId == null) {
        emptyList()
    } else {
        displayedBotMessages(historyId, displayed, allMessages, historyId, sessionDeletedIds)
    }
    val normal = displayed.filter { it.botId != historyId }
    val buttons = chatBotButtons(
        feedMessages = normal + history,
        allMessages = allMessages,
        order = settings.botOrder,
        readCursors = settings.readCursors,
        databaseHistoryBotId = historyId,
        now = now,
    )
    val byBot = (normal + history).groupBy { it.botId }
    return buttons.map { bot ->
        val items = byBot[bot.id].orEmpty()
        val unread = unreadCountFor(items, settings.readCursors[bot.id] ?: 0L)
        bot.copy(
            unreadCount = unread,
            hasUnread = unread > 0,
            visibleCount = items.size,
        )
    }
}

/** Stable swipe order, retaining the current bot's position even after its feed became empty. */
fun feedBotOrder(messages: List<ChatMessage>, settings: AppSettings): List<String> {
    val byId = messages.filter { it.botId.isNotBlank() }
        .sortedBy { it.displayAt() }
        .groupBy { it.botId }
    val order = settings.botOrder
    val rank = order.withIndex().associate { it.value to it.index }
    val ids = (order + byId.keys + settings.knownBots.map { it.id })
        .filter { it.isNotBlank() }
        .distinct()
    val names = settings.knownBots.associate { it.id to it.name }
    return ids.sortedWith(
        compareBy<String> { rank[it] ?: Int.MAX_VALUE }
            .thenBy { id -> byId[id]?.lastOrNull()?.botName?.ifBlank { fallbackName(id) } ?: names[id] ?: fallbackName(id) }
            .thenBy { it },
    )
}

/** Next bot after [currentBotId] with displayed messages, wrapping around. Never returns the current bot. */
fun nextBotWithVisibleMessages(
    currentBotId: String?,
    order: List<String>,
    buttons: List<BotButton>,
): String? {
    val available = buttons.filter { it.visibleCount > 0 }.map { it.id }.toSet()
    if (available.isEmpty()) return null
    val ids = (order + buttons.map { it.id }).distinct()
    val index = ids.indexOf(currentBotId)
    if (index < 0) return buttons.firstOrNull { it.id in available }?.id
    for (step in 1 until ids.size) {
        val candidate = ids[(index + step) % ids.size]
        if (candidate in available) return candidate
    }
    return null
}

/** Keep the current bot when it still displays messages; otherwise move to the next bot that does. */
fun resolveDisplayedBot(
    currentBotId: String?,
    messages: List<ChatMessage>,
    settings: AppSettings,
    readLaterIds: Set<String>,
    now: Long,
    databaseHistoryBotId: String? = null,
    sessionDeletedIds: Set<String> = emptySet(),
    pulledOlderIds: Set<String> = emptySet(),
    allowEmptyCurrent: Boolean = false,
): String? {
    if (currentBotId != null && (currentBotId == databaseHistoryBotId || allowEmptyCurrent)) {
        return currentBotId
    }
    val displayed = displayedFeedMessages(messages, settings, readLaterIds, now, pulledOlderIds)
    val buttons = displayedBotButtons(
        displayed = displayed,
        allMessages = messages,
        settings = settings,
        databaseHistoryBotId = null,
        sessionDeletedIds = sessionDeletedIds,
        now = now,
    )
    if (buttons.any { it.id == currentBotId && it.visibleCount > 0 }) return currentBotId
    return nextBotWithVisibleMessages(currentBotId, feedBotOrder(messages, settings), buttons) ?: currentBotId
}
