package com.galmerom.karmielnow.ui

import android.app.Application
import android.content.ActivityNotFoundException
import android.content.Intent
import android.provider.CalendarContract
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountBalance
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.galmerom.karmielnow.R
import com.galmerom.karmielnow.UiState
import com.galmerom.karmielnow.data.InfoRepository
import com.galmerom.karmielnow.data.SettingsStore
import com.galmerom.karmielnow.domain.CityService
import com.galmerom.karmielnow.domain.Place
import com.galmerom.karmielnow.domain.TeremPlace
import com.galmerom.karmielnow.domain.YardWaste
import com.galmerom.karmielnow.domain.JERUSALEM
import com.galmerom.karmielnow.domain.alertsForFeed
import com.galmerom.karmielnow.domain.bloodDonationRelativeDay
import com.galmerom.karmielnow.domain.Protocol
import com.galmerom.karmielnow.domain.formatClock
import com.galmerom.karmielnow.domain.formatDate
import com.galmerom.karmielnow.domain.applyHiddenFeed
import com.galmerom.karmielnow.domain.ProtocolLineKind
import com.galmerom.karmielnow.domain.protocolBoldSegments
import com.galmerom.karmielnow.domain.protocolDisplayLines
import com.galmerom.karmielnow.domain.protocolLineMarker
import com.galmerom.karmielnow.domain.protocolLinks
import com.galmerom.karmielnow.domain.protocolsForScreen
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.SpanStyle
import com.galmerom.karmielnow.domain.isOpenNow
import com.galmerom.karmielnow.domain.openStatusText
import com.galmerom.karmielnow.domain.dayKey
import com.galmerom.karmielnow.domain.filterShabbatServices
import com.galmerom.karmielnow.domain.findStreet
import com.galmerom.karmielnow.domain.hebrewDay
import com.galmerom.karmielnow.domain.motzashServices
import com.galmerom.karmielnow.domain.nextYardPutOut
import com.galmerom.karmielnow.domain.serviceLocality
import com.galmerom.karmielnow.domain.serviceShabbatHoursText
import com.galmerom.karmielnow.domain.serviceTypeLabel
import com.galmerom.karmielnow.domain.shabbatServices
import com.galmerom.karmielnow.domain.yardHoursMinutes
import com.galmerom.karmielnow.domain.yardPickupDate
import com.galmerom.karmielnow.domain.yardWeeklyRrule
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.format.DateTimeFormatter

data class InfoState(
    val yard: YardWaste? = null,
    val terem: TeremPlace? = null,
    val pharmacies: com.galmerom.karmielnow.domain.PharmacyInfo = com.galmerom.karmielnow.domain.PharmacyInfo(),
    val vet: com.galmerom.karmielnow.domain.VetInfo? = null,
    val services: List<CityService> = emptyList(),
    val neighborhood: String = "",
    val street: String = "",
    val ready: Boolean = false,
    val shabbat: com.galmerom.karmielnow.domain.ShabbatDoc? = null,
    val library: com.galmerom.karmielnow.domain.LibraryDoc? = null,
    val blood: com.galmerom.karmielnow.domain.BloodDoc? = null,
)

class InfoViewModel(app: Application) : AndroidViewModel(app) {
    private val repo = InfoRepository()
    private val settings = SettingsStore(app)
    private val _state = MutableStateFlow(InfoState())
    val state = _state.asStateFlow()

    fun load() {
        viewModelScope.launch {
            val saved = settings.settings.first()
            val pharmacies = repo.pharmacyNote()
            _state.update {
                it.copy(
                    yard = repo.yard() ?: it.yard,
                    terem = repo.terem() ?: it.terem,
                    pharmacies = pharmacies,
                    vet = repo.vet() ?: it.vet,
                    services = repo.services() ?: it.services,
                    neighborhood = saved.yardNeighborhood,
                    street = saved.yardStreet,
                    ready = true,
                    shabbat = repo.shabbat(),
                    library = repo.library(),
                    blood = repo.blood(),
                )
            }
        }
    }

    fun saveNeighborhood(name: String) {
        viewModelScope.launch {
            settings.update { it.copy(yardNeighborhood = name) }
            _state.update { it.copy(neighborhood = name) }
        }
    }

    fun saveStreet(street: String) {
        viewModelScope.launch {
            settings.update { it.copy(yardStreet = street) }
            _state.update { it.copy(street = street) }
        }
    }
}

/**
 * «מידע» tiles in display order (chunked 3 per row, first is right in RTL).
 * «התרמת דם» is first; «פינוי גזם» sits in the bottom-row slot it had.
 */
fun infoMenuEntries(): List<MenuEntry> = listOf(
    MenuEntry("blood", "התרמת דם"),
    MenuEntry("terem", "טרם"),
    MenuEntry("pharmacies", "בתי מרקחת"),
    MenuEntry("vet", "וטרינר תורן"),
    MenuEntry("shabbat", "שבת וחג"),
    MenuEntry("library", "ספרייה"),
    MenuEntry("yard", "פינוי גזם"),
)

