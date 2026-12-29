package com.galmerom.karmielnow.domain

import java.time.DayOfWeek
import java.time.Instant
import java.time.ZoneId

const val PLACE_TTL_MS = 30L * 24 * 60 * 60 * 1000

private val CLOCK = Regex("""\d{2}:\d{2}""")
private val DAY_KEYS = listOf("sun", "mon", "tue", "wed", "thu", "fri", "sat")

data class TimeRange(val open: String, val close: String)

data class MenuItem(
    val section: String? = null,
    val name: String,
    val price: Double? = null,
    val desc: String? = null,
)

data class OrderLink(
    val provider: String,
    val url: String,
)

data class Place(
    val id: String,
    val name: String,
    val kind: String,
    val cuisine: String = "",
    val priceLevel: Int? = null,
    val lat: Double? = null,
    val lng: Double? = null,
    val address: String = "",
    val city: String = "",
    val phone: String = "",
    val website: String = "",
    val delivery: Boolean? = null,
    val hours: Map<String, List<TimeRange>> = emptyMap(),
    val openShabbat: Boolean = false,
    val openMotzash: Boolean = false,
    val town: String = "",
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
    val menuCheckedAt: Long? = null,
    val imageUrl: String = "",
    val googleRating: Double? = null,
    val googleCount: Int? = null,
    val mapsUrl: String = "",
    val lastSeen: Long? = null,
    val expireAt: Long? = null,
    val firstSeenAt: Long? = null,
    val dealChainIds: List<String> = emptyList(),
    /** True when the document stored `deal_chain_ids` at all; a stored empty list means «no deals» on purpose. */
    val dealChainIdsPresent: Boolean = false,
)

fun parsePlace(id: String, raw: Map<String, Any?>): Place? {
    val name = asString(raw["name"]) ?: return null
    val price = asInt(raw["price_level"])?.takeIf { it in 0..4 }
    return Place(
        id = id,
        name = name,
        kind = asString(raw["kind"]).orEmpty(),
        cuisine = asString(raw["cuisine"]).orEmpty(),
        priceLevel = price,
        lat = asDouble(raw["lat"]),
        lng = asDouble(raw["lng"]),
        address = asString(raw["address"]).orEmpty(),
        city = asString(raw["city"]).orEmpty(),
        phone = asString(raw["phone"]).orEmpty(),
        website = asString(raw["website"]).orEmpty(),
        delivery = asBool(raw["delivery"]),
        hours = parseWeeklyHours(raw["hours"]),
        openShabbat = asBool(raw["open_shabbat"]) == true,
        openMotzash = asBool(raw["open_motzash"]) == true,
        town = asString(raw["town"]).orEmpty(),
        menuUrl = asString(raw["menu_url"]),
        menuText = asString(raw["menu_text"]),
        menuSource = parseMenuSource(raw["menu_source"]),
        menuProvider = asString(raw["menu_provider"]),
        menuItems = parseMenuItems(raw["menu_items"]),
        orderLinks = parseOrderLinks(raw["order_links"]),
        menuPending = asBool(raw["menu_pending"]) == true,
        menuPhotos = asStringList(raw["menu_photos"]),
        photoMenuText = asString(raw["photo_menu_text"]),
        photoMenuItems = parseMenuItems(raw["photo_menu_items"]),
        menuCheckedAt = epochMillis(raw["menu_checked_at"]),
        imageUrl = asString(raw["image_url"]).orEmpty(),
        googleRating = asDouble(raw["google_rating"]),
        googleCount = asInt(raw["google_count"]),
        mapsUrl = asString(raw["maps_url"]).orEmpty(),
        lastSeen = epochMillis(raw["last_seen"]),
        expireAt = epochMillis(raw["expire_at"]),
        firstSeenAt = epochMillis(raw["first_seen_at"]),
        dealChainIds = asStringList(raw["deal_chain_ids"]),
        dealChainIdsPresent = raw.containsKey("deal_chain_ids"),
    )
}

fun parseMenuSource(raw: Any?): String? = asString(raw)

fun parseMenuItems(raw: Any?): List<MenuItem> = asMapList(raw).mapNotNull { row ->
    val name = asString(row["name"]) ?: return@mapNotNull null
    MenuItem(
        section = asString(row["section"]),
        name = name,
        price = asDouble(row["price"]),
        desc = asString(row["desc"]),
    )
}

fun parseOrderLinks(raw: Any?): List<OrderLink> = asMapList(raw).mapNotNull { row ->
    val url = asString(row["url"]) ?: return@mapNotNull null
    OrderLink(provider = asString(row["provider"]).orEmpty(), url = url)
}

