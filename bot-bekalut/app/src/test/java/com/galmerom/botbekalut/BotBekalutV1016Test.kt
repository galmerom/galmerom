package com.galmerom.botbekalut

import com.galmerom.botbekalut.domain.Block
import com.galmerom.botbekalut.domain.Inline
import com.galmerom.botbekalut.domain.blocksToPlain
import com.galmerom.botbekalut.domain.headingAnchors
import com.galmerom.botbekalut.domain.inlineDirectionSource
import com.galmerom.botbekalut.domain.inlineVideoFrameRatio
import com.galmerom.botbekalut.domain.inlinesToPlain
import com.galmerom.botbekalut.domain.MomArticleLayoutKind
import com.galmerom.botbekalut.domain.momArticleLayout
import com.galmerom.botbekalut.domain.newsItemPlainText
import com.galmerom.botbekalut.domain.parseInlines
import com.galmerom.botbekalut.domain.parseMarkdown
import com.galmerom.botbekalut.domain.scrollPercentLabel
import com.galmerom.botbekalut.domain.scrollPercentVisible
import com.galmerom.botbekalut.domain.snippetWithLinks
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.Paths
import kotlin.io.path.readText

/**
 * 1.0.16: inline vertical video frame, always-visible scroll percent bubble,
 * and `[[term|definition]]` glossary terms with a definition popup.
 */
class BotBekalutV1016Test {

    // Item 1: inline video frame ratio

    @Test
    fun landscapeAndSquareVideosKeepSixteenNineFrame() {
        assertEquals(16f / 9f, inlineVideoFrameRatio(1920, 1080, 1.4f), 0.001f)
        assertEquals(16f / 9f, inlineVideoFrameRatio(1080, 1080, 1.4f), 0.001f)
        assertEquals(16f / 9f, inlineVideoFrameRatio(2560, 1080, 1.4f), 0.001f)
    }

    @Test
    fun portraitVideoGetsTallerFrameRespectingHeightCap() {
        // 9:16 portrait, cap height = 1.4 x width: frame ratio is capped at 1/1.4.
        val capped = inlineVideoFrameRatio(1080, 1920, 1.4f)
        assertTrue(capped < 1f)
        assertEquals(1f / 1.4f, capped, 0.001f)
        // With a generous cap the frame matches the video ratio exactly.
        assertEquals(1080f / 1920f, inlineVideoFrameRatio(1080, 1920, 3f), 0.001f)
    }

    @Test
    fun portraitThreeFourGetsItsOwnRatio() {
        assertEquals(0.75f, inlineVideoFrameRatio(900, 1200, 1.4f), 0.001f)
    }

    @Test
    fun unknownVideoSizeFallsBackToSixteenNine() {
        assertEquals(16f / 9f, inlineVideoFrameRatio(0, 0, 1.4f), 0.001f)
        assertEquals(16f / 9f, inlineVideoFrameRatio(1080, 0, 1.4f), 0.001f)
        assertEquals(16f / 9f, inlineVideoFrameRatio(-1, 1920, 1.4f), 0.001f)
    }

    @Test
    fun rotationAndPixelRatioAreAccountedFor() {
        // Stored landscape but rotated 90 degrees: displayed portrait.
        assertEquals(
            1f / 1.4f,
            inlineVideoFrameRatio(1920, 1080, 1.4f, rotationDegrees = 90),
            0.001f,
        )
        // Anamorphic pixels widen the picture back to landscape.
        assertEquals(
            16f / 9f,
            inlineVideoFrameRatio(720, 1080, 1.4f, pixelWidthHeightRatio = 2f),
            0.001f,
        )
    }

    @Test
    fun playerLayoutFitsAndPlayingBoxClipsOnBlack() {
        val layout = mainFile("src/main/res/layout/player_texture.xml")
        assertTrue(layout.contains("app:resize_mode=\"fit\""))
        assertFalse(layout.contains("app:resize_mode=\"zoom\""))
        val inlineVideo = mainSource("com/galmerom/botbekalut/ui/InlineVideo.kt")
        assertTrue(inlineVideo.contains(".clip(MaterialTheme.shapes.medium)"))
        assertTrue(inlineVideo.contains(".clipToBounds()"))
        assertTrue(inlineVideo.contains(".background(Color.Black)"))
        // 1.1.1 (V1-1): no inline player view to clip; tap opens fullscreen.
        assertTrue(inlineVideo.contains("videoLauncher.launch(video.url, knownVideoCard = true)"))
        assertTrue(inlineVideo.contains("onFullscreen(playbackKey, created)"))
        assertTrue(inlineVideo.contains("onVideoSizeChanged"))
        assertTrue(inlineVideo.contains("inlineVideoFrameRatio"))
    }

    // Item 2: scroll percent bubble

