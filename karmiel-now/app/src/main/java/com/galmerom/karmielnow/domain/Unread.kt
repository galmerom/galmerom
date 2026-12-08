package com.galmerom.karmielnow.domain

const val FEED_NEWS = "news"
const val FEED_ALERTS = "alerts"
const val FEED_RAIL = "rail"
const val FEED_EVENTS = "events"
const val FEED_CINEMA = "cinema"

/** Index of the earliest item strictly after [readAt]. Null when everything is read. */
fun firstUnreadIndex(times: List<Long>, readAt: Long): Int? {
    val index = times.indexOfFirst { it > readAt }
    return index.takeIf { it >= 0 }
}

fun unreadCount(times: List<Long>, readAt: Long): Int = times.count { it > readAt }
