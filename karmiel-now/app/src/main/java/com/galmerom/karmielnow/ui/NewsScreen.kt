package com.galmerom.karmielnow.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.galmerom.karmielnow.UiState
import com.galmerom.karmielnow.domain.FEED_NEWS
import com.galmerom.karmielnow.domain.NEWS_CATEGORIES
import com.galmerom.karmielnow.domain.filterNewsCategory
import com.galmerom.karmielnow.domain.firstUnreadIndex
import com.galmerom.karmielnow.domain.formatFeedStamp
import com.galmerom.karmielnow.domain.freshnessLabel
import com.galmerom.karmielnow.domain.freshnessMillis
import com.galmerom.karmielnow.domain.metaError
import com.galmerom.karmielnow.domain.newsCategoryLabel
import com.galmerom.karmielnow.domain.newsForFeed

@Composable
fun NewsScreen(
    state: UiState,
    now: Long,
    onAnchor: (String, Int) -> Unit,
    onMarkRead: (String, Long, String) -> Unit,
) {
    val context = LocalContext.current
    var category by rememberSaveable { mutableStateOf("all") }
    val items = filterNewsCategory(newsForFeed(state.news, now), category)
    val cursor = state.cursors[FEED_NEWS] ?: 0L
    val unreadIndex = firstUnreadIndex(items.map { it.publishedAt }, cursor)
    Column(Modifier.fillMaxSize()) {
    ColumnHeader(
        label = freshnessLabel(freshnessMillis(state.meta, FEED_NEWS, items.map { it.publishedAt }), now),
        error = metaError(state.meta, FEED_NEWS),
    )
    Row(Modifier.horizontalScroll(rememberScrollState()).padding(bottom = 4.dp)) {
        NEWS_CATEGORIES.forEach { (id, label) ->
            TextButton(onClick = { category = id }) {
                Text(
                    if (category == id) "✓ $label" else label,
                    color = if (category == id) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                )
            }
        }
    }
    if (items.isEmpty()) {
        EmptyNote("אין חדשות להצגה.")
        return@Column
    }
    Box(Modifier.weight(1f).fillMaxWidth()) {
    key(category) {
        UnreadColumn(
            ids = items.map { it.id },
            unreadId = unreadIndex?.let { items[it].id },
            anchor = state.settings.anchors[FEED_NEWS],
            onAnchor = onAnchor,
            onReachedEnd = {
                items.maxByOrNull { it.publishedAt }?.let { onMarkRead(FEED_NEWS, it.publishedAt, it.id) }
            },
        ) { index, highlighted ->
            val item = items[index]
            FeedCard(highlighted, if (item.url.isBlank()) null else ({ openHttp(context, item.url) })) {
                Text(
                    newsCategoryLabel(item.category),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                )
                DirectedText(item.title, MaterialTheme.typography.titleMedium)
                item.summary?.let { DirectedText(it, MaterialTheme.typography.bodyMedium) }
                MetaLine("${item.source} · ${formatFeedStamp(item.publishedAt)}")
            }
        }
    }
    }
    }
}

@Composable
private fun ColumnHeader(label: String, error: String?) {
    MetaLine(label)
    error?.let { MetaLine("בעיה בעדכון: $it") }
}
