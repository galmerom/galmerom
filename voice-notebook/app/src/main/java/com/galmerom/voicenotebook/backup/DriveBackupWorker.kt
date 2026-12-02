package com.galmerom.voicenotebook.backup

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.galmerom.voicenotebook.AppGraph
import com.galmerom.voicenotebook.VoiceNotebookApp
import com.galmerom.voicenotebook.data.IdeaEntity
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.io.IOException
import java.util.concurrent.TimeUnit

class DriveBackupWorker(
    context: Context,
    params: WorkerParameters,
) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val graph = (applicationContext as VoiceNotebookApp).graph
        val settings = graph.settings.current()
        if (!settings.driveConsented) {
            graph.settings.setBackupMessage("לא מחובר ל-Google Drive")
            return Result.success()
        }
        val auth = DriveAuth(applicationContext).authorize()
        val token = when (auth) {
            is DriveAuthOutcome.Ready -> auth.accessToken
            is DriveAuthOutcome.NeedsConsent -> {
                graph.settings.setDriveConsented(false)
                graph.settings.setBackupMessage("נדרשת התחברות מחדש ל-Google Drive")
                return Result.success()
            }
            is DriveAuthOutcome.Failed -> {
                if (runAttemptCount >= 4) {
                    graph.settings.setBackupMessage(auth.message)
                    return Result.failure()
                }
                return Result.retry()
            }
        }
        return try {
            uploadAll(token, graph)
            Result.success()
        } catch (error: DriveException) {
            if (error.code == 401 || error.code == 429 || error.code >= 500) {
                if (runAttemptCount >= 4) {
                    graph.settings.setBackupMessage(error.message)
                    return Result.failure()
                }
                return Result.retry()
            }
            graph.settings.setBackupMessage(error.message)
            Result.failure()
        } catch (error: kotlinx.coroutines.CancellationException) {
            throw error
        } catch (_: IOException) {
            if (runAttemptCount >= 4) {
                graph.settings.setBackupMessage("אין רשת לגיבוי")
                Result.failure()
            } else {
                Result.retry()
            }
        }
    }

    private suspend fun uploadAll(token: String, graph: AppGraph) {
        val client = DriveClient()
        val settingsStore = graph.settings
        val repository = graph.repository
        val cached = settingsStore.current().driveFolderId
        val folderId = client.ensureFolder(token, cached)
        settingsStore.setDriveFolderId(folderId)
        val ideas = repository.ideasNeedingBackup()
        for (idea in ideas) {
            val uploadedAt = idea.updatedAt
            val clips = repository.clipsFor(idea.id)
            val payload = ideaPayload(idea, repository.categoryName(idea.categoryId), clips.map { it.fileName })
            val fileId = try {
                client.upload(
                    token = token,
                    existingId = idea.driveFileId,
                    name = "idea-${idea.id}.json",
                    mimeType = "application/json",
                    parentId = folderId,
                    bytes = payload.toByteArray(Charsets.UTF_8),
                )
            } catch (error: DriveException) {
                if (error.code == 404) {
                    repository.clearIdeaDriveId(idea.id)
                }
                throw error
            }
            repository.markIdeaBackedUp(idea.id, fileId, uploadedAt)
            for (clip in clips) {
                if (clip.driveFileId != null) continue
                val audio = repository.audioFile(clip.fileName)
                if (!audio.isFile) continue
                val audioId = client.upload(
                    token = token,
                    existingId = null,
                    name = "idea-${idea.id}-${clip.fileName}",
                    mimeType = "audio/mp4",
                    parentId = folderId,
                    bytes = audio.readBytes(),
                )
                repository.markClipBackedUp(clip.id, audioId)
            }
        }
        settingsStore.setLastBackup(System.currentTimeMillis())
    }

    private fun ideaPayload(idea: IdeaEntity, category: String, clipNames: List<String>): String =
        buildJsonObject {
            put("id", idea.id)
            put("title", idea.title)
            put("text", idea.text)
            put("category", category)
            put("status", idea.status)
            put("createdAt", idea.createdAt)
            put("updatedAt", idea.updatedAt)
            if (idea.reminderAt != null) put("reminderAt", idea.reminderAt) else put("reminderAt", kotlinx.serialization.json.JsonNull)
            put("clips", kotlinx.serialization.json.buildJsonArray {
                clipNames.forEach { add(kotlinx.serialization.json.JsonPrimitive(it)) }
            })
        }.toString()

    companion object {
        private const val ONE_TIME = "drive-backup"
        private const val PERIODIC = "drive-backup-periodic"

        fun enqueue(context: Context, immediate: Boolean) {
            val request = OneTimeWorkRequestBuilder<DriveBackupWorker>()
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .setInitialDelay(if (immediate) 0 else 20, TimeUnit.SECONDS)
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(
                ONE_TIME,
                ExistingWorkPolicy.REPLACE,
                request,
            )
        }

        fun ensurePeriodic(context: Context) {
            val request = PeriodicWorkRequestBuilder<DriveBackupWorker>(12, TimeUnit.HOURS)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                PERIODIC,
                ExistingPeriodicWorkPolicy.KEEP,
                request,
            )
        }
    }
}
