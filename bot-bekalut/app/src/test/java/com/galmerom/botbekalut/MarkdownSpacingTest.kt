package com.galmerom.botbekalut

import com.galmerom.botbekalut.domain.MARKDOWN_BLOCK_SPACING_DP
import com.galmerom.botbekalut.domain.blankLinesBeforeEachBlock
import com.galmerom.botbekalut.domain.markdownBlockTopSpacingDp
import com.galmerom.botbekalut.domain.markdownGapSpacingDp
import com.galmerom.botbekalut.domain.parseMarkdown
import com.galmerom.botbekalut.fixtures.ANALYST_MORNING_SAMPLE_MARKDOWN
import org.junit.Assert.assertEquals
import org.junit.Test

class MarkdownSpacingTest {
    @Test
    fun gapSpacingDpByBlankLineCount() {
        assertEquals(12, markdownGapSpacingDp(0))
        assertEquals(12, markdownGapSpacingDp(1))
        assertEquals(24, markdownGapSpacingDp(2))
        assertEquals(36, markdownGapSpacingDp(3))
        assertEquals(48, markdownGapSpacingDp(5))
        assertEquals(48, markdownGapSpacingDp(99))
    }

    @Test
    fun leadingAndTrailingBlankLinesAddNoTopSpacing() {
        val gaps = blankLinesBeforeEachBlock("\n\nשורה\n\n\nבין\n")
        assertEquals(0, markdownBlockTopSpacingDp(0, gaps))
        val blocks = parseMarkdown("\n\nשורה\n\n\nבין\n")
        assertEquals(blocks.size, gaps.size)
    }

    @Test
    fun blockSpacingMatchesParser() {
        val source = "אחד\n\nשניים\n\n\nשלושה\n\n\n\nארבעה\n\n\n\n\n\nחמש"
        val gaps = blankLinesBeforeEachBlock(source)
        val blocks = parseMarkdown(source)
        assertEquals(blocks.size, gaps.size)
        assertEquals(0, markdownBlockTopSpacingDp(0, gaps))
        assertEquals(12, markdownBlockTopSpacingDp(1, gaps))
        assertEquals(24, markdownBlockTopSpacingDp(2, gaps))
        assertEquals(36, markdownBlockTopSpacingDp(3, gaps))
        assertEquals(48, markdownBlockTopSpacingDp(4, gaps))
    }

    @Test
    fun analystSampleGapCountUnchanged() {
        val gaps = blankLinesBeforeEachBlock(ANALYST_MORNING_SAMPLE_MARKDOWN)
        val blocks = parseMarkdown(ANALYST_MORNING_SAMPLE_MARKDOWN)
        assertEquals(blocks.size, gaps.size)
        assertEquals(MARKDOWN_BLOCK_SPACING_DP, markdownBlockTopSpacingDp(1, gaps))
    }
}