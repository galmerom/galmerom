package com.galmerom.karmielnow.ui

import android.app.Application
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.rememberScrollState
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.galmerom.karmielnow.data.AppConfigRepository
import com.galmerom.karmielnow.data.DocSnapshot
import com.galmerom.karmielnow.data.DoctorRequestRepository
import com.galmerom.karmielnow.data.SettingsStore
import com.galmerom.karmielnow.data.WatchRepository
import com.galmerom.karmielnow.domain.DISTANCES
import com.galmerom.karmielnow.domain.KnWatch
import com.galmerom.karmielnow.domain.WatchKind
import com.galmerom.karmielnow.domain.UserRole
import com.galmerom.karmielnow.domain.buildDoctorWatchFields
import com.galmerom.karmielnow.domain.doctorWatchNeedsSpecialty
import com.galmerom.karmielnow.domain.formatWatchUntil
import com.galmerom.karmielnow.domain.watchHelpTextDoctor
import com.galmerom.karmielnow.domain.DocResult
import com.galmerom.karmielnow.domain.DoctorField
import com.galmerom.karmielnow.domain.JERUSALEM
import com.galmerom.karmielnow.domain.PREFS
import com.galmerom.karmielnow.domain.doctorSearchSummary
import com.galmerom.karmielnow.domain.filterFields
import com.galmerom.karmielnow.domain.nearestDocSlot
import com.galmerom.karmielnow.domain.untilFor
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.coroutineScope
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
    private val watchRepo = WatchRepository()
    private val settings = SettingsStore(app)
    private val _fields = MutableStateFlow<List<DoctorField>>(emptyList())
    val fields = _fields.asStateFlow()
    private val _id = MutableStateFlow("")
    val requestId = _id.asStateFlow()
    private val _snap = MutableStateFlow(DocSnapshot())
    val snap = _snap.asStateFlow()
    private val _activeWatches = MutableStateFlow<List<KnWatch>>(emptyList())
    val activeWatches = _activeWatches.asStateFlow()
    private val _endedWatches = MutableStateFlow<List<KnWatch>>(emptyList())
    val endedWatches = _endedWatches.asStateFlow()
    private var listenJob: kotlinx.coroutines.Job? = null
    private var watchJob: kotlinx.coroutines.Job? = null
    private var boundUid: String? = null

    // Push ids stay in DocInbox/WatchInbox after delivery, so remember which
    // ones were already consumed: a stale id on a later normal entry must
    // show the fresh form (item 5), not reopen the old push.
    private var consumedRequestPush: String? = null
    private var consumedWatchPush: String? = null
    private val _highlightWatchId = MutableStateFlow<String?>(null)
    val highlightWatchId = _highlightWatchId.asStateFlow()

    init {
        // Item 5: do not restore the last search; open on a fresh form.
        viewModelScope.launch {
            _fields.value = configRepo.load().fields
        }
    }

    /**
     * Called on every entry to the screen and whenever a push id changes
     * while it is open. A new push opens its request/watch; anything else
     * (normal navigation, or a stale already-consumed push id) resets to
     * the fresh search form.
     */
    fun onScreenEntered(openedRequest: String?, scrollToWatchId: String?) {
        val newWatchPush = scrollToWatchId?.takeIf { it.isNotBlank() && it != consumedWatchPush }
        val newRequestPush = openedRequest?.takeIf { it.isNotBlank() && it != consumedRequestPush }
        when {
            newWatchPush != null -> {
                consumedWatchPush = newWatchPush
                _highlightWatchId.value = newWatchPush
                // Clear any old one-time result so «לא נמצא תור מתאים» never
                // sits above a found watch (item 7.4).
                clearCurrentResult()
            }
            newRequestPush != null -> {
                consumedRequestPush = newRequestPush
                _highlightWatchId.value = null
                open(newRequestPush)
            }
            else -> {
                _highlightWatchId.value = null
                clearCurrentResult()
            }
        }
    }

    private fun clearCurrentResult() {
        listenJob?.cancel()
        listenJob = null
        _id.value = ""
        _snap.value = DocSnapshot()
    }

    /** «נקה חיפושים ישנים»: forget the saved last request; active watches stay. */
    fun clearOldSearches() {
        clearCurrentResult()
        viewModelScope.launch {
            settings.update { it.copy(docRequestId = "") }
        }
    }

    fun deleteWatch(id: String) {
        viewModelScope.launch { runCatching { watchRepo.delete(id) } }
    }

    fun bindUser(uid: String) {
        if (uid.isBlank() || uid == boundUid) return
        boundUid = uid
        watchJob?.cancel()
        val since = System.currentTimeMillis() - 7L * 24 * 60 * 60 * 1000
        watchJob = viewModelScope.launch {
            coroutineScope {
                launch {
                    watchRepo.listenActive(uid).collect { list ->
                        _activeWatches.value = list.filter { it.kind != WatchKind.MEDICINE }
                    }
                }
                launch {
                    watchRepo.listenEnded(uid, since).collect { list ->
                        _endedWatches.value = list.filter { it.kind != WatchKind.MEDICINE }
                    }
                }
            }
        }
    }

    fun stopWatch(id: String) {
        viewModelScope.launch { runCatching { watchRepo.stop(id) } }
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
        role: UserRole,
        enableWatch: Boolean,
        intervalHours: Int,
        notifyOnMiss: Boolean,
    ) {
        viewModelScope.launch {
            val id = runCatching {
                repo.create(specialtyName, specialtyCode, doctorName, distance, pref, until, email, uid)
            }.getOrNull()
            if (id == null) {
                _snap.value = DocSnapshot(status = "failed", errorHe = "השליחה נכשלה")
                return@launch
            }
            if (enableWatch) {
                val watchFields = buildDoctorWatchFields(
                    specialtyName,
                    specialtyCode,
                    doctorName,
                    distance,
                    pref,
                    until,
                    intervalHours,
                    notifyOnMiss,
                    email,
                    uid,
                    role,
                )
                if (watchFields == null) {
                    _snap.value = DocSnapshot(status = "failed", errorHe = "לא הצלחתי ליצור מעקב")
                    return@launch
                }
                runCatching { watchRepo.create(watchFields) }
            }
            open(id)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun DoctorSearchScreen(
    email: String,
    uid: String,
    role: UserRole,
    openedRequest: String?,
    scrollToWatchId: String? = null,
    model: DoctorSearchViewModel = viewModel(),
) {
    val context = LocalContext.current
    val fields by model.fields.collectAsState()
    val requestId by model.requestId.collectAsState()
    val snap by model.snap.collectAsState()
    val activeWatches by model.activeWatches.collectAsState()
    val endedWatches by model.endedWatches.collectAsState()
  var specialty by remember { mutableStateOf("") }
    var code by remember { mutableStateOf("") }
    var doctor by remember { mutableStateOf("") }
    var window by remember { mutableStateOf("days2") }
    var customUntil by remember { mutableStateOf("") }
    var distance by remember { mutableStateOf("near") }
    var pref by remember { mutableStateOf("both") }
    var showDate by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf(false) }
    var watchOn by remember { mutableStateOf(false) }
    var intervalHours by remember { mutableStateOf(2) }
    var notifyOnMiss by remember { mutableStateOf(false) }
    var showIntervalPicker by remember { mutableStateOf(false) }
    var endedExpanded by remember { mutableStateOf(false) }
    var confirmClear by remember { mutableStateOf(false) }
    var searchedSummary by remember { mutableStateOf("") }
    var scrollTargetY by remember { mutableStateOf(0) }
    val highlightWatchId by model.highlightWatchId.collectAsState()
    val scroll = rememberScrollState()
    LaunchedEffect(uid) { model.bindUser(uid) }
    LaunchedEffect(openedRequest, scrollToWatchId) {
        model.onScreenEntered(openedRequest, scrollToWatchId)
    }
    LaunchedEffect(highlightWatchId) {
        scrollTargetY = 0
        if (!highlightWatchId.isNullOrBlank()) endedExpanded = true
    }
    LaunchedEffect(scrollTargetY, highlightWatchId) {
        if (scrollTargetY > 0 && !highlightWatchId.isNullOrBlank()) {
            scroll.animateScrollTo(scrollTargetY)
        }
    }
    val today = LocalDate.now(JERUSALEM)
    val until = if (window == "date" && customUntil.isNotBlank()) customUntil else untilFor(window, today)
    val untilChipDays2 = "יומיים · עד ${formatWatchUntil(untilFor("days2", today))}"
    val suggestions = filterFields(specialty, fields).takeIf { specialty.isNotBlank() && code.isBlank() }.orEmpty()
    val hasSpecialty = doctorWatchNeedsSpecialty(specialty, code)
    val ready = (specialty.isNotBlank() || doctor.isNotBlank()) && distance.isNotBlank() && pref.isNotBlank()
    val watchAllowed = hasSpecialty
    val waiting = snap.status != "failed" && snap.status != "done"
    val timedOut = waiting && snap.createdAt != null && System.currentTimeMillis() - snap.createdAt!! > DOC_WAIT_MS
    val showResults = requestId.isNotBlank() && !editing
    val foundWatchShown = endedWatches.any { it.status == "found" && (endedExpanded || it.id == highlightWatchId) }
    val statusText = when {
        snap.status == "failed" -> snap.errorHe ?: "הבוט לא זמין כרגע"
        snap.status == "checking" -> "מחפש עכשיו במכבי…"
        timedOut && snap.status != "done" -> "הבוט לא זמין כרגע"
        snap.status == "done" && snap.results.isEmpty() && snap.exceptions.isEmpty() ->
            if (foundWatchShown) "" else "לא נמצא תור מתאים"
        snap.status == "done" -> "${snap.resultCount} רופאים · מהתור הקרוב ביותר" +
            snap.specialtyUsed.takeIf { it.isNotBlank() }?.let { " · תחום: $it" }.orEmpty()
        else -> "הבקשה נשלחה, מחפש…"
    }
    Column(Modifier.fillMaxSize().verticalScroll(scroll).padding(16.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChipToggle("רופאים", true) { }
            Text(
                "מכונים (בקרוב)",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 8.dp),
            )
        }
        if (showResults) {
            // R110-13: soft light-green summary card; specialty bold on the
            // first line, calmer details under it, white pill to change the
            // search. No appointment-type filter.
            val summaryTitle = specialty.ifBlank { snap.specialtyUsed }
                .ifBlank { doctor }.ifBlank { "חיפוש רופא" }
            val summaryDetails = doctorSearchSummary(
                specialty = "",
                doctor = if (summaryTitle == doctor) "" else doctor,
                distance = distance,
                windowLabel = when (window) {
                    "days2" -> "יומיים"
                    "week" -> "שבוע"
                    "month" -> "חודש"
                    else -> ""
                },
                until = until,
                pref = pref,
            )
            Surface(
                Modifier
                    .fillMaxWidth()
                    .padding(vertical = 6.dp)
                    .border(
                        1.dp,
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.35f),
                        RoundedCornerShape(16.dp),
                    ),
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.primaryContainer,
            ) {
                Column(
                    Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            summaryTitle,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f),
                        )
                        OutlinedButton(
                            onClick = { editing = true },
                            shape = RoundedCornerShape(50),
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = Color.White,
                                contentColor = MaterialTheme.colorScheme.primary,
                            ),
                        ) {
                            Icon(Icons.Outlined.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                            Text("שינוי החיפוש", maxLines = 1, softWrap = false, modifier = Modifier.padding(start = 5.dp))
                        }
                    }
                    if (summaryDetails.isNotBlank()) {
                        Text(
                            summaryDetails,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            if (statusText.isNotBlank()) {
                Text(
                    statusText,
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(vertical = 8.dp),
                )
            }
            snap.results.forEach { result -> DocResultCard(result) { openHttp(context, it) } }
            if (snap.exceptions.isNotEmpty()) {
                Text("מחוץ לרשימה (תור תוך יומיים)", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 12.dp))
                snap.exceptions.forEach { result -> DocResultCard(result, exception = true) { openHttp(context, it) } }
            }
            HorizontalDivider(Modifier.padding(vertical = 12.dp))
        }
        if (!showResults || editing) {
            OutlinedTextField(
                specialty,
                {
                    specialty = it
                    code = ""
                },
                label = { Text("תחום רפואי") },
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
            OutlinedTextField(
                doctor,
                { doctor = it },
                label = { Text("שם רופא (אופציונלי)") },
                placeholder = { Text("למשל: ד״ר כהן") },
                modifier = Modifier.fillMaxWidth(),
            )
            Text("מרחק", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 8.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                DISTANCES.forEach { (id, label) ->
                    FilterChipToggle(label, distance == id) { distance = id }
                }
            }
            Text("עד תאריך", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 8.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                FilterChipToggle(untilChipDays2, window == "days2") { window = "days2" }
                FilterChipToggle("שבוע", window == "week") { window = "week" }
                FilterChipToggle("חודש", window == "month") { window = "month" }
                FilterChipToggle(if (window == "date") customUntil else "תאריך…", window == "date") { showDate = true }
            }
            Text("סוג תור", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 8.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                PREFS.forEach { (id, label) ->
                    FilterChipToggle(label, pref == id) { pref = id }
                }
            }
            WatchToggleCard(
                enabled = watchOn,
                onEnabled = { if (watchAllowed) watchOn = it },
                enabledControl = watchAllowed,
                hint = if (watchAllowed) null else "למעקב צריך לבחור תחום",
            ) {
                Text("תדירות בדיקה", style = MaterialTheme.typography.titleSmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    listOf(1 to "כל שעה", 2 to "כל שעתיים", 4 to "כל 4 שעות", 6 to "כל 6 שעות").forEach { (h, label) ->
                        FilterChipToggle(label, intervalHours == h) { intervalHours = h }
                    }
                    FilterChipToggle("אחר…", intervalHours == 3) { showIntervalPicker = true }
                }
                Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    Text("התראה גם כשלא נמצא", modifier = Modifier.weight(1f))
                    Switch(checked = notifyOnMiss, onCheckedChange = { notifyOnMiss = it })
                }
                Text(watchHelpTextDoctor(notifyOnMiss), style = MaterialTheme.typography.bodySmall)
            }
            Button(
                onClick = {
                    editing = false
                    searchedSummary = doctorSearchSummary(
                        specialty = specialty,
                        doctor = doctor,
                        distance = distance,
                        windowLabel = when (window) {
                            "days2" -> "יומיים"
                            "week" -> "שבוע"
                            "month" -> "חודש"
                            else -> ""
                        },
                        until = until,
                        pref = pref,
                    )
                    model.search(
                        specialty,
                        code,
                        doctor,
                        distance,
                        pref,
                        until,
                        email,
                        uid,
                        role,
                        watchOn,
                        intervalHours,
                        notifyOnMiss,
                    )
                },
                enabled = ready && (!watchOn || watchAllowed),
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
            ) {
                Text(if (watchOn) "חפש עכשיו (והפעל מעקב)" else "חפש")
            }
        }
        TextButton(onClick = { confirmClear = true }, modifier = Modifier.padding(top = 8.dp)) {
            Text("נקה חיפושים ישנים")
        }
        if (activeWatches.isNotEmpty()) {
            WatchSectionTitle(activeWatches.size)
            activeWatches.forEach { watch ->
                ActiveWatchCard(
                    watch = watch,
                    highlighted = watch.id == highlightWatchId,
                    onStop = { model.stopWatch(watch.id) },
                    resultContent = if (watch.lastResults.isNotEmpty()) {
                        { DocResultsBlock(watch.lastResults, watch.specialtyName) { openHttp(context, it) } }
                    } else {
                        null
                    },
                    modifier = if (watch.id == highlightWatchId) {
                        Modifier.onGloballyPositioned { scrollTargetY = it.positionInParent().y.toInt() }
                    } else {
                        Modifier
                    },
                )
            }
        }
        if (endedWatches.isNotEmpty()) {
            TextButton(onClick = { endedExpanded = !endedExpanded }) {
                Text(if (endedExpanded) "הסתר מעקבים שהסתיימו" else "מעקבים שהסתיימו (${endedWatches.size})")
            }
            if (endedExpanded) {
                endedWatches.forEach { watch ->
                    ActiveWatchCard(
                        watch = watch,
                        highlighted = watch.id == highlightWatchId,
                        onStop = {},
                        showStop = false,
                        onDelete = { model.deleteWatch(watch.id) },
                        resultContent = if (watch.lastResults.isNotEmpty()) {
                            { DocResultsBlock(watch.lastResults, watch.specialtyName) { openHttp(context, it) } }
                        } else {
                            null
                        },
                        modifier = if (watch.id == highlightWatchId) {
                            Modifier.onGloballyPositioned { scrollTargetY = it.positionInParent().y.toInt() }
                        } else {
                            Modifier
                        },
                    )
                }
            }
        }
    }
    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text("לנקות חיפושים ישנים?") },
            text = { Text("החיפוש האחרון יימחק מהמסך. מעקבים פעילים לא יימחקו.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmClear = false
                    specialty = ""
                    code = ""
                    doctor = ""
                    editing = false
                    model.clearOldSearches()
                }) { Text("נקה") }
            },
            dismissButton = { TextButton(onClick = { confirmClear = false }) { Text("ביטול") } },
        )
    }
    if (showIntervalPicker) {
        AlertDialogLikeInterval(
            onDismiss = { showIntervalPicker = false },
            onPick = {
                intervalHours = it
                showIntervalPicker = false
            },
        )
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
private fun AlertDialogLikeInterval(onDismiss: () -> Unit, onPick: (Int) -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("תדירות בדיקה") },
        text = {
            Column {
                listOf(1, 2, 3, 4, 6).forEach { h ->
                    TextButton(onClick = { onPick(h) }) {
                        Text(if (h == 3) "כל 3 שעות" else if (h == 1) "כל שעה" else if (h == 2) "כל שעתיים" else "כל $h שעות")
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("סגור") } },
    )
}

@Composable
private fun DocResultCard(result: DocResult, exception: Boolean = false, open: (String) -> Unit) {
    FeedCard(false, null) {
        // R110-14: name with a styled badge in the top-left (end) corner.
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                result.name,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f),
            )
            Text(
                if (exception) "מחוץ לרשימה" else "קרוב",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(MaterialTheme.colorScheme.primaryContainer)
                    .padding(horizontal = 10.dp, vertical = 4.dp),
            )
        }
        val where = listOf(result.city, result.address).filter { it.isNotBlank() }.joinToString(" · ")
        if (where.isNotBlank()) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Icon(
                    Icons.Outlined.Place,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp),
                )
                Text(where, style = MaterialTheme.typography.bodyMedium)
            }
        }
        if (result.tierHe.isNotBlank()) Text(result.tierHe, color = MaterialTheme.colorScheme.primary)
        val nearest = nearestDocSlot(result)
        result.slots.forEach { slot ->
            val kind = slot.typeHe.ifBlank { if (slot.type == "phone") "טלפון" else "מרפאה" }
            if (slot == nearest) {
                // R110-14: clean subtle green border, no clinic/phone split.
                Column(
                    Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp)
                        .border(
                            1.dp,
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.45f),
                            RoundedCornerShape(12.dp),
                        )
                        .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(12.dp))
                        .padding(10.dp),
                ) {
                    Text("התור הקרוב", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                    Text("$kind: ${slot.text}", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyLarge)
                }
            } else {
                Text("$kind: ${slot.text}")
            }
        }
        // R110-14: two rounded pill buttons instead of bare text links.
        ActionPillRow {
            if (result.link.isNotBlank()) {
                ActionPill(
                    label = "כרטיס הרופא במכבי",
                    onClick = { open(result.link) },
                    icon = Icons.AutoMirrored.Outlined.OpenInNew,
                )
            }
            if (result.address.isNotBlank()) {
                OutlinedButton(
                    onClick = {
                        open(
                            "https://waze.com/ul?q=${Uri.encode(listOf(result.address, result.city).filter { it.isNotBlank() }.joinToString(" "))}&navigate=yes",
                        )
                    },
                    shape = RoundedCornerShape(50),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = Color.White,
                        contentColor = MaterialTheme.colorScheme.primary,
                    ),
                ) {
                    Icon(
                        painterResource(com.galmerom.karmielnow.R.drawable.ic_waze),
                        contentDescription = "Waze",
                        modifier = Modifier.size(20.dp),
                        tint = Color.Unspecified,
                    )
                    Text("Waze", maxLines = 1, softWrap = false, modifier = Modifier.padding(start = 5.dp))
                }
            }
        }
    }
}
