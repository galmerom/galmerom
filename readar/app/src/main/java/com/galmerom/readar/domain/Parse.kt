package com.galmerom.readar.domain

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

private val json = Json {
    ignoreUnknownKeys = true
    isLenient = true
    explicitNulls = false
}

@Serializable
private data class ParsedPayload(val books: List<ParsedBookDto> = emptyList())

@Serializable
private data class ParsedBookDto(
    val titles: List<String> = emptyList(),
    val authors: List<String> = emptyList(),
    val genre: String = "",
    val bookIcons: Int = 0,
    val fromWhom: String = "",
    val recipient: String = "",
    val link: String = "",
    val confident: Boolean = true,
)

sealed interface ParseOutcome {
    data class Ok(val books: List<ParsedRecommendation>) : ParseOutcome
    data class Invalid(val reason: String) : ParseOutcome
}

fun iconsFromSpeech(text: String): Int? {
    val compact = text.replace(Regex("\\s+"), " ")
    Regex("([1-5])\\s*ספר").find(compact)?.let { return it.groupValues[1].toInt() }
    val words = listOf(
        5 to listOf("חמישה ספר", "חמש ספר"),
        4 to listOf("ארבעה ספר", "ארבע ספר"),
        3 to listOf("שלושה ספר", "שלוש ספר"),
        2 to listOf("שני ספר", "שניים ספר", "שתי ספר"),
        1 to listOf("ספר אחד"),
    )
    for ((count, keys) in words) {
        if (keys.any { compact.contains(it) }) return count
    }
    if (compact.contains("המלצה חמה") || compact.contains("מומלץ בחום")) return 5
    return null
}

fun parseRecommendationJson(raw: String, transcriptForWeight: String): ParseOutcome {
    val body = extractJson(raw)
    if (body.isBlank()) return ParseOutcome.Invalid("אין תשובה לזיהוי הספרים")
    val payload = try {
        json.decodeFromString<ParsedPayload>(body)
    } catch (_: Exception) {
        return ParseOutcome.Invalid("זיהוי הספרים לא חזר בפורמט ברור")
    }
    if (payload.books.isEmpty()) return ParseOutcome.Invalid("לא זוהה ספר בתמלול")
    val speech = if (payload.books.size == 1) iconsFromSpeech(transcriptForWeight) else null
    val books = payload.books.map { dto ->
        val titles = dto.titles.map { it.trim() }.filter { it.isNotBlank() }
        val icons = when {
            dto.bookIcons in 1..5 -> dto.bookIcons
            speech != null -> speech
            else -> 3
        }
        val recipient = dto.recipient.trim().ifBlank { SELF_NAME }
        ParsedRecommendation(
            titles = titles,
            authors = dto.authors.map { it.trim() }.filter { it.isNotBlank() },
            genre = dto.genre.trim(),
            bookIcons = icons,
            fromWhom = dto.fromWhom.trim(),
            recipientName = recipient,
            link = dto.link.trim().ifBlank { null },
            confident = dto.confident && titles.isNotEmpty(),
        )
    }
    return ParseOutcome.Ok(books)
}

fun draftsFromParse(
    outcome: ParseOutcome,
    transcript: String,
    audioPath: String,
): List<DraftRecommendation> {
    val parsed = (outcome as? ParseOutcome.Ok)?.books.orEmpty()
    if (parsed.isEmpty()) {
        return listOf(
            DraftRecommendation(
                parsed = ParsedRecommendation(
                    titles = emptyList(),
                    authors = emptyList(),
                    genre = "",
                    bookIcons = iconsFromSpeech(transcript) ?: 3,
                    fromWhom = "",
                    recipientName = SELF_NAME,
                    link = null,
                    confident = false,
                ),
                transcript = transcript,
                audioPath = audioPath,
            ),
        )
    }
    return parsed.map { DraftRecommendation(it, transcript, audioPath) }
}

private fun extractJson(raw: String): String {
    var text = raw.trim()
    if (text.startsWith("```")) {
        text = text.removePrefix("```json").removePrefix("```JSON").removePrefix("```").trim()
        if (text.endsWith("```")) text = text.removeSuffix("```").trim()
    }
    val start = text.indexOf('{')
    val end = text.lastIndexOf('}')
    if (start >= 0 && end > start) return text.substring(start, end + 1)
    return text
}

