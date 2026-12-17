package com.galmerom.karmielnow.domain

import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

enum class SearchTarget { DOCTORS, INSTITUTES }

enum class WatchKind(val wire: String) {
    DOCTOR("doctor"),
    MEDICINE("medicine"),
    INSTITUTE("institute"),
    ;

    companion object {
        fun fromWire(value: String?): WatchKind? = entries.firstOrNull { it.wire == value }
    }
}

val WATCH_INTERVAL_HOURS = setOf(1, 2, 3, 4, 6)
val MED_WATCH_HOURS = setOf(10, 17)

private val ISO_DATE = DateTimeFormatter.ISO_LOCAL_DATE
private val DAY_MONTH = DateTimeFormatter.ofPattern("dd.MM")
private val CLOCK = DateTimeFormatter.ofPattern("HH:mm")

data class KnWatch(
    val id: String = "",
    val kind: WatchKind = WatchKind.DOCTOR,
    val status: String = "active",
    val ownerEmail: String = "",
    val ownerUid: String = "",
    val role: String = "",
    val notifyOnMiss: Boolean = false,
    val intervalHours: Int? = null,
    val specialtyName: String = "",
    val specialtyCode: String = "",
    val doctorName: String = "",
    val instituteName: String = "",
    val maxDistance: String = "",
    val pref: String = "",
    val until: String = "",
    val query: String = "",
    val area: String = "",
    val hours: List<Int> = emptyList(),
    val expiresAt: String = "",
    val lastCheckAt: Long? = null,
    val lastResult: String = "",
    val lastAnswer: String = "",
    val lastResults: List<DocResult> = emptyList(),
    val createdAt: Long? = null,
    val foundAt: Long? = null,
    val stoppedAt: Long? = null,
)

fun defaultMedWatchExpires(created: LocalDate): String = created.plusDays(30).format(ISO_DATE)

fun roleWire(role: UserRole): String = when (role) {
    UserRole.FAMILY -> "family"
    UserRole.RELATIVE -> "relative"
}

fun doctorWatchNeedsSpecialty(specialtyName: String, specialtyCode: String): Boolean =
    specialtyName.isNotBlank() || specialtyCode.isNotBlank()

fun validateDoctorWatchInterval(hours: Int): Boolean = hours in WATCH_INTERVAL_HOURS

fun validateMedWatchHours(hours: List<Int>): Boolean =
    hours.isNotEmpty() && hours.all { it in MED_WATCH_HOURS }

fun buildDoctorWatchFields(
    specialtyName: String,
    specialtyCode: String,
    doctorName: String,
    maxDistance: String,
    pref: String,
    until: String,
    intervalHours: Int,
    notifyOnMiss: Boolean,
    email: String,
    uid: String,
    role: UserRole,
): Map<String, Any>? {
    if (!doctorWatchNeedsSpecialty(specialtyName, specialtyCode)) return null
    if (!validateDoctorWatchInterval(intervalHours)) return null
    if (maxDistance !in setOf("near", "medium", "far")) return null
    if (pref !in setOf("clinic", "both")) return null
    if (until.length != 10) return null
    return mapOf(
        "kind" to WatchKind.DOCTOR.wire,
        "status" to "active",
        "owner_email" to email,
        "owner_uid" to uid,
        "role" to roleWire(role),
        "notifyOnMiss" to notifyOnMiss,
        "intervalHours" to intervalHours,
        "specialty_name" to specialtyName.take(120),
        "specialty_code" to specialtyCode.take(10),
        "doctor_name" to doctorName.take(120),
        "institute_name" to "",
        "max_distance" to maxDistance,
        "pref" to pref,
        "until" to until,
    )
}

fun buildMedicineWatchFields(
    query: String,
    area: String,
    hours: List<Int>,
    notifyOnMiss: Boolean,
    email: String,
    uid: String,
    role: UserRole,
    expiresAt: String,
): Map<String, Any>? {
    val trimmed = query.trim()
    if (trimmed.isEmpty() || trimmed.length > 300) return null
    if (!validateMedWatchHours(hours)) return null
    return mapOf(
        "kind" to WatchKind.MEDICINE.wire,
        "status" to "active",
        "owner_email" to email,
        "owner_uid" to uid,
        "role" to roleWire(role),
        "notifyOnMiss" to notifyOnMiss,
        "query" to trimmed,
        "area" to area.ifBlank { "כרמיאל" },
        "hours" to hours.sorted(),
        "expires_at" to expiresAt,
    )
}

