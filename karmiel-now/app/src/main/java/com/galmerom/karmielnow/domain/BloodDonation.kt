package com.galmerom.karmielnow.domain

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.ResolverStyle

private val BLOOD_DATE_FORMAT: DateTimeFormatter =
    DateTimeFormatter.ofPattern("uuuu-MM-dd").withResolverStyle(ResolverStyle.STRICT)

/**
 * Relative-day line for a blood-donation drive, e.g. «היום», «מחר»,
 * «יום חמישי הקרוב» (2–6 days ahead) or «יום שני הבא» (7+ days ahead).
 *
 * [dateText] is the drive date as `YYYY-MM-DD`; [today] is the current date
 * in Asia/Jerusalem (the caller supplies it, so this stays a pure function).
 * Returns null when [dateText] is not a valid `YYYY-MM-DD` date, and also
 * for a date already in the past — in both cases the card is shown without
 * a relative line, exactly as before.
 */
fun bloodDonationRelativeDay(dateText: String, today: LocalDate): String? {
    val text = dateText.trim()
    if (!isIsoDateShape(text)) return null
    val date = runCatching { LocalDate.parse(text, BLOOD_DATE_FORMAT) }.getOrNull() ?: return null
    return when (val daysAhead = date.toEpochDay() - today.toEpochDay()) {
        0L -> "היום"
        1L -> "מחר"
        in 2L..6L -> "${weekdayName(date.dayOfWeek)} ${nearSuffix(date.dayOfWeek)}"
        else -> if (daysAhead >= 7L) "${weekdayName(date.dayOfWeek)} ${farSuffix(date.dayOfWeek)}" else null
    }
}

private fun isIsoDateShape(text: String): Boolean =
    text.length == 10 &&
        text[4] == '-' &&
        text[7] == '-' &&
        text.withIndex().all { (index, char) -> index == 4 || index == 7 || char.isDigit() }

private fun weekdayName(day: DayOfWeek): String = when (day) {
    DayOfWeek.SUNDAY -> "יום ראשון"
    DayOfWeek.MONDAY -> "יום שני"
    DayOfWeek.TUESDAY -> "יום שלישי"
    DayOfWeek.WEDNESDAY -> "יום רביעי"
    DayOfWeek.THURSDAY -> "יום חמישי"
    DayOfWeek.FRIDAY -> "יום שישי"
    DayOfWeek.SATURDAY -> "שבת"
}

// «שבת» is feminine, so it takes «הקרובה» / «הבאה» instead of «הקרוב» / «הבא».
private fun nearSuffix(day: DayOfWeek): String = if (day == DayOfWeek.SATURDAY) "הקרובה" else "הקרוב"

private fun farSuffix(day: DayOfWeek): String = if (day == DayOfWeek.SATURDAY) "הבאה" else "הבא"