/** Button title for an order link. Unknown providers use the generic label. */
fun orderProviderLabel(provider: String): String = when (provider.trim().lowercase()) {
    "wolt" -> "Wolt"
    "mishlohim" -> "משלוחים"
    "10bis" -> "תן ביס"
    "uppsale" -> "הזמנה אונליין"
    else -> "הזמנה"
}

/** Hebrew caption for a menu source. Unknown sources are shown like a delivery menu. */
fun menuSourceLabel(source: String?, provider: String? = null): String? {
    val value = source?.trim()?.lowercase().orEmpty()
    if (value.isEmpty()) return null
    val named = provider?.trim().orEmpty()
    return when (value) {
        "site" -> "מהאתר של המסעדה"
        "gmaps" -> "מגוגל מפות, ייתכן שלא עדכני"
        "social" -> "רשת חברתית"
        "photo" -> "תמונה"
        "wolt", "10bis" -> "מאפליקציית משלוחים, ייתכן שחסר"
        else -> when (named.lowercase()) {
            "" -> "מאפליקציית משלוחים, ייתכן שחסר"
            "mishlohim" -> "משלוחים"
            "wolt" -> "Wolt"
            else -> named
        }
    }
}

fun menuIsProcessing(place: Place, pendingPlaceIds: Set<String>): Boolean =
    place.menuPending || place.id in pendingPlaceIds

fun menuGroups(items: List<MenuItem>): List<Pair<String?, List<MenuItem>>> {
    val grouped = linkedMapOf<String?, MutableList<MenuItem>>()
    items.forEach { item ->
        val section = item.section?.takeIf { it.isNotBlank() }
        grouped.getOrPut(section) { mutableListOf() }.add(item)
    }
    return grouped.map { (section, rows) -> section to rows.toList() }
}

fun ilsPrice(price: Double): String {
    val text = if (price % 1.0 == 0.0) {
        price.toLong().toString()
    } else {
        String.format(java.util.Locale.US, "%.2f", price).trimEnd('0').trimEnd('.')
    }
    return "₪$text"
}

fun parseWeeklyHours(raw: Any?): Map<String, List<TimeRange>> {
    val map = raw as? Map<*, *> ?: return emptyMap()
    return map.entries.mapNotNull { (key, value) ->
        val day = key.toString()
        if (day !in DAY_KEYS) return@mapNotNull null
        val ranges = (value as? List<*>)?.mapNotNull { parseRange(it) }.orEmpty()
        day to ranges
    }.toMap()
}

private fun parseRange(raw: Any?): TimeRange? {
    val pair = raw as? List<*> ?: return null
    if (pair.size < 2) return null
    val open = pair[0] as? String ?: return null
    val close = pair[1] as? String ?: return null
    if (!CLOCK.matches(open) || !CLOCK.matches(close)) return null
    return TimeRange(open, close)
}

fun placeVisible(place: Place, now: Long): Boolean {
    val expire = place.expireAt ?: place.lastSeen?.let { it + PLACE_TTL_MS }
    return expire == null || expire >= now
}

/** Open from stored weekly hours. A close earlier than the open spills into the next day. */
fun isOpenAt(place: Place, instant: Instant, zone: ZoneId = JERUSALEM): Boolean {
    val moment = instant.atZone(zone)
    val minute = moment.hour * 60 + moment.minute
    if (ranges(place, moment.dayOfWeek).any { coversToday(it, minute) }) return true
    return ranges(place, moment.minusDays(1).dayOfWeek).any { stillOpenFromYesterday(it, minute) }
}

fun isOpenNow(place: Place, now: Long = System.currentTimeMillis(), zone: ZoneId = JERUSALEM): Boolean =
    isOpenAt(place, Instant.ofEpochMilli(now), zone)

private fun ranges(place: Place, day: DayOfWeek): List<TimeRange> =
    place.hours[dayKey(day)].orEmpty()

private fun coversToday(range: TimeRange, minute: Int): Boolean {
    val open = minutes(range.open) ?: return false
    val close = minutes(range.close) ?: return false
    return if (close > open) minute in open until close else minute >= open && open != close
}

private fun stillOpenFromYesterday(range: TimeRange, minute: Int): Boolean {
    val open = minutes(range.open) ?: return false
    val close = minutes(range.close) ?: return false
    return close < open && minute < close
}

private fun minutes(clock: String): Int? {
    if (!CLOCK.matches(clock)) return null
    val hour = clock.substring(0, 2).toIntOrNull() ?: return null
    val minute = clock.substring(3, 5).toIntOrNull() ?: return null
    if (hour !in 0..23 || minute !in 0..59) return null
    return hour * 60 + minute
}

