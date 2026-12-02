package com.galmerom.voicenotebook.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.Row
import com.galmerom.voicenotebook.data.CategoryEntity
import com.galmerom.voicenotebook.data.IdeaEntity
import com.galmerom.voicenotebook.data.IdeaStatus
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun SearchScreen(
    query: String,
    includeArchive: Boolean,
    results: List<IdeaEntity>,
    categories: List<CategoryEntity>,
    onQuery: (String) -> Unit,
    onArchive: (Boolean) -> Unit,
    onOpen: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    var highlightId by remember { mutableStateOf<Long?>(null) }
    var didJump by remember { mutableStateOf(false) }
    LaunchedEffect(results, query) {
        if (didJump || query.isBlank() || results.isEmpty()) return@LaunchedEffect
        val target = results.firstOrNull { it.status == IdeaStatus.NEW.name && !it.seen }
        if (target == null) {
            didJump = true
            return@LaunchedEffect
        }
        val index = results.indexOfFirst { it.id == target.id }
        if (index >= 0) {
            listState.scrollToItem(index)
            highlightId = target.id
        }
        didJump = true
    }
    LaunchedEffect(highlightId) {
        if (highlightId == null) return@LaunchedEffect
        delay(1600)
        highlightId = null
    }
    val latestIndex = results.indices.maxByOrNull { results[it].createdAt } ?: -1
    val lastVisible = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
    val showJump = latestIndex > lastVisible
    Column(modifier.fillMaxSize()) {
        OutlinedTextField(
            value = query,
            onValueChange = onQuery,
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            label = { Text("חיפוש בכותרת ובטקסט") },
            singleLine = true,
        )
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("כולל ארכיון")
            Switch(checked = includeArchive, onCheckedChange = onArchive)
        }
        Box(Modifier.weight(1f)) {
            when {
                query.isBlank() -> Text(
                    "הקלידו מילה לחיפוש",
                    modifier = Modifier.align(Alignment.Center),
                    style = MaterialTheme.typography.bodyLarge,
                )
                results.isEmpty() -> Text(
                    "אין תוצאות",
                    modifier = Modifier.align(Alignment.Center),
                    style = MaterialTheme.typography.bodyLarge,
                )
                else -> LazyColumn(state = listState, modifier = Modifier.fillMaxSize()) {
                    items(results, key = { it.id }) { idea ->
                        IdeaCard(
                            idea = idea,
                            categoryName = categories.firstOrNull { it.id == idea.categoryId }?.name,
                            highlighted = highlightId == idea.id,
                            onClick = { onOpen(idea.id) },
                        )
                    }
                }
            }
            if (showJump && results.isNotEmpty()) {
                FilledTonalButton(
                    onClick = { scope.launch { listState.animateScrollToItem(latestIndex) } },
                    modifier = Modifier.align(Alignment.BottomEnd).padding(12.dp),
                ) { Text("לאחרון") }
            }
        }
    }
}