fun distanceLabel(id: String): String = DISTANCES.firstOrNull { it.first == id }?.second ?: id

fun watchDoctorTitle(watch: KnWatch): String {
    val field = watch.specialtyName.ifBlank { watch.specialtyCode }.ifBlank { "תחום" }
    val doc = watch.doctorName.takeIf { it.isNotBlank() }?.let { " · $it" }.orEmpty()
    val dist = distanceLabel(watch.maxDistance)
    return "$field$doc · $dist"
}

fun watchMedicineTitle(watch: KnWatch): String = watch.query.ifBlank { "תרופה" }

fun formatWatchUntil(until: String): String = runCatching {
    LocalDate.parse(until).format(DAY_MONTH)
}.getOrDefault(until)

fun formatWatchIntervalHours(hours: Int): String = when (hours) {
    1 -> "שעה"
    2 -> "שעתיים"
    else -> "$hours שעות"
}

fun formatMedWatchHours(hours: List<Int>): String {
    val sorted = hours.filter { it in MED_WATCH_HOURS }.sorted()
    return when {
        sorted == listOf(10, 17) -> "ב־10:00 וב־17:00"
        sorted == listOf(10) -> "ב־10:00"
        sorted == listOf(17) -> "ב־17:00"
        else -> sorted.joinToString(", ") { "%02d:00".format(it) }
    }
}

fun formatLastCheckLine(lastCheckAt: Long?, lastResult: String, zone: ZoneId = JERUSALEM): String {
    if (lastCheckAt == null) return "טרם נבדק"
    val whenText = formatLastCheckWhen(lastCheckAt, zone)
    val tail = when (lastResult) {
        "found" -> "נמצא!"
        "error" -> "שגיאה בבדיקה"
        "answer" -> "עודכנה תשובה"
        else -> "עדיין אין תור פנוי"
    }
    return "נבדק לאחרונה: $whenText · $tail"
}

fun formatMedLastCheckLine(lastCheckAt: Long?, lastResult: String, zone: ZoneId = JERUSALEM): String {
    if (lastCheckAt == null) return "טרם נבדק"
    val whenText = formatLastCheckWhen(lastCheckAt, zone)
    val tail = when (lastResult) {
        "found" -> "נמצא מלאי!"
        "error" -> "שגיאה בבדיקה"
        else -> "עדיין אין מלאי"
    }
    return "נבדק לאחרונה: $whenText · $tail"
}

private fun formatLastCheckWhen(millis: Long, zone: ZoneId): String {
    val zdt = Instant.ofEpochMilli(millis).atZone(zone)
    val today = LocalDate.now(zone)
    val dayLabel = if (zdt.toLocalDate() == today) "היום" else zdt.format(DAY_MONTH)
    return "$dayLabel ${zdt.format(CLOCK)}"
}

fun watchHelpTextDoctor(notifyOnMiss: Boolean): String =
    "פועל בין 07:00 ל־22:00 בכל יום · התראה מיידית כשנמצא תור" +
        if (notifyOnMiss) " · התראה אחרי כל בדיקה" else " · עדכון יומי אחד שהמעקב פעיל"

fun watchHelpTextMedicine(notifyOnMiss: Boolean): String =
    "נבדק רק בשעות 10:00 ו־17:00 · התראה מיידית כשנמצא מלאי" +
        if (notifyOnMiss) " · התראה אחרי כל בדיקה" else " · עדכון יומי אחד שהמעקב פעיל"

fun endedWatchStatuses(): Set<String> = setOf("found", "expired", "failed", "stopped")

fun isActiveWatch(status: String): Boolean = status == "active"

fun isEndedWatch(status: String): Boolean = status in endedWatchStatuses()