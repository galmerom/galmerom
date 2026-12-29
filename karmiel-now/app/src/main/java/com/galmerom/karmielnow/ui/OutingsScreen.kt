package com.galmerom.karmielnow.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Category
import androidx.compose.material.icons.outlined.Event
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material.icons.outlined.Straighten
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.galmerom.karmielnow.domain.Outing
import com.galmerom.karmielnow.domain.applyHeartsOnly
import com.galmerom.karmielnow.domain.applyHiddenFeed
import com.galmerom.karmielnow.domain.applyOnlyNew
import com.galmerom.karmielnow.domain.filterByDateRange
import com.galmerom.karmielnow.domain.filterFarmScreen
import com.galmerom.karmielnow.domain.filterOutings
import com.galmerom.karmielnow.domain.hidePureMotorized
import com.galmerom.karmielnow.domain.outingCardDescription
import com.galmerom.karmielnow.domain.outingDistanceText
import com.galmerom.karmielnow.domain.outingLocalityOrAddress
import com.galmerom.karmielnow.domain.outingWazeUrl
import com.galmerom.karmielnow.domain.outingHoursText
import com.galmerom.karmielnow.domain.sortRecommendedThenDistance
import com.galmerom.karmielnow.domain.splitNew
import com.galmerom.karmielnow.domain.tourWhenLabel
import com.galmerom.karmielnow.domain.toursForScreen
import com.galmerom.karmielnow.domain.visibleOutings

