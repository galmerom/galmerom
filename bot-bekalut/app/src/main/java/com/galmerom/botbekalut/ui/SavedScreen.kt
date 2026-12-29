package com.galmerom.botbekalut.ui

import android.content.Intent
import android.net.Uri
import java.io.File
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import coil.compose.AsyncImage
import com.galmerom.botbekalut.data.SavedMediaStorage
import com.galmerom.botbekalut.domain.ChatMessage
import com.galmerom.botbekalut.domain.SavedSnippet
import com.galmerom.botbekalut.domain.SavedTakeaway
import com.galmerom.botbekalut.domain.SavedType
import com.galmerom.botbekalut.domain.displayTags
import com.galmerom.botbekalut.domain.fallbackColor
import com.galmerom.botbekalut.domain.fallbackName
import com.galmerom.botbekalut.domain.formatBroadcastStamp
import com.galmerom.botbekalut.domain.highlightsFor
import com.galmerom.botbekalut.domain.messagePlainText
import com.galmerom.botbekalut.domain.noteFor
import com.galmerom.botbekalut.domain.savedTakeaways
import com.galmerom.botbekalut.domain.savedWithTag
import com.galmerom.botbekalut.domain.shareCardForSaved
import com.galmerom.botbekalut.domain.stripVideoMarkers
import com.galmerom.botbekalut.domain.tagsFor
import com.galmerom.botbekalut.ui.theme.rgbColor
import kotlinx.coroutines.delay

/** Feed background behind the white saved cards (1.1.0). */
private val SavedBackground = Color(0xFFF4F6F9)

/** Light yellow strip behind a personal note (R5-4, 1.1.1). */
private val SavedNoteBackground = Color(0xFFFFF8E1)

/**
 * «שמורים» as white rounded cards on the light feed background (1.1.0),
 * with bot filter pills carrying counts («הכל N», one per bot). Each card
 * head shows the bot label (dot + name in the bot color), the time/date
 * and the delete (trash) icon.
 *
 * 1.1.1 adds, all stored locally on the device (Firestore `saved/{id}` is
 * non-updatable): a personal note per card (R5-4), personal tags with a tag
 * filter row under the bot pills (R6-3), yellow highlights shown in the
 * saved copy (R6-4), a «הודעות מלאות» / «רק הדגשות והערות» toggle (R7-1),
 * and visible Copy / «שיתוף» / «שתף כתמונה» actions on every card
 * (A104-2, R7-2). Saved videos open fullscreen on tap (V1-1).
 */
