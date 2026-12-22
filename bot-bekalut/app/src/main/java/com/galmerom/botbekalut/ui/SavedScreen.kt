package com.galmerom.botbekalut.ui

import android.net.Uri
import java.io.File
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.unit.dp
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import coil.compose.AsyncImage
import com.galmerom.botbekalut.data.SavedMediaStorage
import com.galmerom.botbekalut.domain.SavedSnippet
import com.galmerom.botbekalut.domain.SavedType
import com.galmerom.botbekalut.domain.formatBroadcastStamp
import kotlinx.coroutines.delay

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
    val context = LocalContext.current
    var pending by remember { mutableStateOf<SavedSnippet?>(null) }
    var imagePreview by remember { mutableStateOf<Pair<String, String>?>(null) }
    var videoPreview by remember { mutableStateOf<String?>(null) }
    val listState = rememberLazyListState()
    var highlightId by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(focusNonce, snippets) {
        val target = focusSavedId ?: return@LaunchedEffect
        val index = snippets.indexOfFirst { it.id == target }
        if (index < 0) return@LaunchedEffect
        listState.scrollToItem(index)
        highlightId = target
        delay(2_500)
        if (highlightId == target) highlightId = null
    }
    Column(modifier.fillMaxSize().statusBarsPadding()) {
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
            LazyColumn(state = listState, modifier = Modifier.fillMaxSize()) {
                items(snippets, key = { it.id }) { snippet ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .background(
                                if (snippet.id == highlightId) {
                                    MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                                } else {
                                    Color.Transparent
                                },
                            )
                            .padding(horizontal = 16.dp, vertical = 12.dp),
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
                            when (snippet.type) {
                                SavedType.IMAGE -> SavedImageRow(
                                    snippet = snippet,
                                    onOpen = { url, alt -> imagePreview = alt to url },
                                )
                                SavedType.VIDEO -> SavedVideoRow(
                                    snippet = snippet,
                                    onPlay = { uri -> videoPreview = uri },
                                )
                                SavedType.TEXT -> MarkdownBlocks(
                                    markdown = snippet.snippet,
                                    onImage = { _, _ -> },
                                    onTable = {},
                                    modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                                )
                            }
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
    imagePreview?.let { (alt, url) ->
        ZoomableImageDialog(url = url, alt = alt, onDismiss = { imagePreview = null })
    }
    videoPreview?.let { uri ->
        SavedVideoFullscreen(uri = uri, onDismiss = { videoPreview = null })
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