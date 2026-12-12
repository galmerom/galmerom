package com.galmerom.readar.data

import com.galmerom.readar.data.db.BookEntity
import com.galmerom.readar.data.db.PendingAudioEntity
import com.galmerom.readar.data.db.PersonEntity
import com.galmerom.readar.data.db.RecommendationEntity
import com.galmerom.readar.domain.Book
import com.galmerom.readar.domain.PendingAudio
import com.galmerom.readar.domain.Person
import com.galmerom.readar.domain.Recommendation
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json

internal val storedJson = Json { ignoreUnknownKeys = true }

private val stringList = ListSerializer(String.serializer())

internal fun encodeNames(values: List<String>): String = storedJson.encodeToString(stringList, values)

internal fun decodeNames(raw: String): List<String> = try {
    storedJson.decodeFromString(stringList, raw)
} catch (_: Exception) {
    emptyList()
}

internal fun BookEntity.toDomain() = Book(
    id = id,
    titles = decodeNames(titlesJson),
    authors = decodeNames(authorsJson),
    genre = genre,
    coverUrl = coverUrl,
    localCover = localCover,
    coverStoragePath = coverStoragePath,
    recipientId = recipientId,
    archived = archived,
    rating = rating,
    review = review,
    archivedAt = archivedAt,
    updatedAt = updatedAt,
    volumeKey = volumeKey,
)

internal fun Book.toEntity(pendingSync: Boolean) = BookEntity(
    id = id,
    titlesJson = encodeNames(titles),
    authorsJson = encodeNames(authors),
    genre = genre,
    coverUrl = coverUrl,
    localCover = localCover,
    coverStoragePath = coverStoragePath,
    recipientId = recipientId,
    archived = archived,
    rating = rating,
    review = review,
    archivedAt = archivedAt,
    updatedAt = updatedAt,
    volumeKey = volumeKey,
    pendingSync = pendingSync,
)

internal fun RecommendationEntity.toDomain() = Recommendation(
    id = id,
    bookId = bookId,
    transcript = transcript,
    bookIcons = bookIcons,
    fromWhom = fromWhom,
    link = link,
    createdAt = createdAt,
    uncertain = uncertain,
    recipientId = recipientId,
    needsArchiveChoice = needsArchiveChoice,
    audioLocal = audioLocal,
    audioRemote = audioRemote,
    firstSeenAt = firstSeenAt,
)

internal fun Recommendation.toEntity(pendingSync: Boolean) = RecommendationEntity(
    id = id,
    bookId = bookId,
    transcript = transcript,
    bookIcons = bookIcons,
    fromWhom = fromWhom,
    link = link,
    createdAt = createdAt,
    uncertain = uncertain,
    recipientId = recipientId,
    needsArchiveChoice = needsArchiveChoice,
    audioLocal = audioLocal,
    audioRemote = audioRemote,
    firstSeenAt = firstSeenAt,
    pendingSync = pendingSync,
)

internal fun PersonEntity.toDomain() = Person(id = id, name = name, self = self, locked = locked)

internal fun Person.toEntity(sortOrder: Int, pendingSync: Boolean) = PersonEntity(
    id = id,
    name = name,
    self = self,
    locked = locked,
    sortOrder = sortOrder,
    pendingSync = pendingSync,
)

internal fun PendingAudioEntity.toDomain() = PendingAudio(
    id = id,
    path = path,
    transcript = transcript,
    createdAt = createdAt,
    attempts = attempts,
    error = error,
    bookIcons = bookIcons,
)
