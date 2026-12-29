package com.galmerom.karmielnow.domain

data class Outing(
    val id: String = "",
    val name: String = "",
    val category: String = "",
    val type: String = "",
    val typeLabel: String = "",
    val town: String = "",
    val address: String = "",
    val roadKm: Double? = null,
    val roadMin: Int? = null,
    val straightKm: Double? = null,
    val band: String = "",
    val phone: String = "",
    val website: String = "",
    val wazeUrl: String = "",
    val price: String = "",
    val hoursWeekday: String = "",
    val hoursFriday: String = "",
    val hoursSaturday: String = "",
    val openSaturday: Boolean? = null,
    val indoorOutdoor: String = "",
    val description: String = "",
    val longDesc: String = "",
    val imageUrl: String = "",
    val recommendedNow: Boolean = false,
    val recommendedScore: Int = 0,
    val recommendedReason: String = "",
    val lengthKm: Double? = null,
    val difficulty: String = "",
    val duration: String = "",
    val url: String = "",
    val startAt: Long = 0L,
    val venue: String = "",
    val guide: String = "",
    val full: Boolean = false,
    val region: String = "",
    val timeKnown: Boolean? = null,
    val dateRange: String = "",
    val expireAt: Long? = null,
    val firstSeenAt: Long? = null,
    val dates: List<TourSlot> = emptyList(),
)

/** One occurrence of a guided tour. `time` is blank when the hour was not sent. */
data class TourSlot(
    val at: Long,
    val time: String = "",
)

fun stillCurrent(expireAt: Long?, now: Long): Boolean = expireAt == null || expireAt >= now

fun parseOuting(id: String, raw: Map<String, Any?>): Outing? {
    val name = asString(raw["name"]) ?: return null
    return Outing(
        id = id,
        name = name,
        category = asString(raw["category"]).orEmpty(),
        type = asString(raw["type"]).orEmpty(),
        typeLabel = asString(raw["type_label"]).orEmpty(),
        town = asString(raw["town"]).orEmpty(),
        address = asString(raw["address"]).orEmpty(),
        roadKm = asDouble(raw["road_km"]),
        roadMin = asInt(raw["road_min"]),
        straightKm = asDouble(raw["straight_km"]),
        band = asString(raw["band"]).orEmpty(),
        phone = asString(raw["phone"]).orEmpty(),
        website = asString(raw["website"]).orEmpty(),
        wazeUrl = asString(raw["waze_url"]).orEmpty(),
        price = asString(raw["price"]).orEmpty(),
        hoursWeekday = asString(raw["hours_weekday"]).orEmpty(),
        hoursFriday = asString(raw["hours_friday"]).orEmpty(),
        hoursSaturday = asString(raw["hours_saturday"]).orEmpty(),
        openSaturday = asBool(raw["open_saturday"]),
        indoorOutdoor = asString(raw["indoor_outdoor"]).orEmpty(),
        description = asString(raw["description"]).orEmpty(),
        longDesc = asString(raw["long_desc"]).orEmpty(),
        imageUrl = asString(raw["image_url"]).orEmpty(),
        recommendedNow = asBool(raw["recommended_now"]) == true,
        recommendedScore = asInt(raw["recommended_score"]) ?: 0,
        recommendedReason = asString(raw["recommended_reason_he"]).orEmpty(),
        lengthKm = asDouble(raw["length_km"]),
        difficulty = asString(raw["difficulty"]).orEmpty(),
        duration = asString(raw["duration"]).orEmpty(),
        url = asString(raw["url"]).orEmpty(),
        expireAt = epochMillis(raw["expire_at"]),
        firstSeenAt = epochMillis(raw["first_seen_at"]),
    )
}

fun parseTrail(id: String, raw: Map<String, Any?>): Outing? {
    val item = parseOuting(id, raw) ?: return null
    return item.copy(
        category = "trail",
        straightKm = item.straightKm ?: asDouble(raw["distance_km"]),
        description = item.description.ifBlank { asString(raw["desc"]).orEmpty() },
    )
}