private val BANDS = listOf(
    "" to "הכל",
    "0-20" to "עד 20 ק״מ",
    "20-40" to "20–40 ק״מ",
    "40-60" to "40–60 ק״מ",
    "60-70 borderline" to "60–70 ק״מ",
)
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun OutingsScreen(
    kind: String,
    items: List<Outing>?,
    refreshing: Boolean,
    dotFloor: Long,
    galHidden: Set<String>,
    myHidden: Set<String>,
    hideNote: String?,
    onHide: (String, String, Boolean) -> Unit,
    onClearNote: () -> Unit,
) {
    val context = LocalContext.current
    var query by remember { mutableStateOf("") }
    var type by remember { mutableStateOf("") }
    var band by remember { mutableStateOf("") }
    var indoor by remember { mutableStateOf("") }
    var shabbat by remember { mutableStateOf("") }
    var region by remember { mutableStateOf("") }
    var hiddenOnly by remember { mutableStateOf(false) }
    var hideMotor by remember { mutableStateOf(true) }
    var hideFull by remember { mutableStateOf(true) }
    var onlyNew by remember { mutableStateOf(false) }
    var heartsOnly by remember { mutableStateOf(false) }
    var fromDate by remember { mutableStateOf<Long?>(null) }
    var toDate by remember { mutableStateOf<Long?>(null) }
    var selected by remember { mutableStateOf("") }
    val hearts = rememberFeedHearts("out-$kind")
    val feedHidden = rememberFeedHidden("out-$kind")
    var expanded by remember { mutableStateOf(setOf<String>()) }
    var zoom by remember { mutableStateOf<String?>(null) }
    var localNote by remember { mutableStateOf<String?>(null) }
    var showFilterSheet by remember { mutableStateOf(false) }
    // Per-screen view choice (R109-4): each outing kind is its own screen.
    val (compactView, toggleCompactView) = rememberCompactView("outings-$kind")
    val canHide = kind in setOf("park", "attraction", "museum", "farm")
    val source = items
    if (selected.isNotEmpty()) {
        val item = source?.firstOrNull { it.id == selected }
        if (item != null) {
            BackHandler { selected = "" }
            OutingDetail(item, expanded.contains(item.id), { expanded = toggleExpanded(expanded, item.id) }, { zoom = it }) { selected = "" }
            zoom?.let { ZoomImageScreen(url = it) { zoom = null } }
            return
        }
    }
    Column(Modifier.fillMaxSize().padding(horizontal = 12.dp)) {
        if (source == null) {
            EmptyNote(if (refreshing) "טוען…" else "אין מידע כרגע")
            return@Column
        }
        // Existing filters for this category, now behind one «סינון» button (R109-2).
        val regionOptions = listOf("" to "הכל") + source.map { it.region }.filter { it.isNotBlank() }.distinct().sorted().map { it to it }
        val typeOptions = listOf("" to "הכל") + source.map { it.type to it.typeLabel.ifBlank { it.type } }
            .filter { it.first.isNotBlank() }.distinct().sortedBy { it.second }
        val hasBand = kind != "tour" && source.any { it.band.isNotBlank() }
        val hasShabbat = kind != "tour" && source.any { it.openSaturday != null }
        val hasIndoor = kind != "tour" && source.any { it.indoorOutdoor.isNotBlank() }
        fun resetFilters() {
            type = ""; band = ""; indoor = ""; shabbat = ""; region = ""
            hiddenOnly = false; hideMotor = true; hideFull = true; onlyNew = false
            fromDate = null; toDate = null
        }
        val activeFilters = buildList {
            if (kind == "tour" && region.isNotBlank()) add(ActiveFilter("אזור: $region") { region = "" })
            if (kind != "tour" && type.isNotBlank()) {
                val label = typeOptions.firstOrNull { it.first == type }?.second ?: type
                add(ActiveFilter("סוג: $label") { type = "" })
            }
            if (hasBand && band.isNotBlank()) {
                val label = BANDS.firstOrNull { it.first == band }?.second ?: band
                add(ActiveFilter("מרחק: $label") { band = "" })
            }
            if (hasShabbat && shabbat == "yes") add(ActiveFilter("פתוח בשבת") { shabbat = "" })
            if (hasIndoor && indoor == "indoor") add(ActiveFilter("מקורה") { indoor = "" })
            if (kind == "attraction" && !hideMotor) add(ActiveFilter("רכבי שטח") { hideMotor = true })
            if (kind == "tour" && !hideFull) add(ActiveFilter("גם מלאים") { hideFull = true })
            if (kind == "tour" && (fromDate != null || toDate != null)) {
                add(ActiveFilter("תאריכים") { fromDate = null; toDate = null })
            }
            if (onlyNew) add(ActiveFilter("חדשים") { onlyNew = false })
            if (hiddenOnly) add(ActiveFilter("מוסתרים") { hiddenOnly = false })
        }
        val activeCount = activeFilterCount(
            listOf(
                kind == "tour" && region.isNotBlank(),
                kind != "tour" && type.isNotBlank(),
                hasBand && band.isNotBlank(),
                hasShabbat && shabbat == "yes",
                hasIndoor && indoor == "indoor",
                kind == "attraction" && !hideMotor,
                kind == "tour" && !hideFull,
                kind == "tour" && (fromDate != null || toDate != null),
                onlyNew,
                hiddenOnly,
            ),
        )
        FeedSearchBar(
            query,
            { query = it },
            "חיפוש לפי שם",
            heartsOnly,
            { heartsOnly = !heartsOnly },
            Modifier.padding(top = 8.dp),
            trailing = {
                UnifiedFilterButton(activeCount) { showFilterSheet = true }
                ViewSwitcher(compactView, toggleCompactView)
            },
        )
        ActiveFilterChips(activeFilters)
        val note = localNote ?: hideNote
        note?.let {
            Text(it, color = MaterialTheme.colorScheme.error)
            TextButton(onClick = { localNote = null; onClearNote() }) { Text("סגור") }
        }
        val now = System.currentTimeMillis()
        val union = galHidden + myHidden
        val filteredBase = if (kind == "tour") {
            filterByDateRange(toursForScreen(source, region, query, now, hideFull = hideFull), fromDate, toDate)
        } else {
            val filtered = filterOutings(source, type, band, indoor, shabbat, query, now)
            val motor = if (kind == "attraction") hidePureMotorized(filtered, hideMotor) else filtered
            val galFiltered = if (canHide) visibleOutings(motor, union, false) else motor
            sortRecommendedThenDistance(galFiltered)
        }
        val base = applyHiddenFeed(
            applyHeartsOnly(applyOnlyNew(filteredBase, onlyNew, { it.firstSeenAt }, dotFloor), heartsOnly, hearts.ids) { it.id },
            feedHidden.ids,
            hiddenOnly,
        ) { it.id }
        if (showFilterSheet) {
            UnifiedFilterSheet(
                resultLabel = if (kind == "tour") "הצג ${base.size} סיורים" else "הצג ${base.size} מקומות",
                onReset = { resetFilters() },
                onDismiss = { showFilterSheet = false },
            ) {
                if (kind == "tour") {
                    FilterSection("אזור", Icons.Outlined.Place) {
                        FilterChipGroup {
                            regionOptions.forEach { (id, label) ->
                                FilterOptionChip(label, region == id) { region = id }
                            }
                        }
                    }
                    FilterSection("תאריכים", Icons.Outlined.Event) {
                        FilterChipGroup {
                            DateRangeControls(fromDate, toDate, { fromDate = it }, { toDate = it })
                        }
                    }
                } else {
                    FilterSection("סוג", Icons.Outlined.Category) {
                        FilterChipGroup {
                            typeOptions.forEach { (id, label) ->
                                FilterOptionChip(label, type == id) { type = id }
                            }
                        }
                    }
                    if (hasBand) {
                        FilterSection("מרחק", Icons.Outlined.Straighten) {
                            FilterChipGroup {
                                BANDS.forEach { (id, label) ->
                                    FilterOptionChip(label, band == id) { band = id }
                                }
                            }
                        }
                    }
                    if (hasShabbat || hasIndoor || kind == "attraction") {
                        FilterSection("מאפיינים", Icons.Outlined.Tune) {
                            FilterChipGroup {
                                if (hasShabbat) {
                                    FilterOptionChip("פתוח בשבת", shabbat == "yes") {
                                        shabbat = if (shabbat == "yes") "" else "yes"
                                    }
                                }
                                if (hasIndoor) {
                                    FilterOptionChip("מקורה", indoor == "indoor") {
                                        indoor = if (indoor == "indoor") "" else "indoor"
                                    }
                                }
                                if (kind == "attraction") {
                                    FilterOptionChip("רכבי שטח", hideMotor) { hideMotor = !hideMotor }
                                }
                            }
                        }
                    }
                }
                FilterSection("הצגה", Icons.Outlined.Visibility) {
                    FilterChipGroup {
                        if (kind == "tour") {
                            FilterOptionChip("זמין", hideFull) { hideFull = !hideFull }
                        }
                        FilterOptionChip("חדשים", onlyNew) { onlyNew = !onlyNew }
                        FilterOptionChip("מוסתרים", hiddenOnly) { hiddenOnly = !hiddenOnly }
                    }
                }
            }
        }
        hearts.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        feedHidden.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        if (base.isEmpty()) {
            EmptyNote(
                when {
                    heartsOnly -> "אין לבבות בסינון הזה."
                    onlyNew -> "אין פריטים חדשים."
                    query.isNotBlank() || type.isNotBlank() || band.isNotBlank() || region.isNotBlank() -> "לא נמצאו תוצאות"
                    hiddenOnly -> "אין פריטים מוסתרים."
                    else -> "אין פריטים להצגה."
                },
            )
        }
        val (freshRaw, rest) = splitNew(base, { it.firstSeenAt }, dotFloor)
        val fresh = freshRaw.sortedByDescending { it.firstSeenAt ?: 0L }
        ScrollableFeed(Modifier.weight(1f)) {
            if (fresh.isNotEmpty()) {
                item(key = "new-header") { NewSectionHeader() }
                items(fresh, key = { "new-${it.id}" }) { item ->
                    OutingCardRow(kind, item, true, expanded, hiddenOnly, galHidden, hearts, feedHidden, shabbat == "yes", compactView, { selected = item.id }, { zoom = it }) {
                        expanded = it
                    }
                }
                item(key = "new-end") { NewSectionEnd() }
            }
            if (kind == "farm") {
                val farms = filterFarmScreen(rest, "farm")
                val wineries = filterFarmScreen(rest, "winery")
                if (farms.isNotEmpty()) {
                    item(key = "hdr-farm") { Text("משקים", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(vertical = 6.dp)) }
                    items(farms, key = { it.id }) { item ->
                        OutingCardRow(kind, item, false, expanded, hiddenOnly, galHidden, hearts, feedHidden, shabbat == "yes", compactView, { selected = item.id }, { zoom = it }) {
                            expanded = it
                        }
                    }
                }
                if (wineries.isNotEmpty()) {
                    item(key = "hdr-winery") { Text("יקבים", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(vertical = 6.dp)) }
                    items(wineries, key = { "w-${it.id}" }) { item ->
                        OutingCardRow(kind, item, false, expanded, hiddenOnly, galHidden, hearts, feedHidden, shabbat == "yes", compactView, { selected = item.id }, { zoom = it }) {
                            expanded = it
                        }
                    }
                }
            } else {
                items(rest, key = { it.id }) { item ->
                    OutingCardRow(kind, item, false, expanded, hiddenOnly, galHidden, hearts, feedHidden, shabbat == "yes", compactView, { selected = item.id }, { zoom = it }) {
                        expanded = it
                    }
                }
            }
        }
    }
    zoom?.let { ZoomImageScreen(url = it) { zoom = null } }
}

