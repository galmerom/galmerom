package com.galmerom.voicenotebook.data

import android.content.Context
import com.galmerom.voicenotebook.data.db.CategoryEntity
import com.galmerom.voicenotebook.data.db.ClipEntity
import com.galmerom.voicenotebook.data.db.IdeaEntity
import com.galmerom.voicenotebook.data.db.NotebookDao
import com.galmerom.voicenotebook.data.db.ReminderEntity
import com.galmerom.voicenotebook.domain.CategoryInbox
import com.galmerom.voicenotebook.domain.CategoryParsing
import com.galmerom.voicenotebook.domain.ReminderParsing
import com.galmerom.voicenotebook.domain.TranscriptionRun
import com.galmerom.voicenotebook.domain.IdeaStatus
import com.galmerom.voicenotebook.domain.ParsedClassification
import com.galmerom.voicenotebook.domain.appendTranscript
import java.time.Instant
import java.util.UUID
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

data class NewClip(
    val ideaId: String,
    val clipId: String,
    val file: java.io.File,
    val createdIdea: Boolean,
)

/**
 * Reminders created from one transcription. [failedCount] counts requested
 * reminders whose time could not be determined: no row is stored for them and
 * nothing fires; the caller surfaces «לא הצלחתי לקבוע תזכורת» instead.
 */
data class AppliedReminders(
    val created: List<ReminderEntity> = emptyList(),
    val failedCount: Int = 0,
)

