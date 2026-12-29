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
    val firstSeenAt: Long? = null,
    val imageUrl: String? = null,
    val sources: List<SourceRef> = emptyList(),
    val dates: List<Long> = emptyList(),
    val town: String = "",
    val urlKind: String = "event",
    val standup: Boolean = false,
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
        firstSeenAt = epochMillis(raw["first_seen_at"]),
        imageUrl = asString(raw["image_url"]),
        sources = asMapList(raw["sources"]).map { source ->
            SourceRef(name = asString(source["name"]).orEmpty(), url = asString(source["url"]).orEmpty())
        },
        dates = (raw["dates"] as? List<*>)?.mapNotNull { epochMillis(it) }.orEmpty(),
        town = asString(raw["town"]).orEmpty(),
        urlKind = asString(raw["url_kind"]).orEmpty().ifBlank { "event" },
        standup = asBool(raw["is_standup"]) == true,
    )
}

fun eventFallbackDrawable(type: String): Int = when (type.trim().lowercase()) {
    "concert" -> com.galmerom.karmielnow.R.drawable.kn_wide_event_concert
    "theater" -> com.galmerom.karmielnow.R.drawable.kn_wide_event_theater
    "festival" -> com.galmerom.karmielnow.R.drawable.kn_wide_event_festival
    "lecture" -> com.galmerom.karmielnow.R.drawable.kn_wide_event_lecture
    else -> com.galmerom.karmielnow.R.drawable.kn_wide_event_general
}

const val EVENT_HISTORY_MS = 14L * 24 * 60 * 60 * 1000

fun eventInHistoryWindow(item: EventItem, now: Long): Boolean =
    item.startAt <= 0L || now - item.startAt <= EVENT_HISTORY_MS

fun eventVisible(item: EventItem, now: Long, showHidden: Boolean, tier: Int?): Boolean {
    if (containsCyrillic(item.title)) return false
    if (item.hiddenDefault && !showHidden) return false
    if (tier != null && item.tier != tier) return false
    if (!eventInHistoryWindow(item, now)) return false
    val fallback = maxOf(item.startAt + EVENT_GRACE_MS, item.endAt ?: 0L)
    val expire = item.expireAt ?: fallback
    return expire >= now && item.title.isNotBlank()
}

/** Tier 1 first, then start time. Earliest event in a tier is at the top. */
fun sortedEvents(items: List<EventItem>): List<EventItem> =
    items.sortedWith(compareBy({ it.tier }, { it.startAt }, { it.title }))

fun eventsForFeed(items: List<EventItem>, now: Long, showHidden: Boolean, tier: Int?): List<EventItem> =
    sortedEvents(items.filter { eventVisible(it, now, showHidden, tier) })

/** Merged regions, sorted by start time. Regions stay mixed. */
fun eventsForFeed(items: List<EventItem>, now: Long, showHidden: Boolean, tiers: Set<Int>): List<EventItem> =
    items.filter { eventVisible(it, now, showHidden, null) && it.tier in tiers }
        .sortedWith(compareBy({ it.startAt }, { it.title }))

fun toggleEventTier(selected: Set<Int>, tier: Int): Set<Int> {
    val next = if (tier in selected) selected - tier else selected + tier
    return if (next.isEmpty()) selected else next
}

fun toggleOutsideArea(selected: Set<Int>, include: Boolean): Set<Int> =
    if (include) selected + 2 + 3 else selected - 2 - 3

fun eventOutsideAreaOn(tiers: Set<Int>): Boolean = 2 in tiers || 3 in tiers

fun eventSpansDays(startAt: Long, endAt: Long?, zone: java.time.ZoneId = JERUSALEM): Boolean {
    if (startAt <= 0L || endAt == null || endAt <= 0L) return false
    val start = java.time.Instant.ofEpochMilli(startAt).atZone(zone).toLocalDate()
    val end = java.time.Instant.ofEpochMilli(endAt).atZone(zone).toLocalDate()
    return start != end
}

fun eventDateRange(startAt: Long, endAt: Long?, zone: java.time.ZoneId = JERUSALEM): String? {
    if (!eventSpansDays(startAt, endAt, zone)) return null
    val format = java.time.format.DateTimeFormatter.ofPattern("d.M", java.util.Locale.US)
    val start = java.time.Instant.ofEpochMilli(startAt).atZone(zone).format(format)
    val end = java.time.Instant.ofEpochMilli(endAt!!).atZone(zone).format(format)
    return "$start–$end"
}