fun dayKey(day: DayOfWeek): String = when (day) {
    DayOfWeek.SUNDAY -> "sun"
    DayOfWeek.MONDAY -> "mon"
    DayOfWeek.TUESDAY -> "tue"
    DayOfWeek.WEDNESDAY -> "wed"
    DayOfWeek.THURSDAY -> "thu"
    DayOfWeek.FRIDAY -> "fri"
    DayOfWeek.SATURDAY -> "sat"
}

fun hebrewDay(key: String): String = when (key) {
    "sun" -> "ראשון"
    "mon" -> "שני"
    "tue" -> "שלישי"
    "wed" -> "רביעי"
    "thu" -> "חמישי"
    "fri" -> "שישי"
    "sat" -> "שבת"
    else -> key
}

const val MENU_FRESH_MS = 14L * 24 * 60 * 60 * 1000

fun menuUpdatedLabel(checkedAt: Long?, now: Long): String? =
    if (checkedAt != null && now - checkedAt in 0..MENU_FRESH_MS) "תפריט עודכן ${formatDate(checkedAt)}" else null

fun placeHasMenu(place: Place): Boolean =
    place.menuItems.isNotEmpty() ||
        place.menuPhotos.isNotEmpty() ||
        place.photoMenuItems.isNotEmpty() ||
        !place.menuText.isNullOrBlank() ||
        !place.photoMenuText.isNullOrBlank() ||
        place.menuSource != null ||
        !place.menuUrl.isNullOrBlank()

/** «פתוח עד 23:00» or «סגור, נפתח מחר ב-12:00». Empty hours stay unknown. */
fun openStatusText(place: Place, instant: Instant, zone: ZoneId = JERUSALEM): String {
    if (place.hours.isEmpty()) return "שעות לא ידועות"
    val moment = instant.atZone(zone)
    val minute = moment.hour * 60 + moment.minute
    if (isOpenAt(place, instant, zone)) {
        val close = activeClose(place, moment.dayOfWeek, minute)
            ?: activeClose(place, moment.minusDays(1).dayOfWeek, minute)
        return if (close == null) "פתוח" else "פתוח עד $close"
    }
    val laterToday = ranges(place, moment.dayOfWeek).mapNotNull { range ->
        val open = minutes(range.open) ?: return@mapNotNull null
        if (open > minute) range.open else null
    }.minOrNull()
    if (laterToday != null) return "סגור, נפתח ב-$laterToday"
    val tomorrow = ranges(place, moment.plusDays(1).dayOfWeek).firstOrNull()?.open
    return if (tomorrow == null) "סגור" else "סגור, נפתח מחר ב-$tomorrow"
}

private fun activeClose(place: Place, day: DayOfWeek, minute: Int): String? {
    ranges(place, day).forEach { range ->
        val open = minutes(range.open) ?: return@forEach
        val close = minutes(range.close) ?: return@forEach
        val covers = if (close > open) minute in open until close else minute >= open && open != close
        val fromYesterday = close < open && minute < close
        if (covers || fromYesterday) return range.close
    }
    return null
}

fun priceLabel(level: Int?): String? = when (level) {
    0 -> "חינם"
    1 -> "זול"
    2 -> "בינוני"
    3 -> "יקר"
    4 -> "יקר מאוד"
    else -> null
}

fun kindLabel(kind: String): String = when (kind) {
    "restaurant" -> "מסעדה"
    "cafe" -> "בית קפה"
    "bar" -> "בר"
    else -> kind
}

private fun hoursSignature(ranges: List<TimeRange>): String =
    ranges.joinToString(", ") { "${it.open}-${it.close}" }

private fun daySignature(place: Place, day: String): String = hoursSignature(place.hours[day].orEmpty())

fun isClosedSaturday(place: Place): Boolean = place.hours["sat"].orEmpty().isEmpty()

/**
 * Merged opening hours for detail screens. Replaces per-day lines when patterns repeat.
 */
