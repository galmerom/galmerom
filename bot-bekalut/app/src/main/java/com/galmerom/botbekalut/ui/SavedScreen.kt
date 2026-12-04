package com.galmerom.botbekalut.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.galmerom.botbekalut.domain.SavedSnippet
import com.galmerom.botbekalut.domain.formatBroadcastStamp

@Composable
fun SavedScreen(
    snippets: List<SavedSnippet>,
    onBack: () -> Unit,
    onDelete: (SavedSnippet) -> Unit,
    modifier: Modifier = Modifier,
) {
    var pending by remember { mutableStateOf<SavedSnippet?>(null) }
    Column(modifier.fillMaxSize()) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(4.dp)) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "חזרה")
            }
            Text("שמורים", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.weight(1f))
        }
        if (snippets.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("אין שמורים", style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
            }
        } else {
            LazyColumn(Modifier.fillMaxSize()) {
                items(snippets, key = { it.id }) { snippet ->
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                snippet.botName.ifBlank { snippet.botId },
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            Text(
                                formatBroadcastStamp(snippet.savedAt),
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            MarkdownBlocks(
                                markdown = snippet.snippet,
                                onImage = { _, _ -> },
                                onTable = {},
                                modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                            )
                        }
                        IconButton(onClick = { pending = snippet }) {
                            Icon(Icons.Filled.Delete, contentDescription = "מחיקה")
                        }
                    }
                    HorizontalDivider()
                }
            }
        }
    }
    pending?.let { snippet ->
        AlertDialog(
            onDismissRequest = { pending = null },
            title = { Text("למחוק את השמור?") },
            confirmButton = {
                TextButton(onClick = {
                    onDelete(snippet)
                    pending = null
                }) { Text("מחיקה") }
            },
            dismissButton = {
                TextButton(onClick = { pending = null }) { Text("ביטול") }
            },
        )
    }
}
