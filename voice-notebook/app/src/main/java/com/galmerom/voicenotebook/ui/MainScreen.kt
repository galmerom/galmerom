package com.galmerom.voicenotebook.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.galmerom.voicenotebook.R
import com.galmerom.voicenotebook.data.db.CategoryEntity
import com.galmerom.voicenotebook.data.db.IdeaEntity
import com.galmerom.voicenotebook.domain.CategoryInbox
import com.galmerom.voicenotebook.domain.IdeaStatus
import com.galmerom.voicenotebook.domain.IdeaSummary
import com.galmerom.voicenotebook.domain.filterIdeas
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private data class Section(val id: String, val title: String, val ideas: List<IdeaEntity>, val locked: Boolean)

private sealed interface RowItem {
    data class Header(val section: Section, val expanded: Boolean) : RowItem
    data class Card(val idea: IdeaEntity) : RowItem
}

@Composable
fun MainScreen(
    categories: List<CategoryEntity>,
    ideas: List<IdeaEntity>,
    onOpen: (String) -> Unit,
    onRetry: (String) -> Unit = {},
    onAssignCategory: (String, String) -> Unit = { _, _ -> },
    onCreateCategory: (String, String) -> Unit = { _, _ -> },
    onDeleteCategory: (String) -> Unit = {},
    remindedIds: Set<String> = emptySet(),
    modifier: Modifier = Modifier,
) {
    var query by remember { mutableStateOf("") }
    var collapsed by remember { mutableStateOf(setOf<String>()) }
    var highlighted by remember { mutableStateOf<String?>(null) }
    var pendingScroll by remember { mutableStateOf<String?>(null) }
    var deleteSection by remember { mutableStateOf<Section?>(null) }
    val inboxId = categories.firstOrNull { it.name == CategoryInbox.NAME }?.id
    val sections = remember(categories, ideas, query) { buildSections(categories, ideas, query) }
    val rows = remember(sections, collapsed) { flatten(sections, collapsed) }
    val listState = rememberLazyListState()
    val newIds = remember(sections) {
        sections.flatMap { section -> section.ideas }
            .filter { IdeaStatus.fromStored(it.status) == IdeaStatus.NEW }
            .map { it.id }
    }
    LaunchedEffect(newIds) {
        if (newIds.isEmpty() || query.isNotBlank()) return@LaunchedEffect
        val target = ideas.firstOrNull { it.id == newIds.first() } ?: return@LaunchedEffect
        val sectionId = if (target.categoryId == inboxId || categories.none { it.id == target.categoryId }) {
            inboxId ?: target.categoryId
        } else {
            target.categoryId
        }
        collapsed = collapsed - sectionId
        pendingScroll = target.id
    }
    LaunchedEffect(pendingScroll, rows) {
        val id = pendingScroll ?: return@LaunchedEffect
        val index = rows.indexOfFirst { it is RowItem.Card && it.idea.id == id }
        if (index >= 0) {
            listState.animateScrollToItem(index)
            highlighted = id
            pendingScroll = null
        }
    }
    LaunchedEffect(highlighted) {
        val id = highlighted ?: return@LaunchedEffect
        delay(1500)
        if (highlighted == id) highlighted = null
    }
    Column(modifier = modifier.fillMaxSize()) {
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            label = { Text("חיפוש") },
            singleLine = true,
        )
        if (rows.isEmpty()) {
            Text(
                text = if (query.isBlank()) "אין רעיונות עדיין. לחצו על ההקלטה." else "אין תוצאות",
                modifier = Modifier.padding(24.dp),
                style = MaterialTheme.typography.bodyLarge,
            )
        } else {
            BoxWithJump(listState = listState, modifier = Modifier.fillMaxSize()) {
                LazyColumn(
                    state = listState,
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 120.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    items(rows, key = { row ->
                        when (row) {
                            is RowItem.Header -> "h-${row.section.id}"
                            is RowItem.Card -> row.idea.id
                        }
                    }) { row ->
                        when (row) {
                            is RowItem.Header -> SectionHeader(
                                section = row.section,
                                expanded = row.expanded,
                                onClick = {
                                    collapsed = if (row.section.id in collapsed) collapsed - row.section.id else collapsed + row.section.id
                                },
                                onLongClick = if (row.section.locked) null else ({ deleteSection = row.section }),
                            )
                            is RowItem.Card -> IdeaCard(
                                idea = row.idea,
                                highlighted = highlighted == row.idea.id,
                                onClick = { onOpen(row.idea.id) },
                                onRetry = { onRetry(row.idea.id) },
                                showCategory = row.idea.categoryId == inboxId || categories.none { it.id == row.idea.categoryId },
                                categories = categories,
                                suggestion = row.idea.suggestedCategory,
                                onCategory = { onAssignCategory(row.idea.id, it) },
                                onCreateCategory = { onCreateCategory(row.idea.id, it) },
                                reminded = row.idea.id in remindedIds,
                            )
                        }
                    }
                }
            }
        }
    }
    deleteSection?.let { section ->
        AlertDialog(
            onDismissRequest = { deleteSection = null },
            title = { Text(stringResource(R.string.delete_category)) },
            text = { Text(stringResource(R.string.delete_category_body, ideas.count { it.categoryId == section.id })) },
            confirmButton = {
                TextButton(onClick = {
                    onDeleteCategory(section.id)
                    deleteSection = null
                }) { Text(stringResource(R.string.delete_idea)) }
            },
            dismissButton = {
                TextButton(onClick = { deleteSection = null }) { Text(stringResource(R.string.cancel)) }
            },
        )
    }
}

