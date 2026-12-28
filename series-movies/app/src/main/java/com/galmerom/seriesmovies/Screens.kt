package com.galmerom.seriesmovies

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Sort
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalDate

// ---------------------------------------------------------------- title card

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun TitleCard(
    item: TitleItem,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    highlighted: Boolean = false,
    characterLine: String? = null,
) {
    Card(
        modifier = modifier.fillMaxWidth()
            .then(
                if (highlighted) {
                    Modifier.border(3.dp, StatusColors.newBadge, RoundedCornerShape(16.dp))
                } else {
                    Modifier
                },
            )
            .combinedClickable(onClick = onClick, onLongClick = onLongClick),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Poster on the right (start side in RTL).
            PosterImage(
                posterPath = item.posterPath,
                title = item.displayTitle,
                modifier = Modifier.size(width = 84.dp, height = 126.dp),
                onClick = onClick,
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        bidi(item.displayTitle),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f),
                    )
                    RatingPill(item.rating)
                }
                val english = item.titleEn.ifBlank { item.originalTitle }
                if (english.isNotBlank() && english != item.displayTitle) {
                    Text(bidi(english), style = MaterialTheme.typography.bodyMedium)
                }
                if (!characterLine.isNullOrBlank()) {
                    Text(
                        bidi("בתפקיד: " + characterLine),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
                val meta = mutableListOf<String>()
                if (item.type == TitleType.MOVIE_COLLECTION) meta += "סדרת סרטים"
                item.year?.let { meta += it.toString() }
                progressText(item)?.let { meta += it }
                if (meta.isNotEmpty()) {
                    Text(meta.joinToString(" · "), style = MaterialTheme.typography.bodyLarge)
                }
                if (item.notes.isNotBlank()) {
                    Text(
                        item.notes,
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (item.status == WatchStatus.DROPPED && !item.dropReason.isNullOrBlank()) {
                    Text("פרשתי: " + item.dropReason, style = MaterialTheme.typography.bodyMedium)
                }
                if (!item.recommendedBy.isNullOrBlank()) {
                    Text("מי המליץ לי: " + item.recommendedBy, style = MaterialTheme.typography.bodyMedium)
                }
                if (!item.providersIL.isEmpty) {
                    Text(
                        "איפה לצפות: " + item.providersIL.allNames.joinToString(", "),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
                TagRow(titleTags(item))
            }
        }
    }
}

fun progressText(item: TitleItem): String? {
    if (item.type != TitleType.SERIES) return null
    val season = item.season ?: return null
    return buildString {
        append("עונה ").append(season)
        item.episode?.let { append(" · פרק ").append(it) }
        if (item.seasonCompleted) append(" · הושלמה")
    }
}

// ---------------------------------------------------------------- series / movies tabs

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun TitleListScreen(controller: AppController, preferences: AppPreferences, type: TitleType) {
    val scope = rememberCoroutineScope()
    var statusFilter by remember(type) { mutableStateOf<WatchStatus?>(null) }
    var quickMenuItem by remember { mutableStateOf<TitleItem?>(null) }
    var deleteItem by remember { mutableStateOf<TitleItem?>(null) }
    var shareItem by remember { mutableStateOf<TitleItem?>(null) }
    var deletedIndex by remember { mutableStateOf<Int?>(null) }
    val listState = rememberLazyListState()

    val all = controller.items.filter {
        !it.deleted && TitleLists.belongsToTab(it.type, type) &&
            it.status != WatchStatus.WANT
    }
    val query = controller.searchQuery.trim()
    val filtered = TitleLists.visibleItems(all, statusFilter, query)
    val sorted = TitleSorting.sort(filtered, preferences.sortMode)

    // After deletion, settle on the next item without jumping (QA-30).
    LaunchedEffect(sorted.size, deletedIndex) {
        val index = deletedIndex ?: return@LaunchedEffect
        val target = DeleteFlow.indexAfterDelete(index, sorted.size + 1)
        if (target >= 0) listState.animateScrollToItem(target)
        deletedIndex = null
    }

    Column(modifier = Modifier.fillMaxSize()) {
        if (controller.loadError != null) {
            Text(
                controller.loadError!!,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            )
        }
        // One scrollable filter row (mockup 01): הכול, statuses, חוזרות בקרוב.
        val filterStatuses = statusesFor(type)
            .filter { it != WatchStatus.WANT && it != WatchStatus.NOT_FOR_ME }
        val filterLabels = listOf("הכול") + filterStatuses.map { it.hebrew } +
            if (type == TitleType.SERIES) listOf("חוזרות בקרוב") else emptyList()
        val selectedFilterIndex = when {
            statusFilter == null -> 0
            else -> 1 + filterStatuses.indexOf(statusFilter)
        }
        LazyRow(
            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp),
        ) {
            items(filterLabels.indices.toList()) { index ->
                SoftChip(
                    selected = index == selectedFilterIndex,
                    label = filterLabels[index],
                    onClick = {
                        when {
                            index == 0 -> statusFilter = null
                            type == TitleType.SERIES && index == filterLabels.lastIndex ->
                                controller.navigate(Screen.Returning)
                            else -> {
                                val status = filterStatuses[index - 1]
                                statusFilter = if (statusFilter == status) null else status
                            }
                        }
                    },
                )
            }
        }
        // One compact sort row: count on the right, dropdown on the left.
        var sortMenuOpen by remember { mutableStateOf(false) }
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                TitleLists.countLabel(sorted.size, type),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            Box {
                Surface(
                    modifier = Modifier.clip(RoundedCornerShape(50))
                        .clickable { sortMenuOpen = true },
                    shape = RoundedCornerShape(50),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            Icons.Filled.Sort,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                            tint = MaterialTheme.colorScheme.primary,
                        )
                        Text(
                            "מיון: " + preferences.sortMode.shortHebrew,
                            maxLines = 1,
                            softWrap = false,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                            style = MaterialTheme.typography.labelLarge,
                        )
                        Icon(
                            Icons.Filled.KeyboardArrowDown,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                            tint = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
                DropdownMenu(
                    expanded = sortMenuOpen,
                    onDismissRequest = { sortMenuOpen = false },
                ) {
                    SortMode.entries.forEach { mode ->
                        DropdownMenuItem(
                            text = {
                                Text(
                                    mode.hebrew,
                                    maxLines = 1,
                                    softWrap = false,
                                    fontWeight = if (preferences.sortMode == mode) {
                                        FontWeight.Bold
                                    } else {
                                        FontWeight.Normal
                                    },
                                )
                            },
                            leadingIcon = if (preferences.sortMode == mode) {
                                { Icon(Icons.Filled.Check, contentDescription = null) }
                            } else {
                                null
                            },
                            onClick = {
                                sortMenuOpen = false
                                scope.launch {
                                    controller.prefsStore.setSortMode(mode)
                                    controller.repository.savePreferences(
                                        preferences.copy(sortMode = mode),
                                    )
                                }
                            },
                        )
                    }
                }
            }
        }

        if (controller.loading) {
            EmptyMessage("טוען את הרשימה…")
        } else if (sorted.isEmpty()) {
            EmptyMessage(
                when {
                    query.isNotBlank() -> "לא נמצא כותר שמתאים לחיפוש."
                    statusFilter != null ->
                        "עוד לא סימנת " + (if (type == TitleType.SERIES) "סדרות" else "סרטים") +
                            " כ«" + statusFilter!!.hebrew + "»."
                    type == TitleType.SERIES -> "עוד אין סדרות ברשימה. לחץ על + כדי להוסיף."
                    else -> "עוד אין סרטים ברשימה. לחץ על + כדי להוסיף."
                },
            )
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(vertical = 12.dp),
            ) {
                itemsIndexed(sorted, key = { _, item -> item.tmdbKey }) { _, item ->
                    TitleCard(
                        item = item,
                        onClick = { controller.openDetails(item) },
                        onLongClick = { quickMenuItem = item },
                    )
                }
            }
        }
    }

    quickMenuItem?.let { item ->
        QuickMenuDialog(
            controller = controller,
            item = item,
            onDismiss = { quickMenuItem = null },
            onShare = { shareItem = item; quickMenuItem = null },
            onDelete = {
                deletedIndex = sorted.indexOfFirst { it.tmdbKey == item.tmdbKey }
                deleteItem = item
                quickMenuItem = null
            },
        )
    }
    deleteItem?.let { item ->
        DeleteConfirmationDialog(
            item = item,
            onDismiss = { deleteItem = null; deletedIndex = null },
            onConfirm = {
                controller.deleteItem(item)
                deleteItem = null
            },
        )
    }
    shareItem?.let { item ->
        WhatsappShareDialog(item = item, onDismiss = { shareItem = null })
    }
}

