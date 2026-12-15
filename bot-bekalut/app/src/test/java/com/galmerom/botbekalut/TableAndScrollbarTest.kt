package com.galmerom.botbekalut

import com.galmerom.botbekalut.domain.FeedHeights
import com.galmerom.botbekalut.domain.feedScrollProgress
import com.galmerom.botbekalut.domain.feedScrollbarAtBottom
import com.galmerom.botbekalut.domain.feedScrollbarAtTop
import com.galmerom.botbekalut.domain.feedThumbLength
import com.galmerom.botbekalut.domain.tableColumnWidth
import com.galmerom.botbekalut.domain.tableIsRtl
import com.galmerom.botbekalut.domain.tableRowHeightPx
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TableAndScrollbarTest {
    @Test
    fun columnWidthIsClamped() {
        assertEquals(48f, tableColumnWidth(contentWidthDp = 5f, maxDp = 320f), 0.001f)
        assertEquals(100f + 18f, tableColumnWidth(contentWidthDp = 100f, maxDp = 320f), 0.001f)
        assertEquals(260f, tableColumnWidth(contentWidthDp = 900f, maxDp = 260f), 0.001f)
    }

    @Test
    fun rowHeightIsTallestCellPlusPadding() {
        assertEquals(40, tableRowHeightPx(listOf(10, 24, 8), verticalPaddingPx = 16))
        assertEquals(16, tableRowHeightPx(emptyList(), verticalPaddingPx = 16))
        assertEquals(24, tableRowHeightPx(listOf(24), verticalPaddingPx = 0))
    }

    @Test
    fun colorMarkersDoNotFlipHebrewTableDirection() {
        val rows = listOf(
            listOf("{red}מניה{/red}", "{blue}מחיר{/blue}"),
            listOf("{green}טסלה{/green}", "240"),
        )
        assertTrue(tableIsRtl(rows))
    }

    @Test
    fun hebrewTableIsRtl() {
        val rows = listOf(
            listOf("מניה", "מחיר", "שינוי"),
            listOf("AAPL", "190.5", "+1.2%"),
            listOf("טסלה", "240", "-0.4%"),
        )
        assertTrue(tableIsRtl(rows))
    }

    @Test
    fun englishAndNumberTablesAreLtr() {
        assertFalse(tableIsRtl(listOf(listOf("Ticker", "Price"), listOf("AAPL", "190.5"))))
        assertFalse(tableIsRtl(listOf(listOf("1", "2"), listOf("3", "4"))))
        assertFalse(tableIsRtl(emptyList()))
    }

    @Test
    fun rtlComesFromHeaderRowNotBodyTickers() {
        val hebrewHeadersEnglishTickers = listOf(
            listOf("נייר", "מחיר", "שינוי"),
            listOf("TSLA", "363", "+4.0%"),
        )
        assertTrue(tableIsRtl(hebrewHeadersEnglishTickers))
        val englishHeaderHebrewBody = listOf(
            listOf("Ticker", "Price"),
            listOf("נייר", "מחיר"),
        )
        assertFalse(tableIsRtl(englishHeaderHebrewBody))
    }

    @Test
    fun progressFollowsPixelsNotItemCount() {
        // Two long messages of 3000px each, viewport 1000px: scrolling 500px into the first one moves the bar.
        assertEquals(0.1f, feedScrollProgress(500f, 6000f, 1000f, atTop = false, atBottom = false), 0.001f)
        assertEquals(0f, feedScrollProgress(500f, 6000f, 1000f, atTop = true, atBottom = false), 0.001f)
        assertEquals(1f, feedScrollProgress(100f, 6000f, 1000f, atTop = false, atBottom = true), 0.001f)
    }

    @Test
    fun scrollbarTopAndBottomAnchors() {
        assertTrue(feedScrollbarAtTop(0, 0, canScrollBackward = true))
        assertTrue(feedScrollbarAtTop(0, 0, canScrollBackward = false))
        assertFalse(feedScrollbarAtTop(2, 0, canScrollBackward = true))
        assertTrue(feedScrollbarAtBottom(canScrollForward = false))
        assertFalse(feedScrollbarAtBottom(canScrollForward = true))
        assertEquals(0f, feedScrollProgress(900f, 2000f, 1000f, atTop = true, atBottom = false), 0.001f)
        assertEquals(0f, feedScrollProgress(0f, 500f, 1000f, atTop = false, atBottom = false), 0.001f)
    }

    @Test
    fun thumbLengthIsProportionalToViewport() {
        assertEquals(250f, feedThumbLength(1000f, 4000f, 1000f, 40f), 0.001f)
        assertEquals(40f, feedThumbLength(1000f, 100000f, 1000f, 40f), 0.001f)
        assertEquals(1000f, feedThumbLength(1000f, 800f, 1000f, 40f), 0.001f)
    }

    @Test
    fun heightsLocatePixelTargets() {
        val heights = FeedHeights()
        heights.syncTotal(3)
        heights.record(0, 100)
        heights.record(1, 3000)
        // Item 2 unmeasured: estimated with the average (1550).
        assertEquals(4650f, heights.contentHeight(3, 0), 0.001f)
        val target = heights.locate(1100f, 3)
        assertEquals(1, target.index)
        assertEquals(1000, target.offsetPx)
        assertEquals(100f, heights.sumBefore(1), 0.001f)
        heights.syncTotal(4)
        assertEquals(0f, heights.contentHeight(4, 0), 0.001f)
    }
}