@Composable
fun SavedScreen(
    snippets: List<SavedSnippet>,
    onBack: () -> Unit,
    onDelete: (SavedSnippet) -> Unit,
    modifier: Modifier = Modifier,
    /** Search navigation: scroll to and briefly highlight this saved row. */
    focusSavedId: String? = null,
    focusNonce: Long = 0L,
) {
    val annotations = LocalAnnotations.current
    var pending by remember { mutableStateOf<SavedSnippet?>(null) }
    var imagePreview by remember { mutableStateOf<Pair<String, String>?>(null) }
    var videoPreview by remember { mutableStateOf<String?>(null) }
    var botFilter by remember { mutableStateOf<String?>(null) }
    var tagFilter by remember { mutableStateOf<String?>(null) }
    var highlightsOnly by remember { mutableStateOf(false) }
    var showCreateTag by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()
    var highlightId by remember { mutableStateOf<String?>(null) }
    var pendingFullId by remember { mutableStateOf<String?>(null) }
    // Bot pills with counts, in first-appearance order of the saved list.
    val botCounts = remember(snippets) {
        snippets
            .groupBy { it.botId }
            .map { (botId, items) ->
                Triple(
                    botId,
                    items.firstNotNullOfOrNull { it.botName.takeIf(String::isNotBlank) }
                        ?: fallbackName(botId),
                    items.size,
                )
            }
    }
    val visible = remember(snippets, botFilter, tagFilter, annotations.state) {
        val byBot = if (botFilter == null) {
            snippets
        } else {
            snippets.filter { it.botId == botFilter }
        }
        savedWithTag(byBot, annotations.state, tagFilter)
    }
    val takeaways = remember(visible, annotations.state) {
        savedTakeaways(visible, annotations.state)
    }
    LaunchedEffect(snippets, botFilter) {
        // Deleting a bot's last saved item drops its pill; fall back to «הכל».
        if (botFilter != null && snippets.none { it.botId == botFilter }) {
            botFilter = null
        }
    }
    LaunchedEffect(focusNonce, visible) {
        val target = focusSavedId ?: return@LaunchedEffect
        val index = visible.indexOfFirst { it.id == target }
        if (index < 0) {
            // The target is hidden by a filter; clear filters so the
            // search navigation lands on the row.
            if (snippets.any { it.id == target }) {
                botFilter = null
                tagFilter = null
                highlightsOnly = false
            }
            return@LaunchedEffect
        }
        listState.scrollToItem(index)
        highlightId = target
        delay(2_500)
        if (highlightId == target) highlightId = null
    }
    LaunchedEffect(highlightsOnly, pendingFullId, visible) {
        val target = pendingFullId ?: return@LaunchedEffect
        if (highlightsOnly) return@LaunchedEffect
        val index = visible.indexOfFirst { it.id == target }
        if (index >= 0) {
            listState.scrollToItem(index)
            highlightId = target
            pendingFullId = null
            delay(2_500)
            if (highlightId == target) highlightId = null
        }
    }
    Column(modifier.fillMaxSize().background(SavedBackground).statusBarsPadding()) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(4.dp)) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "חזרה")
            }
            Text("שמורים", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.weight(1f))
        }
        if (snippets.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 12.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SavedFilterPill(
                    label = "הכל ${snippets.size}",
                    selected = botFilter == null,
                    onClick = { botFilter = null },
                )
                botCounts.forEach { (botId, botName, count) ->
                    SavedFilterPill(
                        label = "$botName $count",
                        selected = botFilter == botId,
                        onClick = { botFilter = if (botFilter == botId) null else botId },
                    )
                }
            }
            // Personal tag row (R6-3): tapping a tag filters (combined with
            // the bot filter), tapping it again clears; «+» creates a tag.
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 12.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                annotations.state.displayTags().forEach { tag ->
                    val selected = tagFilter == tag
                    SavedFilterPill(
                        label = if (selected) "✓ $tag" else tag,
                        selected = selected,
                        onClick = { tagFilter = if (selected) null else tag },
                    )
                }
                SavedFilterPill(
                    label = "+",
                    selected = false,
                    onClick = { showCreateTag = true },
                )
            }
            // «הודעות מלאות» / «רק הדגשות והערות» toggle (R7-1).
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 12.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SavedFilterPill(
                    label = "הודעות מלאות",
                    selected = !highlightsOnly,
                    onClick = { highlightsOnly = false },
                )
                SavedFilterPill(
                    label = "רק הדגשות והערות",
                    selected = highlightsOnly,
                    onClick = { highlightsOnly = true },
                )
            }
        }
        if (snippets.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("אין שמורים", style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
            }
        } else if (visible.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    "אין שמורים לפי הסינון הזה",
                    style = MaterialTheme.typography.titleLarge,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(24.dp),
                )
            }
        } else if (highlightsOnly) {
            Column(Modifier.fillMaxSize()) {
                Text(
                    "${takeaways.size} פריטים עם הדגשות או הערות",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                )
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    items(takeaways, key = { it.snippet.id }) { takeaway ->
                        SavedTakeawayCard(
                            takeaway = takeaway,
                            onOpenFull = {
                                pendingFullId = takeaway.snippet.id
                                highlightsOnly = false
                            },
                        )
                    }
                }
            }
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(visible, key = { it.id }) { snippet ->
                    SavedCard(
                        snippet = snippet,
                        highlighted = snippet.id == highlightId,
                        onDelete = { pending = snippet },
                        onOpenImage = { alt, url -> imagePreview = alt to url },
                        onPlayVideo = { uri -> videoPreview = uri },
                    )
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
    if (showCreateTag) {
        CreateTagDialog(
            onDismiss = { showCreateTag = false },
            onCreate = { tag ->
                annotations.onCreateTag(tag)
                showCreateTag = false
            },
        )
    }
    imagePreview?.let { (alt, url) ->
        ZoomableImageDialog(url = url, alt = alt, onDismiss = { imagePreview = null })
    }
    videoPreview?.let { uri ->
        SavedVideoFullscreen(uri = uri, onDismiss = { videoPreview = null })
    }
}

