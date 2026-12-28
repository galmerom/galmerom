@file:OptIn(kotlinx.coroutines.FlowPreview::class)

package com.galmerom.botbekalut.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.contextmenu.builder.item
import androidx.compose.foundation.text.contextmenu.modifier.appendTextContextMenuComponents
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.text.selection.rememberSelectionState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.media3.exoplayer.ExoPlayer
import com.galmerom.botbekalut.data.CrashReporter
import com.galmerom.botbekalut.ScrollCommand
import com.galmerom.botbekalut.UiState
import com.galmerom.botbekalut.domain.Block
import com.galmerom.botbekalut.domain.BotButton
import com.galmerom.botbekalut.domain.ChatMessage
import com.galmerom.botbekalut.domain.DigestFeedbackItem
import com.galmerom.botbekalut.domain.ChatRow
import com.galmerom.botbekalut.domain.FEEDBACK_ITEM_KEY_MESSAGE
import com.galmerom.botbekalut.domain.FeedbackLayoutKind
import com.galmerom.botbekalut.domain.FeedbackRating
import com.galmerom.botbekalut.domain.NewsItemSelection
import com.galmerom.botbekalut.domain.MomArticle
import com.galmerom.botbekalut.domain.MomArticleLayoutKind
import com.galmerom.botbekalut.domain.articleRowsForSegments
import com.galmerom.botbekalut.domain.feedbackRowsForSegments
import com.galmerom.botbekalut.domain.momArticleLayoutForMessage
import com.galmerom.botbekalut.domain.KOREH_BOT_ID
import com.galmerom.botbekalut.domain.momPickMapKey
import com.galmerom.botbekalut.domain.postCopyArticleText
import com.galmerom.botbekalut.domain.postCopyFeedbackText
import com.galmerom.botbekalut.domain.postCopyMediaForArticle
import com.galmerom.botbekalut.domain.postCopyMediaForFeedbackItem
import com.galmerom.botbekalut.domain.postCopyMediaForWholeMessage
import com.galmerom.botbekalut.domain.postCopyPlan
import com.galmerom.botbekalut.domain.postCopyWholeMessageText
import com.galmerom.botbekalut.domain.ScrollResyncTrigger
import com.galmerom.botbekalut.domain.buildChatRows
import com.galmerom.botbekalut.domain.computePostDeleteScrollTarget
import com.galmerom.botbekalut.domain.computeWeekElapsedPercent
import com.galmerom.botbekalut.domain.feedbackMapKey
import com.galmerom.botbekalut.domain.isMessageAlreadySaved
import com.galmerom.botbekalut.domain.markdownFeedbackLayout
import com.galmerom.botbekalut.domain.messageFeedbackLayout
import com.galmerom.botbekalut.domain.messageIdNear
import com.galmerom.botbekalut.domain.restoredScrollPosition
import com.galmerom.botbekalut.domain.selectionBelongsToMessage
import com.galmerom.botbekalut.domain.shouldClearSelectionOnMessageTap
import com.galmerom.botbekalut.domain.shouldApplyPostDeleteScroll
import com.galmerom.botbekalut.domain.shouldTriggerScrollResync
import com.galmerom.botbekalut.domain.messagePlainText
import com.galmerom.botbekalut.domain.parseMarkdown
import com.galmerom.botbekalut.domain.VideoSegment
import com.galmerom.botbekalut.domain.displayAt
import com.galmerom.botbekalut.domain.isDirectVideo
import com.galmerom.botbekalut.domain.isReleased
import com.galmerom.botbekalut.domain.splitByVideoMarkers
import com.galmerom.botbekalut.domain.stripVideoMarkers
import com.galmerom.botbekalut.domain.chatBotButtons
import com.galmerom.botbekalut.domain.messagesForBotFeed
import com.galmerom.botbekalut.domain.visibleMessages
import com.galmerom.botbekalut.domain.formatBroadcastStamp
import com.galmerom.botbekalut.share.sendSelectionToGrokBot
import com.galmerom.botbekalut.ui.theme.rgbColor
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import java.time.ZonedDateTime
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

private fun botIdAtTop(rows: List<ChatRow>, index: Int, fallback: String): String {
    if (rows.isEmpty()) return fallback
    val start = index.coerceIn(0, rows.lastIndex)
    for (cursor in start..rows.lastIndex) {
        val row = rows[cursor]
        if (row is ChatRow.Message && row.message.botId.isNotBlank()) return row.message.botId
    }
    return fallback
}

private data object CopyAllKey
private data object SaveSnippetKey
private data object SendToBotKey

internal data class PostDeleteScrollRequest(
    val botId: String,
    val deletedMessageId: String,
    val messagesBefore: List<ChatMessage>,
    val nonce: Long,
)