/** Multi-day events that cover today are grouped under today. Others stay on their start day. */
fun eventAnchor(item: EventItem, now: Long, zone: java.time.ZoneId = JERUSALEM): Long {
    val end = item.endAt
    if (!eventSpansDays(item.startAt, end, zone)) return item.startAt
    val startDay = java.time.Instant.ofEpochMilli(item.startAt).atZone(zone).toLocalDate()
    val endDay = java.time.Instant.ofEpochMilli(end!!).atZone(zone).toLocalDate()
    val today = java.time.Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
    return if (!today.isBefore(startDay) && !today.isAfter(endDay)) now else item.startAt
}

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

fun eventDayTitle(startAt: Long, now: Long): String {
    val zone = JERUSALEM
    val day = java.time.Instant.ofEpochMilli(startAt).atZone(zone).toLocalDate()
    val today = java.time.Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
    return when (day) {
        today -> "היום"
        today.plusDays(1) -> "מחר"
        else -> {
            val name = when (day.dayOfWeek) {
                java.time.DayOfWeek.SUNDAY -> "יום ראשון"
                java.time.DayOfWeek.MONDAY -> "יום שני"
                java.time.DayOfWeek.TUESDAY -> "יום שלישי"
                java.time.DayOfWeek.WEDNESDAY -> "יום רביעי"
                java.time.DayOfWeek.THURSDAY -> "יום חמישי"
                java.time.DayOfWeek.FRIDAY -> "יום שישי"
                java.time.DayOfWeek.SATURDAY -> "שבת"
            }
            "$name ${day.dayOfMonth}.${day.monthValue}"
        }
    }
}

fun eventInQuickRange(item: EventItem, now: Long, range: String): Boolean {
    if (range == "all") return true
    val start = java.time.Instant.ofEpochMilli(item.startAt).atZone(JERUSALEM)
    val today = java.time.Instant.ofEpochMilli(now).atZone(JERUSALEM)
    return when (range) {
        "week" -> !start.isAfter(today.plusDays(7))
        "weekend" -> (start.dayOfWeek == java.time.DayOfWeek.FRIDAY || start.dayOfWeek == java.time.DayOfWeek.SATURDAY) &&
            !start.isAfter(today.plusDays(14))
        "month" -> !start.isAfter(today.plusDays(31))
        else -> true
    }
}

fun standupText(text: String): Boolean {
    if (text.contains("סטנדאפ") || text.contains("סטנד-אפ") || text.contains("סטנד־אפ")) return true
    val folded = text.lowercase()
    return folded.contains("standup") || folded.contains("stand-up") || folded.contains("stand up")
}

/** Server flag, or a title/label fallback when the flag was not set. */
fun eventIsStandup(item: EventItem): Boolean =
    item.standup || standupText(item.title) || item.labels.any { standupText(it) }

fun eventMoments(item: EventItem): List<Long> =
    (listOf(item.startAt) + item.dates).filter { it > 0L }.distinct()

fun millisOnLocalDay(day: java.time.LocalDate, zone: java.time.ZoneId = JERUSALEM): Long =
    day.atStartOfDay(zone).toInstant().toEpochMilli()

/** Date-picker millis are UTC midnights. Store the same civil day at Jerusalem midnight. */
fun pickerDayMillis(utcMillis: Long): Long {
    val day = java.time.Instant.ofEpochMilli(utcMillis).atZone(java.time.ZoneOffset.UTC).toLocalDate()
    return millisOnLocalDay(day)
}

fun dayInRange(at: Long, from: Long?, to: Long?, zone: java.time.ZoneId = JERUSALEM): Boolean {
    if (from == null && to == null) return true
    if (at <= 0L) return false
    val day = java.time.Instant.ofEpochMilli(at).atZone(zone).toLocalDate()
    if (from != null && day.isBefore(java.time.Instant.ofEpochMilli(from).atZone(zone).toLocalDate())) return false
    if (to != null && day.isAfter(java.time.Instant.ofEpochMilli(to).atZone(zone).toLocalDate())) return false
    return true
}

/**
 * Quick date filter kinds for the events screen (R2-1): «היום» (today),
 * «מחר» (tomorrow) and «סוף שבוע» (the coming Friday and Saturday).
 * Returns the inclusive local-day range as Jerusalem-midnight millis, or
 * null for an unknown kind. On Saturday the weekend range is that Saturday
 * alone, since its Friday has already passed.
 */
fun quickDateRange(kind: String, now: Long): Pair<Long, Long>? {
    val today = java.time.Instant.ofEpochMilli(now).atZone(JERUSALEM).toLocalDate()
    val (from, to) = when (kind) {
        "today" -> today to today
        "tomorrow" -> today.plusDays(1) to today.plusDays(1)
        "weekend" -> when (today.dayOfWeek) {
            java.time.DayOfWeek.FRIDAY -> today to today.plusDays(1)
            java.time.DayOfWeek.SATURDAY -> today to today
            else -> {
                val friday = today.plusDays((java.time.DayOfWeek.FRIDAY.value - today.dayOfWeek.value).toLong())
                friday to friday.plusDays(1)
            }
        }
        else -> return null
    }
    return millisOnLocalDay(from) to millisOnLocalDay(to)
}