/** Long-press quick menu: same actions as everywhere else (decision 4). */
@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun QuickMenuDialog(
    controller: AppController,
    item: TitleItem,
    onDismiss: () -> Unit,
    onShare: () -> Unit,
    onDelete: () -> Unit,
) {
    var rating by remember(item.tmdbKey) { mutableStateOf(item.rating) }
    OpaqueAppDialog(
        title = item.displayTitle,
        onDismiss = onDismiss,
        dismissText = "סגור",
    ) {
        Column(
            modifier = Modifier.navigationBarsPadding().verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            SectionTitle("סטטוס")
            StatusDropdown(
                current = item.status,
                options = statusesFor(item.type),
                onSelect = { status ->
                    controller.saveItem(
                        item.copy(status = status, updatedAt = System.currentTimeMillis()),
                        listOf("status"),
                    )
                    onDismiss()
                },
            )
            RatingPicker(rating = rating, onRatingChange = { rating = it })
            PrimaryActionButton("שמור ציון", onClick = {
                controller.saveItem(
                    item.copy(rating = rating, updatedAt = System.currentTimeMillis()),
                    listOf("rating"),
                )
                onDismiss()
            })
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                SecondaryActionButton("פרטים מלאים", onClick = {
                    onDismiss()
                    controller.openDetails(item)
                })
                SecondaryActionButton("שתף לווטסאפ", onClick = onShare)
                SecondaryActionButton("מחיקה", onClick = onDelete)
            }
        }
    }
}

