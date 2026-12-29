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
import com.galmerom.karmielnow.domain.outingDistanceText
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
        FeedSearchBar(
            query,
            { query = it },
            "חיפוש לפי שם",
            heartsOnly,
            { heartsOnly = !heartsOnly },
            Modifier.padding(top = 8.dp),
        )
        FilterBar {
            if (kind == "tour") {
                val regions = listOf("" to "הכל") + source.map { it.region }.filter { it.isNotBlank() }.distinct().sorted().map { it to it }
                FilterMenu("אזור", region, regions) { region = it }
            } else {
                val types = listOf("" to "הכל") + source.map { it.type to it.typeLabel.ifBlank { it.type } }
                    .filter { it.first.isNotBlank() }.distinct().sortedBy { it.second }
                FilterMenu("סוג", type, types) { type = it }
                if (source.any { it.band.isNotBlank() }) FilterMenu("מרחק", band, BANDS) { band = it }
                // Quick filters (R4-1) in the existing row, for every outing
                // category that carries the data, not only attractions.
                if (source.any { it.openSaturday != null }) {
                    FilterChipToggle("פתוח בשבת", shabbat == "yes") {
                        shabbat = if (shabbat == "yes") "" else "yes"
                    }
                }
                if (source.any { it.indoorOutdoor.isNotBlank() }) {
                    FilterChipToggle("מקורה", indoor == "indoor") {
                        indoor = if (indoor == "indoor") "" else "indoor"
                    }
                }
            }
            if (kind == "attraction") {
                FilterChipToggle("רכבי שטח", hideMotor) { hideMotor = !hideMotor }
            }
            if (kind == "tour") {
                FilterChipToggle("זמין", hideFull) { hideFull = !hideFull }
                DateRangeControls(fromDate, toDate, { fromDate = it }, { toDate = it })
            }
            FilterChipToggle("חדשים", onlyNew) { onlyNew = !onlyNew }
            FilterChipToggle("מוסתרים", hiddenOnly) { hiddenOnly = !hiddenOnly }
        }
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
                    OutingCardRow(kind, item, true, expanded, hiddenOnly, galHidden, hearts, feedHidden, shabbat == "yes", { selected = item.id }) {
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
                        OutingCardRow(kind, item, false, expanded, hiddenOnly, galHidden, hearts, feedHidden, shabbat == "yes", { selected = item.id }) {
                            expanded = it
                        }
                    }
                }
                if (wineries.isNotEmpty()) {
                    item(key = "hdr-winery") { Text("יקבים", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(vertical = 6.dp)) }
                    items(wineries, key = { "w-${it.id}" }) { item ->
                        OutingCardRow(kind, item, false, expanded, hiddenOnly, galHidden, hearts, feedHidden, shabbat == "yes", { selected = item.id }) {
                            expanded = it
                        }
                    }
                }
            } else {
                items(rest, key = { it.id }) { item ->
                    OutingCardRow(kind, item, false, expanded, hiddenOnly, galHidden, hearts, feedHidden, shabbat == "yes", { selected = item.id }) {
                        expanded = it
                    }
                }
            }
        }
    }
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
    onOpen: () -> Unit,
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
    onExpand: () -> Unit,
) {
    val context = LocalContext.current
    FeedCard(false, null) {
        // Compact card (R4-2): full thumbnail on the side (left in RTL, so
        // composed after the details column); tapping the card opens details.
        Row(
            Modifier.fillMaxWidth().combinedClickable(onClick = onOpen),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Column(Modifier.weight(1f)) {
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
                if (item.town.isNotBlank()) {
                    Text(item.town, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
                if (item.description.isNotBlank()) {
                    Text(
                        item.description,
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = if (expanded) Int.MAX_VALUE else 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                if (expanded && item.longDesc.isNotBlank()) {
                    Text(item.longDesc, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.fillMaxWidth())
                }
            }
            if (item.imageUrl.isNotBlank()) {
                SideThumbnail(item.imageUrl, 0, item.name, onOpen, width = 110.dp, height = 110.dp)
            }
        }
        // Action row (R4-3): Waze, dialer and website, only with data.
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (item.wazeUrl.isNotBlank()) WazeButton(wazeUrl = item.wazeUrl)
            if (item.phone.isNotBlank()) {
                TextButton(onClick = {
                    context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:${item.phone}")))
                }) { Text(item.phone, maxLines = 1, softWrap = false) }
            }
            val link = if (kind == "tour" || item.category == "trail") item.url else item.website
            if (link.isNotBlank()) {
                TextButton(onClick = { openHttp(context, link) }) {
                    Text(
                        if (kind == "tour") "להרשמה" else if (item.category == "trail") "למקור" else "לאתר",
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            }
        }
        CardFeedActions(
            expanded = expanded,
            canExpand = item.longDesc.isNotBlank() || item.description.length > 120,
            onExpand = if (item.longDesc.isNotBlank() || item.description.length > 120) onExpand else null,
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
        WazeButton(wazeUrl = item.wazeUrl)
        val link = item.url.ifBlank { item.website }
        if (link.isNotBlank()) TextButton(onClick = { openHttp(context, link) }) { Text("לקישור") }
        if (item.longDesc.isNotBlank()) {
            TextButton(onClick = onExpand) { Text(if (expanded) "סגור הרחבה" else "הרחבה") }
            if (expanded) Text(item.longDesc, modifier = Modifier.fillMaxWidth())
        }
    }
    FeedScrollbar(scroll)
    }
}
