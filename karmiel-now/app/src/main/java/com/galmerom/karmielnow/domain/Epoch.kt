package com.galmerom.karmielnow.domain

import java.time.Instant
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeParseException
import java.util.Date

val JERUSALEM: ZoneId = ZoneId.of("Asia/Jerusalem")

/**
 * Firestore timestamps arrive as SDK Timestamp objects, epoch numbers, ISO strings,
 * or `{seconds, nanoseconds}` maps. Everything is returned as epoch milliseconds.
 */
fun epochMillis(value: Any?): Long? = when (value) {
    null -> null
    is Date -> value.time
    is Number -> normalizeEpoch(value.toLong())
    is String -> parseTimeString(value.trim())
    is Map<*, *> -> epochFromMap(value)
    else -> epochFromTimestampLike(value)
}

private fun normalizeEpoch(n: Long): Long =
    if (n in 1_000_000_000L..9_999_999_999L) n * 1000 else n

private fun epochFromMap(value: Map<*, *>): Long? {
    val stamped = value["timestampValue"] ?: value["timestamp"]
    if (stamped is String) return parseTimeString(stamped)
    val seconds = numberOf(value["seconds"] ?: value["_seconds"])
    if (seconds != null) {
        val nanos = numberOf(value["nanoseconds"] ?: value["_nanoseconds"]) ?: 0.0
        return seconds.toLong() * 1000 + (nanos / 1_000_000.0).toLong()
    }
    val integer = value["integerValue"]
    if (integer != null) return epochMillis(integer)
    return null
}

private fun numberOf(value: Any?): Double? = when (value) {
    is Number -> value.toDouble()
    is String -> value.toDoubleOrNull()
    else -> null
}

private fun epochFromTimestampLike(value: Any): Long? {
    val toDate = value.javaClass.methods.firstOrNull { it.name == "toDate" && it.parameterCount == 0 }
    if (toDate != null) {
        val date = toDate.invoke(value) as? Date
        if (date != null) return date.time
    }
    val seconds = value.javaClass.methods.firstOrNull {
        it.name == "getSeconds" && it.parameterCount == 0
    }?.invoke(value)
    if (seconds is Number) return seconds.toLong() * 1000
    return null
}

fun parseTimeString(raw: String): Long? {
    if (raw.isEmpty()) return null
    raw.toLongOrNull()?.let { return normalizeEpoch(it) }
    try {
        return Instant.parse(raw).toEpochMilli()
    } catch (_: DateTimeParseException) {
        // try offset or local wall time
    }
    try {
        return OffsetDateTime.parse(raw).toInstant().toEpochMilli()
    } catch (_: DateTimeParseException) {
        // try a zone-less local time in Jerusalem
    }
    return try {
        LocalDateTime.parse(raw).atZone(JERUSALEM).toInstant().toEpochMilli()
    } catch (_: DateTimeParseException) {
        null
    }
}
