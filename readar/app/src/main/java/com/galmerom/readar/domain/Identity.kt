package com.galmerom.readar.domain

import java.util.Locale

private val niqqud = Regex("[\\u0591-\\u05C7]")
private val notLetters = Regex("[^\\p{L}\\p{N}\\s]")
private val spaces = Regex("\\s+")

fun normalizeTitle(raw: String): String {
    val stripped = raw.replace(niqqud, "")
        .replace('ך', 'כ')
        .replace('ם', 'מ')
        .replace('ן', 'נ')
        .replace('ף', 'פ')
        .replace('ץ', 'צ')
    return stripped.lowercase(Locale.ROOT)
        .replace(notLetters, " ")
        .replace(spaces, " ")
        .trim()
}

private fun hasHebrew(text: String): Boolean = text.any { it in '\u0590'..'\u05FF' }

private fun hasLatin(text: String): Boolean = text.any { it in 'A'..'Z' || it in 'a'..'z' }

fun sameWork(
    titlesA: List<String>,
    authorsA: List<String>,
    volumeA: String?,
    titlesB: List<String>,
    authorsB: List<String>,
    volumeB: String?,
): Boolean {
    if (!volumeA.isNullOrBlank() && volumeA == volumeB) return true
    val leftTitles = titlesA.map(::normalizeTitle).filter { it.isNotBlank() }.toSet()
    val rightTitles = titlesB.map(::normalizeTitle).filter { it.isNotBlank() }.toSet()
    if (leftTitles.isEmpty() || rightTitles.isEmpty() || leftTitles.intersect(rightTitles).isEmpty()) return false
    val leftAuthors = authorsA.map(::normalizeTitle).filter { it.isNotBlank() }.toSet()
    val rightAuthors = authorsB.map(::normalizeTitle).filter { it.isNotBlank() }.toSet()
    if (leftAuthors.isEmpty() || rightAuthors.isEmpty()) return true
    if (leftAuthors.intersect(rightAuthors).isNotEmpty()) return true
    val leftScript = authorsA.joinToString(" ")
    val rightScript = authorsB.joinToString(" ")
    val crossScript = (hasHebrew(leftScript) && hasLatin(rightScript)) ||
        (hasLatin(leftScript) && hasHebrew(rightScript))
    return crossScript
}

fun findMergeTarget(
    books: List<Book>,
    titles: List<String>,
    authors: List<String>,
    volumeKey: String?,
    recipientId: String,
): Book? = books.firstOrNull { book ->
    book.recipientId == recipientId &&
        sameWork(book.titles, book.authors, book.volumeKey, titles, authors, volumeKey)
}

fun unionNames(current: List<String>, incoming: List<String>): List<String> {
    val merged = current.toMutableList()
    for (name in incoming) {
        val clean = name.trim()
        if (clean.isBlank()) continue
        val key = normalizeTitle(clean)
        if (merged.none { normalizeTitle(it) == key }) merged += clean
    }
    return merged
}
