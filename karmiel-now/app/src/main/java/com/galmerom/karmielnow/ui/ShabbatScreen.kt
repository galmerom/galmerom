package com.galmerom.karmielnow.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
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
    viewModel: FoodViewModel = viewModel(),
    trucksModel: TrucksViewModel = viewModel(),
) {
    val state by viewModel.state.collectAsState()
    val trucksState by trucksModel.state.collectAsState()
    var selected by rememberSaveable { mutableStateOf("") }
    var selectedTruck by rememberSaveable { mutableStateOf("") }
    var ratingFor by rememberSaveable { mutableStateOf("") }
    LaunchedEffect(refreshTick) {
        if (!refreshTick) {
            viewModel.refresh()
            trucksModel.refresh()
        }
    }
    val averages = averagesOf(state.ratings)
    val shown = shabbatPlaces(state.places, averages, now)
    val motzash = motzashPlaces(state.places, averages, now)
    val shabbatTrucks = sortTrucks(trucksState.trucks.filter { it.openShabbat && truckVisible(it, now) })
    val motzashTrucks = sortTrucks(trucksState.trucks.filter { it.openMotzash && truckVisible(it, now) })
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
        )
    } else {
        Column(Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 8.dp)) {
            Text("פתוח בשבת", style = MaterialTheme.typography.titleLarge)
            Text(
                "לפי הדגל שנשמר למקום. שעות חג עלולות להיות לא מדויקות.",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            state.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            trucksState.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            if (!state.loading && !trucksState.loading && shown.isEmpty() && shabbatTrucks.isEmpty()) {
                EmptyNote("אין מקומות שמסומנים כפתוחים בשבת.")
            }
            LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(shown, key = { "place:${it.id}" }) { item ->
                    PlaceRow(
                        item,
                        averages[item.id],
                        now,
                        menuIsProcessing(item, state.pendingPlaces),
                        email,
                        state.uploadLabel,
                        viewModel,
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
                        onClick = { selectedTruck = item.id },
                    )
                }
                if (motzash.isNotEmpty() || motzashTrucks.isNotEmpty()) {
                    item(key = "motzash-header") {
                        Text("פתוח במוצאי שבת", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 12.dp))
                    }
                }
                items(motzash, key = { "motzash:${it.id}" }) { item ->
                    PlaceRow(item, averages[item.id], now, menuIsProcessing(item, state.pendingPlaces), email, state.uploadLabel, viewModel) { selected = item.id }
                }
                items(motzashTrucks, key = { "motzash-truck:${it.id}" }) { item ->
                    TruckCard(item, now, trucksState.openedBaseline?.let { truckIsNew(item.firstSeen, it) } == true, menuIsProcessing(item.asPlace(), trucksState.pendingPlaces), email, trucksState.uploadLabel, trucksModel) { selectedTruck = item.id }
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
}
