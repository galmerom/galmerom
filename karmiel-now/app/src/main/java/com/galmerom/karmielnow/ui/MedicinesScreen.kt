package com.galmerom.karmielnow.ui

import android.app.Application
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.galmerom.karmielnow.data.AppConfigRepository
import com.galmerom.karmielnow.data.MedRequestRepository
import com.galmerom.karmielnow.data.MedSnapshot
import com.galmerom.karmielnow.data.SettingsStore
import com.galmerom.karmielnow.data.WatchRepository
import com.galmerom.karmielnow.data.WebhookClient
import com.galmerom.karmielnow.domain.KnWatch
import com.galmerom.karmielnow.domain.MED_BOT_ID
import com.galmerom.karmielnow.domain.MED_EMAIL
import com.galmerom.karmielnow.domain.UserRole
import com.galmerom.karmielnow.domain.buildMedicineWatchFields
import com.galmerom.karmielnow.domain.defaultMedWatchExpires
import com.galmerom.karmielnow.domain.medPrompt
import com.galmerom.karmielnow.domain.roleWire
import com.galmerom.karmielnow.domain.watchHelpTextMedicine
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material3.Switch
import java.time.LocalDate
import com.galmerom.karmielnow.domain.JERUSALEM
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import kotlinx.coroutines.flow.StateFlow
import java.net.URLEncoder

object MedInbox {
    private val pending = MutableStateFlow<String?>(null)
    val requestId: StateFlow<String?> = pending.asStateFlow()

    fun offer(intent: Intent?) {
        if (intent?.getStringExtra("kind") == "kn_med") pending.value = intent.getStringExtra("req_id")
    }
}

private const val WAIT_MS = 20L * 60 * 1000

class MedicinesViewModel(app: Application) : AndroidViewModel(app) {
    private val repo = MedRequestRepository()
    private val configRepo = AppConfigRepository()
    private val hooks = WebhookClient()
    private val watchRepo = WatchRepository()
    private val settings = SettingsStore(app)
    private val _id = MutableStateFlow("")
    val requestId = _id.asStateFlow()
    private val _snap = MutableStateFlow(MedSnapshot())
    val snap = _snap.asStateFlow()
    private val _delivery = MutableStateFlow("")
    val delivery = _delivery.asStateFlow()
    private val _activeWatches = MutableStateFlow<List<KnWatch>>(emptyList())
    val activeWatches = _activeWatches.asStateFlow()
    private val _endedWatches = MutableStateFlow<List<KnWatch>>(emptyList())
    val endedWatches = _endedWatches.asStateFlow()
    private var listenJob: kotlinx.coroutines.Job? = null
    private var watchJob: kotlinx.coroutines.Job? = null
    private var lastEmail = ""
    private var lastRole: UserRole = UserRole.FAMILY

    init {
        viewModelScope.launch {
            val saved = settings.settings.first().medRequestId
            if (saved.isNotBlank()) open(saved)
        }
    }

    fun open(id: String) {
        if (id.isBlank() || (id == _id.value && listenJob?.isActive == true)) return
        _id.value = id
        listenJob?.cancel()
        listenJob = viewModelScope.launch {
            settings.update { it.copy(medRequestId = id) }
            repo.listen(id).collect { _snap.value = it }
        }
    }

    fun bindUser(uid: String) {
        if (uid.isBlank()) return
        watchJob?.cancel()
        val since = System.currentTimeMillis() - 7L * 24 * 60 * 60 * 1000
        watchJob = viewModelScope.launch {
            launch { watchRepo.listenActive(uid).collect { _activeWatches.value = it.filter { w -> w.kind == com.galmerom.karmielnow.domain.WatchKind.MEDICINE } } }
            launch { watchRepo.listenEnded(uid, since).collect { _endedWatches.value = it.filter { w -> w.kind == com.galmerom.karmielnow.domain.WatchKind.MEDICINE } } }
        }
    }

    fun stopWatch(id: String) {
        viewModelScope.launch { runCatching { watchRepo.stop(id) } }
    }

    fun send(query: String, email: String, uid: String, images: List<ByteArray>, area: String, role: UserRole) {
        lastEmail = email
        lastRole = role
        viewModelScope.launch {
            val id = runCatching { repo.create(query, email, uid, images, area, roleWire(role)) }.getOrNull()
            if (id == null) {
                _snap.update { it.copy(error = "השליחה נכשלה") }
            } else {
                open(id)
                if (role == UserRole.FAMILY) deliver(id) else _delivery.value = ""
            }
        }
    }

