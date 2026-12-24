package com.galmerom.voicenotebook.ui

import android.media.MediaPlayer
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Card
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.galmerom.voicenotebook.R
import com.galmerom.voicenotebook.data.AudioFiles
import com.galmerom.voicenotebook.domain.shouldShowSummary
import com.galmerom.voicenotebook.data.db.CategoryEntity
import com.galmerom.voicenotebook.data.db.ClipEntity
import com.galmerom.voicenotebook.data.db.IdeaEntity
import com.galmerom.voicenotebook.data.db.ReminderEntity
import com.galmerom.voicenotebook.domain.Bots
import com.galmerom.voicenotebook.domain.IdeaStatus
import com.galmerom.voicenotebook.domain.ReminderShortcut
import com.galmerom.voicenotebook.domain.ReminderShortcuts
import com.galmerom.voicenotebook.domain.Times
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun IdeaScreen(
    idea: IdeaEntity,
    categories: List<CategoryEntity>,
    clips: List<ClipEntity>,
    recordingThis: Boolean,
    onSave: (String, String) -> Unit,
    onCategory: (String) -> Unit,
    onStatus: (IdeaStatus) -> Unit,
    onReminder: (Long?) -> Unit,
    reminders: List<ReminderEntity> = emptyList(),
    onAddReminder: (Long, String, String?) -> Unit = { _, _, _ -> },
    onCancelReminder: (String, Boolean) -> Unit = { _, _ -> },
    onConfirmSuggestion: () -> Unit,
    onDismissSuggestion: () -> Unit,
    onRecord: () -> Unit,
    onRetry: () -> Unit,
    onCreateCategory: (String) -> Unit = {},
    onDelete: () -> Unit = {},
    onBack: () -> Unit,
    onMessage: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var title by remember(idea.id) { mutableStateOf(idea.title) }
    var transcript by remember(idea.id) { mutableStateOf(idea.transcript) }
    var edited by remember(idea.id) { mutableStateOf(false) }
    LaunchedEffect(idea.updatedAt, idea.transcript, idea.title) {
        if (!edited) {
            title = idea.title
            transcript = idea.transcript
        }
    }
    DisposableEffect(idea.id) {
        onDispose {
            if (edited) onSave(title, transcript)
        }
    }
    var bots by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var editReminders by remember { mutableStateOf(false) }
    var cancelTarget by remember { mutableStateOf<ReminderEntity?>(null) }
    var ringMode by remember { mutableStateOf(false) }
    var recurrence by remember { mutableStateOf("none") }
    fun recurrenceCode(at: Long): String? {
        val date = Instant.ofEpochMilli(at).atZone(Times.zone)
        return when (recurrence) {
            "daily" -> "daily"
            "weekly" -> "weekly:${date.dayOfWeek.value}"
            "monthly" -> "monthly:${date.dayOfMonth}"
            "yearly" -> "yearly:${date.monthValue}-${date.dayOfMonth}"
            else -> null
        }
    }
    var showDate by remember { mutableStateOf(false) }
    var showTime by remember { mutableStateOf(false) }
    var pickedDate by remember { mutableStateOf<LocalDate?>(null) }
    val dateState = rememberDatePickerState()
    val timeState = rememberTimePickerState(is24Hour = true)
    val context = LocalContext.current
    val categoryName = categories.firstOrNull { it.id == idea.categoryId }?.name ?: "קטגוריה"
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            // Extra bottom padding: last control stays clear of the navigation
            // bar (the Scaffold already applies safe-drawing insets).
            .padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Button(
            onClick = onBack,
            modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.buttonColors(
                containerColor = Color(0xFF2E7D32),
                contentColor = Color.White,
            ),
        ) { Text("חזרה") }
        if (idea.pendingTranscription && idea.transcriptionError.isNullOrBlank()) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CircularProgressIndicator()
                Text("מתמלל…")
            }
        }
        OutlinedTextField(
            value = title,
            onValueChange = { title = it; edited = true },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("כותרת") },
        )
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("קטגוריה", style = MaterialTheme.typography.labelLarge)
            CategoryPicker(
                categories = categories,
                selectedName = categoryName,
                suggestion = idea.suggestedCategory,
                onSelect = onCategory,
                onCreate = onCreateCategory,
            )
        }
        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            IdeaStatus.entries.forEachIndexed { index, status ->
                SegmentedButton(
                    selected = idea.status == status.name,
                    onClick = { onStatus(status) },
                    shape = SegmentedButtonDefaults.itemShape(index, IdeaStatus.entries.size),
                ) { Text(status.label()) }
            }
        }
        OutlinedTextField(
            value = transcript,
            onValueChange = { transcript = it; edited = true },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("תמלול") },
            minLines = 6,
        )
        Button(
            onClick = {
                edited = false
                onSave(title, transcript)
            },
            modifier = Modifier.fillMaxWidth(),
        ) { Text("שמירה") }
        val audioBytes = clips.filter { it.ideaId == idea.id }.sumOf { clip ->
            val file = AudioFiles.file(context, clip.fileName)
            if (file.isFile) file.length() else 0L
        }
        if (shouldShowSummary(idea.summary, transcript, audioBytes)) {
            Text("תקציר", style = MaterialTheme.typography.titleMedium)
            Text(idea.summary.orEmpty())
        }
        Text("הקלטות", style = MaterialTheme.typography.titleMedium)
        val ideaClips = clips.filter { it.ideaId == idea.id }.sortedBy { it.createdAt }
        if (ideaClips.isEmpty()) {
            Text("אין הקלטה")
        } else {
            ideaClips.forEach { clip -> ClipPlayer(clip) }
        }
        Button(onClick = onRecord, modifier = Modifier.fillMaxWidth()) {
            Text(if (recordingThis) "עצור הקלטה" else "הוסף הקלטה")
        }
        idea.suggestedReminderAt?.takeIf { idea.reminderAt == null }?.let { suggested ->
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("זוהתה תזכורת: ${Times.format(Instant.ofEpochMilli(suggested))}")
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = onConfirmSuggestion) { Text("אישור") }
                        OutlinedButton(onClick = onDismissSuggestion) { Text("ביטול") }
                    }
                }
            }
        }
        Text("תזכורת", style = MaterialTheme.typography.titleMedium)
        if (reminders.isNotEmpty()) {
            AssistChip(onClick = { editReminders = true }, label = { Text("⏰ ${reminders.size}") })
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = !ringMode, onClick = { ringMode = false }, label = { Text("התראה") })
            FilterChip(selected = ringMode, onClick = { ringMode = true }, label = { Text("צלצול") })
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("none" to "בלי חזרה", "daily" to "כל יום", "weekly" to "שבועי", "monthly" to "חודשי", "yearly" to "שנתי")
                .forEach { (id, label) ->
                    FilterChip(selected = recurrence == id, onClick = { recurrence = id }, label = { Text(label) })
                }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ReminderShortcut.entries.forEach { shortcut ->
                FilterChip(
                    selected = false,
                    onClick = {
                        val at = ReminderShortcuts.resolve(shortcut, Instant.now()).toEpochMilli()
                        onAddReminder(at, if (ringMode) "ring" else "notify", recurrenceCode(at))
                    },
                    label = { Text(shortcut.label) },
                )
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { showDate = true }) { Text("תאריך ושעה") }
            if (reminders.isNotEmpty()) {
                TextButton(onClick = { onReminder(null) }) { Text("בלי תזכורת") }
            }
        }
        Button(onClick = { bots = true }, modifier = Modifier.fillMaxWidth()) { Text("שלח לבוט") }
        Button(
            onClick = { confirmDelete = true },
            modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.buttonColors(
                containerColor = Color(0xFFC62828),
                contentColor = Color.White,
            ),
        ) { Text(stringResource(R.string.delete_idea)) }
        idea.transcriptionError?.let { message ->
            Text(message, color = MaterialTheme.colorScheme.error)
            OutlinedButton(onClick = onRetry, modifier = Modifier.fillMaxWidth()) { Text("נסה שוב") }
        }
    }
    if (editReminders) {
        AlertDialog(
            onDismissRequest = { editReminders = false },
            title = { Text("תזכורות") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    reminders.forEach { row ->
                        TextButton(onClick = {
                            editReminders = false
                            if (row.recurrence.isNullOrBlank()) onCancelReminder(row.id, true) else cancelTarget = row
                        }, modifier = Modifier.fillMaxWidth()) {
                            Text("${Times.format(Instant.ofEpochMilli(row.fireAt))} · ${if (row.kind == "ring") "צלצול" else "התראה"} · ביטול")
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { editReminders = false }) { Text("סגירה") } },
        )
    }
    cancelTarget?.let { row ->
        AlertDialog(
            onDismissRequest = { cancelTarget = null },
            title = { Text("לבטל את התזכורת?") },
            confirmButton = {
                TextButton(onClick = {
                    onCancelReminder(row.id, false)
                    cancelTarget = null
                }) { Text("רק הפעם הזאת") }
            },
            dismissButton = {
                TextButton(onClick = {
                    onCancelReminder(row.id, true)
                    cancelTarget = null
                }) { Text("כל החזרות") }
            },
        )
    }
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(stringResource(R.string.delete_idea_title)) },
            text = { Text(stringResource(R.string.delete_idea_body)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    onDelete()
                }) { Text(stringResource(R.string.delete_idea)) }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) { Text(stringResource(R.string.cancel)) }
            },
        )
    }
    if (showDate) {
        DatePickerDialog(
            onDismissRequest = { showDate = false },
            confirmButton = {
                TextButton(onClick = {
                    val millis = dateState.selectedDateMillis
                    if (millis != null) {
                        pickedDate = Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate()
                        showDate = false
                        showTime = true
                    }
                }) { Text("המשך") }
            },
            dismissButton = { TextButton(onClick = { showDate = false }) { Text("ביטול") } },
        ) { DatePicker(state = dateState) }
    }
    if (showTime) {
        AlertDialog(
            onDismissRequest = { showTime = false },
            confirmButton = {
                TextButton(onClick = {
                    val date = pickedDate
                    if (date != null) {
                        val instant = date.atTime(timeState.hour, timeState.minute).atZone(Times.zone).toInstant()
                        val at = instant.toEpochMilli()
                        onAddReminder(at, if (ringMode) "ring" else "notify", recurrenceCode(at))
                    }
                    showTime = false
                }) { Text("שמירה") }
            },
            dismissButton = { TextButton(onClick = { showTime = false }) { Text("ביטול") } },
            text = { TimePicker(state = timeState) },
        )
    }
    if (bots) {
        AlertDialog(
            onDismissRequest = { bots = false },
            title = { Text("שלח לבוט") },
            text = {
                Column {
                    Bots.all.forEach { bot ->
                        TextButton(
                            onClick = {
                                bots = false
                                if (edited) onSave(title, transcript)
                                val ok = BotLauncher.open(context, bot.id, Bots.payload(title, transcript))
                                if (!ok) onMessage("אפליקציית Grok Bot לא מותקנת")
                            },
                            modifier = Modifier.fillMaxWidth(),
                        ) { Text(bot.name) }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { bots = false }) { Text("ביטול") } },
        )
    }
}

@Composable
private fun ClipPlayer(clip: ClipEntity) {
    val context = LocalContext.current
    val file = AudioFiles.file(context, clip.fileName)
    var playing by remember(clip.id) { mutableStateOf(false) }
    val player = remember(clip.id) { MediaPlayer() }
    val scope = rememberCoroutineScope()
    DisposableEffect(clip.id) {
        onDispose {
            runCatching { player.stop() }
            player.release()
        }
    }
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(Times.format(Instant.ofEpochMilli(clip.createdAt)))
        if (!file.isFile) {
            Text("הקובץ חסר", color = MaterialTheme.colorScheme.error)
        } else {
            OutlinedButton(onClick = {
                if (playing) {
                    runCatching { player.pause() }
                    playing = false
                } else {
                    scope.launch {
                        withContext(Dispatchers.IO) {
                            player.reset()
                            player.setDataSource(file.absolutePath)
                            player.prepare()
                        }
                        player.setOnCompletionListener { playing = false }
                        player.start()
                        playing = true
                    }
                }
            }) {
                Icon(if (playing) Icons.Filled.Stop else Icons.Filled.PlayArrow, contentDescription = null)
                Text(if (playing) "השהה" else "נגן")
            }
        }
    }
}