fun mergedHoursLines(place: Place): List<String> {
    if (place.hours.isEmpty()) return listOf("שעות לא ידועות")
    val weekdays = listOf("sun", "mon", "tue", "wed", "thu", "fri")
    val wdSigs = weekdays.map { daySignature(place, it) }.distinct()
    val satSig = daySignature(place, "sat")
    val allWeek = (wdSigs + satSig).distinct().filter { it.isNotBlank() }
    val closedSat = isClosedSaturday(place)
    val lines = mutableListOf<String>()
    when {
        allWeek.size == 1 && allWeek.first().isNotBlank() ->
            lines += "${allWeek.first()} כל השבוע (כולל שבת)"
        wdSigs.size == 1 && wdSigs.first().isNotBlank() && satSig.isNotBlank() && wdSigs.first() != satSig -> {
            lines += "${wdSigs.first()} ימים א-ו"
            lines += "$satSig שבת"
        }
        else -> DAY_KEYS.forEach { day ->
            val sig = daySignature(place, day)
            val text = sig.ifBlank { "סגור" }
            lines += "${hebrewDay(day)} $text"
        }
    }
    if (closedSat) lines += "לא פתוח בשבת"
    return lines
}

fun hoursLines(place: Place): List<String> = mergedHoursLines(place)

/** R6-2 place-type dropdown options: id to Hebrew label. "" means «הכל». */
val SHABBAT_TYPE_OPTIONS: List<Pair<String, String>> = listOf(
    "" to "הכל",
    "restaurant" to "מסעדות",
    "cafe" to "בתי קפה",
    "bar" to "ברים",
    "truck" to "פודטראקים",
)

/** Locality of a place for the R6-2 filter: city first, then town. Blank stays blank. */
fun placeLocality(place: Place): String = place.city.ifBlank { place.town }.trim()

/** Locality of a food truck for the R6-2 filter. */
fun truckLocality(truck: Truck): String = truck.settlement.ifBlank { truck.city }.trim()

/** R6-2: filter places by type id (see [SHABBAT_TYPE_OPTIONS]) and locality; "" means «הכל». */
fun filterShabbatPlaces(places: List<Place>, type: String, locality: String): List<Place> =
    places.filter { place ->
        (type.isBlank() || place.kind == type) &&
            (locality.isBlank() || placeLocality(place) == locality.trim())
    }

/** R6-2: trucks match only the «הכל» and «פודטראקים» types, plus the locality filter. */
fun filterShabbatTrucks(trucks: List<Truck>, type: String, locality: String): List<Truck> =
    trucks.filter { truck ->
        (type.isBlank() || type == "truck") &&
            (locality.isBlank() || truckLocality(truck) == locality.trim())
    }

/** R6-2 locality dropdown values from the current tab, «כרמיאל» first, then alphabetical. */
fun shabbatLocalities(places: List<Place>, trucks: List<Truck>): List<String> =
    (places.map(::placeLocality) + trucks.map(::truckLocality))
        .filter { it.isNotBlank() }
        .distinct()
        .sortedWith(compareBy<String> { if (it == "כרמיאל") 0 else 1 }.thenBy { it })

private fun rangesText(ranges: List<TimeRange>): String =
    ranges.joinToString(", ") { "${it.open}–${it.close}" }

/**
 * R6-3: Shabbat (or מוצאי שבת) opening-hours text from stored weekly hours,
 * produced the same on a weekday as on Shabbat itself. In the מוצאי שבת tab
 * the Saturday ranges that start in the late afternoon/evening are shown
 * when such ranges exist; otherwise all Saturday ranges are shown.
 */
fun shabbatHoursText(hours: Map<String, List<TimeRange>>, motzash: Boolean): String {
    val saturday = hours["sat"].orEmpty()
    if (!motzash) {
        return if (saturday.isEmpty()) "פתוח בשבת" else "שעות בשבת: ${rangesText(saturday)}"
    }
    val evening = saturday.filter { range -> (minutes(range.open) ?: 0) >= 16 * 60 }
    val shown = evening.ifEmpty { saturday }
    return if (shown.isEmpty()) "פתוח במוצאי שבת" else "שעות במוצאי שבת: ${rangesText(shown)}"
}

fun shabbatHoursText(place: Place, motzash: Boolean): String = shabbatHoursText(place.hours, motzash)

fun shabbatHoursText(truck: Truck, motzash: Boolean): String =
    shabbatHoursText(truck.hours ?: emptyMap(), motzash)

/** R6-3 share text: name, address, Shabbat hours and a navigation link when known. */
fun shabbatShareText(
    name: String,
    address: String,
    hoursText: String,
    lat: Double? = null,
    lng: Double? = null,
    mapsUrl: String = "",
): String {
    val navigation = when {
        lat != null && lng != null -> "https://waze.com/ul?ll=$lat,$lng&navigate=yes"
        mapsUrl.isNotBlank() -> mapsUrl
        else -> ""
    }
    return listOf(name, address, hoursText, navigation)
        .filter { it.isNotBlank() }
        .joinToString("\n")
}
