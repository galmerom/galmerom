package com.galmerom.voicenotebook.data

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.util.Log
import com.galmerom.voicenotebook.VoiceNotebookApp
import com.galmerom.voicenotebook.domain.CategoryParsing
import com.galmerom.voicenotebook.domain.EmptyRecording
import com.galmerom.voicenotebook.domain.RecordingFile
import com.galmerom.voicenotebook.domain.SilenceWatch
import com.galmerom.voicenotebook.domain.SpeechLevel
import com.galmerom.voicenotebook.domain.TranscriptionFailure
import com.galmerom.voicenotebook.domain.TranscriptionRun
import com.galmerom.voicenotebook.domain.classifyTranscriptionError
import com.galmerom.voicenotebook.domain.transcriptionRetries
import com.galmerom.voicenotebook.domain.transcriptionScreenText
import com.galmerom.voicenotebook.record.AppNotifications
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.GenerativeBackend
import com.google.firebase.ai.type.RequestOptions
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import android.app.NotificationManager
import java.io.File
import java.time.Instant
import java.util.concurrent.TimeoutException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeout

enum class TranscribeOutcome {
    Done,
    Retry,
    Permanent,
}

class GeminiTranscriber(
    private val context: Context,
    private val repository: NotebookRepository,
) {
    private val gate = Mutex()

    suspend fun transcribeClip(ideaId: String, clipId: String): TranscribeOutcome = try {
        gate.withLock { transcribeLocked(ideaId, clipId) }
    } catch (error: TimeoutCancellationException) {
        giveUp(ideaId, TranscriptionRun.TIMED_OUT, error, 0L, 0L)
        TranscribeOutcome.Permanent
    } catch (error: Throwable) {
        logChain(error)
        fail(ideaId, classifyTranscriptionError(error), error, 0L, 0L)
        TranscribeOutcome.Permanent
    }

    private suspend fun transcribeLocked(ideaId: String, clipId: String): TranscribeOutcome {
        val clip = repository.clip(clipId) ?: return TranscribeOutcome.Permanent
        if (clip.transcribed) return TranscribeOutcome.Done
        val file = AudioFiles.file(context, clip.fileName)
        if (!file.isFile) {
            fail(ideaId, TranscriptionFailure.MISSING_FILE, null, 0L, 0L)
            return TranscribeOutcome.Permanent
        }
        val audioBytes = file.length()
        val audioMs = audioDurationMs(file)
        if (RecordingFile.isEmpty(audioBytes, audioMs)) {
            repository.markTranscriptionProblem(ideaId, RecordingFile.EMPTY_MESSAGE, pending = false)
            ErrorReporter(context).report(
                failure = TranscriptionFailure.OTHER,
                error = EmptyRecording(),
                audioBytes = audioBytes,
                audioMs = audioMs,
                hebrewReason = RecordingFile.EMPTY_MESSAGE,
            )
            notifyOutcome(ideaId, RecordingFile.EMPTY_MESSAGE)
            return TranscribeOutcome.Permanent
        }
        if (audioBytes > MAX_INLINE_BYTES) {
            fail(ideaId, TranscriptionFailure.TOO_LARGE, null, audioBytes, audioMs)
            return TranscribeOutcome.Permanent
        }
        if (!online()) {
            fail(ideaId, TranscriptionFailure.OFFLINE, null, audioBytes, audioMs)
            return TranscribeOutcome.Permanent
        }
        if (!SilenceWatch.heardSpeech(SpeechLevel.peak(clip.fileName))) {
            noSpeech(ideaId, audioBytes, audioMs)
            return TranscribeOutcome.Permanent
        }
        val categories = repository.categoryNames().ifEmpty { CategoryParsing.defaults }
        val watch = (context.applicationContext as? VoiceNotebookApp)?.scope?.launch {
            delay(TranscriptionRun.TIMEOUT_MS)
            val idea = repository.idea(ideaId) ?: return@launch
            if (TranscriptionRun.isTranscribing(idea.pendingTranscription, idea.transcriptionError)) {
                giveUp(
                    ideaId,
                    TranscriptionRun.TIMED_OUT,
                    TimeoutException("transcription timed out"),
                    audioBytes,
                    audioMs,
                )
            }
        }
        return try {
            val text = withTimeout(TranscriptionRun.TIMEOUT_MS) { request(file.readBytes(), categories) }
            if (text.isBlank() || CategoryParsing.lacksSpeech(text)) {
                noSpeech(ideaId, audioBytes, audioMs)
                return TranscribeOutcome.Permanent
            }
            val parsed = CategoryParsing.parse(text, categories)
            if (parsed != null && CategoryParsing.lacksSpeech(parsed.transcript)) {
                noSpeech(ideaId, audioBytes, audioMs)
                return TranscribeOutcome.Permanent
            }
            if (parsed == null) {
                fail(ideaId, TranscriptionFailure.UNPARSABLE, null, audioBytes, audioMs)
                TranscribeOutcome.Permanent
            } else {
                val applied = repository.applyTranscription(ideaId, clipId, parsed)
                announceReminders(ideaId, applied)
                val stillPending = repository.idea(ideaId)?.pendingTranscription == true
                if (!stillPending) notifyOutcome(ideaId, "התמלול מוכן")
                TranscribeOutcome.Done
            }
        } catch (error: TimeoutCancellationException) {
            giveUp(ideaId, TranscriptionRun.TIMED_OUT, error, audioBytes, audioMs)
            TranscribeOutcome.Permanent
        } catch (error: Throwable) {
            logChain(error)
            val failure = classifyTranscriptionError(error)
            fail(ideaId, failure, error, audioBytes, audioMs)
            TranscribeOutcome.Permanent
        } finally {
            watch?.cancel()
        }
    }

    private suspend fun noSpeech(ideaId: String, audioBytes: Long, audioMs: Long) {
        repository.markTranscriptionProblem(ideaId, CategoryParsing.NO_SPEECH_MESSAGE, pending = false)
        ErrorReporter(context).report(
            failure = TranscriptionFailure.EMPTY,
            error = EmptyRecording(),
            audioBytes = audioBytes,
            audioMs = audioMs,
            hebrewReason = CategoryParsing.NO_SPEECH_MESSAGE,
        )
        notifyOutcome(ideaId, CategoryParsing.NO_SPEECH_MESSAGE)
    }

    private suspend fun giveUp(ideaId: String, message: String, error: Throwable, audioBytes: Long, audioMs: Long) {
        repository.markTranscriptionProblem(ideaId, message, pending = false)
        ErrorReporter(context).report(
            failure = TranscriptionFailure.OTHER,
            error = error,
            audioBytes = audioBytes,
            audioMs = audioMs,
            hebrewReason = message,
        )
        notifyOutcome(ideaId, message)
    }

    private suspend fun fail(
        ideaId: String,
        failure: TranscriptionFailure,
        error: Throwable?,
        audioBytes: Long,
        audioMs: Long,
    ) {
        val screen = transcriptionScreenText(failure, error?.javaClass?.simpleName)
        repository.markTranscriptionProblem(ideaId, screen, pending = false)
        ErrorReporter(context).report(
            failure = failure,
            error = error,
            audioBytes = audioBytes,
            audioMs = audioMs,
            hebrewReason = screen,
        )
        if (!transcriptionRetries(failure)) notifyOutcome(ideaId, screen)
    }

    private fun logChain(error: Throwable) {
        val chain = generateSequence(error) { it.cause }.take(6).joinToString(" <- ") {
            "${it.javaClass.simpleName}: ${it.message.orEmpty()}"
        }
        Log.w(TAG, chain)
    }

    private suspend fun announceReminders(ideaId: String, applied: AppliedReminders) {
        if (applied.created.isEmpty() && applied.failedCount == 0) return
        val app = context.applicationContext as? VoiceNotebookApp ?: return
        val idea = repository.idea(ideaId) ?: return
        AppNotifications.ensure(context)
        if (applied.failedCount > 0) {
            // Requested but undeterminable: nothing was stored or fired.
            app.reminders.notifyReminderFailed(idea, applied.failedCount)
        }
        for (row in applied.created) {
            if (row.fireAt <= System.currentTimeMillis()) {
                // Only legitimate immediate cases reach a stored row this way:
                // an explicit "now", or a time said for today that has passed.
                app.reminders.deliverNow(row, idea)
            } else {
                val outcome = app.reminders.schedule(row, idea)
                app.reminders.notifyReminderSet(row, idea, outcome)
            }
        }
    }

    private suspend fun notifyOutcome(ideaId: String, body: String) {
        val app = context.applicationContext as? VoiceNotebookApp ?: return
        if (!app.settings.current().notifyAfterTranscription) return
        val title = repository.idea(ideaId)?.title?.ifBlank { null } ?: "תמלול"
        AppNotifications.ensure(context)
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.notify(
            ideaId.hashCode() xor 0x7100,
            AppNotifications.transcription(context, ideaId, title, body),
        )
    }

    private suspend fun request(audio: ByteArray, categories: List<String>): String {
        val categorySchema = if (categories.isEmpty()) {
            Schema.string(description = "category name")
        } else {
            Schema.enumeration(categories, description = "one of the user's categories, copied exactly")
        }
        val schema = Schema.obj(
            mapOf(
                "transcript" to Schema.string(description = "verbatim transcript, Hebrew and English as spoken"),
                "title" to Schema.string(description = "short Hebrew title"),
                "category" to categorySchema,
                "summary" to Schema.string(description = "short Hebrew summary"),
                "reminders" to Schema.array(
                    Schema.obj(
                        mapOf(
                            "date" to Schema.string(description = "YYYY-MM-DD or empty"),
                            "time" to Schema.string(description = "H:mm or HH:mm (for example 4:00, 9:30 or 16:00), or empty"),
                            "at_iso_local" to Schema.string(description = "empty unless a full local datetime was spoken"),
                            "ambiguous_hour" to Schema.integer(description = "1-12 when the hour has no am/pm, else 0"),
                            "day_part" to Schema.enumeration(listOf("morning", "noon", "evening", "none")),
                            "relative_amount" to Schema.integer(description = "0 when not relative"),
                            "relative_unit" to Schema.enumeration(listOf("minutes", "hours", "none")),
                            "said_today" to Schema.enumeration(listOf("yes", "no")),
                            "kind" to Schema.enumeration(listOf("notify", "ring")),
                            "recurrence_type" to Schema.enumeration(listOf("none", "daily", "weekly", "monthly", "yearly")),
                            "weekdays" to Schema.string(description = "comma separated 1-7 or empty"),
                            "month_day" to Schema.integer(description = "0 when unused"),
                            "month" to Schema.integer(description = "0 when unused"),
                        ),
                    ),
                    description = "every reminder spoken in this recording",
                ),
            ),
            optionalProperties = listOf("summary", "reminders"),
        )
        val thinking = thinkingConfig {
            thinkingLevel = ThinkingLevel.LOW
            includeThoughts = false
        }
        val model = Firebase.ai(backend = GenerativeBackend.googleAI()).generativeModel(
            modelName = MODEL,
            generationConfig = generationConfig {
                temperature = 0.2f
                maxOutputTokens = 8192
                responseMimeType = "application/json"
                responseSchema = schema
                thinkingConfig = thinking
            },
            requestOptions = RequestOptions(timeoutInMillis = 240_000),
        )
        val response = model.generateContent(
            content {
                inlineData(audio, "audio/mp4")
                text(CategoryParsing.buildPrompt(categories, Instant.now()))
            },
        )
        return response.text.orEmpty()
    }

    private fun audioDurationMs(file: File): Long {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(file.absolutePath)
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
        } catch (_: Throwable) {
            0L
        } finally {
            runCatching { retriever.release() }
        }
    }

    private fun online(): Boolean {
        val manager = context.getSystemService(ConnectivityManager::class.java) ?: return false
        val network = manager.activeNetwork ?: return false
        val capabilities = manager.getNetworkCapabilities(network) ?: return false
        return capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    private companion object {
        const val TAG = "VoiceNotebook"
        const val MODEL = "gemini-3.8-flash"
        const val MAX_INLINE_BYTES = 14_000_000
    }
}
