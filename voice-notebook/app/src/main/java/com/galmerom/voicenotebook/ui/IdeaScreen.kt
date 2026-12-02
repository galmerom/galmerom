@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.galmerom.voicenotebook.ui

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.galmerom.voicenotebook.data.CategoryEntity
import com.galmerom.voicenotebook.data.ClipEntity
import com.galmerom.voicenotebook.data.IdeaEntity
import com.galmerom.voicenotebook.data.IdeaStatus
import com.galmerom.voicenotebook.logic.BotLinkBuilder
import com.galmerom.voicenotebook.logic.ReminderTimes
import com.galmerom.voicenotebook.reminder.ReminderScheduler
import kotlinx.coroutines.delay
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.ZonedDateTime

@Composable
fun IdeaScreen(
    idea: IdeaEntity,
    clips: List<ClipEntity>,
    categories: List<CategoryEntity>,
    recordingThisIdea: Boolean,
    audioFile: (String) -> File,
    onTitle: (String) -> Unit,
    onText: (String) -> Unit,
    onCategory: (Long) -> Unit,
    onStatus: (IdeaStatus) -> Unit,
    onReminder: (Long?) -> Unit,
    onRecord: () -> Unit,
    onStop: () -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var title by remember(idea.id) { mutableStateOf(idea.title) }
    var body by remember(idea.id) { mutableStateOf(idea.text) }
    var titleFocused by remember(idea.id) { mutableStateOf(false) }
    var bodyFocused by remember(idea.id) { mutableStateOf(false) }
    LaunchedEffect(idea.updatedAt, idea.title, idea.text) {
        if (!titleFocused) title = idea.title
        if (!bodyFocused) body = idea.text
    }
    LaunchedEffect(title, titleFocused) {
        if (!titleFocused) return@LaunchedEffect
        delay(500)
        onTitle(title)
    }
    LaunchedEffect(body, bodyFocused) {
        if (!bodyFocused) return@LaunchedEffect
        delay(500)
        onText(body)
    }
    var showBots by remember { mutableStateOf(false) }
    var showDate by remember { mutableStateOf(false) }
    var pickedDate by remember { mutableStateOf<LocalDate?>(null) }
    var categoryMenu by remember { mutableStateOf(false) }
    var canExact by remember { mutableStateOf(ReminderScheduler.canSchedule(context)) }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) canExact = ReminderScheduler.canSchedule(context)
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    val player = remember { ClipPlayer() }
    DisposableEffect(idea.id) { onDispose { player.stop() } }
    val categoryName = categories.firstOrNull { it.id == idea.categoryId }?.name ?: "קטגוריה"

    Column(
        modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        OutlinedTextField(
            value = title,
            onValueChange = { title = it },
            modifier = Modifier.fillMaxWidth().onFocusChanged { titleFocused = it.isFocused },
            label = { Text("כותרת") },
            singleLine = true,
        )
        OutlinedTextField(
            value = body,
            onValueChange = { body = it },
            modifier = Modifier.fillMaxWidth().onFocusChanged { bodyFocused = it.isFocused },
            label = { Text("טקסט") },
            minLines = 5,
        )
        if (idea.pendingTranscription) Text("ממתין לתמלול", color = MaterialTheme.colorScheme.primary)
        idea.transcriptionError?.let { error ->
            Text(error, color = MaterialTheme.colorScheme.error)
            TextButton(onClick = onRetry) { Text("נסו שוב") }
        }
        Text("הקלטות", style = MaterialTheme.typography.titleMedium)
        if (clips.isEmpty()) Text("אין הקלטה")
        clips.forEachIndexed { index, clip ->
            val file = audioFile(clip.fileName)
            OutlinedButton(
                onClick = { if (file.isFile) player.toggle(file) },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(
                    if (player.playingName == clip.fileName) Icons.Filled.Stop else Icons.Filled.PlayArrow,
                    contentDescription = null,
                )
                Text("הקלטה ${index + 1} ${formatDuration(clip.durationMs)}".trim())
            }
        }
        Text("סטטוס", style = MaterialTheme.typography.titleMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
            IdeaStatus.entries.forEach { status ->
                FilterChip(
                    selected = idea.status == status.name,
                    onClick = { onStatus(status) },
                    label = { Text(status.label) },
                )
            }
        }
        Text("קטגוריה", style = MaterialTheme.typography.titleMedium)
        BoxMenu(expanded = categoryMenu, onDismiss = { categoryMenu = false }, label = categoryName, onOpen = { categoryMenu = true }) {
            categories.forEach { category ->
                DropdownMenuItem(
                    text = { Text(category.name) },
                    onClick = {
                        categoryMenu = false
                        onCategory(category.id)
                    },
                )
            }
        }
        Text("תזכורת", style = MaterialTheme.typography.titleMedium)
        Text(idea.reminderAt?.let { formatWhen(it) } ?: "אין תזכורת")
        if (idea.reminderAt != null && !canExact) {
            Text("כדי שהתזכורת תצלצל בזמן, צריך לאשר התראות מדויקות.", color = MaterialTheme.colorScheme.error)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                TextButton(onClick = {
                    context.startActivity(
                        Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM)
                            .setData(Uri.parse("package:${context.packageName}")),
                    )
                }) { Text("אישור התראות מדויקות") }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
            ReminderChip("בעוד שעה") {
                onReminder(ReminderTimes.inOneHour(ZonedDateTime.now(ZoneId.systemDefault())).toInstant().toEpochMilli())
            }
            ReminderChip("הערב 20:00") {
                onReminder(ReminderTimes.tonightAt20(ZonedDateTime.now(ZoneId.systemDefault())).toInstant().toEpochMilli())
            }
            ReminderChip("מחר 09:00") {
                onReminder(ReminderTimes.tomorrowAt9(ZonedDateTime.now(ZoneId.systemDefault())).toInstant().toEpochMilli())
            }
            ReminderChip("בעוד שבוע") {
                onReminder(ReminderTimes.inOneWeek(ZonedDateTime.now(ZoneId.systemDefault())).toInstant().toEpochMilli())
            }
            ReminderChip("תאריך ושעה") { showDate = true }
            if (idea.reminderAt != null) {
                ReminderChip("בלי תזכורת") { onReminder(null) }
            }
        }
        Button(onClick = { if (recordingThisIdea) onStop() else onRecord() }, modifier = Modifier.fillMaxWidth()) {
            Text(if (recordingThisIdea) "עצור" else "הוסף לרעיון")
        }
        Button(onClick = { showBots = true }, modifier = Modifier.fillMaxWidth()) { Text("שלח לבוט") }
    }

    if (showBots) {
        AlertDialog(
            onDismissRequest = { showBots = false },
            title = { Text("שלח לבוט") },
            text = {
                Column {
                    BotLinkBuilder.bots.forEach { bot ->
                        TextButton(onClick = {
                            showBots = false
                            sendIdeaToBot(context, bot.id, title.ifBlank { idea.title }, body.ifBlank { idea.text })
                        }) { Text(bot.label) }
                    }
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { showBots = false }) { Text("סגור") } },
        )
    }
    if (showDate) {
        val dateState = rememberDatePickerState()
        DatePickerDialog(
            onDismissRequest = { showDate = false },
            confirmButton = {
                TextButton(onClick = {
                    val millis = dateState.selectedDateMillis
                    if (millis != null) {
                        pickedDate = Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate()
                        showDate = false
                    }
                }) { Text("המשך") }
            },
            dismissButton = { TextButton(onClick = { showDate = false }) { Text("ביטול") } },
        ) { DatePicker(state = dateState) }
    }
    pickedDate?.let { date ->
        TimeDialog(
            onDismiss = { pickedDate = null },
            onConfirm = { hour, minute ->
                val zoned = date.atTime(hour, minute).atZone(ZoneId.systemDefault())
                onReminder(zoned.toInstant().toEpochMilli())
                pickedDate = null
            },
        )
    }
}

@Composable
private fun ReminderChip(label: String, onClick: () -> Unit) {
    FilterChip(selected = false, onClick = onClick, label = { Text(label) })
}

@Composable
private fun TimeDialog(onDismiss: () -> Unit, onConfirm: (Int, Int) -> Unit) {
    val state = rememberTimePickerState(initialHour = 9, initialMinute = 0, is24Hour = true)
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = { onConfirm(state.hour, state.minute) }) { Text("שמור") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("ביטול") } },
        text = { TimePicker(state = state) },
    )
}

@Composable
private fun BoxMenu(
    expanded: Boolean,
    label: String,
    onOpen: () -> Unit,
    onDismiss: () -> Unit,
    content: @Composable () -> Unit,
) {
    androidx.compose.foundation.layout.Box {
        OutlinedButton(onClick = onOpen, modifier = Modifier.fillMaxWidth()) { Text(label) }
        DropdownMenu(expanded = expanded, onDismissRequest = onDismiss) { content() }
    }
}
