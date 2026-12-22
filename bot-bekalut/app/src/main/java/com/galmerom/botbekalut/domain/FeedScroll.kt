package com.galmerom.botbekalut.domain

/** Why the feed asked to re-sync LazyList scroll state. */
enum class ScrollResyncTrigger {
    RefreshButton,
    PullToRefresh,
    TrashTap,
}

fun shouldTriggerScrollResync(trigger: ScrollResyncTrigger): Boolean = when (trigger) {
    ScrollResyncTrigger.RefreshButton,
    ScrollResyncTrigger.PullToRefresh,
    ScrollResyncTrigger.TrashTap,
    -> true
}

data class RestoredScrollPosition(
    val index: Int,
    val offset: Int,
)

/**
 * Position to re-apply after a scroll-state re-sync. Uses the current first
 * visible item so a healthy list does not jump; clamps into the current item
 * count when the list shrank.
 */
fun restoredScrollPosition(
    firstVisibleItemIndex: Int,
    firstVisibleItemScrollOffset: Int,
    totalItemsCount: Int,
): RestoredScrollPosition {
    if (totalItemsCount <= 0) return RestoredScrollPosition(0, 0)
    val index = firstVisibleItemIndex.coerceIn(0, totalItemsCount - 1)
    val offset = firstVisibleItemScrollOffset.coerceAtLeast(0)
    return RestoredScrollPosition(index, offset)
}

fun nextScrollResyncNonce(current: Long): Long = if (current == Long.MAX_VALUE) 1L else current + 1L
