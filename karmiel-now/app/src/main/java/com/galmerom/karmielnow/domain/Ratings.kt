package com.galmerom.karmielnow.domain

data class FamilyRating(
    val placeId: String,
    val uid: String,
    val email: String = "",
    val displayName: String = "",
    val stars: Int,
    val text: String? = null,
    val price: String? = null,
    val withWhom: String? = null,
    val reorder: Boolean? = null,
    val date: Long? = null,
    val updatedAt: Long? = null,
)

fun ratingDocId(placeId: String, uid: String): String = "${placeId}__$uid"

fun parseRating(id: String, raw: Map<String, Any?>): FamilyRating? {
    val stars = asInt(raw["stars"]) ?: return null
    if (stars !in 1..5) return null
    val placeId = asString(raw["place_id"]) ?: id.substringBefore("__", "")
    val uid = asString(raw["uid"]) ?: id.substringAfter("__", "")
    if (placeId.isBlank() || uid.isBlank()) return null
    return FamilyRating(
        placeId = placeId,
        uid = uid,
        email = asString(raw["email"]).orEmpty(),
        displayName = asString(raw["display_name"]).orEmpty(),
        stars = stars,
        text = asString(raw["text"]),
        price = asPrice(raw["price"]),
        withWhom = asString(raw["with_whom"]),
        reorder = asBool(raw["reorder"]),
        date = epochMillis(raw["date"]),
        updatedAt = epochMillis(raw["updated_at"]),
    )
}

fun averagesOf(ratings: List<FamilyRating>): Map<String, Double> =
    ratings.groupBy { it.placeId }
        .mapValues { (_, rows) -> rows.map { it.stars }.average() }
        .filterValues { !it.isNaN() }

fun ratingsFor(ratings: List<FamilyRating>, placeId: String): List<FamilyRating> =
    ratings.filter { it.placeId == placeId }.sortedByDescending { it.updatedAt ?: it.date ?: 0L }
