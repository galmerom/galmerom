package com.galmerom.karmielnow.domain

import java.time.DayOfWeek
import java.time.LocalDate

data class YardNeighborhood(
    val name: String,
    val dayHe: String,
    val hours: String,
    val streets: List<String>,
)

data class YardSite(
    val name: String = "",
    val address: String = "",
    val hoursHe: String = "",
)

data class ExtraStreet(
    val street: String,
    val neighborhood: String,
    val noteHe: String? = null,
)

data class StreetHit(
    val neighborhood: YardNeighborhood,
    val note: String? = null,
    val fromExtra: Boolean = false,
)

data class YardWaste(
    val neighborhoods: List<YardNeighborhood> = emptyList(),
    val rules: List<String> = emptyList(),
    val site: YardSite = YardSite(),
    val phone: String = "",
    val defaultStreet: String = "",
    val defaultNeighborhood: String = "",
    val extraStreets: List<ExtraStreet> = emptyList(),
)

data class TeremPlace(
    val name: String = "",
    val subtitle: String = "",
    val address: String = "",
    val phone: String = "",
    val hours: Map<String, List<TimeRange>> = emptyMap(),
    val mapsUrl: String = "",
    val noteHe: String = "",
    val hoursRows: List<Pair<String, String>> = emptyList(),
    val sameEveryDay: Boolean = false,
    val hoursNote: String = "",
    val verifiedAt: Long? = null,
)

data class PharmacyHome(val label: String = "", val lat: Double? = null, val lng: Double? = null)

data class PharmacyInfo(
    val noteHe: String = "",
    val mohUrl: String = "",
    val home: PharmacyHome = PharmacyHome(),
    val priorityChainKeys: List<String> = emptyList(),
    val onDutySource: String? = null,
    val verifiedAt: Long? = null,
)

data class VetEntry(
    val name: String,
    val city: String = "",
    val address: String = "",
    val phone: String = "",
    val emergencyPhone: String = "",
    val emergency24h: Boolean = false,
    val hoursHe: String = "",
    val hours: Map<String, List<TimeRange>> = emptyMap(),
    val wazeHint: String = "",
    val mapsUrl: String = "",
    val sourceUrl: String = "",
)

data class VetInfo(
    val titleHe: String = "",
    val noteHe: String = "",
    val entries: List<VetEntry> = emptyList(),
    val verifiedAt: Long? = null,
)

fun parseYardWaste(raw: Map<String, Any?>?): YardWaste? {
    if (raw == null) return null
    val site = raw["site"] as? Map<*, *>
    return YardWaste(
        neighborhoods = asMapList(raw["neighborhoods"]).map { row ->
            YardNeighborhood(
                name = asString(row["name"]).orEmpty(),
                dayHe = asString(row["day_he"]).orEmpty(),
                hours = asString(row["hours"]).orEmpty(),
                streets = asStringList(row["streets"]),
            )
        },
        rules = asStringList(raw["rules_he"]),
        site = YardSite(
            name = asString(site?.get("name")).orEmpty(),
            address = asString(site?.get("address")).orEmpty(),
            hoursHe = asString(site?.get("hours_he")).orEmpty(),
        ),
        phone = asString(raw["phone"]).orEmpty(),
        defaultStreet = asString(raw["default_street"]).orEmpty(),
        defaultNeighborhood = asString(raw["default_neighborhood"]).orEmpty(),
        extraStreets = asMapList(raw["extra_streets"]).mapNotNull { row ->
            val street = asString(row["street"]) ?: return@mapNotNull null
            ExtraStreet(street, asString(row["neighborhood"]).orEmpty(), asString(row["note_he"]))
        },
    )
}

fun parseTerem(raw: Map<String, Any?>?): TeremPlace? {
    if (raw == null) return null
    val name = asString(raw["name"]) ?: return null
    return TeremPlace(
        name = name,
        subtitle = asString(raw["subtitle"]).orEmpty(),
        address = asString(raw["address"]).orEmpty(),
        phone = asString(raw["phone"]).orEmpty(),
        hours = parseWeeklyHours(raw["hours"]),
        mapsUrl = asString(raw["maps_url"]).orEmpty(),
        noteHe = asString(raw["note_he"]).orEmpty(),
        hoursRows = asMapList(raw["hours_rows_he"]).map { row ->
            asString(row["days_he"]).orEmpty() to asString(row["hours"]).orEmpty()
        },
        sameEveryDay = asBool(raw["same_every_day"]) == true,
        hoursNote = asString(raw["hours_note_he"]).orEmpty(),
        verifiedAt = parseVerifiedAt(raw["verified_at"]),
    )
}

