package com.galmerom.voicenotebook.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.galmerom.voicenotebook.R
import com.galmerom.voicenotebook.data.FontSizeLevel
import com.galmerom.voicenotebook.data.SettingsSnapshot
import com.galmerom.voicenotebook.data.db.CategoryEntity
import com.galmerom.voicenotebook.domain.CategoryInbox
import com.galmerom.voicenotebook.domain.Themes
import com.galmerom.voicenotebook.domain.Times
import java.time.Instant

@Composable
fun CategoriesScreen(
    categories: List<CategoryEntity>,
    onAdd: (String) -> Unit,
    onRename: (String, String) -> Unit,
    onDelete: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var draft by remember { mutableStateOf("") }
    var renameId by remember { mutableStateOf<String?>(null) }
    var renameText by remember { mutableStateOf("") }
    var deleteId by remember { mutableStateOf<String?>(null) }
    Column(
        modifier
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = draft,
                onValueChange = { draft = it },
                modifier = Modifier.weight(1f),
                label = { Text("קטגוריה חדשה") },
                singleLine = true,
            )
            Button(onClick = {
                onAdd(draft)
                draft = ""
            }) { Text("הוספה") }
        }
        categories.sortedBy { it.sortOrder }.forEach { category ->
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(category.name, modifier = Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                if (category.name != CategoryInbox.NAME) {
                    IconButton(onClick = {
                        renameId = category.id
                        renameText = category.name
                    }) { Icon(Icons.Filled.Edit, contentDescription = "שינוי שם") }
                    IconButton(onClick = { deleteId = category.id }) { Icon(Icons.Filled.Delete, contentDescription = "מחיקה") }
                }
            }
        }
    }
    if (renameId != null) {
        AlertDialog(
            onDismissRequest = { renameId = null },
            title = { Text("שינוי שם") },
            text = {
                OutlinedTextField(value = renameText, onValueChange = { renameText = it }, singleLine = true)
            },
            confirmButton = {
                TextButton(onClick = {
                    val id = renameId
                    if (id != null) onRename(id, renameText)
                    renameId = null
                }) { Text("שמירה") }
            },
            dismissButton = { TextButton(onClick = { renameId = null }) { Text("ביטול") } },
        )
    }
    if (deleteId != null) {
        AlertDialog(
            onDismissRequest = { deleteId = null },
            title = { Text("למחוק את הקטגוריה?") },
            text = { Text("הרעיונות יעברו ל«לא מסווג».") },
            confirmButton = {
                TextButton(onClick = {
                    deleteId?.let(onDelete)
                    deleteId = null
                }) { Text("מחיקה") }
            },
            dismissButton = { TextButton(onClick = { deleteId = null }) { Text("ביטול") } },
        )
    }
}

/** «גיבוי»: backup/restore only. Ringtone and quiet hours moved to [AppSettingsScreen] in 1.1. */
@Composable
fun BackupScreen(
    settings: SettingsSnapshot,
    onConnect: () -> Unit,
    onRestore: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var confirmRestore by remember { mutableStateOf(false) }
    Column(
        modifier
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("גיבוי ל-Google Drive", style = MaterialTheme.typography.titleLarge)
        Button(onClick = onConnect, modifier = Modifier.fillMaxWidth()) {
            Text(if (settings.driveConnected) "מחובר ל-Google Drive" else "התחברות ל-Google Drive")
        }
        Text(
            settings.lastBackupAt?.let { "גיבוי אחרון: ${Times.format(Instant.ofEpochMilli(it))}" }
                ?: "עדיין אין גיבוי",
        )
        settings.backupError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        OutlinedButton(onClick = { confirmRestore = true }, modifier = Modifier.fillMaxWidth()) {
            Text("שחזור מ-Drive")
        }
        Text(
            "הגיבוי נשמר בתיקייה «פנקס רעיונות קולי» וכולל את כל הרעיונות ואת ההקלטות. הוא רץ אחרי כל רעיון חדש, וגם מדי כמה שעות, בלי לדרוש Wi-Fi.",
            style = MaterialTheme.typography.bodyMedium,
        )
    }
    if (confirmRestore) {
        AlertDialog(
            onDismissRequest = { confirmRestore = false },
            title = { Text("לשחזר מהגיבוי?") },
            text = { Text("הרעיונות מהגיבוי ימוזגו לטלפון. רעיון מקומי חדש יותר נשמר.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmRestore = false
                    onRestore()
                }) { Text("שחזור") }
            },
            dismissButton = { TextButton(onClick = { confirmRestore = false }) { Text("ביטול") } },
        )
    }
}