private fun infoMenuIcon(screen: String): Int = when (screen) {
    "blood" -> R.drawable.kn_info_blood
    "terem" -> R.drawable.kn_info_terem
    "pharmacies" -> R.drawable.kn_info_pharmacies
    "vet" -> R.drawable.kn_info_vet
    "shabbat" -> R.drawable.kn_info_shabbat
    "library" -> R.drawable.kn_info_library
    else -> R.drawable.kn_info_yard_waste
}

@Composable
fun InfoMenu(onPick: (String) -> Unit) {
    SubMenuScreen(
        infoMenuEntries().map { entry ->
            RoundIcon(entry.label, infoMenuIcon(entry.screen)) { onPick(entry.screen) }
        },
    )
}

@Composable
fun ShabbatMenu(onPick: (String) -> Unit) {
    SubMenuScreen(
        listOf(
            RoundIcon("מסעדות ובתי קפה", R.drawable.kn_shabbat_restaurants) { onPick("food") },
            RoundIcon("סופרמרקטים", R.drawable.kn_shabbat_supermarkets) { onPick("supermarket") },
            RoundIcon("בתי מרקחת", R.drawable.kn_shabbat_pharmacies) { onPick("pharmacy") },
            RoundIcon("בילוי", R.drawable.kn_shabbat_leisure) { onPick("leisure") },
        ),
    )
}


/** R111-7: full-width 16:9 header photo, scrolling with the screen content. */
@Composable
private fun InfoBanner(drawableRes: Int, screenName: String) {
    Image(
        painterResource(drawableRes),
        contentDescription = screenName,
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(16f / 9f)
            .clip(RoundedCornerShape(16.dp)),
        contentScale = ContentScale.Crop,
    )
    Spacer(Modifier.height(12.dp))
}

/** R111-1: centered green expand/collapse pill for protocol cards. */
@Composable
private fun ExpansionPill(expanded: Boolean, onToggle: () -> Unit) {
    Box(Modifier.fillMaxWidth().padding(top = 8.dp), contentAlignment = Alignment.Center) {
        ActionPill(
            label = if (expanded) "⌃ הסתר הרחבה" else "⌄ הצג הרחבה",
            onClick = onToggle,
        )
    }
}

