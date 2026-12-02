package com.galmerom.karmielnow.ui

import android.app.Application
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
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
import com.galmerom.karmielnow.domain.alertsForFeed
import com.galmerom.karmielnow.domain.findStreet
import com.galmerom.karmielnow.domain.isOpenNow
import com.galmerom.karmielnow.domain.openStatusText
import com.galmerom.karmielnow.domain.shabbatServices
import com.galmerom.karmielnow.domain.shabbatUntilLabel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Instant

data class InfoState(
    val yard: YardWaste? = null,
    val terem: TeremPlace? = null,
    val note: String = "",
    val mohUrl: String = "",
    val services: List<CityService> = emptyList(),
    val neighborhood: String = "",
)

class InfoViewModel(app: Application) : AndroidViewModel(app) {
    private val repo = InfoRepository()
    private val settings = SettingsStore(app)
    private val _state = MutableStateFlow(InfoState())
    val state = _state.asStateFlow()

    fun load() {
        viewModelScope.launch {
            val saved = settings.settings.first().yardNeighborhood
            _state.update {
                it.copy(
                    yard = repo.yard() ?: it.yard,
                    terem = repo.terem() ?: it.terem,
                    note = repo.pharmacyNote().noteHe,
                    mohUrl = repo.pharmacyNote().mohUrl,
                    services = repo.services() ?: it.services,
                    neighborhood = saved,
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
}

@Composable
fun InfoMenu(onPick: (String) -> Unit) {
    SubMenuScreen(
        listOf(
            RoundIcon("פינוי גזם", R.drawable.kn_info_yard_waste) { onPick("yard") },
            RoundIcon("התראות עירייה", R.drawable.kn_info_city_alerts) { onPick("alerts") },
            RoundIcon("טרם", R.drawable.kn_info_terem) { onPick("terem") },
            RoundIcon("בתי מרקחת", R.drawable.kn_info_pharmacies) { onPick("pharmacies") },
        ),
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
    var query by rememberMutable("")
    LaunchedEffect(Unit) { model.load() }
    val yard = state.yard
    val picked = yard?.neighborhoods?.firstOrNull { it.name == state.neighborhood }
    val found = yard?.let { findStreet(it, query) }
    val shown = found ?: picked
    Column(Modifier.fillMaxSize().padding(16.dp)) {
        Text("פינוי גזם", style = MaterialTheme.typography.titleLarge)
        OutlinedTextField(query, { query = it }, label = { Text("חיפוש רחוב") }, modifier = Modifier.fillMaxWidth())
        yard?.neighborhoods?.forEach { area ->
            TextButton(onClick = { model.saveNeighborhood(area.name) }) {
                Text(if (area.name == state.neighborhood) "✓ ${area.name}" else area.name)
            }
        }
        shown?.let { area ->
            Text("יום הוצאה: ${area.dayHe} ${area.hours} · האיסוף למחרת", style = MaterialTheme.typography.titleMedium)
        }
        yard?.rules?.forEach { Text("• $it", style = MaterialTheme.typography.bodyLarge) }
        yard?.site?.let { site ->
            Text(site.name, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 8.dp))
            Text(site.address)
            Text(site.hoursHe)
            if (yard.phone.isNotBlank()) DialButton(yard.phone)
        }
    }
}

@Composable
fun CityAlertsPage(state: UiState, now: Long) {
    val context = LocalContext.current
    val alerts = alertsForFeed(state.alerts, now)
    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 12.dp)) {
        if (alerts.isEmpty()) item { EmptyNote("אין התראות פעילות.") }
        items(alerts, key = { it.id }) { alert ->
            AlertCard(alert, highlighted = false) { alert.url?.let { openHttp(context, it) } }
        }
    }
}

@Composable
fun TeremPage(now: Long, model: InfoViewModel = viewModel()) {
    val state by model.state.collectAsState()
    LaunchedEffect(Unit) { model.load() }
    val terem = state.terem
    Column(Modifier.fillMaxSize().padding(16.dp)) {
        if (terem == null) {
            EmptyNote("אין פרטי טרם.")
            return@Column
        }
        Text(terem.name, style = MaterialTheme.typography.headlineSmall)
        if (terem.subtitle.isNotBlank()) Text(terem.subtitle)
        val place = Place(id = "terem", name = terem.name, kind = "urgent_care", hours = terem.hours, phone = terem.phone, address = terem.address, mapsUrl = terem.mapsUrl)
        Text(openStatusText(place, Instant.ofEpochMilli(now)))
        if (terem.phone.isNotBlank()) DialButton(terem.phone)
        if (terem.mapsUrl.isNotBlank()) {
            val context = LocalContext.current
            TextButton(onClick = { openHttp(context, terem.mapsUrl) }) { Text("מפה") }
        }
        if (terem.noteHe.isNotBlank()) Text(terem.noteHe)
    }
}

@Composable
fun PharmacyPage(now: Long, model: InfoViewModel = viewModel()) {
    val state by model.state.collectAsState()
    LaunchedEffect(Unit) { model.load() }
    val context = LocalContext.current
    val rows = state.services.filter { it.kind == "pharmacy" }.sortedWith(
        compareBy<CityService> { !isOpenNow(it.asPlace(), now) }.thenBy { it.distanceKm ?: Double.MAX_VALUE },
    )
    LazyColumn(Modifier.fillMaxSize().padding(12.dp)) {
        if (state.note.isNotBlank()) item { Text(state.note, style = MaterialTheme.typography.bodyLarge) }
        if (state.mohUrl.isNotBlank()) item { TextButton(onClick = { openHttp(context, state.mohUrl) }) { Text("אתר משרד הבריאות") } }
        items(rows, key = { it.id }) { service -> ServiceCard(service, now, shabbat = false) }
    }
}

@Composable
fun ShabbatServicePage(kind: String, now: Long, model: InfoViewModel = viewModel()) {
    val state by model.state.collectAsState()
    LaunchedEffect(Unit) { model.load() }
    val rows = shabbatServices(state.services, kind)
    LazyColumn(Modifier.fillMaxSize().padding(12.dp)) {
        if (rows.isEmpty()) item { EmptyNote("אין מקומות עם שעות ידועות.") }
        items(rows, key = { it.id }) { ServiceCard(it, now, shabbat = true) }
    }
}

@Composable
private fun ServiceCard(service: CityService, now: Long, shabbat: Boolean) {
    val context = LocalContext.current
    FeedCard(false, null) {
        Text(service.name, style = MaterialTheme.typography.titleMedium)
        if (service.address.isNotBlank()) Text(service.address)
        if (shabbat) {
            shabbatUntilLabel(service.shabbatHours, service.open24h, service.hoursKnown)?.let { Text(it) }
        } else {
            Text(openStatusText(service.asPlace(), Instant.ofEpochMilli(now)))
            if (service.openShabbat) Text("פתוח בשבת", color = MaterialTheme.colorScheme.primary)
        }
        if (service.phone.isNotBlank()) DialButton(service.phone)
        if (service.mapsUrl.isNotBlank()) TextButton(onClick = { openHttp(context, service.mapsUrl) }) { Text("מפה") }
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
private fun DialButton(phone: String) {
    val context = LocalContext.current
    TextButton(onClick = { context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:$phone"))) }) { Text(phone) }
}

@Composable
private fun rememberMutable(initial: String): androidx.compose.runtime.MutableState<String> =
    androidx.compose.runtime.remember { mutableStateOf(initial) }
