package com.galmerom.karmielnow.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.galmerom.karmielnow.domain.asPlace
import com.galmerom.karmielnow.domain.averagesOf
import com.galmerom.karmielnow.domain.menuIsProcessing
import com.galmerom.karmielnow.domain.ratingsFor
import com.galmerom.karmielnow.domain.motzashPlaces
import com.galmerom.karmielnow.domain.shabbatPlaces
import com.galmerom.karmielnow.domain.sortTrucks
import com.galmerom.karmielnow.domain.truckIsNew
import com.galmerom.karmielnow.domain.truckVisible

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
    val hearts = rememberFeedHearts("shabbat-food")
    LaunchedEffect(refreshTick) {
        if (!refreshTick) {
            viewModel.refresh()
            trucksModel.refresh()
        }
    }
    val averages = averagesOf(state.ratings)
    val shown = com.galmerom.karmielnow.domain.applyHeartsOnly(shabbatPlaces(state.places, averages, now), heartsOnly, hearts.ids) { "place:${it.id}" }
    val motzash = com.galmerom.karmielnow.domain.applyHeartsOnly(motzashPlaces(state.places, averages, now), heartsOnly, hearts.ids) { "place:${it.id}" }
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
            Text("פתוח בשבת", style = MaterialTheme.typography.titleLarge)
            FilterBar {
                HeartFilterToggle(heartsOnly, onToggle = { heartsOnly = !heartsOnly })
            }
            hearts.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            Text(
                "לפי הדגל שנשמר למקום. שעות חג עלולות להיות לא מדויקות.",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            state.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            trucksState.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            if (!state.loading && !trucksState.loading && shown.isEmpty() && shabbatTrucks.isEmpty()) {
                EmptyNote(if (heartsOnly) "אין לבבות בסינון הזה." else "אין מקומות שמסומנים כפתוחים בשבת.")
            }
            ScrollableFeed(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(shown, key = { "place:${it.id}" }) { item ->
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
                    ) { selected = item.id }
                }
                if (shabbatTrucks.isNotEmpty()) {
                    item(key = "trucks-header") {
                        Text("פודטראקים", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 12.dp))
                    }
                }
                items(shabbatTrucks, key = { "truck:${it.id}" }) { item ->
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
                        onClick = { selectedTruck = item.id },
                    )
                }
                if (motzash.isNotEmpty() || motzashTrucks.isNotEmpty()) {
                    item(key = "motzash-header") {
                        Text("פתוח במוצאי שבת", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 12.dp))
                    }
                }
                items(motzash, key = { "motzash:${it.id}" }) { item ->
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
                    ) { selected = item.id }
                }
                items(motzashTrucks, key = { "motzash-truck:${it.id}" }) { item ->
                    TruckCard(
                        item,
                        now,
                        trucksState.openedBaseline?.let { truckIsNew(item.firstSeen, it) } == true,
                        menuIsProcessing(item.asPlace(), trucksState.pendingPlaces),
                        email,
                        trucksState.uploadLabel,
                        trucksModel,
                        hearted = "truck:${item.id}" in hearts.ids,
                        onHeart = { hearts.toggle("truck:${item.id}") },
                    ) { selectedTruck = item.id }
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
