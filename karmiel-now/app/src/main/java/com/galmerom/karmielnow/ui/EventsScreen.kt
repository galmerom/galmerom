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
import com.galmerom.karmielnow.domain.FEED_EVENTS
import com.galmerom.karmielnow.domain.eventShareText
import com.galmerom.karmielnow.domain.eventTypeLabel
import com.galmerom.karmielnow.domain.eventsForFeed
import com.galmerom.karmielnow.domain.firstUnreadIndex
import com.galmerom.karmielnow.domain.formatEventWhen
import com.galmerom.karmielnow.domain.freshnessLabel
import com.galmerom.karmielnow.domain.freshnessMillis
import com.galmerom.karmielnow.domain.metaError
import com.galmerom.karmielnow.domain.tierLabel

@Composable
fun EventsScreen(
    state: UiState,
    now: Long,
    onAnchor: (String, Int) -> Unit,
    onMarkRead: (String, Long, String) -> Unit,
) {
    val context = LocalContext.current
    var showHidden by rememberSaveable { mutableStateOf(false) }
    var tierPick by rememberSaveable { mutableStateOf(0) }
    val tier = tierPick.takeIf { it in 1..3 }
    val items = eventsForFeed(state.events, now, showHidden, tier)
    val cursor = state.cursors[FEED_EVENTS] ?: 0L
    val unreadIndex = firstUnreadIndex(items.map { it.startAt }, cursor)
    Column(Modifier.fillMaxSize()) {
    MetaLine(freshnessLabel(freshnessMillis(state.meta, FEED_EVENTS, items.map { it.startAt }), now))
    metaError(state.meta, FEED_EVENTS)?.let { MetaLine("בעיה בעדכון: $it") }
    Row(Modifier.horizontalScroll(rememberScrollState())) {
        listOf(0 to "הכל", 1 to "כרמיאל ומשגב", 2 to "אזור", 3 to "קריות").forEach { (value, label) ->
            TextButton(onClick = { tierPick = value }) {
                Text(
                    if (tierPick == value) "✓ $label" else label,
                    color = if (tierPick == value) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                )
            }
        }
    }
    TextButton(onClick = { showHidden = !showHidden }) {
        Text(if (showHidden) "✓ מציג גם גלריות וניו אייג'" else "הצג גלריות וניו אייג'")
    }
    if (items.isEmpty()) {
        EmptyNote("אין אירועים להצגה.")
        return@Column
    }
    Box(Modifier.weight(1f).fillMaxWidth()) {
    key(showHidden, tier) {
        UnreadColumn(
            ids = items.map { it.id },
            unreadId = unreadIndex?.let { items[it].id },
            anchor = state.settings.anchors[FEED_EVENTS],
            onAnchor = onAnchor,
            onReachedEnd = {
                items.maxByOrNull { it.startAt }?.let { onMarkRead(FEED_EVENTS, it.startAt, it.id) }
            },
        ) { index, highlighted ->
            val item = items[index]
            FeedCard(highlighted, if (item.url.isBlank()) null else ({ openHttp(context, item.url) })) {
                Text(
                    "${tierLabel(item.tier)} · ${eventTypeLabel(item.type)}",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                )
                DirectedText(item.title, MaterialTheme.typography.titleMedium)
                if (item.startAt > 0L) MetaLine(formatEventWhen(item.startAt))
                val place = listOf(item.venue, item.city).filter { it.isNotBlank() }.joinToString(", ")
                if (place.isNotBlank()) MetaLine(place)
                item.price?.let { MetaLine("מחיר: $it") }
                item.synopsis?.let { DirectedText(it, MaterialTheme.typography.bodyMedium, maxLines = 6) }
                if (item.cast.isNotEmpty()) MetaLine(item.cast.joinToString(", "))
                item.rating?.value?.let { value ->
                    val count = item.rating.count?.let { " ($it)" }.orEmpty()
                    MetaLine("דירוג $value$count")
                }
                TextButton(onClick = { shareText(context, eventShareText(item)) }) {
                    Text("שיתוף לוואטסאפ")
                }
            }
        }
    }
    }
    }
}
