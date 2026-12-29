package com.galmerom.karmielnow.domain

/**
 * Family average of 3 or more first, then unrated mid-price and up (price_level 2–4),
 * then other unrated places, then an average below 3.
 */
fun sortBand(place: Place, average: Double?): Int = when {
    average != null && average >= 3.0 -> 0
    average == null && (place.priceLevel ?: -1) >= 2 -> 1
    average == null -> 2
    else -> 3
}

fun sortPlaces(
    places: List<Place>,
    averages: Map<String, Double>,
    openFirst: Boolean = false,
    now: Long = 0L,
): List<Place> =
    places.sortedWith(
        compareBy<Place> { sortBand(it, averages[it.id]) }
            .thenBy { if (openFirst && !isOpenNow(it, now)) 1 else 0 }
            .thenByDescending { averages[it.id] ?: -1.0 }
            .thenByDescending { it.priceLevel ?: -1 }
            .thenByDescending { it.googleRating ?: -1.0 }
            .thenBy { it.name },
    )

/** Weighted Google rating first (R109-18). Unrated places last. Open places come before closed ones inside each group. */
fun sortByGoogle(places: List<Place>, openFirst: Boolean = false, now: Long = 0L): List<Place> {
    val mean = meanGoogleRating(places)
    return places.sortedWith(
        compareBy<Place> { if (it.googleRating == null) 1 else 0 }
            .thenBy { if (openFirst && !isOpenNow(it, now)) 1 else 0 }
            .thenByDescending { weightedGoogleRating(it, mean) ?: -1.0 }
            .thenByDescending { it.googleCount ?: -1 }
            .thenBy { it.name },
    )
}

/** Family average first. Places with no family review follow, ordered by Google. */
fun sortByFamily(places: List<Place>, averages: Map<String, Double>, openFirst: Boolean = false, now: Long = 0L): List<Place> =
    places.sortedWith(
        compareBy<Place> { if (averages[it.id] == null) 1 else 0 }
            .thenBy { if (openFirst && !isOpenNow(it, now)) 1 else 0 }
            .thenByDescending { averages[it.id] ?: -1.0 }
            .thenByDescending { it.googleRating ?: -1.0 }
            .thenBy { it.name },
    )

fun googleStarsLine(rating: Double?, count: Int?): String? {
    rating ?: return null
    val stars = String.format(java.util.Locale.US, "%.1f", rating)
    val reviewers = count?.let { " (${String.format(java.util.Locale.US, "%,d", it)})" }.orEmpty()
    return "★ $stars$reviewers"
}

fun shabbatPlaces(places: List<Place>, averages: Map<String, Double>, now: Long): List<Place> =
    sortPlaces(
        places.filter { it.openShabbat && placeVisible(it, now) && it.hours.isNotEmpty() },
        averages,
    )

fun motzashPlaces(places: List<Place>, averages: Map<String, Double>, now: Long): List<Place> =
    sortPlaces(
        places.filter { it.openMotzash && placeVisible(it, now) && it.hours.isNotEmpty() },
        averages,
    )

/** Bayesian weighted Google rating (R109-18): WR = (v/(v+m))*R + (m/(v+m))*C, m = 50. */
fun weightedGoogleRating(place: Place, meanRating: Double): Double? {
    val rating = place.googleRating ?: return null
    val votes = (place.googleCount ?: 0).coerceAtLeast(0).toDouble()
    val m = 50.0
    return (votes / (votes + m)) * rating + (m / (votes + m)) * meanRating
}

fun meanGoogleRating(places: List<Place>): Double =
    places.mapNotNull { it.googleRating }.let { if (it.isEmpty()) 0.0 else it.average() }

/**
 * Default restaurant order (R109-18): personal rating 4+ first (high to low),
 * then the rest by weighted Google rating, unrated last by name.
 * Open-now grouping stays inside each group and never moves a place out of it.
 */
fun sortPlacesDefault(
    places: List<Place>,
    personal: Map<String, Double>,
    openFirst: Boolean = false,
    now: Long = 0L,
): List<Place> {
    val mean = meanGoogleRating(places)
    fun group(place: Place): Int = when {
        (personal[place.id] ?: 0.0) >= 4.0 -> 0
        place.googleRating != null -> 1
        else -> 2
    }
    return places.sortedWith(
        compareBy<Place> { group(it) }
            .thenBy { if (openFirst && !isOpenNow(it, now)) 1 else 0 }
            .thenByDescending { if (group(it) == 0) personal[it.id] ?: 0.0 else 0.0 }
            .thenByDescending { if (group(it) == 1) weightedGoogleRating(it, mean) ?: -1.0 else -1.0 }
            .thenBy { it.name },
    )
}

/** Nearest first (R109-18); without a location the default order is kept. */
fun sortPlacesByDistance(
    places: List<Place>,
    personal: Map<String, Double>,
    homeLat: Double?,
    homeLng: Double?,
    openFirst: Boolean = false,
    now: Long = 0L,
): List<Place> {
    if (homeLat == null || homeLng == null) return sortPlacesDefault(places, personal, openFirst, now)
    return places.sortedWith(
        compareBy<Place> { placeDistanceKm(it, homeLat, homeLng) ?: Double.MAX_VALUE }
            .thenBy { it.name },
    )
}

fun placeDistanceKm(place: Place, lat: Double, lng: Double): Double? {
    val pLat = place.lat ?: return null
    val pLng = place.lng ?: return null
    val dLat = Math.toRadians(pLat - lat)
    val dLng = Math.toRadians(pLng - lng)
    val a = kotlin.math.sin(dLat / 2) * kotlin.math.sin(dLat / 2) +
        kotlin.math.cos(Math.toRadians(lat)) * kotlin.math.cos(Math.toRadians(pLat)) *
        kotlin.math.sin(dLng / 2) * kotlin.math.sin(dLng / 2)
    return 6371.0 * 2 * kotlin.math.atan2(kotlin.math.sqrt(a), kotlin.math.sqrt(1 - a))
}