/** «הגדרות»: reminder ringtone and quiet hours (moved out of «גיבוי» in 1.1, same persistence). */
@Composable
fun AppSettingsScreen(
    settings: SettingsSnapshot,
    onQuietHours: (String, String) -> Unit = { _, _ -> },
    onPickRingtone: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    var quietStart by remember(settings.quietStart) { mutableStateOf(settings.quietStart) }
    var quietEnd by remember(settings.quietEnd) { mutableStateOf(settings.quietEnd) }
    Column(
        modifier
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            stringResource(R.string.settings_ringtone_heading),
            style = MaterialTheme.typography.titleMedium,
        )
        Button(onClick = onPickRingtone, modifier = Modifier.fillMaxWidth()) {
            Text(
                stringResource(
                    if (settings.ringtoneUri == null) {
                        R.string.settings_ringtone_default
                    } else {
                        R.string.settings_ringtone_selected
                    },
                ),
            )
        }
        Text(
            stringResource(R.string.settings_quiet_hours_title),
            style = MaterialTheme.typography.titleMedium,
        )
        Text(stringResource(R.string.settings_quiet_hours_description))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = quietStart,
                onValueChange = { quietStart = it },
                label = { Text(stringResource(R.string.settings_quiet_hours_from)) },
                modifier = Modifier.weight(1f),
                singleLine = true,
            )
            OutlinedTextField(
                value = quietEnd,
                onValueChange = { quietEnd = it },
                label = { Text(stringResource(R.string.settings_quiet_hours_until)) },
                modifier = Modifier.weight(1f),
                singleLine = true,
            )
        }
        Button(onClick = { onQuietHours(quietStart, quietEnd) }, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.settings_quiet_hours_save))
        }
    }
}

@Composable
fun ThemePicker(selectedId: String, onSelect: (String) -> Unit) {
    Column(
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text("צבע", style = MaterialTheme.typography.titleMedium)
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Themes.options.forEach { option ->
                val selected = option.id == selectedId
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(Color(option.accent))
                        .border(
                            width = if (selected) 3.dp else 1.dp,
                            color = if (selected) MaterialTheme.colorScheme.onSurface else Color.White,
                            shape = CircleShape,
                        )
                        .clickable { onSelect(option.id) },
                    contentAlignment = Alignment.Center,
                ) {}
            }
        }
    }
}

/** «גודל גופן» in the side menu, next to the color themes (APP_RULES 19/20). */
@Composable
fun FontSizePicker(selected: FontSizeLevel, onSelect: (FontSizeLevel) -> Unit) {
    Column(
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(stringResource(R.string.font_size_title), style = MaterialTheme.typography.titleMedium)
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            FontSizeLevel.entries.forEach { level ->
                FilterChip(
                    selected = level == selected,
                    onClick = { onSelect(level) },
                    label = {
                        Text(
                            stringResource(
                                when (level) {
                                    FontSizeLevel.MEDIUM -> R.string.font_size_medium
                                    FontSizeLevel.LARGE -> R.string.font_size_large
                                    FontSizeLevel.EXTRA_LARGE -> R.string.font_size_extra_large
                                    FontSizeLevel.GIANT -> R.string.font_size_giant
                                },
                            ),
                        )
                    },
                )
            }
        }
    }
}

@Composable
fun PermissionBanners(
    mic: Boolean,
    notifications: Boolean,
    exactAlarm: Boolean,
    onMic: () -> Unit,
    onNotifications: () -> Unit,
    onExact: () -> Unit,
) {
    Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (!mic) {
            Banner("כדי להקליט צריך לאשר את המיקרופון.", "אישור", onMic)
        }
        if (!notifications) {
            Banner("תזכורות צריכות אישור להתראות.", "הגדרות", onNotifications)
        }
        if (!exactAlarm) {
            Banner("לתזכורת בשעה המדויקת צריך לאפשר התראות מדויקות.", "לאפשר", onExact)
        }
    }
}

@Composable
private fun Banner(text: String, action: String, onClick: () -> Unit) {
    Card(Modifier.fillMaxWidth()) {
        Row(
            Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(text, modifier = Modifier.weight(1f))
            TextButton(onClick = onClick) { Text(action) }
        }
    }
}
