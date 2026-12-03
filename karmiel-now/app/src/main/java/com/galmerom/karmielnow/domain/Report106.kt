package com.galmerom.karmielnow.domain

import java.time.Instant
import java.util.Locale

const val WHATSAPP_106_JID = "972542070106@s.whatsapp.net"
const val WHATSAPP_106_WA = "https://wa.me/972542070106"

fun report106Text(
    description: String,
    address: String,
    lat: Double,
    lng: Double,
    whenMillis: Long,
    photoCount: Int,
): String {
    val stamp = Instant.ofEpochMilli(whenMillis).atZone(JERUSALEM)
    val clock = String.format(
        Locale.US,
        "%02d.%02d.%04d, %02d:%02d",
        stamp.dayOfMonth,
        stamp.monthValue,
        stamp.year,
        stamp.hour,
        stamp.minute,
    )
    val map = String.format(Locale.US, "https://maps.google.com/?q=%.4f,%.4f", lat, lng)
    return buildString {
        append("שלום, אני מדווח למוקד 106 של עיריית כרמיאל.\n")
        append("תיאור: ")
        append(description)
        append("\nמיקום: ")
        append(address)
        append(" (כתובת קרובה לפי המיקום שלי)\n")
        append("מפה: ")
        append(map)
        append("\nתאריך ושעה: ")
        append(clock)
        append("\nמצורפות ")
        append(photoCount)
        append(" תמונות.")
    }
}
