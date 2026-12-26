package com.galmerom.botbekalut.domain

/**
 * Pixel-based feed scrollbar math. Item heights are measured as items are shown; items never seen yet are
 * estimated with the average measured height, so long messages take their real share of the bar.
 */
class FeedHeights {
    private val heights = HashMap<Int, Int>()

    fun record(index: Int, height: Int) {
        if (height > 0) heights[index] = height
    }

    private var total = -1

    /** Forgets measured heights when the number of feed items changes (messages added, removed, or cleared). */
    fun syncTotal(totalItems: Int) {
        if (totalItems != total) {
            heights.clear()
            total = totalItems
        }
    }

    private fun average(): Float =
        if (heights.isEmpty()) 0f else heights.values.sum().toFloat() / heights.size

    fun heightOf(index: Int): Float = heights[index]?.toFloat() ?: average()

    /** Total height of items [0, endExclusive). */
    fun sumBefore(endExclusive: Int): Float {
        var sum = 0f
        for (i in 0 until endExclusive) sum += heightOf(i)
        return sum
    }

    /** Content height of all [totalItems] items plus the trailing padding. */
    fun contentHeight(totalItems: Int, afterPaddingPx: Int): Float = sumBefore(totalItems) + afterPaddingPx

    /** The item and pixel offset inside it that sit at [targetPx] from the top of the content. */
    fun locate(targetPx: Float, totalItems: Int): FeedScrollTarget {
        if (totalItems <= 0) return FeedScrollTarget(0, 0)
        var cumulative = 0f
        for (i in 0 until totalItems) {
            val h = heightOf(i)
            if (cumulative + h > targetPx) return FeedScrollTarget(i, (targetPx - cumulative).coerceAtLeast(0f).toInt())
            cumulative += h
        }
        return FeedScrollTarget(totalItems - 1, 0)
    }
}

data class FeedScrollTarget(val index: Int, val offsetPx: Int)

/** Position from 0 (top) to 1 (end), from pixels scrolled and the maximum scroll. */
fun feedScrollProgress(
    scrolledPx: Float,
    contentPx: Float,
    viewportPx: Float,
    atTop: Boolean,
    atBottom: Boolean,
): Float {
    if (atBottom) return 1f
    if (atTop) return 0f
    val range = contentPx - viewportPx
    if (range <= 0f) return 0f
    return (scrolledPx / range).coerceIn(0f, 1f)
}

/** Whether the feed thumb should sit at the very top (oldest / first row fully visible). */
fun feedScrollbarAtTop(
    firstVisibleItemIndex: Int,
    firstVisibleItemScrollOffset: Int,
    canScrollBackward: Boolean,
): Boolean =
    (firstVisibleItemIndex == 0 && firstVisibleItemScrollOffset == 0) || !canScrollBackward

fun feedScrollbarAtBottom(canScrollForward: Boolean): Boolean = !canScrollForward

/** Thumb length in px: proportional to viewport/content height, never shorter than [minPx] or longer than the track. */
fun feedThumbLength(viewportPx: Float, contentPx: Float, trackPx: Float, minPx: Float): Float {
    if (contentPx <= 0f || trackPx <= 0f) return 0f
    val proportional = trackPx * (viewportPx / contentPx).coerceIn(0f, 1f)
    return proportional.coerceIn(minOf(minPx, trackPx), trackPx)
}

/**
 * Scroll percentage label for the always-visible bubble next to the feed scrollbar.
 * Progress is clamped to 0..1 (NaN counts as the top) and rounded to the nearest
 * whole percent, halves rounding up.
 */
fun scrollPercentLabel(progress: Float): String {
    val clamped = if (progress.isNaN()) 0f else progress.coerceIn(0f, 1f)
    return "${kotlin.math.round(clamped * 100f).toInt()}%"
}

/** The percent bubble is shown exactly when the scrollbar itself is: only if the feed can scroll. */
fun scrollPercentVisible(canScroll: Boolean): Boolean = canScroll

/**
 * Top offset (px) of the percent bubble: just above the thumb, or just below it
 * when there is no room above (near 0%). The result is clamped inside the track
 * so the bubble is never clipped off-screen.
 */
fun scrollPercentBubbleY(
    thumbTopPx: Float,
    thumbBottomPx: Float,
    bubbleHeightPx: Float,
    gapPx: Float,
    padPx: Float,
    heightPx: Float,
): Float {
    val preferred = thumbTopPx - bubbleHeightPx - gapPx
    val y = if (preferred < padPx) thumbBottomPx + gapPx else preferred
    return y.coerceIn(padPx, (heightPx - padPx - bubbleHeightPx).coerceAtLeast(padPx))
}
