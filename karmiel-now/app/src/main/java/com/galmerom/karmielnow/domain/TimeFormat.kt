package com.galmerom.karmielnow.domain

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val clockFormatter = DateTimeFormatter.ofPattern("HH:mm", Locale.US)
private val shortDateFormatter = DateTimeFormatter.ofPattern("d.M", Locale.US)
private val dayMonthYear = DateTimeFormatter.ofPattern("dd.MM.yyyy", Locale.US)

private val HEBREW_WEEKDAY = mapOf(
    DayOfWeek.SUNDAY to "יום ראשון",
    DayOfWeek.MONDAY to "יום שני",
    DayOfWeek.TUESDAY to "יום שלישי",
    DayOfWeek.WEDNESDAY to "יום רביעי",
    DayOfWeek.THURSDAY to "יום חמישי",
    DayOfWeek.FRIDAY to "יום שישי",
    DayOfWeek.SATURDAY to "שבת",
)

fun formatClock(epochMillis: Long, zone: ZoneId = JERUSALEM): String =
    Instant.ofEpochMilli(epochMillis).atZone(zone).format(clockFormatter)

fun formatDate(epochMillis: Long, zone: ZoneId = JERUSALEM): String =
    Instant.ofEpochMilli(epochMillis).atZone(zone).format(dayMonthYear)

fun formatFeedStamp(epochMillis: Long, now: Long = System.currentTimeMillis(), zone: ZoneId = JERUSALEM): String {
    val moment = Instant.ofEpochMilli(epochMillis).atZone(zone)
    val clock = moment.format(clockFormatter)
    val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
    return if (moment.toLocalDate() == today) clock else "$clock  ·  ${moment.format(shortDateFormatter)}"
}

fun formatEventWhen(epochMillis: Long, zone: ZoneId = JERUSALEM): String {
    val moment = Instant.ofEpochMilli(epochMillis).atZone(zone)
    val weekday = HEBREW_WEEKDAY[moment.dayOfWeek].orEmpty()
    return "$weekday, ${moment.format(shortDateFormatter)} · ${moment.format(clockFormatter)}"
}

fun hebrewWeekday(date: LocalDate): String = HEBREW_WEEKDAY[date.dayOfWeek].orEmpty()

/** «עודכן לפני…» from a UTC instant, phrased in Hebrew and measured in Jerusalem wall time. */
fun freshnessLabel(updatedAt: Long?, now: Long = System.currentTimeMillis()): String {
    if (updatedAt == null || updatedAt <= 0L) return "אין עדכון"
    val delta = now - updatedAt
    if (delta < 60_000L) return "עודכן עכשיו"
    val minutes = delta / 60_000L
    if (minutes < 60) {
        return if (minutes == 1L) "עודכן לפני דקה" else "עודכן לפני $minutes דקות"
    }
    val hours = delta / 3_600_000L
    if (hours < 24) {
        return if (hours == 1L) "עודכן לפני שעה" else "עודכן לפני $hours שעות"
    }
    return "עודכן ב־${formatFeedStamp(updatedAt, now)}"
}
