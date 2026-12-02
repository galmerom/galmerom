package com.galmerom.voicenotebook.data

import android.content.Context
import androidx.room.withTransaction
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File

data class HomeSection(
    val category: CategoryEntity,
    val ideas: List<IdeaEntity>,
)

data class SavedClip(val ideaId: Long, val clipId: Long)

class IdeaRepository(
    private val context: Context,
    private val database: IdeaDatabase,
) {
    private val dao = database.ideaDao()
    private val seedMutex = Mutex()

    fun observeCategories(): Flow<List<CategoryEntity>> = dao.observeCategories()

    fun observeHome(): Flow<List<HomeSection>> =
        combine(dao.observeCategories(), dao.observeIdeas()) { categories, ideas ->
            categories.map { category ->
                HomeSection(
                    category = category,
                    ideas = ideas.filter { it.categoryId == category.id && it.status != IdeaStatus.DONE.name },
                )
            }
        }

    fun observeIdea(id: Long): Flow<IdeaEntity?> = dao.observeIdea(id)

    fun observeClips(ideaId: Long): Flow<List<ClipEntity>> = dao.observeClips(ideaId)

    fun search(query: String, includeArchive: Boolean): Flow<List<IdeaEntity>> =
        dao.search(escapeLike(query.trim()), if (includeArchive) 1 else 0)

    suspend fun ensureDefaultCategories() {
        seedMutex.withLock {
            if (dao.categoryCount() > 0) return
            Defaults.categories.forEachIndexed { index, name ->
                dao.insertCategory(CategoryEntity(name = name, sortOrder = index))
            }
        }
    }

    suspend fun addCategory(name: String): Boolean {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return false
        val existing = dao.categories()
        if (existing.any { it.name == trimmed }) return false
        val order = (existing.maxOfOrNull { it.sortOrder } ?: -1) + 1
        dao.insertCategory(CategoryEntity(name = trimmed, sortOrder = order))
        return true
    }

    suspend fun renameCategory(id: Long, name: String): Boolean {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return false
        val existing = dao.categories()
        if (existing.any { it.id != id && it.name == trimmed }) return false
        val current = existing.firstOrNull { it.id == id } ?: return false
        dao.updateCategory(current.copy(name = trimmed))
        return true
    }

    /** Moves ideas to another category, then deletes. The last category stays. */
    suspend fun deleteCategory(id: Long): Boolean {
        val existing = dao.categories()
        if (existing.size <= 1) return false
        val fallback = existing.firstOrNull { it.id != id } ?: return false
        database.withTransaction {
            dao.moveIdeas(id, fallback.id, System.currentTimeMillis())
            dao.deleteCategory(id)
        }
        return true
    }

    suspend fun createIdeaWithClip(fileName: String, durationMs: Long): SavedClip {
        ensureDefaultCategories()
        val now = System.currentTimeMillis()
        val categoryId = defaultCategoryId()
        return database.withTransaction {
            val ideaId = dao.insertIdea(
                IdeaEntity(
                    title = "",
                    text = "",
                    categoryId = categoryId,
                    status = IdeaStatus.NEW.name,
                    createdAt = now,
                    updatedAt = now,
                    pendingTranscription = true,
                ),
            )
            val clipId = dao.insertClip(
                ClipEntity(
                    ideaId = ideaId,
                    fileName = fileName,
                    createdAt = now,
                    durationMs = durationMs,
                ),
            )
            SavedClip(ideaId, clipId)
        }
    }

    suspend fun addClip(ideaId: Long, fileName: String, durationMs: Long): SavedClip? {
        val idea = dao.getIdea(ideaId) ?: return null
        val now = System.currentTimeMillis()
        val clipId = database.withTransaction {
            dao.updateIdea(
                idea.copy(
                    updatedAt = now,
                    pendingTranscription = true,
                    transcriptionError = null,
                    seen = false,
                ),
            )
            dao.insertClip(
                ClipEntity(
                    ideaId = ideaId,
                    fileName = fileName,
                    createdAt = now,
                    durationMs = durationMs,
                ),
            )
        }
        return SavedClip(ideaId, clipId)
    }

    suspend fun getIdea(id: Long): IdeaEntity? = dao.getIdea(id)

    suspend fun markSeen(id: Long) = dao.markSeen(id)

    suspend fun updateTitle(id: Long, title: String) {
        val idea = dao.getIdea(id) ?: return
        if (idea.title == title) return
        dao.updateIdea(idea.copy(title = title, updatedAt = System.currentTimeMillis()))
    }

    suspend fun updateText(id: Long, text: String) {
        val idea = dao.getIdea(id) ?: return
        if (idea.text == text) return
        dao.updateIdea(idea.copy(text = text, updatedAt = System.currentTimeMillis()))
    }

    suspend fun updateCategory(id: Long, categoryId: Long) {
        val idea = dao.getIdea(id) ?: return
        if (idea.categoryId == categoryId) return
        dao.updateIdea(idea.copy(categoryId = categoryId, updatedAt = System.currentTimeMillis()))
    }

    suspend fun updateStatus(id: Long, status: IdeaStatus) {
        val idea = dao.getIdea(id) ?: return
        if (idea.status == status.name) return
        dao.updateIdea(idea.copy(status = status.name, updatedAt = System.currentTimeMillis()))
    }

    suspend fun setReminder(id: Long, reminderAt: Long?) {
        val idea = dao.getIdea(id) ?: return
        if (idea.reminderAt == reminderAt) return
        dao.updateIdea(idea.copy(reminderAt = reminderAt, updatedAt = System.currentTimeMillis()))
    }

    suspend fun applyTranscript(
        ideaId: Long,
        clipId: Long,
        title: String,
        text: String,
        categoryName: String?,
        reminderAt: Long?,
        firstTranscript: Boolean,
    ) {
        val idea = dao.getIdea(ideaId) ?: return
        val now = System.currentTimeMillis()
        val categories = dao.categories()
        val matched = categories.firstOrNull { it.name == categoryName }
        val newText = if (idea.text.isBlank()) text else idea.text.trimEnd() + "\n" + text
        val newTitle = if (idea.title.isBlank() && title.isNotBlank()) title else idea.title
        val fallbackId = categories.firstOrNull { it.name == Defaults.FALLBACK_CATEGORY }?.id
        val userChoseCategory = fallbackId != null && idea.categoryId != fallbackId
        val newCategory = if (firstTranscript && !userChoseCategory && matched != null) {
            matched.id
        } else {
            idea.categoryId
        }
        val newReminder = idea.reminderAt ?: reminderAt
        database.withTransaction {
            dao.markClipTranscribed(clipId)
            val stillPending = dao.pendingCount(ideaId) > 0
            dao.updateIdea(
                idea.copy(
                    title = newTitle,
                    text = newText,
                    categoryId = newCategory,
                    reminderAt = newReminder,
                    updatedAt = now,
                    pendingTranscription = stillPending,
                    transcriptionError = null,
                ),
            )
        }
    }

    suspend fun markTranscriptionFailed(ideaId: Long, clipId: Long, message: String) {
        val idea = dao.getIdea(ideaId) ?: return
        database.withTransaction {
            dao.setClipFailed(clipId, true)
            val stillPending = dao.pendingCount(ideaId) > 0
            dao.updateIdea(
                idea.copy(
                    pendingTranscription = stillPending,
                    transcriptionError = message,
                    updatedAt = System.currentTimeMillis(),
                ),
            )
        }
    }

    suspend fun retryTranscription(ideaId: Long, clipId: Long) {
        val idea = dao.getIdea(ideaId) ?: return
        database.withTransaction {
            dao.setClipFailed(clipId, false)
            dao.updateIdea(
                idea.copy(
                    pendingTranscription = true,
                    transcriptionError = null,
                    updatedAt = System.currentTimeMillis(),
                ),
            )
        }
    }

    suspend fun ideasNeedingBackup(): List<IdeaEntity> = dao.ideasNeedingBackup()

    suspend fun clipsFor(ideaId: Long): List<ClipEntity> = dao.clipsFor(ideaId)

    suspend fun categoryNames(): List<String> = dao.categories().map { it.name }

    suspend fun categoryName(id: Long): String =
        dao.categories().firstOrNull { it.id == id }?.name.orEmpty()

    suspend fun markIdeaBackedUp(id: Long, driveFileId: String, backedUpAt: Long) {
        val idea = dao.getIdea(id) ?: return
        // Keep updatedAt so an edit during the upload is still picked up next time
        // when it is newer than backedUpAt. Stamp lastBackedUpAt with the updatedAt
        // we actually uploaded, passed in by the caller.
        dao.updateIdea(idea.copy(driveFileId = driveFileId, lastBackedUpAt = backedUpAt))
    }

    suspend fun clearIdeaDriveId(id: Long) {
        val idea = dao.getIdea(id) ?: return
        dao.updateIdea(idea.copy(driveFileId = null, lastBackedUpAt = null))
    }

    suspend fun markClipBackedUp(id: Long, driveFileId: String) = dao.markClipBackedUp(id, driveFileId)

    suspend fun ideasWithReminders(): List<IdeaEntity> = dao.ideasWithReminders()

    fun audioFile(fileName: String): File = File(audioDir(), fileName)

    fun newAudioFile(): File {
        val file = File(audioDir(), "clip-${System.currentTimeMillis()}-${System.nanoTime()}.m4a")
        file.parentFile?.mkdirs()
        return file
    }

    private fun audioDir(): File = File(context.filesDir, "audio").apply { mkdirs() }

    private suspend fun defaultCategoryId(): Long {
        val categories = dao.categories()
        return categories.firstOrNull { it.name == Defaults.FALLBACK_CATEGORY }?.id
            ?: categories.firstOrNull()?.id
            ?: error("Missing categories")
    }

    private fun escapeLike(raw: String): String =
        raw.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_")
}
