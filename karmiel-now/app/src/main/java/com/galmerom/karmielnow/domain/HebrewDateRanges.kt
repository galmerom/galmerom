package com.galmerom.karmielnow.domain

import java.time.Instant
import java.time.LocalDate
import java.time.temporal.ChronoUnit

private val HEBREW_MONTH = listOf(
    "בינואר",
    "בפברואר",
    "במרץ",
    "באפריל",
    "במאי",
    "ביוני",
    "ביולי",
    "באוגוסט",
    "בספטמבר",
    "באוקטובר",
    "בנובמבר",
    "בדצמבר",
)

/** Civil dates from epoch millis in Asia/Jerusalem, deduped and sorted. */
fun localDatesFromMillis(moments: List<Long>): List<LocalDate> =
    moments.filter { it > 0L }
        .map { Instant.ofEpochMilli(it).atZone(JERUSALEM).toLocalDate() }
        .distinct()
        .sorted()

fun localDatesFromYmd(ymd: List<String>): List<LocalDate> =
    ymd.mapNotNull { runCatching { LocalDate.parse(it.trim()) }.getOrNull() }.distinct().sorted()

/**
 * Merge consecutive and overlapping civil dates into compact Hebrew ranges, e.g.
 * `14–17 בדצמבר, 21–24 בדצמבר, 28–31 בדצמבר`.
 */
fun compactHebrewDateRanges(dates: List<LocalDate>): String {
    if (dates.isEmpty()) return ""
    val sorted = dates.distinct().sorted()
    val runs = mutableListOf<Pair<LocalDate, LocalDate>>()
    var start = sorted.first()
    var end = start
    for (i in 1 until sorted.size) {
        val day = sorted[i]
        if (ChronoUnit.DAYS.between(end, day) <= 1L) {
            end = day
        } else {
            runs += start to end
            start = day
            end = day
        }
    }
    runs += start to end
    return runs.joinToString(", ") { (a, b) -> formatHebrewRun(a, b) }
}

fun compactHebrewDateRangesFromMillis(moments: List<Long>): String =
    compactHebrewDateRanges(localDatesFromMillis(moments))

fun compactHebrewDateRangesFromYmd(ymd: List<String>): String =
    compactHebrewDateRanges(localDatesFromYmd(ymd))

private fun formatHebrewRun(start: LocalDate, end: LocalDate): String {
    if (start == end) return "${start.dayOfMonth} ${monthName(start)}"
    return if (start.month == end.month && start.year == end.year) {
        "${start.dayOfMonth}–${end.dayOfMonth} ${monthName(start)}"
    } else {
        "${start.dayOfMonth} ${monthName(start)} – ${end.dayOfMonth} ${monthName(end)}"
    }
}

private fun monthName(day: LocalDate): String = HEBREW_MONTH[day.monthValue - 1]