package com.galmerom.voicenotebook

import com.galmerom.voicenotebook.domain.ReminderShortcut
import com.galmerom.voicenotebook.domain.ReminderShortcuts
import java.time.Instant
import java.time.OffsetDateTime
import org.junit.Assert.assertEquals
import org.junit.Test

class ReminderShortcutsTest {
    @Test
    fun shortcutsFromMorning() {
        val now = OffsetDateTime.parse("2026-12-02T10:15:00+02:00").toInstant()
        assertEquals(
            OffsetDateTime.parse("2026-12-02T11:15:00+02:00").toInstant(),
            ReminderShortcuts.resolve(ReminderShortcut.IN_ONE_HOUR, now),
        )
        assertEquals(
            OffsetDateTime.parse("2026-12-02T19:00:00+02:00").toInstant(),
            ReminderShortcuts.resolve(ReminderShortcut.THIS_EVENING, now),
        )
        assertEquals(
            OffsetDateTime.parse("2026-12-03T08:00:00+02:00").toInstant(),
            ReminderShortcuts.resolve(ReminderShortcut.TOMORROW_MORNING, now),
        )
        assertEquals(
            OffsetDateTime.parse("2026-12-09T10:15:00+02:00").toInstant(),
            ReminderShortcuts.resolve(ReminderShortcut.IN_ONE_WEEK, now),
        )
    }

    @Test
    fun eveningStaysTodayAtExactlySeven() {
        val now = OffsetDateTime.parse("2026-12-02T19:00:00+02:00").toInstant()
        assertEquals(
            OffsetDateTime.parse("2026-12-02T19:00:00+02:00").toInstant(),
            ReminderShortcuts.resolve(ReminderShortcut.THIS_EVENING, now),
        )
    }

    @Test
    fun eveningMovesToTomorrowAfterSeven() {
        val now = OffsetDateTime.parse("2026-12-02T19:01:00+02:00").toInstant()
        assertEquals(
            OffsetDateTime.parse("2026-12-03T19:00:00+02:00").toInstant(),
            ReminderShortcuts.resolve(ReminderShortcut.THIS_EVENING, now),
        )
    }

    @Test
    fun oneHourCrossesMidnight() {
        val now = Instant.parse("2026-12-02T21:30:00Z")
        assertEquals(
            Instant.parse("2026-12-02T22:30:00Z"),
            ReminderShortcuts.resolve(ReminderShortcut.IN_ONE_HOUR, now),
        )
    }
}
