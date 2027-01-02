package com.galmerom.botbekalut

import com.galmerom.botbekalut.domain.Block
import com.galmerom.botbekalut.domain.FEEDBACK_RATING_SUPER_UP
import com.galmerom.botbekalut.domain.FeedbackMutation
import com.galmerom.botbekalut.domain.FeedbackRating
import com.galmerom.botbekalut.domain.FeedbackUpState
import com.galmerom.botbekalut.domain.LONG_PRESS_THRESHOLD_MS
import com.galmerom.botbekalut.domain.LongPressOutcome
import com.galmerom.botbekalut.domain.LongPressTracker
import com.galmerom.botbekalut.domain.MomPickDoc
import com.galmerom.botbekalut.domain.MomPickMutation
import com.galmerom.botbekalut.domain.VideoSegment
import com.galmerom.botbekalut.domain.articleRowsForSegments
import com.galmerom.botbekalut.domain.consecutiveImageSegmentGroups
import com.galmerom.botbekalut.domain.extendedBodyStartsOpen
import com.galmerom.botbekalut.domain.feedbackButtonStates
import com.galmerom.botbekalut.domain.feedbackMutation
import com.galmerom.botbekalut.domain.feedbackRowsForSegments
import com.galmerom.botbekalut.domain.imageSetForBlock
import com.galmerom.botbekalut.domain.initiallyOpenDetailsIndexes
import com.galmerom.botbekalut.domain.markdownFeedbackLayout
import com.galmerom.botbekalut.domain.momArticleLayout
import com.galmerom.botbekalut.domain.momPickExpandedFromState
import com.galmerom.botbekalut.domain.momPickMutation
import com.galmerom.botbekalut.domain.momPickStatusesFromDocs
import com.galmerom.botbekalut.domain.momPickWriteFields
import com.galmerom.botbekalut.domain.nextFeedbackRating
import com.galmerom.botbekalut.domain.nextMomPickStatus
import com.galmerom.botbekalut.domain.parseMarkdown
import com.galmerom.botbekalut.domain.splitByVideoMarkers
import com.galmerom.botbekalut.domain.stripVideoMarkers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.Paths
import kotlin.io.path.readText

/** 1.1.6 (task 161): fullscreen swipe, excellent 👍, row at article end, «לאמא, פתוח». */
class BotBekalutV116Test {

    // R161-27: shared two-second long press logic.
    @Test
    fun longPressTrackerTapHoldScrollAndReleaseAfterHold() {
        assertEquals(2_000L, LONG_PRESS_THRESHOLD_MS)

        val tap = LongPressTracker()
        tap.onDown(0)
        assertEquals(LongPressOutcome.Pending, tap.poll(1_999))
        assertEquals(LongPressOutcome.Tap, tap.onUp(500))

        val hold = LongPressTracker()
        hold.onDown(0)
        assertEquals(LongPressOutcome.Pending, hold.poll(1_999))
        assertEquals(LongPressOutcome.LongPress, hold.poll(2_000))
        // Fires once; the release after a completed hold is not a tap.
        assertEquals(LongPressOutcome.LongPress, hold.poll(2_100))
        assertEquals(LongPressOutcome.LongPress, hold.onUp(2_500))

        val scrolled = LongPressTracker(touchSlopPx = 24f)
        scrolled.onDown(0)
        scrolled.onMove(30f)
        assertEquals(LongPressOutcome.Cancelled, scrolled.poll(2_000))
        assertEquals(LongPressOutcome.Cancelled, scrolled.onUp(2_100))

        val cancelled = LongPressTracker()
        cancelled.onDown(0)
        assertEquals(LongPressOutcome.Cancelled, cancelled.onCancel())
    }

    // R161-6…R161-11: yellow good, dark-green excellent, transitions.
    @Test
    fun excellentFeedbackTransitionsAndStates() {
        assertEquals("super_up", FEEDBACK_RATING_SUPER_UP)
        assertEquals(FeedbackRating.SuperUp, FeedbackRating.fromWire(" super_up "))
        assertEquals(FeedbackUpState.Good, feedbackButtonStates("up").upState)
        assertEquals(FeedbackUpState.Excellent, feedbackButtonStates("super_up").upState)
        assertTrue(feedbackButtonStates("super_up").upSelected)
        assertFalse(feedbackButtonStates("super_up").downSelected)
        assertEquals(FeedbackUpState.Unselected, feedbackButtonStates("down").upState)

        // Tap unselected -> up; tap yellow -> cleared; tap dark green -> cleared.
        assertEquals("up", nextFeedbackRating(null, FeedbackRating.Up))
        assertNull(nextFeedbackRating("up", FeedbackRating.Up))
        assertNull(nextFeedbackRating("super_up", FeedbackRating.Up))
        // Tap down while yellow/dark green -> down; tap up while down -> up.
        assertEquals("down", nextFeedbackRating("up", FeedbackRating.Down))
        assertEquals("down", nextFeedbackRating("super_up", FeedbackRating.Down))
        assertEquals("up", nextFeedbackRating("down", FeedbackRating.Up))
        // Two-second hold from unselected, yellow or down -> super_up.
        assertEquals("super_up", nextFeedbackRating(null, FeedbackRating.SuperUp))
        assertEquals("super_up", nextFeedbackRating("up", FeedbackRating.SuperUp))
        assertEquals("super_up", nextFeedbackRating("down", FeedbackRating.SuperUp))
        assertEquals(
            FeedbackMutation.Write(FeedbackRating.SuperUp),
            feedbackMutation("super_up", FeedbackRating.SuperUp),
        )
    }