// ---------------------------------------------------------------- want to watch

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun WantScreen(controller: AppController, preferences: AppPreferences) {
    var typeFilter by remember { mutableStateOf<TitleType?>(null) }
    var filters by remember { mutableStateOf(WantFilters()) }
    var showFilters by remember { mutableStateOf(false) }
    var quickRatingItem by remember { mutableStateOf<TitleItem?>(null) }
    var quickMenuItem by remember { mutableStateOf<TitleItem?>(null) }
    var deleteItem by remember { mutableStateOf<TitleItem?>(null) }
    var shareItem by remember { mutableStateOf<TitleItem?>(null) }

    val query = controller.searchQuery.trim()
    val selectedType = typeFilter
    val items = TitleSorting.sort(
        controller.items.filter { item ->
            !item.deleted && item.status == WatchStatus.WANT &&
                (selectedType == null || TitleLists.belongsToTab(item.type, selectedType)) &&
                filters.matches(item) &&
                (query.isBlank() ||
                    item.displayTitle.contains(query, true) ||
                    item.titleEn.contains(query, true))
        },
        SortMode.RECENT,
    )

    Column(modifier = Modifier.fillMaxSize()) {
        LazyRow(
            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp),
        ) {
            item {
                SoftChip(
                    selected = typeFilter == null,
                    label = "הכול",
                    onClick = { typeFilter = null },
                )
            }
            item {
                SoftChip(
                    selected = typeFilter == TitleType.SERIES,
                    label = "סדרות",
                    onClick = { typeFilter = TitleType.SERIES },
                )
            }
            item {
                SoftChip(
                    selected = typeFilter == TitleType.MOVIE,
                    label = "סרטים",
                    onClick = {
                        typeFilter = if (typeFilter == TitleType.MOVIE) null else TitleType.MOVIE
                    },
                )
            }
            item {
                SoftChip(
                    selected = filters.activeCount > 0,
                    label = "סינון" +
                        if (filters.activeCount > 0) " (" + filters.activeCount + ")" else "",
                    icon = Icons.Filled.Tune,
                    onClick = { showFilters = true },
                )
            }
        }
        Text(
            items.size.toString() + " כותרים",
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
        )

        if (controller.loading) {
            EmptyMessage("טוען את הרשימה…")
        } else if (items.isEmpty()) {
            EmptyMessage("אין כותרים ברשימת «רוצה לראות». לחץ על + כדי להוסיף.")
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(vertical = 12.dp),
            ) {
                itemsIndexed(items, key = { _, item -> item.tmdbKey }) { _, item ->
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        TitleCard(
                            item = item,
                            onClick = { controller.openDetails(item) },
                            onLongClick = { quickMenuItem = item },
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (item.type == TitleType.SERIES) {
                                SecondaryActionButton("התחלתי לצפות", onClick = {
                                    controller.saveItem(
                                        WantFlow.markStarted(item, System.currentTimeMillis()),
                                        listOf("status"),
                                        "«" + item.displayTitle + "» עבר ל«צופה עכשיו»",
                                    )
                                })
                            }
                            PrimaryActionButton("ראיתי", onClick = {
                                // Decision 3: mark watched, then immediately quick rating.
                                val result = WantFlow.markWatched(
                                    item, LocalDate.now(), System.currentTimeMillis(),
                                )
                                controller.saveItem(result.item, listOf("status", "watchedMonth", "watchedYear"))
                                if (result.openQuickRating) quickRatingItem = result.item
                            })
                        }
                    }
                }
            }
        }
    }

    if (showFilters) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showFilters = false },
            sheetState = sheetState,
            containerColor = Color.White,
            contentColor = OpaqueOnSurface,
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().navigationBarsPadding()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                SectionTitle("סינון")
                Text("ז׳אנר", fontWeight = FontWeight.Bold)
                ChipFlow(
                    options = listOf("מתח", "דרמה", "קומדיה", "דוקו"),
                    selected = filters.genre,
                    onSelect = { filters = filters.copy(genre = it) },
                )
                SoftChip(
                    selected = filters.excludeHorror,
                    label = "בלי אימה",
                    onClick = { filters = filters.copy(excludeHorror = !filters.excludeHorror) },
                )
                Text("אורך", fontWeight = FontWeight.Bold)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    LengthCategories.OPTIONS.forEach { (value, label) ->
                        SoftChip(
                            selected = filters.lengthCategory == value,
                            label = label,
                            onClick = {
                                filters = filters.copy(
                                    lengthCategory = if (filters.lengthCategory == value) null else value,
                                )
                            },
                        )
                    }
                }
                Text("חברת צפייה", fontWeight = FontWeight.Bold)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    listOf("together" to "צפייה משותפת", "alone" to "לבד").forEach { (value, label) ->
                        SoftChip(
                            selected = filters.companyFit == value,
                            label = label,
                            onClick = {
                                filters = filters.copy(
                                    companyFit = if (filters.companyFit == value) null else value,
                                )
                            },
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PrimaryActionButton("החל סינון", onClick = { showFilters = false })
                    SecondaryActionButton("נקה סינון", onClick = { filters = WantFilters() })
                }
            }
        }
    }

    quickRatingItem?.let { item ->
        QuickRatingDialog(
            item = item,
            onDismiss = { quickRatingItem = null },
            onSave = { rating, note ->
                controller.saveItem(
                    WantFlow.applyQuickRating(item, rating, note, System.currentTimeMillis()),
                    listOf("rating", "notes"),
                    "נשמר",
                )
                quickRatingItem = null
            },
        )
    }
    quickMenuItem?.let { item ->
        QuickMenuDialog(
            controller = controller,
            item = item,
            onDismiss = { quickMenuItem = null },
            onShare = { shareItem = item; quickMenuItem = null },
            onDelete = { deleteItem = item; quickMenuItem = null },
        )
    }
    deleteItem?.let { item ->
        DeleteConfirmationDialog(
            item = item,
            onDismiss = { deleteItem = null },
            onConfirm = { controller.deleteItem(item); deleteItem = null },
        )
    }
    shareItem?.let { item -> WhatsappShareDialog(item = item, onDismiss = { shareItem = null }) }
}