/**
 * Whether [item] matches the quick date filter [kind] at [now] (R2-1).
 * A multi-day event matches when any of its moments falls in the range or
 * when its start..end span covers a day in the range.
 */
fun eventMatchesQuickDate(item: EventItem, kind: String, now: Long): Boolean {
    val (from, to) = quickDateRange(kind, now) ?: return true
    if (eventInDateRange(item, from, to)) return true
    if (item.startAt <= 0L) return false
    val startDay = java.time.Instant.ofEpochMilli(item.startAt).atZone(JERUSALEM).toLocalDate()
    val endDay = item.endAt?.takeIf { it > 0L }
        ?.let { java.time.Instant.ofEpochMilli(it).atZone(JERUSALEM).toLocalDate() } ?: startDay
    val fromDay = java.time.Instant.ofEpochMilli(from).atZone(JERUSALEM).toLocalDate()
    val toDay = java.time.Instant.ofEpochMilli(to).atZone(JERUSALEM).toLocalDate()
    return !startDay.isAfter(toDay) && !endDay.isBefore(fromDay)
}

fun eventInDateRange(item: EventItem, from: Long?, to: Long?): Boolean {
    if (from == null && to == null) return true
    val moments = eventMoments(item)
    if (moments.isEmpty()) return false
    return moments.any { dayInRange(it, from, to) }
}

data class EventFeedSplit(
    val fresh: List<EventItem>,
    val main: List<EventItem>,
    val seenNewIds: Set<String>,
    val liveIds: Set<String>,
)

/**
 * First visit: every tier's new events sit in [EventFeedSplit.fresh].
 * Later visits: those ids stay in [EventFeedSplit.main] even when their tier chip is off.
 * Expired events drop out of [EventFeedSplit.seenNewIds].
 */
fun splitEventFeed(
    items: List<EventItem>,
    now: Long,
    dotFloor: Long,
    tiers: Set<Int>,
    showHidden: Boolean,
    previouslySeenNew: Set<String>,
    onlyNew: Boolean = false,
    hideStandup: Boolean = false,
    range: String = "all",
    type: String = "",
    fromDate: Long? = null,
    toDate: Long? = null,
): EventFeedSplit {
    val liveIds = items.filter { eventVisible(it, now, showHidden = true, tier = null) }.map { it.id }.toSet()
    val pool = items.filter { event ->
        eventVisible(event, now, showHidden, null) &&
            eventInQuickRange(event, now, range) &&
            (type.isEmpty() || event.type == type) &&
            (!hideStandup || !eventIsStandup(event)) &&
            eventInDateRange(event, fromDate, toDate)
    }
    val fresh = splitNew(pool, { it.firstSeenAt }, dotFloor).first.sortedByDescending { it.firstSeenAt ?: 0L }
    val seen = (previouslySeenNew + fresh.map { it.id }).intersect(liveIds)
    if (onlyNew) return EventFeedSplit(fresh, emptyList(), seen, liveIds)
    val freshIds = fresh.map { it.id }.toSet()
    val main = pool
        .filter { it.id !in freshIds && (it.tier in tiers || it.id in previouslySeenNew) }
        .sortedWith(compareBy({ eventAnchor(it, now) }, { it.startAt }, { it.title }))
    return EventFeedSplit(fresh, main, seen, liveIds)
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

/** Lowercase, trimmed, single-spaced text for event search. */
fun normalizeEventSearchText(text: String): String =
    text.lowercase().split(' ', '\t', '\n', '\r').filter { it.isNotEmpty() }.joinToString(" ")

/** One normalized searchable string per event: title, venue, city, town, synopsis and cast. */
fun eventSearchText(item: EventItem): String = normalizeEventSearchText(
    (listOf(item.title, item.venue, item.city, item.town, item.synopsis.orEmpty()) + item.cast)
        .joinToString(" "),
)

/**
 * Search index built once when the events list changes: event id to its
 * normalized searchable string. Queries never rebuild it.
 */
fun buildEventSearchIndex(items: List<EventItem>): Map<String, String> =
    items.associate { it.id to eventSearchText(it) }

/**
 * Events matching [query] against a prebuilt [index]. Every query word must
 * appear in the event's searchable string; an empty query returns [items]
 * unchanged, so clearing the search restores the filtered list as before.
 */
fun filterEventsBySearch(items: List<EventItem>, index: Map<String, String>, query: String): List<EventItem> {
    val words = normalizeEventSearchText(query).split(' ').filter { it.isNotEmpty() }
    if (words.isEmpty()) return items
    return items.filter { item ->
        val haystack = index[item.id] ?: eventSearchText(item)
        words.all { word -> haystack.contains(word) }
    }
}
