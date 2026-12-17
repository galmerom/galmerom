package com.galmerom.karmielnow.domain

data class Review(
    val id: String,
    val target: String,
    val placeId: String,
    val placeName: String = "",
    val dishName: String = "",
    val dishSection: String = "",
    val stars: Int,
    val catStars: Map<String, Int> = emptyMap(),
    val text: String? = null,
    val photoCount: Int = 0,
    val authorUid: String = "",
    val authorName: String = "",
    val createdAt: Long? = null,
    val updatedAt: Long? = null,
)

val CATEGORY_LABELS = linkedMapOf(
    "service" to "שירות",
    "food" to "רמת אוכל",
    "atmosphere" to "אווירה",
)

fun parseReview(id: String, raw: Map<String, Any?>): Review? {
    val stars = asInt(raw["stars"]) ?: return null
    if (stars !in 1..5) return null
    val placeId = asString(raw["place_id"]) ?: return null
    return Review(
        id = id,
        target = asString(raw["target"]) ?: "place",
        placeId = placeId,
        placeName = asString(raw["place_name"]).orEmpty(),
        dishName = asString(raw["dish_name"]).orEmpty(),
        dishSection = asString(raw["dish_section"]).orEmpty(),
        stars = stars,
        catStars = parseCatStars(raw["cat_stars"]),
        text = asString(raw["text"]),
        photoCount = asInt(raw["photo_count"]) ?: 0,
        authorUid = asString(raw["author_uid"]).orEmpty(),
        authorName = asString(raw["author_name"]).orEmpty(),
        createdAt = epochMillis(raw["created_at"]),
        updatedAt = epochMillis(raw["updated_at"]),
    )
}

fun parseCatStars(raw: Any?): Map<String, Int> {
    val map = raw as? Map<*, *> ?: return emptyMap()
    return map.entries.mapNotNull { (key, value) ->
        val stars = asInt(value) ?: return@mapNotNull null
        if (stars !in 1..5) return@mapNotNull null
        key.toString() to stars
    }.toMap()
}

fun reviewAuthorName(displayName: String, email: String): String =
    displayName.trim().ifBlank { email.substringBefore("@") }.take(100)

/** Place reviews plus legacy ratings. Dish reviews are ignored. Null when nobody rated the place. */
fun familyAverage(placeId: String, reviews: List<Review>, legacy: List<FamilyRating>): Double? {
    val stars = reviews.filter { it.placeId == placeId && it.target != "dish" }.map { it.stars } +
        legacy.filter { it.placeId == placeId }.map { it.stars }
    if (stars.isEmpty()) return null
    return stars.average()
}

fun categoryAverages(placeId: String, reviews: List<Review>): Map<String, Double> {
    val rows = reviews.filter { it.placeId == placeId && it.target != "dish" }
    return CATEGORY_LABELS.keys.mapNotNull { key ->
        val values = rows.mapNotNull { it.catStars[key] }
        if (values.isEmpty()) null else key to values.average()
    }.toMap()
}

/** Older reviews may still store ניקיון / תמורה למחיר. Those keys stay hidden. */
fun visibleCatStars(stars: Map<String, Int>): Map<String, Int> =
    CATEGORY_LABELS.keys.mapNotNull { key -> stars[key]?.let { key to it } }.toMap()

fun reviewValidationMessage(target: String, stars: Int, dish: String): String? = when {
    stars !in 1..5 -> "בחרו דירוג בין כוכב אחד לחמישה."
    target == "dish" && dish.isBlank() -> "כתבו את שם המנה כדי לשמור."
    else -> null
}

fun filterMenuDishes(items: List<MenuItem>, query: String): List<MenuItem> {
    val needle = query.trim()
    if (needle.isEmpty()) return items
    return items.filter { it.name.contains(needle, ignoreCase = true) }
}

fun dishReviews(placeId: String, dishName: String, reviews: List<Review>): List<Review> =
    reviews.filter { it.placeId == placeId && it.target == "dish" && it.dishName == dishName }

fun familyAverages(reviews: List<Review>, legacy: List<FamilyRating>): Map<String, Double> {
    val ids = reviews.map { it.placeId } + legacy.map { it.placeId }
    return ids.distinct().mapNotNull { id -> familyAverage(id, reviews, legacy)?.let { id to it } }.toMap()
}
