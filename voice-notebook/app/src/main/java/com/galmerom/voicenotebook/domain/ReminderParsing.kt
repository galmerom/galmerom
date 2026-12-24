package com.galmerom.voicenotebook.domain

import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.OffsetDateTime
import java.time.YearMonth
import java.time.ZoneOffset
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

enum class ReminderKind { NOTIFY, RING }

enum class DayPart { MORNING, NOON, EVENING }

enum class RelativeUnit { MINUTES, HOURS }

data class Recurrence(
    val type: String,
    val days: List<Int> = emptyList(),
    val day: Int? = null,
    val month: Int? = null,
)

data class SpokenWhen(
    val date: LocalDate? = null,
    val time: LocalTime? = null,
    val ambiguousHour: Int? = null,
    val dayPart: DayPart? = null,
    val relativeAmount: Long? = null,
    val relativeUnit: RelativeUnit? = null,
    val saidToday: Boolean = false,
    val kind: ReminderKind = ReminderKind.NOTIFY,
    val recurrence: Recurrence? = null,
    /** The user explicitly said "now" (עכשיו / מיד); the only no-clock immediate case. */
    val explicitNow: Boolean = false,
    /** A time/date was supplied but could not be parsed; never falls back to immediate. */
    val unparseable: Boolean = false,
)

data class ResolvedReminder(
    val fireAt: Instant,
    val immediate: Boolean,
    val kind: ReminderKind,
    val recurrence: Recurrence?,
)

object ReminderParsing {
    val morning: LocalTime = LocalTime.of(8, 0)
    val noon: LocalTime = LocalTime.of(13, 0)
    val evening: LocalTime = LocalTime.of(20, 0)

    private val timeFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")
    private val dateTimeFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("d.M.yyyy HH:mm")

    private val nowWords = setOf("עכשיו", "מיד", "מייד", "now", "immediate", "immediately")

    /**
     * Resolves a spoken reminder, or returns null when a reminder was requested
     * but its time cannot be determined. A null result must be surfaced as
     * «לא הצלחתי לקבוע תזכורת»: no reminder row is stored and nothing fires.
     * Immediate delivery is legitimate only for an explicit "now" or for a
     * time said for today that has already passed.
     */
    fun resolve(spoken: SpokenWhen, now: Instant): ResolvedReminder? {
        if (spoken.unparseable && !spoken.explicitNow) return null
        val zoned = now.atZone(Times.zone)
        if (spoken.explicitNow) {
            return ResolvedReminder(now, true, spoken.kind, spoken.recurrence)
        }
        val amount = spoken.relativeAmount
        val unit = spoken.relativeUnit
        if (amount != null || unit != null) {
            if (amount == null || amount <= 0 || unit == null) return null
            // Guard against absurd amounts overflowing the date arithmetic.
            val cap = if (unit == RelativeUnit.MINUTES) MAX_RELATIVE_MINUTES else MAX_RELATIVE_HOURS
            if (amount > cap) return null
            val fire = when (unit) {
                RelativeUnit.MINUTES -> zoned.plusMinutes(amount)
                RelativeUnit.HOURS -> zoned.plusHours(amount)
            }
            return ResolvedReminder(fire.toInstant(), false, spoken.kind, spoken.recurrence)
        }
        // A date in the past cannot be scheduled and must not fire immediately.
        if (spoken.date != null && spoken.date.isBefore(zoned.toLocalDate())) return null
        val clock = when {
            spoken.time != null -> spoken.time
            spoken.dayPart != null -> partTime(spoken.dayPart)
            else -> null
        }
        val fire = when {
            spoken.ambiguousHour != null && clock == null ->
                nearestAmbiguous(spoken.ambiguousHour, zoned, spoken.date, spoken.saidToday)
            clock != null -> placeClock(clock, zoned, spoken.date, spoken.saidToday)
            // No clock, day part, ambiguous hour or relative amount: the time
            // cannot be determined, so this is a failure, not "fire now".
            else -> return null
        }
        return fire.copy(kind = spoken.kind, recurrence = spoken.recurrence)
    }

