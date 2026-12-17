package com.galmerom.readar.data.db

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import com.galmerom.readar.domain.CONFIRM_DEFAULT_ICONS
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "books")
data class BookEntity(
    @PrimaryKey val id: String,
    val titlesJson: String,
    val authorsJson: String,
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
    val pendingSync: Boolean,
)

@Entity(tableName = "recommendations")
data class RecommendationEntity(
    @PrimaryKey val id: String,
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
    val pendingSync: Boolean,
)

@Entity(tableName = "people")
data class PersonEntity(
    @PrimaryKey val id: String,
    val name: String,
    val self: Boolean,
    val locked: Boolean,
    val sortOrder: Int,
    val pendingSync: Boolean,
)

@Entity(tableName = "pending_audio")
data class PendingAudioEntity(
    @PrimaryKey val id: String,
    val path: String,
    val transcript: String?,
    val createdAt: Long,
    val attempts: Int,
    val error: String?,
    val bookIcons: Int = CONFIRM_DEFAULT_ICONS,
)

@Entity(tableName = "tombstones")
data class TombstoneEntity(
    @PrimaryKey val key: String,
    val collection: String,
    val docId: String,
)

@Dao
interface ReadarDao {
    @Query("SELECT * FROM books")
    fun books(): Flow<List<BookEntity>>

    @Query("SELECT * FROM books")
    suspend fun booksOnce(): List<BookEntity>

    @Query("SELECT * FROM recommendations")
    fun recommendations(): Flow<List<RecommendationEntity>>

    @Query("SELECT * FROM recommendations")
    suspend fun recommendationsOnce(): List<RecommendationEntity>

    @Query("SELECT * FROM people ORDER BY sortOrder, name")
    fun people(): Flow<List<PersonEntity>>

    @Query("SELECT * FROM people ORDER BY sortOrder, name")
    suspend fun peopleOnce(): List<PersonEntity>

    @Query("SELECT COUNT(*) FROM people")
    suspend fun peopleCount(): Int

    @Query("SELECT * FROM pending_audio ORDER BY createdAt DESC")
    fun pending(): Flow<List<PendingAudioEntity>>

    @Query("SELECT * FROM pending_audio ORDER BY createdAt")
    suspend fun pendingOnce(): List<PendingAudioEntity>

    @Query("SELECT * FROM tombstones")
    suspend fun tombstones(): List<TombstoneEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertBook(row: BookEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertRecommendation(row: RecommendationEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPerson(row: PersonEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPending(row: PendingAudioEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTombstone(row: TombstoneEntity)

    @Query("DELETE FROM books WHERE id = :id")
    suspend fun deleteBook(id: String)

    @Query("DELETE FROM recommendations WHERE id = :id")
    suspend fun deleteRecommendation(id: String)

    @Query("DELETE FROM recommendations WHERE bookId = :bookId")
    suspend fun deleteRecommendationsForBook(bookId: String)

    @Query("DELETE FROM people WHERE id = :id")
    suspend fun deletePerson(id: String)

    @Query("DELETE FROM pending_audio WHERE id = :id")
    suspend fun deletePending(id: String)

    @Query("DELETE FROM tombstones WHERE key = :key")
    suspend fun deleteTombstone(key: String)

    @Query("UPDATE books SET recipientId = :to, pendingSync = 1, updatedAt = :now WHERE recipientId = :from")
    suspend fun reassignBooks(from: String, to: String, now: Long)

    @Query("UPDATE recommendations SET recipientId = :to, pendingSync = 1 WHERE recipientId = :from")
    suspend fun reassignRecommendations(from: String, to: String)

    @Query("DELETE FROM books")
    suspend fun clearBooks()

    @Query("DELETE FROM recommendations")
    suspend fun clearRecommendations()

    @Query("DELETE FROM people")
    suspend fun clearPeople()

    @Query("DELETE FROM pending_audio")
    suspend fun clearPending()

    @Query("DELETE FROM tombstones")
    suspend fun clearTombstones()
}
