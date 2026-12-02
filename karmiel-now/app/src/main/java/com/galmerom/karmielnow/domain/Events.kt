package com.galmerom.karmielnow.domain

import kotlinx.serialization.Serializable

const val EVENT_GRACE_MS = 24L * 60 * 60 * 1000

@Serializable
data class EventRating(
    val value: Double? = null,
    val count: Int? = null,
    val url: String? = null,
)

@Serializable
data class EventItem(
    val id: String = "",
    val title: String = "",
    val startAt: Long = 0L,
    val endAt: Long? = null,
    val venue: String = "",
    val city: String = "",
    val tier: Int = 3,
    val type: String = "",
    val labels: List<String> = emptyList(),
    val hiddenDefault: Boolean = false,
    val price: String? = null,
    val url: String = "",
    val synopsis: String? = null,
    val cast: List<String> = emptyList(),
    val rating: EventRating? = null,
    val sourceKinds: List<String> = emptyList(),
    val expireAt: Long? = null,
)

fun parseEvent(id: String, raw: Map<String, Any?>): EventItem? {
    val title = asString(raw["title"]) ?: return null
    val ratingMap = raw["rating"] as? Map<*, *>
    val rating = if (ratingMap == null) {
        null
    } else {
        EventRating(
            value = asDouble(ratingMap["value"]),
            count = asInt(ratingMap["count"]),
            url = asString(ratingMap["url"]),
        )
    }
    return EventItem(
        id = id,
        title = title,
        startAt = epochMillis(raw["start_at"]) ?: 0L,
        endAt = epochMillis(raw["end_at"]),
        venue = asString(raw["venue"]).orEmpty(),
        city = asString(raw["city"]).orEmpty(),
        tier = (asInt(raw["tier"]) ?: 3).coerceIn(1, 3),
        type = asString(raw["type"]).orEmpty(),
        labels = asStringList(raw["labels"]),
        hiddenDefault = asBool(raw["hidden_default"]) == true,
        price = asPrice(raw["price"]),
        url = asString(raw["url"]).orEmpty(),
        synopsis = asString(raw["synopsis"]),
        cast = asStringList(raw["cast"]),
        rating = rating,
        sourceKinds = asStringList(raw["source_kinds"]),
        expireAt = epochMillis(raw["expire_at"]),
    )
}

fun eventVisible(item: EventItem, now: Long, showHidden: Boolean, tier: Int?): Boolean {
    if (containsCyrillic(item.title)) return false
    if (item.hiddenDefault && !showHidden) return false
    if (tier != null && item.tier != tier) return false
    val expire = item.expireAt ?: (item.startAt + EVENT_GRACE_MS)
    return expire >= now && item.title.isNotBlank()
}

/** Tier 1 first, then start time. Earliest event in a tier is at the top. */
fun sortedEvents(items: List<EventItem>): List<EventItem> =
    items.sortedWith(compareBy({ it.tier }, { it.startAt }, { it.title }))

fun eventsForFeed(items: List<EventItem>, now: Long, showHidden: Boolean, tier: Int?): List<EventItem> =
    sortedEvents(items.filter { eventVisible(it, now, showHidden, tier) })

fun eventTypeLabel(type: String): String = when (type) {
    "concert" -> "הופעה"
    "lecture" -> "הרצאה"
    "meetup" -> "מפגש"
    "festival" -> "פסטיבל"
    "theater" -> "תיאטרון"
    else -> "אירוע"
}

fun tierLabel(tier: Int): String = when (tier) {
    1 -> "כרמיאל ומשגב"
    2 -> "אזור"
    3 -> "קריות"
    else -> "אזור $tier"
}

fun eventShareText(item: EventItem): String = buildString {
    append(item.title)
    if (item.startAt > 0L) {
        append('\n')
        append(formatEventWhen(item.startAt))
    }
    val place = listOf(item.venue, item.city).filter { it.isNotBlank() }.joinToString(", ")
    if (place.isNotBlank()) {
        append('\n')
        append(place)
    }
    if (!item.price.isNullOrBlank()) {
        append('\n')
        append("מחיר: ")
        append(item.price)
    }
    if (item.url.isNotBlank()) {
        append('\n')
        append(item.url)
    }
}
