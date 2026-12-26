package com.galmerom.botbekalut

import com.galmerom.botbekalut.domain.FeedbackLayoutKind
import com.galmerom.botbekalut.domain.VideoSegment
import com.galmerom.botbekalut.domain.feedbackRowsForSegments
import com.galmerom.botbekalut.domain.markdownFeedbackLayout
import com.galmerom.botbekalut.domain.parseMarkdown
import com.galmerom.botbekalut.domain.splitByVideoMarkers
import com.galmerom.botbekalut.domain.splitNewsItems
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 1.0.16 headings fix (task 085): a news item made only of heading blocks
 * (consecutive headings with no content between them) gets no 👍👎 row,
 * while items with content keep their row, place and `item_<index>` key.
 */
class BotBekalutV1016HeadingsTest {

    @Test
    fun govCallsDigestHasNoRowsUnderEmptyHeadings() {
        val content = resourceText("/regression085/gov_calls_2026-12-24.md")

        // Unfiltered, the digest splits into five items: the `#` title and
        // the `## חדשים השבוע` heading are heading-only items, then the
        // three sections that have content.
        val unfiltered = splitNewsItems(parseMarkdown(content))
        assertEquals(5, unfiltered.size)

        val layout = markdownFeedbackLayout(content)
        assertEquals(FeedbackLayoutKind.PerItem, layout.kind)
        assertEquals(3, layout.items.size)
        // The keys are the ones those sections have today: their index in
        // the unfiltered list, so saved ratings keep matching.
        assertEquals(
            listOf("item_2", "item_3", "item_4"),
            layout.items.map { it.itemKey },
        )
        assertEquals(listOf(2, 3, 4), layout.items.map { it.index })
        // No row belongs to a heading-only item.
        layout.items.forEach { item ->
            assertFalse(item.text.contains("קולות קוראים ממשלתיים"))
            assertFalse(item.text.contains("חדשים השבוע"))
        }
        // Exactly the three sections with content get a row, each spanning
        // the same blocks as its unfiltered item.
        assertTrue(layout.items[0].text.startsWith("צפון"))
        assertTrue(layout.items[1].text.startsWith("ארצי"))
        assertTrue(layout.items[2].text.startsWith("אזורים אחרים"))
        layout.items.forEachIndexed { position, item ->
            val source = unfiltered[position + 2]
            assertEquals(source.startBlockIndex, item.startBlockIndex)
            assertEquals(source.endBlockIndex, item.endBlockIndex)
        }

        // The rows the chat screen draws: one per kept item, each anchored
        // at the end of its section.
        val segments = splitByVideoMarkers(content, videoCount = 0, imageCount = 0)
        val rows = feedbackRowsForSegments(content, segments, layout)
        assertEquals(listOf("item_2", "item_3", "item_4"), rows.map { it.item.itemKey })
        rows.forEach { row ->
            assertEquals(0, row.segmentIndex)
            assertTrue(segments[row.segmentIndex] is VideoSegment.Text)
            assertEquals(row.item.endBlockIndex - 1, row.anchorBlockIndex)
        }
    }

    @Test
    fun headingDirectlyFollowedByHeadingThenParagraph() {
        val content = "# כותרת ראשית\n\n" +
            "## תת כותרת\n\n" +
            "פסקת תוכן אחת\n\n" +
            "## נושא שני\n\n" +
            "פסקת תוכן שנייה"
        val layout = markdownFeedbackLayout(content)
        assertEquals(FeedbackLayoutKind.PerItem, layout.kind)
        // The `#` title item is heading-only and gets no row; the other
        // two items keep the keys they have today.
        assertEquals(listOf("item_1", "item_2"), layout.items.map { it.itemKey })
        assertTrue(layout.items[0].text.contains("פסקת תוכן אחת"))
        assertTrue(layout.items[1].text.contains("פסקת תוכן שנייה"))
        layout.items.forEach { item ->
            assertFalse(item.text.contains("כותרת ראשית"))
        }
    }

    @Test
    fun singleContentSectionAfterHeadingsStaysPerItem() {
        // Dropping the heading-only title must not turn a PerItem message
        // into another layout, even when one content item is left.
        val content = "# כותרת ראשית\n\n## מדור יחיד\n\n- פריט אחד ברשימה"
        val layout = markdownFeedbackLayout(content)
        assertEquals(FeedbackLayoutKind.PerItem, layout.kind)
        assertEquals(listOf("item_1"), layout.items.map { it.itemKey })
        assertTrue(layout.items.single().text.contains("פריט אחד ברשימה"))
    }

    @Test
    fun headingsWithoutAnyContentHaveNoPerItemRows() {
        val layout = markdownFeedbackLayout("# כותרת\n\n## תת כותרת")
        assertEquals(FeedbackLayoutKind.WholeMessage, layout.kind)
        assertTrue(layout.items.isEmpty())
    }

    @Test
    fun digestWhoseItemsAllHaveContentKeepsRowsAndKeys() {
        val content = "## נושא אחד\n\nגוף אחד\n\n## נושא שתיים\n\nגוף שתיים"
        val layout = markdownFeedbackLayout(content)
        assertEquals(FeedbackLayoutKind.PerItem, layout.kind)
        assertEquals(2, layout.items.size)
        assertEquals(listOf("item_0", "item_1"), layout.items.map { it.itemKey })
        assertEquals(listOf(0, 1), layout.items.map { it.index })
        assertTrue(layout.items[0].text.contains("גוף אחד"))
        assertTrue(layout.items[1].text.contains("גוף שתיים"))

        val segments = splitByVideoMarkers(content, videoCount = 0, imageCount = 0)
        val rows = feedbackRowsForSegments(content, segments, layout)
        assertEquals(listOf("item_0", "item_1"), rows.map { it.item.itemKey })
        assertEquals(
            layout.items.map { it.endBlockIndex - 1 },
            rows.map { it.anchorBlockIndex },
        )
    }

    private fun resourceText(path: String): String {
        val stream = javaClass.getResourceAsStream(path)
        assertTrue("missing test resource $path", stream != null)
        return stream!!.bufferedReader(Charsets.UTF_8).readText()
    }
}
