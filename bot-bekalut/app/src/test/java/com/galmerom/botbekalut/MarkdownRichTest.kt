package com.galmerom.botbekalut

import com.galmerom.botbekalut.domain.Block
import com.galmerom.botbekalut.domain.BulletItem
import com.galmerom.botbekalut.domain.CalloutKind
import com.galmerom.botbekalut.domain.Inline
import com.galmerom.botbekalut.domain.compactUrlLabel
import com.galmerom.botbekalut.domain.groupImageCarousels
import com.galmerom.botbekalut.domain.isLinkOnlyParagraph
import com.galmerom.botbekalut.domain.parseInlines
import com.galmerom.botbekalut.domain.parseMarkdown
import com.galmerom.botbekalut.domain.tableColumnNumeric
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MarkdownRichTest {
    @Test
    fun subBulletAndContinuation() {
        val source = """
            - שורה ראשונה
              המשך בתוך הפריט
              - תת-נקודה
        """.trimIndent()
        val list = parseMarkdown(source).filterIsInstance<Block.BulletList>().single()
        assertTrue(list.items.size >= 2)
        val sub = list.items.last()
        assertTrue(sub.level >= 1 || list.items.any { it.level > 0 })
    }

    @Test
    fun metricsKvDetailsCallout() {
        val md = """
            ```metrics
            מדד | 12 | +1%
            ```
            ```kv
            מפתח: ערך
            ```
            :::details כותרת
            גוף
            :::
            > [!tip] טיפ
        """.trimIndent()
        val blocks = parseMarkdown(md)
        assertTrue(blocks.any { it is Block.Metrics })
        assertTrue(blocks.any { it is Block.KeyValue })
        assertTrue(blocks.any { it is Block.Details })
        val callout = blocks.filterIsInstance<Block.Callout>().single()
        assertEquals(CalloutKind.Tip, callout.kind)
    }

    @Test
    fun highlightStrikeMutedAndBadge() {
        val inlines = parseInlines("==הי== ~~ישן~~ {אפור}אפור{/אפור} {תג-ירוק}תג{/תג-ירוק}")
        assertTrue(inlines.any { it is Inline.Style && it.highlight })
        assertTrue(inlines.any { it is Inline.Style && it.strike })
        assertTrue(inlines.any { it is Inline.Style && it.muted })
        assertTrue(inlines.any { it is Inline.Badge })
    }

    @Test
    fun carouselAndLinkOnlyAndCompactUrl() {
        val carousel = groupImageCarousels(
            listOf(
                Block.Image("a", "https://a"),
                Block.Image("b", "https://b"),
                Block.Paragraph(listOf(Inline.Text("x"))),
            ),
        )
        assertTrue(carousel.any { it is Block.ImageCarousel })
        val links = parseInlines("[א](https://a.com) · [ב](https://b.com)")
        assertTrue(isLinkOnlyParagraph(links))
        assertEquals("ynet.co.il", compactUrlLabel("https://www.ynet.co.il/article"))
    }

    @Test
    fun tableNumericColumn() {
        val rows = listOf(
            listOf("מדד", "ערך"),
            listOf("א", "1,234"),
            listOf("ב", "99%"),
        )
        assertTrue(tableColumnNumeric(rows, 1))
        assertFalse(tableColumnNumeric(rows, 0))
    }

    @Test
    fun mutedCaptionPrefix() {
        val blocks = parseMarkdown("-# הערת שוליים")
        assertTrue(blocks.any { it is Block.MutedCaption })
    }
}