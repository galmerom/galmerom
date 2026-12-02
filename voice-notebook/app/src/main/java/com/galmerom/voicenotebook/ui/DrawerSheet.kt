@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.galmerom.voicenotebook.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.galmerom.voicenotebook.data.NotebookSettings
import com.galmerom.voicenotebook.ui.theme.notebookPalettes
import com.galmerom.voicenotebook.ui.theme.paletteById

@Composable
fun DrawerSheet(
    settings: NotebookSettings,
    screen: Screen,
    onHome: () -> Unit,
    onSearch: () -> Unit,
    onCategories: () -> Unit,
    onTheme: (String) -> Unit,
    onConnect: () -> Unit,
    onBackup: () -> Unit,
) {
    val palette = paletteById(settings.themeId)
    ModalDrawerSheet(drawerContainerColor = palette.background) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(vertical = 12.dp),
        ) {
            Text(
                "פנקס רעיונות קולי",
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
            )
            NavigationDrawerItem(label = { Text("רעיונות") }, selected = screen is Screen.Home, onClick = onHome, modifier = Modifier.padding(horizontal = 12.dp))
            NavigationDrawerItem(label = { Text("חיפוש") }, selected = screen is Screen.Search, onClick = onSearch, modifier = Modifier.padding(horizontal = 12.dp))
            NavigationDrawerItem(label = { Text("קטגוריות") }, selected = screen is Screen.Categories, onClick = onCategories, modifier = Modifier.padding(horizontal = 12.dp))
            HorizontalDivider(Modifier.padding(vertical = 12.dp))
            Text("ערכות צבע", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(horizontal = 20.dp))
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                notebookPalettes.forEach { item ->
                    val selected = item.id == settings.themeId
                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.clickable { onTheme(item.id) }) {
                        androidx.compose.foundation.layout.Box(
                            Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(item.accent)
                                .border(
                                    width = if (selected) 3.dp else 1.dp,
                                    color = if (selected) item.ink else item.background,
                                    shape = CircleShape,
                                ),
                        )
                        Text(item.name, style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
            HorizontalDivider(Modifier.padding(vertical = 8.dp))
            Text("גיבוי", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp))
            val backupLine = settings.lastBackupAt?.let { "גיבוי אחרון: ${formatWhen(it)}" } ?: "עדיין לא גובה"
            Text(backupLine, modifier = Modifier.padding(horizontal = 20.dp))
            settings.driveEmail?.let { email ->
                Text(email, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp))
            }
            settings.backupMessage?.let { message ->
                Text(message, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp))
            }
            Row(Modifier.padding(horizontal = 20.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (!settings.driveConsented) {
                    Button(onClick = onConnect) { Text("התחבר ל-Google") }
                } else {
                    Button(onClick = onBackup) { Text("גבה עכשיו") }
                }
            }
        }
    }
}