/** Bot/tag filter pill; the selected pill is dark with a check (1.1.0). */
@Composable
private fun SavedFilterPill(label: String, selected: Boolean, onClick: () -> Unit) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(label, maxLines = 1, softWrap = false) },
        leadingIcon = if (selected) {
            {
                Icon(
                    Icons.Filled.Check,
                    contentDescription = null,
                    modifier = Modifier.padding(end = 2.dp),
                )
            }
        } else {
            null
        },
        colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = MaterialTheme.colorScheme.onSurface,
            selectedLabelColor = MaterialTheme.colorScheme.surface,
            selectedLeadingIconColor = MaterialTheme.colorScheme.surface,
            containerColor = Color.White,
        ),
    )
}

@Composable
private fun CreateTagDialog(onDismiss: () -> Unit, onCreate: (String) -> Unit) {
    var text by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("תגית חדשה") },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                singleLine = true,
                placeholder = { Text("שם התגית") },
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = {
            TextButton(
                onClick = { if (text.isNotBlank()) onCreate(text.trim()) },
                enabled = text.isNotBlank(),
            ) { Text("יצירה") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("ביטול") }
        },
    )
}

@Composable
private fun SavedCard(
    snippet: SavedSnippet,
    highlighted: Boolean,
    onDelete: () -> Unit,
    onOpenImage: (String, String) -> Unit,
    onPlayVideo: (String) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val annotations = LocalAnnotations.current
    var editingNote by remember(snippet.id) { mutableStateOf(false) }
    var editingTags by remember(snippet.id) { mutableStateOf(false) }
    // Saved rows carry no bot color; the catalog fallback color is the
    // same one the bot buttons use for a bot without a stored color.
    val botColor = rgbColor(fallbackColor(snippet.botId))
    val note = annotations.state.noteFor(snippet.id)
    val tags = annotations.state.tagsFor(snippet.id)
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = Color.White,
        shadowElevation = 1.dp,
        modifier = Modifier
            .fillMaxWidth()
            .border(
                width = if (highlighted) 2.dp else 1.dp,
                color = if (highlighted) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.outlineVariant
                },
                shape = RoundedCornerShape(16.dp),
            ),
    ) {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Box(
                    Modifier
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(botColor),
                )
                Text(
                    snippet.botName.ifBlank { fallbackName(snippet.botId) },
                    style = MaterialTheme.typography.titleMedium,
                    color = botColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .weight(1f)
                        .padding(start = 8.dp),
                )
                Text(
                    formatBroadcastStamp(snippet.savedAt),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    modifier = Modifier.padding(start = 8.dp),
                )
                IconButton(onClick = onDelete) {
                    Icon(Icons.Filled.Delete, contentDescription = "מחיקה")
                }
            }
            when (snippet.type) {
                SavedType.IMAGE -> SavedImageRow(
                    snippet = snippet,
                    onOpen = onOpenImage,
                )
                SavedType.VIDEO -> SavedVideoRow(
                    snippet = snippet,
                    onPlay = onPlayVideo,
                )
                SavedType.TEXT -> MarkdownBlocks(
                    markdown = snippet.snippet,
                    onImage = { _, _ -> },
                    onTable = {},
                    modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                    messageId = snippet.messageId,
                )
            }
            // Personal note (R5-4): subtle add link, or a light yellow
            // strip with a pencil; tapping edits, empty removes.
            if (note.isBlank()) {
                Text(
                    "+ הוסף הערה אישית",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .padding(top = 8.dp)
                        .clickable { editingNote = true }
                        .padding(vertical = 4.dp),
                )
            } else {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(SavedNoteBackground)
                        .clickable { editingNote = true }
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                ) {
                    Text(
                        "הערה: $note",
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.weight(1f),
                    )
                    Icon(
                        Icons.Filled.Edit,
                        contentDescription = "עריכת הערה",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
            // Tag chips next to the note (R6-3) + «תגיות» action.
            FlowRow(
                modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                tags.forEach { tag ->
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.clickable { editingTags = true },
                    ) {
                        Text(
                            tag,
                            style = MaterialTheme.typography.labelLarge,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
                        )
                    }
                }
                TextButton(onClick = { editingTags = true }) {
                    Text("תגיות", maxLines = 1, softWrap = false)
                }
            }
            // Visible Copy / «שיתוף» / «שתף כתמונה» on every saved card
            // (A104-2, R7-2).
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
            ) {
                CopyPostButton(
                    onCopyPost = {
                        copyPlainText(context, savedPlainText(snippet))
                    },
                    onSharePost = { shareSavedText(context, snippet) },
                )
                SharePostButton(onSharePost = { shareSavedText(context, snippet) })
                ShareImageButton(
                    onShareImage = {
                        shareCardAsImage(
                            context,
                            shareCardForSaved(
                                snippet = snippet,
                                highlights = annotations.state
                                    .highlightsFor(snippet.messageId)
                                    .map { it.text },
                                dateLabel = formatBroadcastStamp(snippet.savedAt),
                            ),
                            scope,
                        )
                    },
                )
            }
        }
    }
    if (editingNote) {
        EditNoteDialog(
            initial = note,
            onDismiss = { editingNote = false },
            onSave = { text ->
                annotations.onSetNote(snippet.id, text)
                editingNote = false
            },
        )
    }
    if (editingTags) {
        EditSavedTagsDialog(
            snippet = snippet,
            onDismiss = { editingTags = false },
        )
    }
}

