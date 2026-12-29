package com.galmerom.karmielnow.ui

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Category
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.galmerom.karmielnow.domain.SHABBAT_TYPE_OPTIONS
import com.galmerom.karmielnow.domain.asPlace
import com.galmerom.karmielnow.domain.averagesOf
import com.galmerom.karmielnow.domain.filterShabbatPlaces
import com.galmerom.karmielnow.domain.filterShabbatTrucks
import com.galmerom.karmielnow.domain.menuIsProcessing
import com.galmerom.karmielnow.domain.motzashPlaces
import com.galmerom.karmielnow.domain.ratingsFor
import com.galmerom.karmielnow.domain.shabbatHoursText
import com.galmerom.karmielnow.domain.shabbatLocalities
import com.galmerom.karmielnow.domain.shabbatPlaces
import com.galmerom.karmielnow.domain.shabbatShareText
import com.galmerom.karmielnow.domain.sortTrucks
import com.galmerom.karmielnow.domain.truckIsNew
import com.galmerom.karmielnow.domain.truckShabbatShareText
import com.galmerom.karmielnow.domain.truckVisible

/**
 * R6-1 tabs «בשבת» / «במוצאי שבת», shared by the food list and the
 * supermarket/pharmacy service pages. [motzash] is the selected tab.
 */
@Composable
fun ShabbatTabs(motzash: Boolean, onSelect: (Boolean) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp)
            .clip(RoundedCornerShape(50))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        ShabbatTab("בשבת", selected = !motzash, modifier = Modifier.weight(1f)) { onSelect(false) }
        ShabbatTab("במוצאי שבת", selected = motzash, modifier = Modifier.weight(1f)) { onSelect(true) }
    }
}

@Composable
private fun ShabbatTab(label: String, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Text(
        label,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
        textAlign = TextAlign.Center,
        maxLines = 1,
        softWrap = false,
        color = if (selected) {
            MaterialTheme.colorScheme.onPrimary
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        },
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(
                if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 10.dp),
    )
}

/**
 * R6-3 uniform action row for open-on-Shabbat cards: Waze, call (only when a
 * phone exists) and share of the place with its Shabbat hours.
 */
@Composable
fun ShabbatActionRow(
    name: String,
    address: String,
    phone: String,
    lat: Double?,
    lng: Double?,
    mapsUrl: String,
    hoursText: String,
) {
    val context = LocalContext.current
    val wazeUrl = when {
        lat != null && lng != null -> ""
        mapsUrl.contains("waze", ignoreCase = true) -> mapsUrl
        address.isNotBlank() ->
            "https://waze.com/ul?q=${Uri.encode(listOf(name, address).filter { it.isNotBlank() }.joinToString(" "))}&navigate=yes"
        else -> ""
    }
    // R109-1: shared action pills instead of bare text links.
    ActionPillRow {
        WazeButton(lat = lat, lng = lng, wazeUrl = wazeUrl)
        if (phone.isNotBlank()) {
            CallPill(onClick = {
                context.startActivity(
                    android.content.Intent(android.content.Intent.ACTION_DIAL, Uri.parse("tel:$phone")),
                )
            })
        }
        SharePill(onClick = {
            shareText(context, shabbatShareText(name, address, hoursText, lat, lng, mapsUrl))
        })
    }
}

/** R110-11/R110-12: Shabbat hours in a soft box with a clock icon, inside the card. */
@Composable
fun ShabbatHoursBox(hoursText: String) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(top = 8.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.primaryContainer)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(
            Icons.Outlined.Schedule,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onPrimaryContainer,
        )
        Text(
            hoursText,
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onPrimaryContainer,
        )
    }
}

