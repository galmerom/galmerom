package com.galmerom.botbekalut

import com.galmerom.botbekalut.domain.BIDI_LRI
import com.galmerom.botbekalut.domain.BIDI_PDI
import com.galmerom.botbekalut.domain.Block
import com.galmerom.botbekalut.domain.Inline
import com.galmerom.botbekalut.domain.MARKDOWN_BLOCK_SPACING_DP
import com.galmerom.botbekalut.domain.MarkerColor
import com.galmerom.botbekalut.domain.countBidiIsolatePairs
import com.galmerom.botbekalut.domain.inlineDirectionSource
import com.galmerom.botbekalut.domain.ltrIsolate
import com.galmerom.botbekalut.domain.parseInlines
import com.galmerom.botbekalut.domain.parseMarkdown
import com.galmerom.botbekalut.domain.tableIsRtl
import com.galmerom.botbekalut.domain.wrapEmbeddedLtrRuns
import com.galmerom.botbekalut.fixtures.ANALYST_MORNING_SAMPLE_MARKDOWN
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AnalystRenderTest {
    @Test
    fun fixtureParsesHeadingsTableQuoteAndRules() {
        val blocks = parseMarkdown(ANALYST_MORNING_SAMPLE_MARKDOWN)
        assertTrue(blocks.any { it is Block.Heading })
        assertTrue(blocks.any { it is Block.BulletList })
        assertTrue(blocks.any { it is Block.Quote })
        assertTrue(blocks.filterIsInstance<Block.Table>().single().rows.first().contains("נייר"))
        assertTrue(blocks.any { it is Block.Rule })
    }

    @Test
    fun watchlistTableWithHebrewHeadersAndEnglishTickersIsRtl() {
        val table = parseMarkdown(ANALYST_MORNING_SAMPLE_MARKDOWN).filterIsInstance<Block.Table>().single()
        assertTrue(tableIsRtl(table.rows))
        assertEquals("TSLA", table.rows[1][0])
        assertTrue(table.rows[1][2].contains("4.0"))
    }

    @Test
    fun preIsolatedPercentInColorMarkerIsNotDoubleWrapped() {
        val isolated = "${BIDI_LRI}+1.3%${BIDI_PDI}"
        assertEquals(isolated, ltrIsolate(isolated))
        val wrapped = wrapEmbeddedLtrRuns("עלה $isolated לכ")
        assertEquals(1, countBidiIsolatePairs(wrapped))
        assertTrue(wrapped.contains(isolated))
    }

    @Test
    fun embeddedPercentsAndDollarsReceiveIsolates() {
        val kospiLine =
            "מדד KOSDAQ עלה כ-+3.7%."
        val withPercents = wrapEmbeddedLtrRuns(kospiLine)
        assertTrue(withPercents.contains("כ-${ltrIsolate("+3.7%")}"))
        val chips =
            "עסקה בהיקף ${'$'}16.5 מיליארד."
        val withDollar = wrapEmbeddedLtrRuns(chips)
        assertTrue(withDollar.contains(ltrIsolate("${'$'}16.5")))
    }

    @Test
    fun greenSentimentMarkerParsesFromFixtureBullet() {
        val list = parseMarkdown(ANALYST_MORNING_SAMPLE_MARKDOWN).filterIsInstance<Block.BulletList>().first()
        val firstItem = inlineDirectionSource(list.items.first().inlines)
        val green = parseInlines("{ירוק}חיובי{/ירוק}").filterIsInstance<Inline.Style>().single()
        assertEquals(MarkerColor.Green, green.color)
        assertTrue(firstItem.contains("KOSPI") || firstItem.contains("המדדים"))
    }

    @Test
    fun markdownBlockSpacingIsTwelveDp() {
        assertEquals(12, MARKDOWN_BLOCK_SPACING_DP)
    }
}