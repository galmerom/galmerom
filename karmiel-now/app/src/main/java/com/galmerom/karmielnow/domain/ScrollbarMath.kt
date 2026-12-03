package com.galmerom.karmielnow.domain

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

    /** Forgets measured heights when the number of feed items changes. */
    fun syncTotal(totalItems: Int) {
        if (totalItems != total) {
            heights.clear()
            total = totalItems
        }
    }

    private fun average(): Float =
        if (heights.isEmpty()) 0f else heights.values.sum().toFloat() / heights.size

    fun heightOf(index: Int): Float = heights[index]?.toFloat() ?: average()

    fun sumBefore(endExclusive: Int): Float {
        var sum = 0f
        for (i in 0 until endExclusive) sum += heightOf(i)
        return sum
    }

    fun contentHeight(totalItems: Int, afterPaddingPx: Int): Float = sumBefore(totalItems) + afterPaddingPx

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

fun feedScrollProgress(scrolledPx: Float, contentPx: Float, viewportPx: Float, atStart: Boolean, atEnd: Boolean): Float {
    if (atEnd) return 1f
    if (atStart) return 0f
    val range = contentPx - viewportPx
    if (range <= 0f) return 0f
    return (scrolledPx / range).coerceIn(0f, 1f)
}

fun feedThumbLength(viewportPx: Float, contentPx: Float, trackPx: Float, minPx: Float): Float {
    if (contentPx <= 0f || trackPx <= 0f) return 0f
    val proportional = trackPx * (viewportPx / contentPx).coerceIn(0f, 1f)
    return proportional.coerceIn(minOf(minPx, trackPx), trackPx)
}
