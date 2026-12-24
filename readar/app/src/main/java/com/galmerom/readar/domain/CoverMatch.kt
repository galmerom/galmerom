package com.galmerom.readar.domain

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs

private val quoteMarks = Regex("[׳’'`´]")

fun normalizeLookupTitle(raw: String): String =
    normalizeTitle(raw.replace(quoteMarks, ""))

private val rejectedExtraWords = listOf("התערוכה", "סרט", "יומן", "מדריך")

fun steimatzkyAltMatches(query: String, alt: String): Boolean {
    val wanted = normalizeLookupTitle(query)
    val candidate = normalizeLookupTitle(alt)
    if (wanted.isBlank() || candidate.isBlank()) return false
    if (candidate == wanted) return true
    if (!candidate.contains(wanted)) return false
    return rejectedExtraWords.none { word ->
        val token = normalizeLookupTitle(word)
        candidate.contains(token) && !wanted.contains(token)
    }
}

fun parseSteimatzkyPhotos(html: String): List<Pair<String, String>> {
    val images = Regex("""<img\b[^>]*>""", RegexOption.IGNORE_CASE).findAll(html)
    return images.mapNotNull { match ->
        val tag = match.value
        if (!tag.contains("product-image-photo")) return@mapNotNull null
        val src = htmlAttr(tag, "src") ?: return@mapNotNull null
        if (src.contains("placeholder", ignoreCase = true)) return@mapNotNull null
        val alt = htmlAttr(tag, "alt").orEmpty()
        src to alt
    }.toList()
}

fun wikipediaTitleAccepts(query: String, pageTitle: String): Boolean {
    val page = pageTitle.trim()
    if (page.isBlank()) return false
    if (page.contains("(סרט)") || page.contains("(סדרה)") || page.contains("משחק")) return false
    val wanted = normalizeLookupTitle(query)
    Regex("""\(([^)]+)\)""").findAll(page).forEach { match ->
        val inside = match.groupValues[1]
        if (inside.contains("סרט") || inside.contains("סדרה") || inside.contains("משחק")) return false
        val token = normalizeLookupTitle(inside)
        if (token.isNotBlank() && !wanted.contains(token)) return false
    }
    val bare = normalizeLookupTitle(page.substringBefore("("))
    if (wanted.isBlank() || bare.isBlank()) return false
    return bare == wanted || bare.contains(wanted) || wanted.contains(bare)
}

fun isLatinTitle(title: String): Boolean {
    val letters = title.filter { it.isLetter() }
    if (letters.isEmpty()) return false
    val latin = letters.count { it in 'A'..'Z' || it in 'a'..'z' }
    return latin * 2 >= letters.length
}

fun upgradeItunesArtwork(url: String): String = url.replace("100x100bb", "600x600bb")

fun imageLooksValid(code: Int, contentType: String?, bytesRead: Int, contentLength: Long): Boolean {
    if (code != 200) return false
    if (contentType != null && !contentType.substringBefore(";").trim().startsWith("image/")) return false
    val size = if (contentLength > 0) contentLength else bytesRead.toLong()
    return size > 2_048
}

private val israelDate: DateTimeFormatter =
    DateTimeFormatter.ofPattern("dd.MM.yyyy").withLocale(Locale.forLanguageTag("he-IL"))

fun formatRecommendationDate(epochMs: Long): String =
    israelDate.format(Instant.ofEpochMilli(epochMs).atZone(ZoneId.of("Asia/Jerusalem")))

const val CONFIRM_DEFAULT_ICONS = 3

private val knownGenres = mapOf(
    "פנטזיה" to 0xFF6B4C9A,
    "ילדים" to 0xFFE0A030,
    "נוער" to 0xFF2F8F86,
    "רומן" to 0xFFC46A4A,
    "רומן היסטורי" to 0xFF8C5A3C,
    "מתח" to 0xFF8E3B3B,
    "מדע" to 0xFF2F6F8F,
    "מדע בדיוני" to 0xFF3D5A80,
    "עיון" to 0xFF3E7A4A,
    "ביוגרפיה" to 0xFFA67C52,
    "היסטוריה" to 0xFF7A5B3A,
    "שירה" to 0xFFB76E79,
    "אהבה" to 0xFFC45C74,
    "קלאסיקה" to 0xFF6E5B4B,
    "פשע" to 0xFF5C3A3A,
    "מסתורין" to 0xFF4A5568,
)

private val extraGenreColors = listOf(
    0xFF5B8FA8,
    0xFFB86B4A,
    0xFF7A6BB0,
    0xFF3E8B6E,
    0xFFC47A3A,
    0xFF8A4F6D,
    0xFF3F6F8C,
    0xFFA34B6A,
)

val builtinGenres: List<String> = knownGenres.keys.toList()

val genreSwatches: List<Long> = (knownGenres.values + extraGenreColors).distinct()

const val EMPTY_GENRE_COLOR = 0xFFC4924AL

fun defaultGenreColor(genre: String): Long {
    val key = genre.trim()
    if (key.isBlank()) return EMPTY_GENRE_COLOR
    knownGenres[key]?.let { return it }
    return extraGenreColors[abs(key.hashCode()) % extraGenreColors.size]
}

fun genreColor(genre: String, overrides: Map<String, Long> = emptyMap()): Long {
    val key = genre.trim()
    if (key.isNotBlank()) overrides[key]?.let { return it }
    return defaultGenreColor(key)
}

fun encodeGenreColors(colors: Map<String, Long>): String =
    colors.entries.joinToString("\n") { (name, color) ->
        "${name.replace("\n", " ").replace("\t", " ")}\t${color.toULong().toString(16)}"
    }

fun decodeGenreColors(raw: String?): Map<String, Long> {
    if (raw.isNullOrBlank()) return emptyMap()
    return raw.lineSequence().mapNotNull { line ->
        val parts = line.split("\t")
        if (parts.size != 2) return@mapNotNull null
        val color = parts[1].toULongOrNull(16)?.toLong() ?: return@mapNotNull null
        parts[0].trim().takeIf { it.isNotBlank() }?.let { it to color }
    }.toMap()
}

private fun htmlAttr(tag: String, name: String): String? =
    Regex("""$name\s*=\s*("([^"]*)"|'([^']*)')""", RegexOption.IGNORE_CASE)
        .find(tag)
        ?.let { it.groupValues[2].ifBlank { it.groupValues[3] } }
