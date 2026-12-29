package com.galmerom.karmielnow.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.unit.dp
import com.galmerom.karmielnow.BuildConfig
import com.galmerom.karmielnow.domain.AppSettings
import com.galmerom.karmielnow.domain.FontSizeId
import com.galmerom.karmielnow.domain.ThemeId
import com.galmerom.karmielnow.ui.theme.themeSwatch

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SideMenu(
    settings: AppSettings,
    email: String,
    onTheme: (String) -> Unit,
    onFont: (String) -> Unit,
    onYnetAlerts: (Boolean) -> Unit,
    onSignOut: () -> Unit,
    onOpenArtists: () -> Unit = {},
) {
    var confirmSignOut by remember { mutableStateOf(false) }
    Column(
        Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 24.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text("כרמיאל עכשיו", style = MaterialTheme.typography.headlineSmall)
        if (email.isNotBlank()) {
            Text(email, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Text("התראות ynet כרמיאל", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            Switch(checked = settings.ynetAlerts, onCheckedChange = onYnetAlerts)
        }
        // Screen id "artists" (אמנים מועדפים); navigation wired in KarmielNowApp.
        TextButton(onClick = onOpenArtists, modifier = Modifier.fillMaxWidth()) {
            Text("אמנים מועדפים", style = MaterialTheme.typography.titleMedium)
        }
        Text("צבע", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 12.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            ThemeId.entries.forEach { theme ->
                val selected = settings.themeId == theme.id
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(
                        Modifier
                            .size(42.dp)
                            .clip(CircleShape)
                            .background(themeSwatch(theme))
                            .border(
                                width = if (selected) 3.dp else 1.dp,
                                color = if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.outline,
                                shape = CircleShape,
                            )
                            .clickable { onTheme(theme.id) },
                    )
                    Text(theme.label, style = MaterialTheme.typography.labelMedium)
                }
            }
        }
        Text("גודל גופן", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 8.dp))
        Text(
            "אפשר רק להגדיל",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        FontSizeId.entries.forEach { size ->
            TextButton(onClick = { onFont(size.id) }) {
                Text(
                    if (settings.fontScale == size.id) "✓  ${size.label}" else size.label,
                    style = MaterialTheme.typography.titleMedium,
                    color = if (settings.fontScale == size.id) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
                )
            }
        }
        HorizontalDivider(Modifier.padding(vertical = 8.dp))
        TextButton(onClick = { confirmSignOut = true }, modifier = Modifier.fillMaxWidth()) {
            Text("יציאה", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.error)
        }
        Text(
            "גרסה ${BuildConfig.VERSION_NAME}",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 8.dp),
        )
    }
    if (confirmSignOut) {
        AlertDialog(
            onDismissRequest = { confirmSignOut = false },
            title = { Text("לצאת מהחשבון?") },
            confirmButton = {
                TextButton(onClick = { confirmSignOut = false; onSignOut() }) { Text("יציאה") }
            },
            dismissButton = {
                TextButton(onClick = { confirmSignOut = false }) { Text("ביטול") }
            },
        )
    }
}
