package com.galmerom.botbekalut.ui

import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.gestures.scrollBy
import com.galmerom.botbekalut.domain.FeedHeights
import com.galmerom.botbekalut.domain.feedScrollProgress
import com.galmerom.botbekalut.domain.feedScrollbarAtBottom
import com.galmerom.botbekalut.domain.feedScrollbarAtTop
import com.galmerom.botbekalut.domain.feedThumbLength
import com.galmerom.botbekalut.domain.scrollPercentBubbleY
import com.galmerom.botbekalut.domain.scrollPercentLabel
import com.galmerom.botbekalut.domain.scrollPercentVisible
import kotlinx.coroutines.launch

/**
 * Thin scrollbar on the physical LEFT edge of the feed (the app is right-to-left, so the layout direction is
 * forced to LTR inside). It shows where the user is and can be dragged (or touched) to jump through the feed.
 * The touch strip is 24dp wide; the drawn track and thumb are 5dp. Hidden when the list does not scroll.
 * Place it inside the same Box as the LazyColumn; it fills that Box but only the strip takes touches.
 */
@Composable
fun FeedScrollbar(listState: LazyListState) {
    val scope = rememberCoroutineScope()
    val uiConfig = LocalUiConfig.current
    val density = LocalDensity.current
    val padPx = with(density) { 8.dp.toPx() }
    val minThumbPx = with(density) { 40.dp.toPx() }
    val barPx = with(density) { 5.dp.toPx() }
    val edgePx = with(density) { 4.dp.toPx() }
    var heightPx by remember { mutableIntStateOf(0) }
    var dragProgress by remember { mutableFloatStateOf(-1f) }
    var dragThumb by remember { mutableFloatStateOf(0f) }
    val heights = remember(listState) { FeedHeights() }
    val thumbColor = MaterialTheme.colorScheme.onSurface
    val scrollable = listState.canScrollForward || listState.canScrollBackward
    if (!scrollable && dragProgress < 0f) return

    // Remember measured heights of the items on screen (plain, non-state cache: safe to update while drawing).
    fun measure() {
        val info = listState.layoutInfo
        heights.syncTotal(info.totalItemsCount)
        info.visibleItemsInfo.forEach { heights.record(it.index, it.size) }
    }

    fun moveTo(y: Float) {
        measure()
        val info = listState.layoutInfo
        val total = info.totalItemsCount
        if (total <= 0) return
        val track = (heightPx - 2 * padPx).coerceAtLeast(1f)
        val thumb = dragThumb.coerceIn(1f, track)
        val progress = ((y - padPx - thumb / 2f) / (track - thumb).coerceAtLeast(1f)).coerceIn(0f, 1f)
        dragProgress = progress
        if (progress >= 0.995f) {
            scope.launch {
                listState.scrollToItem(total - 1)
                listState.scrollBy(100_000f)
            }
            return
        }
        val viewport = info.viewportSize.height.toFloat()
        val content = heights.contentHeight(total, info.afterContentPadding)
        val target = heights.locate(progress * (content - viewport).coerceAtLeast(0f), total)
        scope.launch { listState.scrollToItem(target.index, target.offsetPx) }
    }

    // Same progress the thumb uses (drag progress while dragging), computed here so
    // the always-visible percent bubble and the thumb always agree.
    val bubbleProgress: Float
    val bubbleThumbPx: Float
    run {
        measure()
        val info = listState.layoutInfo
        val track = (heightPx - 2 * padPx).coerceAtLeast(1f)
        val viewport = info.viewportSize.height.toFloat()
        val content = heights.contentHeight(info.totalItemsCount, info.afterContentPadding)
        val atTop = feedScrollbarAtTop(
            listState.firstVisibleItemIndex,
            listState.firstVisibleItemScrollOffset,
            listState.canScrollBackward,
        )
        val atBottom = feedScrollbarAtBottom(listState.canScrollForward)
        val scrolled = if (atTop) {
            0f
        } else {
            heights.sumBefore(listState.firstVisibleItemIndex) +
                listState.firstVisibleItemScrollOffset
        }
        val live = feedScrollProgress(
            scrolledPx = scrolled,
            contentPx = content,
            viewportPx = viewport,
            atTop = atTop,
            atBottom = atBottom,
        )
        bubbleProgress = if (dragProgress >= 0f) dragProgress else live
        bubbleThumbPx = if (dragProgress >= 0f) {
            dragThumb.coerceIn(1f, track)
        } else {
            feedThumbLength(viewport, content, track, minThumbPx)
        }
    }

    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Box(Modifier.fillMaxSize()) {
            Box(
                Modifier
                    .align(Alignment.TopStart)
                    .width(24.dp)
                    .fillMaxHeight()
                    .onSizeChanged { heightPx = it.height }
                    .pointerInput(listState) {
                        detectVerticalDragGestures(
                            onDragStart = { offset ->
                                measure()
                                val info = listState.layoutInfo
                                val track = (heightPx - 2 * padPx).coerceAtLeast(1f)
                                dragThumb = feedThumbLength(
                                    viewportPx = info.viewportSize.height.toFloat(),
                                    contentPx = heights.contentHeight(info.totalItemsCount, info.afterContentPadding),
                                    trackPx = track,
                                    minPx = minThumbPx,
                                )
                                moveTo(offset.y)
                            },
                            onDragEnd = { dragProgress = -1f },
                            onDragCancel = { dragProgress = -1f },
                            onVerticalDrag = { change, _ ->
                                change.consume()
                                moveTo(change.position.y)
                            },
                        )
                    }
                    .drawBehind {
                        val info = listState.layoutInfo
                        val total = info.totalItemsCount
                        val items = info.visibleItemsInfo
                        val trackH = size.height - 2 * padPx
                        if (total <= 0 || items.isEmpty() || trackH <= 0f) return@drawBehind
                        val dragging = dragProgress >= 0f
                        measure()
                        val viewport = info.viewportSize.height.toFloat()
                        val content = heights.contentHeight(total, info.afterContentPadding)
                        val atTop = feedScrollbarAtTop(
                            listState.firstVisibleItemIndex,
                            listState.firstVisibleItemScrollOffset,
                            listState.canScrollBackward,
                        )
                        val atBottom = feedScrollbarAtBottom(listState.canScrollForward)
                        val scrolled = if (atTop) {
                            0f
                        } else {
                            heights.sumBefore(listState.firstVisibleItemIndex) +
                                listState.firstVisibleItemScrollOffset
                        }
                        val live = feedScrollProgress(
                            scrolledPx = scrolled,
                            contentPx = content,
                            viewportPx = viewport,
                            atTop = atTop,
                            atBottom = atBottom,
                        )
                        val progress = if (dragging) dragProgress else live
                        val thumb = if (dragging) {
                            dragThumb.coerceIn(1f, trackH)
                        } else {
                            feedThumbLength(viewport, content, trackH, minThumbPx)
                        }
                        val radius = CornerRadius(barPx / 2f, barPx / 2f)
                        drawRoundRect(
                            color = thumbColor.copy(alpha = 0.08f),
                            topLeft = Offset(edgePx, padPx),
                            size = Size(barPx, trackH),
                            cornerRadius = radius,
                        )
                        drawRoundRect(
                            color = thumbColor.copy(alpha = if (dragging) 0.6f else 0.4f),
                            topLeft = Offset(edgePx, padPx + progress * (trackH - thumb)),
                            size = Size(barPx, thumb),
                            cornerRadius = radius,
                        )
                    },
            )
            if (scrollPercentVisible(scrollable || dragProgress >= 0f) && heightPx > 0) {
                // Always-visible percent bubble at the left edge, aligned over
                // the scrollbar strip and placed just above the thumb (just
                // below it near 0%, where there is no room above), so it does
                // not cover the feed text. It has no pointer input of its own,
                // so it never blocks taps or drags.
                val bubbleHeightPx = with(density) { 22.dp.toPx() }
                val trackPx = (heightPx - 2 * padPx).coerceAtLeast(1f)
                val thumbTopPx = padPx + bubbleProgress * (trackPx - bubbleThumbPx)
                val thumbBottomPx = thumbTopPx + bubbleThumbPx
                val bubbleYPx = scrollPercentBubbleY(
                    thumbTopPx = thumbTopPx,
                    thumbBottomPx = thumbBottomPx,
                    bubbleHeightPx = bubbleHeightPx,
                    gapPx = with(density) { uiConfig.scrollBubbleGapDp.dp.toPx() },
                    padPx = padPx,
                    heightPx = heightPx.toFloat(),
                )
                Box(
                    Modifier
                        .align(Alignment.TopStart)
                        .offset { IntOffset(with(density) { uiConfig.scrollBubbleOffsetXDp.dp.roundToPx() }, bubbleYPx.toInt()) }
                        .clip(RoundedCornerShape(8.dp))
                        .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.88f))
                        .padding(horizontal = 4.dp, vertical = 1.dp),
                ) {
                    Text(
                        scrollPercentLabel(bubbleProgress),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
        }
    }
}
