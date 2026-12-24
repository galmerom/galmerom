package com.galmerom.voicenotebook.domain

import java.time.Instant
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

data class ParsedClassification(
    val transcript: String,
    val title: String,
    val category: String,
    val reminder: Instant?,
    val summary: String? = null,
    val spoken: List<SpokenWhen> = emptyList(),
)

object CategoryParsing {
    const val FALLBACK = "לא לשכוח"
    const val PENDING_TITLE = "רעיון חדש"
    const val NO_SPEECH = "NO_SPEECH"
    const val NO_SPEECH_MESSAGE = "לא זוהה דיבור"

    val defaults: List<String> = listOf(
        "אפליקציות וסקריפטים",
        "השקעות",
        "בית ומשפחה",
        "קניות",
        "רעיונות לסיפור",
        "תובנות",
        FALLBACK,
        "דברים לאמא",
        "דברים לבית",
    )

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    fun buildPrompt(categories: List<String>, now: Instant): String {
        val nowText = DateTimeFormatter.ISO_OFFSET_DATE_TIME.format(now.atZone(Times.zone))
        val list = categories.joinToString("\n") { "- $it" }
        return """
            תמלל מילה במילה רק דיבור שנשמע בבירור. הדיבור יכול לערבב עברית ואנגלית; שמור את שתי השפות כמו שנאמרו, בלי לתרגם.
            אסור להמציא, להשלים או לנחש משפט שלא נאמר.
            אם אין דיבור ברור, החזר transcript בדיוק $NO_SPEECH ובלי טקסט אחר. אל תמציא תוכן.
            title: כותרת קצרה בעברית. אם אין דיבור, השאר title ריק.
            category: בדיוק אחת מהקטגוריות הבאות, בלי לשנות את הניסוח:
            $list
            reminders: רשימה של כל התזכורות שנאמרו. אל תחשב את השעה בעצמך. לכל תזכורת:
            date בתבנית YYYY-MM-DD רק אם נאמר יום מפורש, אחרת מחרוזת ריקה.
            time בתבנית HH:mm רק אם נאמרה שעה מפורשת (כולל לפנה״צ/אחה״צ), אחרת ריק.
            ambiguous_hour מספר 1-12 אם נאמרה שעה בלי לפנה״צ/אחה״צ כמו בשמונה, אחרת 0.
            day_part אחד מ-morning, noon, evening, none. בוקר=morning, צהריים=noon, ערב=evening.
            relative_amount מספר, ו-relative_unit אחד מ-minutes, hours, none, רק לביטוי כמו בעוד עשר דקות או בעוד שעתיים.
            said_today הוא yes רק אם נאמר במפורש היום.
            kind הוא ring אם התבקשה תזכורת קולית, רועשת או שעון מעורר, אחרת notify.
            recurrence_type אחד מ-none, daily, weekly, monthly, yearly.
            weekdays ימים 1-7 מופרדים בפסיק כשהחזרה שבועית (1=שני), אחרת ריק.
            month_day יום בחודש, month מספר חודש, או 0 אם לא נאמרו.
            אם אין תזכורת, reminders הוא מערך ריק.
            summary: תקציר קצר בעברית של ההקלטה. אם ההקלטה קצרה מאוד, אפשר משפט אחד. אם אין מה לסכם, השמט את summary.
            השעה עכשיו באזור Asia/Jerusalem: $nowText
        """.trimIndent()
    }

    fun parse(raw: String, categories: List<String>): ParsedClassification? {
        val objectText = extractObject(raw) ?: return null
        val obj = try {
            json.parseToJsonElement(objectText).jsonObject
        } catch (_: Exception) {
            return null
        }
        val transcript = text(obj, "transcript").trim()
        val title = text(obj, "title").trim().ifBlank { "רעיון" }.take(120)
        val category = matchCategory(text(obj, "category"), categories)
        val reminder = parseReminder(optionalText(obj, "reminder"))
        val summary = optionalText(obj, "summary")?.trim()?.ifBlank { null }?.take(280)
        val spoken = runCatching { ReminderParsing.parseList(obj["reminders"]?.jsonArray) }.getOrDefault(emptyList())
        return ParsedClassification(
            transcript = transcript,
            title = title,
            category = category,
            reminder = reminder,
            summary = summary,
            spoken = spoken,
        )
    }

    fun lacksSpeech(transcript: String): Boolean {
        val text = transcript.trim()
        return text.isEmpty() || text.equals(NO_SPEECH, ignoreCase = true)
    }

    fun matchCategory(raw: String, categories: List<String>): String {
        val trimmed = raw.trim()
        categories.firstOrNull { it == trimmed }?.let { return it }
        categories.firstOrNull { it.equals(trimmed, ignoreCase = true) }?.let { return it }
        categories.firstOrNull { it == FALLBACK }?.let { return it }
        return categories.firstOrNull() ?: FALLBACK
    }

    fun parseReminder(value: String?): Instant? {
        val text = value?.trim().orEmpty()
        if (text.isEmpty() || text.equals("null", ignoreCase = true)) return null
        try {
            return OffsetDateTime.parse(text).toInstant()
        } catch (_: DateTimeParseException) {
            // try the next form
        }
        try {
            return Instant.parse(text)
        } catch (_: DateTimeParseException) {
            // try a zone-less local time
        }
        return try {
            LocalDateTime.parse(text).atZone(Times.zone).toInstant()
        } catch (_: DateTimeParseException) {
            null
        }
    }

    private fun extractObject(raw: String): String? {
        val stripped = raw.trim()
            .removePrefix("```json")
            .removePrefix("```")
            .removeSuffix("```")
            .trim()
        val start = stripped.indexOf('{')
        val end = stripped.lastIndexOf('}')
        if (start < 0 || end <= start) return null
        return stripped.substring(start, end + 1)
    }

    private fun text(obj: JsonObject, key: String): String = optionalText(obj, key).orEmpty()

    private fun optionalText(obj: JsonObject, key: String): String? {
        val element = obj[key] ?: return null
        if (element is JsonNull) return null
        return element.jsonPrimitive.contentOrNull
    }
}