@Composable
fun ChatPane(
    state: UiState,
    scroll: ScrollCommand?,
    onOpenDrawer: () -> Unit,
    onRefresh: () -> Unit,
    onBotSettled: (String) -> Unit,
    onRevealUnread: (String) -> Unit,
    onSaveAnchor: (String, String, Int) -> Unit,
    onMarkRead: (String) -> Unit,
    onClear: (String) -> Unit,
    onPullAllFromDatabase: () -> Unit,
    onLoadAllFromDatabase: (String, String) -> Unit,
    onDeleteMessage: (String) -> Unit,
    onSaveSnippet: (ChatMessage, String) -> Unit,
    onSaveFullMessage: (ChatMessage) -> Unit,
    onSaveImage: (ChatMessage, String, String) -> Unit,
    onSaveVideo: (ChatMessage, String) -> Unit,
    savedMessageIds: Set<String>,
    readLaterIds: Set<String> = emptySet(),
    onToggleReadLater: (ChatMessage) -> Unit = {},
    databaseHistoryBotId: String? = null,
    databaseHistorySessionDeletedIds: Set<String> = emptySet(),
    databaseHistoryLoading: Boolean = false,
    onExitDatabaseHistory: () -> Unit = {},
    newsItemSelection: NewsItemSelection? = null,
    onSelectNewsItem: (String, Int) -> Unit = { _, _ -> },
    onMessageTapped: (String) -> Unit = {},
    onClearNewsItemSelection: () -> Unit = {},
    feedbackRatings: Map<String, String> = emptyMap(),
    onRateFeedback: (ChatMessage, String, String, FeedbackRating) -> Unit = { _, _, _, _ -> },
    /** Strict Gal-email flag; «לאמא» picks show only for Gal on `koreh`. */
    momAllowed: Boolean = false,
    momPickStatuses: Map<String, String> = emptyMap(),
    onToggleMomPick: (ChatMessage, MomArticle) -> Unit = { _, _ -> },
    scrollResyncNonce: Long = 0L,
    onScrollResync: (ScrollResyncTrigger) -> Unit = {},
    onOpenSearch: () -> Unit = {},
) {
    val shownMessages = remember(
        state.messages,
        state.settings.clearedBefore,
        state.settings.pulledBefore,
        state.settings.locallyDeletedMessageIds,
    ) {
        visibleMessages(
            messages = state.messages,
            clearedBefore = state.settings.clearedBefore,
            pulledBefore = state.settings.pulledBefore,
            locallyDeletedIds = state.settings.locallyDeletedMessageIds,
        )
    }
    val bots = remember(
        shownMessages,
        state.messages,
        state.settings.botOrder,
        state.settings.readCursors,
        databaseHistoryBotId,
    ) {
        chatBotButtons(
            feedMessages = shownMessages,
            allMessages = state.messages,
            order = state.settings.botOrder,
            readCursors = state.settings.readCursors,
            databaseHistoryBotId = databaseHistoryBotId,
            now = System.currentTimeMillis(),
        )
    }
    val activeId = state.activeBotId ?: bots.firstOrNull()?.id
    LaunchedEffect(state.messages.size, state.refreshing, activeId) {
        if (!state.refreshing && state.messages.isNotEmpty()) {
            CrashReporter.setStage("compose_render")
            CrashReporter.activeBotId = activeId
        }
    }
    if (bots.isEmpty()) {
        Column(Modifier.fillMaxSize()) {
            BotTopBar(
                bots = emptyList(),
                activeId = null,
                readingBotId = null,
                refreshing = state.refreshing,
                onOpenDrawer = onOpenDrawer,
                onRefresh = {
                    if (shouldTriggerScrollResync(ScrollResyncTrigger.RefreshButton)) {
                        onScrollResync(ScrollResyncTrigger.RefreshButton)
                    }
                    onRefresh()
                },
                onLoadAllFromDatabase = {},
                onSelect = {},
            )
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Spacer(Modifier.weight(1f))
                WeekPercentChip()
                SearchIconButton(onOpenSearch)
            }
            PullToRefreshBox(
                isRefreshing = state.refreshing,
                onRefresh = {
                    if (shouldTriggerScrollResync(ScrollResyncTrigger.PullToRefresh)) {
                        onScrollResync(ScrollResyncTrigger.PullToRefresh)
                    }
                    onRefresh()
                },
                modifier = Modifier.fillMaxSize(),
            ) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        "אין הודעות ב-24 השעות האחרונות",
                        style = MaterialTheme.typography.titleLarge,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(24.dp),
                    )
                }
            }
        }
        return
    }
    val initial = bots.indexOfFirst { it.id == activeId }.coerceAtLeast(0)
    val pagerState = rememberPagerState(initialPage = initial, pageCount = { bots.size })
    val scope = rememberCoroutineScope()
    val listStates = remember { mutableMapOf<String, LazyListState>() }
    LaunchedEffect(activeId, bots.joinToString { it.id }) {
        val index = bots.indexOfFirst { it.id == activeId }
        if (index >= 0 && pagerState.currentPage != index && !pagerState.isScrollInProgress) {
            pagerState.scrollToPage(index)
        }
    }
    LaunchedEffect(pagerState.settledPage, bots.joinToString { it.id }) {
        bots.getOrNull(pagerState.settledPage)?.let { onBotSettled(it.id) }
    }
    val current = bots.firstOrNull { it.id == activeId }
    var readingBotId by remember { mutableStateOf(activeId) }
    var playingVideo by remember { mutableStateOf<String?>(null) }
    val videoPlayers = remember { InlinePlayers() }
    var fullscreenSession by remember { mutableStateOf<Pair<String, ExoPlayer>?>(null) }
    DisposableEffect(Unit) {
        onDispose { videoPlayers.releaseAll() }
    }
    var pullReveal by remember { mutableStateOf<Pair<String, Long>?>(null) }
    var sawStoredPull by remember { mutableStateOf(false) }
    var pendingDelete by remember { mutableStateOf<ChatMessage?>(null) }
    var postDeleteScroll by remember { mutableStateOf<PostDeleteScrollRequest?>(null) }
    LaunchedEffect(bots.joinToString { it.id }, postDeleteScroll?.nonce) {
        val request = postDeleteScroll ?: return@LaunchedEffect
        if (bots.none { it.id == request.botId }) postDeleteScroll = null
    }
    LaunchedEffect(state.settings.pulledBefore) {
        if (!sawStoredPull) {
            sawStoredPull = true
            return@LaunchedEffect
        }
        val bot = activeId ?: return@LaunchedEffect
        pullReveal = bot to state.settings.pulledBefore
    }
    Column(
        Modifier
            .fillMaxSize()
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
        BotTopBar(
            bots = bots,
            activeId = activeId,
            readingBotId = readingBotId,
            refreshing = state.refreshing,
            onOpenDrawer = onOpenDrawer,
            onRefresh = {
                if (shouldTriggerScrollResync(ScrollResyncTrigger.RefreshButton)) {
                    onScrollResync(ScrollResyncTrigger.RefreshButton)
                }
                onRefresh()
            },
            onLoadAllFromDatabase = {
                val bot = bots.firstOrNull { it.id == activeId } ?: return@BotTopBar
                onLoadAllFromDatabase(bot.id, bot.name)
            },
            onSelect = { id ->
                onClearNewsItemSelection()
                val index = bots.indexOfFirst { it.id == id }
                if (id == activeId && current?.hasUnread == true) {
                    onRevealUnread(id)
                } else if (index >= 0) {
                    scope.launch { pagerState.animateScrollToPage(index) }
                }
            },
        )
        if (activeId != null) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (databaseHistoryBotId == activeId) {
                    TextButton(onClick = onExitDatabaseHistory) {
                        Text(
                            "חזרה להודעות האחרונות",
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                        )
                    }
                } else {
                    TextButton(onClick = { onClear(activeId) }) {
                        Text("נקה", style = MaterialTheme.typography.titleMedium, maxLines = 1)
                    }
                    TextButton(onClick = onPullAllFromDatabase) {
                        Text("משוך הכל", style = MaterialTheme.typography.titleMedium, maxLines = 1)
                    }
                }
                Spacer(Modifier.weight(1f))
                if (databaseHistoryLoading && databaseHistoryBotId == activeId) {
                    CircularProgressIndicator(Modifier.size(22.dp))
                } else {
                    WeekPercentChip()
                }
                // Search lives in this row, not the top bar, so the bot chips
                // keep their room at the large font sizes.
                SearchIconButton(onOpenSearch)
            }
        }
        PullToRefreshBox(
            isRefreshing = state.refreshing,
            onRefresh = {
                if (shouldTriggerScrollResync(ScrollResyncTrigger.PullToRefresh)) {
                    onScrollResync(ScrollResyncTrigger.PullToRefresh)
                }
                onRefresh()
            },
            modifier = Modifier.fillMaxSize(),
        ) {
            HorizontalPager(
                state = pagerState,
                modifier = Modifier.fillMaxSize(),
                beyondViewportPageCount = 1,
            ) { page ->
                val bot = bots[page]
                val pageMessages = remember(
                    bot.id,
                    state.messages,
                    state.settings,
                    databaseHistoryBotId,
                    databaseHistorySessionDeletedIds,
                ) {
                    messagesForBotFeed(
                        botId = bot.id,
                        allMessages = state.messages,
                        settings = state.settings,
                        databaseHistoryBotId = databaseHistoryBotId,
                        sessionDeletedIds = databaseHistorySessionDeletedIds,
                    )
                }
                val pageIsSettled = pagerState.settledPage == page
                BotMessageList(
                    botId = bot.id,
                    messages = pageMessages,
                    listState = listStates.getOrPut(bot.id) { LazyListState() },
                    scroll = scroll,
                    onSaveAnchor = onSaveAnchor,
                    onMarkRead = onMarkRead,
                    onSaveSnippet = onSaveSnippet,
                    revealPullAt = pullReveal?.takeIf { it.first == bot.id }?.second ?: 0L,
                    playingVideo = playingVideo,
                    onPlayVideo = { key ->
                        playingVideo = key
                        if (videoPlayers.fullscreenKey != null && videoPlayers.fullscreenKey != key) {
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
                    onRequestDeleteMessage = { message ->
                        if (shouldTriggerScrollResync(ScrollResyncTrigger.TrashTap)) {
                            onScrollResync(ScrollResyncTrigger.TrashTap)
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
                    readLaterIds = readLaterIds,
                    onToggleReadLater = onToggleReadLater,
                    postDeleteScroll = postDeleteScroll?.takeIf { it.botId == bot.id },
                    onPostDeleteScrollHandled = { postDeleteScroll = null },
                    savedMessageIds = savedMessageIds,
                    onSaveFullMessage = onSaveFullMessage,
                    onSaveImage = onSaveImage,
                    onSaveVideo = onSaveVideo,
                    onReadingBot = if (pageIsSettled) { id ->
                        if (id != readingBotId) readingBotId = id
                    } else {
                        null
                    },
                )
            }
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
            title = "מחיקת הודעה",
            text = "למחוק את ההודעה מהטלפון? (תישאר במסד הנתונים)",
            confirmLabel = "מחיקה",
            dismissLabel = "ביטול",
            onConfirm = {
                val before = messagesForBotFeed(
                    botId = message.botId,
                    allMessages = state.messages,
                    settings = state.settings,
                    databaseHistoryBotId = databaseHistoryBotId,
                    sessionDeletedIds = databaseHistorySessionDeletedIds,
                )
                postDeleteScroll = PostDeleteScrollRequest(
                    botId = message.botId,
                    deletedMessageId = message.id,
                    messagesBefore = before,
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
private fun SearchIconButton(onOpenSearch: () -> Unit) {
    IconButton(onClick = onOpenSearch, modifier = Modifier.size(48.dp)) {
        Icon(Icons.Filled.Search, contentDescription = "חיפוש")
    }
}

@Composable
private fun BotTopBar(
    bots: List<BotButton>,
    activeId: String?,
    readingBotId: String?,
    refreshing: Boolean,
    onOpenDrawer: () -> Unit,
    onRefresh: () -> Unit,
    onLoadAllFromDatabase: () -> Unit,
    onSelect: (String) -> Unit,
) {
    var menuOpen by remember { mutableStateOf(false) }
    val ordered = remember(bots, readingBotId) {
        val reading = bots.firstOrNull { it.id == readingBotId }
        if (reading == null) bots else listOf(reading) + bots.filter { it.id != reading.id }
    }
    val chipListState = rememberLazyListState()
    LaunchedEffect(readingBotId) {
        if (readingBotId != null) chipListState.animateScrollToItem(0)
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = 4.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onOpenDrawer) {
            Icon(Icons.Filled.Menu, contentDescription = "תפריט")
        }
        Box {
            IconButton(
                onClick = { menuOpen = true },
                enabled = activeId != null,
            ) {
                Icon(Icons.Filled.MoreVert, contentDescription = "אפשרויות")
            }
            DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                DropdownMenuItem(
                    text = { Text("טעינת כל ההודעות מהמסד") },
                    onClick = {
                        menuOpen = false
                        onLoadAllFromDatabase()
                    },
                )
            }
        }
        IconButton(
            onClick = onRefresh,
            enabled = !refreshing,
            modifier = Modifier
                .size(40.dp)
                .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape),
        ) {
            if (refreshing) {
                CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
            } else {
                Icon(Icons.Filled.Refresh, contentDescription = "רענון")
            }
        }
        LazyRow(
            state = chipListState,
            modifier = Modifier.weight(1f),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
            contentPadding = PaddingValues(horizontal = 8.dp),
        ) {
            items(ordered, key = { it.id }) { bot ->
                BotChip(
                    bot = bot,
                    selected = bot.id == activeId,
                    emphasized = bot.id == readingBotId,
                    onClick = { onSelect(bot.id) },
                    modifier = Modifier.animateItem().animateContentSize(),
                )
            }
        }
    }
}

@Composable
private fun WeekPercentChip(modifier: Modifier = Modifier) {
    var weekPercent by remember { mutableIntStateOf(computeWeekElapsedPercent(ZonedDateTime.now())) }
    var hintOpen by remember { mutableStateOf(false) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        weekPercent = computeWeekElapsedPercent(ZonedDateTime.now())
    }
    Box(modifier) {
        FilledTonalButton(
            onClick = {
                weekPercent = computeWeekElapsedPercent(ZonedDateTime.now())
                hintOpen = true
            },
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
        ) {
            Text(
                "$weekPercent%",
                style = MaterialTheme.typography.labelLarge,
                maxLines = 1,
            )
        }
        DropdownMenu(
            expanded = hintOpen,
            onDismissRequest = { hintOpen = false },
        ) {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 0.dp,
                shadowElevation = 0.dp,
            ) {
                Text(
                    "אחוז השבוע שעבר מהאיפוס",
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                    style = MaterialTheme.typography.bodyLarge,
                    maxLines = 2,
                )
            }
        }
    }
}

@Composable
private fun BotChip(
    bot: BotButton,
    selected: Boolean,
    emphasized: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val color = rgbColor(bot.colorRgb)
    val scale = if (emphasized) 1.15f else 1f
    val luminance = 0.299f * color.red + 0.587f * color.green + 0.114f * color.blue
    val emphasisBorder = if (luminance > 0.25f) {
        Color(red = color.red * 0.55f, green = color.green * 0.55f, blue = color.blue * 0.55f)
    } else {
        MaterialTheme.colorScheme.onSurface
    }
    val border = when {
        emphasized -> BorderStroke(2.dp, emphasisBorder)
        selected -> BorderStroke(2.dp, Color.White)
        else -> null
    }
    Box(modifier) {
        Button(
            onClick = onClick,
            colors = ButtonDefaults.buttonColors(containerColor = color, contentColor = Color.White),
            contentPadding = PaddingValues(horizontal = (16 * scale).dp, vertical = (8 * scale).dp),
            shape = CircleShape,
            border = border,
        ) {
            Text(
                bot.name,
                fontWeight = FontWeight.Medium,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontSize = MaterialTheme.typography.titleMedium.fontSize * scale,
                ),
            )
        }
        if (bot.hasUnread) {
            Box(
                Modifier
                    .align(Alignment.TopStart)
                    .offset(x = 2.dp, y = 2.dp)
                    .size(12.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.background)
                    .padding(2.dp)
                    .clip(CircleShape)
                    .background(Color.White),
            )
        }
    }
}

@Composable
internal fun BotMessageList(
    botId: String,
    messages: List<ChatMessage>,
    listState: LazyListState,
    scroll: ScrollCommand?,
    onSaveAnchor: (String, String, Int) -> Unit,
    onMarkRead: (String) -> Unit,
    onSaveSnippet: (ChatMessage, String) -> Unit,
    revealPullAt: Long,
    playingVideo: String?,
    onPlayVideo: (String) -> Unit,
    videoPlayers: InlinePlayers,
    fullscreenKey: String?,
    onFullscreen: (String, ExoPlayer) -> Unit,
    onReadingBot: ((String) -> Unit)?,
    onRequestDeleteMessage: ((ChatMessage) -> Unit)? = null,
    readLaterIds: Set<String> = emptySet(),
    onToggleReadLater: (ChatMessage) -> Unit = {},
    showRoutineHeaders: Boolean = true,
    postDeleteScroll: PostDeleteScrollRequest? = null,
    onPostDeleteScrollHandled: () -> Unit = {},
    savedMessageIds: Set<String> = emptySet(),
    onSaveFullMessage: (ChatMessage) -> Unit = {},
    onSaveImage: (ChatMessage, String, String) -> Unit = { _, _, _ -> },
    onSaveVideo: (ChatMessage, String) -> Unit = { _, _ -> },
    newsItemSelection: NewsItemSelection? = null,
    onSelectNewsItem: (String, Int) -> Unit = { _, _ -> },
    onMessageTapped: (String) -> Unit = {},
    onClearNewsItemSelection: () -> Unit = {},
    feedbackRatings: Map<String, String> = emptyMap(),
    onRateFeedback: (ChatMessage, String, String, FeedbackRating) -> Unit = { _, _, _, _ -> },
    /** Strict Gal-email flag; «לאמא» picks show only for Gal on `koreh`. */
    momAllowed: Boolean = false,
    momPickStatuses: Map<String, String> = emptyMap(),
    onToggleMomPick: (ChatMessage, MomArticle) -> Unit = { _, _ -> },
    scrollResyncNonce: Long = 0L,
) {
    val rows = remember(messages, showRoutineHeaders) {
        buildChatRows(messages, includeRoutineHeaders = showRoutineHeaders)
    }
    if (onReadingBot != null) {
        val reading by remember(rows, botId) {
            derivedStateOf { botIdAtTop(rows, listState.firstVisibleItemIndex, botId) }
        }
        LaunchedEffect(reading) { onReadingBot(reading) }
    }
    var appliedNonce by remember(botId) { mutableLongStateOf(0L) }
    var saveEnabled by remember(botId) { mutableStateOf(false) }
    var highlightId by remember(botId) { mutableStateOf<String?>(null) }
    var zoom by remember { mutableStateOf<Pair<String, String>?>(null) }
    var table by remember { mutableStateOf<Block.Table?>(null) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(highlightId) {
        if (highlightId != null) {
            delay(1_500)
            highlightId = null
        }
    }
    LaunchedEffect(revealPullAt) {
        if (revealPullAt == 0L) return@LaunchedEffect
        val now = System.currentTimeMillis()
        val index = rows.indexOfFirst { row ->
            row is ChatRow.Message && !row.message.isReleased(now)
        }
        if (index >= 0) listState.scrollToItem(index)
    }
    LaunchedEffect(scroll?.nonce, rows.size) {
        val command = scroll ?: return@LaunchedEffect
        if (command.botId != botId || rows.isEmpty() || appliedNonce == command.nonce) return@LaunchedEffect
        val index = if (command.messageId == null) {
            rows.lastIndex
        } else {
            rows.indexOfFirst { it is ChatRow.Message && it.message.id == command.messageId }
                .takeIf { it >= 0 } ?: rows.lastIndex
        }
        listState.scrollToItem(index.coerceAtLeast(0), command.offset.coerceAtLeast(0))
        appliedNonce = command.nonce
        saveEnabled = true
        if (command.highlight) highlightId = command.messageId
    }
    var anchorSaveGeneration by remember(botId) { mutableIntStateOf(0) }
    LaunchedEffect(postDeleteScroll?.nonce, messages) {
        val request = postDeleteScroll ?: return@LaunchedEffect
        if (request.botId != botId) return@LaunchedEffect
        // Wait until the deletion is reflected in the list. The old code scrolled on
        // the stale list and cleared the request immediately; the removal then landed
        // with no reset left, the list kept its old pixel offset in the middle of the
        // next message, and the debounced anchor saver stored that offset, so the
        // wrong position also survived reopening the app.
        if (!shouldApplyPostDeleteScroll(messages, request.deletedMessageId)) {
            return@LaunchedEffect
        }
        val target = computePostDeleteScrollTarget(
            request.messagesBefore,
            messages,
            request.deletedMessageId,
            includeRoutineHeaders = showRoutineHeaders,
        )
        if (target != null) {
            for (attempt in 0 until 3) {
                listState.scrollToItem(target.rowIndex, 0)
                withFrameNanos { }
                if (listState.firstVisibleItemIndex == target.rowIndex &&
                    listState.firstVisibleItemScrollOffset == 0
                ) {
                    break
                }
            }
            onSaveAnchor(botId, target.messageId, 0)
        } else {
            onSaveAnchor(botId, "", 0)
        }
        saveEnabled = true
        // Restart the anchor saver so a pending debounced save from before the
        // deletion cannot overwrite the reset anchor with the old pixel offset.
        anchorSaveGeneration++
        onPostDeleteScrollHandled()
    }
    LaunchedEffect(saveEnabled, botId, rows, anchorSaveGeneration, postDeleteScroll?.nonce) {
        if (!saveEnabled || postDeleteScroll != null) return@LaunchedEffect
        snapshotFlow { listState.firstVisibleItemIndex to listState.firstVisibleItemScrollOffset }
            .distinctUntilChanged()
            .debounce(700)
            .collect { (index, offset) ->
                val messageId = messageIdNear(rows, index) ?: return@collect
                onSaveAnchor(botId, messageId, offset)
            }
    }
    LaunchedEffect(saveEnabled, messages.lastOrNull()?.id) {
        if (!saveEnabled) return@LaunchedEffect
        snapshotFlow { messages.isNotEmpty() && !listState.canScrollForward }
            .distinctUntilChanged()
            .collect { atEnd -> if (atEnd) onMarkRead(botId) }
    }
    var appliedScrollResyncNonce by remember(botId) { mutableLongStateOf(0L) }
    LaunchedEffect(scrollResyncNonce, rows.size) {
        if (scrollResyncNonce == 0L || scrollResyncNonce == appliedScrollResyncNonce) return@LaunchedEffect
        val position = restoredScrollPosition(
            firstVisibleItemIndex = listState.firstVisibleItemIndex,
            firstVisibleItemScrollOffset = listState.firstVisibleItemScrollOffset,
            totalItemsCount = listState.layoutInfo.totalItemsCount.coerceAtLeast(rows.size),
        )
        if (rows.isNotEmpty()) {
            listState.scrollToItem(position.index, position.offset)
            withFrameNanos { }
            val after = restoredScrollPosition(
                firstVisibleItemIndex = listState.firstVisibleItemIndex,
                firstVisibleItemScrollOffset = listState.firstVisibleItemScrollOffset,
                totalItemsCount = listState.layoutInfo.totalItemsCount.coerceAtLeast(rows.size),
            )
            if (after.index != position.index || after.offset != position.offset) {
                listState.scrollToItem(position.index, position.offset)
            }
        }
        appliedScrollResyncNonce = scrollResyncNonce
    }
    Box(Modifier.fillMaxSize()) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 88.dp),
        ) {
            rows.forEach { row ->
                when (row) {
                    is ChatRow.Day -> item(key = "day-${row.key}") {
                        Text(
                            row.label,
                            modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp),
                            textAlign = TextAlign.Center,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                    is ChatRow.Routine -> stickyHeader(key = row.key) {
                        Text(
                            row.title,
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(MaterialTheme.colorScheme.surface)
                                .padding(horizontal = 16.dp, vertical = 8.dp),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                    is ChatRow.Message -> item(key = row.message.id) {
                        MessageBubble(
                            message = row.message,
                            highlight = highlightId == row.message.id,
                            onImage = { alt, url -> zoom = alt to url },
                            onTable = { table = it },
                            onSaveSnippet = { text -> onSaveSnippet(row.message, text) },
                            playingVideo = playingVideo,
                            onPlayVideo = onPlayVideo,
                            videoPlayers = videoPlayers,
                            fullscreenKey = fullscreenKey,
                            onFullscreen = onFullscreen,
                            onRequestDelete = onRequestDeleteMessage?.let { callback -> { callback(row.message) } },
                            readLaterMarked = row.message.id in readLaterIds,
                            onToggleReadLater = { onToggleReadLater(row.message) },
                            bookmarked = isMessageAlreadySaved(savedMessageIds, row.message.id),
                            onBookmark = { onSaveFullMessage(row.message) },
                            onSaveImage = { url, alt -> onSaveImage(row.message, url, alt) },
                            onSaveVideo = { url -> onSaveVideo(row.message, url) },
                            selectedItemStart = newsItemSelection
                                ?.takeIf { selectionBelongsToMessage(it, row.message.id) }
                                ?.startBlockIndex,
                            selectionActive = newsItemSelection != null,
                            onSelectItem = { start -> onSelectNewsItem(row.message.id, start) },
                            onMessageTapped = { onMessageTapped(row.message.id) },
                            onClearItemSelection = onClearNewsItemSelection,
                            feedbackRatings = feedbackRatings,
                            onRateFeedback = { itemKey, text, rating ->
                                onRateFeedback(row.message, itemKey, text, rating)
                            },
                            momAllowed = momAllowed,
                            momPickStatuses = momPickStatuses,
                            onToggleMomPick = { article ->
                                onToggleMomPick(row.message, article)
                            },
                        )
                    }
                }
            }
        }
        FeedScrollbar(listState)
        AnimatedVisibility(
            visible = saveEnabled && listState.canScrollForward,
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 16.dp),
        ) {
            FilledTonalIconButton(
                onClick = { scope.launch { listState.animateScrollToItem(rows.lastIndex.coerceAtLeast(0)) } },
            ) {
                Icon(Icons.Filled.KeyboardArrowDown, contentDescription = "להודעה האחרונה")
            }
        }
    }
    zoom?.let { (alt, url) ->
        ZoomableImageDialog(url = url, alt = alt, onDismiss = { zoom = null })
    }
    table?.let { FullscreenTable(table = it, onDismiss = { table = null }) }
}

@Composable
private fun MessageBubble(
    message: ChatMessage,
    highlight: Boolean,
    onImage: (String, String) -> Unit,
    onTable: (Block.Table) -> Unit,
    onSaveSnippet: (String) -> Unit,
    playingVideo: String?,
    onPlayVideo: (String) -> Unit,
    videoPlayers: InlinePlayers,
    fullscreenKey: String?,
    onFullscreen: (String, ExoPlayer) -> Unit,
    onRequestDelete: (() -> Unit)? = null,
    readLaterMarked: Boolean = false,
    onToggleReadLater: () -> Unit = {},
    bookmarked: Boolean = false,
    onBookmark: () -> Unit = {},
    onSaveImage: (String, String) -> Unit = { _, _ -> },
    onSaveVideo: (String) -> Unit = {},
    selectedItemStart: Int? = null,
    selectionActive: Boolean = false,
    onSelectItem: (Int) -> Unit = {},
    onMessageTapped: () -> Unit = {},
    onClearItemSelection: () -> Unit = {},
    feedbackRatings: Map<String, String> = emptyMap(),
    onRateFeedback: (String, String, FeedbackRating) -> Unit = { _, _, _ -> },
    momAllowed: Boolean = false,
    momPickStatuses: Map<String, String> = emptyMap(),
    onToggleMomPick: (MomArticle) -> Unit = {},
) {
    val context = LocalContext.current
    val background by animateColorAsState(
        if (highlight) MaterialTheme.colorScheme.primary.copy(alpha = 0.16f) else Color.Transparent,
        animationSpec = tween(400),
        label = "highlight",
    )
    val extendedBody = message.extendedBody?.takeIf { it.isNotBlank() }
    var extendedOpen by rememberSaveable(message.id + ":ext") { mutableStateOf(false) }
    val visibleContent = remember(message.content) { stripVideoMarkers(message.content) }
    val plain = remember(visibleContent, message.images) { messagePlainText(message.copy(content = visibleContent)) }
    val segments = remember(message.content, message.videos.size, message.images.size) {
        splitByVideoMarkers(message.content, message.videos.size, message.images.size)
    }
    val usedImageIndexes = segments.flatMap { segment ->
        when (segment) {
            is VideoSegment.Image -> listOf(segment.index)
            is VideoSegment.Video -> listOfNotNull(segment.posterImageIndex)
            is VideoSegment.Text -> emptyList()
        }
    }.toSet()
    val selectionState = rememberSelectionState()
    val inlineImages = remember(message.content) {
        parseMarkdown(message.content).filterIsInstance<Block.Image>().map { it.url }.toSet()
    }
    val feedbackLayout = remember(message.id, message.content, message.extendedBody, message.images) {
        messageFeedbackLayout(message)
    }
    val perItemFeedback = feedbackLayout.kind == FeedbackLayoutKind.PerItem
    // «לאמא» picks: Gal + koreh only. In a bullet digest the per-bullet rows
    // inside MarkdownBlocks replace both the source-section thumbs and the
    // whole-message thumbs; a single-article message gets its pill in the
    // bottom row next to the whole-message thumbs.
    val momEnabled = momAllowed && message.botId == KOREH_BOT_ID
    val momLayout = remember(message.id, message.content, message.extendedBody, momEnabled) {
        if (!momEnabled) null else momArticleLayoutForMessage(message)
    }
    val momBulletDigest = momLayout?.kind == MomArticleLayoutKind.BulletDigest
    // Per-article rows are mapped from the whole-message layout onto the
    // text segments, never decided per segment: an article alone in its
    // segment after an image/video marker still gets its row, below its
    // :::details expansion when that comes after the marker, and
    // bullet_<n> / item_<index> keys stay continuous with no duplicates.
    // In a bullet digest the per-bullet rows replace the source-section
    // feedback rows entirely.
    val segmentArticleRows = remember(message.content, segments, momLayout) {
        if (momLayout == null) {
            emptyList()
        } else {
            articleRowsForSegments(message.content, segments, momLayout)
        }
    }
    val segmentFeedbackRows = remember(
        message.content,
        segments,
        feedbackLayout,
        momLayout,
        momBulletDigest,
    ) {
        if (momBulletDigest) {
            emptyList()
        } else {
            feedbackRowsForSegments(
                message.content,
                segments,
                feedbackLayout,
                momLayout,
            )
        }
    }
    // «העתק פוסט» (tap) / share (long press) of an article row, a feedback
    // row and the whole-message bottom row (1.0.22). Per-article media is
    // the same assignment a «לאמא» pick stores.
    val copyScope = rememberCoroutineScope()
    fun copyArticlePost(article: MomArticle, share: Boolean) {
        copyOrSharePost(
            context,
            postCopyPlan(
                postCopyArticleText(message, article),
                postCopyMediaForArticle(message, article),
            ),
            copyScope,
            share,
        )
    }
    fun copyFeedbackPost(item: DigestFeedbackItem, share: Boolean) {
        copyOrSharePost(
            context,
            postCopyPlan(
                postCopyFeedbackText(message, item),
                postCopyMediaForFeedbackItem(message, item, feedbackLayout.items),
            ),
            copyScope,
            share,
        )
    }
    fun copyWholePost(share: Boolean) {
        copyOrSharePost(
            context,
            postCopyPlan(
                postCopyWholeMessageText(message),
                postCopyMediaForWholeMessage(message),
            ),
            copyScope,
            share,
        )
    }
    // No long-press handler on the message: a long press must not open the delete
    // dialog. Deletion is only through the trash icon at the end of the message;
    // a long press on text selects a news item or starts manual text selection.
    Column(
        Modifier
            .fillMaxWidth()
            .background(background)
            .then(
                // While an item in another message is selected, a tap anywhere
                // on this message clears that selection. Intercepted on the
                // Initial pass so SelectionContainer cannot swallow the tap or
                // open native handles; scrolls and the 3-second item-select
                // press are not taps and pass through untouched.
                if (shouldClearSelectionOnMessageTap(selectionActive, selectedItemStart)) {
                    Modifier.pointerInput(message.id, selectionActive, selectedItemStart) {
                        detectSelectionClearTap(onMessageTapped)
                    }
                } else {
                    Modifier
                },
            ),
    ) {
        HorizontalDivider(
            thickness = 4.dp,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f),
        )
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 8.dp).padding(top = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(
                onClick = onToggleReadLater,
                modifier = Modifier
                    .size(48.dp)
                    .then(
                        if (readLaterMarked) {
                            Modifier
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primaryContainer)
                        } else {
                            Modifier
                        },
                    ),
            ) {
                Icon(
                    imageVector = if (readLaterMarked) {
                        Icons.Filled.Schedule
                    } else {
                        Icons.Outlined.Schedule
                    },
                    contentDescription = if (readLaterMarked) {
                        "הסר מקריאה מאוחרת"
                    } else {
                        "קריאה מאוחרת"
                    },
                    tint = if (readLaterMarked) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    modifier = Modifier.size(26.dp),
                )
            }
            Text(
                formatBroadcastStamp(message.displayAt()),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            val count = message.partCount
            val index = message.partIndex
            if (count != null && count > 1 && index != null) {
                Spacer(Modifier.width(8.dp))
                Text(
                    "חלק $index/$count",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                )
            }
            Spacer(Modifier.weight(1f))
            IconButton(
                onClick = onBookmark,
                modifier = Modifier.size(40.dp),
            ) {
                Icon(
                    imageVector = if (bookmarked) Icons.Filled.Bookmark else Icons.Outlined.BookmarkBorder,
                    contentDescription = if (bookmarked) "שמור בשמורים" else "שמור לשמורים",
                )
            }
        }
        message.weather?.let { weather ->
            WeatherCardView(
                weather,
                Modifier.padding(horizontal = 16.dp).padding(top = 8.dp),
            )
        }
        SelectionContainer(
            state = selectionState,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp).appendTextContextMenuComponents {
                separator()
                item(key = CopyAllKey, label = "העתק הכל") {
                    copyPlainText(context, plain)
                    close()
                }
                item(key = SaveSnippetKey, label = "שמור") {
                    val snippet = selectionSnippet(visibleContent, selectionState.selectedTexts.map { it.text })
                    if (snippet.isNotBlank()) onSaveSnippet(snippet)
                    close()
                }
                item(key = SendToBotKey, label = "שלח לבוט") {
                    val selected = selectionState.selectedTexts.joinToString("\n") { it.text }.trim()
                    if (selected.isNotBlank()) {
                        sendSelectionToGrokBot(context, message.botId, message.botName, selected)
                    }
                    close()
                }
            },
        ) {
            Column {
                segments.forEachIndexed { segmentIndex, segment ->
                    when (segment) {
                        is VideoSegment.Text -> if (segment.markdown.isNotBlank()) {
                            MarkdownBlocks(
                                markdown = segment.markdown,
                                onImage = onImage,
                                onTable = onTable,
                                onSaveImage = { url, alt -> onSaveImage(url, alt) },
                                onSaveSnippet = onSaveSnippet,
                                messageId = message.id,
                                selectedItemStart = selectedItemStart,
                                selectionActive = selectionActive,
                                onSelectItem = onSelectItem,
                                onClearItemSelection = onClearItemSelection,
                                itemFeedbackEnabled = perItemFeedback,
                                feedbackRatings = feedbackRatings,
                                onRateItem = onRateFeedback,
                                momPickStatuses = momPickStatuses,
                                onToggleMomPick = onToggleMomPick,
                                momRows = segmentArticleRows.filter {
                                    it.segmentIndex == segmentIndex
                                },
                                feedbackRows = segmentFeedbackRows.filter {
                                    it.segmentIndex == segmentIndex
                                },
                                wholeMessageRows = true,
                                onCopyArticlePost = { article ->
                                    copyArticlePost(article, share = false)
                                },
                                onShareArticlePost = { article ->
                                    copyArticlePost(article, share = true)
                                },
                                onCopyFeedbackPost = { item ->
                                    copyFeedbackPost(item, share = false)
                                },
                                onShareFeedbackPost = { item ->
                                    copyFeedbackPost(item, share = true)
                                },
                            )
                        }
                        is VideoSegment.Video -> {
                            val clip = message.videos.getOrNull(segment.index) ?: return@forEachIndexed
                            val poster = segment.posterImageIndex?.let { message.images.getOrNull(it) }
                            if (isDirectVideo(clip.url)) {
                                val playback = if (poster != null && poster.url.isNotBlank() && clip.thumbUrl.isBlank()) {
                                    clip.copy(thumbUrl = poster.url)
                                } else {
                                    clip
                                }
                                val playbackKey = "${message.id}:${segment.index}"
                                InlineVideo(
                                    video = playback,
                                    playbackKey = playbackKey,
                                    activeKey = playingVideo,
                                    onActivate = onPlayVideo,
                                    players = videoPlayers,
                                    fullscreen = fullscreenKey == playbackKey,
                                    onFullscreen = onFullscreen,
                                    onSave = { onSaveVideo(clip.url) },
                                )
                            } else {
                                // The poster is shown as a separate image only when it was
                                // not used as the preview thumbnail inside the video card.
                                if (poster != null && poster.url.isNotBlank() && clip.thumbUrl.isNotBlank() && poster.url != clip.thumbUrl) {
                                    ChatImage(
                                        url = poster.url,
                                        alt = poster.alt,
                                        onClick = { onImage(poster.alt, poster.url) },
                                        onSave = { onSaveImage(poster.url, poster.alt) },
                                    )
                                }
                                val link = clip.pageUrl.ifBlank { clip.url }
                                val previewThumb = clip.thumbUrl.ifBlank { poster?.url.orEmpty() }
                                if (link.isNotBlank()) {
                                    VideoPreview(
                                        url = link,
                                        thumbUrl = previewThumb,
                                        onSave = if (isDirectVideo(link)) {
                                            { onSaveVideo(link) }
                                        } else {
                                            null
                                        },
                                        playbackKey = "${message.id}:preview:${segment.index}",
                                        activePlaybackKey = playingVideo,
                                        onActivatePlayback = onPlayVideo,
                                    )
                                }
                            }
                        }
                        is VideoSegment.Image -> {
                            val image = message.images.getOrNull(segment.index) ?: return@forEachIndexed
                            if (image.url.isNotBlank()) {
                                ChatImage(
                                    url = image.url,
                                    alt = image.alt,
                                    onClick = { onImage(image.alt, image.url) },
                                    onSave = { onSaveImage(image.url, image.alt) },
                                )
                            }
                        }
                    }
                }
                message.images.filterIndexed { index, image ->
                    index !in usedImageIndexes && image.url.isNotBlank() && image.url !in inlineImages
                }.forEach { image ->
                    ChatImage(
                        url = image.url,
                        alt = image.alt,
                        onClick = { onImage(image.alt, image.url) },
                        onSave = { onSaveImage(image.url, image.alt) },
                    )
                }
            }
        }
        val legacy = message.videoUrl
        if (
            !legacy.isNullOrBlank() &&
            !isDirectVideo(legacy) &&
            message.videos.none { it.url == legacy || it.pageUrl == legacy }
        ) {
            VideoPreview(
                url = legacy,
                onSave = if (isDirectVideo(legacy)) {
                    { onSaveVideo(legacy) }
                } else {
                    null
                },
                playbackKey = "${message.id}:preview:legacy",
                activePlaybackKey = playingVideo,
                onActivatePlayback = onPlayVideo,
            )
        }
        if (extendedBody != null) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                IconButton(onClick = { extendedOpen = !extendedOpen }) {
                    Icon(
                        if (extendedOpen) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                        contentDescription = if (extendedOpen) "כווץ" else "הרחב",
                    )
                }
            }
            if (extendedOpen) {
                MarkdownBlocks(
                    markdown = extendedBody,
                    onImage = onImage,
                    onTable = onTable,
                    onSaveImage = { url, alt -> onSaveImage(url, alt) },
                    onSaveSnippet = onSaveSnippet,
                    messageId = message.id,
                    selectedItemStart = selectedItemStart,
                    selectionActive = selectionActive,
                    onSelectItem = onSelectItem,
                    onClearItemSelection = onClearItemSelection,
                    itemFeedbackEnabled = markdownFeedbackLayoutSafe(extendedBody),
                    feedbackRatings = feedbackRatings,
                    onRateItem = onRateFeedback,
                    onCopyFeedbackPost = { item ->
                        copyOrSharePost(
                            context,
                            postCopyPlan(
                                postCopyFeedbackText(
                                    message.copy(content = extendedBody),
                                    item,
                                ),
                                emptyList(),
                            ),
                            copyScope,
                            share = false,
                        )
                    },
                    onShareFeedbackPost = { item ->
                        copyOrSharePost(
                            context,
                            postCopyPlan(
                                postCopyFeedbackText(
                                    message.copy(content = extendedBody),
                                    item,
                                ),
                                emptyList(),
                            ),
                            copyScope,
                            share = true,
                        )
                    },
                )
            }
        }
        if (onRequestDelete != null || (!perItemFeedback && !momBulletDigest)) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // «העתק פוסט» at the physical right end of the 👍👎 row: in
                // RTL the first child lands at the right edge, and the
                // weighted spacer after it keeps trash/«לאמא»/thumbs at the
                // physical left exactly as before (1.0.22).
                if (!perItemFeedback && !momBulletDigest) {
                    CopyPostButton(
                        onCopyPost = { copyWholePost(share = false) },
                        onSharePost = { copyWholePost(share = true) },
                    )
                }
                Spacer(Modifier.weight(1f))
                if (onRequestDelete != null) {
                    IconButton(
                        onClick = onRequestDelete,
                        modifier = Modifier.size(48.dp),
                    ) {
                        Icon(
                            Icons.Outlined.Delete,
                            contentDescription = "מחק הודעה",
                            modifier = Modifier.size(28.dp),
                        )
                    }
                }
                // Below the message, at the physical left edge (End in RTL),
                // next to the trash icon. A single-article koreh message
                // gets its «לאמא» pill about 56dp right of the thumbs (first
                // in the RTL row, so it lands right of them).
                val wholeMomArticle = momLayout
                    ?.takeIf { it.kind == MomArticleLayoutKind.WholeMessage }
                    ?.articles?.firstOrNull()
                if (wholeMomArticle != null) {
                    MomPickButton(
                        status = momPickStatuses[
                            momPickMapKey(message.id, wholeMomArticle.itemKey),
                        ],
                        onClick = { onToggleMomPick(wholeMomArticle) },
                    )
                    Spacer(Modifier.width(MomPickGap))
                }
                if (!perItemFeedback && !momBulletDigest) {
                    FeedbackButtons(
                        rating = feedbackRatings[feedbackMapKey(message.id, FEEDBACK_ITEM_KEY_MESSAGE)],
                        onRate = { rating ->
                            onRateFeedback(
                                FEEDBACK_ITEM_KEY_MESSAGE,
                                feedbackLayout.wholeMessageText,
                                rating,
                            )
                        },
                    )
                }
            }
        }
    }
}

private fun markdownFeedbackLayoutSafe(markdown: String): Boolean =
    markdownFeedbackLayout(markdown).kind == FeedbackLayoutKind.PerItem