fun parseVet(raw: Map<String, Any?>?): VetInfo? {
    if (raw == null) return null
    return VetInfo(
        titleHe = asString(raw["title_he"]).orEmpty(),
        noteHe = asString(raw["note_he"]).orEmpty(),
        verifiedAt = parseVerifiedAt(raw["verified_at"]),
        entries = asMapList(raw["entries"]).mapNotNull { row ->
            val name = asString(row["name"]) ?: return@mapNotNull null
            VetEntry(
                name = name,
                city = asString(row["city"]).orEmpty(),
                address = asString(row["address"]).orEmpty(),
                phone = asString(row["phone"]).orEmpty(),
                emergencyPhone = asString(row["emergency_phone"]).orEmpty(),
                emergency24h = asBool(row["emergency_24h"]) == true,
                hoursHe = asString(row["hours_he"]).orEmpty(),
                hours = parseWeeklyHours(row["hours"]),
                wazeHint = asString(row["waze_hint"]).orEmpty(),
                mapsUrl = asString(row["maps_url"]).orEmpty(),
                sourceUrl = asString(row["source_url"]).orEmpty(),
            )
        },
    )
}

fun parsePharmacyInfo(raw: Map<String, Any?>?): PharmacyInfo {
    if (raw == null) return PharmacyInfo()
    val home = raw["home"] as? Map<*, *>
    return PharmacyInfo(
        noteHe = asString(raw["note_he"]).orEmpty(),
        mohUrl = asString(raw["moh_url"]).orEmpty(),
        home = PharmacyHome(
            label = asString(home?.get("label")).orEmpty(),
            lat = (home?.get("lat") as? Number)?.toDouble(),
            lng = (home?.get("lng") as? Number)?.toDouble(),
        ),
        priorityChainKeys = asStringList(raw["priority_chain_keys"]),
        onDutySource = asString(raw["on_duty_source"]),
        verifiedAt = parseVerifiedAt(raw["verified_at"]),
    )
}

/** `verified_at` is a `yyyy-MM-dd` string or any timestamp [epochMillis] already understands. */
fun parseVerifiedAt(value: Any?): Long? {
    epochMillis(value)?.let { return it }
    val text = asString(value) ?: return null
    return try {
        java.time.LocalDate.parse(text).atStartOfDay(JERUSALEM).toInstant().toEpochMilli()
    } catch (_: java.time.format.DateTimeParseException) {
        null
    }
}

fun yardKey(value: String): String = value.trim()
    .replace("\"", "")
    .replace("'", "")
    .replace("׳", "")
    .replace("״", "")
    .replace(Regex("\\s+"), " ")

fun findStreet(waste: YardWaste, query: String): StreetHit? {
    val needle = yardKey(query)
    if (needle.isEmpty()) return null
    waste.extraStreets.firstOrNull { yardKey(it.street) == needle }?.let { extra ->
        val area = waste.neighborhoods.firstOrNull { yardKey(it.name) == yardKey(extra.neighborhood) }
            ?: YardNeighborhood(extra.neighborhood, "", "", emptyList())
        return StreetHit(area, extra.noteHe, fromExtra = true)
    }
    waste.neighborhoods.firstOrNull { area -> area.streets.any { yardKey(it) == needle } }?.let {
        return StreetHit(it)
    }
    waste.neighborhoods.firstOrNull { area -> area.streets.any { streetWords(it, needle) } }?.let {
        return StreetHit(it)
    }
    return null
}

data class ShabbatDay(
    val date: String = "",
    val parasha: String = "",
    val candlesAt: Long? = null,
    val havdalahAt: Long? = null,
)

data class HolidayCard(
    val title: String = "",
    val date: String = "",
    val candlesAt: Long? = null,
    val havdalahAt: Long? = null,
    val memo: String = "",
)

data class ShabbatDoc(
    val shabbat: ShabbatDay = ShabbatDay(),
    val holidays: List<HolidayCard> = emptyList(),
    val location: String = "",
)

data class LibraryRow(val days: String = "", val open: String = "", val close: String = "")

data class LibraryBranch(val name: String = "", val rows: List<LibraryRow> = emptyList())

