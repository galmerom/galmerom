package com.galmerom.karmielnow.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.galmerom.karmielnow.domain.Outing
import com.galmerom.karmielnow.domain.applyHeartsOnly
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
private val INDOOR = listOf("" to "הכל", "indoor" to "מקורה", "outdoor" to "בשטח", "both" to "גם וגם")
private val SHABBAT = listOf("" to "הכל", "yes" to "פתוח בשבת", "no" to "סגור בשבת")
private val FARM_MODE = listOf("" to "הכל", "farm" to "משקים", "winery" to "יקבים")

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
    var farmMode by remember { mutableStateOf("") }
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
        OutlinedTextField(
            query,
            { query = it },
            label = { Text("חיפוש לפי שם") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
        )
        FilterBar {
            if (kind == "farm") FilterMenu("משקים ויקבים", farmMode, FARM_MODE) { farmMode = it }
            if (kind == "tour") {
                val regions = listOf("" to "הכל") + source.map { it.region }.filter { it.isNotBlank() }.distinct().sorted().map { it to it }
                FilterMenu("אזור", region, regions) { region = it }
            } else {
                val types = listOf("" to "הכל") + source.map { it.type to it.typeLabel.ifBlank { it.type } }
                    .filter { it.first.isNotBlank() }.distinct().sortedBy { it.second }
                FilterMenu("סוג", type, types) { type = it }
                if (source.any { it.band.isNotBlank() }) FilterMenu("מרחק", band, BANDS) { band = it }
                if (kind == "attraction" && source.any { it.indoorOutdoor.isNotBlank() }) {
                    FilterMenu("מקורה או בשטח", indoor, INDOOR) { indoor = it }
                }
                if (kind == "attraction" && source.any { it.openSaturday != null }) {
                    FilterMenu("שבת", shabbat, SHABBAT) { shabbat = it }
                }
            }
            if (kind == "attraction") {
                FilterChipToggle("בלי רייזרים, ג'יפים וטרקטורונים", hideMotor) { hideMotor = !hideMotor }
            }
            if (kind == "tour") {
                FilterChipToggle("ללא מלאים", hideFull) { hideFull = !hideFull }
                DateRangeControls(fromDate, toDate, { fromDate = it }, { toDate = it })
            }
            FilterChipToggle("חדשים", onlyNew) { onlyNew = !onlyNew }
            FilterChipToggle("רק לבבות", heartsOnly) { heartsOnly = !heartsOnly }
            if (canHide) {
                TextButton(
                    onClick = { hiddenOnly = !hiddenOnly },
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                ) {
                    Text(
                        if (hiddenOnly) "מוסתרים בלבד" else "תצוגה רגילה",
                        maxLines = 1,
                        softWrap = false,
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            }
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
            val farmed = if (kind == "farm") filterFarmScreen(source, farmMode) else source
            val filtered = filterOutings(farmed, type, band, indoor, shabbat, query, now)
            val motor = if (kind == "attraction") hidePureMotorized(filtered, hideMotor) else filtered
            val visible = if (canHide) visibleOutings(motor, union, hiddenOnly) else motor
            sortRecommendedThenDistance(visible)
        }
        val base = applyHeartsOnly(applyOnlyNew(filteredBase, onlyNew, { it.firstSeenAt }, dotFloor), heartsOnly, hearts.ids) { it.id }
        hearts.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        if (base.isEmpty()) {
            EmptyNote(
                when {
                    heartsOnly -> "אין לבבות בסינון הזה."
                    onlyNew -> "אין פריטים חדשים."
                    query.isNotBlank() || type.isNotBlank() || band.isNotBlank() || region.isNotBlank() || farmMode.isNotBlank() -> "לא נמצאו תוצאות"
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
                    OutingCard(kind, item, true, expanded.contains(item.id), canHide, hiddenOnly, galHidden, item.id in hearts.ids, {
                        hearts.toggle(item.id)
                    }, {
                        toggleHide(item, hiddenOnly, galHidden, onHide) { localNote = it }
                    }, { selected = item.id }) { expanded = toggleExpanded(expanded, item.id) }
                }
                item(key = "new-end") { NewSectionEnd() }
            }
            items(rest, key = { it.id }) { item ->
                OutingCard(kind, item, false, expanded.contains(item.id), canHide, hiddenOnly, galHidden, item.id in hearts.ids, {
                    hearts.toggle(item.id)
                }, {
                    toggleHide(item, hiddenOnly, galHidden, onHide) { localNote = it }
                }, { selected = item.id }) { expanded = toggleExpanded(expanded, item.id) }
            }
        }
    }
}

fun toggleExpanded(open: Set<String>, id: String): Set<String> =
    if (id in open) open - id else open + id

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
    canHide: Boolean,
    hiddenOnly: Boolean,
    galHidden: Set<String>,
    hearted: Boolean,
    onHeart: () -> Unit,
    onLong: () -> Unit,
    onOpen: () -> Unit,
    onExpand: () -> Unit,
) {
    val context = LocalContext.current
    FeedCard(false, null) {
        HeartToggle(hearted, onHeart)
        Column(
            Modifier.combinedClickable(
                onClick = onOpen,
                onLongClick = { if (canHide) onLong() },
            ),
        ) {
            if (item.imageUrl.isNotBlank()) {
                FitPoster(item.imageUrl, 0, item.name, onOpen)
            }
            if (isNew) Text("חדש", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge)
            if (item.recommendedNow) {
                Text(
                    item.recommendedReason.ifBlank { "מומלץ עכשיו" },
                    color = MaterialTheme.colorScheme.primary,
                    style = MaterialTheme.typography.labelLarge,
                )
            }
            if (item.full) Text("האירוע מלא", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.labelLarge)
            Text(item.name, style = MaterialTheme.typography.titleMedium, modifier = Modifier.fillMaxWidth(), minLines = 1)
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
            if (kind != "tour") outingHoursText(item)?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
            if (item.price.isNotBlank()) Text(item.price, style = MaterialTheme.typography.bodyMedium)
            if (item.description.isNotBlank()) Text(item.description, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.fillMaxWidth())
        }
        if (item.wazeUrl.isNotBlank()) TextButton(onClick = { openHttp(context, item.wazeUrl) }) { Text("Waze") }
        val link = if (kind == "tour" || item.category == "trail") item.url else item.website
        if (link.isNotBlank()) {
            TextButton(onClick = { openHttp(context, link) }) {
                Text(if (kind == "tour") "להרשמה" else if (item.category == "trail") "למקור" else "לאתר")
            }
        }
        if (item.longDesc.isNotBlank()) {
            TextButton(onClick = onExpand) { Text(if (expanded) "סגור הרחבה" else "הרחבה") }
            if (expanded) Text(item.longDesc, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.fillMaxWidth())
        }
        if (canHide && hiddenOnly && item.id in galHidden) {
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
        if (item.wazeUrl.isNotBlank()) TextButton(onClick = { openHttp(context, item.wazeUrl) }) { Text("Waze") }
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
