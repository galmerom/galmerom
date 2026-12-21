package com.galmerom.botbekalut

import com.galmerom.botbekalut.domain.newsItemPlainText
import com.galmerom.botbekalut.domain.parseMarkdown
import com.galmerom.botbekalut.domain.splitNewsItems
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NewsItemsTest {

    @Test
    fun boldTitleLinesWithBadgesAndSeparatorsSplitIntoItems() {
        val markdown = """
            **ניהול סקילים, טיוטות מייל ויעילות בעבודה** {תג-כחול}שיפור{/תג-כחול}

            גוף הפריט הראשון עם [קישור](https://example.com/first)

            ---

            **כותרת שנייה** {תג-ירוק}חדש{/תג-ירוק}

            גוף הפריט השני
        """.trimIndent()
        val items = splitNewsItems(parseMarkdown(markdown))
        assertEquals(2, items.size)
        val first = newsItemPlainText(items[0].blocks, includeLinkUrls = true)
        val second = newsItemPlainText(items[1].blocks, includeLinkUrls = true)
        assertTrue(first.contains("ניהול סקילים"))
        assertTrue(first.contains("שיפור"))
        assertTrue(first.contains("גוף הפריט הראשון"))
        assertTrue(first.contains("קישור (https://example.com/first)"))
        assertFalse(first.contains("---"))
        assertFalse(first.contains("כותרת שנייה"))
        assertTrue(second.contains("כותרת שנייה"))
        assertTrue(second.contains("גוף הפריט השני"))
        assertFalse(second.contains("גוף הפריט הראשון"))
    }

    @Test
    fun headingItemsSplitAndPreambleIsNotPartOfAnyItem() {
        val markdown = """
            חדשות הבוקר

            21 בדצמבר 2026

            ## נושא אחד

            גוף אחד

            ## נושא שתיים

            גוף שתיים
        """.trimIndent()
        val blocks = parseMarkdown(markdown)
        val items = splitNewsItems(blocks)
        assertEquals(2, items.size)
        assertTrue(items[0].startBlockIndex > 0)
        val all = items.joinToString("\n") { newsItemPlainText(it.blocks, includeLinkUrls = true) }
        assertFalse(all.contains("חדשות הבוקר"))
        assertFalse(all.contains("21 בדצמבר"))
        assertTrue(newsItemPlainText(items[0].blocks, true).contains("גוף אחד"))
        assertTrue(newsItemPlainText(items[1].blocks, true).contains("גוף שתיים"))
    }

    @Test
    fun boldPreambleTitleAndDateBeforeFirstItemAreExcluded() {
        val markdown = """
            סקירת בוקר

            **פריט אחד**

            גוף אחד

            **פריט שתיים**

            גוף שתיים
        """.trimIndent()
        val items = splitNewsItems(parseMarkdown(markdown))
        assertEquals(2, items.size)
        assertEquals(1, items[0].startBlockIndex)
    }

    @Test
    fun messageWithoutItemsIsNotSplit() {
        val markdown = """
            שלום **עולם**, זה משפט רגיל

            **חשוב:** זה המשך של אותו משפט ולא כותרת פריט

            עוד פסקה בלי כותרות
        """.trimIndent()
        assertTrue(splitNewsItems(parseMarkdown(markdown)).isEmpty())
    }

    @Test
    fun boldTitleAndBodyInOneParagraphStayOneItem() {
        val markdown = """
            **כותרת** {תג-אדום}דחוף{/תג-אדום}
            שורת גוף ראשונה
            שורת גוף שנייה

            ---

            **שנייה**
            גוף הפריט האחרון
        """.trimIndent()
        val items = splitNewsItems(parseMarkdown(markdown))
        assertEquals(2, items.size)
        val first = newsItemPlainText(items[0].blocks, includeLinkUrls = true)
        assertTrue(first.contains("שורת גוף ראשונה"))
        assertTrue(first.contains("שורת גוף שנייה"))
        assertFalse(first.contains("גוף הפריט האחרון"))
    }

    @Test
    fun textAfterSeparatorBeforeNextTitleBelongsToPreviousItem() {
        val markdown = """
            **א**

            גוף א

            ---

            טקסט בלי כותרת

            **ב**

            גוף ב
        """.trimIndent()
        val items = splitNewsItems(parseMarkdown(markdown))
        assertEquals(2, items.size)
        val first = newsItemPlainText(items[0].blocks, includeLinkUrls = true)
        assertTrue(first.contains("טקסט בלי כותרת"))
        assertFalse(first.contains("---"))
        assertFalse(newsItemPlainText(items[1].blocks, true).contains("טקסט בלי כותרת"))
    }

    @Test
    fun plainTextWithoutUrlsKeepsOnlyLinkLabelsForSnippetPath() {
        val markdown = """
            **פריט**

            ראה [הכתבה](https://example.com/story) להמשך
        """.trimIndent()
        val item = splitNewsItems(parseMarkdown(markdown)).single()
        val labelOnly = newsItemPlainText(item.blocks, includeLinkUrls = false)
        assertTrue(labelOnly.contains("הכתבה"))
        assertFalse(labelOnly.contains("https://example.com/story"))
        val withUrls = newsItemPlainText(item.blocks, includeLinkUrls = true)
        assertTrue(withUrls.contains("הכתבה (https://example.com/story)"))
    }
}
