@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)

package com.galmerom.karmielnow.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.galmerom.karmielnow.UiState
import com.galmerom.karmielnow.domain.EventItem
import com.galmerom.karmielnow.domain.applyHeartsOnly
import com.galmerom.karmielnow.domain.applyHiddenFeed
import com.galmerom.karmielnow.domain.compactHebrewDateRangesFromMillis
import com.galmerom.karmielnow.domain.eventAnchor
import com.galmerom.karmielnow.domain.eventDateRange
import com.galmerom.karmielnow.domain.eventDayTitle
import com.galmerom.karmielnow.domain.eventFallbackDrawable
import com.galmerom.karmielnow.domain.eventOutsideAreaOn
import com.galmerom.karmielnow.domain.eventShareText
import com.galmerom.karmielnow.domain.eventTypeLabel
import com.galmerom.karmielnow.domain.formatEventWhen
import com.galmerom.karmielnow.domain.splitEventFeed
import com.galmerom.karmielnow.domain.toggleOutsideArea

private val RANGES = listOf("all" to "הכל", "week" to "השבוע", "weekend" to "סוף שבוע", "month" to "החודש")
private val TYPES = listOf("" to "הכל", "concert" to "הופעות", "theater" to "תיאטרון", "lecture" to "הרצאות", "festival" to "פסטיבלים")

@Composable
fun EventsScreen(
    state: UiState,
    now: Long,
    dotFloor: Long,
    seenNewIds: Set<String> = emptySet(),
    onRememberNew: (Set<String>, Set<String>) -> Unit = { _, _ -> },
) {
    val context = LocalContext.current
    val hearts = rememberFeedHearts("events")
    val hidden = rememberFeedHidden("events")
    var outsideArea by remember { mutableStateOf(false) }
    val tiers = toggleOutsideArea(setOf(1), outsideArea)
    var range by remember { mutableStateOf("all") }
    var type by remember { mutableStateOf("") }
    var showGalleries by remember { mutableStateOf(false) }
    var hideStandup by remember { mutableStateOf(false) }
    var onlyNew by remember { mutableStateOf(false) }
    var heartsOnly by remember { mutableStateOf(false) }
    var hiddenOnly by remember { mutableStateOf(false) }
    var fromDate by remember { mutableStateOf<Long?>(null) }
    var toDate by remember { mutableStateOf<Long?>(null) }
    var expanded by remember { mutableStateOf(setOf<String>()) }
    var zoom by remember { mutableStateOf<String?>(null) }
    val split = splitEventFeed(
        items = state.events,
        now = now,
        dotFloor = dotFloor,
        tiers = tiers,
        showHidden = showGalleries,
        previouslySeenNew = seenNewIds,
        onlyNew = onlyNew,
        hideStandup = hideStandup,
        range = range,
        type = type,
        fromDate = fromDate,
        toDate = toDate,
    )
    LaunchedEffect(split.seenNewIds) { onRememberNew(split.fresh.map { it.id }.toSet(), split.liveIds) }
    val fresh = applyHiddenFeed(
        applyHeartsOnly(split.fresh, heartsOnly, hearts.ids) { it.id },
        hidden.ids,
        hiddenOnly,
    ) { it.id }
    val feed = applyHiddenFeed(
        applyHeartsOnly(split.main, heartsOnly, hearts.ids) { it.id },
        hidden.ids,
        hiddenOnly,
    ) { it.id }
    val groups = feed.groupBy { eventDayTitle(eventAnchor(it, now), now) }
    val showCity = eventOutsideAreaOn(tiers)
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.padding(horizontal = 8.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            HeartFilterToggle(heartsOnly, onToggle = { heartsOnly = !heartsOnly })
        }
        FilterBar {
            FilterChipToggle("מחוץ לאזור", outsideArea) { outsideArea = !outsideArea }
            FilterMenu("טווח", range, RANGES) { range = it }
            FilterMenu("סוג", type, TYPES) { type = it }
            FilterChipToggle("גלריות וניו אייג׳", showGalleries) { showGalleries = !showGalleries }
            FilterChipToggle("ללא סטנדאפ", hideStandup) { hideStandup = !hideStandup }
            FilterChipToggle("חדשים", onlyNew) { onlyNew = !onlyNew }
            FilterChipToggle("מוסתרים", hiddenOnly) { hiddenOnly = !hiddenOnly }
            DateRangeControls(fromDate, toDate, { fromDate = it }, { toDate = it })
        }
        hearts.error?.let { Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(horizontal = 12.dp)) }
        hidden.error?.let { Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(horizontal = 12.dp)) }
        if (state.events.isEmpty()) EmptyNote("אין אירועים להצגה.")
        else if (onlyNew && fresh.isEmpty()) EmptyNote("אין אירועים חדשים.")
        else if (heartsOnly && fresh.isEmpty() && feed.isEmpty()) EmptyNote("אין לבבות בסינון הזה.")
        else if (hiddenOnly && fresh.isEmpty() && feed.isEmpty()) EmptyNote("אין פריטים מוסתרים.")
        else if (fresh.isEmpty() && feed.isEmpty()) EmptyNote("אין אירועים באזורים שנבחרו.")
        ScrollableFeed(Modifier.weight(1f), Modifier.padding(horizontal = 12.dp)) {
            if (fresh.isNotEmpty()) {
                item(key = "new-header") { NewSectionHeader() }
                items(fresh, key = { "new-${it.id}" }) { item ->
                    EventCard(
                        item,
                        showCity,
                        expanded.contains(item.id),
                        true,
                        item.id in hearts.ids,
                        { hearts.toggle(item.id) },
                        hiddenOnly,
                        { hidden.toggle(item.id, !hiddenOnly) },
                        { expanded = if (item.id in expanded) expanded - item.id else expanded + item.id },
                        { item.imageUrl?.let { zoom = it } },
                    ) { shareText(context, eventShareText(item)) }
                }
                item(key = "new-end") { NewSectionEnd() }
            }
            groups.forEach { (day, rows) ->
                stickyHeader { Text(day, style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(vertical = 6.dp)) }
                items(rows, key = { it.id }) { item ->
                    EventCard(
                        item,
                        showCity,
                        expanded.contains(item.id),
                        false,
                        item.id in hearts.ids,
                        { hearts.toggle(item.id) },
                        hiddenOnly,
                        { hidden.toggle(item.id, !hiddenOnly) },
                        { expanded = if (item.id in expanded) expanded - item.id else expanded + item.id },
                        { item.imageUrl?.let { zoom = it } },
                    ) { shareText(context, eventShareText(item)) }
                }
            }
        }
    }
    zoom?.let { ZoomImageScreen(url = it) { zoom = null } }
}

