package com.galmerom.botbekalut.domain

import java.time.ZoneId

sealed interface ChatRow {
    data class Day(val key: String, val label: String) : ChatRow
    data class Routine(val key: String, val title: String) : ChatRow
    data class Message(val message: ChatMessage) : ChatRow
}

fun buildChatRows(
    messages: List<ChatMessage>,
    zone: ZoneId = ZoneId.systemDefault(),
    includeRoutineHeaders: Boolean = true,
    now: Long = System.currentTimeMillis(),
): List<ChatRow> {
    val rows = mutableListOf<ChatRow>()
    var lastDay: String? = null
    var lastRoutine: String? = null
    messages.forEach { message ->
        val day = localDayKey(message.publishedAt, zone)
        if (day != lastDay) {
            // The divider label is the pill text («היום · 28.12»); grouping is unchanged.
            rows += ChatRow.Day(day, dayDividerLabel(message.publishedAt, now, zone))
            lastDay = day
            lastRoutine = null
        }
        if (includeRoutineHeaders) {
            val routineKey = message.routineId.ifBlank { message.routineName }
            if (routineKey != lastRoutine) {
                val title = message.routineName.ifBlank { routineKey }
                rows += ChatRow.Routine(key = "$routineKey-$day-${message.id}", title = title)
                lastRoutine = routineKey
            }
        }
        rows += ChatRow.Message(message)
    }
    return rows
}

fun messageIdNear(rows: List<ChatRow>, index: Int): String? {
    if (rows.isEmpty()) return null
    var cursor = index.coerceIn(0, rows.lastIndex)
    while (cursor >= 0) {
        val row = rows[cursor]
        if (row is ChatRow.Message) return row.message.id
        cursor--
    }
    return (rows.firstOrNull { it is ChatRow.Message } as? ChatRow.Message)?.message?.id
}

data class PostDeleteScrollTarget(
    val rowIndex: Int,
    val messageId: String,
)

/** Next visible message after [deletedMessageId], or the previous one when it was the last item. */
fun targetMessageIdAfterDelete(messagesBefore: List<ChatMessage>, deletedMessageId: String): String? {
    val index = messagesBefore.indexOfFirst { it.id == deletedMessageId }
    if (index < 0) return null
    return messagesBefore.getOrNull(index + 1)?.id
        ?: messagesBefore.getOrNull(index - 1)?.id
}

fun computePostDeleteScrollTarget(
    messagesBefore: List<ChatMessage>,
    messagesAfter: List<ChatMessage>,
    deletedMessageId: String,
    zone: ZoneId = ZoneId.systemDefault(),
    includeRoutineHeaders: Boolean = true,
): PostDeleteScrollTarget? {
    val messageId = targetMessageIdAfterDelete(messagesBefore, deletedMessageId) ?: return null
    val rows = buildChatRows(messagesAfter, zone, includeRoutineHeaders)
    val rowIndex = rows.indexOfFirst { it is ChatRow.Message && it.message.id == messageId }
    if (rowIndex < 0) return null
    return PostDeleteScrollTarget(rowIndex, messageId)
}

/**
 * The post-delete scroll reset must only run once the deletion is reflected in the
 * list. Running it on the stale list (deleted message still present) computed the
 * row index with the deleted message still counted, scrolled, and cleared the
 * request; the removal then landed with no reset left, and the list kept its old
 * pixel offset in the middle of the next message.
 */
fun shouldApplyPostDeleteScroll(messagesAfter: List<ChatMessage>, deletedMessageId: String): Boolean =
    messagesAfter.none { it.id == deletedMessageId }
