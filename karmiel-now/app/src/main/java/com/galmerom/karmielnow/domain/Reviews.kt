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

/** Display list for «הביקורת שלנו»: the user's reviews (newest first) plus the legacy rating when it adds something. */
data class OurReviewEntries(
    val reviews: List<Review> = emptyList(),
    val legacy: FamilyRating? = null,
) {
    val count: Int get() = reviews.size + if (legacy == null) 0 else 1
    val latestStars: Int? get() = reviews.firstOrNull()?.stars ?: legacy?.stars
    val latestText: String? get() = if (reviews.isNotEmpty()) reviews.first().text else legacy?.text
}

/** Trim and collapse every whitespace run to one space, for duplicate comparison. */
fun normalizedReviewText(text: String?): String =
    text.orEmpty().split(' ', '\t', '\n', '\r').filter { it.isNotEmpty() }.joinToString(" ")

/**
 * Collapse consecutive identical lines, identical repeated sentences, and an
 * exact repeated phrase (the same words twice in a row) inside one text.
 */
fun collapseRepeatedReviewText(text: String): String {
    val lines = mutableListOf<String>()
    for (rawLine in text.split('\n')) {
        val line = collapseRepeatedSentences(rawLine.trim())
        if (line.isEmpty()) continue
        if (lines.lastOrNull()?.let { normalizedReviewText(it) } == normalizedReviewText(line)) continue
        lines += line
    }
    return lines.joinToString("\n")
}

private fun collapseRepeatedSentences(line: String): String {
    if (line.isEmpty()) return line
    val sentences = mutableListOf<String>()
    var start = 0
    for (i in line.indices) {
        val decimalPoint = line[i] == '.' && i > 0 && i + 1 < line.length &&
            line[i - 1].isDigit() && line[i + 1].isDigit()
        if (line[i] in ".!?…" && !decimalPoint) {
            sentences += line.substring(start, i + 1).trim()
            start = i + 1
        }
    }
    if (start < line.length) sentences += line.substring(start).trim()
    val kept = mutableListOf<String>()
    for (sentence in sentences.filter { it.isNotEmpty() }) {
        if (kept.lastOrNull()?.let { normalizedReviewText(it) } == normalizedReviewText(sentence)) continue
        kept += sentence
    }
    return collapseRepeatedPhrase(kept.joinToString(" "))
}

/** «א ב ג א ב ג» (three or more words repeated exactly) becomes «א ב ג» once. */
private fun collapseRepeatedPhrase(text: String): String {
    val words = text.split(' ').filter { it.isNotEmpty() }
    if (words.size < 6) return text
    for (patternSize in 3..words.size / 2) {
        if (words.size % patternSize != 0) continue
        val pattern = words.subList(0, patternSize)
        val repeats = (0 until words.size step patternSize).all { offset ->
            words.subList(offset, offset + patternSize) == pattern
        }
        if (repeats) return pattern.joinToString(" ")
    }
    return text
}

/**
 * Build the «הביקורת שלנו» list. The legacy [mine] entry is dropped when a
 * review already carries the same normalized text, or — when the legacy text
 * is blank — the same stars. Every displayed text is cleaned of repeated
 * lines/sentences. Order is kept (newest review first, legacy last).
 */
fun ourReviewEntries(myReviews: List<Review>, mine: FamilyRating?): OurReviewEntries {
    val cleanedReviews = myReviews.map { review ->
        review.copy(text = review.text?.let { collapseRepeatedReviewText(it) }?.ifBlank { null })
    }
    val legacy = mine?.let { rating ->
        val cleanedText = rating.text?.let { collapseRepeatedReviewText(it) }?.ifBlank { null }
        val duplicate = if (cleanedText.isNullOrBlank()) {
            cleanedReviews.any { it.stars == rating.stars }
        } else {
            cleanedReviews.any { normalizedReviewText(it.text) == normalizedReviewText(cleanedText) }
        }
        if (duplicate) null else rating.copy(text = cleanedText)
    }
    return OurReviewEntries(cleanedReviews, legacy)
}
