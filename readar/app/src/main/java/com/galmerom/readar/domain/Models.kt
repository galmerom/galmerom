package com.galmerom.readar.domain

const val SELF_ID = "self"
const val OTHER_ID = "other"
const val SELF_NAME = "איילת"
const val OTHER_NAME = "אחר"

data class Book(
    val id: String,
    val titles: List<String>,
    val authors: List<String>,
    val genre: String,
    val coverUrl: String?,
    val localCover: String?,
    val coverStoragePath: String?,
    val recipientId: String,
    val archived: Boolean,
    val rating: Int?,
    val review: String?,
    val archivedAt: Long?,
    val updatedAt: Long,
    val volumeKey: String?,
)

data class Recommendation(
    val id: String,
    val bookId: String?,
    val transcript: String,
    val bookIcons: Int,
    val fromWhom: String,
    val link: String?,
    val createdAt: Long,
    val uncertain: Boolean,
    val recipientId: String,
    val needsArchiveChoice: Boolean,
    val audioLocal: String?,
    val audioRemote: String?,
    val firstSeenAt: Long,
)

data class Person(
    val id: String,
    val name: String,
    val self: Boolean,
    val locked: Boolean,
)

data class PendingAudio(
    val id: String,
    val path: String,
    val transcript: String?,
    val createdAt: Long,
    val attempts: Int,
    val error: String?,
    val bookIcons: Int = CONFIRM_DEFAULT_ICONS,
)

data class Weights(
    val values: List<Double> = DEFAULT_WEIGHTS,
) {
    fun weightFor(icons: Int): Double {
        if (icons !in 1..5) return 1.0
        return values.getOrElse(icons - 1) { 1.0 }
    }

    companion object {
        val DEFAULT_WEIGHTS = listOf(0.6, 0.8, 1.0, 1.2, 1.4)
    }
}

data class BookGroup(
    val book: Book,
    val recommendations: List<Recommendation>,
    val score: Double,
    val latestAt: Long,
)

data class ParsedRecommendation(
    val titles: List<String>,
    val authors: List<String>,
    val genre: String,
    val bookIcons: Int,
    val fromWhom: String,
    val recipientName: String,
    val link: String?,
    val confident: Boolean,
)

data class DraftRecommendation(
    val parsed: ParsedRecommendation,
    val transcript: String,
    val audioPath: String,
)

fun Book.displayTitle(): String = titles.firstOrNull { it.isNotBlank() } ?: "ספר בלי שם"

fun Book.displayAuthor(): String = authors.firstOrNull { it.isNotBlank() }.orEmpty()

fun personName(people: List<Person>, id: String): String =
    people.firstOrNull { it.id == id }?.name ?: OTHER_NAME
