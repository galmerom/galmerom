package com.galmerom.karmielnow.ui

import android.app.Application
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Alignment
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.galmerom.karmielnow.data.DealsRepository
import com.galmerom.karmielnow.data.MenuUploadRepository
import com.galmerom.karmielnow.data.PlacesRepository
import com.galmerom.karmielnow.data.RatingsRepository
import com.galmerom.karmielnow.domain.FamilyRating
import com.galmerom.karmielnow.domain.Place
import com.galmerom.karmielnow.domain.applyHiddenFeed
import com.galmerom.karmielnow.domain.DealIndex
import com.galmerom.karmielnow.domain.chainsForPlace
import com.galmerom.karmielnow.domain.familyAverages
import com.galmerom.karmielnow.domain.isOpenNow
import com.galmerom.karmielnow.domain.googleStarsLine
import com.galmerom.karmielnow.domain.kindLabel
import com.galmerom.karmielnow.domain.splitNew
import com.galmerom.karmielnow.domain.menuIsProcessing
import com.galmerom.karmielnow.domain.menuUpdatedLabel
import com.galmerom.karmielnow.domain.openStatusText
import com.galmerom.karmielnow.domain.placeHasMenu
import com.galmerom.karmielnow.domain.bestPlaceNameMatch
import com.galmerom.karmielnow.domain.matchingDishes
import com.galmerom.karmielnow.domain.placeVisible
import com.galmerom.karmielnow.domain.priceLabel
import com.galmerom.karmielnow.domain.ratingsFor
import com.galmerom.karmielnow.domain.sortByGoogle
import com.galmerom.karmielnow.domain.sortPlacesByDistance
import com.galmerom.karmielnow.domain.sortPlacesDefault
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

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
    val reviews: List<com.galmerom.karmielnow.domain.Review> = emptyList(),
    val deals: List<com.galmerom.karmielnow.domain.DealChain> = emptyList(),
    val dealIndex: DealIndex = DealIndex(emptyList()),
    /** True once the deals catalog has been read; before that no «אין מבצעים» badge may show. */
    val dealsLoaded: Boolean = false,
)

class FoodViewModel(app: Application) : AndroidViewModel(app), MenuPhotoStore {
    private val placesRepo = PlacesRepository()
    private val ratingsRepo = RatingsRepository()
    private val reviewsRepo = com.galmerom.karmielnow.data.ReviewsRepository()
    private val dealsRepo = DealsRepository()
    private val menuRepo = MenuUploadRepository()
    private val photoCache = mutableMapOf<String, ByteArray>()
    private val _state = MutableStateFlow(FoodState(loading = true))
    val state = _state.asStateFlow()

