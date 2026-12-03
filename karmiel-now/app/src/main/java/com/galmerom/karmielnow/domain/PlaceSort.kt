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

/** Google stars first. Unrated places last. Open places come before closed ones inside each group. */
fun sortByGoogle(places: List<Place>, openFirst: Boolean = false, now: Long = 0L): List<Place> =
    places.sortedWith(
        compareBy<Place> { if (it.googleRating == null) 1 else 0 }
            .thenBy { if (openFirst && !isOpenNow(it, now)) 1 else 0 }
            .thenByDescending { it.googleRating ?: -1.0 }
            .thenByDescending { it.googleCount ?: -1 }
            .thenBy { it.name },
    )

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