@Composable
fun ArchiveScreen(
    ideas: List<IdeaEntity>,
    onOpen: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var query by remember { mutableStateOf("") }
    val visible = remember(ideas, query) {
        val summaries = ideas.map { it.toSummary() }
        val ids = filterIdeas(summaries, query, archive = true).map { it.id }.toSet()
        ideas.filter { it.id in ids }.sortedByDescending { it.createdAt }
    }
    val listState = rememberLazyListState()
    Column(modifier = modifier.fillMaxSize()) {
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            label = { Text("חיפוש בארכיון") },
            singleLine = true,
        )
        if (visible.isEmpty()) {
            Text(
                text = if (query.isBlank()) "הארכיון ריק" else "אין תוצאות",
                modifier = Modifier.padding(24.dp),
            )
        } else {
            BoxWithJump(listState, Modifier.fillMaxSize()) {
                LazyColumn(
                    state = listState,
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 32.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    items(visible, key = { it.id }) { idea ->
                        IdeaCard(idea = idea, highlighted = false, onClick = { onOpen(idea.id) })
                    }
                }
            }
        }
    }
}

@Composable
private fun BoxWithJump(
    listState: LazyListState,
    modifier: Modifier,
    content: @Composable () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val showJump by remember {
        derivedStateOf { listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 48 }
    }
    androidx.compose.foundation.layout.Box(modifier) {
        content()
        if (showJump) {
            FilledTonalButton(
                onClick = { scope.launch { listState.animateScrollToItem(0) } },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 96.dp),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 4.dp),
            ) {
                Text("לחדש")
            }
        }
    }
}

@Composable
private fun SectionHeader(
    section: Section,
    expanded: Boolean,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
) {
    val click = if (onLongClick == null) {
        Modifier.clickable(onClick = onClick)
    } else {
        Modifier.combinedClickable(onClick = onClick, onLongClick = onLongClick)
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(click)
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = "${section.title} (${section.ideas.size})",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.primary,
        )
        Icon(
            imageVector = if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
            contentDescription = if (expanded) "סגירה" else "פתיחה",
        )
    }
}

@Composable
private fun IdeaCard(
    idea: IdeaEntity,
    highlighted: Boolean,
    onClick: () -> Unit,
    onRetry: () -> Unit = {},
    showCategory: Boolean = false,
    categories: List<CategoryEntity> = emptyList(),
    suggestion: String? = null,
    onCategory: (String) -> Unit = {},
    onCreateCategory: (String) -> Unit = {},
    reminded: Boolean = false,
) {
    val container by animateColorAsState(
        targetValue = if (highlighted) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
        animationSpec = tween(700),
        label = "highlight",
    )
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        colors = CardDefaults.cardColors(containerColor = container),
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(idea.title.ifBlank { "רעיון" }, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                if (reminded) Text("⏰", style = MaterialTheme.typography.titleMedium)
                Text(IdeaStatus.fromStored(idea.status).label(), color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge)
            }
            if (idea.isTranscribing()) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CircularProgressIndicator(modifier = Modifier.padding(2.dp), strokeWidth = 2.dp)
                    Text("מתמלל…")
                }
            }
            if (idea.transcript.isNotBlank()) {
                Text(idea.transcript, maxLines = 3, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium)
            }
            idea.transcriptionError?.takeIf { it.isNotBlank() }?.let { message ->
                Text(message, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                TextButton(onClick = onRetry) { Text("נסה שוב") }
            }
            if (showCategory) {
                CategoryPicker(
                    categories = categories,
                    selectedName = categories.firstOrNull { it.id == idea.categoryId }?.name ?: CategoryInbox.NAME,
                    suggestion = suggestion,
                    onSelect = onCategory,
                    onCreate = onCreateCategory,
                )
            }
        }
    }
}

