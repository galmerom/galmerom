package com.galmerom.karmielnow.ui

import android.app.Application
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Category
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material.icons.outlined.Tune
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
import androidx.compose.ui.unit.dp
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.galmerom.karmielnow.data.MenuUploadRepository
import com.galmerom.karmielnow.data.SettingsStore
import com.galmerom.karmielnow.data.TrucksRepository
import com.galmerom.karmielnow.domain.Place
import com.galmerom.karmielnow.domain.Truck
import com.galmerom.karmielnow.domain.asPlace
import com.galmerom.karmielnow.domain.applyHeartsOnly
import com.galmerom.karmielnow.domain.applyOnlyNew
import com.galmerom.karmielnow.domain.splitNew
import com.galmerom.karmielnow.domain.menuIsProcessing
import com.galmerom.karmielnow.domain.truckIsNew
import com.galmerom.karmielnow.domain.trucksForScreen
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class TrucksState(
    val trucks: List<Truck> = emptyList(),
    val loading: Boolean = true,
    val error: String? = null,
    val pendingPlaces: Set<String> = emptySet(),
    val uploadLabel: String? = null,
    val openedBaseline: Long? = null,
    val radiusKm: Int = DEFAULT_TRUCK_RADIUS_KM,
)

class TrucksViewModel(app: Application) : AndroidViewModel(app), MenuPhotoStore {
    private val trucksRepo = TrucksRepository()
    private val menuRepo = MenuUploadRepository()
    private val settings = SettingsStore(app)
    private val photoCache = mutableMapOf<String, ByteArray>()
    private val _state = MutableStateFlow(TrucksState())
    val state = _state.asStateFlow()

    init {
        viewModelScope.launch {
            val saved = sanitizeTruckRadius(settings.settings.first().truckRadiusKm)
            _state.update { it.copy(radiusKm = saved) }
        }
    }

    fun refresh() {
        viewModelScope.launch {
            _state.update { it.copy(loading = true, error = null) }
            val trucks = trucksRepo.load()
            val pending = menuRepo.pendingPlaceIds()
            _state.update {
                it.copy(
                    trucks = trucks ?: it.trucks,
                    pendingPlaces = pending ?: it.pendingPlaces,
                    loading = false,
                    error = if (trucks == null && it.trucks.isEmpty()) "לא הצלחתי לטעון פודטראקים." else null,
                )
            }
        }
    }

    fun setRadius(km: Int) {
        val safe = sanitizeTruckRadius(km)
        _state.update { it.copy(radiusKm = safe) }
        viewModelScope.launch { settings.update { it.copy(truckRadiusKm = safe) } }
    }

    /** Snapshot the previous open time, then store now for the next visit. */
    fun noteOpened() {
        viewModelScope.launch {
            val previous = settings.settings.first().trucksOpenedAt
            _state.update { it.copy(openedBaseline = previous) }
            settings.update { it.copy(trucksOpenedAt = System.currentTimeMillis()) }
        }
    }

    override fun uploadMenu(place: Place, email: String, images: List<ByteArray>, onDone: (Boolean) -> Unit) {
        viewModelScope.launch {
            _state.update { it.copy(uploadLabel = "מכין ${images.size} תמונות…") }
            val saved = runCatching {
                menuRepo.upload(place.id, place.name, email, images, target = "truck") { done, total ->
                    _state.update { it.copy(uploadLabel = "מעלה $done מתוך $total") }
                }
            }.isSuccess
            _state.update {
                it.copy(
                    uploadLabel = null,
                    pendingPlaces = if (saved) it.pendingPlaces + place.id else it.pendingPlaces,
                    error = if (saved) null else "ההעלאה נכשלה.",
                )
            }
            onDone(saved)
        }
    }

    override suspend fun menuPhoto(id: String): ByteArray? {
        photoCache[id]?.let { return it }
        val bytes = menuRepo.imageBytes(id) ?: return null
        photoCache[id] = bytes
        return bytes
    }
}

