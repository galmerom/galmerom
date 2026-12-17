package com.galmerom.karmielnow.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.galmerom.karmielnow.domain.ScrollAnchor
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

/**
 * Chronological list: oldest at the top, latest at the bottom.
 * On open, jumps to the first unread id and highlights it, otherwise restores [anchor].
 * «לקפוץ לעדכני» shows while the latest rows are below the viewport.
 */
@Composable
fun UnreadColumn(
    ids: List<String>,
    unreadId: String?,
    anchor: ScrollAnchor?,
    onAnchor: (String, Int) -> Unit,
    onReachedEnd: () -> Unit,
    modifier: Modifier = Modifier,
    item: @Composable (index: Int, highlighted: Boolean) -> Unit,
) {
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    var positioned by remember { mutableStateOf(false) }
    var highlightId by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(ids) {
        if (positioned || ids.isEmpty()) return@LaunchedEffect
        val index = when {
            unreadId != null -> ids.indexOf(unreadId).takeIf { it >= 0 }
            anchor != null -> ids.indexOf(anchor.itemId).takeIf { it >= 0 }
            else -> ids.lastIndex
        } ?: ids.lastIndex
        val offset = if (unreadId == null && anchor != null && ids.getOrNull(index) == anchor.itemId) {
            anchor.offset
        } else {
            0
        }
        listState.scrollToItem(index, offset)
        if (unreadId != null && ids.getOrNull(index) == unreadId) highlightId = unreadId
        positioned = true
    }

    LaunchedEffect(highlightId) {
        if (highlightId != null) {
            kotlinx.coroutines.delay(1600)
            highlightId = null
        }
    }

    LaunchedEffect(listState, positioned) {
        if (!positioned) return@LaunchedEffect
        snapshotFlow {
            listState.firstVisibleItemIndex to listState.firstVisibleItemScrollOffset
        }
            .distinctUntilChanged()
            .collect { (index, offset) ->
                val id = ids.getOrNull(index) ?: return@collect
                onAnchor(id, offset)
            }
    }

    LaunchedEffect(listState, ids.size, positioned) {
        if (!positioned || ids.isEmpty()) return@LaunchedEffect
        snapshotFlow { !listState.canScrollForward && listState.layoutInfo.totalItemsCount > 0 }
            .distinctUntilChanged()
            .collect { atEnd -> if (atEnd) onReachedEnd() }
    }

    Box(modifier.fillMaxSize()) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 28.dp, top = 8.dp, bottom = 96.dp),
        ) {
            itemsIndexed(ids, key = { index, id -> "$index:$id" }) { index, _ ->
                item(index, ids[index] == highlightId)
            }
        }
        FeedScrollbar(listState)
        val showJump by remember { derivedStateOf { listState.canScrollForward } }
        if (positioned && showJump) {
            Button(
                onClick = { scope.launch { listState.animateScrollToItem(ids.lastIndex) } },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 12.dp),
            ) {
                Text("לקפוץ לעדכני", style = MaterialTheme.typography.titleMedium)
            }
        }
    }
}
