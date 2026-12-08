package com.galmerom.karmielnow.ui

import android.app.Application
import android.content.Intent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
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
import com.galmerom.karmielnow.data.AppConfigRepository
import com.galmerom.karmielnow.data.DocSnapshot
import com.galmerom.karmielnow.data.DoctorRequestRepository
import com.galmerom.karmielnow.data.SettingsStore
import com.galmerom.karmielnow.data.WebhookClient
import com.galmerom.karmielnow.domain.DISTANCES
import com.galmerom.karmielnow.domain.DocResult
import com.galmerom.karmielnow.domain.DoctorField
import com.galmerom.karmielnow.domain.JERUSALEM
import com.galmerom.karmielnow.domain.PREFS
import com.galmerom.karmielnow.domain.filterFields
import com.galmerom.karmielnow.domain.untilFor
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

object DocInbox {
    private val pending = MutableStateFlow<String?>(null)
    val requestId: StateFlow<String?> = pending.asStateFlow()

    fun offer(intent: Intent?) {
        if (intent?.getStringExtra("kind") == "kn_doc") pending.value = intent.getStringExtra("req_id")
    }
}

private const val DOC_WAIT_MS = 20L * 60 * 1000

class DoctorSearchViewModel(app: Application) : AndroidViewModel(app) {
    private val repo = DoctorRequestRepository()
    private val configRepo = AppConfigRepository()
    private val hooks = WebhookClient()
    private val settings = SettingsStore(app)
    private val _fields = MutableStateFlow<List<DoctorField>>(emptyList())
    val fields = _fields.asStateFlow()
    private val _id = MutableStateFlow("")
    val requestId = _id.asStateFlow()
    private val _snap = MutableStateFlow(DocSnapshot())
    val snap = _snap.asStateFlow()
    private val _delivery = MutableStateFlow("")
    val delivery = _delivery.asStateFlow()
    private var listenJob: kotlinx.coroutines.Job? = null

    init {
        viewModelScope.launch {
            _fields.value = configRepo.load().fields
            val saved = settings.settings.first().docRequestId
            if (saved.isNotBlank()) open(saved)
        }
    }

    fun open(id: String) {
        if (id.isBlank() || (id == _id.value && listenJob?.isActive == true)) return
        _id.value = id
        listenJob?.cancel()
        listenJob = viewModelScope.launch {
            settings.update { it.copy(docRequestId = id) }
            repo.listen(id).collect { _snap.value = it }
        }
    }

    fun search(
        specialtyName: String,
        specialtyCode: String,
        doctorName: String,
        distance: String,
        pref: String,
        until: String,
        email: String,
        uid: String,
    ) {
        viewModelScope.launch {
            val id = runCatching {
                repo.create(specialtyName, specialtyCode, doctorName, distance, pref, until, email, uid)
            }.getOrNull()
            if (id == null) {
                _snap.value = DocSnapshot(status = "failed", errorHe = "השליחה נכשלה")
                return@launch
            }
            open(id)
            deliver(id)
        }
    }

    fun retry() {
        val id = _id.value
        if (id.isBlank()) return
        viewModelScope.launch { deliver(id) }
    }