    fun startWatch(query: String, email: String, uid: String, role: UserRole, hours: List<Int>, notifyOnMiss: Boolean, area: String) {
        viewModelScope.launch {
            val expires = defaultMedWatchExpires(LocalDate.now(JERUSALEM))
            val fields = buildMedicineWatchFields(query, area, hours, notifyOnMiss, email, uid, role, expires)
            if (fields == null) {
                _snap.update { it.copy(error = "לא הצלחתי ליצור מעקב") }
                return@launch
            }
            runCatching { watchRepo.create(fields) }
        }
    }

    fun retry() {
        val id = _id.value
        if (id.isBlank()) return
        viewModelScope.launch { deliver(id) }
    }

    private suspend fun deliver(id: String) {
        val hook = configRepo.load().med
        _delivery.value = when {
            hook.url.isBlank() && MED_EMAIL.equals(lastEmail, ignoreCase = true) -> "handoff"
            hook.url.isBlank() -> "unconnected"
            hooks.post(hook, "kn_med", id) -> "ok"
            else -> "fail"
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MedicinesScreen(
    email: String,
    uid: String,
    role: UserRole,
    openedRequest: String?,
    scrollToWatchId: String? = null,
    model: MedicinesViewModel = viewModel(),
) {
    val context = LocalContext.current
    val requestId by model.requestId.collectAsState()
    val snap by model.snap.collectAsState()
    val delivery by model.delivery.collectAsState()
    var name by remember { mutableStateOf("") }
    var photos by remember { mutableStateOf(listOf<Uri>()) }
    var area by remember { mutableStateOf("") }
    var askArea by remember { mutableStateOf(false) }
    var cameraUri by remember { mutableStateOf<Uri?>(null) }
    var watchMode by remember { mutableStateOf(false) }
    var hour10 by remember { mutableStateOf(true) }
    var hour17 by remember { mutableStateOf(true) }
    var notifyOnMiss by remember { mutableStateOf(false) }
    var endedExpanded by remember { mutableStateOf(false) }
    val activeWatches by model.activeWatches.collectAsState()
    val endedWatches by model.endedWatches.collectAsState()
    LaunchedEffect(uid) { model.bindUser(uid) }
    LaunchedEffect(openedRequest) { if (!openedRequest.isNullOrBlank()) model.open(openedRequest) }
    LaunchedEffect(delivery, requestId) {
        if (delivery == "handoff" && requestId.isNotBlank()) handOff(context, medPrompt(name, requestId), photos.firstOrNull())
    }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val uri = cameraUri
        if (ok && uri != null) photos = photos + uri
    }
    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) photos = photos + uri
    }
    val waiting = snap.answer.isNullOrBlank() && snap.status != "failed" && snap.status != "done"
    val timedOut = waiting && snap.createdAt != null && System.currentTimeMillis() - snap.createdAt!! > WAIT_MS
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
        Button(onClick = {
            val file = File(File(context.cacheDir, "camera").apply { mkdirs() }, "med-${System.currentTimeMillis()}.jpg")
            file.createNewFile()
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
            cameraUri = uri
            camera.launch(uri)
        }, modifier = Modifier.fillMaxWidth()) { Text("צלם את האריזה") }
        TextButton(onClick = { gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }) {
            Text("בחר תמונה מהגלריה")
        }
        photos.forEach { uri ->
            Row {
                Text(uri.lastPathSegment ?: "תמונה", modifier = Modifier.weight(1f))
                TextButton(onClick = { photos = photos - uri }) { Text("✕") }
            }
        }
        OutlinedTextField(name, { name = it }, label = { Text("או כתוב שם של תרופה") }, modifier = Modifier.fillMaxWidth())
        if (role == UserRole.RELATIVE) {
            Text(
                "החיפוש בודק מלאי בסניפי סופר־פארם",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp),
            )
        }
        FlowRow(modifier = Modifier.padding(top = 8.dp)) {
            FilterChipToggle("חיפוש חד־פעמי", !watchMode) { watchMode = false }
            FilterChipToggle("מעקב עד שיימצא", watchMode) { watchMode = true }
        }
        if (watchMode) {
            Text("שעות בדיקה", style = MaterialTheme.typography.titleSmall)
            FlowRow {
                FilterChipToggle("10:00", hour10) { hour10 = !hour10 || !hour17 }
                FilterChipToggle("17:00", hour17) { hour17 = !hour17 || !hour10 }
            }
            Row {
                Text("התראה גם כשלא נמצא", modifier = Modifier.weight(1f))
                Switch(checked = notifyOnMiss, onCheckedChange = { notifyOnMiss = it })
            }
            Text(watchHelpTextMedicine(notifyOnMiss), style = MaterialTheme.typography.bodySmall)
            val watchHours = listOfNotNull(if (hour10) 10 else null, if (hour17) 17 else null)
            val watchQuery = name.ifBlank { snap.identifiedName.orEmpty() }
            Button(
                onClick = {
                    model.startWatch(watchQuery, email, uid, role, watchHours, notifyOnMiss, "כרמיאל")
                },
                enabled = watchQuery.isNotBlank() && watchHours.isNotEmpty(),
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
            ) { Text("הפעל מעקב") }
            if (watchQuery.isBlank()) {
                Text("למעקב צריך שם תרופה", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
            }
        } else {
            Button(
                onClick = {
                    val bytes = photos.mapNotNull { uri -> context.contentResolver.openInputStream(uri)?.use { it.readBytes() } }
                    model.send(name, email, uid, bytes, "כרמיאל", role)
                },
                enabled = name.isNotBlank() || photos.isNotEmpty(),
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
            ) { Text("שלח") }
        }
        snap.identifiedName?.takeIf { it.isNotBlank() && name.isBlank() }?.let { identified ->
            TextButton(onClick = { name = identified; watchMode = true }) {
                Text("הפעל מעקב על $identified")
            }
        }
        Text("התשובה תופיע כאן ותקבל התראה", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 8.dp))
        when (delivery) {
            "unconnected" -> Text("הבוט עוד לא מחובר, הבקשה נשמרה")
            "fail" -> {
                Text("לא הצלחתי להעביר לבוט")
                TextButton(onClick = { model.retry() }) { Text("נסה שוב") }
            }
        }
        val answer = snap.answer
        val failure = snap.error
        Text(
            when {
                failure != null && snap.status == "failed" -> failure
                !answer.isNullOrBlank() -> answer
                timedOut -> "הבוט לא זמין כרגע"
                snap.status == "checking" -> "בודק עכשיו…"
                requestId.isNotBlank() && waiting -> "מחכה לתשובה…"
                failure != null -> failure
                else -> "התשובה תופיע כאן"
            },
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.padding(top = 12.dp),
        )
        if (!answer.isNullOrBlank()) {
            Text("נכון לרגע הבדיקה. מלאי כללית לא נבדק.", style = MaterialTheme.typography.bodyMedium)
            TextButton(onClick = { askArea = true }) { Text("חיפוש באזור אחר") }
        }
        if (askArea) {
            OutlinedTextField(area, { area = it }, label = { Text("עיר") }, modifier = Modifier.fillMaxWidth())
            TextButton(onClick = {
                val bytes = photos.mapNotNull { uri -> context.contentResolver.openInputStream(uri)?.use { it.readBytes() } }
                model.send(name, email, uid, bytes, area.ifBlank { "כרמיאל" }, role)
                askArea = false
            }) { Text("שלח לאזור") }
        }
        if (activeWatches.isNotEmpty()) {
            WatchSectionTitle(activeWatches.size)
            activeWatches.forEach { watch ->
                ActiveWatchCard(
                    watch = watch,
                    highlighted = watch.id == scrollToWatchId,
                    onStop = { model.stopWatch(watch.id) },
                )
            }
        }
        if (endedWatches.isNotEmpty()) {
            TextButton(onClick = { endedExpanded = !endedExpanded }) {
                Text(if (endedExpanded) "הסתר מעקבים שהסתיימו" else "מעקבים שהסתיימו (${endedWatches.size})")
            }
            if (endedExpanded) {
                endedWatches.forEach { watch ->
                    ActiveWatchCard(watch, false, {}, showStop = false)
                }
            }
        }
    }
}

