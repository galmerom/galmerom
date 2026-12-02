package com.galmerom.karmielnow.ui

import android.app.Application
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Alignment
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.galmerom.karmielnow.data.MenuUploadRepository
import com.galmerom.karmielnow.data.PlacesRepository
import com.galmerom.karmielnow.data.RatingsRepository
import com.galmerom.karmielnow.domain.FamilyRating
import com.galmerom.karmielnow.domain.Place
import com.galmerom.karmielnow.domain.averagesOf
import com.galmerom.karmielnow.domain.isOpenNow
import com.galmerom.karmielnow.domain.kindLabel
import com.galmerom.karmielnow.domain.menuIsProcessing
import com.galmerom.karmielnow.domain.menuUpdatedLabel
import com.galmerom.karmielnow.domain.openStatusText
import com.galmerom.karmielnow.domain.placeHasMenu
import com.galmerom.karmielnow.domain.matchesQuery
import com.galmerom.karmielnow.domain.placeVisible
import com.galmerom.karmielnow.domain.priceLabel
import com.galmerom.karmielnow.domain.ratingsFor
import com.galmerom.karmielnow.domain.sortPlaces
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

private val FOOD_KINDS = listOf(
    "restaurant" to "מסעדות",
    "cafe" to "בתי קפה",
    "bar" to "ברים",
)

data class FoodState(
    val places: List<Place> = emptyList(),
    val ratings: List<FamilyRating> = emptyList(),
    val loading: Boolean = false,
    val saving: Boolean = false,
    val error: String? = null,
    val pendingPlaces: Set<String> = emptySet(),
    val uploadLabel: String? = null,
)

class FoodViewModel(app: Application) : AndroidViewModel(app), MenuPhotoStore {
    private val placesRepo = PlacesRepository()
    private val ratingsRepo = RatingsRepository()
    private val menuRepo = MenuUploadRepository()
    private val photoCache = mutableMapOf<String, ByteArray>()
    private val _state = MutableStateFlow(FoodState(loading = true))
    val state = _state.asStateFlow()

    fun refresh() {
        viewModelScope.launch {
            _state.update { it.copy(loading = true, error = null) }
            val places = placesRepo.load()
            val ratings = ratingsRepo.load()
            val pending = menuRepo.pendingPlaceIds()
            _state.update {
                it.copy(
                    places = places ?: it.places,
                    ratings = ratings ?: it.ratings,
                    pendingPlaces = pending ?: it.pendingPlaces,
                    loading = false,
                    error = if (places == null && ratings == null && it.places.isEmpty()) "לא הצלחתי לטעון מקומות." else null,
                )
            }
        }
    }

    fun save(
        placeId: String,
        uid: String,
        email: String,
        displayName: String,
        stars: Int,
        text: String,
        price: String,
        withWhom: String,
        reorder: Boolean,
    ) {
        viewModelScope.launch {
            _state.update { it.copy(saving = true) }
            val rating = FamilyRating(
                placeId = placeId,
                uid = uid,
                email = email,
                displayName = displayName,
                stars = stars,
                text = text.ifBlank { null },
                price = price.ifBlank { null },
                withWhom = withWhom.ifBlank { null },
                reorder = reorder,
                date = System.currentTimeMillis(),
            )
            val saved = runCatching { ratingsRepo.save(rating) }.isSuccess
            _state.update { it.copy(saving = false, error = if (saved) null else "שמירת הדירוג נכשלה.") }
            if (saved) refresh()
        }
    }