    // R161-4: consecutive marker images group; text/video break the group.
    @Test
    fun consecutiveImageSegmentsGroupIntoOneCarousel() {
        val segments = listOf(
            VideoSegment.Text("כתבה"),
            VideoSegment.Image(0),
            VideoSegment.Text(""),
            VideoSegment.Image(1),
            VideoSegment.Image(2),
            VideoSegment.Text("כתבה שנייה"),
            VideoSegment.Image(3),
            VideoSegment.Video(0),
            VideoSegment.Image(4),
        )
        assertEquals(
            listOf(listOf(1, 3, 4), listOf(6), listOf(8)),
            consecutiveImageSegmentGroups(segments),
        )
    }

    // R161-1/R161-5: fullscreen set for a markdown image/carousel block.
    @Test
    fun imageSetForBlockCoversArticleImages() {
        val blocks = parseMarkdown(
            "## אחת\n\n![a](https://example.com/a.jpg)\n\n" +
                "![b](https://example.com/b.jpg)\n\nטקסט\n\n" +
                "![c](https://example.com/c.jpg)",
        )
        val carouselIndex = blocks.indexOfFirst { it is Block.ImageCarousel }
        assertTrue(carouselIndex >= 0)
        val (set, start) = imageSetForBlock(blocks, carouselIndex)
        assertEquals(
            listOf(
                "a" to "https://example.com/a.jpg",
                "b" to "https://example.com/b.jpg",
                "c" to "https://example.com/c.jpg",
            ),
            set,
        )
        assertEquals(0, start)
        val singleIndex = blocks.indexOfLast { it is Block.Image }
        val (singleSet, singleStart) = imageSetForBlock(blocks, singleIndex)
        assertEquals(set, singleSet)
        assertEquals(2, singleStart)
    }

    // R161-15…R161-18: one row per article, after its media.
    @Test
    fun feedbackRowAfterImagesThenVideoAndWithoutMedia() {
        val content = "## אחת\n\nגוף אחת\n\n<!--IMG:1-->\n\n<!--IMG:2-->\n\n" +
            "<!--VIDEO:1-->\n\n## שתיים\n\nגוף שתיים"
        val layout = markdownFeedbackLayout(stripVideoMarkers(content))
        val segments = splitByVideoMarkers(content, videoCount = 1, imageCount = 2)
        val rows = feedbackRowsForSegments(content, segments, layout)
        assertEquals(2, rows.size)
        // First row after the video segment, before the second article.
        assertTrue(segments[rows[0].segmentIndex] is VideoSegment.Video)
        assertEquals(-1, rows[0].anchorBlockIndex)
        // Second article has no media: row stays in its text segment.
        assertTrue(segments[rows[1].segmentIndex] is VideoSegment.Text)
        assertTrue(rows[1].anchorBlockIndex >= 0)
    }

    @Test
    fun momRowAfterVideoLastAndAfterDetails() {
        val content = "**מקור**\n" +
            "• **ראשון:** גוף ראשון\n\n<!--VIDEO:1-->\n\n" +
            "• **שני:** גוף שני\n" +
            ":::details הרחבה\nגוף ההרחבה\n:::\n\n" +
            "• **שלישי:** גוף שלישי"
        val layout = momArticleLayout(stripVideoMarkers(content))
        val segments = splitByVideoMarkers(content, videoCount = 1, imageCount = 0)
        val rows = articleRowsForSegments(content, segments, layout)
        assertEquals(3, rows.size)
        assertEquals(listOf("bullet_0", "bullet_1", "bullet_2"), rows.map { it.article.itemKey })
        // Video is the last thing of the first article: row below it.
        assertTrue(segments[rows[0].segmentIndex] is VideoSegment.Video)
        assertEquals(-1, rows[0].anchorBlockIndex)
        // Second row below its expansion, open or closed.
        val secondSegment = segments[rows[1].segmentIndex] as VideoSegment.Text
        assertTrue(
            parseMarkdown(secondSegment.markdown)[rows[1].anchorBlockIndex] is Block.Details,
        )
    }