@Composable
fun YardWastePage(model: InfoViewModel = viewModel()) {
    val state by model.state.collectAsState()
    val context = LocalContext.current
    LaunchedEffect(Unit) { model.load() }
    val yard = state.yard
    val selectedName = state.neighborhood.ifBlank { yard?.defaultNeighborhood.orEmpty() }
    LaunchedEffect(yard?.defaultNeighborhood, state.neighborhood) {
        val fallback = yard?.defaultNeighborhood.orEmpty()
        if (state.neighborhood.isBlank() && fallback.isNotBlank()) model.saveNeighborhood(fallback)
    }
    val area = yard?.neighborhoods?.firstOrNull { it.name == selectedName }
    var streetQuery by rememberSaveable { mutableStateOf("") }
    var neighborhoodOpen by remember { mutableStateOf(false) }
    var rulesOpen by rememberSaveable { mutableStateOf(false) }
    val streetHit = if (yard != null && streetQuery.isNotBlank()) findStreet(yard, streetQuery) else null
    val scroll = rememberScrollState()
    Box(Modifier.fillMaxSize()) {
    Column(Modifier.fillMaxSize().verticalScroll(scroll).padding(16.dp)) {
        InfoBanner(R.drawable.banner_yard_waste, "פינוי גזם")
        Text("פינוי גזם", style = MaterialTheme.typography.titleLarge)
        // R7-1: street search selects its neighborhood; one dropdown picks a neighborhood.
        OutlinedTextField(
            streetQuery,
            { query ->
                streetQuery = query
                if (yard != null) {
                    findStreet(yard, query)?.let { hit ->
                        if (hit.neighborhood.name != selectedName) model.saveNeighborhood(hit.neighborhood.name)
                        model.saveStreet(query.trim())
                    }
                }
            },
            label = { Text("חיפוש לפי רחוב") },
            placeholder = { Text("שם הרחוב") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
        )
        if (streetQuery.isNotBlank()) {
            val hit = streetHit
            if (hit != null) {
                Text(
                    "✓ רחוב ${streetQuery.trim()} נמצא בשכונת ${hit.neighborhood.name}",
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(top = 4.dp),
                )
                hit.note?.takeIf { it.isNotBlank() }?.let { Text(it) }
            } else if (streetQuery.trim().length >= 2) {
                Text(
                    "לא נמצא רחוב בשם הזה. אפשר לבחור שכונה מהרשימה.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
        }
        Box(Modifier.fillMaxWidth().padding(top = 8.dp)) {
            OutlinedButton(
                onClick = { neighborhoodOpen = true },
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    "שכונה: ${selectedName.ifBlank { "בחירת שכונה" }}",
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f),
                )
                Icon(Icons.Outlined.KeyboardArrowDown, contentDescription = "בחירת שכונה")
            }
            DropdownMenu(expanded = neighborhoodOpen, onDismissRequest = { neighborhoodOpen = false }) {
                yard?.neighborhoods?.forEach { item ->
                    DropdownMenuItem(
                        text = { Text(if (item.name == selectedName) "✓ ${item.name}" else item.name) },
                        onClick = {
                            model.saveNeighborhood(item.name)
                            // R111-5: a manual neighborhood choice clears the street search.
                            streetQuery = ""
                            neighborhoodOpen = false
                        },
                    )
                }
            }
        }
        // R7-2: separate put-out and pickup dates, plus a weekly calendar reminder.
        area?.let { selected ->
            val today = LocalDate.now(JERUSALEM)
            val putOut = nextYardPutOut(selected.dayHe, today)
            FeedCard(false, null) {
                Text("שכונת ${selected.name}", style = MaterialTheme.typography.titleMedium)
                if (putOut != null) {
                    val pickup = yardPickupDate(putOut)
                    val dateFormat = DateTimeFormatter.ofPattern("dd.MM")
                    Row(
                        Modifier.fillMaxWidth().padding(top = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Column(
                            Modifier
                                .weight(1f)
                                .clip(androidx.compose.foundation.shape.RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.primaryContainer)
                                .padding(10.dp),
                        ) {
                            Text("הוצאת הגזם", style = MaterialTheme.typography.labelLarge)
                            Text(
                                "יום ${hebrewDay(dayKey(putOut.dayOfWeek))} · ${putOut.format(dateFormat)}",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                            )
                            if (selected.hours.isNotBlank()) Text(selected.hours)
                            if (putOut == today) {
                                Text("היום מוציאים גזם", color = MaterialTheme.colorScheme.primary)
                            }
                        }
                        Column(
                            Modifier
                                .weight(1f)
                                .clip(androidx.compose.foundation.shape.RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant)
                                .padding(10.dp),
                        ) {
                            Text("איסוף הגזם", style = MaterialTheme.typography.labelLarge)
                            Text(
                                "יום ${hebrewDay(dayKey(pickup.dayOfWeek))} · ${pickup.format(dateFormat)}",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                            )
                            Text("למחרת")
                        }
                    }
                    OutlinedButton(
                        onClick = {
                            val minutes = yardHoursMinutes(selected.hours)
                            val startMinute = minutes?.first ?: 6 * 60
                            val endMinute = minutes?.second ?: 24 * 60
                            val begin = putOut.atStartOfDay(JERUSALEM).plusMinutes(startMinute.toLong())
                            val end = putOut.atStartOfDay(JERUSALEM).plusMinutes(endMinute.toLong())
                            val intent = Intent(Intent.ACTION_INSERT)
                                .setData(CalendarContract.Events.CONTENT_URI)
                                .putExtra(CalendarContract.Events.TITLE, "הוצאת גזם — שכונת ${selected.name}")
                                .putExtra(
                                    CalendarContract.Events.DESCRIPTION,
                                    "הוצאת גזם בשכונת ${selected.name} ${selected.hours}. האיסוף למחרת.",
                                )
                                .putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, begin.toInstant().toEpochMilli())
                                .putExtra(CalendarContract.EXTRA_EVENT_END_TIME, end.toInstant().toEpochMilli())
                                .putExtra(CalendarContract.Events.RRULE, yardWeeklyRrule(selected.dayHe).orEmpty())
                            try {
                                context.startActivity(intent)
                            } catch (_: ActivityNotFoundException) {
                                // No calendar app installed.
                            }
                        },
                        shape = RoundedCornerShape(50),
                        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                    ) {
                        Icon(Icons.Outlined.CalendarMonth, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("הוספת תזכורת שבועית ליומן")
                    }
                } else {
                    Text(
                        "יום הוצאה: ${selected.dayHe} ${selected.hours} · האיסוף למחרת",
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.padding(vertical = 8.dp),
                    )
                }
            }
        }
        // R7-3: the seven rules in a collapsed card that toggles on tap.
        if (!yard?.rules.isNullOrEmpty()) {
            FeedCard(false, onClick = { rulesOpen = !rulesOpen }) {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                ) {
                    Text(
                        "הנחיות פינוי גזם",
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        if (rulesOpen) "⌃" else "⌄",
                        color = MaterialTheme.colorScheme.primary,
                        style = MaterialTheme.typography.titleLarge,
                    )
                }
                if (rulesOpen) {
                    yard?.rules?.forEach { Text("• $it", style = MaterialTheme.typography.bodyLarge) }
                }
            }
        }
    }
    FeedScrollbar(scroll)
    }
}

@Composable
fun TeremPage(now: Long, model: InfoViewModel = viewModel()) {
    val state by model.state.collectAsState()
    LaunchedEffect(Unit) { model.load() }
    val terem = state.terem
    val scroll = rememberScrollState()
    Box(Modifier.fillMaxSize()) {
    Column(Modifier.fillMaxSize().verticalScroll(scroll).padding(16.dp)) {
        InfoBanner(R.drawable.banner_terem, "טרם")
        if (terem == null) {
            EmptyNote("אין פרטי טרם.")
            return@Column
        }
        Text(terem.name, style = MaterialTheme.typography.headlineSmall)
        if (terem.subtitle.isNotBlank()) Text(terem.subtitle)
        val place = Place(id = "terem", name = terem.name, kind = "urgent_care", hours = terem.hours, phone = terem.phone, address = terem.address, mapsUrl = terem.mapsUrl)
        Text(openStatusText(place, Instant.ofEpochMilli(now)), style = MaterialTheme.typography.titleMedium)
        Text("שעות פתיחה", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 8.dp))
        val rows = terem.hoursRows.ifEmpty {
            listOf("sun", "mon", "tue", "wed", "thu", "fri", "sat").map { day ->
                com.galmerom.karmielnow.domain.hebrewDay(day) to
                    terem.hours[day].orEmpty().joinToString(", ") { "${it.open}–${it.close}" }.ifBlank { "סגור" }
            }
        }
        rows.forEach { (days, hours) ->
            Text("$days $hours", style = MaterialTheme.typography.bodyLarge)
        }
        terem.verifiedAt?.let { Text("עודכן ${formatDate(it)}", style = MaterialTheme.typography.labelLarge) }
        if (terem.phone.isNotBlank()) DialButton(terem.phone)
        if (terem.mapsUrl.isNotBlank()) {
            val context = LocalContext.current
            TextButton(onClick = { openHttp(context, terem.mapsUrl) }) { Text("מפה") }
        }
    }
    FeedScrollbar(scroll)
    }
}

