package com.galmerom.karmielnow.domain

import kotlinx.serialization.Serializable

const val ALERT_TTL_MS = 14L * 24 * 60 * 60 * 1000

@Serializable
data class AlertItem(
    val id: String = "",
    val kind: String = "",
    val text: String = "",
    val area: String? = null,
    val postedAt: Long = 0L,
    val until: Long? = null,
    val source: String = "",
    val url: String? = null,
    val expireAt: Long? = null,
    val fetchedAt: Long? = null,
    val firstSeenAt: Long? = null,
)

fun parseAlert(id: String, raw: Map<String, Any?>): AlertItem? {
    val text = asString(raw["text"]) ?: return null
    return AlertItem(
        id = id,
        kind = asString(raw["kind"]).orEmpty(),
        text = text,
        area = asString(raw["area"]),
        postedAt = epochMillis(raw["posted_at"]) ?: 0L,
        until = epochMillis(raw["until"]),
        source = asString(raw["source"]).orEmpty(),
        url = asString(raw["url"]),
        expireAt = epochMillis(raw["expire_at"]),
        fetchedAt = epochMillis(raw["fetched_at"]),
        firstSeenAt = epochMillis(raw["first_seen_at"]),
    )
}

fun alertVisible(item: AlertItem, now: Long): Boolean {
    if (item.until != null && item.until < now) return false
    val expire = item.expireAt ?: (item.postedAt + ALERT_TTL_MS)
    return expire >= now && item.text.isNotBlank()
}

fun alertsForFeed(items: List<AlertItem>, now: Long): List<AlertItem> =
    items.filter { alertVisible(it, now) && (it.postedAt <= 0L || now - it.postedAt <= ALERT_TTL_MS) }
        .sortedByDescending { it.postedAt }

fun alertKindLabel(kind: String): String = when (kind) {
    "road" -> "כביש"
    "outage" -> "תקלה"
    "water" -> "מים"
    "power" -> "חשמל"
    "emergency" -> "חירום"
    "rail" -> "רכבת"
    else -> "התראה"
}