data class LibraryNotice(val title: String = "", val url: String = "", val date: String = "")

data class LibraryDoc(
    val branches: List<LibraryBranch> = emptyList(),
    val note: String = "",
    val notices: List<LibraryNotice> = emptyList(),
    val address: String = "",
)

data class BloodDrive(
    val date: String = "",
    val from: String = "",
    val to: String = "",
    val location: String = "",
    val address: String = "",
    val wazeUrl: String = "",
    val scheduleUrl: String = "",
)

data class BloodDoc(
    val drives: List<BloodDrive> = emptyList(),
    val phone: String = "",
)

data class Protocol(
    val id: String = "",
    val body: String = "",
    val title: String = "",
    val headline: String = "",
    val bullets: List<String> = emptyList(),
    val outline: List<ProtocolLine> = emptyList(),
    val fileUrl: String = "",
    val transcriptUrl: String = "",
    val meetingAt: Long = 0L,
    val expireAt: Long? = null,
    val firstSeenAt: Long? = null,
)

fun parseShabbatDoc(raw: Map<String, Any?>?): ShabbatDoc? {
    raw ?: return null
    val day = raw["shabbat"] as? Map<*, *>
    return ShabbatDoc(
        shabbat = ShabbatDay(
            date = asString(day?.get("date")).orEmpty(),
            parasha = asString(day?.get("parasha_he")).orEmpty(),
            candlesAt = epochMillis(day?.get("candles_at")),
            havdalahAt = epochMillis(day?.get("havdalah_at")),
        ),
        holidays = asMapList(raw["holidays"]).map { row ->
            HolidayCard(
                title = asString(row["title_he"]).orEmpty(),
                date = asString(row["date"]).orEmpty(),
                candlesAt = epochMillis(row["candles_at"]),
                havdalahAt = epochMillis(row["havdalah_at"]),
                memo = asString(row["memo_he"]).orEmpty(),
            )
        },
        location = asString(raw["location_he"]).orEmpty(),
    )
}

fun parseLibraryDoc(raw: Map<String, Any?>?): LibraryDoc? {
    raw ?: return null
    return LibraryDoc(
        branches = asMapList(raw["branches"]).map { branch ->
            LibraryBranch(
                name = asString(branch["name_he"]).orEmpty(),
                rows = asMapList(branch["rows"]).map { row ->
                    LibraryRow(
                        days = asString(row["days_he"]).orEmpty(),
                        open = asString(row["open"]).orEmpty(),
                        close = asString(row["close"]).orEmpty(),
                    )
                },
            )
        },
        note = asString(raw["note_he"]).orEmpty(),
        notices = asMapList(raw["notices"]).map { row ->
            LibraryNotice(
                title = asString(row["title_he"]).orEmpty(),
                url = asString(row["url"]).orEmpty(),
                date = asString(row["date"]).orEmpty(),
            )
        },
        address = asString(raw["address_he"]).orEmpty(),
    )
}

fun parseBloodDoc(raw: Map<String, Any?>?): BloodDoc? {
    raw ?: return null
    return BloodDoc(
        drives = asMapList(raw["drives"]).map { row ->
            BloodDrive(
                date = asString(row["date"]).orEmpty(),
                from = asString(row["from"]).orEmpty(),
                to = asString(row["to"]).orEmpty(),
                location = asString(row["location_he"]).orEmpty(),
                address = asString(row["address_he"]).orEmpty(),
                wazeUrl = asString(row["waze_url"]).orEmpty(),
                scheduleUrl = asString(row["schedule_url"]).orEmpty(),
            )
        },
        phone = asString(raw["phone"]).orEmpty(),
    )
}

fun parseProtocol(id: String, raw: Map<String, Any?>): Protocol? {
    val title = asString(raw["title_line1"]) ?: asString(raw["title_raw"]) ?: return null
    val summaryFile = asString(raw["summary_file"]).orEmpty()
    val files = asStringList(raw["files"])
    return Protocol(
        id = id,
        body = asString(raw["body"]).orEmpty(),
        title = title,
        headline = asString(raw["headline_line2"]).orEmpty(),
        bullets = asStringList(raw["summary_bullets"]),
        outline = parseProtocolOutline(raw["summary_expanded_outline"]),
        fileUrl = summaryFile.ifBlank { files.firstOrNull().orEmpty() },
        transcriptUrl = asString(raw["transcript_url"]).orEmpty(),
        meetingAt = epochMillis(raw["meeting_at"]) ?: 0L,
        expireAt = epochMillis(raw["expire_at"]),
        firstSeenAt = epochMillis(raw["first_seen_at"]),
    )
}

