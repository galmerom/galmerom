@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)

package com.galmerom.karmielnow.ui

import android.content.ActivityNotFoundException
import android.content.Intent
import android.provider.CalendarContract
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.galmerom.karmielnow.UiState
import com.galmerom.karmielnow.data.ArtistsRepository
import com.galmerom.karmielnow.data.filterFavoriteNorthShows
import com.galmerom.karmielnow.data.mergeArtistShowsIntoEvents
import com.google.firebase.auth.FirebaseAuth
import com.galmerom.karmielnow.domain.EventItem
import com.galmerom.karmielnow.domain.applyHeartsOnly
import com.galmerom.karmielnow.domain.buildEventSearchIndex
import com.galmerom.karmielnow.domain.filterEventsBySearch
import com.galmerom.karmielnow.domain.applyHiddenFeed
import com.galmerom.karmielnow.domain.compactHebrewDateRangesFromMillis
import com.galmerom.karmielnow.domain.eventAnchor
import com.galmerom.karmielnow.domain.eventDateRange
import com.galmerom.karmielnow.domain.eventDayTitle
import com.galmerom.karmielnow.domain.eventFallbackDrawable
import com.galmerom.karmielnow.domain.eventMatchesQuickDate
import com.galmerom.karmielnow.domain.eventOutsideAreaOn
import com.galmerom.karmielnow.domain.eventShareText
import com.galmerom.karmielnow.domain.eventTypeLabel
import com.galmerom.karmielnow.domain.formatEventWhen
import com.galmerom.karmielnow.domain.splitEventFeed
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.withContext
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
    var karmielOnly by remember { mutableStateOf(true) }
    val tiers = if (karmielOnly) setOf(1) else setOf(1, 2, 3)
    var type by remember { mutableStateOf("") }
    var showGalleries by remember { mutableStateOf(false) }
    var hideStandup by remember { mutableStateOf(false) }
    var onlyNew by remember { mutableStateOf(false) }
    var heartsOnly by remember { mutableStateOf(false) }
    var hiddenOnly by remember { mutableStateOf(false) }
    var fromDate by remember { mutableStateOf<Long?>(null) }
    var toDate by remember { mutableStateOf<Long?>(null) }
    // Quick date filter (R2-1): "today" / "tomorrow" / "weekend", mutually
    // exclusive with the custom «תאריכים» range.
    var quickDate by remember { mutableStateOf<String?>(null) }
    var expanded by remember { mutableStateOf(setOf<String>()) }
    var zoom by remember { mutableStateOf<String?>(null) }
    var query by rememberSaveable { mutableStateOf("") }
    var debouncedQuery by remember { mutableStateOf("") }
    var searchIndex by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var matchedIds by remember { mutableStateOf<Set<String>?>(null) }
    // Favorite-artist shows (north) join the feed with an «אמן מועדף» mark.
    val artistUid = remember { FirebaseAuth.getInstance().currentUser?.uid.orEmpty() }
    val artistsRepo = remember { ArtistsRepository(context) }
    val artistsFlow = remember(artistUid) { artistsRepo.listenArtists(artistUid) }
    val artistShowsFlow = remember { artistsRepo.listenNorthShows() }
    val favoriteArtists by artistsFlow.collectAsState(initial = emptyList())
    val northShows by artistShowsFlow.collectAsState(initial = emptyList())
    LaunchedEffect(artistUid) { artistsRepo.ensureSeeded(artistUid) }
    val favoriteShows = filterFavoriteNorthShows(northShows, favoriteArtists, now)
    val wazeByShowId = favoriteShows.associate { "artist-show:${it.id}" to it.wazeUrl }
    val allItems = mergeArtistShowsIntoEvents(state.events, favoriteShows)
    // Fast search (APP_RULES 23): the lowercase index is built once when the
    // events data changes, typing is debounced by 250 ms while the text field
    // itself updates immediately, and filtering runs on Dispatchers.Default,
    // never synchronously in composition. Filter chips still apply at once,
    // because they only narrow the already-matched ids below.
    LaunchedEffect(state.events, northShows, favoriteArtists) {
        val merged = mergeArtistShowsIntoEvents(
            state.events,
            filterFavoriteNorthShows(northShows, favoriteArtists, now),
        )
        searchIndex = withContext(Dispatchers.Default) { buildEventSearchIndex(merged) }
    }
    LaunchedEffect(Unit) {
        snapshotFlow { query }.collectLatest { typed ->
            if (typed.isBlank()) {
                debouncedQuery = ""
            } else {
                delay(250)
                debouncedQuery = typed
            }
        }
    }
    LaunchedEffect(searchIndex, debouncedQuery) {
        matchedIds = if (debouncedQuery.isBlank()) {
            null
        } else {
            withContext(Dispatchers.Default) {
                filterEventsBySearch(allItems, searchIndex, debouncedQuery).map { it.id }.toSet()
            }
        }
    }
    val split = splitEventFeed(
        items = allItems,
        now = now,
        dotFloor = dotFloor,
        tiers = tiers,
        showHidden = showGalleries,
        previouslySeenNew = seenNewIds,
        onlyNew = onlyNew,
        hideStandup = hideStandup,
        range = "all",
        type = type,
        fromDate = fromDate,
        toDate = toDate,
    )
    LaunchedEffect(split.seenNewIds) { onRememberNew(split.fresh.map { it.id }.toSet(), split.liveIds) }
    val searchIds = matchedIds
    val quick = quickDate
    val freshAll = applyHiddenFeed(
        applyHeartsOnly(split.fresh, heartsOnly, hearts.ids) { it.id },
        hidden.ids,
        hiddenOnly,
    ) { it.id }.filter { searchIds == null || it.id in searchIds }
    val feedAll = applyHiddenFeed(
        applyHeartsOnly(split.main, heartsOnly, hearts.ids) { it.id },
        hidden.ids,
        hiddenOnly,
    ) { it.id }.filter { searchIds == null || it.id in searchIds }
    val fresh = if (quick == null) freshAll else freshAll.filter { eventMatchesQuickDate(it, quick, now) }
    val feed = if (quick == null) feedAll else feedAll.filter { eventMatchesQuickDate(it, quick, now) }
    val groups = feed.groupBy { eventDayTitle(eventAnchor(it, now), now) }
    val showCity = eventOutsideAreaOn(tiers)
    Column(Modifier.fillMaxSize()) {
        FeedSearchBar(
            query,
            { query = it },
            "חיפוש אירוע",
            heartsOnly,
            { heartsOnly = !heartsOnly },
            Modifier.padding(horizontal = 12.dp, vertical = 2.dp),
        )
        Row(Modifier.padding(horizontal = 8.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            FilterChipToggle("היום", quickDate == "today") {
                quickDate = if (quickDate == "today") null else "today"
                if (quickDate != null) { fromDate = null; toDate = null }
            }
            FilterChipToggle("מחר", quickDate == "tomorrow") {
                quickDate = if (quickDate == "tomorrow") null else "tomorrow"
                if (quickDate != null) { fromDate = null; toDate = null }
            }
            FilterChipToggle("סוף שבוע", quickDate == "weekend") {
                quickDate = if (quickDate == "weekend") null else "weekend"
                if (quickDate != null) { fromDate = null; toDate = null }
            }
            CustomDateRangeButton(
                fromDate,
                toDate,
                { fromDate = it; if (it != null) quickDate = null },
                { toDate = it; if (it != null) quickDate = null },
            )
        }
        FilterBar {
            FilterChipToggle("רק כרמיאל", karmielOnly) { karmielOnly = true }
            FilterChipToggle("כל האירועים", !karmielOnly) { karmielOnly = false }
            FilterMenu("סוג", type, TYPES) { type = it }
            FilterChipToggle("אחר", showGalleries) { showGalleries = !showGalleries }
            FilterChipToggle("ללא סטנדאפ", hideStandup) { hideStandup = !hideStandup }
            FilterChipToggle("חדשים", onlyNew) { onlyNew = !onlyNew }
            FilterChipToggle("מוסתרים", hiddenOnly) { hiddenOnly = !hiddenOnly }
        }
        hearts.error?.let { Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(horizontal = 12.dp)) }
        hidden.error?.let { Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(horizontal = 12.dp)) }
        if (debouncedQuery.isNotBlank() && fresh.isEmpty() && feed.isEmpty()) EmptyNote("לא נמצאו אירועים בחיפוש")
        else if (allItems.isEmpty()) EmptyNote("אין אירועים להצגה.")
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
                        { shareText(context, eventShareText(item)) },
                        item.id.startsWith("artist-show:"),
                        wazeByShowId[item.id].orEmpty(),
                    )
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
                        { shareText(context, eventShareText(item)) },
                        item.id.startsWith("artist-show:"),
                        wazeByShowId[item.id].orEmpty(),
                    )
                }
            }
        }
    }
    zoom?.let { ZoomImageScreen(url = it) { zoom = null } }
}

