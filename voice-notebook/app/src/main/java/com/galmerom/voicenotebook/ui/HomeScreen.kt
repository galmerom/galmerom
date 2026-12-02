package com.galmerom.voicenotebook.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.Box
import com.galmerom.voicenotebook.data.HomeSection
import com.galmerom.voicenotebook.data.IdeaEntity
import com.galmerom.voicenotebook.data.IdeaStatus
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

private sealed interface HomeRow {
    data class Header(val id: Long, val name: String, val count: Int, val expanded: Boolean) : HomeRow
    data class Item(val idea: IdeaEntity) : HomeRow
}

@Composable
fun HomeScreen(
    sections: List<HomeSection>,
    onOpen: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    var collapsed by remember { mutableStateOf(setOf<Long>()) }
    var highlightId by remember { mutableStateOf<Long?>(null) }
    var didJump by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val rows = remember(sections, collapsed) { buildRows(sections, collapsed) }
    LaunchedEffect(sections) {
        if (didJump || sections.isEmpty()) return@LaunchedEffect
        val target = sections.asSequence().flatMap { it.ideas.asSequence() }
            .firstOrNull { it.status == IdeaStatus.NEW.name && !it.seen }
        if (target == null) {
            didJump = true
            return@LaunchedEffect
        }
        if (target.categoryId in collapsed) collapsed = collapsed - target.categoryId
        val index = snapshotFlow {
            buildRows(sections, collapsed).indexOfFirst { it is HomeRow.Item && it.idea.id == target.id }
        }.first { it >= 0 }
        listState.scrollToItem(index)
        highlightId = target.id
        didJump = true
    }
    LaunchedEffect(highlightId) {
        if (highlightId == null) return@LaunchedEffect
        delay(1600)
        highlightId = null
    }
    val ideas = sections.flatMap { it.ideas }
    val latestId = ideas.maxByOrNull { it.createdAt }?.id
    val latestIndex = rows.indexOfFirst { it is HomeRow.Item && it.idea.id == latestId }
    val lastVisible = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
    val showJump = latestIndex > lastVisible
    Box(modifier.fillMaxSize()) {
        LazyColumn(state = listState, modifier = Modifier.fillMaxSize()) {
            if (ideas.isEmpty()) {
                item(key = "empty") {
                    Text(
                        "עדיין אין רעיונות. לחצו על המיקרופון.",
                        modifier = Modifier.padding(24.dp),
                        style = MaterialTheme.typography.bodyLarge,
                    )
                }
            }
            items(rows, key = { row -> if (row is HomeRow.Header) "h${row.id}" else "i${(row as HomeRow.Item).idea.id}" }) { row ->
                when (row) {
                    is HomeRow.Header -> Row(
                        Modifier
                            .fillMaxWidth()
                            .clickable {
                                collapsed = if (row.id in collapsed) collapsed - row.id else collapsed + row.id
                            }
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(if (row.expanded) "▾" else "▸", modifier = Modifier.padding(end = 8.dp))
                        Text(row.name, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                        Text(row.count.toString(), color = MaterialTheme.colorScheme.primary)
                    }
                    is HomeRow.Item -> IdeaCard(
                        idea = row.idea,
                        categoryName = null,
                        highlighted = highlightId == row.idea.id,
                        onClick = { onOpen(row.idea.id) },
                    )
                }
            }
        }
        if (showJump) {
            FilledTonalButton(
                onClick = { scope.launch { listState.animateScrollToItem(latestIndex) } },
                modifier = Modifier.align(Alignment.BottomEnd).padding(12.dp),
            ) { Text("לאחרון") }
        }
    }
}

private fun buildRows(sections: List<HomeSection>, collapsed: Set<Long>): List<HomeRow> =
    sections.flatMap { section ->
        val expanded = section.category.id !in collapsed
        val header = listOf(HomeRow.Header(section.category.id, section.category.name, section.ideas.size, expanded))
        if (!expanded) header else header + section.ideas.map { HomeRow.Item(it) }
    }
