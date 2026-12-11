package com.galmerom.readar.domain

import java.time.Instant
import java.time.ZoneId
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

data class YearStats(
    val year: Int,
    val booksRead: Int,
    val averageRating: Double?,
    val topGenres: List<Pair<String, Int>>,
    val bestRecommender: String?,
)

fun yearStats(
    books: List<Book>,
    recommendations: List<Recommendation>,
    year: Int,
    zone: ZoneId = ZoneId.of("Asia/Jerusalem"),
): YearStats {
    fun yearOf(millis: Long): Int = Instant.ofEpochMilli(millis).atZone(zone).year
    val read = books.filter { book ->
        book.archived &&
            book.recipientId == SELF_ID &&
            book.archivedAt != null &&
            yearOf(book.archivedAt) == year
    }
    val ratings = read.mapNotNull { it.rating?.takeIf { stars -> stars in 1..5 } }
    val average = if (ratings.isEmpty()) null else ratings.average()
    val genres = read.groupingBy { it.genre.ifBlank { "ללא ז׳אנר" } }
        .eachCount()
        .entries
        .sortedByDescending { it.value }
        .take(3)
        .map { it.key to it.value }
    val byWhom = linkedMapOf<String, MutableList<Int>>()
    for (book in read) {
        val rating = book.rating?.takeIf { it in 1..5 } ?: continue
        val names = recommendations
            .filter { it.bookId == book.id && it.fromWhom.isNotBlank() }
            .map { it.fromWhom.trim() }
            .toSet()
        for (name in names) {
            byWhom.getOrPut(name) { mutableListOf() }.add(rating)
        }
    }
    val best = byWhom.entries
        .sortedWith(
            compareByDescending<Map.Entry<String, MutableList<Int>>> { it.value.average() }
                .thenByDescending { it.value.size },
        )
        .firstOrNull()
        ?.key
    return YearStats(year, read.size, average, genres, best)
}

@Serializable
data class ExportRecommendation(
    val fromWhom: String,
    val transcript: String,
    val link: String? = null,
    val bookIcons: Int,
    val createdAt: Long,
)

@Serializable
data class ExportBook(
    val titles: List<String>,
    val authors: List<String>,
    val genre: String,
    val score: Double,
    val recipient: String,
    val archived: Boolean,
    val rating: Int? = null,
    val review: String? = null,
    val recommendations: List<ExportRecommendation>,
)

private val exportJson = Json { prettyPrint = true; encodeDefaults = true }

fun exportBooks(groups: List<BookGroup>, people: List<Person>): List<ExportBook> =
    sortGroups(groups).map { group ->
        ExportBook(
            titles = group.book.titles,
            authors = group.book.authors,
            genre = group.book.genre,
            score = group.score,
            recipient = personName(people, group.book.recipientId),
            archived = group.book.archived,
            rating = group.book.rating,
            review = group.book.review,
            recommendations = group.recommendations.map { rec ->
                ExportRecommendation(
                    fromWhom = rec.fromWhom,
                    transcript = rec.transcript,
                    link = rec.link,
                    bookIcons = rec.bookIcons,
                    createdAt = rec.createdAt,
                )
            },
        )
    }

fun exportJsonText(groups: List<BookGroup>, people: List<Person>): String =
    exportJson.encodeToString(exportBooks(groups, people))

fun exportPlainText(groups: List<BookGroup>, people: List<Person>): String =
    exportBooks(groups, people).joinToString("\n\n") { book ->
        buildString {
            append(book.titles.firstOrNull().orEmpty().ifBlank { "ספר בלי שם" })
            val author = book.authors.firstOrNull().orEmpty()
            if (author.isNotBlank()) {
                append(" — ")
                append(author)
            }
            append('\n')
            append("ז׳אנר: ")
            append(book.genre.ifBlank { "—" })
            append(" · ציון: ")
            append(formatScore(book.score))
            append(" · ל")
            append(book.recipient)
            if (book.archived) {
                append(" · נקרא")
                if (book.rating != null) {
                    append(" ")
                    append(book.rating)
                    append("★")
                }
            }
            book.recommendations.forEach { rec ->
                append('\n')
                append("• ")
                if (rec.fromWhom.isNotBlank()) {
                    append("ממי: ")
                    append(rec.fromWhom)
                    append(" · ")
                }
                append(rec.transcript.replace('\n', ' ').trim())
                if (!rec.link.isNullOrBlank()) {
                    append(' ')
                    append(rec.link)
                }
            }
        }
    }

object FontScale {
    const val MIN = 0.75f
    const val MAX = 1.6f
    val steps = listOf(0.8f, 0.9f, 1.0f, 1.15f, 1.3f, 1.45f)

    fun clamp(value: Float): Float = value.coerceIn(MIN, MAX)

    fun smaller(current: Float): Float = steps.lastOrNull { it < current - 0.01f } ?: MIN

    fun larger(current: Float): Float = steps.firstOrNull { it > current + 0.01f } ?: MAX
}