@Composable
fun CategoryPicker(
    categories: List<CategoryEntity>,
    selectedName: String,
    suggestion: String?,
    onSelect: (String) -> Unit,
    onCreate: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var open by remember { mutableStateOf(false) }
    var naming by remember { mutableStateOf(false) }
    var draft by remember { mutableStateOf("") }
    val suggested = categories.firstOrNull { it.name == suggestion && it.name != CategoryInbox.NAME }
    val ordered = categories
        .filter { it.id != suggested?.id }
        .sortedWith(compareBy<CategoryEntity>({ it.name != CategoryInbox.NAME }, { it.sortOrder }))
    Box(modifier) {
        OutlinedButton(onClick = { open = true }) { Text(selectedName) }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            if (suggested != null) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.suggested_category, suggested.name)) },
                    onClick = {
                        open = false
                        onSelect(suggested.id)
                    },
                )
            }
            ordered.forEach { category ->
                DropdownMenuItem(
                    text = { Text(category.name) },
                    onClick = {
                        open = false
                        onSelect(category.id)
                    },
                )
            }
            DropdownMenuItem(
                text = { Text(stringResource(R.string.new_category)) },
                onClick = {
                    open = false
                    draft = ""
                    naming = true
                },
            )
        }
    }
    if (naming) {
        AlertDialog(
            onDismissRequest = { naming = false },
            title = { Text(stringResource(R.string.new_category_title)) },
            text = {
                OutlinedTextField(
                    value = draft,
                    onValueChange = { draft = it },
                    singleLine = true,
                    label = { Text(stringResource(R.string.new_category_title)) },
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    naming = false
                    onCreate(draft)
                }) { Text(stringResource(R.string.new_category_title)) }
            },
            dismissButton = {
                TextButton(onClick = { naming = false }) { Text(stringResource(R.string.cancel)) }
            },
        )
    }
}

private fun buildSections(categories: List<CategoryEntity>, ideas: List<IdeaEntity>, query: String): List<Section> {
    val visibleIds = filterIdeas(ideas.map { it.toSummary() }, query, archive = false).map { it.id }.toSet()
    val visible = ideas.filter { it.id in visibleIds }.sortedByDescending { it.createdAt }
    val ordered = categories.sortedWith(compareBy<CategoryEntity>({ it.name != CategoryInbox.NAME }, { it.sortOrder }))
    val known = ordered.map { it.id }.toSet()
    val inboxId = ordered.firstOrNull { it.name == CategoryInbox.NAME }?.id
    return ordered.mapNotNull { category ->
        val rows = if (category.id == inboxId) {
            visible.filter { it.categoryId == category.id || it.categoryId !in known }
        } else {
            visible.filter { it.categoryId == category.id }
        }
        if (query.isNotBlank() && rows.isEmpty()) {
            null
        } else {
            Section(category.id, category.name, rows, locked = category.name == CategoryInbox.NAME)
        }
    }
}

private fun flatten(sections: List<Section>, collapsed: Set<String>): List<RowItem> = buildList {
    for (section in sections) {
        val expanded = section.id !in collapsed
        add(RowItem.Header(section, expanded))
        if (expanded) section.ideas.forEach { add(RowItem.Card(it)) }
    }
}

private fun IdeaEntity.isTranscribing(): Boolean =
    pendingTranscription && transcriptionError.isNullOrBlank()

private fun IdeaEntity.toSummary() = IdeaSummary(
    id = id,
    title = title,
    transcript = transcript,
    status = IdeaStatus.fromStored(status),
    createdAt = createdAt,
)