fun parseTour(id: String, raw: Map<String, Any?>): Outing? {
    val title = asString(raw["title"]) ?: return null
    val dates = parseTourDateList(raw["dates"])
    val start = epochMillis(raw["start_at"]) ?: dates.minOfOrNull { it.at } ?: 0L
    return Outing(
        id = id,
        name = title,
        category = "tour",
        town = asString(raw["area_he"]).orEmpty(),
        address = asString(raw["address_he"]).orEmpty(),
        wazeUrl = asString(raw["waze_url"]).orEmpty(),
        price = asString(raw["price"]).orEmpty(),
        phone = asString(raw["phone"]).orEmpty(),
        description = asString(raw["description"]).orEmpty(),
        longDesc = asString(raw["long_desc"]).orEmpty(),
        imageUrl = asString(raw["image_url"]).orEmpty(),
        url = asString(raw["registration_url"]) ?: asString(raw["url"]).orEmpty(),
        startAt = if (dates.isNotEmpty()) dates.minOf { it.at } else start,
        venue = asString(raw["venue"]).orEmpty(),
        guide = asString(raw["guide_he"]).orEmpty(),
        full = asBool(raw["full"]) == true,
        region = asString(raw["region_he"]).orEmpty(),
        timeKnown = asBool(raw["time_known"]),
        dateRange = asString(raw["date_range_he"]).orEmpty(),
        expireAt = epochMillis(raw["expire_at"]),
        firstSeenAt = epochMillis(raw["first_seen_at"]),
        dates = dates,
    )
}

fun parseTourDateList(value: Any?): List<TourSlot> =
    asMapList(value).mapNotNull { raw ->
        val date = asString(raw["date"]) ?: return@mapNotNull null
        val time = asString(raw["time"]).orEmpty()
        val at = tourSlotAt(date, time) ?: return@mapNotNull null
        TourSlot(at = at, time = time)
    }.sortedBy { it.at }

fun tourSlotAt(date: String, time: String): Long? {
    val day = try {
        java.time.LocalDate.parse(date)
    } catch (_: RuntimeException) {
        return null
    }
    val clock = if (time.isBlank()) {
        java.time.LocalTime.MIDNIGHT
    } else {
        try {
            java.time.LocalTime.parse(time)
        } catch (_: RuntimeException) {
            return null
        }
    }
    return day.atTime(clock).atZone(JERUSALEM).toInstant().toEpochMilli()
}

/** Explicit `dates`, or the single top-level start when that list is absent. */
fun tourSlots(item: Outing): List<TourSlot> = when {
    item.dates.isNotEmpty() -> item.dates
    item.startAt > 0L -> listOf(TourSlot(item.startAt, if (item.timeKnown == false) "" else formatClock(item.startAt)))
    else -> emptyList()
}

fun tourDayUpcoming(at: Long, now: Long): Boolean {
    if (at <= 0L) return true
    val day = java.time.Instant.ofEpochMilli(at).atZone(JERUSALEM).toLocalDate()
    val today = java.time.Instant.ofEpochMilli(now).atZone(JERUSALEM).toLocalDate()
    return !day.isBefore(today)
}

/** Same title and venue become one card. Dates from every copy are kept. */
fun mergeDuplicateTours(items: List<Outing>): List<Outing> {
    val seen = linkedMapOf<String, Outing>()
    val order = mutableListOf<String>()
    for (item in items) {
        val key = if (item.category == "tour") {
            item.name.trim() + "\u0000" + item.venue.trim()
        } else {
            "id:" + item.id
        }
        val prev = seen[key]
        if (prev == null) {
            seen[key] = item
            order += key
        } else if (item.category == "tour") {
            seen[key] = combineTours(prev, item)
        }
    }
    return order.map { seen.getValue(it) }
}

private fun combineTours(a: Outing, b: Outing): Outing {
    val dates = (tourSlots(a) + tourSlots(b)).distinctBy { it.at to it.time }.sortedBy { it.at }
    return a.copy(
        dates = dates,
        startAt = dates.firstOrNull()?.at ?: a.startAt,
        imageUrl = a.imageUrl.ifBlank { b.imageUrl },
        description = a.description.ifBlank { b.description },
        longDesc = a.longDesc.ifBlank { b.longDesc },
        url = a.url.ifBlank { b.url },
        phone = a.phone.ifBlank { b.phone },
        price = a.price.ifBlank { b.price },
        guide = a.guide.ifBlank { b.guide },
        region = a.region.ifBlank { b.region },
        town = a.town.ifBlank { b.town },
        address = a.address.ifBlank { b.address },
        wazeUrl = a.wazeUrl.ifBlank { b.wazeUrl },
        dateRange = a.dateRange.ifBlank { b.dateRange },
        full = a.full || b.full,
        timeKnown = if (dates.any { it.time.isNotBlank() }) true else a.timeKnown ?: b.timeKnown,
        firstSeenAt = listOfNotNull(a.firstSeenAt, b.firstSeenAt).maxOrNull(),
        expireAt = run {
            val left = a.expireAt
            val right = b.expireAt
            if (left == null || right == null) null else maxOf(left, right)
        },
    )
}

