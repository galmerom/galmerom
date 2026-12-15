package com.galmerom.botbekalut.domain

/** Horizontal padding of one table cell, both sides together (8dp each), plus a little slack against rounding. */
const val TableCellPaddingDp = 18f
const val TableMinColumnDp = 48f

/** Row height in pixels: the tallest wrapped cell, plus the vertical padding of the row. */
fun tableRowHeightPx(cellContentHeightsPx: List<Int>, verticalPaddingPx: Int): Int {
    val content = cellContentHeightsPx.maxOrNull() ?: 0
    return content + verticalPaddingPx.coerceAtLeast(0)
}

/** One shared column width in dp: the widest cell text plus padding, kept between the minimum and [maxDp]. */
fun tableColumnWidth(
    contentWidthDp: Float,
    maxDp: Float,
    paddingDp: Float = TableCellPaddingDp,
    minDp: Float = TableMinColumnDp,
): Float = (contentWidthDp + paddingDp).coerceIn(minDp, maxOf(minDp, maxDp))

private fun containsHebrewOrArabicLetter(text: String): Boolean =
    text.any { char ->
        val block = Character.UnicodeBlock.of(char)
        block == Character.UnicodeBlock.HEBREW || block == Character.UnicodeBlock.ARABIC
    }

/**
 * True when the header row contains Hebrew or Arabic, so the table is laid out right-to-left
 * (first column on the right, horizontal scroll starting at the right).
 * Body cells with English tickers do not change this.
 */
fun tableIsRtl(rows: List<List<String>>): Boolean {
    val header = rows.firstOrNull() ?: return false
    return header.any { cell ->
        val visible = inlineDirectionSource(parseInlines(cell)).ifBlank { cell }
        containsHebrewOrArabicLetter(visible)
    }
}
