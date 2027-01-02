package com.galmerom.botbekalut.domain

/**
 * Image grouping for the feed carousel and the fullscreen pager (1.1.6,
 * R161-1…R161-5). Pure so the grouping rules are unit-testable.
 */

/** One fullscreen/feed image: alt text to URL, as in [Block.ImageCarousel]. */
typealias ArticleImage = Pair<String, String>

/**
 * Groups of consecutive image segments in a split message. Image
 * segments separated only by blank text form one group (one carousel);
 * a video segment or real text between images breaks the group, so
 * images of different articles are never grouped together. Returns, per
 * group, the segment indexes of its images in reading order.
 */
fun consecutiveImageSegmentGroups(segments: List<VideoSegment>): List<List<Int>> {
    val groups = mutableListOf<List<Int>>()
    var current = mutableListOf<Int>()
    fun flush() {
        if (current.isNotEmpty()) {
            groups += current
            current = mutableListOf()
        }
    }
    segments.forEachIndexed { index, segment ->
        when (segment) {
            is VideoSegment.Image -> current += index
            is VideoSegment.Text -> if (segment.markdown.isNotBlank()) flush()
            is VideoSegment.Video -> flush()
        }
    }
    flush()
    return groups
}

/**
 * The fullscreen image set for the image block at [blockIndex] in a
 * parsed markdown segment, with the tapped image's index in the set.
 * The set is the images of the same article: the news item containing
 * the block when the segment splits into items, otherwise every image
 * of the segment. A carousel block contributes all of its images.
 */
fun imageSetForBlock(
    blocks: List<Block>,
    blockIndex: Int,
): Pair<List<ArticleImage>, Int> {
    val tapped = blocks.getOrNull(blockIndex)
    val tappedImages: List<ArticleImage> = when (tapped) {
        is Block.Image -> listOf(tapped.alt to tapped.url)
        is Block.ImageCarousel -> tapped.images
        else -> return emptyList<ArticleImage>() to 0
    }
    val items = splitNewsItems(blocks)
    val item = items.firstOrNull { blockIndex in it }
    val range = if (item != null && items.size >= 2) {
        item.startBlockIndex until item.endBlockIndex
    } else {
        blocks.indices
    }
    val images = mutableListOf<ArticleImage>()
    var tappedStart = 0
    for (index in range) {
        when (val block = blocks[index]) {
            is Block.Image -> {
                if (index == blockIndex) tappedStart = images.size
                images += block.alt to block.url
            }
            is Block.ImageCarousel -> {
                if (index == blockIndex) tappedStart = images.size
                images += block.images
            }
            else -> Unit
        }
    }
    if (images.isEmpty()) return tappedImages to 0
    return images to tappedStart.coerceIn(0, images.lastIndex)
}
