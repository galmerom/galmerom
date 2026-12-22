package com.galmerom.botbekalut.domain

/** Continuous press required to select a news item. Default Compose long-press is ~500ms. */
const val NEWS_ITEM_SELECT_PRESS_MS = 3_000L

/**
 * Active news-item selection, lifted to screen/ViewModel level so a tap on any
 * other message can clear it immediately.
 */
data class NewsItemSelection(
    val messageId: String,
    val startBlockIndex: Int,
)

fun newsItemSelection(messageId: String, startBlockIndex: Int): NewsItemSelection? {
    if (messageId.isBlank() || startBlockIndex < 0) return null
    return NewsItemSelection(messageId, startBlockIndex)
}

/**
 * Tapping [tappedMessageId] keeps the selection only when it belongs to that
 * same message. A tap on any other message clears it.
 */
fun selectionAfterMessageTap(
    current: NewsItemSelection?,
    tappedMessageId: String,
): NewsItemSelection? {
    if (current == null) return null
    if (tappedMessageId.isBlank()) return current
    return if (current.messageId == tappedMessageId) current else null
}

fun selectionBelongsToMessage(selection: NewsItemSelection?, messageId: String): Boolean =
    selection != null && selection.messageId == messageId
