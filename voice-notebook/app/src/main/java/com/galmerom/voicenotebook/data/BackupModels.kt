package com.galmerom.voicenotebook.data

import kotlinx.serialization.Serializable

@Serializable
data class BackupDocument(
    val version: Int = 1,
    val categories: List<BackupCategory> = emptyList(),
    val ideas: List<BackupIdea> = emptyList(),
)

@Serializable
data class BackupCategory(
    val id: String,
    val name: String,
    val sortOrder: Int,
)

@Serializable
data class BackupIdea(
    val id: String,
    val title: String,
    val transcript: String,
    val categoryId: String,
    val categoryName: String,
    val status: String,
    val createdAt: Long,
    val updatedAt: Long,
    val reminderAt: Long? = null,
    val suggestedReminderAt: Long? = null,
    val summary: String? = null,
    val suggestedCategory: String? = null,
    val clips: List<BackupClip> = emptyList(),
)

@Serializable
data class BackupClip(
    val id: String,
    val fileName: String,
    val createdAt: Long,
    val contentHash: String = "",
    val driveFileId: String? = null,
)
