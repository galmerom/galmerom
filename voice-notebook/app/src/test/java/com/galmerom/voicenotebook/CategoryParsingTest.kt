package com.galmerom.voicenotebook

import com.galmerom.voicenotebook.domain.CategoryParsing
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CategoryParsingTest {
    private val categories = CategoryParsing.defaults
    private val now = Instant.parse("2026-12-02T08:00:00Z")

    @Test
    fun parsesMixedTranscriptTitleCategoryAndReminder() {
        val raw = """
            {"transcript":"צריך לבדוק את ה-script מחר","title":"בדיקת סקריפט","category":"אפליקציות וסקריפטים","reminder":"2026-12-03T08:00:00+02:00"}
        """.trimIndent()
        val parsed = CategoryParsing.parse(raw, categories)
        requireNotNull(parsed)
        assertEquals("צריך לבדוק את ה-script מחר", parsed.transcript)
        assertEquals("בדיקת סקריפט", parsed.title)
        assertEquals("אפליקציות וסקריפטים", parsed.category)
        assertEquals(Instant.parse("2026-12-03T06:00:00Z"), parsed.reminder)
        assertNull(parsed.summary)
    }

    @Test
    fun silenceIsNotATranscript() {
        assertTrue(CategoryParsing.buildPrompt(categories, now).contains(CategoryParsing.NO_SPEECH))
        assertTrue(CategoryParsing.lacksSpeech("NO_SPEECH"))
        assertTrue(CategoryParsing.lacksSpeech(""))
        val parsed = CategoryParsing.parse(
            """{"transcript":"NO_SPEECH","title":"עונת האבוקדו","category":"קניות"}""",
            categories,
        )
        requireNotNull(parsed)
        assertTrue(CategoryParsing.lacksSpeech(parsed.transcript))
        assertFalse(CategoryParsing.lacksSpeech("לקנות אבוקדו"))
    }

    @Test
    fun parsesOptionalSummary() {
        val parsed = CategoryParsing.parse(
            """{"transcript":"טקסט ארוך","title":"כותרת","category":"תובנות","summary":"תקציר קצר"}""",
            categories,
        )
        requireNotNull(parsed)
        assertEquals("תקציר קצר", parsed.summary)
    }

    @Test
    fun stripsJsonFenceAndTrimsCategory() {
        val raw = """
            ```json
            {"transcript":"חלב","title":"קניות","category":"  קניות  "}
            ```
        """.trimIndent()
        val parsed = CategoryParsing.parse(raw, categories)
        requireNotNull(parsed)
        assertEquals("חלב", parsed.transcript)
        assertEquals("קניות", parsed.category)
        assertNull(parsed.reminder)
    }

    @Test
    fun unknownCategoryFallsBackToDoNotForget() {
        val raw = """{"transcript":"משהו","title":"כותרת","category":"לא קיים"}"""
        val parsed = CategoryParsing.parse(raw, categories)
        requireNotNull(parsed)
        assertEquals(CategoryParsing.FALLBACK, parsed.category)
    }

    @Test
    fun fallbackUsesFirstCategoryWhenDoNotForgetIsMissing() {
        val parsed = CategoryParsing.parse(
            """{"transcript":"a","title":"b","category":"אין"}""",
            listOf("השקעות", "קניות"),
        )
        requireNotNull(parsed)
        assertEquals("השקעות", parsed.category)
    }

    @Test
    fun nullEmptyAndInvalidRemindersBecomeNull() {
        val missing = CategoryParsing.parse(
            """{"transcript":"a","title":"b","category":"קניות"}""",
            categories,
        )
        val explicitNull = CategoryParsing.parse(
            """{"transcript":"a","title":"b","category":"קניות","reminder":null}""",
            categories,
        )
        val invalid = CategoryParsing.parse(
            """{"transcript":"a","title":"b","category":"קניות","reminder":"מחר בבוקר"}""",
            categories,
        )
        requireNotNull(missing)
        requireNotNull(explicitNull)
        requireNotNull(invalid)
        assertNull(missing.reminder)
        assertNull(explicitNull.reminder)
        assertNull(invalid.reminder)
    }

    @Test
    fun localDateTimeReminderUsesJerusalem() {
        val parsed = CategoryParsing.parse(
            """{"transcript":"a","title":"b","category":"תובנות","reminder":"2026-12-02T19:00:00"}""",
            categories,
        )
        requireNotNull(parsed)
        assertEquals(Instant.parse("2026-12-02T17:00:00Z"), parsed.reminder)
    }

    @Test
    fun invalidJsonReturnsNull() {
        assertNull(CategoryParsing.parse("not json", categories))
        assertNull(CategoryParsing.parse("", categories))
    }

    @Test
    fun promptContainsEveryCurrentCategory() {
        val custom = listOf("אפליקציות וסקריפטים", "רעיון פרטי")
        val prompt = CategoryParsing.buildPrompt(custom, now)
        custom.forEach { name ->
            assertTrue(prompt.contains(name))
        }
        assertTrue(prompt.contains("Asia/Jerusalem"))
    }
}
