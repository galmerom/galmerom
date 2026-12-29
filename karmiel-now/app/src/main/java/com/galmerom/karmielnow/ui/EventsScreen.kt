@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)

package com.galmerom.karmielnow.ui

import android.content.ActivityNotFoundException
import android.content.Intent
import android.provider.CalendarContract
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Category
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
    var showFilterSheet by remember { mutableStateOf(false) }
    val (compact, toggleCompact) = rememberCompactView("events")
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
    val activeFilters = buildList {
        when (quickDate) {
            "today" -> add(ActiveFilter("היום") { quickDate = null })
            "tomorrow" -> add(ActiveFilter("מחר") { quickDate = null })
            "weekend" -> add(ActiveFilter("סוף שבוע") { quickDate = null })
        }
        if (fromDate != null || toDate != null) {
            add(ActiveFilter("תאריכים") { fromDate = null; toDate = null })
        }
        if (!karmielOnly) add(ActiveFilter("כל האירועים") { karmielOnly = true })
        if (type.isNotBlank()) {
            add(ActiveFilter(TYPES.firstOrNull { it.first == type }?.second ?: type) { type = "" })
        }
        if (showGalleries) add(ActiveFilter("אחר") { showGalleries = false })
        if (hideStandup) add(ActiveFilter("ללא סטנדאפ") { hideStandup = false })
        if (onlyNew) add(ActiveFilter("חדשים") { onlyNew = false })
        if (hiddenOnly) add(ActiveFilter("מוסתרים") { hiddenOnly = false })
    }
    val filterCount = activeFilterCount(
        listOf(
            quickDate != null,
            fromDate != null || toDate != null,
            !karmielOnly,
            type.isNotBlank(),
            showGalleries,
            hideStandup,
            onlyNew,
            hiddenOnly,
        ),
    )
    Column(Modifier.fillMaxSize()) {
        FeedSearchBar(
            query,
            { query = it },
            "חיפוש אירוע",
            heartsOnly,
            { heartsOnly = !heartsOnly },
            Modifier.padding(horizontal = 12.dp, vertical = 2.dp),
            trailing = {
                UnifiedFilterButton(filterCount, onClick = { showFilterSheet = true })
                ViewSwitcher(compact, toggleCompact)
            },
        )
        ActiveFilterChips(activeFilters, Modifier.padding(horizontal = 12.dp))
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
                        compact,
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
                        compact,
                    )
                }
            }
        }
    }
    if (showFilterSheet) {
        UnifiedFilterSheet(
            resultLabel = "הצג ${fresh.size + feed.size} אירועים",
            onReset = {
                quickDate = null
                fromDate = null
                toDate = null
                karmielOnly = true
                type = ""
                showGalleries = false
                hideStandup = false
                onlyNew = false
                hiddenOnly = false
            },
            onDismiss = { showFilterSheet = false },
        ) {
            FilterSection("מתי", Icons.Outlined.CalendarMonth) {
                FilterChipGroup {
                    FilterOptionChip("היום", quickDate == "today") {
                        quickDate = if (quickDate == "today") null else "today"
                        if (quickDate != null) { fromDate = null; toDate = null }
                    }
                    FilterOptionChip("מחר", quickDate == "tomorrow") {
                        quickDate = if (quickDate == "tomorrow") null else "tomorrow"
                        if (quickDate != null) { fromDate = null; toDate = null }
                    }
                    FilterOptionChip("סוף שבוע", quickDate == "weekend") {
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
            }
            FilterSection("אזור", Icons.Outlined.Place) {
                FilterChipGroup {
                    FilterOptionChip("רק כרמיאל", karmielOnly) { karmielOnly = true }
                    FilterOptionChip("כל האירועים", !karmielOnly) { karmielOnly = false }
                }
            }
            FilterSection("סוג", Icons.Outlined.Category) {
                FilterChipGroup {
                    TYPES.forEach { (id, label) ->
                        FilterOptionChip(label, type == id) { type = id }
                    }
                }
            }
            FilterSection("עוד אפשרויות", Icons.Outlined.Tune) {
                FilterChipGroup {
                    FilterOptionChip("אחר", showGalleries) { showGalleries = !showGalleries }
                    FilterOptionChip("ללא סטנדאפ", hideStandup) { hideStandup = !hideStandup }
                    FilterOptionChip("חדשים", onlyNew) { onlyNew = !onlyNew }
                    FilterOptionChip("מוסתרים", hiddenOnly) { hiddenOnly = !hiddenOnly }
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
    compact: Boolean = false,
) {
    val context = LocalContext.current
    val town = item.town.takeIf { it.isNotBlank() && !item.venue.contains(it) }.orEmpty()
    val place = listOf(item.venue, town.ifBlank { if (showCity) item.city else "" }).filter { it.isNotBlank() }.joinToString(" · ")
    val whenText = eventDateRange(item.startAt, item.endAt) ?: formatEventWhen(item.startAt)
    FeedCard(false, null) {
        if (compact) {
            // Compact card (R109-4/R109-9): small image, title and one detail
            // line, no separate button rows.
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Column(Modifier.weight(1f)) {
                    if (isNew) Text("חדש", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge)
                    FeedTitleRow(item.title, hearted, onHeart)
                    Text(
                        listOf(whenText, place).filter { it.isNotBlank() }.joinToString(" · "),
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                SideThumbnail(
                    item.imageUrl,
                    0,
                    item.title,
                    if (item.imageUrl.isNullOrBlank()) null else onPoster,
                    width = 72.dp,
                    height = 96.dp,
                )
            }
            return@FeedCard
        }
        // Full card (R109-3/R109-9): poster full width at the top of the white
        // rounded card, then details, then one pill action row (R109-1).
        FullWidthPhoto(item.imageUrl, item.title, if (item.imageUrl.isNullOrBlank()) null else onPoster)
        if (isNew) Text("חדש", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge)
        if (isFavoriteArtist) {
            Text(
                "★ אמן מועדף",
                color = MaterialTheme.colorScheme.primary,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
            )
        }
        Text(whenText, style = MaterialTheme.typography.titleMedium, modifier = Modifier.fillMaxWidth())
        FeedTitleRow(item.title, hearted, onHeart)
        if (place.isNotBlank()) Text(place, style = MaterialTheme.typography.bodyMedium)
        val chips = listOf(eventTypeLabel(item.type), item.price ?: "ללא מחיר")
        Text(chips.joinToString(" · "), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        if (item.dates.size >= 2) {
            val compactDates = compactHebrewDateRangesFromMillis(item.dates)
            if (compactDates.isNotBlank()) Text("גם ב: $compactDates", style = MaterialTheme.typography.bodyMedium)
        }
        item.synopsis?.takeIf { it.isNotBlank() }?.let { text ->
            Text(
                text,
                maxLines = if (expanded) Int.MAX_VALUE else 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.clickable { onMore() },
            )
            Text(
                if (expanded) "פחות" else "עוד",
                color = MaterialTheme.colorScheme.primary,
                style = MaterialTheme.typography.labelLarge,
                maxLines = 1,
                modifier = Modifier.clickable { onMore() }.padding(vertical = 4.dp),
            )
        }
        if (item.cast.isNotEmpty()) Text(item.cast.take(3).joinToString(", "), style = MaterialTheme.typography.bodyMedium)
        // One pill action row (R109-1): tickets, calendar, Waze, share, hide.
        ActionPillRow {
            if (item.url.isNotBlank()) {
                if (item.urlKind == "event") {
                    TicketsPill(onClick = { openHttp(context, item.url) })
                } else {
                    WebsitePill("לפרטים", onClick = { openHttp(context, item.url) })
                }
            }
            CalendarPill(onClick = { addEventToCalendar(context, item, place) })
            val wazeTarget = wazeUrl.ifBlank {
                val query = listOf(item.venue, item.town.ifBlank { item.city.ifBlank { "כרמיאל" } })
                    .filter { it.isNotBlank() }.joinToString(" ")
                if (query.isBlank()) "" else "https://waze.com/ul?q=${android.net.Uri.encode(query)}&navigate=yes"
            }
            if (wazeTarget.isNotBlank()) WazeButton(wazeUrl = wazeTarget)
            SharePill(onClick = onShare)
            ActionPill(
                if (hiddenOnly) "בטל הסתרה" else "הסתר",
                onClick = onHide,
                icon = if (hiddenOnly) Icons.Outlined.Visibility else Icons.Outlined.VisibilityOff,
            )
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