// ---------------------------------------------------------------- Tarbuti tab

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun TarbutiScreen(controller: AppController) {
    var mode by remember { mutableStateOf("recommend") }
    Column(modifier = Modifier.fillMaxSize()) {
        SegmentedControl(
            labels = listOf("בקש המלצה", "בדוק כותר"),
            selectedIndex = if (mode == "recommend") 0 else 1,
            onSelect = { mode = if (it == 0) "recommend" else "check_title" },
            icons = listOf(Icons.Filled.AutoAwesome, Icons.Filled.Search),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
            fillWidth = true,
        )
        if (mode == "recommend") {
            TarbutiRecommendMode(controller)
        } else {
            TarbutiCheckTitleMode(controller)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
private fun TarbutiRecommendMode(controller: AppController) {
    var type by remember { mutableStateOf<TitleType?>(null) }
    var genre by remember { mutableStateOf<String?>(null) }
    var excludeHorror by remember { mutableStateOf(false) }
    var length by remember { mutableStateOf<String?>(null) }
    var mood by remember { mutableStateOf<String?>(null) }
    var company by remember { mutableStateOf<String?>(null) }
    var showHistory by remember { mutableStateOf(false) }
    var feedbackFor by remember { mutableStateOf<Recommendation?>(null) }

    val ordered = RecommendationOrdering.sort(controller.recommendations)
    val latest = ordered.firstOrNull()
    val waiting = controller.requests.any {
        it.mode == "recommend" && (it.status == "requested" || it.status == "sent_to_tarbuti")
    }
    val listState = rememberLazyListState()
    var highlightedId by remember { mutableStateOf<String?>(null) }

    // «חדש» first; on opening, scroll to the first new one and highlight it (QA-27).
    LaunchedEffect(ordered.map { it.id to it.isNew }) {
        val firstNew = RecommendationOrdering.firstNewIndex(controller.recommendations)
        if (firstNew >= 0) {
            highlightedId = ordered[firstNew].id
            listState.animateScrollToItem(firstNew + 1)
            delay(2500)
            controller.recommendations.filter { it.isNew }
                .forEach { controller.markRecommendationSeen(it.id) }
            highlightedId = null
        }
    }

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(vertical = 12.dp),
    ) {
        item {
            SectionCard {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("סוג", fontWeight = FontWeight.Bold, modifier = Modifier.width(72.dp))
                    SoftChip(
                        selected = type == TitleType.SERIES,
                        label = "סדרה",
                        onClick = { type = if (type == TitleType.SERIES) null else TitleType.SERIES },
                    )
                    SoftChip(
                        selected = type == TitleType.MOVIE,
                        label = "סרט",
                        onClick = { type = if (type == TitleType.MOVIE) null else TitleType.MOVIE },
                    )
                }
                Text("ז׳אנר", fontWeight = FontWeight.Bold)
                ChipFlow(
                    options = listOf("מתח", "דרמה", "קומדיה", "דוקו"),
                    selected = genre,
                    onSelect = { genre = it },
                )
                SoftChip(
                    selected = excludeHorror,
                    label = "בלי אימה",
                    onClick = { excludeHorror = !excludeHorror },
                )
                Text("אורך ומצב רוח", fontWeight = FontWeight.Bold)
                ChipFlow(
                    options = listOf("קצר", "מיני־סדרה", "ארוך", "קליל", "מותח", "מרגש", "מצחיק"),
                    selected = mood ?: length,
                    onSelect = { selected ->
                        if (selected in listOf("קצר", "מיני־סדרה", "ארוך")) {
                            length = selected; mood = null
                        } else {
                            mood = selected; length = null
                        }
                    },
                )
                Text("עם מי צופים", fontWeight = FontWeight.Bold)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    SoftChip(
                        selected = company == "alone",
                        label = "לבד",
                        onClick = { company = if (company == "alone") null else "alone" },
                    )
                    SoftChip(
                        selected = company == "with_sharon",
                        label = "עם שרון",
                        onClick = { company = if (company == "with_sharon") null else "with_sharon" },
                    )
                }
                PrimaryActionButton(
                    "בקש המלצה מתרבותי",
                    onClick = {
                        controller.createRequest(
                            RecommendationRequest(
                                mode = "recommend",
                                type = type,
                                mood = mood,
                                length = length,
                                genres = listOfNotNull(genre),
                                excludeHorror = excludeHorror,
                                company = company,
                                status = "requested",
                                origin = "app",
                                createdAt = System.currentTimeMillis(),
                            ),
                            "הבקשה נשלחה לתרבותי, ההמלצה תופיע כאן",
                        )
                    },
                    modifier = Modifier.fillMaxWidth().height(56.dp),
                )
                if (waiting) {
                    Text(
                        "הבקשה נשלחה לתרבותי, ההמלצה תופיע כאן",
                        style = MaterialTheme.typography.bodyLarge,
                    )
                }
                if (latest == null && !waiting) {
                    Text(
                        "עוד אין המלצות. בקש המלצה כשיתחשק לך לראות משהו.",
                        style = MaterialTheme.typography.bodyLarge,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
            }
        }
        itemsIndexed(ordered, key = { _, rec -> rec.id }) { _, recommendation ->
            RecommendationCard(
                controller = controller,
                recommendation = recommendation,
                highlighted = highlightedId == recommendation.id,
                onFeedback = { feedbackFor = recommendation },
                onAnother = {
                    controller.createRequest(
                        RecommendationRequest(
                            mode = "recommend",
                            type = type,
                            mood = mood,
                            length = length,
                            genres = listOfNotNull(genre),
                            excludeHorror = excludeHorror,
                            company = company,
                            previousRecIds = ordered.map { it.id },
                            status = "requested",
                            origin = "app",
                            createdAt = System.currentTimeMillis(),
                        ),
                        "ביקשתי מתרבותי המלצה נוספת",
                    )
                },
            )
        }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SecondaryActionButton(
                    if (showHistory) "סגור היסטוריית בקשות" else "היסטוריית בקשות",
                    onClick = { showHistory = !showHistory },
                )
                if (showHistory) {
                    if (controller.requests.isEmpty()) {
                        Text("עוד אין בקשות קודמות.")
                    }
                    controller.requests.sortedByDescending { it.createdAt }.forEach { request ->
                        Text(
                            requestSummary(request),
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.fillMaxWidth()
                                .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(10.dp))
                                .padding(12.dp),
                        )
                    }
                }
            }
        }
    }

    feedbackFor?.let { recommendation ->
        FeedbackDialog(
            onDismiss = { feedbackFor = null },
            onSend = { feedback ->
                controller.createRequest(
                    RecommendationRequest(
                        mode = "recommend",
                        previousRecIds = listOf(recommendation.id),
                        feedback = listOf(feedback),
                        status = "requested",
                        origin = "app",
                        createdAt = System.currentTimeMillis(),
                    ),
                    "הפידבק נשלח לתרבותי",
                )
                feedbackFor = null
            },
        )
    }
}

