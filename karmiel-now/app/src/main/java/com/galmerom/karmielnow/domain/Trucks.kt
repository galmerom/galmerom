package com.galmerom.karmielnow.domain

import java.time.Instant

data class TruckEvent(
    val title: String? = null,
    val url: String,
    val whenLabel: String? = null,
)

data class Truck(
    val id: String,
    val name: String,
    val kind: String,
    val foodType: String = "",
    val address: String = "",
    val lat: Double? = null,
    val lng: Double? = null,
    val distanceKm: Double? = null,
    val city: String = "",
    val settlement: String = "",
    val settlementArea: String = "",
    val phone: String = "",
    val website: String = "",
    val photoUrl: String? = null,
    val mapsUrl: String = "",
    val wazeUrl: String = "",
    val hours: Map<String, List<TimeRange>>? = null,
    val openShabbat: Boolean = false,
    val openMotzash: Boolean = false,
    val sources: List<SourceRef> = emptyList(),
    val events: List<TruckEvent> = emptyList(),
    val firstSeen: Long? = null,
    val lastSeen: Long? = null,
    val expireAt: Long? = null,
    val googleRating: Double? = null,
    val googleCount: Int? = null,
    val menuUrl: String? = null,
    val menuText: String? = null,
    val menuSource: String? = null,
    val menuProvider: String? = null,
    val menuItems: List<MenuItem> = emptyList(),
    val orderLinks: List<OrderLink> = emptyList(),
    val menuPending: Boolean = false,
    val menuPhotos: List<String> = emptyList(),
    val photoMenuText: String? = null,
    val photoMenuItems: List<MenuItem> = emptyList(),
)

fun parseTruck(id: String, raw: Map<String, Any?>): Truck? {
    val place = parsePlace(id, raw) ?: return null
    return Truck(
        id = place.id,
        name = place.name,
        kind = place.kind,
        foodType = asString(raw["food_type"]).orEmpty(),
        address = place.address,
        lat = place.lat,
        lng = place.lng,
        distanceKm = asDouble(raw["distance_km"]),
        city = place.city,
        settlement = asString(raw["settlement"]).orEmpty(),
        settlementArea = asString(raw["settlement_area"]).orEmpty(),
        phone = place.phone,
        website = place.website,
        photoUrl = asString(raw["photo_url"]),
        mapsUrl = place.mapsUrl,
        wazeUrl = asString(raw["waze_url"]).orEmpty(),
        hours = if (raw["hours"] == null) null else place.hours,
        openShabbat = place.openShabbat,
        openMotzash = asBool(raw["open_motzash"]) == true,
        sources = parseTruckSources(raw["sources"]),
        events = parseTruckEvents(raw["events"]),
        firstSeen = epochMillis(raw["first_seen"]),
        lastSeen = place.lastSeen,
        expireAt = place.expireAt,
        googleRating = place.googleRating,
        googleCount = place.googleCount,
        menuUrl = place.menuUrl,
        menuText = place.menuText,
        menuSource = place.menuSource,
        menuProvider = place.menuProvider,
        menuItems = place.menuItems,
        orderLinks = place.orderLinks,
        menuPending = place.menuPending,
        menuPhotos = place.menuPhotos,
        photoMenuText = place.photoMenuText,
        photoMenuItems = place.photoMenuItems,
    )
}

fun Truck.asPlace(): Place = Place(
    id = id,
    name = name,
    kind = kind,
    cuisine = foodType,
    lat = lat,
    lng = lng,
    address = address,
    city = city,
    phone = phone,
    website = website,
    hours = hours ?: emptyMap(),
    openShabbat = openShabbat,
    menuUrl = menuUrl,
    menuText = menuText,
    menuSource = menuSource,
    menuProvider = menuProvider,
    menuItems = menuItems,
    orderLinks = orderLinks,
    menuPending = menuPending,
    menuPhotos = menuPhotos,
    photoMenuText = photoMenuText,
    photoMenuItems = photoMenuItems,
    googleRating = googleRating,
    googleCount = googleCount,
    mapsUrl = mapsUrl,
    lastSeen = lastSeen,
    expireAt = expireAt,
)

fun parseTruckSources(raw: Any?): List<SourceRef> = asMapList(raw).mapNotNull { row ->
    val url = asString(row["url"]) ?: return@mapNotNull null
    SourceRef(name = asString(row["name"]).orEmpty(), url = url)
}

fun parseTruckEvents(raw: Any?): List<TruckEvent> = asMapList(raw).mapNotNull { row ->
    val url = asString(row["url"]) ?: return@mapNotNull null
    TruckEvent(title = asString(row["title"]), url = url, whenLabel = asString(row["when"]))
}

fun truckVisible(truck: Truck, now: Long): Boolean {
    val expire = truck.expireAt ?: return true
    return expire >= now
}

fun sortTrucks(trucks: List<Truck>): List<Truck> =
    trucks.sortedWith(compareBy<Truck> { it.distanceKm ?: Double.MAX_VALUE }.thenBy { it.name })

fun truckBand(truck: Truck, now: Long): Int = when {
    truck.hours == null -> 1
    isOpenNow(truck.asPlace(), now) -> 0
    else -> 2
}

