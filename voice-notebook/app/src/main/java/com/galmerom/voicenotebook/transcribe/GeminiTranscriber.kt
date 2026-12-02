package com.galmerom.voicenotebook.transcribe

import android.content.Context
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.GenerativeBackend
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import java.io.File
import java.time.ZoneId
import java.time.ZonedDateTime

object GeminiModels {
    /**
     * Newest general Flash that accepts audio and structured JSON.
     * As of 1 December 2026, gemini-2.5-flash is routed to gemini-3.5-flash-lite.
     */
    const val FLASH = "gemini-3.8-flash"
}

class GeminiTranscriber(private val context: Context) {
    suspend fun transcribe(file: File, categories: List<String>, append: Boolean): String {
        if (FirebaseApp.getApps(context).isEmpty()) {
            error("Firebase לא מוגדר. חסר google-services.json וצריך להפעיל את Gemini Developer API.")
        }
        val model = Firebase.ai(backend = GenerativeBackend.googleAI()).generativeModel(
            modelName = GeminiModels.FLASH,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = schema(categories)
                maxOutputTokens = 8192
                temperature = 0.2f
            },
        )
        val zone = ZoneId.systemDefault()
        val response = model.generateContent(
            content {
                inlineData(file.readBytes(), "audio/mp4")
                text(prompt(categories, ZonedDateTime.now(zone), append))
            },
        )
        return response.text?.takeIf { it.isNotBlank() }
            ?: error("המודל לא החזיר טקסט")
    }

    private fun schema(categories: List<String>): Schema {
        val names = categories.distinct().filter { it.isNotBlank() }
        val categorySchema = if (names.isEmpty()) {
            Schema.string(description = "category name")
        } else {
            Schema.enumeration(names, description = "exactly one category from the user list")
        }
        return Schema.obj(
            mapOf(
                "title" to Schema.string(description = "short title, usually Hebrew"),
                "text" to Schema.string(
                    description = "transcript; keep English words in Latin letters",
                ),
                "category" to categorySchema,
                "reminder_iso_or_null" to Schema.string(
                    description = "ISO-8601 date-time with a numeric offset, or null",
                    nullable = true,
                ),
            ),
            optionalProperties = listOf("reminder_iso_or_null"),
        )
    }

    private fun prompt(categories: List<String>, now: ZonedDateTime, append: Boolean): String {
        val list = categories.joinToString("\n") { "- $it" }
        val task = if (append) {
            "This clip is an addition to an existing note. Transcribe only this clip."
        } else {
            "This is a new voice note. Write a short title and the full transcript."
        }
        return """
            You transcribe a personal voice note.
            Speech mixes Hebrew and English. Write Hebrew in Hebrew letters and keep every English word in Latin letters. Do not translate English into Hebrew.
            $task
            category must be exactly one of:
            $list
            If the speaker asks to be reminded, set reminder_iso_or_null to an ISO-8601 date-time with a numeric offset. Otherwise set it to null.
            Current local time is $now (zone ${now.zone.id}).
            title is short. text is the transcript with light punctuation and no added facts.
        """.trimIndent()
    }
}
