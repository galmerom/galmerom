package com.galmerom.karmielnow.ui

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.fillMaxWidth
import com.galmerom.karmielnow.domain.FeedHeights
import com.galmerom.karmielnow.domain.feedScrollProgress
import com.galmerom.karmielnow.domain.feedThumbLength
import kotlinx.coroutines.launch

/**
 * Lazy feed with the physical-left scrollbar overlaid. Item padding stays on the list, so the bar stays on the edge.
 */
@Composable
fun ScrollableFeed(
    modifier: Modifier = Modifier,
    listModifier: Modifier = Modifier,
    verticalArrangement: Arrangement.Vertical = Arrangement.Top,
    contentPadding: PaddingValues = PaddingValues(0.dp),
    content: LazyListScope.() -> Unit,
) {
    val listState = rememberLazyListState()
    Box(modifier) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize().then(listModifier),
            verticalArrangement = verticalArrangement,
            contentPadding = contentPadding,
            content = content,
        )
        FeedScrollbar(listState)
    }
}

/**
 * Thin scrollbar on the physical LEFT edge of the feed (the app is right-to-left, so the layout direction is
 * forced to LTR inside). Hidden when the list does not scroll.
 */
@Composable
fun FeedScrollbar(scroll: ScrollState) {
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val padPx = with(density) { 8.dp.toPx() }
    val minThumbPx = with(density) { 40.dp.toPx() }
    val barPx = with(density) { 5.dp.toPx() }
    val edgePx = with(density) { 4.dp.toPx() }
    var heightPx by remember { mutableIntStateOf(0) }
    var dragProgress by remember { mutableFloatStateOf(-1f) }
    val thumbColor = MaterialTheme.colorScheme.onSurface
    val max = scroll.maxValue
    val value = scroll.value
    if (max <= 0 && dragProgress < 0f) return

    fun moveTo(y: Float) {
        val track = (heightPx - 2 * padPx).coerceAtLeast(1f)
        val viewport = heightPx.toFloat().coerceAtLeast(1f)
        val content = viewport + max
        val thumb = feedThumbLength(viewport, content, track, minThumbPx)
        val progress = ((y - padPx - thumb / 2f) / (track - thumb).coerceAtLeast(1f)).coerceIn(0f, 1f)
        dragProgress = progress
        scope.launch { scroll.scrollTo((progress * max).toInt().coerceIn(0, max)) }
    }

    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Box(Modifier.fillMaxSize()) {
            Box(
                Modifier
                    .align(Alignment.TopStart)
                    .width(24.dp)
                    .fillMaxHeight()
                    .onSizeChanged { heightPx = it.height }
                    .pointerInput(scroll) {
                        detectVerticalDragGestures(
                            onDragStart = { offset -> moveTo(offset.y) },
                            onDragEnd = { dragProgress = -1f },
                            onDragCancel = { dragProgress = -1f },
                            onVerticalDrag = { change, _ ->
                                change.consume()
                                moveTo(change.position.y)
                            },
                        )
                    }
                    .drawBehind {
                        val trackH = size.height - 2 * padPx
                        if (max <= 0 || trackH <= 0f) return@drawBehind
                        val dragging = dragProgress >= 0f
                        val viewport = size.height
                        val content = viewport + max
                        val live = feedScrollProgress(
                            scrolledPx = value.toFloat(),
                            contentPx = content,
                            viewportPx = viewport,
                            atStart = value <= 0,
                            atEnd = value >= max,
                        )
                        val progress = if (dragging) dragProgress else live
                        val thumb = feedThumbLength(viewport, content, trackH, minThumbPx)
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
        }
    }
}

/**
 * Thin scrollbar on the physical LEFT edge of the feed (the app is right-to-left, so the layout direction is
 * forced to LTR inside). Hidden when the list does not scroll.
 */
@Composable
fun FeedScrollbar(listState: LazyListState) {
    val scope = rememberCoroutineScope()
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
    val scrollMetrics by remember {
        derivedStateOf {
            val info = listState.layoutInfo
            heights.syncTotal(info.totalItemsCount)
            info.visibleItemsInfo.forEach { heights.record(it.index, it.size) }
            val total = info.totalItemsCount
            val viewport = info.viewportSize.height.toFloat()
            val content = if (total > 0) heights.contentHeight(total, info.afterContentPadding) else 0f
            val scrolled = heights.sumBefore(listState.firstVisibleItemIndex) + listState.firstVisibleItemScrollOffset
            LazyScrollMetrics(
                total = total,
                viewport = viewport,
                content = content,
                scrolled = scrolled,
                canScrollForward = listState.canScrollForward,
                canScrollBackward = listState.canScrollBackward,
                visibleEmpty = info.visibleItemsInfo.isEmpty(),
            )
        }
    }
    val scrollable = scrollMetrics.canScrollForward || scrollMetrics.canScrollBackward
    if (!scrollable && dragProgress < 0f) return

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
                        val metrics = scrollMetrics
                        val trackH = size.height - 2 * padPx
                        if (metrics.total <= 0 || metrics.visibleEmpty || trackH <= 0f) return@drawBehind
                        val dragging = dragProgress >= 0f
                        val viewport = metrics.viewport
                        val content = metrics.content
                        val scrolled = metrics.scrolled
                        val live = feedScrollProgress(
                            scrolledPx = scrolled,
                            contentPx = content,
                            viewportPx = viewport,
                            atStart = !metrics.canScrollBackward,
                            atEnd = !metrics.canScrollForward,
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
        }
    }
}

private data class LazyScrollMetrics(
    val total: Int,
    val viewport: Float,
    val content: Float,
    val scrolled: Float,
    val canScrollForward: Boolean,
    val canScrollBackward: Boolean,
    val visibleEmpty: Boolean,
)