@Composable
fun ShabbatScreen(
    uid: String,
    email: String,
    displayName: String,
    now: Long,
    refreshTick: Boolean,
    showDeals: Boolean = true,
    viewModel: FoodViewModel = viewModel(),
    trucksModel: TrucksViewModel = viewModel(),
) {
    val state by viewModel.state.collectAsState()
    val trucksState by trucksModel.state.collectAsState()
    var selected by rememberSaveable { mutableStateOf("") }
    var selectedTruck by rememberSaveable { mutableStateOf("") }
    var ratingFor by rememberSaveable { mutableStateOf("") }
    var heartsOnly by rememberSaveable { mutableStateOf(false) }
    var sheetFor by rememberSaveable { mutableStateOf("") }
    var dealPlace by rememberSaveable { mutableStateOf("") }
    var motzashTab by rememberSaveable { mutableStateOf(false) }
    var typeFilter by rememberSaveable { mutableStateOf("") }
    var localityFilter by rememberSaveable { mutableStateOf("") }
    var showFilterSheet by rememberSaveable { mutableStateOf(false) }
    val hearts = rememberFeedHearts("shabbat-food")
    LaunchedEffect(refreshTick) {
        if (!refreshTick) {
            viewModel.refresh()
            trucksModel.refresh()
        }
    }
    val averages = averagesOf(state.ratings)
    val shabbatList = com.galmerom.karmielnow.domain.applyHeartsOnly(shabbatPlaces(state.places, averages, now), heartsOnly, hearts.ids) { "place:${it.id}" }
    val motzashList = com.galmerom.karmielnow.domain.applyHeartsOnly(motzashPlaces(state.places, averages, now), heartsOnly, hearts.ids) { "place:${it.id}" }
    val shabbatTrucks = com.galmerom.karmielnow.domain.applyHeartsOnly(
        sortTrucks(trucksState.trucks.filter { it.openShabbat && truckVisible(it, now) }),
        heartsOnly,
        hearts.ids,
    ) { "truck:${it.id}" }
    val motzashTrucks = com.galmerom.karmielnow.domain.applyHeartsOnly(
        sortTrucks(trucksState.trucks.filter { it.openMotzash && truckVisible(it, now) }),
        heartsOnly,
        hearts.ids,
    ) { "truck:${it.id}" }
    // R6-1/R6-2: the selected tab decides the base lists; type and locality
    // filters then apply on top of the tab and the favorites filter.
    val tabPlaces = if (motzashTab) motzashList else shabbatList
    val tabTrucks = if (motzashTab) motzashTrucks else shabbatTrucks
    val localities = shabbatLocalities(tabPlaces, tabTrucks)
    val effectiveLocality = if (localityFilter.isBlank() || localityFilter in localities) localityFilter else ""
    val shown = filterShabbatPlaces(tabPlaces, typeFilter, effectiveLocality)
    val shownTrucks = filterShabbatTrucks(tabTrucks, typeFilter, effectiveLocality)
    val truck = trucksState.trucks.firstOrNull { it.id == selectedTruck && selectedTruck.isNotEmpty() }
    val place = state.places.firstOrNull { it.id == selected && selected.isNotEmpty() }
    if (truck != null) {
        BackHandler { selectedTruck = "" }
        TruckDetail(
            truck = truck,
            now = now,
            isNew = trucksState.openedBaseline?.let { truckIsNew(truck.firstSeen, it) } == true,
            email = email,
            pendingPlaces = trucksState.pendingPlaces,
            uploadProgress = trucksState.uploadLabel,
            photos = trucksModel,
            onBack = { selectedTruck = "" },
        )
    } else if (place != null) {
        BackHandler { selected = "" }
        PlaceDetail(
            place = place,
            ratings = ratingsFor(state.ratings, place.id),
            mine = state.ratings.firstOrNull { it.placeId == place.id && it.uid == uid },
            now = now,
            onBack = { selected = "" },
            onRate = { ratingFor = place.id },
            email = email,
            pendingPlaces = state.pendingPlaces,
            uploadProgress = state.uploadLabel,
            viewModel = viewModel,
            reviews = state.reviews.filter { it.placeId == place.id },
            onReviews = { sheetFor = place.id },
            dealChains = if (showDeals) com.galmerom.karmielnow.domain.chainsForPlace(place, state.dealIndex) else emptyList(),
            onDeals = { if (showDeals) dealPlace = place.id },
            showDeals = showDeals,
            dealsLoaded = state.dealsLoaded,
            myUid = uid,
        )
    } else {
        Column(Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 8.dp)) {
            // R110-11: no inner heading; the top bar already shows it.
            // R109-2/R109-13: the בשבת/במוצאי שבת tabs stay tabs (active tab is
            // solid green with white text); type and locality move to the sheet.
            ShabbatTabs(motzashTab) { motzashTab = it }
            val activeFilters = buildList {
                if (typeFilter.isNotBlank()) {
                    val label = SHABBAT_TYPE_OPTIONS.firstOrNull { it.first == typeFilter }?.second ?: typeFilter
                    add(ActiveFilter(label) { typeFilter = "" })
                }
                if (effectiveLocality.isNotBlank()) {
                    add(ActiveFilter(effectiveLocality) { localityFilter = "" })
                }
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                HeartFilterToggle(heartsOnly, onToggle = { heartsOnly = !heartsOnly })
                UnifiedFilterButton(activeFilterCount(activeFilters.map { true })) { showFilterSheet = true }
            }
            ActiveFilterChips(activeFilters)
            if (showFilterSheet) {
                UnifiedFilterSheet(
                    resultLabel = "הצג ${shown.size + shownTrucks.size} מקומות",
                    onReset = {
                        typeFilter = ""
                        localityFilter = ""
                    },
                    onDismiss = { showFilterSheet = false },
                ) {
                    FilterSection("סוג", Icons.Outlined.Category) {
                        FilterChipGroup {
                            SHABBAT_TYPE_OPTIONS.forEach { (value, label) ->
                                FilterOptionChip(label, typeFilter == value) { typeFilter = value }
                            }
                        }
                    }
                    FilterSection("יישוב", Icons.Outlined.Place) {
                        FilterChipGroup {
                            FilterOptionChip("הכל", effectiveLocality.isBlank()) { localityFilter = "" }
                            localities.forEach { locality ->
                                FilterOptionChip(locality, effectiveLocality == locality) {
                                    localityFilter = locality
                                }
                            }
                        }
                    }
                }
            }
            hearts.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            Text(
                "לפי הדגל שנשמר למקום. שעות חג עלולות להיות לא מדויקות.",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            state.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            trucksState.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            if (!state.loading && !trucksState.loading && shown.isEmpty() && shownTrucks.isEmpty()) {
                EmptyNote(
                    when {
                        heartsOnly -> "אין לבבות בסינון הזה."
                        typeFilter.isNotBlank() || effectiveLocality.isNotBlank() -> "אין מקומות בסינון הזה."
                        motzashTab -> "אין מקומות שמסומנים כפתוחים במוצאי שבת."
                        else -> "אין מקומות שמסומנים כפתוחים בשבת."
                    },
                )
            }
            ScrollableFeed(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(shown, key = { "place:${it.id}" }) { item ->
                    val hoursText = shabbatHoursText(item, motzashTab)
                    // R110-11: one card per place (PlaceRow is the card), with
                    // the Shabbat hours box and action pills inside it.
                    PlaceRow(
                        item,
                        averages[item.id],
                        now,
                        menuIsProcessing(item, state.pendingPlaces),
                        email,
                        state.uploadLabel,
                        viewModel,
                        hearted = "place:${item.id}" in hearts.ids,
                        onHeart = { hearts.toggle("place:${item.id}") },
                        dealChains = if (showDeals) com.galmerom.karmielnow.domain.chainsForPlace(item, state.dealIndex) else emptyList(),
                        onDeals = { if (showDeals) dealPlace = item.id },
                        showDeals = showDeals,
                        dealsLoaded = state.dealsLoaded,
                        showActions = false,
                        extraContent = {
                            ShabbatHoursBox(hoursText)
                            ShabbatActionRow(
                                name = item.name,
                                address = listOf(item.address, item.city).filter { it.isNotBlank() }.joinToString(", "),
                                phone = item.phone,
                                lat = item.lat,
                                lng = item.lng,
                                mapsUrl = item.mapsUrl,
                                hoursText = hoursText,
                            )
                        },
                        onClick = { selected = item.id },
                    )
                }
                if (shownTrucks.isNotEmpty() && typeFilter != "truck") {
                    item(key = "trucks-header") {
                        Text("פודטראקים", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 12.dp))
                    }
                }
                items(shownTrucks, key = { "truck:${it.id}" }) { item ->
                    // R110-12: Shabbat hours inside the card; share carries the
                    // selected tab's hours; actions are the shared pills.
                    TruckCard(
                        truck = item,
                        now = now,
                        isNew = trucksState.openedBaseline?.let { truckIsNew(item.firstSeen, it) } == true,
                        processing = menuIsProcessing(item.asPlace(), trucksState.pendingPlaces),
                        email = email,
                        uploadProgress = trucksState.uploadLabel,
                        photos = trucksModel,
                        hearted = "truck:${item.id}" in hearts.ids,
                        onHeart = { hearts.toggle("truck:${item.id}") },
                        shareTextOverride = truckShabbatShareText(item, motzashTab),
                        extraContent = { ShabbatHoursBox(shabbatHoursText(item, motzashTab)) },
                        onClick = { selectedTruck = item.id },
                    )
                }
            }
        }
    }
    if (ratingFor.isNotEmpty()) {
        val ratingPlace = ratingFor
        RatingSheet(
            existing = state.ratings.firstOrNull { it.placeId == ratingPlace && it.uid == uid },
            saving = state.saving,
            onDismiss = { ratingFor = "" },
            onSave = { stars, text, price, withWhom, reorder ->
                viewModel.save(ratingPlace, uid, email, displayName, stars, text, price, withWhom, reorder)
                ratingFor = ""
            },
            onDelete = state.ratings.firstOrNull { it.placeId == ratingPlace && it.uid == uid }?.let {
                {
                    viewModel.delete(ratingPlace, uid)
                    ratingFor = ""
                }
            },
        )
    }
    val sheetPlace = state.places.firstOrNull { it.id == sheetFor }
    if (sheetPlace != null) {
        ReviewsSheet(
            place = sheetPlace,
            reviews = state.reviews.filter { it.placeId == sheetPlace.id },
            legacy = state.ratings.filter { it.placeId == sheetPlace.id },
            uid = uid,
            image = viewModel::reviewImage,
            onDismiss = { sheetFor = "" },
            onAdd = { ratingFor = sheetPlace.id; sheetFor = "" },
            onDelete = { viewModel.deleteReview(it) },
        )
    }
    if (showDeals) {
        val benefitPlace = state.places.firstOrNull { it.id == dealPlace }
        if (benefitPlace != null) {
            val chains = com.galmerom.karmielnow.domain.chainsForPlace(benefitPlace, state.dealIndex)
            if (chains.isNotEmpty()) DealBenefitsDialog(chains) { dealPlace = "" }
        }
    }
}
