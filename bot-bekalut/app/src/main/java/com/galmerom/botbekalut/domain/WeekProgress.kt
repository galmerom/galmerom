package com.galmerom.botbekalut.domain

import java.time.DayOfWeek
import java.time.ZonedDateTime
import java.time.temporal.ChronoUnit
import kotlin.math.roundToInt

private const val WEEK_HOURS = 168.0

/** Most recent Thursday 09:00 in [now]'s zone that is not after [now]. */
fun mostRecentThursdayNine(now: ZonedDateTime): ZonedDateTime {
    var anchor = now
        .with(DayOfWeek.THURSDAY)
        .withHour(9)
        .withMinute(0)
        .withSecond(0)
        .withNano(0)
    if (anchor.isAfter(now)) {
        anchor = anchor.minusWeeks(1)
    }
    return anchor
}

/** Elapsed percent of the Thursday 09:00 … +7d week containing [now] (0 at week start, 100 just before the next). */
fun computeWeekElapsedPercent(now: ZonedDateTime): Int {
    val start = mostRecentThursdayNine(now)
    val minutes = ChronoUnit.MINUTES.between(start, now).coerceAtLeast(0)
    val percent = minutes / (WEEK_HOURS * 60.0) * 100.0
    return percent.roundToInt().coerceIn(0, 100)
}