package com.galmerom.botbekalut.ui

import android.net.Uri
import java.io.File
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import com.galmerom.botbekalut.domain.SavedSnippet
import com.galmerom.botbekalut.domain.SavedType
import com.galmerom.botbekalut.domain.fallbackColor
import com.galmerom.botbekalut.domain.fallbackName
import com.galmerom.botbekalut.domain.formatBroadcastStamp
import com.galmerom.botbekalut.ui.theme.rgbColor
import kotlinx.coroutines.delay

/** Feed background behind the white saved cards (1.1.0). */
private val SavedBackground = Color(0xFFF4F6F9)

/**
 * «שמורים» as white rounded cards on the light feed background (1.1.0),
 * with bot filter pills carrying counts («הכל N», one per bot). Each card
 * head shows the bot label (dot + name in the bot color), the time/date
 * and the delete (trash) icon.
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
    var pending by remember { mutableStateOf<SavedSnippet?>(null) }
    var imagePreview by remember { mutableStateOf<Pair<String, String>?>(null) }
    var videoPreview by remember { mutableStateOf<String?>(null) }
    var botFilter by remember { mutableStateOf<String?>(null) }
    val listState = rememberLazyListState()
    var highlightId by remember { mutableStateOf<String?>(null) }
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
    val visible = remember(snippets, botFilter) {
        if (botFilter == null) snippets else snippets.filter { it.botId == botFilter }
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
            // The target is hidden by the bot filter; clear it so the
            // search navigation lands on the row.
            if (botFilter != null && snippets.any { it.id == target }) botFilter = null
            return@LaunchedEffect
        }
        listState.scrollToItem(index)
        highlightId = target
        delay(2_500)
        if (highlightId == target) highlightId = null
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
        }
        if (snippets.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("אין שמורים", style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
            }
        } else if (visible.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    "אין שמורים של הבוט הזה",
                    style = MaterialTheme.typography.titleLarge,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(24.dp),
                )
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
    imagePreview?.let { (alt, url) ->
        ZoomableImageDialog(url = url, alt = alt, onDismiss = { imagePreview = null })
    }
    videoPreview?.let { uri ->
        SavedVideoFullscreen(uri = uri, onDismiss = { videoPreview = null })
    }
}

/** Bot filter pill; the selected pill is dark with a check (1.1.0). */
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
private fun SavedCard(
    snippet: SavedSnippet,
    highlighted: Boolean,
    onDelete: () -> Unit,
    onOpenImage: (String, String) -> Unit,
    onPlayVideo: (String) -> Unit,
) {
    // Saved rows carry no bot color; the catalog fallback color is the
    // same one the bot buttons use for a bot without a stored color.
    val botColor = rgbColor(fallbackColor(snippet.botId))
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
                )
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
            .clickable { onPlay(playUri) },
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
            Icon(Icons.Filled.PlayArrow, contentDescription = "ניגון", tint = Color.White, modifier = Modifier.size(36.dp))
        }
    }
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
    FullscreenVideo(player = player, onDismiss = onDismiss)
}