class NotebookRepository(
    private val dao: NotebookDao,
    private val context: Context,
) {
    private val gate = Mutex()

    val categories: Flow<List<CategoryEntity>> = dao.observeCategories()
    val ideas: Flow<List<IdeaEntity>> = dao.observeIdeas()
    val clips: Flow<List<ClipEntity>> = dao.observeClips()
    val reminders: Flow<List<ReminderEntity>> = dao.observeReminders()

    suspend fun ensureDefaults() = gate.withLock { seedCategories() }

    private suspend fun seedCategories() {
        val existing = dao.categories()
        if (existing.none { it.name == CategoryInbox.NAME }) {
            dao.upsertCategory(CategoryEntity(UUID.randomUUID().toString(), CategoryInbox.NAME, CategoryInbox.SORT))
        }
        if (existing.isEmpty()) {
            CategoryParsing.defaults.forEachIndexed { index, name ->
                dao.upsertCategory(CategoryEntity(UUID.randomUUID().toString(), name, index))
            }
        }
    }

    suspend fun createRecording(appendToIdeaId: String?): NewClip = gate.withLock {
        seedCategories()
        val categories = dao.categories()
        val now = System.currentTimeMillis()
        val clipId = UUID.randomUUID().toString()
        val fileName = "$clipId.m4a"
        val existing = appendToIdeaId?.let { dao.idea(it) }
        val ideaId: String
        val createdIdea: Boolean
        if (existing != null) {
            ideaId = existing.id
            createdIdea = false
            dao.upsertIdea(
                existing.copy(
                    pendingTranscription = true,
                    transcriptionError = null,
                    updatedAt = now,
                ),
            )
        } else {
            ideaId = UUID.randomUUID().toString()
            createdIdea = true
            val categoryId = categories.firstOrNull { it.name == CategoryInbox.NAME }?.id
                ?: categories.first().id
            dao.upsertIdea(
                IdeaEntity(
                    id = ideaId,
                    title = CategoryParsing.PENDING_TITLE,
                    transcript = "",
                    categoryId = categoryId,
                    status = IdeaStatus.NEW.name,
                    createdAt = now,
                    updatedAt = now,
                    reminderAt = null,
                    suggestedReminderAt = null,
                    pendingTranscription = true,
                    transcriptionError = null,
                    categoryTouched = false,
                ),
            )
        }
        dao.upsertClip(
            ClipEntity(
                id = clipId,
                ideaId = ideaId,
                fileName = fileName,
                createdAt = now,
                contentHash = "",
                driveFileId = null,
                transcribed = false,
            ),
        )
        NewClip(ideaId, clipId, AudioFiles.file(context, fileName), createdIdea)
    }

    suspend fun abandonFailedRecording(created: NewClip) = gate.withLock {
        created.file.delete()
        dao.deleteClip(created.clipId)
        if (created.createdIdea) {
            dao.deleteIdea(created.ideaId)
        } else {
            val idea = dao.idea(created.ideaId) ?: return@withLock
            val pending = dao.clipsFor(created.ideaId).any { !it.transcribed }
            dao.upsertIdea(idea.copy(pendingTranscription = pending, transcriptionError = "ההקלטה נכשלה"))
        }
    }

    suspend fun finalizeClip(clipId: String) = gate.withLock {
        val clip = dao.clip(clipId) ?: return@withLock
        val file = AudioFiles.file(context, clip.fileName)
        if (!file.isFile) return@withLock
        dao.upsertClip(clip.copy(contentHash = AudioFiles.md5(file)))
    }

    suspend fun clip(clipId: String): ClipEntity? = dao.clip(clipId)

    suspend fun idea(ideaId: String): IdeaEntity? = dao.idea(ideaId)

    suspend fun categoryNames(): List<String> = dao.categories().map { it.name }

    suspend fun untranscribed(): List<ClipEntity> = dao.untranscribed()

    suspend fun failInterruptedTranscriptions() = gate.withLock {
        val now = System.currentTimeMillis()
        dao.ideas().filter { TranscriptionRun.isTranscribing(it.pendingTranscription, it.transcriptionError) }
            .forEach { idea ->
                dao.upsertIdea(
                    idea.copy(
                        pendingTranscription = false,
                        transcriptionError = TranscriptionRun.INTERRUPTED,
                        updatedAt = now,
                    ),
                )
            }
    }

    suspend fun ideasWithReminders(): List<IdeaEntity> = dao.ideasWithReminders()

    suspend fun allClips(): List<ClipEntity> = dao.clips()

    suspend fun applyTranscription(
        ideaId: String,
        clipId: String,
        parsed: ParsedClassification,
    ): AppliedReminders = gate.withLock {
        val idea = dao.idea(ideaId) ?: return@withLock AppliedReminders()
        val clip = dao.clip(clipId) ?: return@withLock AppliedReminders()
        val clips = dao.clipsFor(ideaId)
        val append = idea.transcript.isNotBlank() || clips.any { it.id != clipId && it.transcribed }
        val categories = dao.categories()
        val inbox = categories.firstOrNull { it.name == CategoryInbox.NAME }
        val matched = categories.firstOrNull { it.name == parsed.category && it.name != CategoryInbox.NAME }
        val now = System.currentTimeMillis()
        val title = when {
            append -> idea.title
            idea.title.isBlank() || idea.title == CategoryParsing.PENDING_TITLE ->
                parsed.title.ifBlank { CategoryParsing.PENDING_TITLE }
            else -> idea.title
        }
        val transcript = if (append) {
            appendTranscript(idea.transcript, parsed.transcript, Instant.ofEpochMilli(clip.createdAt))
        } else {
            parsed.transcript
        }
        val categoryId = if (idea.categoryTouched) idea.categoryId else inbox?.id ?: idea.categoryId
        val suggestion = if (idea.reminderAt == null && parsed.reminder != null) {
            parsed.reminder.toEpochMilli()
        } else {
            idea.suggestedReminderAt
        }
        val stillPending = clips.any { it.id != clipId && !it.transcribed }
        dao.upsertIdea(
            idea.copy(
                title = title,
                transcript = transcript,
                categoryId = categoryId,
                suggestedReminderAt = suggestion,
                pendingTranscription = stillPending,
                transcriptionError = null,
                summary = parsed.summary?.ifBlank { null } ?: idea.summary,
                suggestedCategory = matched?.name ?: idea.suggestedCategory,
                updatedAt = now,
            ),
        )
        dao.upsertClip(clip.copy(transcribed = true))
        val created = mutableListOf<ReminderEntity>()
        var failedCount = 0
        for (spoken in parsed.spoken) {
            val resolved = ReminderParsing.resolve(spoken, Instant.ofEpochMilli(now))
            if (resolved == null) {
                // Requested but undeterminable: no row, no immediate firing.
                failedCount++
                continue
            }
            val row = ReminderEntity(
                id = UUID.randomUUID().toString(),
                ideaId = ideaId,
                fireAt = resolved.fireAt.toEpochMilli(),
                kind = if (resolved.immediate) "notify" else resolved.kind.name.lowercase(),
                recurrence = ReminderParsing.encode(resolved.recurrence),
            )
            dao.upsertReminder(row)
            created += row
        }
        if (created.isNotEmpty()) {
            val earliest = dao.remindersFor(ideaId).minOfOrNull { it.fireAt }
            val fresh = dao.idea(ideaId)
                ?: return@withLock AppliedReminders(created, failedCount)
            dao.upsertIdea(fresh.copy(reminderAt = earliest, suggestedReminderAt = null))
        }
        AppliedReminders(created, failedCount)
    }

    suspend fun prepareRetry(ideaId: String) = gate.withLock {
        val idea = dao.idea(ideaId) ?: return@withLock
        dao.upsertIdea(
            idea.copy(
                transcriptionError = null,
                pendingTranscription = true,
                updatedAt = System.currentTimeMillis(),
            ),
        )
    }

    suspend fun markTranscriptionProblem(ideaId: String, message: String, pending: Boolean) = gate.withLock {
        val idea = dao.idea(ideaId) ?: return@withLock
        dao.upsertIdea(idea.copy(transcriptionError = message, pendingTranscription = pending))
    }

    suspend fun updateText(id: String, title: String, transcript: String) = gate.withLock {
        val idea = dao.idea(id) ?: return@withLock
        dao.upsertIdea(
            idea.copy(
                title = title.trim().ifBlank { "רעיון" },
                transcript = transcript,
                updatedAt = System.currentTimeMillis(),
            ),
        )
    }

    suspend fun setCategory(id: String, categoryId: String) = gate.withLock {
        val idea = dao.idea(id) ?: return@withLock
        dao.upsertIdea(
            idea.copy(
                categoryId = categoryId,
                categoryTouched = true,
                suggestedCategory = null,
                updatedAt = System.currentTimeMillis(),
            ),
        )
    }

    suspend fun setStatus(id: String, status: IdeaStatus): IdeaEntity? = gate.withLock {
        val idea = dao.idea(id) ?: return@withLock null
        if (status == IdeaStatus.DONE) dao.deleteRemindersFor(id)
        val updated = idea.copy(
            status = status.name,
            reminderAt = if (status == IdeaStatus.DONE) null else idea.reminderAt,
            updatedAt = System.currentTimeMillis(),
        )
        dao.upsertIdea(updated)
        updated
    }

    suspend fun setReminder(id: String, at: Long?): IdeaEntity? = gate.withLock {
        val idea = dao.idea(id) ?: return@withLock null
        if (at == null) {
            dao.deleteRemindersFor(id)
        } else {
            dao.upsertReminder(ReminderEntity(UUID.randomUUID().toString(), id, at, "notify", null))
        }
        val earliest = if (at == null) null else dao.remindersFor(id).minOfOrNull { it.fireAt }
        val updated = idea.copy(
            reminderAt = earliest,
            suggestedReminderAt = null,
            updatedAt = System.currentTimeMillis(),
        )
        dao.upsertIdea(updated)
        updated
    }

    suspend fun addReminder(ideaId: String, fireAt: Long, kind: String, recurrence: String?): ReminderEntity? = gate.withLock {
        val idea = dao.idea(ideaId) ?: return@withLock null
        val row = ReminderEntity(UUID.randomUUID().toString(), ideaId, fireAt, kind, recurrence)
        dao.upsertReminder(row)
        val earliest = dao.remindersFor(ideaId).minOfOrNull { it.fireAt }
        dao.upsertIdea(idea.copy(reminderAt = earliest, suggestedReminderAt = null, updatedAt = System.currentTimeMillis()))
        row
    }

    suspend fun remindersFor(ideaId: String): List<ReminderEntity> = dao.remindersFor(ideaId)

    suspend fun activeReminders(): List<ReminderEntity> {
        val done = dao.ideas().filter { it.status == IdeaStatus.DONE.name }.map { it.id }.toSet()
        return dao.reminders().filter { it.ideaId !in done }
    }

    suspend fun reminder(id: String): ReminderEntity? = dao.reminder(id)

    suspend fun cancelReminder(id: String, series: Boolean): ReminderEntity? = gate.withLock {
        val row = dao.reminder(id) ?: return@withLock null
        val recurrence = ReminderParsing.decode(row.recurrence)
        val kept = if (!series && recurrence != null) {
            val basis = Instant.ofEpochMilli(maxOf(row.fireAt, System.currentTimeMillis()))
            val next = ReminderParsing.nextAfter(basis, recurrence)
            val updated = row.copy(fireAt = next.toEpochMilli())
            dao.upsertReminder(updated)
            updated
        } else {
            dao.deleteReminder(id)
            null
        }
        val idea = dao.idea(row.ideaId)
        if (idea != null) {
            val earliest = dao.remindersFor(row.ideaId).minOfOrNull { it.fireAt }
            dao.upsertIdea(idea.copy(reminderAt = earliest, updatedAt = System.currentTimeMillis()))
        }
        kept
    }

    suspend fun confirmSuggestion(id: String): IdeaEntity? = gate.withLock {
        val idea = dao.idea(id) ?: return@withLock null
        val whenAt = idea.suggestedReminderAt ?: return@withLock idea
        dao.upsertReminder(ReminderEntity(UUID.randomUUID().toString(), id, whenAt, "notify", null))
        val earliest = dao.remindersFor(id).minOfOrNull { it.fireAt }
        val updated = idea.copy(
            reminderAt = earliest,
            suggestedReminderAt = null,
            updatedAt = System.currentTimeMillis(),
        )
        dao.upsertIdea(updated)
        updated
    }

    suspend fun dismissSuggestion(id: String) = gate.withLock {
        val idea = dao.idea(id) ?: return@withLock
        dao.upsertIdea(idea.copy(suggestedReminderAt = null))
    }

    suspend fun addCategory(name: String): Boolean = createCategory(name) != null

    suspend fun createCategory(name: String): String? = gate.withLock {
        val clean = name.trim()
        if (clean.isEmpty() || clean == CategoryInbox.NAME) return@withLock null
        val categories = dao.categories()
        if (categories.any { it.name == clean }) return@withLock null
        val order = (categories.maxOfOrNull { it.sortOrder } ?: -1) + 1
        val id = UUID.randomUUID().toString()
        dao.upsertCategory(CategoryEntity(id, clean, order))
        id
    }

    suspend fun renameCategory(id: String, name: String): Boolean = gate.withLock {
        val clean = name.trim()
        if (clean.isEmpty() || clean == CategoryInbox.NAME) return@withLock false
        val categories = dao.categories()
        if (categories.any { it.id != id && it.name == clean }) return@withLock false
        val current = categories.firstOrNull { it.id == id } ?: return@withLock false
        if (current.name == CategoryInbox.NAME) return@withLock false
        dao.upsertCategory(current.copy(name = clean))
        true
    }

    suspend fun deleteCategory(id: String): Boolean = gate.withLock {
        val categories = dao.categories()
        val inbox = categories.firstOrNull { it.name == CategoryInbox.NAME } ?: return@withLock false
        val victim = categories.firstOrNull { it.id == id } ?: return@withLock false
        if (victim.id == inbox.id) return@withLock false
        val now = System.currentTimeMillis()
        val placements = dao.ideas().map { CategoryInbox.Placement(it.id, it.categoryId) }
        val moved = CategoryInbox.afterDelete(placements, deletedCategoryId = id, inboxId = inbox.id)
        for (placement in moved) {
            if (placement.categoryId != inbox.id) continue
            val idea = dao.idea(placement.id) ?: continue
            if (idea.categoryId == inbox.id) continue
            dao.upsertIdea(idea.copy(categoryId = inbox.id, updatedAt = now))
        }
        dao.deleteCategory(id)
        true
    }

    suspend fun deleteIdea(id: String) = gate.withLock {
        dao.clipsFor(id).forEach { clip -> AudioFiles.file(context, clip.fileName).delete() }
        dao.deleteIdea(id)
    }

    suspend fun setClipDriveId(clipId: String, driveFileId: String) = gate.withLock {
        val clip = dao.clip(clipId) ?: return@withLock
        dao.upsertClip(clip.copy(driveFileId = driveFileId))
    }

    suspend fun exportDocument(): BackupDocument {
        val categories = dao.categories()
        val byId = categories.associateBy { it.id }
        val clipsByIdea = dao.clips().groupBy { it.ideaId }
        return BackupDocument(
            categories = categories.map { BackupCategory(it.id, it.name, it.sortOrder) },
            ideas = dao.ideas().map { idea ->
                BackupIdea(
                    id = idea.id,
                    title = idea.title,
                    transcript = idea.transcript,
                    categoryId = idea.categoryId,
                    categoryName = byId[idea.categoryId]?.name ?: CategoryParsing.FALLBACK,
                    status = idea.status,
                    createdAt = idea.createdAt,
                    updatedAt = idea.updatedAt,
                    reminderAt = idea.reminderAt,
                    suggestedReminderAt = idea.suggestedReminderAt,
                    summary = idea.summary,
                    suggestedCategory = idea.suggestedCategory,
                    clips = clipsByIdea[idea.id].orEmpty().map { clip ->
                        BackupClip(
                            id = clip.id,
                            fileName = clip.fileName,
                            createdAt = clip.createdAt,
                            contentHash = clip.contentHash,
                            driveFileId = clip.driveFileId,
                        )
                    },
                )
            },
        )
    }

    suspend fun mergeBackup(document: BackupDocument) = gate.withLock {
        if (dao.categories().isEmpty()) {
            CategoryParsing.defaults.forEachIndexed { index, name ->
                dao.upsertCategory(CategoryEntity(UUID.randomUUID().toString(), name, index))
            }
        }
        val localCategories = dao.categories().toMutableList()
        val byName = localCategories.associateBy { it.name }.toMutableMap()
        val idMap = mutableMapOf<String, String>()
        for (remote in document.categories.sortedBy { it.sortOrder }) {
            val local = byName[remote.name]
            if (local != null) {
                idMap[remote.id] = local.id
            } else {
                val id = remote.id.takeIf { candidate -> localCategories.none { it.id == candidate } }
                    ?: UUID.randomUUID().toString()
                val entity = CategoryEntity(id, remote.name, remote.sortOrder)
                dao.upsertCategory(entity)
                localCategories += entity
                byName[remote.name] = entity
                idMap[remote.id] = id
            }
        }
        val fallbackId = localCategories.first().id
        for (remote in document.ideas) {
            val categoryId = idMap[remote.categoryId]
                ?: byName[remote.categoryName]?.id
                ?: fallbackId
            val local = dao.idea(remote.id)
            if (local == null || remote.updatedAt >= local.updatedAt) {
                dao.upsertIdea(
                    IdeaEntity(
                        id = remote.id,
                        title = remote.title,
                        transcript = remote.transcript,
                        categoryId = categoryId,
                        status = remote.status,
                        createdAt = remote.createdAt,
                        updatedAt = remote.updatedAt,
                        reminderAt = remote.reminderAt,
                        suggestedReminderAt = remote.suggestedReminderAt,
                        summary = remote.summary,
                        suggestedCategory = remote.suggestedCategory,
                        pendingTranscription = false,
                        transcriptionError = null,
                        categoryTouched = true,
                    ),
                )
            }
            for (clip in remote.clips) {
                val existing = dao.clip(clip.id)
                if (existing == null) {
                    dao.upsertClip(
                        ClipEntity(
                            id = clip.id,
                            ideaId = remote.id,
                            fileName = clip.fileName,
                            createdAt = clip.createdAt,
                            contentHash = clip.contentHash,
                            driveFileId = clip.driveFileId,
                            transcribed = true,
                        ),
                    )
                } else if (existing.driveFileId.isNullOrBlank() && !clip.driveFileId.isNullOrBlank()) {
                    dao.upsertClip(existing.copy(driveFileId = clip.driveFileId, contentHash = clip.contentHash.ifBlank { existing.contentHash }))
                }
            }
        }
    }
}
