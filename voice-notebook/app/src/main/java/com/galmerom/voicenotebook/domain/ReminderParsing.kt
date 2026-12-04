package com.galmerom.voicenotebook.domain

import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.ZonedDateTime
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

    fun resolve(spoken: SpokenWhen, now: Instant): ResolvedReminder {
        val zoned = now.atZone(Times.zone)
        val amount = spoken.relativeAmount
        val unit = spoken.relativeUnit
        if (amount != null && amount > 0 && unit != null) {
            val fire = when (unit) {
                RelativeUnit.MINUTES -> zoned.plusMinutes(amount)
                RelativeUnit.HOURS -> zoned.plusHours(amount)
            }
            return ResolvedReminder(fire.toInstant(), false, spoken.kind, spoken.recurrence)
        }
        val clock = when {
            spoken.time != null -> spoken.time
            spoken.dayPart != null -> partTime(spoken.dayPart)
            spoken.ambiguousHour != null -> null
            else -> null
        }
        val fire = if (spoken.ambiguousHour != null && clock == null) {
            nearestAmbiguous(spoken.ambiguousHour, zoned, spoken.date, spoken.saidToday)
        } else if (clock != null) {
            placeClock(clock, zoned, spoken.date, spoken.saidToday)
        } else {
            ResolvedReminder(now, true, spoken.kind, spoken.recurrence)
        }
        return fire.copy(kind = spoken.kind, recurrence = spoken.recurrence)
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
        val date = obj.string("date")?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
        val time = obj.string("time")?.let { runCatching { LocalTime.parse(it) }.getOrNull() }
            ?: obj.string("at_iso_local")?.let { localTimeOf(it) }
        val isoDate = obj.string("at_iso_local")?.let { localDateOf(it) }
        val ambiguous = obj.int("ambiguous_hour")?.takeIf { it in 1..12 }
        val part = when (obj.string("day_part")) {
            "morning", "בוקר" -> DayPart.MORNING
            "noon", "צהריים" -> DayPart.NOON
            "evening", "ערב" -> DayPart.EVENING
            else -> null
        }
        val amount = obj.int("relative_amount")?.toLong()?.takeIf { it > 0 }
        val unit = when (obj.string("relative_unit")) {
            "minutes" -> RelativeUnit.MINUTES
            "hours" -> RelativeUnit.HOURS
            else -> null
        }
        val kind = if (obj.string("kind") == "ring") ReminderKind.RING else ReminderKind.NOTIFY
        return SpokenWhen(
            date = date ?: isoDate,
            time = time,
            ambiguousHour = if (time == null) ambiguous else null,
            dayPart = if (time == null && ambiguous == null) part else null,
            relativeAmount = amount,
            relativeUnit = if (amount != null) unit else null,
            saidToday = obj.string("said_today") == "yes",
            kind = kind,
            recurrence = recurrenceOf(obj),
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

    private fun localDateOf(iso: String): LocalDate? =
        runCatching { java.time.OffsetDateTime.parse(iso).atZoneSameInstant(Times.zone).toLocalDate() }
            .recoverCatching { LocalDate.parse(iso.take(10)) }
            .getOrNull()

    private fun localTimeOf(iso: String): LocalTime? =
        runCatching { java.time.OffsetDateTime.parse(iso).atZoneSameInstant(Times.zone).toLocalTime().withSecond(0).withNano(0) }
            .recoverCatching { LocalTime.parse(iso) }
            .getOrNull()

    private fun JsonObject.string(key: String): String? =
        this[key]?.jsonPrimitive?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() && it != "null" }

    private fun JsonObject.int(key: String): Int? =
        this[key]?.jsonPrimitive?.intOrNull ?: string(key)?.toIntOrNull()
}

fun kotlinx.serialization.json.JsonElement.asReminderArray(): JsonArray? =
    runCatching { jsonArray }.getOrNull()
