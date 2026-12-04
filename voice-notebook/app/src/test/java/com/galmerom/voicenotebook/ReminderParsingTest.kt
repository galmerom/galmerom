package com.galmerom.voicenotebook

import com.galmerom.voicenotebook.domain.DayPart
import com.galmerom.voicenotebook.domain.Recurrence
import com.galmerom.voicenotebook.domain.RelativeUnit
import com.galmerom.voicenotebook.domain.ReminderKind
import com.galmerom.voicenotebook.domain.ReminderParsing
import com.galmerom.voicenotebook.domain.SpokenWhen
import java.time.Instant
import java.time.LocalTime
import java.time.OffsetDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReminderParsingTest {
    private val morning = OffsetDateTime.parse("2026-12-02T10:15:00+02:00").toInstant()

    @Test
    fun timeWithoutADayUsesTheNextOccurrence() {
        val later = ReminderParsing.resolve(SpokenWhen(time = LocalTime.of(20, 0)), morning)
        assertEquals(instant("2026-12-02T20:00:00+02:00"), later.fireAt)
        assertFalse(later.immediate)
        val earlier = ReminderParsing.resolve(SpokenWhen(time = LocalTime.of(8, 0)), morning)
        assertEquals(instant("2026-12-03T08:00:00+02:00"), earlier.fireAt)
    }

    @Test
    fun ambiguousHourPicksTheNearestFuture() {
        val afternoon = ReminderParsing.resolve(SpokenWhen(ambiguousHour = 8), morning)
        assertEquals(instant("2026-12-02T20:00:00+02:00"), afternoon.fireAt)
        val night = OffsetDateTime.parse("2026-12-02T21:00:00+02:00").toInstant()
        val nextMorning = ReminderParsing.resolve(SpokenWhen(ambiguousHour = 8), night)
        assertEquals(instant("2026-12-03T08:00:00+02:00"), nextMorning.fireAt)
    }

    @Test
    fun relativeAndDayParts() {
        val relative = ReminderParsing.resolve(
            SpokenWhen(relativeAmount = 90, relativeUnit = RelativeUnit.MINUTES),
            morning,
        )
        assertEquals(instant("2026-12-02T11:45:00+02:00"), relative.fireAt)
        val evening = ReminderParsing.resolve(SpokenWhen(dayPart = DayPart.EVENING), morning)
        assertEquals(instant("2026-12-02T20:00:00+02:00"), evening.fireAt)
        val passedMorning = ReminderParsing.resolve(SpokenWhen(dayPart = DayPart.MORNING), morning)
        assertEquals(instant("2026-12-03T08:00:00+02:00"), passedMorning.fireAt)
    }

    @Test
    fun todayAlreadyPassedFiresImmediately() {
        val resolved = ReminderParsing.resolve(
            SpokenWhen(time = LocalTime.of(8, 0), saidToday = true, kind = ReminderKind.RING),
            morning,
        )
        assertTrue(resolved.immediate)
        assertEquals(morning, resolved.fireAt)
    }

    @Test
    fun recurrenceAndQuietHours() {
        val daily = ReminderParsing.nextAfter(instant("2026-12-02T20:00:00+02:00"), Recurrence("daily"))
        assertEquals(instant("2026-12-03T20:00:00+02:00"), daily)
        val weekly = ReminderParsing.nextAfter(
            instant("2026-12-02T20:00:00+02:00"),
            Recurrence("weekly", days = listOf(1)),
        )
        assertEquals(instant("2026-12-07T20:00:00+02:00"), weekly)
        assertTrue(ReminderParsing.inQuietHours(LocalTime.of(23, 0), LocalTime.of(22, 0), LocalTime.of(8, 0)))
        assertTrue(ReminderParsing.inQuietHours(LocalTime.of(7, 0), LocalTime.of(22, 0), LocalTime.of(8, 0)))
        assertFalse(ReminderParsing.inQuietHours(LocalTime.of(8, 0), LocalTime.of(22, 0), LocalTime.of(8, 0)))
        assertFalse(ReminderParsing.inQuietHours(LocalTime.of(21, 0), LocalTime.of(22, 0), LocalTime.of(8, 0)))
    }

    private fun instant(text: String): Instant = OffsetDateTime.parse(text).toInstant()
}