    fun refresh() {
        viewModelScope.launch {
            _state.update { it.copy(loading = true, error = null) }
            val places = placesRepo.load()
            val ratings = ratingsRepo.load()
            val reviews = reviewsRepo.load()
            val deals = dealsRepo.load()
            val pending = menuRepo.pendingPlaceIds()
            val dealChains = deals?.chains ?: _state.value.deals
            val index = withContext(Dispatchers.Default) { DealIndex(dealChains) }
            _state.update {
                it.copy(
                    places = places ?: it.places,
                    ratings = ratings ?: it.ratings,
                    reviews = reviews ?: it.reviews,
                    deals = dealChains,
                    dealIndex = index,
                    dealsLoaded = it.dealsLoaded || deals != null,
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

    fun clearError() {
        _state.update { it.copy(error = null) }
    }

    fun saveReview(review: com.galmerom.karmielnow.domain.Review, images: List<ByteArray>, remove: List<Int>, isNew: Boolean) {
        _state.update { it.copy(saving = true, error = null) }
        viewModelScope.launch {
            val failed = try {
                reviewsRepo.save(review, images, remove, isNew)
                null
            } catch (_: Exception) {
                "שמירת הביקורת נכשלה. נסו שוב."
            }
            _state.update { state ->
                state.copy(
                    saving = false,
                    error = failed,
                    reviews = if (failed == null && isNew) state.reviews + review else state.reviews,
                )
            }
            if (failed == null) refresh()
        }
    }

    fun deleteReview(review: com.galmerom.karmielnow.domain.Review) {
        viewModelScope.launch {
            runCatching { reviewsRepo.delete(review) }
            refresh()
        }
    }

    suspend fun reviewImage(reviewId: String, idx: Int): ByteArray? = reviewsRepo.image(reviewId, idx)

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
    dotFloor: Long = 0L,
    showDeals: Boolean = true,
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
    // R109-18 sort mode: "mine" (default), "google" or "distance".
    var sortMode by rememberSaveable { mutableStateOf("mine") }
    var showFilterSheet by rememberSaveable { mutableStateOf(false) }
    var dealsOnly by rememberSaveable { mutableStateOf(false) }
    var onlyNew by rememberSaveable { mutableStateOf(false) }
    var heartsOnly by rememberSaveable { mutableStateOf(false) }
    var hiddenOnly by rememberSaveable { mutableStateOf(false) }
    var sheetFor by rememberSaveable { mutableStateOf("") }
    var editDish by rememberSaveable { mutableStateOf("") }
    var saveRequested by rememberSaveable { mutableStateOf(false) }
    var dealFor by remember { mutableStateOf(emptyList<com.galmerom.karmielnow.domain.DealChain>()) }
    val hearts = rememberFeedHearts("food")
    val hidden = rememberFeedHidden("food")
    androidx.compose.runtime.LaunchedEffect(refreshTick) {
        if (!refreshTick) viewModel.refresh()
    }
    val selectedKinds = (if (bars) kinds + ",bar" else kinds).split(",").filter { it.isNotBlank() }.toSet()
    var dealsByPlace by remember { mutableStateOf<Map<String, List<com.galmerom.karmielnow.domain.DealChain>>>(emptyMap()) }
    // Which places/index the current dealsByPlace was computed for. The badge
    // shows only when this matches the current state, so a place is never
    // marked «אין מבצעים» just because its deals have not been computed yet.
    var dealsComputedFor by remember { mutableStateOf<Pair<List<Place>, DealIndex>?>(null) }
    LaunchedEffect(state.places, state.dealIndex, showDeals) {
        if (!showDeals) {
            dealsByPlace = emptyMap()
            dealsComputedFor = null
            return@LaunchedEffect
        }
        val places = state.places
        val index = state.dealIndex
        dealsByPlace = withContext(Dispatchers.Default) {
            places.associate { it.id to chainsForPlace(it, index) }
        }
        dealsComputedFor = places to index
    }
    val dealsLoaded = showDeals && state.dealsLoaded &&
        dealsComputedFor?.first === state.places && dealsComputedFor?.second === state.dealIndex
    val family = remember(state.reviews, state.ratings) { familyAverages(state.reviews, state.ratings) }
    // R109-18: the current user's own rating per place («הדירוג שלי»).
    val personal = remember(state.ratings, uid) {
        state.ratings.filter { it.uid == uid }.associate { it.placeId to it.stars.toDouble() }
    }
    val base = state.places.filter { place ->
        placeVisible(place, now) &&
            place.kind in selectedKinds &&
            (!openOnly || isOpenNow(place, now)) &&
            (!onlineOnly || place.orderLinks.isNotEmpty())
    }
    val needle = query.trim()
    val nameMatch = if (needle.isEmpty()) null else bestPlaceNameMatch(base, needle)
    val searched = if (needle.isEmpty()) base else base.filter { matchingDishes(it, needle).isNotEmpty() }
    val ranked = when (sortMode) {
        "google" -> sortByGoogle(searched, openFirst = !openOnly, now = now)
        // No saved home coordinates exist in settings (only a home-area name),
        // so distance falls back to the default order, as R109-18 allows.
        "distance" -> sortPlacesByDistance(searched, personal, null, null, openFirst = !openOnly, now = now)
        else -> sortPlacesDefault(searched, personal, openFirst = !openOnly, now = now)
    }
    val withDeals = if (!dealsOnly) ranked else ranked.filter { dealsByPlace[it.id].orEmpty().isNotEmpty() }
    val shown = applyHiddenFeed(
        com.galmerom.karmielnow.domain.applyHeartsOnly(
            com.galmerom.karmielnow.domain.applyOnlyNew(withDeals, onlyNew, { it.firstSeenAt }, dotFloor),
            heartsOnly,
            hearts.ids,
        ) { it.id },
        hidden.ids,
        hiddenOnly,
    ) { it.id }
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
            reviews = state.reviews.filter { it.placeId == place.id },
            onDish = { dish -> editDish = dish; ratingFor = place.id },
            onReviews = { sheetFor = place.id },
            saving = state.saving,
            dealChains = if (showDeals) dealsByPlace[place.id].orEmpty() else emptyList(),
            onDeals = { if (showDeals) dealFor = dealsByPlace[place.id].orEmpty() },
            showDeals = showDeals,
            dealsLoaded = dealsLoaded,
            myUid = uid,
        )
    } else {
        Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
            // R109-2: one «סינון» button in the search row; all filters and the
            // sort live in the shared «סינון ומיון» sheet. Defaults: openOnly on,
            // everything else off, sort «הדירוג שלי 4+ ואז גוגל».
            val sortLabel = when (sortMode) {
                "google" -> "ציון Google הגבוה"
                "distance" -> "הכי קרוב אליי"
                else -> "הדירוג שלי 4+ ואז גוגל"
            }
            val activeFilters = buildList {
                if (bars) add(ActiveFilter("הצג ברים") { bars = false })
                if (!openOnly) add(ActiveFilter("גם סגורים") { openOnly = true })
                if (onlineOnly) add(ActiveFilter("יש הזמנה אונליין") { onlineOnly = false })
                if (showDeals && dealsOnly) add(ActiveFilter("עם הטבות") { dealsOnly = false })
                if (onlyNew) add(ActiveFilter("חדשים") { onlyNew = false })
                if (hiddenOnly) add(ActiveFilter("מוסתרים") { hiddenOnly = false })
                if (sortMode != "mine") add(ActiveFilter(sortLabel) { sortMode = "mine" })
            }
            FeedSearchBar(
                query,
                { query = it },
                "חיפוש מנה או שם",
                heartsOnly,
                { heartsOnly = !heartsOnly },
                Modifier.padding(top = 8.dp),
                trailing = {
                    UnifiedFilterButton(activeFilterCount(activeFilters.map { true })) {
                        showFilterSheet = true
                    }
                },
            )
            ActiveFilterChips(activeFilters)
            if (showFilterSheet) {
                UnifiedFilterSheet(
                    resultLabel = "הצג ${shown.size} מקומות",
                    onReset = {
                        bars = false
                        openOnly = true
                        onlineOnly = false
                        dealsOnly = false
                        onlyNew = false
                        hiddenOnly = false
                        sortMode = "mine"
                    },
                    onDismiss = { showFilterSheet = false },
                ) {
                    FilterSection("סינון", Icons.Outlined.Tune) {
                        FilterChipGroup {
                            FilterOptionChip("הצג ברים", bars) { bars = !bars }
                            FilterOptionChip("פתוח עכשיו", openOnly) { openOnly = !openOnly }
                            FilterOptionChip("יש הזמנה אונליין", onlineOnly) { onlineOnly = !onlineOnly }
                            if (showDeals) {
                                FilterOptionChip("עם הטבות", dealsOnly) { dealsOnly = !dealsOnly }
                            }
                            FilterOptionChip("חדשים", onlyNew) { onlyNew = !onlyNew }
                            FilterOptionChip("מוסתרים", hiddenOnly) { hiddenOnly = !hiddenOnly }
                        }
                    }
                    FilterSection("מיון", Icons.Outlined.StarOutline) {
                        FilterRadioRow("הדירוג שלי 4+ ואז גוגל", sortMode == "mine") { sortMode = "mine" }
                        FilterRadioRow("ציון Google הגבוה", sortMode == "google") { sortMode = "google" }
                        FilterRadioRow("הכי קרוב אליי", sortMode == "distance") { sortMode = "distance" }
                    }
                }
            }
            Text(
                when {
                    needle.isNotEmpty() -> "נמצאו ${shown.size} מקומות עם \"$needle\""
                    openOnly -> "${shown.size} מקומות פתוחים עכשיו"
                    else -> "${shown.size} מקומות"
                } + " · מיון: $sortLabel",
                style = MaterialTheme.typography.titleMedium,
            )
            Text(
                "שעות חג עלולות להיות לא מדויקות.",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            state.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            hearts.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            hidden.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            if (!state.loading && shown.isEmpty() && nameMatch == null) {
                EmptyNote(
                    when {
                        hiddenOnly -> "אין פריטים מוסתרים."
                        heartsOnly -> "אין לבבות בסינון הזה."
                        onlyNew -> "אין מקומות חדשים."
                        dealsOnly -> "אין מסעדות עם הטבות."
                        openOnly -> "אין מקומות פתוחים עכשיו."
                        else -> "אין מקומות להצגה."
                    },
                )
            }
            val (freshPlaces, restPlaces) = splitNew(shown, { it.firstSeenAt }, dotFloor)
            val freshSorted = freshPlaces.sortedByDescending { it.firstSeenAt ?: 0L }
            ScrollableFeed(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                val matchedPlace = nameMatch
                if (matchedPlace != null) {
                    item(key = "name-match") {
                        Row(
                            Modifier.fillMaxWidth().clickable { selected = matchedPlace.id }.padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(matchedPlace.name, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                            googleStarsLine(matchedPlace.googleRating, matchedPlace.googleCount)?.let {
                                Text(it, style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }
                }
                if (freshSorted.isNotEmpty()) {
                    item(key = "new-header") { NewSectionHeader() }
                    items(freshSorted, key = { "new-${it.id}" }) { item ->
                        PlaceRow(
                            item,
                            family[item.id],
                            now,
                            menuIsProcessing(item, state.pendingPlaces),
                            email,
                            state.uploadLabel,
                            viewModel,
                            dishes = if (needle.isEmpty()) emptyList() else matchingDishes(item, needle),
                            reviewCount = state.reviews.count { it.placeId == item.id && it.target != "dish" } +
                                state.ratings.count { it.placeId == item.id },
                            onReviews = { sheetFor = item.id },
                            onWrite = { ratingFor = item.id; editDish = "" },
                            hearted = item.id in hearts.ids,
                            onHeart = { hearts.toggle(item.id) },
                            dealChains = if (showDeals) dealsByPlace[item.id].orEmpty() else emptyList(),
                            onDeals = { if (showDeals) dealFor = dealsByPlace[item.id].orEmpty() },
                            showDeals = showDeals,
                            dealsLoaded = dealsLoaded,
                            hiddenOnly = hiddenOnly,
                            onHide = { hidden.toggle(item.id, !hiddenOnly) },
                        ) { selected = item.id }
                    }
                    item(key = "new-end") { NewSectionEnd() }
                }
                items(restPlaces, key = { it.id }) { item ->
                    PlaceRow(
                        item,
                        family[item.id],
                        now,
                        menuIsProcessing(item, state.pendingPlaces),
                        email,
                        state.uploadLabel,
                        viewModel,
                        dishes = if (needle.isEmpty()) emptyList() else matchingDishes(item, needle),
                        reviewCount = state.reviews.count { it.placeId == item.id && it.target != "dish" } +
                            state.ratings.count { it.placeId == item.id },
                        onReviews = { sheetFor = item.id },
                        onWrite = { ratingFor = item.id; editDish = "" },
                        hearted = item.id in hearts.ids,
                        onHeart = { hearts.toggle(item.id) },
                        dealChains = if (showDeals) dealsByPlace[item.id].orEmpty() else emptyList(),
                        onDeals = { if (showDeals) dealFor = dealsByPlace[item.id].orEmpty() },
                        showDeals = showDeals,
                        dealsLoaded = dealsLoaded,
                        hiddenOnly = hiddenOnly,
                        onHide = { hidden.toggle(item.id, !hiddenOnly) },
                    ) { selected = item.id }
                }
            }
        }
    }
    LaunchedEffect(ratingFor) {
        if (ratingFor.isNotEmpty()) viewModel.clearError()
    }
    LaunchedEffect(state.saving, state.error, saveRequested) {
        if (saveRequested && !state.saving) {
            saveRequested = false
            if (state.error == null) {
                ratingFor = ""
                editDish = ""
            }
        }
    }
    val reviewPlace = state.places.firstOrNull { it.id == ratingFor }
    if (reviewPlace != null) {
        ReviewEditor(
            place = reviewPlace,
            presetDish = editDish,
            authorUid = uid,
            authorName = com.galmerom.karmielnow.domain.reviewAuthorName(displayName, email),
            saving = state.saving,
            externalError = state.error,
            onDismiss = {
                ratingFor = ""
                saveRequested = false
                viewModel.clearError()
            },
            onSave = { review, images ->
                saveRequested = true
                viewModel.saveReview(review, images, emptyList(), true)
            },
        )
    }
    if (showDeals && dealFor.isNotEmpty()) DealBenefitsDialog(dealFor) { dealFor = emptyList() }
    val sheetPlace = state.places.firstOrNull { it.id == sheetFor }
    if (sheetPlace != null) {
        ReviewsSheet(
            place = sheetPlace,
            reviews = state.reviews.filter { it.placeId == sheetPlace.id },
            legacy = state.ratings.filter { it.placeId == sheetPlace.id },
            uid = uid,
            image = viewModel::reviewImage,
            onDismiss = { sheetFor = "" },
            onAdd = { ratingFor = sheetPlace.id; sheetFor = ""; editDish = "" },
            onDelete = { viewModel.deleteReview(it) },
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
    dishes: List<com.galmerom.karmielnow.domain.MenuItem> = emptyList(),
    reviewCount: Int = 0,
    onReviews: () -> Unit = {},
    onWrite: () -> Unit = {},
    hearted: Boolean = false,
    onHeart: () -> Unit = {},
    dealChains: List<com.galmerom.karmielnow.domain.DealChain> = emptyList(),
    onDeals: () -> Unit = {},
    showDeals: Boolean = false,
    dealsLoaded: Boolean = false,
    hiddenOnly: Boolean = false,
    onHide: (() -> Unit)? = null,
    /** False where the caller already shows its own action row (Shabbat cards). */
    showActions: Boolean = true,
    /** Extra content inside this card, e.g. Shabbat hours (R110-11: one card per place). */
    extraContent: @Composable () -> Unit = {},
    onClick: () -> Unit,
) {
    val context = LocalContext.current
    var zoomPhoto by rememberSaveable(place.id) { mutableStateOf(false) }
    FeedCard(highlighted = false, onClick = onClick) {
        // R109-17/R109-3: full-width photo at the top of the card; blank
        // image_url shows no image area, a load error hides it, tap zooms.
        FullWidthPhoto(place.imageUrl, place.name) { zoomPhoto = true }
        FeedTitleRow(
            place.name,
            hearted,
            onHeart,
            trailing = {
                if (showDeals && dealsLoaded) {
                    DealsBadge(
                        label = if (dealChains.isNotEmpty()) "יש מבצעים" else "אין מבצעים",
                        hasDeals = dealChains.isNotEmpty(),
                        onClick = onDeals,
                    )
                }
            },
        )
        if (processing) {
            Text("התפריט בעיבוד", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
        }
        // One muted info line (R1-4): neighborhood, kind, cuisine, price and
        // outside city, with the menu-source mark on the same row.
        val outside = place.city.isNotBlank() && place.city != "כרמיאל"
        val bits = listOfNotNull(
            place.town.ifBlank { null },
            kindLabel(place.kind),
            place.cuisine.ifBlank { null },
            priceLabel(place.priceLevel),
            if (outside) place.city else null,
        )
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                bits.joinToString(" · "),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            MenuSourceMark(place.menuSource, showLabel = true, provider = place.menuProvider, compact = true)
        }
        Text(openStatusText(place, java.time.Instant.ofEpochMilli(now)), style = MaterialTheme.typography.bodyLarge)
        googleStarsLine(place.googleRating, place.googleCount)?.let {
            Text(it, style = MaterialTheme.typography.bodyLarge)
        }
        Text(
            average?.let { "הדירוג שלנו ★ ${String.format(java.util.Locale.US, "%.1f", it)} ($reviewCount ביקורות)" }
                ?: "אין עדיין ביקורת שלנו",
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.clickable(onClick = onReviews),
        )
        dishes.forEach { dish ->
            Text(
                listOfNotNull(dish.name, dish.price?.takeIf { it > 0 }?.let { "₪${it.toInt()}" }, dish.section).joinToString(" · "),
                style = MaterialTheme.typography.bodyMedium,
            )
        }
        menuUpdatedLabel(place.menuCheckedAt, now)?.let { Text(it, style = MaterialTheme.typography.labelLarge) }
        if (!placeHasMenu(place)) MenuUploadButton(place, email, uploadProgress, viewModel, subtle = true)
        // R109-1: shared action pills, only for data that exists.
        if (showActions) {
            ActionPillRow {
                WazeButton(lat = place.lat, lng = place.lng)
                if (place.phone.isNotBlank()) {
                    CallPill(onClick = {
                        context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:${place.phone}")))
                    })
                }
                SharePill(onClick = {
                    shareText(
                        context,
                        listOfNotNull(
                            place.name,
                            listOf(place.address, place.city).filter { it.isNotBlank() }
                                .joinToString(", ").ifBlank { null },
                            place.mapsUrl.ifBlank { place.website }.ifBlank { null }
                                ?.let { "ניווט: $it" },
                        ).joinToString("\n"),
                    )
                })
                if (place.website.isNotBlank()) {
                    WebsitePill(onClick = { openHttp(context, place.website) })
                }
            }
        }
        // «כתיבת ביקורת» and the hide action on one row (R1-4).
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextButton(onClick = onWrite) { Text("כתיבת ביקורת", maxLines = 1, softWrap = false) }
            if (onHide != null) {
                TextButton(onClick = onHide) {
                    Text(if (hiddenOnly) "בטל הסתרה" else "הסתר", maxLines = 1, softWrap = false)
                }
            }
        }
        extraContent()
    }
    if (zoomPhoto && place.imageUrl.isNotBlank()) {
        ZoomImageScreen(url = place.imageUrl) { zoomPhoto = false }
    }
}
