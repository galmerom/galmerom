package com.galmerom.botbekalut

import com.galmerom.botbekalut.domain.Block
import com.galmerom.botbekalut.domain.FeedbackLayoutKind
import com.galmerom.botbekalut.domain.MomArticleLayoutKind
import com.galmerom.botbekalut.domain.VideoSegment
import com.galmerom.botbekalut.domain.articleRowsForSegments
import com.galmerom.botbekalut.domain.blocksToPlain
import com.galmerom.botbekalut.domain.feedbackRowsForSegments
import com.galmerom.botbekalut.domain.markdownFeedbackLayout
import com.galmerom.botbekalut.domain.momArticleLayout
import com.galmerom.botbekalut.domain.parseMarkdown
import com.galmerom.botbekalut.domain.splitByVideoMarkers
import com.galmerom.botbekalut.domain.stripVideoMarkers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 1.0.16 fixes (task 084): glossary terms inside table cells, and the
 * per-article action rows of a bullet digest split by image/video markers.
 */
class BotBekalutV1016FixesTest {

    // Section 2: [[term|definition]] inside a table cell

    @Test
    fun glossaryInTableCellDoesNotSplitTheCell() {
        val table = parseMarkdown(
            "| שם | ערך |\n| --- | --- |\n| [[מונח|הגדרה]] | 5 |",
        ).filterIsInstance<Block.Table>().single()
        assertEquals(2, table.rows.size)
        assertEquals(listOf("שם", "ערך"), table.rows[0])
        assertEquals(listOf("[[מונח|הגדרה]]", "5"), table.rows[1])
        val plain = blocksToPlain(listOf(table))
        assertTrue(plain.contains("מונח"))
        assertFalse(plain.contains("[["))
        assertFalse(plain.contains("הגדרה"))
    }

    @Test
    fun glossaryInTableHeaderCell() {
        val table = parseMarkdown(
            "| [[מונח|הגדרה]] | ערך |\n| --- | --- |\n| א | 5 |",
        ).filterIsInstance<Block.Table>().single()
        assertEquals(listOf("[[מונח|הגדרה]]", "ערך"), table.rows[0])
        assertEquals(listOf("א", "5"), table.rows[1])
    }

    @Test
    fun glossaryDefinitionWithAnotherPipeInTableCell() {
        val table = parseMarkdown(
            "| שם | ערך |\n| --- | --- |\n| [[מונח|חלק ראשון|חלק שני]] | 5 |",
        ).filterIsInstance<Block.Table>().single()
        assertEquals(2, table.rows.size)
        assertEquals(listOf("[[מונח|חלק ראשון|חלק שני]]", "5"), table.rows[1])
        val plain = blocksToPlain(listOf(table))
        assertTrue(plain.contains("מונח"))
        assertFalse(plain.contains("חלק"))
    }

    @Test
    fun malformedGlossaryInTableCellKeepsOldSplitting() {
        val table = parseMarkdown(
            "| שם | ערך | עוד |\n| --- | --- | --- |\n| [[מונח]] | 5 | 6 |",
        ).filterIsInstance<Block.Table>().single()
        assertEquals(listOf("[[מונח]]", "5", "6"), table.rows[1])

        // No closing ]]: the pipe is a cell boundary, as before.
        val unclosed = parseMarkdown(
            "| שם | ערך | עוד |\n| --- | --- | --- |\n| [[מונח|הגדרה | 5 |",
        ).filterIsInstance<Block.Table>().single()
        assertEquals(listOf("[[מונח", "הגדרה", "5"), unclosed.rows[1])
    }

    @Test
    fun ordinaryTableSplitsAsBefore() {
        val table = parseMarkdown(
            "| שם | ערך | הערה |\n| --- | --- | --- |\n| א | 5 | |\n| ב | 6 | טקסט |",
        ).filterIsInstance<Block.Table>().single()
        assertEquals(
            listOf(
                listOf("שם", "ערך", "הערה"),
                listOf("א", "5", ""),
                listOf("ב", "6", "טקסט"),
            ),
            table.rows,
        )
    }

    // Sections 4-5: per-article rows after image/video markers

    @Test
    fun regressionMessagesDrawEveryArticleRowOnce() {
        assertRegressionRows("v0qXa5k9g2mjeuy8f3PT.md", videoCount = 0, imageCount = 8, articles = 7)
        assertRegressionRows("c1rklyg7csRO07XEhomK.md", videoCount = 0, imageCount = 4, articles = 4)
        assertRegressionRows("zPTgXaTkOMipFjp9kY49.md", videoCount = 3, imageCount = 5, articles = 10)
    }

    private fun assertRegressionRows(
        name: String,
        videoCount: Int,
        imageCount: Int,
        articles: Int,
    ) {
        val content = resourceText("/regression084/$name")
        val layout = momArticleLayout(stripVideoMarkers(content))
        assertEquals(name, MomArticleLayoutKind.BulletDigest, layout.kind)
        assertEquals(name, articles, layout.articles.size)

        val segments = splitByVideoMarkers(content, videoCount, imageCount)
        val rows = articleRowsForSegments(content, segments, layout)

        // One row per article, keys continuous in reading order, no gaps
        // and no repeated bullet_0.
        assertEquals(name, articles, rows.size)
        assertEquals(
            name,
            (0 until articles).map { "bullet_$it" },
            rows.map { it.article.itemKey },
        )
        // Every article title of the whole-message layout has exactly one row.
        assertEquals(name, layout.articles.map { it.title }, rows.map { it.article.title })
        assertEquals(
            name,
            layout.articles.map { it.title }.toSet().size,
            rows.map { it.article.title }.toSet().size,
        )
        // Each row is anchored in a real segment of the message: its
        // article text, or (1.1.6) after the article's trailing media.
        rows.forEach { row ->
            assertTrue(
                name,
                segments[row.segmentIndex] is VideoSegment.Text ||
                    row.anchorBlockIndex == -1,
            )
        }
    }

