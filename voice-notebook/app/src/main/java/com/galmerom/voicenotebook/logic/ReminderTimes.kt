package com.galmerom.voicenotebook.logic

import java.time.DateTimeException
import java.time.Instant
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.ZonedDateTime

/**
 * Local-time shortcuts shown on the idea screen. "Tonight" is 20:00 today when
 * that moment is still ahead, otherwise 20:00 tomorrow. "Tomorrow" is the next
 * calendar date at 09:00, even in the early morning.
 */
object ReminderTimes {
    fun inOneHour(now: ZonedDateTime): ZonedDateTime = now.plusHours(1)

    fun tonightAt20(now: ZonedDateTime): ZonedDateTime {
        val todayAt20 = now.toLocalDate().atTime(20, 0).atZone(now.zone)
        return if (now.isBefore(todayAt20)) todayAt20 else todayAt20.plusDays(1)
    }

    fun tomorrowAt9(now: ZonedDateTime): ZonedDateTime =
        now.toLocalDate().plusDays(1).atTime(9, 0).atZone(now.zone)

    fun inOneWeek(now: ZonedDateTime): ZonedDateTime = now.plusWeeks(1)

    /** Accepts an offset ISO string, or a local date-time interpreted in [zone]. */
    fun parseIso(raw: String?, zone: ZoneId): Instant? {
        if (raw.isNullOrBlank() || raw.equals("null", ignoreCase = true)) return null
        val text = raw.trim()
        try {
            return OffsetDateTime.parse(text).toInstant()
        } catch (_: DateTimeException) {
            // Fall through to a zone-less local date-time.
        }
        return try {
            LocalDateTime.parse(text).atZone(zone).toInstant()
        } catch (_: DateTimeException) {
            null
        }
    }
}