    @Test
    fun scrollPercentLabelRoundsToNearestWholePercent() {
        assertEquals("0%", scrollPercentLabel(0f))
        assertEquals("100%", scrollPercentLabel(1f))
        assertEquals("50%", scrollPercentLabel(0.5f))
        // Rounded to the nearest whole percent, halves up.
        assertEquals("46%", scrollPercentLabel(0.456f))
        assertEquals("45%", scrollPercentLabel(0.454f))
    }

    @Test
    fun scrollPercentLabelClampsOutOfRangeAndNaN() {
        assertEquals("0%", scrollPercentLabel(-0.5f))
        assertEquals("100%", scrollPercentLabel(1.5f))
        assertEquals("0%", scrollPercentLabel(Float.NaN))
    }

    @Test
    fun scrollPercentBubbleHiddenWhenFeedCannotScroll() {
        assertFalse(scrollPercentVisible(canScroll = false))
        assertTrue(scrollPercentVisible(canScroll = true))
        val scrollbar = mainSource("com/galmerom/botbekalut/ui/FeedScrollbar.kt")
        assertTrue(scrollbar.contains("scrollPercentLabel(bubbleProgress)"))
        assertTrue(scrollbar.contains("scrollPercentVisible"))
    }

    // Item 3: glossary terms

    private fun glossaryOf(inlines: List<Inline>): Inline.Glossary =
        inlines.filterIsInstance<Inline.Glossary>().single()

    @Test
    fun glossaryTermParsesAndPlainTextKeepsOnlyTerm() {
        val inlines = parseInlines("טקסט [[מונח|הגדרה קצרה]] סוף")
        val glossary = glossaryOf(inlines)
        assertEquals("מונח", inlinesToPlain(glossary.term))
        assertEquals("הגדרה קצרה", glossary.definition)
        assertEquals("טקסט מונח סוף", inlinesToPlain(inlines))
    }

    @Test
    fun glossaryDefinitionMayContainParenthesesAndSingleBracket() {
        val inlines = parseInlines("[[קודק|דוחס אודיו (למשל Opus) למספרים [קטנים] מאוד]] אחרי")
        val glossary = glossaryOf(inlines)
        assertEquals("דוחס אודיו (למשל Opus) למספרים [קטנים] מאוד", glossary.definition)
        assertEquals("קודק אחרי", inlinesToPlain(inlines))
    }

    @Test
    fun glossarySplitsOnFirstPipeOnly() {
        val glossary = glossaryOf(parseInlines("[[מונח|חלק ראשון|חלק שני]]"))
        assertEquals("מונח", inlinesToPlain(glossary.term))
        assertEquals("חלק ראשון|חלק שני", glossary.definition)
    }

    @Test
    fun glossaryInsideBoldAndListItems() {
        val bold = parseInlines("**חשוב [[מונח|הגדרה]] כאן**")
        val style = bold.filterIsInstance<Inline.Style>().single()
        assertEquals("הגדרה", glossaryOf(style.children).definition)
        assertEquals("חשוב מונח כאן", inlinesToPlain(bold))

        val blocks = parseMarkdown("- פריט [[א|הגדרת א]]\n  - תת [[ב|הגדרת ב]]")
        val items = blocks.filterIsInstance<Block.BulletList>().flatMap { it.items }
        assertEquals(2, items.size)
        assertEquals("הגדרת א", glossaryOf(items[0].inlines).definition)
        assertEquals("הגדרת ב", glossaryOf(items[1].inlines).definition)
        val plain = blocksToPlain(blocks)
        assertTrue(plain.contains("פריט א"))
        assertFalse(plain.contains("הגדרת"))
        assertFalse(plain.contains("[["))
    }

    @Test
    fun glossaryInHeadingQuoteCalloutDetailsAndTableCell() {
        val heading = parseMarkdown("## כותרת [[מונח|הגדרה]]")
        assertEquals(
            listOf("כותרת-מונח" to "כותרת מונח"),
            headingAnchors(heading),
        )
        val quote = parseMarkdown("> ציטוט [[מונח|הגדרה]]")
        assertEquals("ציטוט מונח", blocksToPlain(quote).trim())
        val details = parseMarkdown(":::details הרחבה\nגוף עם [[מונח|הגדרה סודית]] כאן\n:::")
        val detailsPlain = blocksToPlain(details)
        assertTrue(detailsPlain.contains("גוף עם מונח כאן"))
        assertFalse(detailsPlain.contains("הגדרה סודית"))
        val table = parseMarkdown("| שם | ערך |\n| --- | --- |\n| [[מונח|הגדרה]] | 5 |")
        val tablePlain = blocksToPlain(table)
        assertTrue(tablePlain.contains("מונח"))
        assertFalse(tablePlain.contains("[["))
        assertFalse(tablePlain.contains("הגדרה"))
    }

