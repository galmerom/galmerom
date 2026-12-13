package com.galmerom.botbekalut.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.windowInsetsPadding
import com.galmerom.botbekalut.FullHistoryState
import com.galmerom.botbekalut.domain.ChatMessage
import com.galmerom.botbekalut.domain.fullHistoryMessages

@Composable
fun BotFullHistoryScreen(
    state: FullHistoryState,
    onBack: () -> Unit,
    onDeleteMessage: (String) -> Unit,
    onSaveSnippet: (ChatMessage, String) -> Unit,
    onSaveFullMessage: (ChatMessage) -> Unit,
    savedMessageIds: Set<String>,
    modifier: Modifier = Modifier,
) {
    val listState = rememberLazyListState()
    var pendingDelete by remember { mutableStateOf<ChatMessage?>(null) }
    var postDeleteScroll by remember { mutableStateOf<PostDeleteScrollRequest?>(null) }
    val shown = remember(state.messages, state.sessionHiddenIds) {
        fullHistoryMessages(state.messages, state.sessionHiddenIds)
    }
    Column(
        modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .windowInsetsPadding(WindowInsets.safeDrawing)
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "חזרה")
            }
            Text(
                text = if (state.botName.isBlank()) "כל ההודעות במסד" else "כל ההודעות — ${state.botName}",
                style = MaterialTheme.typography.headlineSmall,
                modifier = Modifier.weight(1f),
            )
        }
        when {
            state.loading -> {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        CircularProgressIndicator()
                        Text(
                            "טוען את כל ההודעות מהמסד…",
                            style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.padding(top = 16.dp),
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            }
            state.error != null -> {
                Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                    Text(state.error, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
                }
            }
            shown.isEmpty() -> {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("אין הודעות במסד", style = MaterialTheme.typography.titleLarge)
                }
            }
            else -> {
                FullHistoryMessageList(
                    messages = shown,
                    listState = listState,
                    onLongPressDelete = { pendingDelete = it },
                    onSaveSnippet = onSaveSnippet,
                    onSaveFullMessage = onSaveFullMessage,
                    savedMessageIds = savedMessageIds,
                    postDeleteScroll = postDeleteScroll,
                    onPostDeleteScrollHandled = { postDeleteScroll = null },
                    modifier = Modifier
                        .fillMaxSize()
                        .navigationBarsPadding(),
                )
            }
        }
    }
    pendingDelete?.let { message ->
        OpaqueConfirmDialog(
            title = "מחיקת הודעה",
            text = "למחוק את ההודעה מהטלפון? (תישאר במסד הנתונים)",
            confirmLabel = "מחיקה",
            dismissLabel = "ביטול",
            onConfirm = {
                postDeleteScroll = PostDeleteScrollRequest(
                    botId = message.botId,
                    deletedMessageId = message.id,
                    messagesBefore = shown,
                    nonce = System.nanoTime(),
                )
                onDeleteMessage(message.id)
                pendingDelete = null
            },
            onDismiss = { pendingDelete = null },
        )
    }
}

@Composable
private fun FullHistoryMessageList(
    messages: List<ChatMessage>,
    listState: LazyListState,
    onLongPressDelete: (ChatMessage) -> Unit,
    onSaveSnippet: (ChatMessage, String) -> Unit,
    onSaveFullMessage: (ChatMessage) -> Unit,
    savedMessageIds: Set<String>,
    postDeleteScroll: PostDeleteScrollRequest?,
    onPostDeleteScrollHandled: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var playingVideo by remember { mutableStateOf<String?>(null) }
    val videoPlayers = remember { InlinePlayers() }
    var fullscreenSession by remember { mutableStateOf<Pair<String, androidx.media3.exoplayer.ExoPlayer>?>(null) }
    Box(modifier) {
    BotMessageList(
        botId = messages.firstOrNull()?.botId.orEmpty(),
        messages = messages,
        listState = listState,
        scroll = null,
        onSaveAnchor = { _, _, _ -> },
        onMarkRead = {},
        onSaveSnippet = onSaveSnippet,
        revealPullAt = 0L,
        playingVideo = playingVideo,
        onPlayVideo = { playingVideo = it },
        videoPlayers = videoPlayers,
        fullscreenKey = fullscreenSession?.first,
        onFullscreen = { key, player ->
            videoPlayers.fullscreenKey = key
            fullscreenSession = key to player
        },
        onReadingBot = null,
        onLongPressDelete = onLongPressDelete,
        postDeleteScroll = postDeleteScroll,
        onPostDeleteScrollHandled = onPostDeleteScrollHandled,
        savedMessageIds = savedMessageIds,
        onSaveFullMessage = onSaveFullMessage,
    )
    fullscreenSession?.let { (key, player) ->
        FullscreenVideo(
            player = player,
            onDismiss = {
                fullscreenSession = null
                videoPlayers.fullscreenKey = null
                if (!videoPlayers.isComposed(key)) videoPlayers.release(key)
            },
        )
    }
    }
}