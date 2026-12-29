package com.galmerom.karmielnow.domain

data class CityService(
    val id: String,
    val name: String,
    val kind: String,
    val kindHe: String = "",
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
    val onDuty: Boolean = false,
    val town: String = "",
    val openMotzash: Boolean = false,
    val photoUrl: String? = null,
)

fun parseService(id: String, raw: Map<String, Any?>): CityService? {
    val name = asString(raw["name"]) ?: return null
    return CityService(
        id = id,
        name = name,
        kind = asString(raw["kind"]).orEmpty(),
        kindHe = asString(raw["kind_he"]).orEmpty(),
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
        onDuty = asBool(raw["on_duty"]) == true,
        town = asString(raw["town"]).orEmpty(),
        openMotzash = asBool(raw["open_motzash"]) == true,
        photoUrl = asString(raw["photo_url"]),
    )
}

fun pharmacyDistanceKm(service: CityService, homeLat: Double?, homeLng: Double?): Double {
    val lat = service.lat
    val lng = service.lng
    if (lat == null || lng == null || homeLat == null || homeLng == null) return Double.MAX_VALUE
    val earth = 6371.0
    val dLat = Math.toRadians(lat - homeLat)
    val dLng = Math.toRadians(lng - homeLng)
    val a = kotlin.math.sin(dLat / 2) * kotlin.math.sin(dLat / 2) +
        kotlin.math.cos(Math.toRadians(homeLat)) * kotlin.math.cos(Math.toRadians(lat)) *
        kotlin.math.sin(dLng / 2) * kotlin.math.sin(dLng / 2)
    return earth * 2 * kotlin.math.atan2(kotlin.math.sqrt(a), kotlin.math.sqrt(1 - a))
}

fun sortPharmacies(
    list: List<CityService>,
    now: Long,
    homeLat: Double?,
    homeLng: Double?,
    chainKeys: List<String>,
): List<CityService> = list.sortedWith(
    compareBy<CityService> { pharmacyBand(it, now) }
        .thenBy { if (isChain(it, chainKeys)) 0 else 1 }
        .thenBy { pharmacyDistanceKm(it, homeLat, homeLng) }
        .thenBy { it.name },
)

private fun pharmacyBand(service: CityService, now: Long): Int = when {
    service.hoursKnown && isOpenNow(service.asPlace(), now) -> 0
    service.hoursKnown -> 1
    else -> 2
}

private fun isChain(service: CityService, keys: List<String>): Boolean =
    keys.any { key -> key.isNotBlank() && service.name.contains(key, ignoreCase = true) }

private fun CityService.asPlace(): Place = Place(
    id = id,
    name = name,
    kind = kind,
    hours = hours,
    lat = lat,
    lng = lng,
)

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

fun motzashServices(items: List<CityService>, kind: String): List<CityService> =
    items.filter { it.kind == kind && it.openMotzash && it.hoursKnown }
        .sortedBy { it.distanceKm ?: Double.MAX_VALUE }

fun isLeisureService(service: CityService): Boolean =
    service.kind == "leisure" || service.kindHe == "בילוי"

fun serviceDistanceKm(service: CityService, homeLat: Double?, homeLng: Double?): Double =
    pharmacyDistanceKm(service, homeLat, homeLng)

/** All entertainment venues for «לאן יוצאים» (no Shabbat filter). */
fun leisureServicesAll(
    items: List<CityService>,
    homeLat: Double? = null,
    homeLng: Double? = null,
): List<CityService> = items.filter(::isLeisureService).map { service ->
    val km = serviceDistanceKm(service, homeLat, homeLng)
    if (km < Double.MAX_VALUE) service.copy(distanceKm = km) else service
}.sortedWith(compareBy<CityService> { it.distanceKm ?: Double.MAX_VALUE }.thenBy { it.name })

/** Locality of a city service for the R6-2 filter: town first, then city. */
fun serviceLocality(service: CityService): String = service.town.ifBlank { service.city }.trim()

/** Hebrew label for a service kind, used by the R6-2 type dropdown on service pages. */
fun serviceTypeLabel(kind: String): String = when (kind) {
    "supermarket" -> "סופרמרקטים"
    "drinks" -> "חנויות משקאות"
    "pharmacy" -> "בתי מרקחת"
    else -> kind
}

/** R6-2 for service pages: filter by kind and locality; "" means «הכל». */
fun filterShabbatServices(items: List<CityService>, type: String, locality: String): List<CityService> =
    items.filter { service ->
        (type.isBlank() || service.kind == type) &&
            (locality.isBlank() || serviceLocality(service) == locality.trim())
    }

private fun serviceRangesText(ranges: List<TimeRange>): String =
    ranges.joinToString(", ") { "${it.open}–${it.close}" }

/**
 * R6-3: Shabbat (or מוצאי שבת) hours text for a service, shown even midweek.
 * Shabbat uses the stored [CityService.shabbatHours] (or the Saturday weekly
 * hours); מוצאי שבת prefers Saturday ranges starting in the late afternoon.
 */
fun serviceShabbatHoursText(service: CityService, motzash: Boolean): String {
    val saturday = service.hours["sat"].orEmpty()
    if (!motzash) {
        if (service.open24h) return "שעות בשבת: 24 שעות"
        val ranges = service.shabbatHours.ifEmpty { saturday }
        return if (ranges.isEmpty()) "פתוח בשבת" else "שעות בשבת: ${serviceRangesText(ranges)}"
    }
    val evening = saturday.filter { range ->
        (range.open.substringBefore(':').toIntOrNull() ?: 0) >= 16
    }
    val shown = evening.ifEmpty { service.shabbatHours }
    return if (shown.isEmpty()) "פתוח במוצאי שבת" else "שעות במוצאי שבת: ${serviceRangesText(shown)}"
}