@Composable
fun TrucksScreen(
    email: String,
    now: Long,
    refreshTick: Boolean,
    dotFloor: Long = 0L,
    viewModel: TrucksViewModel = viewModel(),
) {
    val state by viewModel.state.collectAsState()
    var selected by rememberSaveable { mutableStateOf("") }
    LaunchedEffect(Unit) { viewModel.noteOpened() }
    LaunchedEffect(refreshTick) {
        if (!refreshTick) viewModel.refresh()
    }
    var kind by rememberSaveable { mutableStateOf("all") }
    var openOnly by rememberSaveable { mutableStateOf(false) }
    var onlyNew by rememberSaveable { mutableStateOf(false) }
    var heartsOnly by rememberSaveable { mutableStateOf(false) }
    var map by rememberSaveable { mutableStateOf(false) }
    var showFilterSheet by rememberSaveable { mutableStateOf(false) }
    val hearts = rememberFeedHearts("trucks")
    val radiusKm = state.radiusKm
    val listed = trucksForScreen(
        state.trucks,
        now,
        kind = if (kind == "all") null else kind,
        openOnly = openOnly,
        maxKm = truckRadiusKm(radiusKm),
    )
    val shown = applyHeartsOnly(applyOnlyNew(listed, onlyNew, { it.firstSeen }, dotFloor), heartsOnly, hearts.ids) { it.id }
    val truck = shown.firstOrNull { it.id == selected }
        ?: state.trucks.firstOrNull { it.id == selected && selected.isNotEmpty() }
    if (truck != null) {
        BackHandler { selected = "" }
        TruckDetail(
            truck = truck,
            now = now,
            isNew = state.openedBaseline?.let { truckIsNew(truck.firstSeen, it) } == true,
            email = email,
            pendingPlaces = state.pendingPlaces,
            uploadProgress = state.uploadLabel,
            photos = viewModel,
            onBack = { selected = "" },
        )
    } else if (map) {
        BackHandler { map = false }
        TrucksMapScreen(
            shown.filter { it.lat != null && it.lng != null },
            onPick = { selected = it; map = false },
            onBack = { map = false },
        )
    } else {
        Column(Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 8.dp)) {
            // R109-2: one «סינון» button; kind, open-now, new and distance move
            // into the shared sheet. Defaults: הכל, off, off, 10 ק״מ.
            val activeFilters = buildList {
                if (kind != "all") {
                    add(ActiveFilter(if (kind == "coffee_cart") "עגלות קפה" else "פודטראקים") { kind = "all" })
                }
                if (openOnly) add(ActiveFilter("פתוח עכשיו") { openOnly = false })
                if (onlyNew) add(ActiveFilter("חדשים") { onlyNew = false })
                if (radiusKm != DEFAULT_TRUCK_RADIUS_KM) {
                    add(ActiveFilter("מרחק $radiusKm ק״מ") { viewModel.setRadius(DEFAULT_TRUCK_RADIUS_KM) })
                }
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("פודטראקים", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                HeartFilterToggle(heartsOnly, onToggle = { heartsOnly = !heartsOnly })
                UnifiedFilterButton(activeFilterCount(activeFilters.map { true })) { showFilterSheet = true }
                ActionPill("מפה", onClick = { map = true }, icon = Icons.Outlined.Place)
            }
            ActiveFilterChips(activeFilters)
            if (showFilterSheet) {
                UnifiedFilterSheet(
                    resultLabel = "הצג ${shown.size} פוד טראקים",
                    onReset = {
                        kind = "all"
                        openOnly = false
                        onlyNew = false
                        viewModel.setRadius(DEFAULT_TRUCK_RADIUS_KM)
                    },
                    onDismiss = { showFilterSheet = false },
                ) {
                    FilterSection("סוג", Icons.Outlined.Category) {
                        FilterChipGroup {
                            FilterOptionChip("הכל", kind == "all") { kind = "all" }
                            FilterOptionChip("פודטראקים", kind == "food_truck") { kind = "food_truck" }
                            FilterOptionChip("עגלות קפה", kind == "coffee_cart") { kind = "coffee_cart" }
                        }
                    }
                    FilterSection("סינון", Icons.Outlined.Tune) {
                        FilterChipGroup {
                            FilterOptionChip("פתוח עכשיו", openOnly) { openOnly = !openOnly }
                            FilterOptionChip("חדשים", onlyNew) { onlyNew = !onlyNew }
                        }
                    }
                    FilterSection("מרחק", Icons.Outlined.Place) {
                        FilterChipGroup {
                            listOf(10, 25, 40).forEach { km ->
                                FilterOptionChip("$km ק״מ", radiusKm == km) { viewModel.setRadius(km) }
                            }
                        }
                    }
                }
            }
            state.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            if (state.loading && shown.isEmpty()) EmptyNote("טוען…")
            if (!state.loading && shown.isEmpty()) {
                EmptyNote(
                    when {
                        heartsOnly -> "אין לבבות בסינון הזה."
                        onlyNew -> "אין פודטראקים חדשים."
                        else -> "אין פודטראקים ברשימה."
                    },
                )
            }
            hearts.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            val (freshTrucks, restTrucks) = splitNew(shown, { it.firstSeen }, dotFloor)
            val freshSorted = freshTrucks.sortedByDescending { it.firstSeen ?: 0L }
            ScrollableFeed(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (freshSorted.isNotEmpty()) {
                    item(key = "new-header") { NewSectionHeader() }
                    items(freshSorted, key = { "new-${it.id}" }) { item ->
                        TruckCard(
                            truck = item,
                            now = now,
                            isNew = true,
                            processing = menuIsProcessing(item.asPlace(), state.pendingPlaces),
                            email = email,
                            uploadProgress = state.uploadLabel,
                            photos = viewModel,
                            hearted = item.id in hearts.ids,
                            onHeart = { hearts.toggle(item.id) },
                            onClick = { selected = item.id },
                        )
                    }
                    item(key = "new-end") { NewSectionEnd() }
                }
                items(restTrucks, key = { it.id }) { item ->
                    TruckCard(
                        truck = item,
                        now = now,
                        isNew = false,
                        processing = menuIsProcessing(item.asPlace(), state.pendingPlaces),
                        email = email,
                        uploadProgress = state.uploadLabel,
                        photos = viewModel,
                        hearted = item.id in hearts.ids,
                        onHeart = { hearts.toggle(item.id) },
                        onClick = { selected = item.id },
                    )
                }
            }
        }
    }
}

const val DEFAULT_TRUCK_RADIUS_KM = 10

fun sanitizeTruckRadius(selected: Int): Int = when (selected) {
    25, 40 -> selected
    else -> DEFAULT_TRUCK_RADIUS_KM
}

/** 10, 25 or 40 km. Anything else falls back to the default of 10. */
fun truckRadiusKm(selected: Int): Double = sanitizeTruckRadius(selected).toDouble()