fun trucksForScreen(
    trucks: List<Truck>,
    now: Long,
    kind: String?,
    openOnly: Boolean,
    maxKm: Double,
): List<Truck> = trucks
    .filter { truckVisible(it, now) }
    .filter { kind == null || it.kind == kind }
    .filter { !openOnly || (it.hours != null && isOpenNow(it.asPlace(), now)) }
    .filter { it.distanceKm == null || it.distanceKm <= maxKm }
    .sortedWith(compareBy({ truckBand(it, now) }, { it.distanceKm ?: Double.MAX_VALUE }, { it.name }))

fun truckStatusLine(truck: Truck, now: Long): String =
    if (truck.hours == null) "שעות לא ידועות, כדאי להתקשר" else truckStatusLabel(truck, now)

/** «פתוח» / «סגור» from the same weekly hours as places. Null hours stay unknown. */
fun truckStatusLabel(hours: Map<String, List<TimeRange>>?, instant: Instant): String {
    if (hours == null) return "שעות לא ידועות"
    val place = Place(id = "", name = "", kind = "food_truck", hours = hours)
    return if (isOpenAt(place, instant)) "פתוח" else "סגור"
}

fun truckStatusLabel(truck: Truck, now: Long): String =
    truckStatusLabel(truck.hours, Instant.ofEpochMilli(now))

/** True when the truck was first stored after the user last opened the trucks screen. */
fun truckIsNew(firstSeen: Long?, lastOpened: Long): Boolean =
    firstSeen != null && firstSeen > lastOpened

fun truckKindLabel(kind: String): String = when (kind) {
    "food_truck" -> "פודטראק"
    "coffee_cart" -> "עגלת קפה"
    else -> kind
}

fun distanceLabel(km: Double): String =
    String.format(java.util.Locale.US, "%.1f ק״מ", km)

fun truckPlaceLine(truck: Truck): String {
    val where = when {
        truck.settlement.isNotBlank() -> "📍 ${truck.settlement}"
        truck.settlementArea.isNotBlank() -> "📍 ליד ${truck.settlementArea.removePrefix("מועצה אזורית ").trim()}"
        else -> ""
    }
    val km = truck.distanceKm?.let { "· ${distanceLabel(it)}" }.orEmpty()
    return listOf(where, km).filter { it.isNotBlank() }.joinToString(" ")
}

fun truckWideFallback(kind: String): Int = when (kind) {
    "coffee_cart" -> com.galmerom.karmielnow.R.drawable.kn_wide_coffeecart
    else -> com.galmerom.karmielnow.R.drawable.kn_wide_foodtruck
}

fun truckWazeUrl(truck: Truck): String {
    if (truck.wazeUrl.isNotBlank()) return truck.wazeUrl
    val lat = truck.lat ?: return ""
    val lng = truck.lng ?: return ""
    return "https://waze.com/ul?ll=$lat,$lng&navigate=yes"
}

/** Today's opening hours as «היום 08:00–17:00», «היום סגור», or null when hours are unknown (R5-4). */
fun truckTodayHoursText(truck: Truck, now: Long): String? {
    val hours = truck.hours ?: return null
    val day = Instant.ofEpochMilli(now).atZone(JERUSALEM).dayOfWeek
    val ranges = hours[dayKey(day)].orEmpty()
    if (ranges.isEmpty()) return "היום סגור"
    return "היום " + ranges.joinToString(", ") { "${it.open}–${it.close}" }
}

/**
 * Hebrew share text for a truck card (R5-5): name, address, opening hours
 * and a navigation link (Waze when known, otherwise the maps link).
 */
fun truckShareText(truck: Truck, now: Long = System.currentTimeMillis()): String {
    val lines = mutableListOf(truck.name)
    if (truck.foodType.isNotBlank()) lines += truck.foodType
    val address = truck.address.ifBlank { listOf(truck.city, truck.settlement).firstOrNull { it.isNotBlank() }.orEmpty() }
    if (address.isNotBlank()) lines += address
    if (truck.openShabbat) lines += "פתוח בשבת"
    if (truck.hours == null) {
        lines += "שעות לא ידועות"
    } else {
        truckTodayHoursText(truck, now)?.let { lines += it }
        lines += hoursLines(truck.asPlace())
    }
    val nav = truckWazeUrl(truck).ifBlank { truck.mapsUrl }
    if (nav.isNotBlank()) lines += "ניווט: $nav"
    if (truck.phone.isNotBlank()) lines += "טלפון: ${truck.phone}"
    return lines.joinToString("\n")
}

/** R110-12: share text for a truck in «פתוח בשבת», with the selected tab's hours. */
fun truckShabbatShareText(truck: Truck, motzash: Boolean): String {
    val lines = mutableListOf(truck.name)
    if (truck.foodType.isNotBlank()) lines += truck.foodType
    val address = truck.address.ifBlank { listOf(truck.city, truck.settlement).firstOrNull { it.isNotBlank() }.orEmpty() }
    if (address.isNotBlank()) lines += address
    lines += shabbatHoursText(truck, motzash)
    val nav = truckWazeUrl(truck).ifBlank { truck.mapsUrl }
    if (nav.isNotBlank()) lines += "ניווט: $nav"
    if (truck.phone.isNotBlank()) lines += "טלפון: ${truck.phone}"
    return lines.joinToString("\n")
}