    private suspend fun deliver(id: String) {
        val hook = configRepo.load().doc
        _delivery.value = when {
            hook.url.isBlank() -> "blank"
            hooks.post(hook, "kn_doc", id) -> "ok"
            else -> "fail"
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DoctorSearchScreen(
    email: String,
    uid: String,
    openedRequest: String?,
    model: DoctorSearchViewModel = viewModel(),
) {
    val context = LocalContext.current
    val fields by model.fields.collectAsState()
    val requestId by model.requestId.collectAsState()
    val snap by model.snap.collectAsState()
    val delivery by model.delivery.collectAsState()
    var specialty by remember { mutableStateOf("") }
    var code by remember { mutableStateOf("") }
    var doctor by remember { mutableStateOf("") }
    var window by remember { mutableStateOf("month") }
    var customUntil by remember { mutableStateOf("") }
    var distance by remember { mutableStateOf("") }
    var distanceMenu by remember { mutableStateOf(false) }
    var pref by remember { mutableStateOf("") }
    var showDate by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf(false) }
    fun clearSearch() {
        specialty = ""
        code = ""
        doctor = ""
        window = "month"
        customUntil = ""
        distance = ""
        pref = ""
        editing = true
    }
    LaunchedEffect(openedRequest) { if (!openedRequest.isNullOrBlank()) model.open(openedRequest) }
    val today = LocalDate.now(JERUSALEM)
    val until = if (window == "date" && customUntil.isNotBlank()) customUntil else untilFor(window, today)
    val suggestions = filterFields(specialty, fields).takeIf { specialty.isNotBlank() && code.isBlank() }.orEmpty()
    val ready = (specialty.isNotBlank() || doctor.isNotBlank()) && distance.isNotBlank() && pref.isNotBlank()
    val waiting = snap.status != "failed" && snap.status != "done"
    val timedOut = waiting && snap.createdAt != null && System.currentTimeMillis() - snap.createdAt!! > DOC_WAIT_MS
    val showResults = requestId.isNotBlank() && !editing
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
        if (!showResults) {
            OutlinedTextField(
                specialty,
                {
                    specialty = it
                    code = ""
                },
                label = { Text("תחום") },
                modifier = Modifier.fillMaxWidth(),
            )
            if (suggestions.isNotEmpty()) {
                Column(Modifier.heightIn(max = 220.dp).verticalScroll(rememberScrollState())) {
                    suggestions.forEach { field ->
                        Text(
                            field.v,
                            modifier = Modifier.fillMaxWidth().clickable {
                                specialty = field.v
                                code = field.k
                            }.padding(vertical = 6.dp),
                        )
                    }
                }
            }
            OutlinedTextField(doctor, { doctor = it }, label = { Text("שם רופא (לא חובה)") }, modifier = Modifier.fillMaxWidth())
            Text("עד מתי", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 8.dp))
            Row {
                TextButton(onClick = { window = "month" }) { Text(if (window == "month") "✓ חודש" else "חודש") }
                TextButton(onClick = { window = "week" }) { Text(if (window == "week") "✓ שבוע" else "שבוע") }
                TextButton(onClick = { showDate = true }) { Text(if (window == "date") "✓ $customUntil" else "תאריך אחר…") }
            }
            Text("מרחק", style = MaterialTheme.typography.titleMedium)
            Box(Modifier.fillMaxWidth()) {
                TextButton(onClick = { distanceMenu = true }, modifier = Modifier.fillMaxWidth()) {
                    Text(
                        DISTANCES.firstOrNull { it.first == distance }?.second ?: "בחר מרחק",
                        maxLines = 1,
                        softWrap = false,
                    )
                }
                DropdownMenu(expanded = distanceMenu, onDismissRequest = { distanceMenu = false }) {
                    DISTANCES.forEach { (id, label) ->
                        DropdownMenuItem(
                            text = { Text(label, maxLines = 1, softWrap = false) },
                            onClick = {
                                distance = id
                                distanceMenu = false
                            },
                        )
                    }
                }
            }
            Text("סוג תור", style = MaterialTheme.typography.titleMedium)
            Row {
                PREFS.forEach { (id, label) ->
                    TextButton(onClick = { pref = id }) { Text(if (pref == id) "✓ $label" else label) }
                }
            }
            Button(
                onClick = {
                    editing = false
                    model.search(specialty, code, doctor, distance, pref, until, email, uid)
                },
                enabled = ready,
                modifier = Modifier.fillMaxWidth(),
            ) { Text("חפש") }
        }
        when (delivery) {
            "blank" -> Text("החיפוש עוד לא הופעל, הבקשה נשמרה")
            "fail" -> {
                Text("לא הצלחתי להעביר לבוט")
                TextButton(onClick = { model.retry() }) { Text("נסה שוב") }
            }
        }
        if (showResults) {
            TextButton(onClick = { clearSearch() }) { Text("חיפוש חדש") }
            Text(
                when {
                    snap.status == "failed" -> snap.errorHe ?: "הבוט לא זמין כרגע"
                    snap.status == "checking" -> "מחפש עכשיו במכבי…"
                    timedOut && snap.status != "done" -> "הבוט לא זמין כרגע"
                    snap.status == "done" && snap.results.isEmpty() && snap.exceptions.isEmpty() -> "לא נמצא תור מתאים"
                    snap.status == "done" -> "${snap.resultCount} רופאים · מהתור הקרוב ביותר" +
                        snap.specialtyUsed.takeIf { it.isNotBlank() }?.let { " · תחום: $it" }.orEmpty()
                    else -> "הבקשה נשלחה, מחפש…"
                },
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(top = 8.dp),
            )
            snap.results.forEach { result -> DocResultCard(result) { openHttp(context, it) } }
            if (snap.exceptions.isNotEmpty()) {
                Text("מחוץ לרשימה (תור תוך יומיים)", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 12.dp))
                snap.exceptions.forEach { result -> DocResultCard(result) { openHttp(context, it) } }
            }
            TextButton(onClick = { clearSearch() }) { Text("חיפוש חדש") }
        }
    }
    if (showDate) {
        val picker = rememberDatePickerState()
        DatePickerDialog(
            onDismissRequest = { showDate = false },
            confirmButton = {
                TextButton(onClick = {
                    picker.selectedDateMillis?.let { millis ->
                        customUntil = Instant.ofEpochMilli(millis).atZone(ZoneId.of("UTC")).toLocalDate().format(DateTimeFormatter.ISO_LOCAL_DATE)
                        window = "date"
                    }
                    showDate = false
                }) { Text("אישור") }
            },
            dismissButton = { TextButton(onClick = { showDate = false }) { Text("ביטול") } },
        ) { DatePicker(picker) }
    }
}

@Composable
private fun DocResultCard(result: DocResult, open: (String) -> Unit) {
    Column(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
        Text(result.name, style = MaterialTheme.typography.titleMedium)
        val where = listOf(result.city, result.address).filter { it.isNotBlank() }.joinToString(" · ")
        if (where.isNotBlank()) Text(where)
        if (result.tierHe.isNotBlank()) Text(result.tierHe, color = MaterialTheme.colorScheme.primary)
        result.slots.forEach { slot ->
            val kind = slot.typeHe.ifBlank { if (slot.type == "phone") "טלפון" else "מרפאה" }
            Text("$kind: ${slot.text}")
        }
        if (result.link.isNotBlank()) TextButton(onClick = { open(result.link) }) { Text("לכרטיס הרופא במכבי") }
    }
}
