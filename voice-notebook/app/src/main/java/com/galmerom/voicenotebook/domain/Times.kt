package com.galmerom.voicenotebook.domain

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

object Times {
    val zone: ZoneId = ZoneId.of("Asia/Jerusalem")
    private val formatter = DateTimeFormatter.ofPattern("d.M.yyyy HH:mm")

    fun format(instant: Instant): String = formatter.format(instant.atZone(zone))
}