    @Test
    fun regularLinksAndMalformedGlossaryStayLiteral() {
        val linked = parseInlines("[לפוסט](https://example.com/a) [[x]]")
        assertEquals(1, linked.filterIsInstance<Inline.Link>().size)
        assertTrue(linked.none { it is Inline.Glossary })
        assertEquals("לפוסט (https://example.com/a) [[x]]", inlinesToPlain(linked))

        assertEquals("[[מונח]]", inlinesToPlain(parseInlines("[[מונח]]")))
        assertEquals("[[מונח|הגדרה", inlinesToPlain(parseInlines("[[מונח|הגדרה")))
        assertEquals("[[|הגדרה]]", inlinesToPlain(parseInlines("[[|הגדרה]]")))
        assertEquals("[[מונח|]]", inlinesToPlain(parseInlines("[[מונח|]]")))
        assertEquals("[[מונח|  ]]", inlinesToPlain(parseInlines("[[מונח|  ]]")))
        assertEquals("[טקסט]", inlinesToPlain(parseInlines("[טקסט]")))
    }

    @Test
    fun glossaryInsideInlineCodeAndEscapedStaysLiteral() {
        val code = parseInlines("קוד `[[מונח|הגדרה]]` סוף")
        assertTrue(code.none { it is Inline.Glossary })
        assertEquals("קוד [[מונח|הגדרה]] סוף", inlinesToPlain(code))
        val escaped = parseInlines("\\[\\[מונח|הגדרה]]")
        assertTrue(escaped.none { it is Inline.Glossary })
        assertEquals("[[מונח|הגדרה]]", inlinesToPlain(escaped))
    }

    @Test
    fun glossaryPlainTextEverywhereKeepsOnlyTerm() {
        val source = "**כותרת:** גוף עם [[מונח|הגדרה סודית]] ו[קישור](https://example.com)"
        val blocks = parseMarkdown(source)
        val newsPlain = newsItemPlainText(blocks, includeLinkUrls = true)
        assertTrue(newsPlain.contains("גוף עם מונח"))
        assertFalse(newsPlain.contains("הגדרה סודית"))
        assertFalse(newsPlain.contains("[["))
        assertEquals(
            "גוף עם מונח",
            snippetWithLinks(source, "גוף עם מונח"),
        )
        assertEquals(
            "מונח",
            inlineDirectionSource(parseInlines("[[מונח|definition]]")),
        )
    }

    @Test
    fun suppliedSamplesParseAsBefore() {
        val msg = sampleText("msg_1530_2.md")
        val msgBlocks = parseMarkdown(msg)
        // The samples write articles as `•` paragraph lines, not `- ` lists,
        // so there are no Block.BulletList blocks; the top-level `•`
        // articles are the bullet-digest articles.
        val msgLayout = momArticleLayout(msg)
        assertEquals(MomArticleLayoutKind.BulletDigest, msgLayout.kind)
        assertEquals(4, msgLayout.articles.size)
        val msgPlain = blocksToPlain(msgBlocks)
        assertTrue(msgPlain.contains("לבנון"))
        assertTrue(msgPlain.contains("https://t.me/b3976a/27473"))
        assertFalse(msgPlain.contains("[["))
        assertTrue(msgBlocks.none { it is Block.Details })

        val news = sampleText("news_1530_3.md")
        val newsBlocks = parseMarkdown(news)
        val newsLayout = momArticleLayout(news)
        assertEquals(MomArticleLayoutKind.BulletDigest, newsLayout.kind)
        assertEquals(6, newsLayout.articles.size)
        assertEquals(3, newsBlocks.filterIsInstance<Block.Details>().size)
        val newsPlain = blocksToPlain(newsBlocks)
        assertTrue(newsPlain.contains("חניה לגמלאים"))
        assertTrue(newsPlain.contains("הצעד החדש בא אחרי מבצע רחב"))
        assertFalse(newsPlain.contains("[["))
    }

    @Test
    fun versionIs1016() {
        val gradle = repoFile("app/build.gradle.kts")
        assertTrue(gradle.contains("versionCode = 27"))
        assertTrue(gradle.contains("versionName = \"1.1.3\""))
    }

    private fun sampleText(name: String): String {
        val stream = javaClass.getResourceAsStream("/samples082/$name")
        assertTrue("missing sample resource $name", stream != null)
        return stream!!.bufferedReader(Charsets.UTF_8).readText()
    }

    private fun mainSource(relative: String): String = mainFile("src/main/java/$relative")

    private fun mainFile(relative: String): String {
        val candidates = listOf(
            Paths.get(relative),
            Paths.get("app", relative),
        )
        val path: Path = candidates.first { Files.isRegularFile(it) }
        return path.readText()
    }

    private fun repoFile(relative: String): String {
        val candidates = listOf(
            Paths.get(relative),
            Paths.get("..", relative),
            Paths.get("bot-bekalut", relative),
        )
        val path: Path = candidates.first { Files.isRegularFile(it) }
        return path.readText()
    }
}