    /**
     * Tolerant clock parsing: `H:mm`, `HH:mm`, with optional seconds,
     * surrounding whitespace, attached Hebrew prefixes (ב16:00, ב-9:30,
     * בשעה 16:00, ל־4:00) and an unambiguous dot separator (`16.00`, minutes
     * always two digits). Impossible values (`25:00`, `4:75`, `24:00`) and
     * anything else unrecognised return null. No regular expressions are used.
     */
    fun parseClockTime(raw: String?): LocalTime? {
        var text = normalize(raw) ?: return null
        if (text.lowercase() in nowWords) return null

        var suffix: SuffixHint? = null
        for ((word, hint) in suffixHints) {
            if (text.length > word.length && text.endsWith(word)) {
                val head = text.dropLast(word.length).trim()
                if (head.isNotEmpty() && head.last().isDigit()) {
                    text = head
                    suffix = hint
                    break
                }
            }
        }

        text = stripHebrewPrefixes(text)
        if (text.isEmpty()) return null

        val hour: Int
        val minute: Int
        var second = 0
        if (':' in text) {
            val parts = text.split(':')
            if (parts.size !in 2..3) return null
            hour = clockPart(parts[0], maxDigits = 2) ?: return null
            minute = clockPart(parts[1], maxDigits = 2) ?: return null
            if (parts.size == 3) {
                val secondText = parts[2].trim()
                val dot = secondText.indexOf('.')
                val whole = if (dot >= 0) secondText.substring(0, dot) else secondText
                val fraction = if (dot >= 0) secondText.substring(dot + 1) else ""
                if (dot >= 0 && (fraction.isEmpty() || !fraction.all { it.isDigit() })) return null
                second = clockPart(whole, maxDigits = 2) ?: return null
            }
        } else if ('.' in text) {
            // Dot separator only when unambiguous: exactly H.mm / HH.mm.
            val parts = text.split('.')
            if (parts.size != 2) return null
            hour = clockPart(parts[0], maxDigits = 2) ?: return null
            val minuteText = parts[1].trim()
            if (minuteText.length != 2) return null
            minute = clockPart(minuteText, maxDigits = 2) ?: return null
        } else {
            return null
        }
        if (hour !in 0..23 || minute !in 0..59 || second !in 0..59) return null
        return LocalTime.of(applySuffix(hour, suffix), minute, second)
    }

    /** Tolerant date parsing: `YYYY-MM-DD` (single-digit month/day allowed) or `D.M.YYYY`. */
    fun parseDate(raw: String?): LocalDate? {
        val text = normalize(raw) ?: return null
        runCatching { return LocalDate.parse(text) }
        val separator = when {
            '-' in text -> '-'
            '.' in text -> '.'
            '/' in text -> '/'
            else -> return null
        }
        val parts = text.split(separator).map { it.trim() }
        if (parts.size != 3 || parts.any { it.isEmpty() || !it.all { ch -> ch.isDigit() } }) return null
        val numbers = parts.map { it.toIntOrNull() ?: return null }
        val (year, month, day) = when {
            parts[0].length == 4 -> Triple(numbers[0], numbers[1], numbers[2])
            parts[2].length == 4 -> Triple(numbers[2], numbers[1], numbers[0])
            else -> return null
        }
        return runCatching { LocalDate.of(year, month, day) }.getOrNull()
    }

    fun isExplicitNow(raw: String?): Boolean {
        val text = normalize(raw) ?: return false
        return text.lowercase() in nowWords
    }

    /**
     * «נקבעה תזכורת להיום 16:00» / «נקבעה תזכורת למחר 04:00», otherwise the date.
     */
    fun confirmationText(fireAt: Instant, now: Instant): String {
        val fire = fireAt.atZone(Times.zone)
        val today = now.atZone(Times.zone).toLocalDate()
        return when (fire.toLocalDate()) {
            today -> "נקבעה תזכורת להיום " + timeFormatter.format(fire)
            today.plusDays(1) -> "נקבעה תזכורת למחר " + timeFormatter.format(fire)
            else -> "נקבעה תזכורת ל-" + dateTimeFormatter.format(fire)
        }
    }

    fun nextAfter(fireAt: Instant, recurrence: Recurrence): Instant {
        val zoned = fireAt.atZone(Times.zone)
        return when (recurrence.type) {
            "daily" -> zoned.plusDays(1).toInstant()
            "weekly" -> nextWeekday(zoned, recurrence.days.ifEmpty { listOf(zoned.dayOfWeek.value) })
            "monthly" -> nextMonth(zoned, recurrence.day ?: zoned.dayOfMonth)
            "yearly" -> nextYear(zoned, recurrence.month ?: zoned.monthValue, recurrence.day ?: zoned.dayOfMonth)
            else -> zoned.plusDays(1).toInstant()
        }
    }

