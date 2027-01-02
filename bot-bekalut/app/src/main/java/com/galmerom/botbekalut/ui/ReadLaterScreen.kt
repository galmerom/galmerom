package com.galmerom.botbekalut.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.Surface
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.media3.exoplayer.ExoPlayer
import com.galmerom.botbekalut.ScrollCommand
import com.galmerom.botbekalut.domain.ChatMessage
import com.galmerom.botbekalut.domain.FeedbackRating
import com.galmerom.botbekalut.domain.MomArticle
import com.galmerom.botbekalut.domain.NewsItemSelection
import com.galmerom.botbekalut.domain.ReadLaterState
import com.galmerom.botbekalut.domain.ScrollResyncTrigger
import com.galmerom.botbekalut.domain.nextScrollResyncNonce
import com.galmerom.botbekalut.domain.readLaterIds
import com.galmerom.botbekalut.domain.readLaterMessages
import com.galmerom.botbekalut.domain.fallbackColor
import com.galmerom.botbekalut.domain.fallbackName
import com.galmerom.botbekalut.domain.parseHexColor
import com.galmerom.botbekalut.domain.readLaterRemainingDays
import com.galmerom.botbekalut.domain.readLaterRemainingLabel
import com.galmerom.botbekalut.domain.shouldTriggerScrollResync
import com.galmerom.botbekalut.ui.theme.rgbColor

/** Pseudo bot id for the combined feed; not a real bot, never shown. */
internal const val READ_LATER_FEED_ID = "read-later"

/**
 * Combined «קריאה מאוחרת» feed: marked messages from all bots, each headed
 * by [ReadLaterEntryHeader] (bot label + remaining-days tag, 1.1.0) and
 * without routine headers, with the same reading/scrolling behavior as a bot feed
 * (saved local anchor, post-delete scroll reset, scrollbar). Deleting here only
 * removes the read-later entry; the message stays in its bot feed. Separate from
 * the permanent «שמורים» screen.
 */
