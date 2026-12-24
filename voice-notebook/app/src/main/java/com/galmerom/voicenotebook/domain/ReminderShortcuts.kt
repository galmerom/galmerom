package com.galmerom.voicenotebook.domain

import java.time.Instant
import java.time.LocalTime

enum class ReminderShortcut(val label: String) {
    IN_ONE_HOUR("בעוד שעה"),
    THIS_EVENING("הערב"),
    TOMORROW_MORNING("מחר בבוקר"),
    IN_ONE_WEEK("בעוד שבוע"),
}

object ReminderShortcuts {
    val evening: LocalTime = LocalTime.of(19, 0)
    val morning: LocalTime = LocalTime.of(8, 0)

    fun resolve(shortcut: ReminderShortcut, now: Instant): Instant {
        val zoned = now.atZone(Times.zone)
        return when (shortcut) {
            ReminderShortcut.IN_ONE_HOUR -> zoned.plusHours(1).toInstant()
            ReminderShortcut.THIS_EVENING -> {
                val today = zoned.toLocalDate().atTime(evening).atZone(Times.zone)
                if (zoned.toLocalTime().isAfter(evening)) today.plusDays(1).toInstant() else today.toInstant()
            }
            ReminderShortcut.TOMORROW_MORNING ->
                zoned.toLocalDate().plusDays(1).atTime(morning).atZone(Times.zone).toInstant()
            ReminderShortcut.IN_ONE_WEEK -> zoned.plusWeeks(1).toInstant()
        }
    }
}