private fun requestSummary(request: RecommendationRequest): String {
    val parts = mutableListOf<String>()
    parts += if (request.mode == "check_title") {
        "בדוק כותר: " + (request.titleToCheckHe ?: request.titleToCheckEn ?: "")
    } else {
        "בקש המלצה"
    }
    request.type?.let { parts += it.hebrew }
    if (request.genres.isNotEmpty()) parts += request.genres.joinToString(", ")
    request.mood?.let { parts += it }
    request.length?.let { parts += it }
    if (request.company == "with_sharon") parts += "עם שרון"
    if (request.feedback.isNotEmpty()) parts += "פידבק: " + request.feedback.joinToString("; ")
    parts += when (request.status) {
        "answered" -> "נענתה"
        "failed" -> "נכשלה"
        else -> "ממתינה לתשובה"
    }
    return parts.joinToString(" · ")
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun RecommendationCard(
    controller: AppController,
    recommendation: Recommendation,
    highlighted: Boolean = false,
    onFeedback: () -> Unit,
    onAnother: (() -> Unit)? = null,
    checkTitleMode: Boolean = false,
) {
    val context = LocalContext.current
    val draft = remember(recommendation.id) { recommendation.toDraftItem() }
    Card(
        modifier = Modifier.fillMaxWidth()
            .then(
                if (highlighted) {
                    Modifier.border(3.dp, StatusColors.newBadge, RoundedCornerShape(16.dp))
                } else {
                    Modifier
                },
            ),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                PosterImage(
                    posterPath = recommendation.posterPath,
                    title = recommendation.displayTitle,
                    modifier = Modifier.size(width = 96.dp, height = 144.dp),
                    onClick = { controller.openDetails(draft) },
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            bidi(recommendation.displayTitle),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        if (recommendation.isNew) {
                            TagRow(listOf("חדש" to StatusColors.newBadge))
                        }
                    }
                    if (recommendation.titleEn.isNotBlank() &&
                        recommendation.titleEn != recommendation.displayTitle
                    ) {
                        Text(bidi(recommendation.titleEn), style = MaterialTheme.typography.bodyMedium)
                    }
                    val meta = mutableListOf(recommendation.type.hebrew)
                    recommendation.year?.let { meta += it.toString() }
                    recommendation.tmdbRating?.let { meta += "TMDB " + Ratings.formatTmdb(it) }
                    TmdbTags.durationText(draft)?.let { meta += it }
                    Text(meta.joinToString(" · "), style = MaterialTheme.typography.bodyLarge)
                    if (!recommendation.providersIL.isEmpty) {
                        Text(
                            "איפה לצפות: " + recommendation.providersIL.allNames.joinToString(", "),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                    MoridimTag(draft)
                }
            }
            if (recommendation.reasonHe.isNotBlank()) {
                ReasonBox(
                    reasonHe = recommendation.reasonHe,
                    title = if (checkTitleMode) "חוות הדעת של תרבותי" else "למה תרבותי המליץ",
                )
            }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                SecondaryActionButton(
                    if (ExternalLinks.hasTrailer(draft)) "טריילר ב־YouTube" else "חפש טריילר",
                    onClick = { openTrailer(context, draft) },
                )
                SecondaryActionButton("פתח במורידים", onClick = { openMoridim(context, draft) })
                SecondaryActionButton("פרטים", onClick = { controller.openDetails(draft) })
            }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                PrimaryActionButton("רוצה לראות", onClick = {
                    controller.saveItem(
                        draft.copy(
                            status = WatchStatus.WANT,
                            recommendedBy = "תרבותי",
                            updatedAt = System.currentTimeMillis(),
                            createdAt = System.currentTimeMillis(),
                        ),
                        listOf("status", "recommendedBy"),
                        "«" + recommendation.displayTitle + "» נוסף ל«רוצה לראות»",
                    )
                    controller.decideRecommendation(recommendation, "saved")
                })
                SecondaryActionButton("תן פידבק", onClick = onFeedback)
                if (onAnother != null) {
                    SecondaryActionButton("המלצה נוספת", onClick = onAnother)
                }
                if (checkTitleMode) {
                    SecondaryActionButton("לא בשבילי", onClick = {
                        controller.decideRecommendation(recommendation, "dismissed")
                        controller.toast("סומן «לא בשבילי»")
                    })
                }
            }
        }
    }
}

