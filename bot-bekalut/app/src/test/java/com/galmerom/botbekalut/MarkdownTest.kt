package com.galmerom.botbekalut

import com.galmerom.botbekalut.domain.Block
import com.galmerom.botbekalut.domain.ChatImage
import com.galmerom.botbekalut.domain.ChatMessage
import com.galmerom.botbekalut.domain.Inline
import com.galmerom.botbekalut.domain.MarkerColor
import com.galmerom.botbekalut.domain.blocksToPlain
import com.galmerom.botbekalut.domain.messagePlainText
import com.galmerom.botbekalut.domain.parseInlines
import com.galmerom.botbekalut.domain.parseMarkdown
import com.galmerom.botbekalut.domain.snippetWithLinks
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MarkdownTest {
    @Test
    fun parsesHebrewTableLinkAndImage() {
        val source = """
            בוקר טוב **עולם**

            [פוסט](https://x.com/elonmusk/status/1)

            | מדד | ערך |
            | --- | --- |
            | ת״א 35 | 2,000 |

            ![גרף](https://example.com/a.png)
        """.trimIndent()
        val blocks = parseMarkdown(source)
        assertTrue(blocks.any { it is Block.Paragraph })
        val table = blocks.filterIsInstance<Block.Table>().single()
        assertEquals(listOf("מדד", "ערך"), table.rows.first())
        assertEquals(listOf("ת״א 35", "2,000"), table.rows[1])
        val image = blocks.filterIsInstance<Block.Image>().single()
        assertEquals("גרף", image.alt)
        assertEquals("https://example.com/a.png", image.url)
        val plain = blocksToPlain(blocks)
        assertTrue(plain.contains("פוסט"))
        assertTrue(plain.contains("https://x.com/elonmusk/status/1"))
        assertTrue(plain.contains("ת״א 35"))
    }

    @Test
    fun keepsEmojiAndAutolink() {
        val blocks = parseMarkdown("עדכון 🚀 https://example.com/news.")
        val paragraph = blocks.filterIsInstance<Block.Paragraph>().single()
        val texts = paragraph.inlines.flatMap { flatten(it) }
        assertTrue(texts.any { it.contains("🚀") })
        assertTrue(paragraph.inlines.any { it is Inline.Link && it.url == "https://example.com/news" })
    }

    @Test
    fun copyIncludesImageUrlFromField() {
        val message = ChatMessage(
            id = "1",
            botId = "ilan",
            content = "שלום",
            images = listOf(ChatImage("https://example.com/pic.png", "תמונה")),
        )
        val plain = messagePlainText(message)
        assertTrue(plain.contains("שלום"))
        assertTrue(plain.contains("https://example.com/pic.png"))
    }

    @Test
    fun snippetKeepsEachLinkUrl() {
        val source = "ראו [פוסט](https://x.com/elonmusk/status/1) עכשיו"
        assertEquals(
            "ראו [פוסט](https://x.com/elonmusk/status/1) עכשיו",
            snippetWithLinks(source, "ראו פוסט עכשיו"),
        )
        assertEquals(
            "[פוסט](https://x.com/elonmusk/status/1)",
            snippetWithLinks(source, "פוסט"),
        )
        val bold = "ראו **[פוסט](https://example.com/p)**"
        assertEquals("ראו [פוסט](https://example.com/p)", snippetWithLinks(bold, "ראו פוסט"))
        val auto = "קישור https://example.com/a לעוד"
        assertEquals(auto, snippetWithLinks(auto, auto))
        assertEquals(
            "ראו [פוסט](https://x.com/elonmusk/status/1) עכשיו",
            snippetWithLinks(source, "ראו [פוסט](https://x.com/elonmusk/status/1) עכשיו"),
        )
    }

    @Test
    fun colorMarkersParseEachColor() {
        assertEquals(MarkerColor.Red, colorOf("{אדום}א{/אדום}"))
        assertEquals(MarkerColor.Green, colorOf("{ירוק}א{/ירוק}"))
        assertEquals(MarkerColor.Blue, colorOf("{כחול}א{/כחול}"))
        assertEquals(MarkerColor.Pink, colorOf("{ורוד}א{/ורוד}"))
        assertEquals(MarkerColor.Red, colorOf("{red}a{/red}"))
        assertEquals(MarkerColor.Green, colorOf("{green}a{/green}"))
        assertEquals(MarkerColor.Blue, colorOf("{blue}a{/blue}"))
        assertEquals(MarkerColor.Pink, colorOf("{pink}a{/pink}"))
        assertEquals(MarkerColor.Red, colorOf("{Red}a{/אדום}"))
        assertEquals(0xFFC62828, MarkerColor.Red.argb)
        assertEquals(0xFF2E7D32, MarkerColor.Green.argb)
        assertEquals(0xFF1565C0, MarkerColor.Blue.argb)
        assertEquals(0xFFAD1457, MarkerColor.Pink.argb)
    }

    @Test
    fun colorMarkerNestsBoldAndLinkAndLeavesUnclosedText() {
        val nested = parseInlines("{כחול}**מודגש**{/כחול}")
        val outer = nested.filterIsInstance<Inline.Style>().single()
        assertEquals(MarkerColor.Blue, outer.color)
        assertFalse(outer.bold)
        val inner = outer.children.filterIsInstance<Inline.Style>().single()
        assertTrue(inner.bold)
        assertNull(inner.color)
        assertEquals("מודגש", (inner.children.single() as Inline.Text).value)

        val linked = parseInlines("{ירוק}[אתר](https://example.com){/ירוק}")
        val green = linked.filterIsInstance<Inline.Style>().single()
        assertEquals(MarkerColor.Green, green.color)
        val link = green.children.filterIsInstance<Inline.Link>().single()
        assertEquals("https://example.com", link.url)

        val open = parseInlines("{אדום}פתוח")
        assertTrue(open.all { it is Inline.Text })
        assertEquals("{אדום}פתוח", open.joinToString("") { (it as Inline.Text).value })

        val unknown = parseInlines("{סגול}טקסט{/סגול}")
        assertEquals("{סגול}טקסט{/סגול}", unknown.joinToString("") { (it as Inline.Text).value })
    }

    @Test
    fun colorMarkerInsideTableCell() {
        val table = parseMarkdown(
            """
            | ח |
            | --- |
            | {red}תא{/red} |
            """.trimIndent(),
        ).filterIsInstance<Block.Table>().single()
        val cell = table.rows[1][0]
        assertEquals("{red}תא{/red}", cell)
        val style = parseInlines(cell).filterIsInstance<Inline.Style>().single()
        assertEquals(MarkerColor.Red, style.color)
        assertEquals("תא", (style.children.single() as Inline.Text).value)
    }

    private fun colorOf(source: String): MarkerColor? =
        parseInlines(source).filterIsInstance<Inline.Style>().firstOrNull()?.color

    private fun flatten(inline: Inline): List<String> = when (inline) {
        is Inline.Text -> listOf(inline.value)
        is Inline.Code -> listOf(inline.value)
        Inline.LineBreak -> emptyList()
        is Inline.Style -> inline.children.flatMap { flatten(it) }
        is Inline.Link -> inline.children.flatMap { flatten(it) }
        is Inline.Badge -> inline.children.flatMap { flatten(it) }
        is Inline.ProgressInline -> listOf(inline.label)
        is Inline.RatingInline -> listOf("${inline.score}")
        is Inline.CopyInline -> listOf(inline.text)
        is Inline.Glossary -> inline.term.flatMap { flatten(it) }
        is Inline.EnglishTerm -> inline.term.flatMap { flatten(it) }
    }
}