@Composable
fun PharmacyPage(now: Long, model: InfoViewModel = viewModel()) {
    val state by model.state.collectAsState()
    LaunchedEffect(Unit) { model.load() }
    val context = LocalContext.current
    val info = state.pharmacies
    val rows = com.galmerom.karmielnow.domain.sortPharmacies(
        state.services.filter { it.kind == "pharmacy" },
        now,
        info.home.lat,
        info.home.lng,
        info.priorityChainKeys,
    )
    ScrollableFeed(Modifier.fillMaxSize(), Modifier.padding(12.dp)) {
        item { InfoBanner(R.drawable.banner_pharmacies, "בתי מרקחת") }
        if (info.noteHe.isNotBlank()) item { Text(info.noteHe, style = MaterialTheme.typography.bodyLarge) }
        info.verifiedAt?.let { whenAt -> item { Text("עודכן ${formatDate(whenAt)}", style = MaterialTheme.typography.labelLarge) } }
        if (info.mohUrl.isNotBlank()) item { TextButton(onClick = { openHttp(context, info.mohUrl) }) { Text("אתר משרד הבריאות") } }
        items(rows, key = { it.id }) { service ->
            ServiceCard(service, now, shabbat = false, homeLat = info.home.lat, homeLng = info.home.lng)
        }
    }
}

@Composable
fun ShabbatServicePage(kind: String, now: Long, model: InfoViewModel = viewModel()) {
    if (kind == "leisure") {
        LeisureFeedScreen(now, model)
        return
    }
    val state by model.state.collectAsState()
    val hearts = rememberFeedHearts("shabbat-$kind")
    var heartsOnly by remember { mutableStateOf(false) }
    var motzashTab by rememberSaveable { mutableStateOf(false) }
    var typeFilter by rememberSaveable { mutableStateOf("") }
    var localityFilter by rememberSaveable { mutableStateOf("") }
    LaunchedEffect(Unit) { model.load() }
    var zoom by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf<String?>(null) }
    // R6-1: each tab shows only its own items; drinks shops stay with supermarkets.
    val tabKinds = if (kind == "supermarket") listOf("supermarket", "drinks") else listOf(kind)
    val tabBase = tabKinds.flatMap { itemKind ->
        val items = if (motzashTab) motzashServices(state.services, itemKind) else shabbatServices(state.services, itemKind)
        com.galmerom.karmielnow.domain.applyHeartsOnly(items, heartsOnly, hearts.ids) { it.id }
    }
    // R6-2: type options adapt to the kinds on this page; locality from the tab items.
    val typeOptions = listOf("" to "הכל") +
        tabKinds.filter { itemKind -> tabBase.any { it.kind == itemKind } }
            .map { itemKind -> itemKind to serviceTypeLabel(itemKind) }
    val localities = tabBase.map(::serviceLocality).filter { it.isNotBlank() }.distinct()
        .sortedWith(compareBy<String> { if (it == "כרמיאל") 0 else 1 }.thenBy { it })
    val effectiveLocality = if (localityFilter.isBlank() || localityFilter in localities) localityFilter else ""
    val effectiveType = if (typeFilter.isBlank() || typeOptions.any { it.first == typeFilter }) typeFilter else ""
    val shown = filterShabbatServices(tabBase, effectiveType, effectiveLocality)
    val mainRows = shown.filter { it.kind == kind }
    val drinkRows = shown.filter { it.kind == "drinks" }
    var filterOpen by rememberSaveable { mutableStateOf(false) }
    val activeFilters = buildList {
        if (effectiveType.isNotBlank()) {
            add(ActiveFilter(typeOptions.firstOrNull { it.first == effectiveType }?.second ?: effectiveType) { typeFilter = "" })
        }
        if (effectiveLocality.isNotBlank()) add(ActiveFilter(effectiveLocality) { localityFilter = "" })
    }
    Column(Modifier.fillMaxSize().padding(horizontal = 12.dp)) {
        ShabbatTabs(motzashTab) { motzashTab = it }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            HeartFilterToggle(heartsOnly, onToggle = { heartsOnly = !heartsOnly })
            Spacer(Modifier.weight(1f))
            UnifiedFilterButton(activeFilterCount(listOf(effectiveType.isNotBlank(), effectiveLocality.isNotBlank()))) {
                filterOpen = true
            }
        }
        ActiveFilterChips(activeFilters)
        if (filterOpen) {
            UnifiedFilterSheet(
                resultLabel = "הצג ${shown.size} מקומות",
                onReset = { typeFilter = ""; localityFilter = "" },
                onDismiss = { filterOpen = false },
            ) {
                FilterSection("סוג") {
                    FilterChipGroup {
                        typeOptions.forEach { (id, label) ->
                            FilterOptionChip(label, effectiveType == id) { typeFilter = id }
                        }
                    }
                }
                FilterSection("יישוב") {
                    FilterChipGroup {
                        FilterOptionChip("הכל", effectiveLocality.isEmpty()) { localityFilter = "" }
                        localities.forEach { locality ->
                            FilterOptionChip(locality, effectiveLocality == locality) { localityFilter = locality }
                        }
                    }
                }
            }
        }
        hearts.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        ScrollableFeed(Modifier.weight(1f)) {
            if (shown.isEmpty()) {
                item {
                    EmptyNote(
                        when {
                            heartsOnly -> "אין לבבות בסינון הזה."
                            effectiveType.isNotBlank() || effectiveLocality.isNotBlank() -> "אין מקומות בסינון הזה."
                            else -> "אין מקומות עם שעות ידועות."
                        },
                    )
                }
            }
            items(mainRows, key = { it.id }) {
                ServiceCard(it, now, shabbat = true, motzash = motzashTab, hearted = it.id in hearts.ids, onHeart = { hearts.toggle(it.id) }) { zoom = it }
            }
            if (drinkRows.isNotEmpty()) {
                item { Text("חנויות משקאות", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 12.dp)) }
                items(drinkRows, key = { "d:${it.id}" }) {
                    ServiceCard(it, now, shabbat = true, motzash = motzashTab, hearted = it.id in hearts.ids, onHeart = { hearts.toggle(it.id) }) { zoom = it }
                }
            }
        }
    }
    zoom?.let { ZoomImageScreen(url = it) { zoom = null } }
}

