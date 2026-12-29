package com.galmerom.botbekalut.domain

enum class EmptyFeedAction {
    OpenReadLater,
    PullMessages,
}

fun activeReadLaterCount(state: ReadLaterState, now: Long): Int =
    state.entries.count { !isReadLaterExpired(it, now) }

fun emptyFeedAction(readLaterCount: Int): EmptyFeedAction =
    if (readLaterCount > 0) EmptyFeedAction.OpenReadLater else EmptyFeedAction.PullMessages