    override fun uploadMenu(place: Place, email: String, images: List<ByteArray>, onDone: (Boolean) -> Unit) {
        viewModelScope.launch {
            _state.update { it.copy(uploadLabel = "מכין ${images.size} תמונות…") }
            val saved = runCatching {
                menuRepo.upload(place.id, place.name, email, images) { done, total ->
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

    fun delete(placeId: String, uid: String) {
        viewModelScope.launch {
            _state.update { it.copy(saving = true) }
            val removed = runCatching { ratingsRepo.delete(placeId, uid) }.isSuccess
            _state.update { it.copy(saving = false, error = if (removed) null else "מחיקת הדירוג נכשלה.") }
            if (removed) refresh()
        }
    }
}

@Composable
fun FoodScreen(
    uid: String,
    email: String,
    displayName: String,
    now: Long,
    refreshTick: Boolean,
    viewModel: FoodViewModel = viewModel(),
) {
    val state by viewModel.state.collectAsState()
    var openOnly by rememberSaveable { mutableStateOf(true) }
    var bars by rememberSaveable { mutableStateOf(false) }
    var onlineOnly by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    var kinds by rememberSaveable { mutableStateOf("restaurant,cafe") }
    var selected by rememberSaveable { mutableStateOf("") }
    var ratingFor by rememberSaveable { mutableStateOf("") }
    androidx.compose.runtime.LaunchedEffect(refreshTick) {
        if (!refreshTick) viewModel.refresh()
    }
    val selectedKinds = (if (bars) kinds + ",bar" else kinds).split(",").filter { it.isNotBlank() }.toSet()
    val averages = averagesOf(state.ratings)
    val shown = sortPlaces(
        state.places.filter { place ->
            placeVisible(place, now) &&
                place.kind in selectedKinds &&
                (!openOnly || isOpenNow(place, now)) &&
                (!onlineOnly || place.orderLinks.isNotEmpty()) &&
                matchesQuery(place, query)
        },
        averages,
        openFirst = !openOnly,
        now = now,
    )
    val place = state.places.firstOrNull { it.id == selected && selected.isNotEmpty() }
    if (place != null) {
        androidx.activity.compose.BackHandler { selected = "" }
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
        Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
            OutlinedTextField(
                query,
                { query = it },
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                label = { Text("חיפוש מנה או שם") },
                singleLine = true,
            )
            Row(Modifier.horizontalScroll(rememberScrollState())) {
                TextButton(onClick = { bars = !bars }) { Text(if (bars) "✓ הצג ברים" else "הצג ברים") }
                TextButton(onClick = { openOnly = !openOnly }) { Text(if (openOnly) "✓ פתוח עכשיו" else "פתוח עכשיו") }
                TextButton(onClick = { onlineOnly = !onlineOnly }) { Text(if (onlineOnly) "✓ יש הזמנה אונליין" else "יש הזמנה אונליין") }
            }
            Text(
                if (openOnly) "${shown.size} מקומות פתוחים עכשיו" else "${shown.size} מקומות",
                style = MaterialTheme.typography.titleMedium,
            )
            Text(
                "שעות חג עלולות להיות לא מדויקות.",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            state.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            if (!state.loading && shown.isEmpty()) {
                EmptyNote(if (openOnly) "אין מקומות פתוחים עכשיו." else "אין מקומות להצגה.")
            }
            LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(shown, key = { it.id }) { item ->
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

@Composable
fun PlaceRow(
    place: Place,
    average: Double?,
    now: Long,
    processing: Boolean,
    email: String,
    uploadProgress: String?,
    viewModel: FoodViewModel,
    onClick: () -> Unit,
) {
    FeedCard(highlighted = false, onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Text(place.name, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            MenuSourceMark(place.menuSource, showLabel = false)
        }
        if (processing) {
            Text("התפריט בעיבוד", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
        }
        val outside = place.city.isNotBlank() && place.city != "כרמיאל"
        val bits = listOfNotNull(
            kindLabel(place.kind),
            place.cuisine.ifBlank { null },
            priceLabel(place.priceLevel),
            if (outside) place.city else null,
        )
        Text(bits.joinToString(" · "), style = MaterialTheme.typography.bodyMedium)
        Text(openStatusText(place, java.time.Instant.ofEpochMilli(now)), style = MaterialTheme.typography.bodyLarge)
        val family = average?.let { "משפחה ${String.format(java.util.Locale.US, "%.1f", it)}★" }
            ?: place.googleRating?.let { "Google $it" }
            ?: "בלי דירוג משפחתי"
        Text(family, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.primary)
        menuUpdatedLabel(place.menuCheckedAt, now)?.let { Text(it, style = MaterialTheme.typography.labelLarge) }
        if (!placeHasMenu(place)) MenuUploadButton(place, email, uploadProgress, viewModel)
    }
}