fun alreadyReadLabel(rating: Int?): String =
    if (rating == null) "כבר קראת" else "כבר קראת (דירוג ${rating}★)"

fun preferGenre(fromSpeech: String, fromLookup: String): String {
    if (fromLookup.any { it in '\u0590'..'\u05FF' }) return fromLookup
    if (fromSpeech.any { it in '\u0590'..'\u05FF' }) return fromSpeech
    return fromLookup.ifBlank { fromSpeech }
}

@Serializable
private data class CloudPayload(
    val transcript: String = "",
    val title: String = "",
    val author: String = "",
    val recommender: String = "",
    val genre: String = "",
    val weight: Int = 0,
    val recipient: String = "",
    val notes: String = "",
    val confidence: Double = 1.0,
    val books: List<CloudBookPayload> = emptyList(),
)

@Serializable
private data class CloudBookPayload(
    val title: String = "",
    val author: String = "",
    val recommender: String = "",
    val genre: String = "",
    val weight: Int = 0,
    val recipient: String = "",
    val notes: String = "",
)

data class CloudAnalysis(
    val transcript: String,
    val books: ParseOutcome,
)

fun parseCloudAnalysis(raw: String): CloudAnalysis {
    val payload = try {
        json.decodeFromString<CloudPayload>(extractJson(raw))
    } catch (_: Exception) {
        return CloudAnalysis("", ParseOutcome.Invalid("תשובת התמלול לא הייתה תקינה"))
    }
    val rows = payload.books.ifEmpty {
        if (payload.title.isBlank()) {
            emptyList()
        } else {
            listOf(
                CloudBookPayload(
                    title = payload.title,
                    author = payload.author,
                    recommender = payload.recommender,
                    genre = payload.genre,
                    weight = payload.weight,
                    recipient = payload.recipient,
                    notes = payload.notes,
                ),
            )
        }
    }
    if (rows.isEmpty()) {
        return CloudAnalysis(payload.transcript.trim(), ParseOutcome.Invalid("לא זוהה ספר בתמלול"))
    }
    val speech = if (rows.size == 1) iconsFromSpeech(payload.transcript) else null
    val confident = payload.confidence >= 0.5
    val books = rows.map { row ->
        val title = row.title.trim()
        val icons = when {
            row.weight in 1..5 -> row.weight
            speech != null -> speech
            else -> 3
        }
        ParsedRecommendation(
            titles = listOf(title).filter { it.isNotBlank() },
            authors = listOf(row.author.trim()).filter { it.isNotBlank() },
            genre = row.genre.trim(),
            bookIcons = icons,
            fromWhom = row.recommender.trim(),
            recipientName = row.recipient.trim().ifBlank { SELF_NAME },
            link = null,
            confident = confident && title.isNotBlank(),
        )
    }
    return CloudAnalysis(payload.transcript.trim(), ParseOutcome.Ok(books))
}

fun normalizeCoverUrl(raw: String?): String? {
    val trimmed = raw?.trim().orEmpty()
    if (trimmed.isBlank() || trimmed.equals("null", ignoreCase = true)) return null
    var url = trimmed.replace(Regex("^http://", RegexOption.IGNORE_CASE), "https://")
    url = url.replace("&edge=curl", "")
    url = url.replace("?edge=curl&", "?").replace("?edge=curl", "")
    url = url.replace("zoom=1", "zoom=2")
    if ((url.contains("books.google.") || url.contains("books.googleusercontent.")) && !url.contains("zoom=")) {
        url += if ('?' in url) "&zoom=2" else "?zoom=2"
    }
    return url.replace("?&", "?").trimEnd('?', '&')
}

fun googleBooksQueryVariants(title: String, author: String): List<String> {
    val book = title.trim()
    val person = author.trim()
    return buildList {
        if (book.isNotBlank() && person.isNotBlank()) add("intitle:$book inauthor:$person")
        if (book.isNotBlank()) add("intitle:$book")
        val plain = listOf(book, person).filter { it.isNotBlank() }.joinToString(" ")
        if (plain.isNotBlank()) add(plain)
    }.distinct()
}

fun openLibraryCoverUrl(coverId: Int): String? =
    if (coverId > 0) "https://covers.openlibrary.org/b/id/$coverId-M.jpg" else null
