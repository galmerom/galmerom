package com.galmerom.karmielnow.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.unit.dp
import com.galmerom.karmielnow.domain.DocResult
import com.galmerom.karmielnow.domain.KnWatch
import com.galmerom.karmielnow.domain.WatchKind
import com.galmerom.karmielnow.domain.formatLastCheckLine
import com.galmerom.karmielnow.domain.formatMedLastCheckLine
import com.galmerom.karmielnow.domain.formatMedWatchHours
import com.galmerom.karmielnow.domain.formatWatchIntervalHours
import com.galmerom.karmielnow.domain.formatWatchUntil
import com.galmerom.karmielnow.domain.newsSummaryCollapsible
import com.galmerom.karmielnow.domain.watchDoctorTitle
import com.galmerom.karmielnow.domain.watchMedicineTitle

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SelectChip(label: String, selected: Boolean, onClick: () -> Unit, enabled: Boolean = true) {
    FilterChipToggle(label, selected, onClick)
}

@Composable
fun WatchSectionTitle(count: Int) {
    Text(
        "מעקבים פעילים ($count)",
        style = MaterialTheme.typography.titleMedium,
        modifier = Modifier.padding(top = 16.dp, bottom = 8.dp),
    )
}

@Composable
fun ActiveWatchCard(
    watch: KnWatch,
    highlighted: Boolean,
    onStop: () -> Unit,
    resultContent: (@Composable () -> Unit)? = null,
    showStop: Boolean = true,
    onDelete: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    var confirm by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    val until = formatWatchUntil(watch.until.ifBlank { watch.expiresAt })
    val subline = when {
        watch.status == "found" -> "נמצא!"
        watch.status == "expired" -> "המעקב הסתיים"
        watch.status == "failed" -> "המעקב נכשל"
        watch.status == "stopped" -> "המעקב הופסק"
        watch.kind == WatchKind.MEDICINE -> "בודק ${formatMedWatchHours(watch.hours)} (עד $until)"
        else -> "עד $until · בודק כל ${formatWatchIntervalHours(watch.intervalHours ?: 2)} (07:00–22:00)"
    }
    val statusLine = when (watch.kind) {
        WatchKind.MEDICINE -> formatMedLastCheckLine(watch.lastCheckAt, watch.lastResult)
        else -> formatLastCheckLine(watch.lastCheckAt, watch.lastResult)
    }
    val title = when (watch.kind) {
        WatchKind.MEDICINE -> watchMedicineTitle(watch)
        else -> watchDoctorTitle(watch)
    }
    Card(
        modifier = modifier.fillMaxWidth().padding(vertical = 6.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (highlighted) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
        ),
    ) {
        Column(Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                Box(
                    Modifier.size(10.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary),
                )
            }
            Text(subline, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 4.dp))
            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant,
                shape = MaterialTheme.shapes.small,
                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
            ) {
                Text(statusLine, modifier = Modifier.padding(8.dp), style = MaterialTheme.typography.bodySmall)
            }
            // Structured results replace the duplicated raw answer text.
            if (watch.lastResults.isEmpty()) {
                watch.lastAnswer.takeIf { it.isNotBlank() }?.let { answer ->
                    CollapsibleAnswer(answer)
                }
            }
            resultContent?.invoke()
            if (showStop) {
                OutlinedButton(
                    onClick = { confirm = true },
                    modifier = Modifier.padding(top = 4.dp),
                    colors = androidx.compose.material3.ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFF8B4513)),
                ) {
                    Icon(Icons.Filled.Stop, contentDescription = null, modifier = Modifier.size(18.dp))
                    Text("עצור מעקב", modifier = Modifier.padding(start = 6.dp))
                }
            }
            if (onDelete != null) {
                OutlinedButton(
                    onClick = { confirmDelete = true },
                    modifier = Modifier.padding(top = 4.dp),
                    colors = androidx.compose.material3.ButtonDefaults.outlinedButtonColors(
                        contentColor = MaterialTheme.colorScheme.error,
                    ),
                ) {
                    Icon(Icons.Filled.Delete, contentDescription = null, modifier = Modifier.size(18.dp))
                    Text("מחק", modifier = Modifier.padding(start = 6.dp))
                }
            }
        }
    }
    if (confirm) {
        AlertDialog(
            onDismissRequest = { confirm = false },
            title = { Text("לעצור את המעקב?") },
            confirmButton = {
                TextButton(onClick = { confirm = false; onStop() }) { Text("עצור") }
            },
            dismissButton = { TextButton(onClick = { confirm = false }) { Text("ביטול") } },
        )
    }
    val deleteAction = onDelete
    if (confirmDelete && deleteAction != null) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("למחוק את המעקב שהסתיים?") },
            confirmButton = {
                TextButton(onClick = { confirmDelete = false; deleteAction() }) { Text("מחק") }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("ביטול") } },
        )
    }
}

@Composable
fun CollapsibleAnswer(text: String, maxLines: Int = 5) {
    var expanded by remember(text) { mutableStateOf(false) }
    val needs = newsSummaryCollapsible(text, maxLines)
    Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Text(
            text,
            maxLines = if (expanded || !needs) Int.MAX_VALUE else maxLines,
            style = MaterialTheme.typography.bodyMedium,
        )
        if (needs) {
            TextButton(onClick = { expanded = !expanded }) {
                Text(if (expanded) "הסתר טקסט" else "קרא עוד")
            }
        }
    }
}

@Composable
fun WatchToggleCard(
    enabled: Boolean,
    onEnabled: (Boolean) -> Unit,
    enabledControl: Boolean,
    hint: String?,
    content: @Composable () -> Unit,
) {
    Surface(
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f),
        shape = MaterialTheme.shapes.large,
        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
    ) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "המשך לבדוק אם לא נמצא תור",
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.bodyLarge,
                )
                Switch(checked = enabled, onCheckedChange = onEnabled, enabled = enabledControl)
            }
            hint?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (enabled) content()
        }
    }
}

/**
 * One clear structured result per doctor (item 7.5): name, specialty, city
 * and full address, distance tier, clinic/phone appointment dates and the
 * direct link to the doctor card — same detail level as the search result.
 */
@Composable
fun DocResultsBlock(results: List<DocResult>, specialty: String = "", open: (String) -> Unit) {
    results.forEach { result ->
        Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
            Text(result.name, style = MaterialTheme.typography.titleMedium)
            if (specialty.isNotBlank()) Text(specialty, style = MaterialTheme.typography.bodyMedium)
            val where = listOf(result.city, result.address).filter { it.isNotBlank() }.joinToString(" · ")
            if (where.isNotBlank()) Text(where, style = MaterialTheme.typography.bodyMedium)
            if (result.tierHe.isNotBlank()) {
                Text(result.tierHe, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodyMedium)
            }
            result.slots.forEach { slot ->
                val kind = slot.typeHe.ifBlank { if (slot.type == "phone") "טלפון" else "מרפאה" }
                Text("$kind: ${slot.text}", style = MaterialTheme.typography.bodyMedium)
            }
            if (result.link.isNotBlank()) {
                TextButton(onClick = { open(result.link) }) { Text("לכרטיס הרופא במכבי") }
            }
        }
    }
}