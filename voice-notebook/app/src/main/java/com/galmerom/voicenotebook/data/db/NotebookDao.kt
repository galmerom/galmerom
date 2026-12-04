package com.galmerom.voicenotebook.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface NotebookDao {
    @Query("SELECT * FROM categories ORDER BY sortOrder, name")
    fun observeCategories(): Flow<List<CategoryEntity>>

    @Query("SELECT * FROM ideas ORDER BY createdAt DESC")
    fun observeIdeas(): Flow<List<IdeaEntity>>

    @Query("SELECT * FROM clips ORDER BY createdAt")
    fun observeClips(): Flow<List<ClipEntity>>

    @Query("SELECT * FROM categories ORDER BY sortOrder, name")
    suspend fun categories(): List<CategoryEntity>

    @Query("SELECT * FROM ideas")
    suspend fun ideas(): List<IdeaEntity>

    @Query("SELECT * FROM clips")
    suspend fun clips(): List<ClipEntity>

    @Query("SELECT * FROM ideas WHERE id = :id")
    suspend fun idea(id: String): IdeaEntity?

    @Query("SELECT * FROM clips WHERE id = :id")
    suspend fun clip(id: String): ClipEntity?

    @Query("SELECT * FROM clips WHERE ideaId = :ideaId ORDER BY createdAt")
    suspend fun clipsFor(ideaId: String): List<ClipEntity>

    @Query("SELECT * FROM clips WHERE transcribed = 0")
    suspend fun untranscribed(): List<ClipEntity>

    @Query("SELECT * FROM ideas WHERE reminderAt IS NOT NULL AND status != 'DONE'")
    suspend fun ideasWithReminders(): List<IdeaEntity>

    @Query("SELECT * FROM reminders ORDER BY fireAt")
    fun observeReminders(): Flow<List<ReminderEntity>>

    @Query("SELECT * FROM reminders")
    suspend fun reminders(): List<ReminderEntity>

    @Query("SELECT * FROM reminders WHERE ideaId = :ideaId ORDER BY fireAt")
    suspend fun remindersFor(ideaId: String): List<ReminderEntity>

    @Query("SELECT * FROM reminders WHERE id = :id")
    suspend fun reminder(id: String): ReminderEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertReminder(reminder: ReminderEntity)

    @Query("DELETE FROM reminders WHERE id = :id")
    suspend fun deleteReminder(id: String)

    @Query("DELETE FROM reminders WHERE ideaId = :ideaId")
    suspend fun deleteRemindersFor(ideaId: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCategory(category: CategoryEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertIdea(idea: IdeaEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertClip(clip: ClipEntity)

    @Query("DELETE FROM categories WHERE id = :id")
    suspend fun deleteCategory(id: String)

    @Query("DELETE FROM ideas WHERE id = :id")
    suspend fun deleteIdea(id: String)

    @Query("DELETE FROM clips WHERE id = :id")
    suspend fun deleteClip(id: String)

    @Query("UPDATE ideas SET categoryId = :toId WHERE categoryId = :fromId")
    suspend fun moveIdeas(fromId: String, toId: String)
}
