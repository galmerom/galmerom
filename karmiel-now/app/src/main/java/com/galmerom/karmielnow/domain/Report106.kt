package com.galmerom.karmielnow.domain

import java.time.Instant
import java.util.Locale

const val WHATSAPP_106_JID = "972542070106@s.whatsapp.net"
const val WHATSAPP_106_WA = "https://wa.me/972542070106"

/**
 * R7-5: nearest street and house number in Hebrew from a reverse-geocoded
 * address. Prefers thoroughfare + subThoroughfare; falls back to the full
 * address line when there is no street name. Returns null when nothing
 * usable was found, so the caller keeps whatever the user already typed.
 */
fun hebrewStreetAddress(
    thoroughfare: String?,
    subThoroughfare: String?,
    addressLine: String?,
): String? {
    val street = thoroughfare?.trim().orEmpty()
    if (street.isNotEmpty()) {
        val number = subThoroughfare?.trim().orEmpty()
        return if (number.isNotEmpty()) "$street $number" else street
    }
    return addressLine?.trim()?.takeIf { it.isNotEmpty() }
}

/** Where the auto-attached map image (red pin) is fetched from. */
enum class ReportMapSource { GOOGLE, OPEN_STREET_MAP }

/**
 * R7-5: Google Static Maps first when a key is configured; OpenStreetMap
 * when there is no key, or when the Google attempt already failed
 * ([googleOk] == false). [googleOk] == null means Google was not tried yet.
 */
fun chooseMapSource(keyPresent: Boolean, googleOk: Boolean?): ReportMapSource =
    if (keyPresent && googleOk != false) ReportMapSource.GOOGLE else ReportMapSource.OPEN_STREET_MAP

/** True only for a successful HTTP response that actually carries an image. */
fun isMapImageResponse(httpCode: Int, contentType: String?): Boolean =
    httpCode in 200..299 && contentType?.substringBefore(';')?.trim()?.startsWith("image/") == true

/**
 * Google Maps Static API image with Hebrew labels and a red marker.
 * The [key] is injected at build time (BuildConfig.PLACES_API_KEY); callers
 * must never log or display the returned URL because it contains the key.
 */
fun googleStaticMapUrl(lat: Double, lng: Double, key: String): String {
    val center = String.format(Locale.US, "%.6f,%.6f", lat, lng)
    return "https://maps.googleapis.com/maps/api/staticmap" +
        "?center=$center&zoom=16&size=640x400&scale=2&maptype=roadmap" +
        "&language=he&region=IL&markers=color:red%7C$center&key=$key"
}

/** OpenStreetMap static map image with a red pushpin; needs no key. */
fun openStreetMapStaticUrl(lat: Double, lng: Double): String {
    val center = String.format(Locale.US, "%.6f,%.6f", lat, lng)
    return "https://staticmap.openstreetmap.de/staticmap.php" +
        "?center=$center&zoom=16&size=640x400&markers=$center,red-pushpin"
}

fun report106Text(
    description: String,
    address: String,
    lat: Double,
    lng: Double,
    whenMillis: Long,
    photoCount: Int,
    mapImageAttached: Boolean = false,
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
        append("שלום, אני רוצה לדווח על: ")
        append(description)
        append("\nמיקום: ")
        append(address)
        append(" (כתובת קרובה לפי המיקום שלי)")
        // R110-15: with a map image attached the map link line is redundant.
        if (!mapImageAttached) {
            append("\nמפה: ")
            append(map)
        }
        append("\nתאריך ושעה: ")
        append(clock)
        append("\nמצורפות ")
        append(photoCount)
        append(" תמונות.")
    }
}
