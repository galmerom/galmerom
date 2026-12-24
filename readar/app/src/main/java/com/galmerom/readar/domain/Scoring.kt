package com.galmerom.readar.domain

import java.util.Locale
import kotlin.math.abs
import kotlin.math.round

fun roundScore(score: Double): Double = round(score * 10000.0) / 10000.0

fun formatScore(score: Double): String {
    val rounded = round(score * 10.0) / 10.0
    val whole = rounded.toLong()
    return if (abs(rounded - whole) < 0.001) {
        whole.toString()
    } else {
        String.format(Locale.US, "%.1f", rounded)
    }
}

/** Bubble and card label: the total score only, never a recommendation count. */
fun scoreLabel(score: Double): String = formatScore(score)

fun scoreOf(recommendations: List<Recommendation>, weights: Weights): Double =
    roundScore(recommendations.sumOf { weights.weightFor(it.bookIcons) })

fun buildGroups(
    books: List<Book>,
    recommendations: List<Recommendation>,
    weights: Weights,
): List<BookGroup> {
    val byBook = recommendations
        .filter { it.bookId != null && !it.uncertain }
        .groupBy { it.bookId }
    return books.mapNotNull { book ->
        val rows = byBook[book.id].orEmpty().sortedByDescending { it.createdAt }
        if (rows.isEmpty()) return@mapNotNull null
        BookGroup(
            book = book,
            recommendations = rows,
            score = scoreOf(rows, weights),
            latestAt = rows.maxOf { it.createdAt },
        )
    }
}

fun sortGroups(groups: List<BookGroup>): List<BookGroup> =
    groups.sortedWith(compareByDescending<BookGroup> { it.score }.thenByDescending { it.latestAt })

fun sortGroupsNewFirst(groups: List<BookGroup>, openedAt: Long): List<BookGroup> =
    groups.sortedWith(
        compareByDescending<BookGroup> { group -> group.recommendations.any { it.firstSeenAt > openedAt } }
            .thenByDescending { group -> group.recommendations.maxOf { it.firstSeenAt } }
            .thenByDescending { it.score }
            .thenByDescending { it.latestAt },
    )

fun isNewGroup(group: BookGroup, openedAt: Long): Boolean =
    openedAt > 0L && group.recommendations.any { it.firstSeenAt > openedAt }
