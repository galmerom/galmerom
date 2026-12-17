package com.galmerom.karmielnow.domain

import java.time.LocalDate
import java.time.format.DateTimeFormatter

fun normalizeHe(value: String): String = value
    .replace("״", "")
    .replace("׳", "")
    .replace("\"", "")
    .replace("'", "")
    .replace("-", "")
    .replace(Regex("\\s+"), " ")
    .trim()

data class DoctorField(val k: String = "", val v: String = "")

data class DocSlot(
    val type: String = "",
    val typeHe: String = "",
    val date: String = "",
    val text: String = "",
)

data class DocResult(
    val name: String = "",
    val city: String = "",
    val address: String = "",
    val tier: String = "",
    val tierHe: String = "",
    val earliest: String = "",
    val slots: List<DocSlot> = emptyList(),
    val link: String = "",
)

fun filterFields(query: String, fields: List<DoctorField>): List<DoctorField> {
    val needle = normalizeHe(query)
    if (needle.isEmpty()) return fields
    return fields.filter { normalizeHe(it.v).contains(needle) }
        .sortedWith(compareBy<DoctorField> { if (normalizeHe(it.v).startsWith(needle)) 0 else 1 }.thenBy { normalizeHe(it.v) })
}

private val ISO = DateTimeFormatter.ISO_LOCAL_DATE

fun untilFor(window: String, today: LocalDate): String = when (window) {
    "days2" -> today.plusDays(2).format(ISO)
    "week" -> today.plusDays(7).format(ISO)
    "month" -> today.plusMonths(1).format(ISO)
    else -> today.plusMonths(1).format(ISO)
}

val DISTANCES = listOf(
    "near" to "כרמיאל והסביבה",
    "medium" to "עכו, קריות ונהריה",
    "far" to "רחוק יותר",
)

val PREFS = listOf(
    "clinic" to "מרפאה בלבד",
    "both" to "מרפאה או טלפון",
)

fun parseDocResult(map: Map<*, *>): DocResult? {
    val name = asString(map["name"]) ?: return null
    return DocResult(
        name = name,
        city = asString(map["city"]).orEmpty(),
        address = asString(map["address"]).orEmpty(),
        tier = asString(map["tier"]).orEmpty(),
        tierHe = asString(map["tier_he"]).orEmpty(),
        earliest = asString(map["earliest"]).orEmpty(),
        slots = asMapList(map["slots"]).map { row ->
            DocSlot(
                type = asString(row["type"]).orEmpty(),
                typeHe = asString(row["type_he"]).orEmpty(),
                date = asString(row["date"]).orEmpty(),
                text = asString(row["text"]).orEmpty(),
            )
        },
        link = asString(map["link"]).orEmpty(),
    )
}
