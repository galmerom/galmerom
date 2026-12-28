package com.galmerom.karmielnow.ui

import android.app.Application
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.LocalPharmacy
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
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
import com.galmerom.karmielnow.domain.motzashServices
import com.galmerom.karmielnow.domain.shabbatServices
import com.galmerom.karmielnow.domain.shabbatUntilLabel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate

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

@Composable
fun YardWastePage(model: InfoViewModel = viewModel()) {
    val state by model.state.collectAsState()
    LaunchedEffect(Unit) { model.load() }
    val yard = state.yard
    val selectedName = state.neighborhood.ifBlank { yard?.defaultNeighborhood.orEmpty() }
    LaunchedEffect(yard?.defaultNeighborhood, state.neighborhood) {
        val fallback = yard?.defaultNeighborhood.orEmpty()
        if (state.neighborhood.isBlank() && fallback.isNotBlank()) model.saveNeighborhood(fallback)
    }
    val area = yard?.neighborhoods?.firstOrNull { it.name == selectedName }
    val scroll = rememberScrollState()
    Box(Modifier.fillMaxSize()) {
    Column(Modifier.fillMaxSize().verticalScroll(scroll).padding(16.dp)) {
        Text("פינוי גזם", style = MaterialTheme.typography.titleLarge)
        area?.let {
            Text(
                "שכונת ${it.name} · יום הוצאה: ${it.dayHe} ${it.hours} · האיסוף למחרת",
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(vertical = 8.dp),
            )
        }
        yard?.neighborhoods?.forEach { item ->
            TextButton(onClick = { model.saveNeighborhood(item.name) }) {
                Text(if (item.name == selectedName) "✓ ${item.name}" else item.name)
            }
        }
        yard?.rules?.forEach { Text("• $it", style = MaterialTheme.typography.bodyLarge) }
        yard?.site?.let { site ->
            Text(site.name, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 8.dp))
            Text(site.address)
            Text(site.hoursHe)
            if (yard.phone.isNotBlank()) DialButton(yard.phone)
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
    LaunchedEffect(Unit) { model.load() }
    var zoom by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf<String?>(null) }
    val rows = com.galmerom.karmielnow.domain.applyHeartsOnly(shabbatServices(state.services, kind), heartsOnly, hearts.ids) { it.id }
    val drinks = com.galmerom.karmielnow.domain.applyHeartsOnly(
        if (kind == "supermarket") shabbatServices(state.services, "drinks") else emptyList(),
        heartsOnly,
        hearts.ids,
    ) { it.id }
    val motzash = com.galmerom.karmielnow.domain.applyHeartsOnly(motzashServices(state.services, kind), heartsOnly, hearts.ids) { it.id }
    val motzashDrinks = com.galmerom.karmielnow.domain.applyHeartsOnly(
        if (kind == "supermarket") motzashServices(state.services, "drinks") else emptyList(),
        heartsOnly,
        hearts.ids,
    ) { it.id }
    Column(Modifier.fillMaxSize()) {
        FilterBar {
            HeartFilterToggle(heartsOnly, onToggle = { heartsOnly = !heartsOnly })
        }
        hearts.error?.let { Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(horizontal = 12.dp)) }
        ScrollableFeed(Modifier.weight(1f), Modifier.padding(12.dp)) {
            if (rows.isEmpty() && drinks.isEmpty() && motzash.isEmpty() && motzashDrinks.isEmpty()) {
                item { EmptyNote(if (heartsOnly) "אין לבבות בסינון הזה." else "אין מקומות עם שעות ידועות.") }
            }
            items(rows, key = { it.id }) {
                ServiceCard(it, now, shabbat = true, hearted = it.id in hearts.ids, onHeart = { hearts.toggle(it.id) }) { zoom = it }
            }
            if (drinks.isNotEmpty()) {
                item { Text("חנויות משקאות", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 12.dp)) }
                items(drinks, key = { "d:${it.id}" }) {
                    ServiceCard(it, now, shabbat = true, hearted = it.id in hearts.ids, onHeart = { hearts.toggle(it.id) }) { zoom = it }
                }
            }
            if (motzash.isNotEmpty() || motzashDrinks.isNotEmpty()) {
                item { Text("במוצאי שבת", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 12.dp)) }
            }
            items(motzash, key = { "m:${it.id}" }) {
                ServiceCard(it, now, shabbat = true, hearted = it.id in hearts.ids, onHeart = { hearts.toggle(it.id) }) { zoom = it }
            }
            if (motzashDrinks.isNotEmpty()) {
                item { Text("חנויות משקאות", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 8.dp)) }
                items(motzashDrinks, key = { "md:${it.id}" }) {
                    ServiceCard(it, now, shabbat = true, hearted = it.id in hearts.ids, onHeart = { hearts.toggle(it.id) }) { zoom = it }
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
    homeLat: Double? = null,
    homeLng: Double? = null,
    hearted: Boolean = false,
    onHeart: () -> Unit = {},
    hiddenOnly: Boolean = false,
    onHide: (() -> Unit)? = null,
    onPhoto: (String) -> Unit = {},
) {
    val context = LocalContext.current
    val showHeart = shabbat || onHide != null
    FeedCard(false, null) {
        if (!service.photoUrl.isNullOrBlank()) {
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
            shabbatUntilLabel(service.shabbatHours, service.open24h, service.hoursKnown)?.let { Text(it) }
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
                        Icon(Icons.Outlined.LocalPharmacy, contentDescription = "תורן", tint = androidx.compose.ui.graphics.Color.White)
                    }
                    Text("תורן", color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(start = 6.dp))
                }
            }
            if (service.openShabbat) Text("פתוח בשבת", color = MaterialTheme.colorScheme.primary)
        }
        if (service.phone.isNotBlank()) DialButton(service.phone)
        if (service.mapsUrl.isNotBlank()) TextButton(onClick = { openHttp(context, service.mapsUrl) }) { Text("מפה") }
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
    if (!state.ready) {
        EmptyNote("טוען…")
        return
    }
    val doc = state.shabbat
    if (doc == null) {
        EmptyNote("אין מידע כרגע")
        return
    }
    ScrollableFeed(Modifier.fillMaxSize(), Modifier.padding(12.dp)) {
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
    if (!state.ready) {
        EmptyNote("טוען…")
        return
    }
    val doc = state.library
    if (doc == null) {
        EmptyNote("אין מידע כרגע")
        return
    }
    ScrollableFeed(Modifier.fillMaxSize(), Modifier.padding(12.dp)) {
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
    if (!state.ready) {
        EmptyNote("טוען…")
        return
    }
    val doc = state.blood
    if (doc == null) {
        EmptyNote("אין מידע כרגע")
        return
    }
    if (doc.drives.isEmpty()) {
        EmptyNote("אין התרמות בשבועיים הקרובים")
        return
    }
    val today = LocalDate.now(JERUSALEM)
    ScrollableFeed(Modifier.fillMaxSize(), Modifier.padding(12.dp)) {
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
    Column(Modifier.fillMaxSize().padding(horizontal = 12.dp)) {
        val source = items
        if (source == null) {
            EmptyNote(if (refreshing) "טוען…" else "אין מידע כרגע")
            return@Column
        }
        FeedSearchBar(query, { query = it }, "חיפוש", heartsOnly, { heartsOnly = !heartsOnly }, Modifier.padding(top = 8.dp))
        FilterBar {
            FilterMenu(
                "גוף",
                body,
                listOf("" to "הכל", "council" to "מליאה", "committee" to "ועדות", "misgav" to "משגב"),
            ) { body = it }
            FilterChipToggle("מוסתרים", hiddenOnly) { hiddenOnly = !hiddenOnly }
        }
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
    FeedCard(false, onToggle) {
        FeedTitleRow(item.title, hearted, onHeart)
        if (item.headline.isNotBlank()) Text(item.headline, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.fillMaxWidth())
        if (expanded) {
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
        protocolLinks(item).forEach { (label, url) ->
            TextButton(onClick = { openHttp(context, url) }) { Text(label) }
        }
        CardFeedActions(expanded, lines.isNotEmpty(), if (lines.isNotEmpty()) onToggle else null, hiddenOnly, onHide)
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
    ServiceCard(service, now, shabbat, homeLat, homeLng, hearted, onHeart, hiddenOnly, onHide, onPhoto)
}