fun outingKm(item: Outing): Double? = item.roadKm ?: item.straightKm

fun outingDistanceText(item: Outing): String? {
    val road = item.roadKm
    if (road != null) {
        val minutes = item.roadMin?.let { " · $it דק׳" }.orEmpty()
        return "${trimKm(road)} ק״מ$minutes"
    }
    val air = item.straightKm ?: return null
    return "כ-${trimKm(air)} ק״מ באוויר"
}

private fun trimKm(km: Double): String =
    if (km % 1.0 == 0.0) km.toInt().toString() else String.format(java.util.Locale.US, "%.1f", km)

fun outingHoursText(item: Outing): String? {
    val parts = listOfNotNull(
        item.hoursWeekday.ifBlank { null }?.let { "א׳–ה׳ $it" },
        item.hoursFriday.ifBlank { null }?.let { "שישי $it" },
        item.hoursSaturday.ifBlank { null }?.let { "שבת $it" },
    )
    return parts.joinToString(" · ").ifBlank { null }
}

fun sortRecommendedThenDistance(items: List<Outing>): List<Outing> =
    items.sortedWith(
        compareByDescending<Outing> { it.recommendedNow }
            .thenByDescending { if (it.recommendedNow) it.recommendedScore else 0 }
            .thenBy { outingKm(it) ?: Double.MAX_VALUE }
            .thenBy { it.name },
    )

fun filterFarmScreen(items: List<Outing>, mode: String): List<Outing> = when (mode) {
    "farm" -> items.filter { it.category == "farm" }
    "winery" -> items.filter { it.category == "winery" }
    else -> items
}

fun visibleOutings(items: List<Outing>, hiddenUnion: Set<String>, hiddenOnly: Boolean): List<Outing> =
    if (hiddenOnly) items.filter { it.id in hiddenUnion } else items.filter { it.id !in hiddenUnion }

fun filterOutings(
    items: List<Outing>,
    type: String,
    band: String,
    indoor: String,
    shabbat: String,
    query: String,
    now: Long,
): List<Outing> {
    val needle = query.trim()
    return items.filter { item ->
        stillCurrent(item.expireAt, now) &&
            (type.isEmpty() || item.type == type || item.typeLabel == type) &&
            (band.isEmpty() || item.band == band) &&
            (indoor.isEmpty() || item.indoorOutdoor == indoor ||
                (indoor == "indoor" && item.indoorOutdoor in setOf("both", "indoor_outdoor")) ||
                (indoor == "outdoor" && item.indoorOutdoor in setOf("both", "indoor_outdoor"))) &&
            (shabbat != "yes" || item.openSaturday == true) &&
            (shabbat != "no" || item.openSaturday == false) &&
            (needle.isEmpty() || item.name.contains(needle, ignoreCase = true))
    }
}

fun toursForScreen(items: List<Outing>, region: String, query: String, now: Long, hideFull: Boolean = false): List<Outing> {
    val needle = query.trim()
    return mergeDuplicateTours(items).mapNotNull { item ->
        val known = tourSlots(item)
        val upcoming = known.filter { tourDayUpcoming(it.at, now) }
        when {
            known.isNotEmpty() && upcoming.isEmpty() -> null
            upcoming.isEmpty() -> item
            else -> item.copy(dates = upcoming, startAt = upcoming.minOf { it.at })
        }
    }.filter { item ->
        stillCurrent(item.expireAt, now) &&
            (!hideFull || !item.full) &&
            (region.isEmpty() || item.region == region) &&
            (needle.isEmpty() || item.name.contains(needle, ignoreCase = true))
    }.sortedWith(compareBy<Outing> { if (it.startAt > 0L) it.startAt else Long.MAX_VALUE }.thenBy { it.name })
}

private val MOTOR_WORDS = listOf("רייזר", "ג'יפ", "ג׳יפ", "גיפ", "טרקטורון", "razor", "jeep", "atv", "utv", "quad")
private val MIXED_WORDS = listOf(
    "קארטינג", "פיינטבול", "אטרקצ", "באגי", "סירה", "שייט", "אופני", "סוס",
    "סנפלינג", "זיפ", "חבל", "לייזר", "בריכה", "קאנו", "קיאק",
)

/**
 * Pure razors, jeeps, and ATVs. Flying ATVs, paramotors, and mixed complexes stay visible.
 */
