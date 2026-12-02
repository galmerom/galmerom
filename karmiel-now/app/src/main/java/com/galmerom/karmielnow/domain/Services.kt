package com.galmerom.karmielnow.domain

data class CityService(
    val id: String,
    val name: String,
    val kind: String,
    val address: String = "",
    val city: String = "",
    val phone: String = "",
    val lat: Double? = null,
    val lng: Double? = null,
    val hours: Map<String, List<TimeRange>> = emptyMap(),
    val hoursKnown: Boolean = false,
    val open24h: Boolean = false,
    val openShabbat: Boolean = false,
    val shabbatHours: List<TimeRange> = emptyList(),
    val mapsUrl: String = "",
    val distanceKm: Double? = null,
    val firstSeenAt: Long? = null,
    val noteHe: String? = null,
)

fun parseService(id: String, raw: Map<String, Any?>): CityService? {
    val name = asString(raw["name"]) ?: return null
    return CityService(
        id = id,
        name = name,
        kind = asString(raw["kind"]).orEmpty(),
        address = asString(raw["address"]).orEmpty(),
        city = asString(raw["city"]).orEmpty(),
        phone = asString(raw["phone"]).orEmpty(),
        lat = asDouble(raw["lat"]),
        lng = asDouble(raw["lng"]),
        hours = parseWeeklyHours(raw["hours"]),
        hoursKnown = asBool(raw["hours_known"]) == true,
        open24h = asBool(raw["open_24h"]) == true,
        openShabbat = asBool(raw["open_shabbat"]) == true,
        shabbatHours = (raw["shabbat_hours"] as? List<*>)?.mapNotNull { row ->
            val pair = row as? List<*> ?: return@mapNotNull null
            if (pair.size < 2) return@mapNotNull null
            val open = pair[0] as? String ?: return@mapNotNull null
            val close = pair[1] as? String ?: return@mapNotNull null
            TimeRange(open, close)
        }.orEmpty(),
        mapsUrl = asString(raw["maps_url"]).orEmpty(),
        distanceKm = asDouble(raw["distance_km"]),
        firstSeenAt = epochMillis(raw["first_seen_at"]),
        noteHe = asString(raw["note_he"]),
    )
}

/** Null when hours are unknown: Shabbat lists hide those places. */
fun shabbatUntilLabel(hours: List<TimeRange>, open24h: Boolean, hoursKnown: Boolean): String? {
    if (!hoursKnown) return null
    if (open24h) return "פתוח בשבת 24 שעות"
    val close = hours.lastOrNull()?.close ?: return "פתוח בשבת"
    return "פתוח בשבת עד $close"
}

fun shabbatServices(items: List<CityService>, kind: String): List<CityService> =
    items.filter { it.kind == kind && it.openShabbat && it.hoursKnown }
        .sortedBy { it.distanceKm ?: Double.MAX_VALUE }