data class ThemeOption(
    val id: String,
    val name: String,
    val accent: Long,
    val background: Long,
    val surface: Long,
    val highlight: Long,
)

object Themes {
    val options = listOf(
        ThemeOption("classic", "ספרייה קלאסית", 0xFF1E3A5F, 0xFFFAF6EE, 0xFFFFFFFF, 0xFFC88A2E),
        ThemeOption("forest", "יער מרווה", 0xFF1B5E4A, 0xFFF2F7F4, 0xFFFFFFFF, 0xFFC96A4B),
        ThemeOption("sea", "תכלת ים", 0xFF0D5C9F, 0xFFF0F6FC, 0xFFFFFFFF, 0xFF00897B),
        ThemeOption("plum", "שזיף ולילך", 0xFF5E2B7A, 0xFFF8F4FC, 0xFFFFFFFF, 0xFFC24B76),
        ThemeOption("sunset", "שקיעה חמה", 0xFFB84A27, 0xFFFDF5EF, 0xFFFFFFFF, 0xFF5C3A21),
    )

    fun byId(id: String): ThemeOption {
        val mapped = when (id) {
            "navy", "cream" -> "classic"
            "teal" -> "sea"
            "rose" -> "plum"
            else -> id
        }
        return options.firstOrNull { it.id == mapped } ?: options.first()
    }
}

fun genreColor(genre: String): Long {
    val text = genre.lowercase()
    return when {
        text.contains("מתח") || text.contains("פשע") || text.contains("thriller") -> 0xFFC4785A
        text.contains("פנטז") || text.contains("fantasy") -> 0xFFB089C4
        text.contains("מדע") || text.contains("science") -> 0xFF7BA3A8
        text.contains("ביוגר") || text.contains("היסטור") -> 0xFFC4A36A
        text.contains("שיר") || text.contains("poetry") -> 0xFFD4A0A8
        text.contains("ילד") || text.contains("נוער") -> 0xFFE0B15A
        text.contains("עיון") || text.contains("nonfiction") -> 0xFF8AAA90
        text.contains("אהב") || text.contains("romance") -> 0xFFE0A0A8
        text.contains("רומן") || text.contains("fiction") -> 0xFFD4A574
        else -> 0xFFC4924A
    }
}

data class BubbleSlot(
    val id: String,
    val cx: Float,
    val cy: Float,
    val radius: Float,
)

fun layoutBubbles(items: List<Pair<String, Double>>): List<BubbleSlot> {
    if (items.isEmpty()) return emptyList()
    val ordered = items.sortedByDescending { it.second }
    val scores = ordered.map { it.second.coerceAtLeast(0.0) }
    val min = scores.min()
    val max = scores.max()
    val base = when (ordered.size) {
        1 -> 240f
        in 2..3 -> 190f
        in 4..8 -> 156f
        else -> 108f
    }
    val radii = scores.map { score ->
        val t = if (max == min) 0.82f else ((score - min) / (max - min)).toFloat()
        base * (0.62f + 0.38f * t)
    }
    val placed = mutableListOf<BubbleSlot>()
    val golden = 2.39996323f
    val gap = if (ordered.size <= 8) 28f else 18f
    ordered.forEachIndexed { index, (id, _) ->
        val radius = radii[index]
        if (index == 0) {
            placed += BubbleSlot(id, 0f, 0f, radius)
            return@forEachIndexed
        }
        var distance = radii[0] + radius + gap
        var guard = 0
        while (guard++ < 200) {
            val theta = index * golden
            val cx = kotlin.math.cos(theta) * distance
            val cy = kotlin.math.sin(theta) * distance
            val clear = placed.all { other ->
                val dx = cx - other.cx
                val dy = cy - other.cy
                val need = radius + other.radius + gap
                dx * dx + dy * dy >= need * need
            }
            if (clear) {
                placed += BubbleSlot(id, cx, cy, radius)
                return@forEachIndexed
            }
            distance += gap
        }
        placed += BubbleSlot(id, distance, 0f, radius)
    }
    return placed
}

fun bubblesOverlap(slots: List<BubbleSlot>): Boolean {
    for (left in slots.indices) {
        for (right in left + 1 until slots.size) {
            val a = slots[left]
            val b = slots[right]
            val dx = a.cx - b.cx
            val dy = a.cy - b.cy
            val need = a.radius + b.radius
            if (dx * dx + dy * dy < need * need - 0.5f) return true
        }
    }
    return false
}

fun fitScale(slots: List<BubbleSlot>, width: Float, height: Float): Float {
    if (slots.isEmpty() || width <= 0f || height <= 0f) return 1f
    val maxX = slots.maxOf { kotlin.math.abs(it.cx) + it.radius + 6f }
    val maxY = slots.maxOf { kotlin.math.abs(it.cy) + it.radius + 6f }
    val sx = (width * 0.92f) / (maxX * 2f)
    val sy = (height * 0.88f) / (maxY * 2f)
    return minOf(sx, sy).coerceIn(0.35f, 6f)
}