@Composable
fun ReadLaterScreen(
    readLater: ReadLaterState,
    savedMessageIds: Set<String>,
    onBack: () -> Unit,
    onToggleReadLater: (ChatMessage) -> Unit,
    onRemoveFromReadLater: (String) -> Unit,
    onClearReadLater: () -> Unit,
    onSaveReadLaterAnchor: (String, Int) -> Unit,
    onSaveSnippet: (ChatMessage, String) -> Unit,
    onSaveFullMessage: (ChatMessage) -> Unit,
    onSaveImage: (ChatMessage, String, String) -> Unit,
    onSaveVideo: (ChatMessage, String) -> Unit,
    newsItemSelection: NewsItemSelection? = null,
    onSelectNewsItem: (String, Int) -> Unit = { _, _ -> },
    onMessageTapped: (String) -> Unit = {},
    onClearNewsItemSelection: () -> Unit = {},
    feedbackRatings: Map<String, String> = emptyMap(),
    onRateFeedback: (ChatMessage, String, String, FeedbackRating) -> Unit = { _, _, _, _ -> },
    momAllowed: Boolean = false,
    momPickStatuses: Map<String, String> = emptyMap(),
    onToggleMomPick: (ChatMessage, MomArticle, Boolean) -> Unit = { _, _, _ -> },
    modifier: Modifier = Modifier,
    /** Search navigation: scroll to and highlight this message on open. */
    focusMessageId: String? = null,
    focusNonce: Long = 0L,
) {
    val messages = remember(readLater) { readLaterMessages(readLater) }
    val listState = rememberLazyListState()
    var pendingDelete by remember { mutableStateOf<ChatMessage?>(null) }
    var confirmClear by remember { mutableStateOf(false) }
    var postDeleteScroll by remember { mutableStateOf<PostDeleteScrollRequest?>(null) }
    var scrollResyncNonce by remember { mutableLongStateOf(0L) }
    var initialScroll by remember { mutableStateOf<ScrollCommand?>(null) }
    LaunchedEffect(focusNonce) {
        val target = focusMessageId ?: return@LaunchedEffect
        if (messages.any { it.id == target }) {
            initialScroll = ScrollCommand(
                botId = READ_LATER_FEED_ID,
                messageId = target,
                highlight = true,
                offset = 0,
                nonce = System.nanoTime(),
            )
        }
    }
    LaunchedEffect(messages.isEmpty()) {
        if (focusMessageId == null && initialScroll == null && messages.isNotEmpty()) {
            val anchorValid = messages.any { it.id == readLater.anchorMessageId }
            initialScroll = ScrollCommand(
                botId = READ_LATER_FEED_ID,
                messageId = if (anchorValid) readLater.anchorMessageId else messages.first().id,
                highlight = false,
                offset = if (anchorValid) readLater.anchorOffset else 0,
                nonce = System.nanoTime(),
            )
        }
    }
    var playingVideo by remember { mutableStateOf<String?>(null) }
    val videoPlayers = remember { InlinePlayers() }
    var fullscreenSession by remember { mutableStateOf<Pair<String, ExoPlayer>?>(null) }
    DisposableEffect(Unit) {
        onDispose { videoPlayers.releaseAll() }
    }

    fun requestRemoval(message: ChatMessage, action: () -> Unit) {
        postDeleteScroll = PostDeleteScrollRequest(
            botId = READ_LATER_FEED_ID,
            deletedMessageId = message.id,
            messagesBefore = messages,
            nonce = System.nanoTime(),
        )
        action()
    }

    Column(
        modifier
            .fillMaxSize()
            .statusBarsPadding()
            .then(
                if (newsItemSelection != null) {
                    Modifier.pointerInput(newsItemSelection) {
                        detectUnconsumedTapOnFinalPass { onClearNewsItemSelection() }
                    }
                } else {
                    Modifier
                },
            ),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth().padding(4.dp),
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "חזרה")
            }
            Text(
                "קריאה מאוחרת",
                style = MaterialTheme.typography.headlineSmall,
                modifier = Modifier.weight(1f),
            )
            if (messages.isNotEmpty()) {
                TextButton(onClick = { confirmClear = true }) {
                    Text("נקה הכל", style = MaterialTheme.typography.titleMedium)
                }
            }
        }
        if (messages.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    "אין הודעות בקריאה מאוחרת.\nלחצו על «אחר כך» בראש הודעה כדי לשמור אותה כאן.",
                    style = MaterialTheme.typography.titleLarge,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(24.dp),
                )
            }
        } else {
            BotMessageList(
                botId = READ_LATER_FEED_ID,
                messages = messages,
                listState = listState,
                scroll = initialScroll,
                onSaveAnchor = { _, messageId, offset ->
                    onSaveReadLaterAnchor(messageId, offset)
                },
                onMarkRead = {},
                onSaveSnippet = onSaveSnippet,
                revealPullAt = 0L,
                playingVideo = playingVideo,
                onPlayVideo = { key ->
                    playingVideo = key
                    if (videoPlayers.fullscreenKey != null &&
                        videoPlayers.fullscreenKey != key
                    ) {
                        videoPlayers.fullscreenKey = null
                        fullscreenSession = null
                    }
                    videoPlayers.releaseExcept(key)
                },
                videoPlayers = videoPlayers,
                fullscreenKey = fullscreenSession?.first,
                onFullscreen = { key, player ->
                    videoPlayers.fullscreenKey = key
                    fullscreenSession = key to player
                },
                onReadingBot = null,
                readLaterMarkedAt = readLater.entries.associate { it.message.id to it.markedAt },
                onRequestDeleteMessage = { message ->
                    if (shouldTriggerScrollResync(ScrollResyncTrigger.TrashTap)) {
                        scrollResyncNonce = nextScrollResyncNonce(scrollResyncNonce)
                    }
                    pendingDelete = message
                },
                newsItemSelection = newsItemSelection,
                onSelectNewsItem = onSelectNewsItem,
                onMessageTapped = onMessageTapped,
                onClearNewsItemSelection = onClearNewsItemSelection,
                feedbackRatings = feedbackRatings,
                onRateFeedback = onRateFeedback,
                momAllowed = momAllowed,
                momPickStatuses = momPickStatuses,
                onToggleMomPick = onToggleMomPick,
                scrollResyncNonce = scrollResyncNonce,
                readLaterIds = readLater.readLaterIds(),
                onToggleReadLater = { message ->
                    // Unmarking from inside the feed removes the message from it;
                    // reset scroll to the next message like a deletion.
                    requestRemoval(message) { onToggleReadLater(message) }
                },
                showRoutineHeaders = false,
                postDeleteScroll = postDeleteScroll,
                onPostDeleteScrollHandled = { postDeleteScroll = null },
                savedMessageIds = savedMessageIds,
                onSaveFullMessage = onSaveFullMessage,
                onSaveImage = onSaveImage,
                onSaveVideo = onSaveVideo,
            )
        }
    }
    fullscreenSession?.let { (key, player) ->
        FullscreenVideo(
            player = player,
            onDismiss = {
                videoPlayers.fullscreenKey = null
                fullscreenSession = null
                if (!videoPlayers.isComposed(key)) videoPlayers.release(key)
            },
        )
    }
    pendingDelete?.let { message ->
        OpaqueConfirmDialog(
            title = "הסרה מקריאה מאוחרת",
            text = "להסיר את ההודעה מקריאה מאוחרת? היא לא תחזור לפיד של הבוט.",
            confirmLabel = "הסרה",
            dismissLabel = "ביטול",
            onConfirm = {
                requestRemoval(message) { onRemoveFromReadLater(message.id) }
                pendingDelete = null
            },
            onDismiss = { pendingDelete = null },
        )
    }
    if (confirmClear) {
        OpaqueConfirmDialog(
            title = "לנקות את קריאה מאוחרת?",
            text = "כל ההודעות המסומנות יוסרו מהרשימה. הן לא יחזרו לפידים של הבוטים.",
            confirmLabel = "נקה הכל",
            dismissLabel = "ביטול",
            onConfirm = {
                confirmClear = false
                postDeleteScroll = null
                onClearReadLater()
            },
            onDismiss = { confirmClear = false },
        )
    }
}

