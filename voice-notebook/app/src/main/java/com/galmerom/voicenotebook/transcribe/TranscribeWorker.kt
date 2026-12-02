package com.galmerom.voicenotebook.transcribe

import android.content.Context
import com.galmerom.voicenotebook.VoiceNotebookApp
import com.galmerom.voicenotebook.backup.DriveBackupWorker
import com.galmerom.voicenotebook.logic.GeminiJsonParser
import com.galmerom.voicenotebook.logic.ReminderTimes
import com.galmerom.voicenotebook.reminder.ReminderScheduler
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import java.util.concurrent.TimeUnit

class TranscribeWorker(
    context: Context,
    params: WorkerParameters,
) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val ideaId = inputData.getLong(KEY_IDEA, -1L)
        val clipId = inputData.getLong(KEY_CLIP, -1L)
        if (ideaId < 0 || clipId < 0) return Result.failure()
        val graph = (applicationContext as VoiceNotebookApp).graph
        val repository = graph.repository
        val idea = repository.getIdea(ideaId) ?: return Result.failure()
        val clip = repository.clipsFor(ideaId).firstOrNull { it.id == clipId } ?: return Result.failure()
        val file = repository.audioFile(clip.fileName)
        if (!file.isFile) {
            repository.markTranscriptionFailed(ideaId, clipId, "קובץ ההקלטה לא נמצא")
            return Result.failure()
        }
        if (file.length() > MAX_INLINE_BYTES) {
            repository.markTranscriptionFailed(
                ideaId,
                clipId,
                "ההקלטה ארוכה מדי לתמלול ישיר. הקובץ נשמר בטלפון.",
            )
            return Result.failure()
        }
        return try {
            val categories = repository.categoryNames()
            val first = idea.text.isBlank()
            val raw = graph.transcriber.transcribe(file, categories, append = !first)
            val parsed = GeminiJsonParser.parse(raw, categories)
                ?: return retryOrFail(ideaId, clipId, "לא הצלחתי לקרוא את התמלול")
            repository.applyTranscript(
                ideaId = ideaId,
                clipId = clipId,
                title = parsed.title,
                text = parsed.text,
                categoryName = parsed.category,
                reminderAt = ReminderTimes.parseIso(parsed.reminderIso, java.time.ZoneId.systemDefault())
                    ?.toEpochMilli(),
                firstTranscript = first,
            )
            val updated = repository.getIdea(ideaId)
            val reminder = updated?.reminderAt
            if (reminder != null) {
                ReminderScheduler.schedule(
                    applicationContext,
                    ideaId,
                    reminder,
                    updated.title.ifBlank { "רעיון" },
                )
            }
            DriveBackupWorker.enqueue(applicationContext, immediate = false)
            Result.success()
        } catch (error: Exception) {
            if (error is kotlinx.coroutines.CancellationException) throw error
            retryOrFail(ideaId, clipId, error.message ?: "התמלול נכשל")
        }
    }

    private suspend fun retryOrFail(ideaId: Long, clipId: Long, message: String): Result {
        if (runAttemptCount >= 4) {
            (applicationContext as VoiceNotebookApp).graph.repository
                .markTranscriptionFailed(ideaId, clipId, message)
            return Result.failure()
        }
        return Result.retry()
    }

    companion object {
        private const val KEY_IDEA = "idea_id"
        private const val KEY_CLIP = "clip_id"
        private const val MAX_INLINE_BYTES = 14L * 1024L * 1024L

        fun enqueue(context: Context, ideaId: Long, clipId: Long) {
            val request = OneTimeWorkRequestBuilder<TranscribeWorker>()
                .setInputData(workDataOf(KEY_IDEA to ideaId, KEY_CLIP to clipId))
                .setConstraints(
                    Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build(),
                )
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(
                "transcribe-$ideaId-$clipId",
                ExistingWorkPolicy.KEEP,
                request,
            )
        }
    }
}
