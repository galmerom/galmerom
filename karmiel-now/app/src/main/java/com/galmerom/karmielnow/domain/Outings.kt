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
        url = asString(raw["registration_url"]) ?: asString(raw["url"]).orEmpty(),
        startAt = epochMillis(raw["start_at"]) ?: 0L,
        venue = asString(raw["venue"]).orEmpty(),
        guide = asString(raw["guide_he"]).orEmpty(),
        full = asBool(raw["full"]) == true,
        region = asString(raw["region_he"]).orEmpty(),
        timeKnown = asBool(raw["time_known"]),
        dateRange = asString(raw["date_range_he"]).orEmpty(),
        expireAt = epochMillis(raw["expire_at"]),
        firstSeenAt = epochMillis(raw["first_seen_at"]),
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
            (indoor.isEmpty() || item.indoorOutdoor == indoor) &&
            (shabbat != "yes" || item.openSaturday == true) &&
            (shabbat != "no" || item.openSaturday == false) &&
            (needle.isEmpty() || item.name.contains(needle, ignoreCase = true))
    }
}

fun toursForScreen(items: List<Outing>, region: String, query: String, now: Long): List<Outing> {
    val needle = query.trim()
    return items.filter { item ->
        stillCurrent(item.expireAt, now) &&
            (region.isEmpty() || item.region == region) &&
            (needle.isEmpty() || item.name.contains(needle, ignoreCase = true))
    }.sortedBy { it.startAt }
}

fun countFresh(items: List<Outing>, floor: Long): Int =
    items.count { (it.firstSeenAt ?: 0L) > floor }

fun tourWhenLabel(item: Outing): String {
    if (item.startAt <= 0L) return item.dateRange
    if (item.timeKnown == false) {
        if (item.dateRange.isNotBlank()) return item.dateRange
        val date = java.time.Instant.ofEpochMilli(item.startAt).atZone(JERUSALEM).toLocalDate()
        return "${date.dayOfMonth}.${date.monthValue}.${date.year}"
    }
    return formatEventWhen(item.startAt)
}