@OptIn(ExperimentalLayoutApi::class)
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
    isFavoriteArtist: Boolean = false,
    wazeUrl: String = "",
) {
    val context = LocalContext.current
    val town = item.town.takeIf { it.isNotBlank() && !item.venue.contains(it) }.orEmpty()
    val place = listOf(item.venue, town.ifBlank { if (showCity) item.city else "" }).filter { it.isNotBlank() }.joinToString(" · ")
    FeedCard(false, null) {
        // Compact card (R2-2): full thumbnail on the side (left in RTL, so it
        // is composed after the details column), details beside it. This is
        // the only events layout; there is no view toggle.
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Column(Modifier.weight(1f)) {
                if (isNew) Text("חדש", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge)
                if (isFavoriteArtist) {
                    Text(
                        "★ אמן מועדף",
                        color = MaterialTheme.colorScheme.primary,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                    )
                }
                Text(
                    eventDateRange(item.startAt, item.endAt) ?: formatEventWhen(item.startAt),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.fillMaxWidth(),
                )
                FeedTitleRow(item.title, hearted, onHeart)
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
                    // The single expand control (R1-1).
                    TextButton(onClick = onMore, contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp)) {
                        Text(if (expanded) "פחות" else "עוד", maxLines = 1, softWrap = false)
                    }
                }
                if (item.cast.isNotEmpty()) Text(item.cast.take(3).joinToString(", "), style = MaterialTheme.typography.bodyMedium)
            }
            SideThumbnail(
                item.imageUrl,
                eventFallbackDrawable(item.type),
                item.title,
                if (item.imageUrl.isNullOrBlank()) null else onPoster,
            )
        }
        // Action row (R2-3): calendar, Waze, tickets and WhatsApp share.
        FlowRow(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            TextButton(
                onClick = { addEventToCalendar(context, item, place) },
                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp),
            ) { Text("ליומן", maxLines = 1, softWrap = false) }
            val wazeTarget = wazeUrl.ifBlank {
                val query = listOf(item.venue, item.town.ifBlank { item.city.ifBlank { "כרמיאל" } })
                    .filter { it.isNotBlank() }.joinToString(" ")
                if (query.isBlank()) "" else "https://waze.com/ul?q=${android.net.Uri.encode(query)}&navigate=yes"
            }
            if (wazeTarget.isNotBlank()) WazeButton(wazeUrl = wazeTarget)
            if (item.url.isNotBlank()) {
                TextButton(
                    onClick = { openHttp(context, item.url) },
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp),
                ) {
                    Text(if (item.urlKind == "event") "לאתר הכרטיסים" else "לפרטים", maxLines = 1, softWrap = false)
                }
            }
            TextButton(onClick = onShare, contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp)) {
                Text("שיתוף לוואטסאפ", maxLines = 1, softWrap = false)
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
        Row(Modifier.fillMaxWidth()) {
            TextButton(onClick = onHide, contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp)) {
                Text(if (hiddenOnly) "בטל הסתרה" else "הסתר", maxLines = 1, softWrap = false)
            }
        }
    }
}

/** Opens the phone calendar's new-event screen for [item] (R2-3); no permission needed. */
private fun addEventToCalendar(context: android.content.Context, item: EventItem, place: String) {
    val intent = Intent(Intent.ACTION_INSERT)
        .setData(CalendarContract.Events.CONTENT_URI)
        .putExtra(CalendarContract.Events.TITLE, item.title)
        .putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, item.startAt)
    item.endAt?.takeIf { it > item.startAt }?.let {
        intent.putExtra(CalendarContract.EXTRA_EVENT_END_TIME, it)
    }
    val location = place.ifBlank {
        listOf(item.venue, item.town.ifBlank { item.city }).filter { it.isNotBlank() }.joinToString(" · ")
    }
    if (location.isNotBlank()) intent.putExtra(CalendarContract.Events.EVENT_LOCATION, location)
    try {
        context.startActivity(intent)
    } catch (_: ActivityNotFoundException) {
        // No calendar app installed.
    }
}