    // R161-19…R161-21: «לאמא, פתוח» storage and cancel/upgrade rules.
    @Test
    fun momExpandedPickMutationAndFields() {
        assertEquals(MomPickMutation.WritePending(false), momPickMutation(null))
        assertEquals(
            MomPickMutation.WritePending(true),
            momPickMutation(null, expanded = true),
        )
        // Holding on a pending normal pick upgrades it, never cancels.
        assertEquals(
            MomPickMutation.WritePending(true),
            momPickMutation("pending", expanded = true),
        )
        // A normal tap cancels both marks; sent stays inactive.
        assertEquals(MomPickMutation.Delete, momPickMutation("pending+expanded"))
        assertEquals(MomPickMutation.Delete, momPickMutation("pending"))
        assertEquals(
            MomPickMutation.AlreadySent,
            momPickMutation("sent+expanded", expanded = true),
        )
        assertEquals("pending+expanded", nextMomPickStatus(null, expanded = true))
        assertEquals("pending+expanded", nextMomPickStatus("pending", expanded = true))
        assertNull(nextMomPickStatus("pending+expanded"))
        assertTrue(momPickExpandedFromState("sent+expanded"))
        assertFalse(momPickExpandedFromState("sent"))
        assertFalse(momPickExpandedFromState(null))

        val statuses = momPickStatusesFromDocs(
            listOf(
                MomPickDoc("m1", "bullet_0", "pending", expanded = true),
                MomPickDoc("m1", "bullet_1", "pending"),
                MomPickDoc("m2", "msg", "sent", expanded = true),
            ),
        )
        assertEquals("pending+expanded", statuses["m1|bullet_0"])
        assertEquals("pending", statuses["m1|bullet_1"])
        assertEquals("sent+expanded", statuses["m2|msg"])
    }

    @Test
    fun momPickWriteFieldsStoreExpandedBoolean() {
        val article = momArticleLayout(
            "**מקור**\n• **ראשון:** גוף\n• **שני:** גוף שני",
        ).articles.first()
        fun fields(expanded: Boolean) = momPickWriteFields(
            owner = "gal",
            email = "energy2@gmail.com",
            botId = "koreh",
            botName = "קורא",
            messageId = "m1",
            article = article,
            media = emptyList(),
            publishedAtMillis = 1_700_000_000_000L,
            expanded = expanded,
        )
        assertEquals(true, fields(true)["expanded"])
        assertEquals(false, fields(false)["expanded"])
        assertEquals("pending", fields(true)["status"])
    }

    // R161-22/R161-23: delivered expanded marker opens only its article.
    @Test
    fun expandedMarkerOpensNextDetailsOnlyAndIsNotRendered() {
        val content = "## אחת\n\nגוף\n\n<!--BB-EXPANDED-OPEN-->\n" +
            ":::details הרחבה\nמוסתר\n:::\n\n## שתיים\n\nגוף\n\n" +
            ":::details הרחבה\nמוסתר גם\n:::"
        assertEquals(setOf(0), initiallyOpenDetailsIndexes(content))
        val blocks = parseMarkdown(content)
        assertEquals(2, blocks.filterIsInstance<Block.Details>().size)
        assertFalse(blocks.toString().contains("BB-EXPANDED-OPEN"))
        assertTrue(extendedBodyStartsOpen("גוף", "<!--BB-EXPANDED-OPEN-->\nהרחבה"))
        assertTrue(extendedBodyStartsOpen("<!--BB-EXPANDED-OPEN-->\nגוף", "הרחבה"))
        assertFalse(extendedBodyStartsOpen("גוף", "הרחבה"))
        assertFalse(extendedBodyStartsOpen(content, "הרחבה"))
    }

    // R161-28/R161-29: version and drawer footer.
    @Test
    fun version116AndDrawerFooter() {
        val gradle = repoFile("app/build.gradle.kts")
        assertTrue(gradle.contains("versionCode = 30"))
        assertTrue(gradle.contains("versionName = \"1.1.6\""))
        assertTrue(gradle.contains("keystore.properties"))
        val drawer = mainSource("com/galmerom/botbekalut/ui/DrawerSheet.kt")
        assertTrue(drawer.contains("גרסה"))
        assertTrue(drawer.contains("VERSION_NAME"))
    }

    private fun mainSource(relative: String): String {
        val candidates = listOf(
            Paths.get("src/main/java", relative),
            Paths.get("app/src/main/java", relative),
        )
        val path: Path = candidates.first { Files.isRegularFile(it) }
        return path.readText()
    }

    private fun repoFile(relative: String): String {
        val candidates = listOf(
            Paths.get(relative),
            Paths.get("..", relative),
        )
        val path: Path = candidates.first { Files.isRegularFile(it) }
        return path.readText()
    }
}