@Composable
private fun ServiceCard(
    service: CityService,
    now: Long,
    shabbat: Boolean,
    motzash: Boolean = false,
    homeLat: Double? = null,
    homeLng: Double? = null,
    hearted: Boolean = false,
    onHeart: () -> Unit = {},
    hiddenOnly: Boolean = false,
    onHide: (() -> Unit)? = null,
    pillActions: Boolean = false,
    onPhoto: (String) -> Unit = {},
) {
    val context = LocalContext.current
    val showHeart = shabbat || onHide != null
    FeedCard(false, null) {
        if (pillActions) {
            // «בילוי» card (R109-3): photo full width at the top, nothing when blank.
            FullWidthPhoto(service.photoUrl, service.name) {
                service.photoUrl?.let { onPhoto(it) }
            }
        } else if (!service.photoUrl.isNullOrBlank()) {
            WidePicture(service.photoUrl, R.drawable.kn_shabbat_leisure, service.name) { onPhoto(service.photoUrl) }
        }
        if (showHeart) {
            FeedTitleRow(service.name, hearted, onHeart)
        } else {
            Text(service.name, style = MaterialTheme.typography.titleMedium)
        }
        if (service.town.isNotBlank()) {
            Text(service.town, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
        }
        if (service.address.isNotBlank()) Text(service.address)
        if (shabbat) {
            Text(
                serviceShabbatHoursText(service, motzash),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.primary,
            )
        } else {
            val open = service.hoursKnown && isOpenNow(service.asPlace(), now)
            Text(if (open) "פתוח עכשיו" else if (service.hoursKnown) "סגור" else "שעות לא ידועות", color = MaterialTheme.colorScheme.primary)
            Text(openStatusText(service.asPlace(), Instant.ofEpochMilli(now)))
            val km = com.galmerom.karmielnow.domain.pharmacyDistanceKm(service, homeLat, homeLng)
            if (km < Double.MAX_VALUE) Text(String.format(java.util.Locale.US, "%.1f ק״מ מהבית", km))
            if (service.onDuty) {
                Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    androidx.compose.foundation.layout.Box(
                        Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.error),
                        contentAlignment = androidx.compose.ui.Alignment.Center,
                    ) {
                        Icon(
                            painterResource(R.drawable.ic_capsule),
                            contentDescription = "תורן",
                            tint = androidx.compose.ui.graphics.Color.Unspecified,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    Text("תורן", color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(start = 6.dp))
                }
            }
            if (service.openShabbat) Text("פתוח בשבת", color = MaterialTheme.colorScheme.primary)
        }
        if (shabbat) {
            ShabbatActionRow(
                name = service.name,
                address = listOf(service.address, service.city).filter { it.isNotBlank() }.joinToString(", "),
                phone = service.phone,
                lat = service.lat,
                lng = service.lng,
                mapsUrl = service.mapsUrl,
                hoursText = serviceShabbatHoursText(service, motzash),
            )
        } else if (pillActions) {
            // «בילוי» action row as shared pills (R109-1); same dial/maps behavior.
            if (service.phone.isNotBlank() || service.mapsUrl.isNotBlank()) {
                ActionPillRow {
                    if (service.phone.isNotBlank()) {
                        CallPill(onClick = {
                            context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:${service.phone}")))
                        })
                    }
                    if (service.mapsUrl.isNotBlank()) {
                        ActionPill(
                            label = "מפה",
                            onClick = { openHttp(context, service.mapsUrl) },
                            icon = Icons.Outlined.Map,
                        )
                    }
                }
            }
        } else {
            if (service.phone.isNotBlank()) DialButton(service.phone)
            if (service.mapsUrl.isNotBlank()) TextButton(onClick = { openHttp(context, service.mapsUrl) }) { Text("מפה") }
        }
        if (onHide != null) {
            CardFeedActions(false, false, null, hiddenOnly, onHide)
        }
    }
}

private fun CityService.asPlace(): Place = Place(
    id = id,
    name = name,
    kind = kind,
    hours = hours,
    phone = phone,
    address = address,
    city = city,
    mapsUrl = mapsUrl,
    lat = lat,
    lng = lng,
)

@Composable
fun VetPage(now: Long, model: InfoViewModel = viewModel()) {
    val state by model.state.collectAsState()
    val context = LocalContext.current
    LaunchedEffect(Unit) { model.load() }
    val vet = state.vet
    ScrollableFeed(Modifier.fillMaxSize(), Modifier.padding(12.dp)) {
        item { InfoBanner(R.drawable.banner_vet, "וטרינר תורן") }
        val note = vet?.noteHe
        if (!note.isNullOrBlank()) item { Text(note, style = MaterialTheme.typography.bodyLarge) }
        vet?.verifiedAt?.let { whenAt -> item { Text("עודכן ${formatDate(whenAt)}", style = MaterialTheme.typography.labelLarge) } }
        items(vet?.entries.orEmpty(), key = { it.name }) { entry ->
            val place = Place(id = entry.name, name = entry.name, kind = "vet", hours = entry.hours, phone = entry.phone, address = entry.address, mapsUrl = entry.mapsUrl)
            FeedCard(false, null) {
                Text(entry.name, style = MaterialTheme.typography.titleMedium)
                Text(listOf(entry.city, entry.address).filter { it.isNotBlank() }.joinToString(" · "))
                if (entry.hoursHe.isNotBlank()) Text(entry.hoursHe)
                if (entry.hours.isNotEmpty()) Text(openStatusText(place, Instant.ofEpochMilli(now)))
                if (entry.emergencyPhone.isNotBlank()) {
                    TextButton(onClick = {
                        context.startActivity(android.content.Intent(android.content.Intent.ACTION_DIAL, android.net.Uri.parse("tel:${entry.emergencyPhone}")))
                    }) { Text("חירום 24 שעות: ${entry.emergencyPhone}") }
                }
                if (entry.phone.isNotBlank()) DialButton(entry.phone)
                if (entry.mapsUrl.isNotBlank()) TextButton(onClick = { openHttp(context, entry.mapsUrl) }) { Text("מפה") }
            }
        }
    }
}

@Composable
private fun DialButton(phone: String) {
    val context = LocalContext.current
    TextButton(onClick = { context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:$phone"))) }) { Text(phone) }
}

@Composable
fun ShabbatInfoPage(model: InfoViewModel = viewModel()) {
    val state by model.state.collectAsState()
    LaunchedEffect(Unit) { model.load() }
    val doc = state.shabbat
    if (!state.ready || doc == null) {
        Column(Modifier.fillMaxSize().padding(12.dp)) {
            InfoBanner(R.drawable.banner_shabbat, "שבת וחג")
            EmptyNote(if (!state.ready) "טוען…" else "אין מידע כרגע")
        }
        return
    }
    ScrollableFeed(Modifier.fillMaxSize(), Modifier.padding(12.dp)) {
        item { InfoBanner(R.drawable.banner_shabbat, "שבת וחג") }
        item {
            FeedCard(false, null) {
                if (doc.location.isNotBlank()) Text(doc.location, style = MaterialTheme.typography.labelLarge)
                if (doc.shabbat.parasha.isNotBlank()) Text(doc.shabbat.parasha, style = MaterialTheme.typography.titleMedium)
                if (doc.shabbat.date.isNotBlank()) Text(doc.shabbat.date)
                doc.shabbat.candlesAt?.let { Text("הדלקת נרות ${formatClock(it)}") }
                doc.shabbat.havdalahAt?.let { Text("הבדלה ${formatClock(it)}") }
            }
        }
        items(doc.holidays, key = { "${it.date}-${it.title}" }) { holiday ->
            FeedCard(false, null) {
                if (holiday.title.isNotBlank()) Text(holiday.title, style = MaterialTheme.typography.titleMedium)
                if (holiday.date.isNotBlank()) Text(holiday.date)
                holiday.candlesAt?.let { Text("הדלקת נרות ${formatClock(it)}") }
                holiday.havdalahAt?.let { Text("הבדלה ${formatClock(it)}") }
                if (holiday.memo.isNotBlank()) Text(holiday.memo)
            }
        }
    }
}

@Composable
fun LibraryInfoPage(model: InfoViewModel = viewModel()) {
    val state by model.state.collectAsState()
    val context = LocalContext.current
    LaunchedEffect(Unit) { model.load() }
    val doc = state.library
    if (!state.ready || doc == null) {
        Column(Modifier.fillMaxSize().padding(12.dp)) {
            InfoBanner(R.drawable.banner_library, "ספרייה")
            EmptyNote(if (!state.ready) "טוען…" else "אין מידע כרגע")
        }
        return
    }
    ScrollableFeed(Modifier.fillMaxSize(), Modifier.padding(12.dp)) {
        item { InfoBanner(R.drawable.banner_library, "ספרייה") }
        if (doc.address.isNotBlank()) item { Text(doc.address, style = MaterialTheme.typography.titleMedium) }
        items(doc.branches, key = { it.name }) { branch ->
            FeedCard(false, null) {
                if (branch.name.isNotBlank()) Text(branch.name, style = MaterialTheme.typography.titleMedium)
                branch.rows.forEach { row ->
                    val hours = listOf(row.open, row.close).filter { it.isNotBlank() }.joinToString("–")
                    val line = listOf(row.days, hours).filter { it.isNotBlank() }.joinToString(" ")
                    if (line.isNotBlank()) Text(line)
                }
            }
        }
        if (doc.note.isNotBlank()) item { Text(doc.note, style = MaterialTheme.typography.bodyMedium) }
        items(doc.notices, key = { it.title + it.date }) { notice ->
            FeedCard(false, if (notice.url.isBlank()) null else ({ openHttp(context, notice.url) })) {
                Text(notice.title, style = MaterialTheme.typography.titleMedium)
                if (notice.date.isNotBlank()) Text(notice.date)
            }
        }
    }
}

@Composable
fun BloodInfoPage(model: InfoViewModel = viewModel()) {
    val state by model.state.collectAsState()
    val context = LocalContext.current
    LaunchedEffect(Unit) { model.load() }
    val doc = state.blood
    if (!state.ready || doc == null || doc.drives.isEmpty()) {
        Column(Modifier.fillMaxSize().padding(12.dp)) {
            InfoBanner(R.drawable.banner_blood_donation, "התרמת דם")
            EmptyNote(
                when {
                    !state.ready -> "טוען…"
                    doc == null -> "אין מידע כרגע"
                    else -> "אין התרמות בשבועיים הקרובים"
                },
            )
        }
        return
    }
    val today = LocalDate.now(JERUSALEM)
    ScrollableFeed(Modifier.fillMaxSize(), Modifier.padding(12.dp)) {
        item { InfoBanner(R.drawable.banner_blood_donation, "התרמת דם") }
        if (doc.phone.isNotBlank()) item { Text("טלפון לקביעת תור ${doc.phone}", style = MaterialTheme.typography.titleMedium) }
        items(doc.drives, key = { it.date + it.location }) { drive ->
            FeedCard(false, null) {
                bloodDonationRelativeDay(drive.date, today)?.let { relativeDay ->
                    Text(
                        relativeDay,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                val whenLine = listOf(drive.date, listOf(drive.from, drive.to).filter { it.isNotBlank() }.joinToString("–"))
                    .filter { it.isNotBlank() }.joinToString(" ")
                if (whenLine.isNotBlank()) Text(whenLine, style = MaterialTheme.typography.titleMedium)
                if (drive.location.isNotBlank()) Text(drive.location)
                if (drive.address.isNotBlank()) Text(drive.address)
                WazeButton(wazeUrl = drive.wazeUrl)
                if (drive.scheduleUrl.isNotBlank()) TextButton(onClick = { openHttp(context, drive.scheduleUrl) }) { Text("לקביעת תור") }
            }
        }
    }
}

@Composable
fun ProtocolsPage(items: List<Protocol>?, refreshing: Boolean) {
    val hearts = rememberFeedHearts("info-protocols")
    val hidden = rememberFeedHidden("info-protocols")
    var body by remember { mutableStateOf("") }
    var query by remember { mutableStateOf("") }
    var heartsOnly by remember { mutableStateOf(false) }
    var hiddenOnly by remember { mutableStateOf(false) }
    var open by remember { mutableStateOf(setOf<String>()) }
    var showFilterSheet by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().padding(horizontal = 12.dp)) {
        val source = items
        if (source == null) {
            EmptyNote(if (refreshing) "טוען…" else "אין מידע כרגע")
            return@Column
        }
        val bodyOptions = listOf("" to "הכל", "council" to "מליאה", "committee" to "ועדות", "misgav" to "משגב")
        val activeFilters = buildList {
            if (body.isNotBlank()) {
                val label = bodyOptions.firstOrNull { it.first == body }?.second ?: body
                add(ActiveFilter("גוף: $label") { body = "" })
            }
            if (hiddenOnly) add(ActiveFilter("מוסתרים") { hiddenOnly = false })
        }
        val activeCount = activeFilterCount(listOf(body.isNotBlank(), hiddenOnly))
        FeedSearchBar(
            query, { query = it }, "חיפוש", heartsOnly, { heartsOnly = !heartsOnly },
            Modifier.padding(top = 8.dp),
            trailing = { UnifiedFilterButton(activeCount) { showFilterSheet = true } },
        )
        ActiveFilterChips(activeFilters)
        hearts.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        hidden.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        val now = System.currentTimeMillis()
        val shown = applyHiddenFeed(
            com.galmerom.karmielnow.domain.applyHeartsOnly(
                protocolsForScreen(source, body, query, now),
                heartsOnly,
                hearts.ids,
            ) { it.id },
            hidden.ids,
            hiddenOnly,
        ) { it.id }
        if (showFilterSheet) {
            UnifiedFilterSheet(
                resultLabel = "הצג ${shown.size} פרוטוקולים",
                onReset = { body = ""; hiddenOnly = false },
                onDismiss = { showFilterSheet = false },
            ) {
                FilterSection("גוף", Icons.Outlined.AccountBalance) {
                    FilterChipGroup {
                        bodyOptions.forEach { (id, label) ->
                            FilterOptionChip(label, body == id) { body = id }
                        }
                    }
                }
                FilterSection("הצגה", Icons.Outlined.Visibility) {
                    FilterChipGroup {
                        FilterOptionChip("מוסתרים", hiddenOnly) { hiddenOnly = !hiddenOnly }
                    }
                }
            }
        }
        if (shown.isEmpty()) {
            EmptyNote(
                when {
                    hiddenOnly -> "אין פריטים מוסתרים."
                    heartsOnly -> "אין לבבות בסינון הזה."
                    query.isNotBlank() || body.isNotBlank() -> "לא נמצאו תוצאות"
                    else -> "אין מידע כרגע"
                },
            )
        }
        ScrollableFeed(Modifier.weight(1f)) {
            items(shown, key = { it.id }) { item ->
                ProtocolRow(
                    item,
                    item.id in open,
                    item.id in hearts.ids,
                    { hearts.toggle(item.id) },
                    hiddenOnly,
                    { hidden.toggle(item.id, !hiddenOnly) },
                ) {
                    open = if (item.id in open) open - item.id else open + item.id
                }
            }
        }
    }
}

@Composable
private fun ProtocolRow(
    item: Protocol,
    expanded: Boolean,
    hearted: Boolean,
    onHeart: () -> Unit,
    hiddenOnly: Boolean,
    onHide: () -> Unit,
    onToggle: () -> Unit,
) {
    val context = LocalContext.current
    val lines = protocolDisplayLines(item)
    val links = protocolLinks(item)
    FeedCard(false, onToggle) {
        FeedTitleRow(
            item.title,
            hearted,
            onHeart,
            trailing = {
                // R111-4: subtle hide/unhide icon at the top-left, next to the heart.
                IconButton(onClick = onHide) {
                    Icon(
                        if (hiddenOnly) Icons.Outlined.Visibility else Icons.Outlined.VisibilityOff,
                        contentDescription = if (hiddenOnly) "בטל הסתרה" else "הסתר",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            },
        )
        if (item.headline.isNotBlank()) Text(item.headline, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.fillMaxWidth())
        // R111-1: expansion pill above the document buttons.
        if (lines.isNotEmpty()) {
            ExpansionPill(expanded, onToggle)
        }
        // R111-2: short protocol and full transcript pills in one row.
        if (links.isNotEmpty()) {
            Row(
                Modifier.fillMaxWidth().padding(top = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                links.forEach { (label, url) ->
                    ActionPill(
                        label = label,
                        onClick = { openHttp(context, url) },
                        modifier = Modifier.weight(1f),
                        icon = Icons.Outlined.Description,
                    )
                }
            }
        }
        if (expanded && lines.isNotEmpty()) {
            // R111-3: tinted box with a 4dp green accent bar on the right (start in RTL).
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp)
                    .height(IntrinsicSize.Max)
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)),
            ) {
                Box(
                    Modifier
                        .width(4.dp)
                        .fillMaxHeight()
                        .background(MaterialTheme.colorScheme.primary),
                )
                Column(Modifier.weight(1f).padding(10.dp)) {
                    lines.forEach { line ->
                        val heading = line.kind == ProtocolLineKind.HEADING
                        Text(
                            buildAnnotatedString {
                                append(protocolLineMarker(line))
                                protocolBoldSegments(line.text).forEach { (bold, segment) ->
                                    withStyle(
                                        SpanStyle(
                                            fontWeight = if (bold || heading) FontWeight.Bold else FontWeight.Normal,
                                        ),
                                    ) {
                                        append(segment)
                                    }
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = if (line.level >= 2) 16.dp else 0.dp),
                        )
                    }
                }
            }
        }
    }
}
@Composable
fun ServiceFeedCard(
    service: CityService,
    now: Long,
    shabbat: Boolean,
    hearted: Boolean = false,
    onHeart: () -> Unit = {},
    hiddenOnly: Boolean = false,
    onHide: (() -> Unit)? = null,
    homeLat: Double? = null,
    homeLng: Double? = null,
    onPhoto: (String) -> Unit = {},
) {
    ServiceCard(
        service = service,
        now = now,
        shabbat = shabbat,
        homeLat = homeLat,
        homeLng = homeLng,
        hearted = hearted,
        onHeart = onHeart,
        hiddenOnly = hiddenOnly,
        onHide = onHide,
        onPhoto = onPhoto,
        pillActions = true,
    )
}