    fun inQuietHours(time: LocalTime, start: LocalTime, end: LocalTime): Boolean {
        return if (!start.isAfter(end)) {
            !time.isBefore(start) && time.isBefore(end)
        } else {
            !time.isBefore(start) || time.isBefore(end)
        }
    }

    fun encode(recurrence: Recurrence?): String? = when (recurrence?.type) {
        null -> null
        "daily" -> "daily"
        "weekly" -> "weekly:" + recurrence.days.filter { it in 1..7 }.distinct().sorted().joinToString(",")
        "monthly" -> "monthly:${(recurrence.day ?: 1).coerceIn(1, 31)}"
        "yearly" -> "yearly:${(recurrence.month ?: 1).coerceIn(1, 12)}-${(recurrence.day ?: 1).coerceIn(1, 31)}"
        else -> null
    }

    fun decode(raw: String?): Recurrence? {
        val text = raw?.trim().orEmpty()
        if (text.isEmpty()) return null
        val parts = text.split(":", limit = 2)
        return when (parts[0]) {
            "daily" -> Recurrence("daily")
            "weekly" -> Recurrence("weekly", days = parts.getOrNull(1).orEmpty().split(",").mapNotNull { it.toIntOrNull() })
            "monthly" -> Recurrence("monthly", day = parts.getOrNull(1)?.toIntOrNull())
            "yearly" -> {
                val bits = parts.getOrNull(1).orEmpty().split("-")
                Recurrence("yearly", month = bits.getOrNull(0)?.toIntOrNull(), day = bits.getOrNull(1)?.toIntOrNull())
            }
            else -> null
        }
    }

    fun parseList(array: JsonArray?): List<SpokenWhen> {
        if (array == null) return emptyList()
        return array.mapNotNull { element ->
            val obj = runCatching { element.jsonObject }.getOrNull() ?: return@mapNotNull null
            parseOne(obj)
        }
    }

    fun partTime(part: DayPart): LocalTime = when (part) {
        DayPart.MORNING -> morning
        DayPart.NOON -> noon
        DayPart.EVENING -> evening
    }

    private fun parseOne(obj: JsonObject): SpokenWhen {
        val rawDate = obj.string("date")
        val rawTime = obj.string("time")
        val rawIso = obj.string("at_iso_local")

        val explicitNow = truthy(obj.string("now")) || truthy(obj.string("immediate")) ||
            truthy(obj.string("said_now")) || truthy(obj.string("remind_now")) ||
            isExplicitNow(rawTime) || isExplicitNow(rawIso)

        val parsedDate = rawDate?.let { parseDate(it) }
        val invalidDate = rawDate != null && parsedDate == null

        val parsedTime = if (isExplicitNow(rawTime)) null else rawTime?.let { parseClockTime(it) }
        val invalidTime = rawTime != null && !isExplicitNow(rawTime) && parsedTime == null

        val iso = if (isExplicitNow(rawIso)) null else rawIso?.let { parseIsoLocal(it) }
        val invalidIso = iso?.invalid == true

        var time = parsedTime ?: iso?.time
        val date = parsedDate ?: iso?.date

        val ambiguousRaw = obj.int("ambiguous_hour")
        var ambiguous: Int? = null
        var invalidAmbiguous = false
        when {
            ambiguousRaw == null || ambiguousRaw == 0 -> Unit
            ambiguousRaw in 1..12 -> ambiguous = ambiguousRaw
            // 13-23 is not ambiguous at all; treat it as that hour on the clock.
            ambiguousRaw in 13..23 -> if (time == null) time = LocalTime.of(ambiguousRaw ?: 0, 0)
            else -> invalidAmbiguous = true
        }

        val part = when (obj.string("day_part")?.lowercase()) {
            "morning", "בוקר" -> DayPart.MORNING
            "noon", "צהריים", "צהרים" -> DayPart.NOON
            "evening", "ערב" -> DayPart.EVENING
            else -> null
        }

        val amountRaw = obj.int("relative_amount")
        val unit = when (obj.string("relative_unit")?.lowercase()) {
            "minutes", "minute", "דקות", "דקה" -> RelativeUnit.MINUTES
            "hours", "hour", "שעות", "שעה" -> RelativeUnit.HOURS
            else -> null
        }
        val amount = amountRaw?.toLong()?.takeIf { it > 0 }
        val invalidRelative = (amountRaw != null && amountRaw < 0) ||
            (amount != null && unit == null) ||
            (amountRaw == 0 && unit != null)

        val kind = when (obj.string("kind")?.lowercase()) {
            "ring", "alarm", "צלצול", "שעון מעורר" -> ReminderKind.RING
            else -> ReminderKind.NOTIFY
        }
        return SpokenWhen(
            date = date,
            time = time,
            ambiguousHour = if (time == null) ambiguous else null,
            dayPart = if (time == null && ambiguous == null) part else null,
            relativeAmount = amount,
            relativeUnit = if (amount != null) unit else null,
            saidToday = truthy(obj.string("said_today")),
            kind = kind,
            recurrence = recurrenceOf(obj),
            explicitNow = explicitNow,
            // An explicit "now" wins over any garbled accompanying fields.
            unparseable = !explicitNow &&
                (invalidDate || invalidTime || invalidIso || invalidAmbiguous || invalidRelative),
        )
    }

