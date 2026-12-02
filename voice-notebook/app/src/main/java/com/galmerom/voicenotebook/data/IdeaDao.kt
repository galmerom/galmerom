package com.galmerom.voicenotebook.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface IdeaDao {
    @Query("SELECT * FROM categories ORDER BY sortOrder ASC, id ASC")
    fun observeCategories(): Flow<List<CategoryEntity>>

    @Query("SELECT * FROM categories ORDER BY sortOrder ASC, id ASC")
    suspend fun categories(): List<CategoryEntity>

    @Query("SELECT COUNT(*) FROM categories")
    suspend fun categoryCount(): Int

    @Insert
    suspend fun insertCategory(category: CategoryEntity): Long

    @Update
    suspend fun updateCategory(category: CategoryEntity)

    @Query("DELETE FROM categories WHERE id = :id")
    suspend fun deleteCategory(id: Long)

    @Query("UPDATE ideas SET categoryId = :toId, updatedAt = :now WHERE categoryId = :fromId")
    suspend fun moveIdeas(fromId: Long, toId: Long, now: Long)

    @Insert
    suspend fun insertIdea(idea: IdeaEntity): Long

    @Update
    suspend fun updateIdea(idea: IdeaEntity)

    @Query("SELECT * FROM ideas WHERE id = :id")
    suspend fun getIdea(id: Long): IdeaEntity?

    @Query("SELECT * FROM ideas WHERE id = :id")
    fun observeIdea(id: Long): Flow<IdeaEntity?>

    @Query("SELECT * FROM ideas ORDER BY createdAt ASC")
    fun observeIdeas(): Flow<List<IdeaEntity>>

    @Query(
        """
        SELECT * FROM ideas
        WHERE (:includeDone = 1 OR status != 'DONE')
        AND (
            title LIKE '%' || :query || '%' ESCAPE '\'
            OR text LIKE '%' || :query || '%' ESCAPE '\'
        )
        ORDER BY createdAt ASC
        """,
    )
    fun search(query: String, includeDone: Int): Flow<List<IdeaEntity>>

    @Query("UPDATE ideas SET seen = 1 WHERE id = :id")
    suspend fun markSeen(id: Long)

    @Insert
    suspend fun insertClip(clip: ClipEntity): Long

    @Query("SELECT * FROM clips WHERE ideaId = :ideaId ORDER BY createdAt ASC")
    fun observeClips(ideaId: Long): Flow<List<ClipEntity>>

    @Query("SELECT * FROM clips WHERE ideaId = :ideaId ORDER BY createdAt ASC")
    suspend fun clipsFor(ideaId: Long): List<ClipEntity>

    @Query("SELECT * FROM clips WHERE id = :id")
    suspend fun getClip(id: Long): ClipEntity?

    @Query("SELECT COUNT(*) FROM clips WHERE ideaId = :ideaId AND transcribed = 0 AND failed = 0")
    suspend fun pendingCount(ideaId: Long): Int

    @Query("UPDATE clips SET transcribed = 1, failed = 0 WHERE id = :id")
    suspend fun markClipTranscribed(id: Long)

    @Query("UPDATE clips SET failed = :failed WHERE id = :id")
    suspend fun setClipFailed(id: Long, failed: Boolean)

    @Query("UPDATE clips SET driveFileId = :driveId WHERE id = :id")
    suspend fun markClipBackedUp(id: Long, driveId: String)

    @Query("SELECT * FROM ideas WHERE reminderAt IS NOT NULL")
    suspend fun ideasWithReminders(): List<IdeaEntity>

    @Query(
        """
        SELECT * FROM ideas
        WHERE lastBackedUpAt IS NULL
           OR updatedAt > lastBackedUpAt
           OR id IN (SELECT ideaId FROM clips WHERE driveFileId IS NULL)
        ORDER BY updatedAt ASC
        """,
    )
    suspend fun ideasNeedingBackup(): List<IdeaEntity>
}
