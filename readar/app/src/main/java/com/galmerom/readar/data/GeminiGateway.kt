package com.galmerom.readar.data

import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.GenerativeBackend
import com.google.firebase.ai.type.RequestOptions
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import java.io.File

class GeminiGateway {
    suspend fun transcribe(file: File): String {
        if (file.length() > MAX_BYTES) error("ההקלטה ארוכה מדי לתמלול ישיר")
        val model = Firebase.ai(backend = GenerativeBackend.googleAI()).generativeModel(
            modelName = MODEL,
            generationConfig = generationConfig {
                temperature = 0.2f
                maxOutputTokens = 2048
            },
            requestOptions = RequestOptions(timeoutInMillis = 90_000),
        )
        val response = model.generateContent(
            content {
                inlineData(file.readBytes(), "audio/mp4")
                text(
                    "תמלל את ההקלטה כלשונה, בעברית ובאנגלית כפי שנאמרו. " +
                        "החזר רק את התמלול, בלי הקדמה ובלי הסבר.",
                )
            },
        )
        return response.text.orEmpty().trim()
    }

    suspend fun identifyBooks(transcript: String): String {
        val schema = Schema.obj(
            mapOf(
                "books" to Schema.array(
                    Schema.obj(
                        mapOf(
                            "titles" to Schema.array(
                                Schema.string("a title as spoken, plus the other-language title when this is a known translation"),
                            ),
                            "authors" to Schema.array(Schema.string("author name, both languages when known")),
                            "genre" to Schema.string("genre in Hebrew"),
                            "bookIcons" to Schema.integer("1 to 5, default 3"),
                            "fromWhom" to Schema.string("who recommended it, or empty"),
                            "recipient" to Schema.string("who the recommendation is for, default איילת"),
                            "link" to Schema.string("url or empty"),
                            "confident" to Schema.boolean("false when the book itself is unclear"),
                        ),
                        optionalProperties = listOf("fromWhom", "link", "genre"),
                    ),
                    description = "one entry per book mentioned",
                ),
            ),
        )
        val model = Firebase.ai(backend = GenerativeBackend.googleAI()).generativeModel(
            modelName = MODEL,
            generationConfig = generationConfig {
                temperature = 0.2f
                maxOutputTokens = 4096
                responseMimeType = "application/json"
                responseSchema = schema
            },
            requestOptions = RequestOptions(timeoutInMillis = 90_000),
        )
        val response = model.generateContent(
            content {
                text(
                    """
                    חלץ המלצות ספרים מהתמלול של איילת.
                    כל ספר הוא פריט נפרד. אם מוזכרים כמה ספרים, החזר את כולם.
                    אם זה תרגום מוכר, שים בשדה titles גם את השם בעברית וגם באנגלית (למשל Atomic Habits והרגלים אטומיים) ואת המחבר בשתי השפות.
                    bookIcons הוא 3 אלא אם נאמר חוזק: "5 ספרים" או "המלצה חמה" = 5, וכן 1 עד 4 כשנאמר מספר.
                    recipient הוא איילת אלא אם נאמר במפורש שם אחר.
                    confident=false אם לא ברור איזה ספר הומלץ.
                    ז׳אנר בעברית.
                    תמלול:
                    $transcript
                    """.trimIndent(),
                )
            },
        )
        return response.text.orEmpty().trim()
    }

    private companion object {
        const val MODEL = "gemini-2.5-flash"
        const val MAX_BYTES = 14_000_000
    }
}
