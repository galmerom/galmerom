package com.galmerom.voicenotebook.data

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "categories")
data class CategoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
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
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val text: String,
    val categoryId: Long,
    val status: String,
    val createdAt: Long,
    val updatedAt: Long,
    val reminderAt: Long? = null,
    val seen: Boolean = false,
    val pendingTranscription: Boolean = false,
    val transcriptionError: String? = null,
    val driveFileId: String? = null,
    val lastBackedUpAt: Long? = null,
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
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val ideaId: Long,
    val fileName: String,
    val createdAt: Long,
    val durationMs: Long = 0,
    val transcribed: Boolean = false,
    val failed: Boolean = false,
    val driveFileId: String? = null,
)
