package com.galmerom.voicenotebook.ui

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val clock: DateTimeFormatter =
    DateTimeFormatter.ofPattern("EEE d.M.yyyy HH:mm", Locale.forLanguageTag("he-IL"))

fun formatWhen(epochMs: Long): String =
    clock.format(Instant.ofEpochMilli(epochMs).atZone(ZoneId.systemDefault()))

fun formatElapsed(ms: Long): String {
    val total = (ms / 1000).coerceAtLeast(0)
    return "%d:%02d".format(total / 60, total % 60)
}

fun formatDuration(ms: Long): String = if (ms <= 0) "" else formatElapsed(ms)