private fun foldFinalLetters(text: String): String = buildString {
    text.forEach { ch ->
        append(
            when (ch) {
                'ך' -> 'כ'
                'ם' -> 'מ'
                'ן' -> 'נ'
                'ף' -> 'פ'
                'ץ' -> 'צ'
                else -> ch
            },
        )
    }
}

fun isPureMotorizedAttraction(typeLabel: String): Boolean {
    val raw = typeLabel.trim()
    if (raw.isEmpty()) return false
    val folded = foldFinalLetters(raw.lowercase())
        .replace(foldFinalLetters("טרקטורון מעופף"), " ")
        .replace(foldFinalLetters("פראמוטור"), " ")
        .replace("paramotor", " ")
        .replace("paratrike", " ")
    if (MOTOR_WORDS.none { folded.contains(foldFinalLetters(it)) }) return false
    if (MIXED_WORDS.any { folded.contains(foldFinalLetters(it)) }) return false
    if (folded.contains("+") || folded.contains("/")) return false
    return true
}

fun hidePureMotorized(items: List<Outing>, hide: Boolean): List<Outing> =
    if (!hide) items else items.filter { !isPureMotorizedAttraction(it.typeLabel) }

fun tourMoments(item: Outing): List<Long> {
    val slots = tourSlots(item).map { it.at }.filter { it > 0L }
    return if (slots.isNotEmpty()) slots else listOf(item.startAt).filter { it > 0L }
}

fun tourInDateRange(item: Outing, from: Long?, to: Long?): Boolean {
    if (from == null && to == null) return true
    val moments = tourMoments(item)
    if (moments.isEmpty()) return false
    return moments.any { dayInRange(it, from, to) }
}

fun filterByDateRange(items: List<Outing>, from: Long?, to: Long?): List<Outing> =
    if (from == null && to == null) items else items.filter { tourInDateRange(it, from, to) }

fun countFresh(items: List<Outing>, floor: Long): Int =
    items.count { (it.firstSeenAt ?: 0L) > floor }

private val TOUR_DAY = mapOf(
    java.time.DayOfWeek.SUNDAY to "א׳",
    java.time.DayOfWeek.MONDAY to "ב׳",
    java.time.DayOfWeek.TUESDAY to "ג׳",
    java.time.DayOfWeek.WEDNESDAY to "ד׳",
    java.time.DayOfWeek.THURSDAY to "ה׳",
    java.time.DayOfWeek.FRIDAY to "ו׳",
    java.time.DayOfWeek.SATURDAY to "ש׳",
)

fun formatTourSlot(slot: TourSlot): String {
    val moment = java.time.Instant.ofEpochMilli(slot.at).atZone(JERUSALEM)
    val day = TOUR_DAY[moment.dayOfWeek].orEmpty()
    val date = moment.format(java.time.format.DateTimeFormatter.ofPattern("d.M", java.util.Locale.US))
    return if (slot.time.isBlank()) "$day $date" else "$day $date ${slot.time}"
}

fun tourWhenLabel(item: Outing): String {
    if (item.dates.size > 1) {
        val compact = compactHebrewDateRangesFromMillis(item.dates.map { it.at })
        return compact.ifBlank { item.dates.joinToString(" · ") { formatTourSlot(it) } }
    }
    if (item.startAt <= 0L) return item.dateRange
    if (item.timeKnown == false) {
        if (item.dateRange.isNotBlank()) return item.dateRange
        val date = java.time.Instant.ofEpochMilli(item.startAt).atZone(JERUSALEM).toLocalDate()
        return "${date.dayOfMonth}.${date.monthValue}.${date.year}"
    }
    return formatEventWhen(item.startAt)
}

/** Collapsed-card description: `description`, falling back to `longDesc` (R109-19). */
fun outingCardDescription(item: Outing): String =
    item.description.ifBlank { item.longDesc }

/** Locality for display; the address when the locality is missing (R109-21). */
fun outingLocalityOrAddress(item: Outing): String =
    item.town.ifBlank { item.address }

/**
 * Waze link for an outing (R109-21): the stored `waze_url` when present,
 * otherwise a Waze search link built from the place name and locality/address
 * (nature reserves have no `waze_url`). Blank only when there is nothing to search.
 */
fun outingWazeUrl(item: Outing): String {
    if (item.wazeUrl.isNotBlank()) return item.wazeUrl
    val query = listOf(item.name, outingLocalityOrAddress(item))
        .filter { it.isNotBlank() }
        .joinToString(" ")
        .trim()
    if (query.isEmpty()) return ""
    return "https://waze.com/ul?q=" + java.net.URLEncoder.encode(query, "UTF-8") + "&navigate=yes"
}