private fun handOff(context: android.content.Context, text: String, photo: Uri?) {
    if (photo != null) {
        val send = Intent(Intent.ACTION_SEND).setType("image/jpeg").apply {
            putExtra(Intent.EXTRA_STREAM, photo)
            putExtra(Intent.EXTRA_TEXT, text)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            setPackage("ai.x.grok.bot")
        }
        try {
            context.startActivity(send)
        } catch (_: Exception) {
            send.setPackage(null)
            context.startActivity(Intent.createChooser(send, "שיתוף"))
        }
        return
    }
    val encoded = URLEncoder.encode(text.take(1000), "UTF-8")
    val prompt = Intent(Intent.ACTION_VIEW, Uri.parse("grokbot://app/v1/prompt?id=$MED_BOT_ID&text=$encoded"))
    try {
        context.startActivity(prompt)
        return
    } catch (_: Exception) {
        // try the agent link
    }
    val agent = Intent(Intent.ACTION_VIEW, Uri.parse("grokbot://app/v1/agent?id=$MED_BOT_ID"))
    try {
        context.startActivity(agent)
        return
    } catch (_: Exception) {
        // launch the app
    }
    val launch = context.packageManager.getLaunchIntentForPackage("ai.x.grok.bot")
    if (launch != null) context.startActivity(launch) else Toast.makeText(context, "עוזר אישי לא מותקן", Toast.LENGTH_LONG).show()
}