    @Test
    fun firstArticleRowBelowDetailsAfterImageMarker() {
        val content = resourceText("/regression084/c1rklyg7csRO07XEhomK.md")
        val layout = momArticleLayout(stripVideoMarkers(content))
        val segments = splitByVideoMarkers(content, videoCount = 0, imageCount = 4)
        val rows = articleRowsForSegments(content, segments, layout)

        val first = rows.first()
        assertEquals("bullet_0", first.article.itemKey)
        // The :::details expansion is in the text segment after <!--IMG:1-->,
        // and the row is drawn below it, not under the article text before
        // the image.
        val imageIndex = segments.indexOfFirst {
            it is VideoSegment.Image && it.index == 0
        }
        assertTrue(first.segmentIndex > imageIndex)
        val segment = segments[first.segmentIndex] as VideoSegment.Text
        val anchorBlock = parseMarkdown(segment.markdown)[first.anchorBlockIndex]
        assertTrue(anchorBlock is Block.Details)
    }

    @Test
    fun digestWithoutMarkersKeepsRowsAndKeys() {
        val content = "**מקור**\n" +
            "• **ראשון:** גוף ראשון\n\n" +
            "• **שני:** גוף שני\n" +
            ":::details הרחבה\nגוף ההרחבה\n:::\n\n" +
            "• **שלישי:** גוף שלישי"
        val layout = momArticleLayout(content)
        assertEquals(MomArticleLayoutKind.BulletDigest, layout.kind)
        val segments = splitByVideoMarkers(content, videoCount = 0, imageCount = 0)
        val rows = articleRowsForSegments(content, segments, layout)
        assertEquals(listOf("bullet_0", "bullet_1", "bullet_2"), rows.map { it.article.itemKey })
        assertEquals(layout.articles.map { it.title }, rows.map { it.article.title })
        // Anchors are the article end blocks of the single text segment,
        // exactly where the rows were drawn before.
        assertEquals(
            layout.articles.map { it.endBlockIndex - 1 },
            rows.map { it.anchorBlockIndex },
        )
        assertTrue(rows.all { it.segmentIndex == 0 })
    }

    @Test
    fun suppliedSamplesKeepRowsAndKeys() {
        assertSampleRows("msg_1530_2.md", articles = 4)
        assertSampleRows("news_1530_3.md", articles = 6)
    }

    private fun assertSampleRows(name: String, articles: Int) {
        val content = resourceText("/samples082/$name")
        val layout = momArticleLayout(content)
        assertEquals(name, MomArticleLayoutKind.BulletDigest, layout.kind)
        assertEquals(name, articles, layout.articles.size)
        val segments = splitByVideoMarkers(content, videoCount = 0, imageCount = 0)
        val rows = articleRowsForSegments(content, segments, layout)
        assertEquals(name, (0 until articles).map { "bullet_$it" }, rows.map { it.article.itemKey })
        assertEquals(
            name,
            layout.articles.map { it.endBlockIndex - 1 },
            rows.map { it.anchorBlockIndex },
        )
    }

    @Test
    fun perItemRowsAndKeysSurviveMediaMarkers() {
        val content = "## נושא אחד\n\nגוף אחד\n\n<!--IMG:1-->\n\n" +
            "## נושא שתיים\n\nגוף שתיים\n\n<!--IMG:2-->\n\n" +
            "## נושא שלוש\n\nגוף שלוש"
        val feedbackLayout = markdownFeedbackLayout(stripVideoMarkers(content))
        assertEquals(FeedbackLayoutKind.PerItem, feedbackLayout.kind)
        val segments = splitByVideoMarkers(content, videoCount = 0, imageCount = 2)
        val rows = feedbackRowsForSegments(content, segments, feedbackLayout)
        assertEquals(listOf("item_0", "item_1", "item_2"), rows.map { it.item.itemKey })
        assertEquals(3, rows.size)
        // 1.1.6 (R161-15): the first two rows sit after their article's
        // image segment; the last article has no media, so its row stays
        // in its text segment.
        assertTrue(segments[rows[0].segmentIndex] is VideoSegment.Image)
        assertEquals(-1, rows[0].anchorBlockIndex)
        assertTrue(segments[rows[1].segmentIndex] is VideoSegment.Image)
        assertEquals(-1, rows[1].anchorBlockIndex)
        assertTrue(segments[rows[2].segmentIndex] is VideoSegment.Text)
        assertEquals(rows.map { it.segmentIndex }.sorted(), rows.map { it.segmentIndex })
        assertEquals(3, rows.map { it.segmentIndex }.toSet().size)
    }

    @Test
    fun singleArticleMessageHasNoPerArticleRows() {
        val content = "• **ידיעה אחת:** גוף הידיעה\n\n<!--IMG:1-->"
        val layout = momArticleLayout(stripVideoMarkers(content))
        assertEquals(MomArticleLayoutKind.WholeMessage, layout.kind)
        val segments = splitByVideoMarkers(content, videoCount = 0, imageCount = 1)
        assertTrue(articleRowsForSegments(content, segments, layout).isEmpty())
    }

    private fun resourceText(path: String): String {
        val stream = javaClass.getResourceAsStream(path)
        assertTrue("missing test resource $path", stream != null)
        return stream!!.bufferedReader(Charsets.UTF_8).readText()
    }
}