/** Short protocol first, full transcript second. A lone file is always the short protocol. */
fun protocolLinks(item: Protocol): List<Pair<String, String>> {
    val links = mutableListOf<Pair<String, String>>()
    if (item.fileUrl.isNotBlank()) links += "לפרוטוקול הקצר" to item.fileUrl
    if (item.transcriptUrl.isNotBlank()) links += "לתמלול המלא" to item.transcriptUrl
    return links
}

/** One list, newest meeting first. There is no separate "חדש" section. */
fun protocolsForScreen(items: List<Protocol>, body: String, query: String, now: Long): List<Protocol> {
    val needle = query.trim()
    return items.filter { item ->
        stillCurrent(item.expireAt, now) &&
            (body.isEmpty() || item.body == body) &&
            (needle.isEmpty() || protocolHaystack(item).contains(needle, ignoreCase = true))
    }.sortedByDescending { it.meetingAt }
}

private fun protocolHaystack(item: Protocol): String =
    (listOf(item.title, item.headline) + item.bullets + item.outline.map { it.text }).joinToString(" ")

private fun streetWords(street: String, query: String): Boolean {
    val words = yardKey(street).split(" ").filter { it.isNotEmpty() }
    val needle = yardKey(query).split(" ").filter { it.isNotEmpty() }
    if (needle.isEmpty() || words.size < needle.size) return false
    return words.take(needle.size) == needle
}

/**
 * R7-2: put-out weekday from a neighborhood's Hebrew day text
 * («יום ג׳», «ג׳», «יום שלישי» …). Null when the text is not recognized.
 */
fun yardPutOutDay(dayHe: String): DayOfWeek? {
    val text = dayHe.trim().removePrefix("יום").trim().trim('׳', '\'', '״', '"', ' ')
    return when (text) {
        "א", "ראשון" -> DayOfWeek.SUNDAY
        "ב", "שני" -> DayOfWeek.MONDAY
        "ג", "שלישי" -> DayOfWeek.TUESDAY
        "ד", "רביעי" -> DayOfWeek.WEDNESDAY
        "ה", "חמישי" -> DayOfWeek.THURSDAY
        "ו", "שישי" -> DayOfWeek.FRIDAY
        "ש", "שבת" -> DayOfWeek.SATURDAY
        else -> null
    }
}

/** R7-2: next put-out date for [dayHe] on or after [today] (today itself when it matches). */
fun nextYardPutOut(dayHe: String, today: LocalDate): LocalDate? {
    val day = yardPutOutDay(dayHe) ?: return null
    val delta = (day.value - today.dayOfWeek.value + 7) % 7
    return today.plusDays(delta.toLong())
}

/** R7-2: pickup is the day after put-out. */
fun yardPickupDate(putOut: LocalDate): LocalDate = putOut.plusDays(1)

/**
 * R7-2: put-out hours («06:00–24:00») as minutes from midnight; the end may
 * be 1440 for 24:00. Null when no clock range is found.
 */
fun yardHoursMinutes(hours: String): Pair<Int, Int>? {
    val clocks = Regex("""(\d{1,2}):(\d{2})""").findAll(hours).map { match ->
        val hour = match.groupValues[1].toIntOrNull() ?: return@map null
        val minute = match.groupValues[2].toIntOrNull() ?: return@map null
        if (hour !in 0..24 || minute !in 0..59) null else hour * 60 + minute
    }.filterNotNull().toList()
    if (clocks.size < 2) return null
    return clocks[0] to clocks[1]
}

/** R7-2: weekly calendar recurrence rule for the put-out day, e.g. «FREQ=WEEKLY;BYDAY=TU». */
fun yardWeeklyRrule(dayHe: String): String? {
    val code = when (yardPutOutDay(dayHe) ?: return null) {
        DayOfWeek.MONDAY -> "MO"
        DayOfWeek.TUESDAY -> "TU"
        DayOfWeek.WEDNESDAY -> "WE"
        DayOfWeek.THURSDAY -> "TH"
        DayOfWeek.FRIDAY -> "FR"
        DayOfWeek.SATURDAY -> "SA"
        DayOfWeek.SUNDAY -> "SU"
    }
    return "FREQ=WEEKLY;BYDAY=$code"
}
