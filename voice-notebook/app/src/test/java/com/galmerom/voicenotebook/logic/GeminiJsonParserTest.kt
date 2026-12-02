package com.galmerom.voicenotebook.logic

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GeminiJsonParserTest {
    private val categories = listOf("קניות", "השקעות", "לא לשכוח")

    @Test
    fun parsesCleanJsonAndKeepsEnglishWords() {
        val raw = """
            {"title":"חלב","text":"לקנות milk ו-bread בסופר","category":"קניות","reminder_iso_or_null":null}
        """.trimIndent()
        val note = GeminiJsonParser.parse(raw, categories)
        assertEquals("חלב", note?.title)
        assertEquals("לקנות milk ו-bread בסופר", note?.text)
        assertEquals("קניות", note?.category)
        assertNull(note?.reminderIso)
    }

    @Test
    fun stripsMarkdownFenceAndReadsReminder() {
        val raw = """
            ```json
            {"title":"שיחה","text":"Call Dana","category":"לא לשכוח","reminder_iso_or_null":"2026-12-03T09:00:00+02:00"}
            ```
        """.trimIndent()
        val note = GeminiJsonParser.parse(raw, categories)
        assertEquals("שיחה", note?.title)
        assertEquals("Call Dana", note?.text)
        assertEquals("2026-12-03T09:00:00+02:00", note?.reminderIso)
    }

    @Test
    fun ignoresUnknownCategoryAndNullStringReminder() {
        val raw = """
            Here is the note:
            {"title":"רעיון","text":"טקסט","category":"לא קיים","reminder_iso_or_null":"null"}
        """.trimIndent()
        val note = GeminiJsonParser.parse(raw, categories)
        assertEquals("רעיון", note?.title)
        assertNull(note?.category)
        assertNull(note?.reminderIso)
    }

    @Test
    fun returnsNullWhenThereIsNoObject() {
        assertNull(GeminiJsonParser.parse("לא הצלחתי", categories))
        assertNull(GeminiJsonParser.parse("{\"title\":\"\",\"text\":\"\"}", categories))
    }
}