private fun savedPlainText(snippet: SavedSnippet): String =
    messagePlainText(
        ChatMessage(content = stripVideoMarkers(snippet.snippet)),
    ).trim().ifBlank { snippet.snippet.trim() }

private fun shareSavedText(context: android.content.Context, snippet: SavedSnippet) {
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, savedPlainText(snippet))
    }
    runCatching {
        context.startActivity(Intent.createChooser(intent, "שיתוף"))
    }
}

@Composable
private fun EditNoteDialog(
    initial: String,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit,
) {
    var text by remember(initial) { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("הערה אישית") },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                placeholder = { Text("הערה קצרה") },
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = {
            TextButton(onClick = { onSave(text.trim()) }) { Text("שמירה") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("ביטול") }
        },
    )
}

/**
 * Add/remove tags for one saved item (R6-3), with rename/delete per tag.
 * Suggested defaults are offered alongside the user's created tags.
 */
@Composable
private fun EditSavedTagsDialog(snippet: SavedSnippet, onDismiss: () -> Unit) {
    val annotations = LocalAnnotations.current
    var newTag by remember { mutableStateOf("") }
    var renaming by remember { mutableStateOf<String?>(null) }
    val itemTags = annotations.state.tagsFor(snippet.id)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("תגיות") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                annotations.state.displayTags().forEach { tag ->
                    val selected = tag in itemTags
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        SavedFilterPill(
                            label = if (selected) "✓ $tag" else tag,
                            selected = selected,
                            onClick = { annotations.onToggleSavedTag(snippet.id, tag) },
                        )
                        TextButton(onClick = { renaming = tag }) { Text("שנה שם") }
                        TextButton(onClick = { annotations.onDeleteTag(tag) }) {
                            Text("מחק", color = MaterialTheme.colorScheme.error)
                        }
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = newTag,
                        onValueChange = { newTag = it },
                        singleLine = true,
                        placeholder = { Text("תגית חדשה") },
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(
                        onClick = {
                            if (newTag.isNotBlank()) {
                                annotations.onToggleSavedTag(snippet.id, newTag.trim())
                                newTag = ""
                            }
                        },
                        enabled = newTag.isNotBlank(),
                    ) { Text("הוסף") }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("סגירה") }
        },
    )
    renaming?.let { oldTag ->
        RenameTagDialog(
            oldTag = oldTag,
            onDismiss = { renaming = null },
            onRename = { newName ->
                annotations.onRenameTag(oldTag, newName)
                renaming = null
            },
        )
    }
}

@Composable
private fun RenameTagDialog(
    oldTag: String,
    onDismiss: () -> Unit,
    onRename: (String) -> Unit,
) {
    var text by remember(oldTag) { mutableStateOf(oldTag) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("שינוי שם תגית") },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = {
            TextButton(
                onClick = { if (text.isNotBlank()) onRename(text.trim()) },
                enabled = text.isNotBlank(),
            ) { Text("שמירה") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("ביטול") }
        },
    )
}