    private fun recurrenceOf(obj: JsonObject): Recurrence? {
        val type = obj.string("recurrence_type").orEmpty()
        if (type.isBlank() || type == "none") return null
        val days = obj.string("weekdays").orEmpty().split(",").mapNotNull { it.trim().toIntOrNull() }.filter { it in 1..7 }
        return Recurrence(
            type = type,
            days = days,
            day = obj.int("month_day"),
            month = obj.int("month"),
        )
    }

    private fun placeClock(clock: LocalTime, now: ZonedDateTime, date: LocalDate?, saidToday: Boolean): ResolvedReminder {
        val day = date ?: now.toLocalDate()
        val candidate = day.atTime(clock).atZone(Times.zone)
        val passed = !candidate.isAfter(now)
        if (date == null) {
            if (!passed) return ResolvedReminder(candidate.toInstant(), false, ReminderKind.NOTIFY, null)
            if (saidToday) return ResolvedReminder(now.toInstant(), true, ReminderKind.NOTIFY, null)
            return ResolvedReminder(candidate.plusDays(1).toInstant(), false, ReminderKind.NOTIFY, null)
        }
        if (passed && (saidToday || date == now.toLocalDate())) {
            return ResolvedReminder(now.toInstant(), true, ReminderKind.NOTIFY, null)
        }
        return ResolvedReminder(candidate.toInstant(), false, ReminderKind.NOTIFY, null)
    }

    private fun nearestAmbiguous(hour: Int, now: ZonedDateTime, date: LocalDate?, saidToday: Boolean): ResolvedReminder {
        val h = hour.coerceIn(1, 12)
        val morningHour = if (h == 12) LocalTime.MIDNIGHT else LocalTime.of(h, 0)
        val eveningHour = if (h == 12) LocalTime.NOON else LocalTime.of(h + 12, 0)
        if (date != null) {
            val chosen = listOf(morningHour, eveningHour).map { date.atTime(it).atZone(Times.zone) }
                .filter { it.isAfter(now) }
                .minByOrNull { it.toInstant() }
            if (chosen != null) return ResolvedReminder(chosen.toInstant(), false, ReminderKind.NOTIFY, null)
            if (saidToday || date == now.toLocalDate()) return ResolvedReminder(now.toInstant(), true, ReminderKind.NOTIFY, null)
            return ResolvedReminder(date.plusDays(1).atTime(morningHour).atZone(Times.zone).toInstant(), false, ReminderKind.NOTIFY, null)
        }
        val options = listOf(morningHour, eveningHour).flatMap { clock ->
            listOf(now.toLocalDate(), now.toLocalDate().plusDays(1)).map { day -> day.atTime(clock).atZone(Times.zone) }
        }.filter { it.isAfter(now) }
        val chosen = options.minBy { it.toInstant() }
        if (saidToday && chosen.toLocalDate() != now.toLocalDate()) {
            return ResolvedReminder(now.toInstant(), true, ReminderKind.NOTIFY, null)
        }
        return ResolvedReminder(chosen.toInstant(), false, ReminderKind.NOTIFY, null)
    }

    private fun nextWeekday(after: ZonedDateTime, days: List<Int>): Instant {
        val wanted = days.filter { it in 1..7 }.ifEmpty { listOf(after.dayOfWeek.value) }.toSet()
        var cursor = after.plusDays(1)
        repeat(14) {
            if (cursor.dayOfWeek.value in wanted) return cursor.toInstant()
            cursor = cursor.plusDays(1)
        }
        return after.plusWeeks(1).toInstant()
    }