/**
 * Head of one «קריאה מאוחרת» entry (1.1.0): the bot name in the bot color
 * with a dot, and the remaining-days tag (red on the last day). Rendered
 * above the message card by the message list; [markedAt] comes from the
 * entry in [ReadLaterState], so no extra screen parameter is needed.
 */
@Composable
fun ReadLaterEntryHeader(
    botId: String,
    name: String,
    colorHex: String?,
    markedAt: Long,
    modifier: Modifier = Modifier,
    now: Long = System.currentTimeMillis(),
) {
    val botColor = parseHexColor(colorHex)?.let { rgbColor(it) }
        ?: rgbColor(fallbackColor(botId))
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier.fillMaxWidth(),
    ) {
        Box(
            Modifier
                .size(10.dp)
                .clip(CircleShape)
                .background(botColor),
        )
        Text(
            name.ifBlank { fallbackName(botId) },
            style = MaterialTheme.typography.titleMedium,
            color = botColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .weight(1f)
                .padding(start = 8.dp),
        )
        // Legacy entries without a mark time show no tag.
        val days = if (markedAt > 0L) readLaterRemainingDays(markedAt, now) else null
        if (days != null) {
            val lastDay = days <= 1
            Surface(
                shape = RoundedCornerShape(50),
                color = if (lastDay) {
                    MaterialTheme.colorScheme.errorContainer
                } else {
                    MaterialTheme.colorScheme.surfaceVariant
                },
                contentColor = if (lastDay) {
                    MaterialTheme.colorScheme.error
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                modifier = Modifier.padding(start = 8.dp),
            ) {
                Text(
                    readLaterRemainingLabel(markedAt, now),
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 1,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
                )
            }
        }
    }
}
