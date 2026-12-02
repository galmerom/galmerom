package com.galmerom.voicenotebook.data

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.util.Log
import com.galmerom.voicenotebook.domain.CategoryParsing
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.GenerativeBackend
import com.google.firebase.ai.type.RequestOptions
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import java.time.Instant
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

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

    suspend fun transcribeClip(ideaId: String, clipId: String): TranscribeOutcome = gate.withLock {
        val clip = repository.clip(clipId) ?: return@withLock TranscribeOutcome.Permanent
        if (clip.transcribed) return@withLock TranscribeOutcome.Done
        val file = AudioFiles.file(context, clip.fileName)
        if (!file.isFile) {
            repository.markTranscriptionProblem(ideaId, "קובץ ההקלטה לא נמצא", pending = false)
            return@withLock TranscribeOutcome.Permanent
        }
        if (file.length() > MAX_INLINE_BYTES) {
            repository.markTranscriptionProblem(
                ideaId,
                "ההקלטה נשמרה, אבל היא גדולה מדי לתמלול בקריאה אחת. אפשר לערוך את הטקסט ידנית.",
                pending = false,
            )
            return@withLock TranscribeOutcome.Permanent
        }
        if (!online()) {
            repository.markTranscriptionProblem(ideaId, "אין חיבור. התמלול ימשיך כשהרשת תחזור.", pending = true)
            return@withLock TranscribeOutcome.Retry
        }
        val categories = repository.categoryNames().ifEmpty { CategoryParsing.defaults }
        return@withLock try {
            val text = request(file.readBytes(), categories)
            val parsed = CategoryParsing.parse(text, categories)
            if (parsed == null) {
                repository.markTranscriptionProblem(ideaId, "התמלול לא הצליח. ננסה שוב.", pending = true)
                TranscribeOutcome.Retry
            } else {
                repository.applyTranscription(ideaId, clipId, parsed)
                TranscribeOutcome.Done
            }
        } catch (error: Exception) {
            Log.w(TAG, "transcription failed: ${error.javaClass.simpleName}")
            repository.markTranscriptionProblem(ideaId, "התמלול לא הצליח. ננסה שוב.", pending = true)
            TranscribeOutcome.Retry
        }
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
                "reminder" to Schema.string(description = "ISO-8601 date-time in Asia/Jerusalem, only if a time was spoken"),
            ),
            optionalProperties = listOf("reminder"),
        )
        val thinking = thinkingConfig {
            thinkingLevel = ThinkingLevel.MINIMAL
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