    private fun nextMonth(after: ZonedDateTime, day: Int): Instant {
        val next = after.toLocalDate().plusMonths(1)
        val safe = day.coerceIn(1, next.lengthOfMonth())
        return next.withDayOfMonth(safe).atTime(after.toLocalTime()).atZone(Times.zone).toInstant()
    }

    private fun nextYear(after: ZonedDateTime, month: Int, day: Int): Instant {
        val safeMonth = month.coerceIn(1, 12)
        var year = after.year
        val thisYear = dateOrClamp(year, safeMonth, day).atTime(after.toLocalTime()).atZone(Times.zone)
        if (!thisYear.isAfter(after)) year += 1
        return dateOrClamp(year, safeMonth, day).atTime(after.toLocalTime()).atZone(Times.zone).toInstant()
    }

    private fun dateOrClamp(year: Int, month: Int, day: Int): LocalDate {
        val length = YearMonth.of(year, month).lengthOfMonth()
        return LocalDate.of(year, month, day.coerceIn(1, length))
    }

    private data class IsoParts(val date: LocalDate?, val time: LocalTime?, val invalid: Boolean)

    /**
     * `at_iso_local` extraction with the same tolerant clock parsing: full
     * offset datetimes, `2026-12-22T4:00`, `2026-12-22 9:30`, a bare date
     * (no time) or a bare clock time are all understood; a present but
     * impossible date/time (e.g. `2026-12-22T25:00`) is flagged invalid.
     */
    private fun parseIsoLocal(raw: String): IsoParts {
        val text = normalize(raw) ?: return IsoParts(null, null, invalid = true)
        runCatching {
            val zoned = OffsetDateTime.parse(text).atZoneSameInstant(Times.zone)
            return IsoParts(zoned.toLocalDate(), zoned.toLocalTime().withNano(0), invalid = false)
        }
        runCatching {
            val zoned = Instant.parse(text).atZone(Times.zone)
            return IsoParts(zoned.toLocalDate(), zoned.toLocalTime().withNano(0), invalid = false)
        }
        runCatching {
            val local = LocalDateTime.parse(text)
            return IsoParts(local.toLocalDate(), local.toLocalTime().withNano(0), invalid = false)
        }
        // A bare clock time, possibly with a Hebrew prefix (בשעה 16:00).
        parseClockTime(text)?.let { return IsoParts(null, it, invalid = false) }
        val separator = text.indexOfFirst { it == 'T' || it == 't' || it == ' ' }
        if (separator > 0) {
            val datePart = text.substring(0, separator)
            var timePart = text.substring(separator + 1).trim()
            val date = parseDate(datePart)
            var offset: ZoneOffset? = null
            var offsetInvalid = false
            when {
                timePart.endsWith("Z") || timePart.endsWith("z") -> {
                    offset = ZoneOffset.UTC
                    timePart = timePart.dropLast(1).trim()
                }
                else -> {
                    val signIndex = timePart.indexOfLast { it == '+' || it == '-' }
                    if (signIndex > 0) {
                        val offsetText = timePart.substring(signIndex)
                        offset = parseOffset(offsetText)
                        if (offset == null) offsetInvalid = true
                        timePart = timePart.substring(0, signIndex).trim()
                    }
                }
            }
            val time = parseClockTime(timePart)
            if (date == null || time == null || offsetInvalid) return IsoParts(date, time, invalid = true)
            val zoneOffset = offset
            return if (zoneOffset != null) {
                val zoned = OffsetDateTime.of(date, time, zoneOffset).atZoneSameInstant(Times.zone)
                IsoParts(zoned.toLocalDate(), zoned.toLocalTime(), invalid = false)
            } else {
                IsoParts(date, time, invalid = false)
            }
        }
        parseDate(text)?.let { return IsoParts(it, null, invalid = false) }
        parseClockTime(text)?.let { return IsoParts(null, it, invalid = false) }
        return IsoParts(null, null, invalid = true)
    }

    private fun parseOffset(text: String): ZoneOffset? {
        // +02, +0200 or +02:00 (sign included in [text]).
        val sign = if (text.startsWith("-")) -1 else 1
        val body = text.drop(1)
        val parts = body.split(':')
        val hours: Int
        val minutes: Int
        when {
            parts.size == 2 -> {
                hours = clockPart(parts[0], maxDigits = 2) ?: return null
                minutes = clockPart(parts[1], maxDigits = 2) ?: return null
            }
            body.length == 4 && body.all { it.isDigit() } -> {
                hours = body.substring(0, 2).toInt()
                minutes = body.substring(2, 4).toInt()
            }
            body.length in 1..2 && body.all { it.isDigit() } -> {
                hours = body.toInt()
                minutes = 0
            }
            else -> return null
        }
        if (hours !in 0..18 || minutes !in 0..59) return null
        return runCatching { ZoneOffset.ofHoursMinutes(sign * hours, sign * minutes) }.getOrNull()
    }