@Composable
private fun EventCard(
    item: EventItem,
    showCity: Boolean,
    expanded: Boolean,
    isNew: Boolean,
    hearted: Boolean,
    onHeart: () -> Unit,
    hiddenOnly: Boolean,
    onHide: () -> Unit,
    onMore: () -> Unit,
    onPoster: () -> Unit,
    onShare: () -> Unit,
) {
    val context = LocalContext.current
    FeedCard(false, null) {
        FitPoster(item.imageUrl, eventFallbackDrawable(item.type), item.title, if (item.imageUrl.isNullOrBlank()) null else onPoster)
        if (isNew) Text("חדש", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge)
        Text(
            eventDateRange(item.startAt, item.endAt) ?: formatEventWhen(item.startAt),
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.fillMaxWidth(),
        )
        FeedTitleRow(item.title, hearted, onHeart)
        val town = item.town.takeIf { it.isNotBlank() && !item.venue.contains(it) }.orEmpty()
        val place = listOf(item.venue, town.ifBlank { if (showCity) item.city else "" }).filter { it.isNotBlank() }.joinToString(" · ")
        if (place.isNotBlank()) Text(place, style = MaterialTheme.typography.bodyMedium)
        val chips = listOf(eventTypeLabel(item.type), item.price ?: "ללא מחיר")
        Text(chips.joinToString(" · "), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        if (item.dates.size >= 2) {
            val compact = compactHebrewDateRangesFromMillis(item.dates)
            if (compact.isNotBlank()) Text("גם ב: $compact", style = MaterialTheme.typography.bodyMedium)
        }
        item.synopsis?.let { text ->
            Text(
                text,
                maxLines = if (expanded) Int.MAX_VALUE else 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.clickable { onMore() },
            )
            TextButton(onClick = onMore) { Text(if (expanded) "פחות" else "עוד") }
        }
        if (item.cast.isNotEmpty()) Text(item.cast.take(3).joinToString(", "), style = MaterialTheme.typography.bodyMedium)
        Row {
            TextButton(onClick = onShare) { Text("שיתוף לוואטסאפ") }
            if (item.url.isNotBlank()) {
                TextButton(onClick = { openHttp(context, item.url) }) {
                    Text(if (item.urlKind == "event") "לאתר הכרטיסים" else "לפרטים")
                }
            }
        }
        if (item.sources.size >= 2) {
            Row {
                Text("מקורות: ", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                item.sources.distinctBy { it.name }.filter { it.name.isNotBlank() }.forEachIndexed { index, source ->
                    if (index > 0) Text(" · ", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(
                        source.name,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = if (source.url.isBlank()) Modifier else Modifier.clickable { openHttp(context, source.url) },
                    )
                }
            }
        }
        CardFeedActions(
            expanded = expanded,
            canExpand = item.synopsis != null,
            onExpand = if (item.synopsis != null) onMore else null,
            hiddenOnly = hiddenOnly,
            onHide = onHide,
        )
    }
}