fun Recommendation.toDraftItem(): TitleItem = TitleItem(
    tmdbKey = tmdbKey,
    type = type,
    tmdbId = tmdbId,
    titleHe = titleHe,
    titleEn = titleEn,
    year = year,
    posterPath = posterPath,
    status = WatchStatus.WANT,
    recommendedBy = "תרבותי",
    providersIL = providersIL,
    trailerKey = trailerKey,
    availableOnMoridim = availableOnMoridim,
    moridimUrl = moridimUrl,
    tarbutiReason = reasonHe,
    source = "recommendation",
)

@Composable
fun FeedbackDialog(onDismiss: () -> Unit, onSend: (String) -> Unit) {
    var feedback by remember { mutableStateOf("") }
    OpaqueAppDialog(
        title = "פידבק לתרבותי",
        onDismiss = onDismiss,
        confirmText = "שלח פידבק",
        dismissText = "ביטול",
        onConfirm = { if (feedback.isNotBlank()) onSend(feedback.trim()) },
    ) {
        Column(
            modifier = Modifier.navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            ChipFlow(
                options = listOf("כבר ראיתי", "לא הסגנון שלי", "יותר קליל", "יותר מותח"),
                selected = feedback.ifBlank { null },
                onSelect = { feedback = it ?: "" },
            )
            OutlinedTextField(
                value = feedback,
                onValueChange = { feedback = it },
                label = { Text("מה חשבת על ההמלצה?") },
                modifier = Modifier.fillMaxWidth(),
                minLines = 2,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
private fun TarbutiCheckTitleMode(controller: AppController) {
    var query by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<TmdbSearchResult>>(emptyList()) }
    var selected by remember { mutableStateOf<TmdbSearchResult?>(null) }
    var question by remember { mutableStateOf("") }
    var searching by remember { mutableStateOf(false) }
    var searchError by remember { mutableStateOf<String?>(null) }
    var feedbackFor by remember { mutableStateOf<Recommendation?>(null) }
    val scope = rememberCoroutineScope()

    val answers = RecommendationOrdering.sort(
        controller.recommendations.filter { rec ->
            controller.requests.any { it.id == rec.requestId && it.mode == "check_title" }
        },
    )
    val waiting = controller.requests.any {
        it.mode == "check_title" && (it.status == "requested" || it.status == "sent_to_tarbuti")
    }

    LaunchedEffect(query) {
        if (query.trim().length < 2) {
            results = emptyList()
            return@LaunchedEffect
        }
        delay(300)
        searching = true
        searchError = null
        runCatching {
            val hebrew = controller.tmdb.search(query.trim(), "he-IL")
            if (hebrew.isNotEmpty()) hebrew else controller.tmdb.search(query.trim(), "en-US")
        }.onSuccess { results = it }
            .onFailure { error ->
                searchError = (error as? TmdbUnavailableException)?.message
                    ?: ServerFunctionConfig.OFFLINE_MESSAGE_HE
                if (error !is TmdbUnavailableException) {
                    ErrorReporter.report(controller.context, error, "tmdb_search_check_title")
                }
            }
        searching = false
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(vertical = 12.dp),
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it; selected = null },
                    label = { Text("שם הסדרה או הסרט ששמעת עליו") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                )
                if (searching) Text("מחפש…")
                searchError?.let { ErrorMessage(it) }
                results.forEach { result ->
                    Row(
                        modifier = Modifier.fillMaxWidth()
                            .background(
                                if (selected?.tmdbKey == result.tmdbKey) {
                                    MaterialTheme.colorScheme.primaryContainer
                                } else {
                                    MaterialTheme.colorScheme.surface
                                },
                                RoundedCornerShape(12.dp),
                            )
                            .padding(10.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        PosterImage(
                            result.posterPath, result.displayTitle,
                            Modifier.size(width = 48.dp, height = 72.dp),
                            onClick = { selected = result },
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(bidi(result.displayTitle), fontWeight = FontWeight.Bold)
                            Text(
                                listOfNotNull(result.type.hebrew, result.year?.toString())
                                    .joinToString(" · "),
                            )
                        }
                        SecondaryActionButton(
                            if (selected?.tmdbKey == result.tmdbKey) "נבחר" else "בחר",
                            onClick = { selected = result },
                        )
                    }
                }
                OutlinedTextField(
                    value = question,
                    onValueChange = { question = it },
                    label = { Text("שאלה חופשית לתרבותי (אופציונלי)") },
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 2,
                )
                PrimaryActionButton(
                    "בקש חוות דעת מתרבותי",
                    onClick = {
                        val chosen = selected
                        if (chosen == null && query.isBlank()) {
                            controller.toast("כתוב שם של כותר קודם")
                        } else {
                            controller.createRequest(
                                RecommendationRequest(
                                    mode = "check_title",
                                    type = chosen?.type,
                                    freeText = question.ifBlank { null },
                                    titleToCheckKey = chosen?.tmdbKey,
                                    titleToCheckHe = chosen?.titleHe ?: query.trim(),
                                    titleToCheckEn = chosen?.titleEn,
                                    status = "requested",
                                    origin = "app",
                                    createdAt = System.currentTimeMillis(),
                                ),
                                "הבקשה נשלחה לתרבותי, חוות הדעת תופיע כאן",
                            )
                        }
                    },
                    modifier = Modifier.fillMaxWidth().height(56.dp),
                )
                if (waiting) {
                    Text("הבקשה נשלחה לתרבותי, חוות הדעת תופיע כאן")
                }
            }
        }
        itemsIndexed(answers, key = { _, rec -> rec.id }) { _, recommendation ->
            RecommendationCard(
                controller = controller,
                recommendation = recommendation,
                onFeedback = { feedbackFor = recommendation },
                checkTitleMode = true,
            )
        }
    }

    feedbackFor?.let { recommendation ->
        FeedbackDialog(
            onDismiss = { feedbackFor = null },
            onSend = { feedback ->
                controller.createRequest(
                    RecommendationRequest(
                        mode = "check_title",
                        previousRecIds = listOf(recommendation.id),
                        feedback = listOf(feedback),
                        status = "requested",
                        origin = "app",
                        createdAt = System.currentTimeMillis(),
                    ),
                    "הפידבק נשלח לתרבותי",
                )
                feedbackFor = null
            },
        )
    }
}
