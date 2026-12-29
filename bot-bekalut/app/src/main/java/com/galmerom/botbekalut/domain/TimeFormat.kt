package com.galmerom.botbekalut.domain

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val hebrew = Locale.forLanguageTag("he")
private val clockFormatter = DateTimeFormatter.ofPattern("HH:mm", hebrew)
private val dayFormatter = DateTimeFormatter.ofPattern("EEEE, d 'ב'MMMM", hebrew)

fun formatClock(epochMillis: Long, zone: ZoneId = ZoneId.systemDefault()): String =
    Instant.ofEpochMilli(epochMillis).atZone(zone).format(clockFormatter)

fun formatDay(epochMillis: Long, zone: ZoneId = ZoneId.systemDefault()): String =
    Instant.ofEpochMilli(epochMillis).atZone(zone).format(dayFormatter)

fun localDayKey(epochMillis: Long, zone: ZoneId = ZoneId.systemDefault()): String =
    Instant.ofEpochMilli(epochMillis).atZone(zone).toLocalDate().toString()

private val dayMonthFormatter = DateTimeFormatter.ofPattern("dd.MM", hebrew)

/**
 * Day-divider pill text: «היום · 28.12» for today (same local date as [now] in
 * [zone]); for any other day the existing [formatDay] label, then « · », then
 * the date as `dd.MM` (for example «יום ראשון, 27 בדצמבר · 27.12»).
 */
fun dayDividerLabel(
    epochMillis: Long,
    now: Long = System.currentTimeMillis(),
    zone: ZoneId = ZoneId.systemDefault(),
): String {
    val moment = Instant.ofEpochMilli(epochMillis).atZone(zone)
    val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
    val date = moment.format(dayMonthFormatter)
    return if (moment.toLocalDate() == today) {
        "היום · $date"
    } else {
        "${formatDay(epochMillis, zone)} · $date"
    }
}

private val israelZone: ZoneId = ZoneId.of("Asia/Jerusalem")
private val shortDateFormatter = DateTimeFormatter.ofPattern("d.M", hebrew)

/** Broadcast time in Israel time: "HH:mm", plus "d.M" when the message is not from today. */
fun formatBroadcastStamp(epochMillis: Long, now: Long = System.currentTimeMillis()): String {
    val moment = Instant.ofEpochMilli(epochMillis).atZone(israelZone)
    val clock = moment.format(clockFormatter)
    val today = Instant.ofEpochMilli(now).atZone(israelZone).toLocalDate()
    return if (moment.toLocalDate() == today) clock else "$clock  \u00B7  ${moment.format(shortDateFormatter)}"
}
