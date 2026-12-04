package com.galmerom.voicenotebook.work

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.galmerom.voicenotebook.VoiceNotebookApp
import com.galmerom.voicenotebook.data.BackupOutcome
import com.galmerom.voicenotebook.data.TranscribeOutcome
import com.galmerom.voicenotebook.domain.TranscriptionRun
import java.util.concurrent.TimeUnit

private fun connected() = Constraints.Builder()
    .setRequiredNetworkType(NetworkType.CONNECTED)
    .build()

object TranscribeScheduler {
    fun enqueue(context: Context, ideaId: String, clipId: String, replace: Boolean = false) {
        val request = OneTimeWorkRequestBuilder<TranscribeWorker>()
            .setInputData(workDataOf(TranscribeWorker.KEY_IDEA to ideaId, TranscribeWorker.KEY_CLIP to clipId))
            .setConstraints(connected())
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(
            "transcribe-$clipId",
            if (replace) ExistingWorkPolicy.REPLACE else ExistingWorkPolicy.KEEP,
            request,
        )
    }

    fun cancel(context: Context, clipId: String) {
        WorkManager.getInstance(context).cancelUniqueWork("transcribe-$clipId")
    }
}

object BackupScheduler {
    fun ensurePeriodic(context: Context) {
        val request = PeriodicWorkRequestBuilder<BackupWorker>(6, TimeUnit.HOURS)
            .setConstraints(connected())
            .build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            "voice-notebook-backup",
            ExistingPeriodicWorkPolicy.KEEP,
            request,
        )
    }

    fun enqueueSoon(context: Context) {
        val request = OneTimeWorkRequestBuilder<BackupWorker>()
            .setConstraints(connected())
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(
            "voice-notebook-backup-soon",
            ExistingWorkPolicy.REPLACE,
            request,
        )
    }
}

class TranscribeWorker(
    context: Context,
    params: WorkerParameters,
) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val ideaId = inputData.getString(KEY_IDEA) ?: return Result.failure()
        val clipId = inputData.getString(KEY_CLIP) ?: return Result.failure()
        val app = applicationContext as VoiceNotebookApp
        val outcome = app.transcriber.transcribeClip(ideaId, clipId)
        if (outcome == TranscribeOutcome.Done) {
            BackupScheduler.enqueueSoon(app)
            return Result.success()
        }
        // Result.retry() used to re-send the same clip on a 30s backoff with no tap.
        return if (TranscriptionRun.reschedules) Result.retry() else Result.failure()
    }

    companion object {
        const val KEY_IDEA = "ideaId"
        const val KEY_CLIP = "clipId"
    }
}

class BackupWorker(
    context: Context,
    params: WorkerParameters,
) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val app = applicationContext as VoiceNotebookApp
        return when (app.drive.backup()) {
            BackupOutcome.Success, BackupOutcome.Skipped -> Result.success()
            BackupOutcome.NeedsUser -> Result.failure()
            BackupOutcome.Retry -> Result.retry()
        }
    }
}
