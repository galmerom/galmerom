package com.galmerom.voicenotebook.data.db

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "categories")
data class CategoryEntity(
    @PrimaryKey val id: String,
    val name: String,
    val sortOrder: Int,
)

@Entity(
    tableName = "ideas",
    foreignKeys = [
        ForeignKey(
            entity = CategoryEntity::class,
            parentColumns = ["id"],
            childColumns = ["categoryId"],
            onDelete = ForeignKey.RESTRICT,
        ),
    ],
    indices = [Index("categoryId")],
)
data class IdeaEntity(
    @PrimaryKey val id: String,
    val title: String,
    val transcript: String,
    val categoryId: String,
    val status: String,
    val createdAt: Long,
    val updatedAt: Long,
    val reminderAt: Long?,
    val suggestedReminderAt: Long?,
    val pendingTranscription: Boolean,
    val transcriptionError: String?,
    val categoryTouched: Boolean,
    val summary: String? = null,
    val suggestedCategory: String? = null,
)

@Entity(
    tableName = "reminders",
    foreignKeys = [
        ForeignKey(
            entity = IdeaEntity::class,
            parentColumns = ["id"],
            childColumns = ["ideaId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("ideaId")],
)
data class ReminderEntity(
    @PrimaryKey val id: String,
    val ideaId: String,
    val fireAt: Long,
    val kind: String,
    val recurrence: String? = null,
)

@Entity(
    tableName = "clips",
    foreignKeys = [
        ForeignKey(
            entity = IdeaEntity::class,
            parentColumns = ["id"],
            childColumns = ["ideaId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("ideaId")],
)
data class ClipEntity(
    @PrimaryKey val id: String,
    val ideaId: String,
    val fileName: String,
    val createdAt: Long,
    val contentHash: String,
    val driveFileId: String?,
    val transcribed: Boolean,
)