fun toggleExpanded(open: Set<String>, id: String): Set<String> =
    if (id in open) open - id else open + id

@Composable
private fun OutingCardRow(
    kind: String,
    item: Outing,
    isNew: Boolean,
    expanded: Set<String>,
    hiddenOnly: Boolean,
    galHidden: Set<String>,
    hearts: FeedHearts,
    feedHidden: FeedHidden,
    shabbatOnly: Boolean,
    compact: Boolean,
    onOpen: () -> Unit,
    onZoom: (String) -> Unit,
    onExpanded: (Set<String>) -> Unit,
) {
    OutingCard(
        kind,
        item,
        isNew,
        expanded.contains(item.id),
        hiddenOnly,
        galHidden,
        item.id in hearts.ids,
        { hearts.toggle(item.id) },
        { feedHidden.toggle(item.id, !hiddenOnly) },
        onOpen,
        shabbatOnly,
        compact,
        onZoom,
    ) { onExpanded(toggleExpanded(expanded, item.id)) }
}

private fun toggleHide(
    item: Outing,
    hiddenOnly: Boolean,
    galHidden: Set<String>,
    onHide: (String, String, Boolean) -> Unit,
    note: (String) -> Unit,
) {
    val screen = item.category.ifBlank { "park" }
    if (hiddenOnly) {
        if (item.id in galHidden) note("הפריט ברשימה של גל, אי אפשר להחזיר אותו")
        else onHide(screen, item.id, false)
    } else {
        onHide(screen, item.id, true)
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun OutingCard(
    kind: String,
    item: Outing,
    isNew: Boolean,
    expanded: Boolean,
    hiddenOnly: Boolean,
    galHidden: Set<String>,
    hearted: Boolean,
    onHeart: () -> Unit,
    onHide: () -> Unit,
    onOpen: () -> Unit,
    shabbatOnly: Boolean = false,
    compact: Boolean = false,
    onZoom: (String) -> Unit = {},
    onExpand: () -> Unit,
) {
    val context = LocalContext.current
    val locality = outingLocalityOrAddress(item)
    if (compact) {
        // Compact card (R109-4): small image, title and one detail line,
        // no separate action rows; tapping opens the full details.
        FeedCard(false, null) {
            Row(
                Modifier.fillMaxWidth().combinedClickable(onClick = onOpen),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    if (isNew) Text("חדש", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge)
                    FeedTitleRow(item.name, hearted, onHeart, titleModifier = Modifier.fillMaxWidth())
                    val detail = listOfNotNull(
                        locality.ifBlank { null },
                        if (kind == "tour") tourWhenLabel(item).ifBlank { null } else outingDistanceText(item),
                    ).joinToString(" · ")
                    if (detail.isNotBlank()) {
                        Text(
                            detail,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                if (item.imageUrl.isNotBlank()) {
                    SideThumbnail(item.imageUrl, 0, item.name, onOpen, width = 72.dp, height = 72.dp)
                }
            }
            if (hiddenOnly) {
                CardFeedActions(false, false, null, hiddenOnly, onHide)
                if (item.id in galHidden) {
                    Text("מוסתר ברשימה של גל", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        return
    }
    // Full card (R109-3): photo full width at the top of the white rounded
    // card, text below it, one pill action row at the bottom (R109-1).
    val cardDescription = outingCardDescription(item)
    var descriptionOverflow by remember(item.id, cardDescription) { mutableStateOf(false) }
    val canExpand = expanded || descriptionOverflow ||
        (item.description.isNotBlank() && item.longDesc.isNotBlank())
    FeedCard(false, null) {
        FullWidthPhoto(item.imageUrl, item.name) { onZoom(item.imageUrl) }
        Column(Modifier.fillMaxWidth().combinedClickable(onClick = onOpen)) {
            if (isNew) Text("חדש", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge)
            if (item.recommendedNow) {
                Text(
                    item.recommendedReason.ifBlank { "מומלץ עכשיו" },
                    color = MaterialTheme.colorScheme.primary,
                    style = MaterialTheme.typography.labelLarge,
                )
            }
            if (item.full) Text("האירוע מלא", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.labelLarge)
            FeedTitleRow(item.name, hearted, onHeart, titleModifier = Modifier.fillMaxWidth())
            if (locality.isNotBlank()) {
                Text(locality, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (kind == "tour") {
                val whenLabel = tourWhenLabel(item)
                if (whenLabel.isNotBlank()) Text(whenLabel, style = MaterialTheme.typography.bodyLarge)
                if (item.venue.isNotBlank()) Text(item.venue, style = MaterialTheme.typography.bodyMedium)
                if (item.guide.isNotBlank()) Text(item.guide, style = MaterialTheme.typography.bodyMedium)
            } else if (kind == "nature" && item.category == "trail") {
                val facts = listOfNotNull(
                    item.lengthKm?.let { "אורך $it ק״מ" },
                    item.difficulty.ifBlank { null }?.let { "קושי $it" },
                    item.duration.ifBlank { null },
                )
                if (facts.isNotEmpty()) Text(facts.joinToString(" · "), style = MaterialTheme.typography.bodyMedium)
            }
            outingDistanceText(item)?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
            if (kind != "tour") {
                // Saturday hours while filtering by Shabbat (R4-2).
                val hours = if (shabbatOnly && item.hoursSaturday.isNotBlank()) {
                    "שבת ${item.hoursSaturday}"
                } else {
                    outingHoursText(item)
                }
                hours?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
            }
            if (item.price.isNotBlank()) Text(item.price, style = MaterialTheme.typography.bodyMedium)
            if (cardDescription.isNotBlank()) {
                // Collapsed: first two lines, falling back to longDesc (R109-19).
                Text(
                    cardDescription,
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = if (expanded) Int.MAX_VALUE else 2,
                    overflow = TextOverflow.Ellipsis,
                    onTextLayout = { layout ->
                        if (!expanded) descriptionOverflow = layout.hasVisualOverflow
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            if (expanded && item.description.isNotBlank() && item.longDesc.isNotBlank()) {
                Text(item.longDesc, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.fillMaxWidth())
            }
        }
        val link = if (kind == "tour" || item.category == "trail") item.url else item.website
        val wazeUrl = outingWazeUrl(item)
        ActionPillRow {
            if (wazeUrl.isNotBlank()) WazeButton(wazeUrl = wazeUrl)
            if (item.phone.isNotBlank()) {
                CallPill(onClick = {
                    context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:${item.phone}")))
                })
            }
            SharePill(onClick = {
                shareText(
                    context,
                    listOf(item.name, locality, link.ifBlank { wazeUrl })
                        .filter { it.isNotBlank() }
                        .joinToString("\n"),
                )
            })
            if (link.isNotBlank()) {
                WebsitePill(
                    label = if (kind == "tour") "להרשמה" else if (item.category == "trail") "למקור" else "לאתר",
                    onClick = { openHttp(context, link) },
                )
            }
        }
        CardFeedActions(
            expanded = expanded,
            canExpand = canExpand,
            onExpand = if (canExpand) onExpand else null,
            hiddenOnly = hiddenOnly,
            onHide = onHide,
        )
        if (hiddenOnly && item.id in galHidden) {
            Text("מוסתר ברשימה של גל", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun OutingDetail(
    item: Outing,
    expanded: Boolean,
    onExpand: () -> Unit,
    onZoom: (String) -> Unit,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val scroll = rememberScrollState()
    Box(Modifier.fillMaxSize()) {
    Column(Modifier.fillMaxSize().verticalScroll(scroll).padding(16.dp)) {
        TextButton(onClick = onBack) { Text("חזרה") }
        if (item.imageUrl.isNotBlank()) FitPoster(item.imageUrl, 0, item.name) { onZoom(item.imageUrl) }
        Text(item.name, style = MaterialTheme.typography.headlineSmall, modifier = Modifier.fillMaxWidth())
        if (item.typeLabel.isNotBlank()) Text(item.typeLabel, color = MaterialTheme.colorScheme.primary)
        if (item.town.isNotBlank()) Text(item.town)
        if (item.address.isNotBlank()) Text(item.address)
        outingDistanceText(item)?.let { Text(it) }
        outingHoursText(item)?.let { Text(it) }
        if (item.price.isNotBlank()) Text(item.price)
        if (item.phone.isNotBlank()) Text(item.phone)
        if (item.description.isNotBlank()) Text(item.description, modifier = Modifier.fillMaxWidth())
        val whenLabel = if (item.category == "tour") tourWhenLabel(item) else ""
        if (whenLabel.isNotBlank()) Text(whenLabel)
        if (item.venue.isNotBlank()) Text(item.venue)
        if (item.guide.isNotBlank()) Text(item.guide)
        if (item.full) Text("האירוע מלא", color = MaterialTheme.colorScheme.error)
        val link = item.url.ifBlank { item.website }
        ActionPillRow {
            val wazeUrl = outingWazeUrl(item)
            if (wazeUrl.isNotBlank()) WazeButton(wazeUrl = wazeUrl)
            if (link.isNotBlank()) WebsitePill(label = "לקישור", onClick = { openHttp(context, link) })
        }
        if (item.longDesc.isNotBlank()) {
            TextButton(onClick = onExpand) { Text(if (expanded) "סגור הרחבה" else "הרחבה") }
            if (expanded) Text(item.longDesc, modifier = Modifier.fillMaxWidth())
        }
    }
    FeedScrollbar(scroll)
    }
}
