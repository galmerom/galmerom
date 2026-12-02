package com.galmerom.voicenotebook.logic

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

data class ParsedNote(
    val title: String,
    val text: String,
    val category: String?,
    val reminderIso: String?,
)

/**
 * Turns a Gemini JSON response into a note. The model is asked for
 * `{title, text, category, reminder_iso_or_null}`, but the text may still be
 * wrapped in a markdown fence or have a short preamble.
 */
object GeminiJsonParser {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    fun parse(raw: String, allowedCategories: List<String>): ParsedNote? {
        val payload = extractObject(raw) ?: return null
        val element = try {
            json.parseToJsonElement(payload)
        } catch (_: Exception) {
            return null
        }
        val obj = element as? JsonObject ?: return null
        val title = obj.string("title").trim()
        val text = obj.string("text").trim()
        if (title.isEmpty() && text.isEmpty()) return null
        val category = matchCategory(obj.string("category"), allowedCategories)
        val fallbackTitle = text.lineSequence().firstOrNull()?.trim()?.take(80).orEmpty()
        return ParsedNote(
            title = title.ifEmpty { fallbackTitle.ifEmpty { "רעיון" } },
            text = text.ifEmpty { title },
            category = category,
            reminderIso = obj.reminder(),
        )
    }

    private fun matchCategory(raw: String, allowed: List<String>): String? {
        val cleaned = raw.trim().trim('"', '\'', '״', '׳')
        if (cleaned.isEmpty()) return null
        return allowed.firstOrNull { it == cleaned }
            ?: allowed.firstOrNull { it.equals(cleaned, ignoreCase = true) }
    }

    private fun JsonObject.string(key: String): String {
        val value = this[key] ?: return ""
        if (value is JsonNull) return ""
        return (value as? JsonPrimitive)?.contentOrNull.orEmpty()
    }

    private fun JsonObject.reminder(): String? {
        val value = this["reminder_iso_or_null"] ?: return null
        if (value is JsonNull) return null
        val text = (value as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()
        if (text.isEmpty() || text.equals("null", ignoreCase = true)) return null
        return text
    }

    private fun extractObject(raw: String): String? {
        val stripped = raw
            .trim()
            .removePrefix("```json")
            .removePrefix("```JSON")
            .removePrefix("```")
            .removeSuffix("```")
            .trim()
        val start = stripped.indexOf('{')
        val end = stripped.lastIndexOf('}')
        if (start < 0 || end <= start) return null
        return stripped.substring(start, end + 1)
    }
}
