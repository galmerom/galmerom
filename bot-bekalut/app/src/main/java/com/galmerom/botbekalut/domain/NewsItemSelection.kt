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

/**
 * Selection after a tap that landed on item [tappedItemStart] of message
 * [tappedMessageId] ([tappedItemStart] is null when the tap was inside the
 * message but outside every item, e.g. the preamble). Only a tap on the
 * selected item itself keeps the selection; a tap on another item of the same
 * message, on another message, or outside any item clears it.
 */
fun selectionAfterItemTap(
    current: NewsItemSelection?,
    tappedMessageId: String,
    tappedItemStart: Int?,
): NewsItemSelection? {
    if (current == null) return null
    val onSelectedItem = current.messageId == tappedMessageId &&
        tappedItemStart != null &&
        current.startBlockIndex == tappedItemStart
    return if (onSelectedItem) current else null
}

/** Selection after a tap outside every message/item: always cleared. */
fun selectionAfterOutsideTap(current: NewsItemSelection?): NewsItemSelection? = null

/**
 * UI form of [selectionAfterItemTap] for one markdown block. The block only
 * knows whether some selection is active ([selectionActive]) and, when the
 * selection belongs to its own message, which item is selected
 * ([selectedItemStart], null when the selection is in another message).
 * True when a tap on a block of item [tappedItemStart] (null = outside every
 * item) must clear the selection instead of reaching text selection / links.
 */
fun shouldClearSelectionOnBlockTap(
    selectionActive: Boolean,
    selectedItemStart: Int?,
    tappedItemStart: Int?,
): Boolean {
    if (!selectionActive) return false
    if (selectedItemStart == null) return true
    return tappedItemStart != selectedItemStart
}

/**
 * True when a tap anywhere on a message must clear a selection that belongs
 * to a different message. When the selection is in this message
 * ([selectedItemStart] non-null), block-level taps decide instead, so the
 * selected item's action bar keeps working.
 */
fun shouldClearSelectionOnMessageTap(
    selectionActive: Boolean,
    selectedItemStart: Int?,
): Boolean = selectionActive && selectedItemStart == null