/** Compact takeaway card for «רק הדגשות והערות» (R7-1). */
@Composable
private fun SavedTakeawayCard(takeaway: SavedTakeaway, onOpenFull: () -> Unit) {
    val snippet = takeaway.snippet
    val botColor = rgbColor(fallbackColor(snippet.botId))
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = Color.White,
        shadowElevation = 1.dp,
        modifier = Modifier
            .fillMaxWidth()
            .border(
                width = 1.dp,
                color = MaterialTheme.colorScheme.outlineVariant,
                shape = RoundedCornerShape(16.dp),
            ),
    ) {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Box(
                    Modifier
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(botColor),
                )
                Text(
                    snippet.botName.ifBlank { fallbackName(snippet.botId) },
                    style = MaterialTheme.typography.titleMedium,
                    color = botColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .weight(1f)
                        .padding(start = 8.dp),
                )
                Text(
                    formatBroadcastStamp(snippet.savedAt),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    modifier = Modifier.padding(start = 8.dp),
                )
            }
            takeaway.highlights.forEach { highlight ->
                Text(
                    highlight,
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color(0xFFFFF59D))
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                )
            }
            if (takeaway.note.isNotBlank()) {
                Text(
                    "הערה: ${takeaway.note}",
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(SavedNoteBackground)
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                )
            }
            if (takeaway.tags.isNotEmpty()) {
                FlowRow(
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    takeaway.tags.forEach { tag ->
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        ) {
                            Text(
                                tag,
                                style = MaterialTheme.typography.labelLarge,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
                            )
                        }
                    }
                }
            }
            TextButton(onClick = onOpenFull) {
                Text("להודעה המלאה ›", maxLines = 1, softWrap = false)
            }
        }
    }
}

@Composable
private fun SavedImageRow(
    snippet: SavedSnippet,
    onOpen: (String, String) -> Unit,
) {
    val context = LocalContext.current
    val localFile = remember(snippet.localFileName) {
        snippet.localFileName?.let { name ->
            SavedMediaStorage.localFile(context, name).takeIf(File::isFile)
        }
    }
    val model: Any? = localFile ?: snippet.mediaUrl?.takeIf { it.isNotBlank() }
    val previewUrl = when (model) {
        is File -> Uri.fromFile(model).toString()
        is String -> model
        else -> null
    }
    if (previewUrl == null) {
        Text("התמונה אינה זמינה", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 6.dp))
        return
    }
    AsyncImage(
        model = model!!,
        contentDescription = snippet.snippet.ifBlank { "תמונה" },
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 6.dp)
            .heightIn(min = 96.dp, max = 280.dp)
            .clickable { onOpen(snippet.snippet, previewUrl) },
        contentScale = ContentScale.FillWidth,
    )
}

@Composable
private fun SavedVideoRow(
    snippet: SavedSnippet,
    onPlay: (String) -> Unit,
) {
    val context = LocalContext.current
    // Saved video tap opens fullscreen through the shared helper (V1-1/V1-2):
    // a direct file goes to the fullscreen player, an embed page to the
    // fullscreen embed, anything else out to the external app.
    val videoLauncher = rememberFullscreenVideoLauncher(onDirectVideo = onPlay)
    val playUri = remember(snippet.localFileName, snippet.mediaUrl) {
        snippet.localFileName?.let { name ->
            SavedMediaStorage.localFile(context, name).takeIf(File::isFile)?.let { Uri.fromFile(it).toString() }
        } ?: snippet.mediaUrl
    }
    if (playUri.isNullOrBlank()) {
        Text("הסרטון אינו זמין", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 6.dp))
        return
    }
    val thumb = snippet.mediaUrl?.takeIf { it.isNotBlank() }
    Box(
        Modifier
            .fillMaxWidth()
            .padding(top = 6.dp)
            .aspectRatio(16f / 9f)
            .clip(MaterialTheme.shapes.medium)
            .clickable { videoLauncher.launch(playUri, knownVideoCard = true) },
        contentAlignment = Alignment.Center,
    ) {
        if (thumb != null) {
            AsyncImage(
                model = thumb,
                contentDescription = snippet.snippet,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        Box(
            Modifier.size(56.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.55f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Filled.PlayArrow, contentDescription = "ניגון במסך מלא", tint = Color.White, modifier = Modifier.size(36.dp))
        }
        // Share the saved video (1.1.2).
        VideoShareButton(
            url = playUri,
            overlay = true,
            modifier = Modifier.align(Alignment.BottomEnd).padding(8.dp),
        )
    }
    videoLauncher.Content()
}

@Composable
private fun SavedVideoFullscreen(uri: String, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val player = remember(uri) {
        ExoPlayer.Builder(context).build().apply {
            setMediaItem(MediaItem.fromUri(Uri.parse(uri)))
            prepare()
            playWhenReady = true
        }
    }
    DisposableEffect(player) {
        onDispose { player.release() }
    }
    FullscreenVideo(player = player, onDismiss = onDismiss, shareUrl = uri)
}