    private enum class SuffixHint { MORNING, AFTERNOON, NIGHT }

    private val suffixHints: List<Pair<String, SuffixHint>> = listOf(
        "אחר הצהריים" to SuffixHint.AFTERNOON,
        "לפני הצהריים" to SuffixHint.MORNING,
        "בצהריים" to SuffixHint.AFTERNOON,
        "בצהרים" to SuffixHint.AFTERNOON,
        "אחה״צ" to SuffixHint.AFTERNOON,
        "אחה\"צ" to SuffixHint.AFTERNOON,
        "לפנה״צ" to SuffixHint.MORNING,
        "לפנה\"צ" to SuffixHint.MORNING,
        "בבוקר" to SuffixHint.MORNING,
        "בערב" to SuffixHint.AFTERNOON,
        "בלילה" to SuffixHint.NIGHT,
        "am" to SuffixHint.MORNING,
        "pm" to SuffixHint.AFTERNOON,
        "AM" to SuffixHint.MORNING,
        "PM" to SuffixHint.AFTERNOON,
    )

    private fun applySuffix(hour: Int, hint: SuffixHint?): Int = when (hint) {
        null -> hour
        SuffixHint.MORNING -> if (hour == 12) 0 else hour
        SuffixHint.AFTERNOON -> if (hour in 1..11) hour + 12 else hour
        // 9 בלילה is 21:00, but 2 בלילה stays 02:00.
        SuffixHint.NIGHT -> when {
            hour == 12 -> 0
            hour in 7..11 -> hour + 12
            else -> hour
        }
    }

    private fun stripHebrewPrefixes(text: String): String {
        var current = text.trim()
        var stripped = true
        while (stripped && current.isNotEmpty()) {
            stripped = false
            for (prefix in listOf("בשעה", "השעה", "שעה", "ב\u05BE", "ל\u05BE", "ב-", "ל-", "ב", "ל", "מ")) {
                if (!current.startsWith(prefix)) continue
                val rest = current.substring(prefix.length).trimStart(' ', '-', '\u05BE', ':')
                if (rest.isNotEmpty() && rest.first().isDigit()) {
                    current = rest
                    stripped = true
                    break
                }
            }
        }
        return current
    }

    private fun clockPart(raw: String, maxDigits: Int): Int? {
        val text = raw.trim()
        if (text.isEmpty() || text.length > maxDigits || !text.all { it.isDigit() }) return null
        return text.toIntOrNull()
    }

    private fun normalize(raw: String?): String? {
        if (raw == null) return null
        val builder = StringBuilder(raw.length)
        for (ch in raw) {
            when {
                ch == '\u00A0' || ch == '\u202F' -> builder.append(' ')
                ch == '\u200F' || ch == '\u200E' || ch == '\uFEFF' -> Unit
                ch == '\uFF1A' -> builder.append(':')
                ch == '\uFF0E' -> builder.append('.')
                ch in '\u0660'..'\u0669' -> builder.append('0' + (ch - '\u0660'))
                ch in '\u06F0'..'\u06F9' -> builder.append('0' + (ch - '\u06F0'))
                else -> builder.append(ch)
            }
        }
        return builder.toString().trim().takeIf { it.isNotEmpty() && it != "null" }
    }

    private fun truthy(raw: String?): Boolean {
        val text = raw?.trim()?.lowercase() ?: return false
        return text in setOf("yes", "true", "כן")
    }

    private fun JsonObject.string(key: String): String? =
        this[key]?.jsonPrimitive?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() && it != "null" }

    private fun JsonObject.int(key: String): Int? =
        this[key]?.jsonPrimitive?.intOrNull ?: string(key)?.toIntOrNull()

    private const val MAX_RELATIVE_MINUTES = 5_256_000L // about ten years
    private const val MAX_RELATIVE_HOURS = 87_600L // about ten years
}

fun kotlinx.serialization.json.JsonElement.asReminderArray(): JsonArray? =
    runCatching { jsonArray }.getOrNull()
