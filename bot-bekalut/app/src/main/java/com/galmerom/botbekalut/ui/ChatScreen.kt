@file:OptIn(kotlinx.coroutines.FlowPreview::class)

package com.galmerom.botbekalut.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.contextmenu.builder.item
import androidx.compose.foundation.text.contextmenu.modifier.appendTextContextMenuComponents
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.text.selection.rememberSelectionState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.History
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
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.media3.exoplayer.ExoPlayer
import com.galmerom.botbekalut.data.CrashReporter
import com.galmerom.botbekalut.ScrollCommand
import com.galmerom.botbekalut.UiState
import com.galmerom.botbekalut.domain.Block
import com.galmerom.botbekalut.domain.BotButton
import com.galmerom.botbekalut.domain.ChatMessage
import com.galmerom.botbekalut.domain.DigestFeedbackItem
import com.galmerom.botbekalut.domain.EmptyFeedAction
import com.galmerom.botbekalut.domain.READ_LATER_EXPIRY_MS
import com.galmerom.botbekalut.domain.activeReadLaterCount
import com.galmerom.botbekalut.domain.emptyFeedAction
import com.galmerom.botbekalut.domain.isReadLaterExpired
import com.galmerom.botbekalut.domain.ChatRow
import com.galmerom.botbekalut.domain.FEEDBACK_ITEM_KEY_MESSAGE
import com.galmerom.botbekalut.domain.FeedbackLayoutKind
import com.galmerom.botbekalut.domain.FeedbackRating
import com.galmerom.botbekalut.domain.NewsItemSelection
import com.galmerom.botbekalut.domain.MomArticle
import com.galmerom.botbekalut.domain.MomArticleLayoutKind
import com.galmerom.botbekalut.domain.articleRowsForSegments
import com.galmerom.botbekalut.domain.consecutiveImageSegmentGroups
import com.galmerom.botbekalut.domain.extendedBodyStartsOpen
import com.galmerom.botbekalut.domain.stripExpandedOpenMarkers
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
import com.galmerom.botbekalut.domain.formatBroadcastStamp
import com.galmerom.botbekalut.domain.highlightsFor
import com.galmerom.botbekalut.domain.isHighlighted
import com.galmerom.botbekalut.domain.shareCardForMessage
import com.galmerom.botbekalut.domain.shareCardContent
import com.galmerom.botbekalut.domain.parseMarkdown
import com.galmerom.botbekalut.domain.VideoSegment
import com.galmerom.botbekalut.domain.displayAt
import com.galmerom.botbekalut.domain.isDirectVideo
import com.galmerom.botbekalut.domain.isReleased
import com.galmerom.botbekalut.domain.splitByVideoMarkers
import com.galmerom.botbekalut.domain.stripVideoMarkers
import com.galmerom.botbekalut.displayedFeed
import com.galmerom.botbekalut.domain.displayedBotButtons
import com.galmerom.botbekalut.domain.displayedBotMessages
import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.runtime.rememberUpdatedState
import com.galmerom.botbekalut.domain.fallbackColor
import com.galmerom.botbekalut.domain.parseHexColor
import com.galmerom.botbekalut.domain.youtubeVideoId
import com.galmerom.botbekalut.share.sendSelectionToGrokBot
import com.galmerom.botbekalut.ui.theme.rgbColor
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import java.time.ZonedDateTime
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

/** Feed background behind the white message cards (1.1.0). */
private val FeedBackground = Color(0xFFF4F6F9)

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
private data object MarkerKey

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
    onToggleMomPick: (ChatMessage, MomArticle, Boolean) -> Unit = { _, _, _ -> },
    scrollResyncNonce: Long = 0L,
    onScrollResync: (ScrollResyncTrigger) -> Unit = {},
    onOpenSearch: () -> Unit = {},
    /**
     * Pull one bot's messages from the database («משוך הודעות» on an empty
     * feed). Null falls back to [onPullAllFromDatabase].
     */
    onPullBotMessages: ((String) -> Unit)? = null,
    /**
     * Undo callbacks for the delete / «נקה» snackbar (1.1.0). While null no
     * undo snackbar is shown; the ViewModel wiring owns the restore.
     */
    onUndoDeleteMessage: ((String) -> Unit)? = null,
    onUndoClear: ((String) -> Unit)? = null,
    onSelectBot: (String) -> Unit = onBotSettled,
    onOpenReadLater: () -> Unit = {},
) {
    val undoSnackbar = remember { SnackbarHostState() }
    val undoScope = rememberCoroutineScope()
    fun showUndoSnackbar(message: String, onUndo: () -> Unit) {
        undoScope.launch {
            val dismissJob = launch {
                delay(3_000)
                undoSnackbar.currentSnackbarData?.dismiss()
            }
            val result = undoSnackbar.showSnackbar(
                message = message,
                actionLabel = "ביטול",
                duration = SnackbarDuration.Short,
            )
            dismissJob.cancel()
            if (result == SnackbarResult.ActionPerformed) onUndo()
        }
    }
    val shownMessages = remember(
        state.messages,
        state.settings,
        state.readLater,
        state.feedNow,
        state.pulledOlderMessageIds,
    ) {
        state.displayedFeed()
    }
    val bots = remember(
        shownMessages,
        state.messages,
        state.settings,
        databaseHistoryBotId,
        databaseHistorySessionDeletedIds,
        state.feedNow,
    ) {
        displayedBotButtons(
            displayed = shownMessages,
            allMessages = state.messages,
            settings = state.settings,
            databaseHistoryBotId = databaseHistoryBotId,
            sessionDeletedIds = databaseHistorySessionDeletedIds,
            now = state.feedNow,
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
        Column(Modifier.fillMaxSize().background(FeedBackground)) {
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
                    var emptyFeedNow by remember(state.readLater) {
                        mutableLongStateOf(System.currentTimeMillis())
                    }
                    LaunchedEffect(state.readLater) {
                        while (true) {
                            val now = System.currentTimeMillis()
                            emptyFeedNow = now
                            val nextExpiry = state.readLater.entries
                                .filter { it.markedAt > 0L && !isReadLaterExpired(it, now) }
                                .minOfOrNull { it.markedAt + READ_LATER_EXPIRY_MS }
                                ?: break
                            delay((nextExpiry - now).coerceIn(1L, 30_000L))
                        }
                    }
                    val readLaterCount = activeReadLaterCount(state.readLater, emptyFeedNow)
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.padding(24.dp),
                    ) {
                        when (emptyFeedAction(readLaterCount)) {
                            EmptyFeedAction.OpenReadLater -> {
                                Text(
                                    "אין הודעות חדשות",
                                    style = MaterialTheme.typography.titleLarge,
                                    textAlign = TextAlign.Center,
                                )
                                Spacer(Modifier.height(16.dp))
                                Button(
                                    onClick = onOpenReadLater,
                                    contentPadding = PaddingValues(horizontal = 28.dp, vertical = 14.dp),
                                ) {
                                    Text(
                                        "קריאה מאוחרת ($readLaterCount)",
                                        style = MaterialTheme.typography.titleMedium,
                                        maxLines = 1,
                                        softWrap = false,
                                    )
                                }
                            }
                            EmptyFeedAction.PullMessages -> {
                                Text(
                                    "אין הודעות ב-24 השעות האחרונות",
                                    style = MaterialTheme.typography.titleLarge,
                                    textAlign = TextAlign.Center,
                                )
                                Spacer(Modifier.height(16.dp))
                                Button(
                                    onClick = onPullAllFromDatabase,
                                    contentPadding = PaddingValues(horizontal = 28.dp, vertical = 14.dp),
                                ) {
                                    Text(
                                        "משוך הודעות",
                                        style = MaterialTheme.typography.titleMedium,
                                        maxLines = 1,
                                        softWrap = false,
                                    )
                                }
                            }
                        }
                    }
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
    val latestActiveId by rememberUpdatedState(activeId)
    var userSwiped by remember { mutableStateOf(false) }
    LaunchedEffect(pagerState) {
        pagerState.interactionSource.interactions.collect { interaction ->
            if (interaction is DragInteraction.Start) userSwiped = true
        }
    }
    LaunchedEffect(pagerState.settledPage, bots.joinToString { it.id }) {
        val settled = bots.getOrNull(pagerState.settledPage) ?: return@LaunchedEffect
        when {
            settled.id == latestActiveId -> {
                userSwiped = false
                onBotSettled(settled.id)
            }
            userSwiped -> {
                userSwiped = false
                onSelectBot(settled.id)
            }
            else -> {
                // The pager still shows the previous page after an automatic switch.
                val index = bots.indexOfFirst { it.id == latestActiveId }
                if (index >= 0) pagerState.scrollToPage(index) else onBotSettled(settled.id)
            }
        }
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
    Box(Modifier.fillMaxSize()) {
    Column(
        Modifier
            .fillMaxSize()
            .background(FeedBackground)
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
                    userSwiped = false
                    onSelectBot(id)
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
                if (databaseHistoryBotId != activeId) {
                    // In full-history mode the orange banner below carries
                    // the «חזרה לאחרונות» button instead of this row.
                    TextButton(
                        onClick = {
                            onClear(activeId)
                            onUndoClear?.let { undo ->
                                showUndoSnackbar("ההודעות נוקו") { undo(activeId) }
                            }
                        },
                        // Compact vertically (A104-1); still grows with font.
                        modifier = Modifier.heightIn(min = 36.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 2.dp),
                    ) {
                        Text(
                            "נקה",
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                    TextButton(
                        onClick = onPullAllFromDatabase,
                        modifier = Modifier.heightIn(min = 36.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 2.dp),
                    ) {
                        Text(
                            "משוך הכל",
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            softWrap = false,
                        )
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
        if (databaseHistoryBotId != null && databaseHistoryBotId == activeId) {
            val historyBotName = bots.firstOrNull { it.id == databaseHistoryBotId }?.name
                ?: databaseHistoryBotId
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 6.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color(0xFFFFF3E0))
                    .border(1.dp, Color(0xFFFFB74D), RoundedCornerShape(16.dp))
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    Icons.Filled.History,
                    contentDescription = null,
                    tint = Color(0xFFE65100),
                    modifier = Modifier.size(28.dp),
                )
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        "כל ההודעות של $historyBotName",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFFBF360C),
                    )
                    Text(
                        "כולל הודעות ישנות מ־24 השעות האחרונות",
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color(0xFF6D4C41),
                    )
                }
                TextButton(onClick = onExitDatabaseHistory) {
                    Text(
                        "חזרה לאחרונות",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFFE65100),
                        maxLines = 1,
                        softWrap = false,
                    )
                }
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
                key = { page -> bots.getOrNull(page)?.id ?: page },
            ) { page ->
                val bot = bots[page]
                val pageMessages = remember(
                    bot.id,
                    shownMessages,
                    state.messages,
                    databaseHistoryBotId,
                    databaseHistorySessionDeletedIds,
                ) {
                    displayedBotMessages(
                        botId = bot.id,
                        displayed = shownMessages,
                        allMessages = state.messages,
                        databaseHistoryBotId = databaseHistoryBotId,
                        sessionDeletedIds = databaseHistorySessionDeletedIds,
                    )
                }
                val pageIsSettled = pagerState.settledPage == page
                if (pageMessages.isEmpty()) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        if (databaseHistoryLoading && databaseHistoryBotId == bot.id) {
                            CircularProgressIndicator()
                        } else {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier.padding(24.dp),
                            ) {
                                Text(
                                    "אין הודעות ב-24 השעות האחרונות",
                                    style = MaterialTheme.typography.titleLarge,
                                    textAlign = TextAlign.Center,
                                )
                                if (databaseHistoryBotId != bot.id) {
                                    Spacer(Modifier.height(16.dp))
                                    Button(
                                        onClick = {
                                            val pull = onPullBotMessages
                                            if (pull != null) pull(bot.id)
                                            else onPullAllFromDatabase()
                                        },
                                        contentPadding = PaddingValues(
                                            horizontal = 28.dp,
                                            vertical = 14.dp,
                                        ),
                                    ) {
                                        Text(
                                            "משוך הודעות",
                                            style = MaterialTheme.typography.titleMedium,
                                            maxLines = 1,
                                            softWrap = false,
                                        )
                                    }
                                }
                            }
                        }
                    }
                } else BotMessageList(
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
    SnackbarHost(
        hostState = undoSnackbar,
        modifier = Modifier
            .align(Alignment.BottomCenter)
            .padding(horizontal = 16.dp, vertical = 72.dp),
    ) { data ->
        Snackbar(
            snackbarData = data,
            shape = RoundedCornerShape(12.dp),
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
            title = "מחיקת הודעה",
            text = "למחוק את ההודעה מהטלפון? (תישאר במסד הנתונים)",
            confirmLabel = "מחיקה",
            dismissLabel = "ביטול",
            onConfirm = {
                val before = displayedBotMessages(
                    botId = message.botId,
                    displayed = shownMessages,
                    allMessages = state.messages,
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
                onUndoDeleteMessage?.let { undo ->
                    showUndoSnackbar("ההודעה נמחקה") { undo(message.id) }
                }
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
    // No statusBarsPadding here (A104-1): Scaffold in BotBekalutApp already
    // applies system-bar padding, so the feed starts higher and content
    // still sits below the status bar without overlapping it.
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp, vertical = 2.dp),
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
    Button(
        onClick = onClick,
        colors = ButtonDefaults.buttonColors(containerColor = color, contentColor = Color.White),
        contentPadding = PaddingValues(horizontal = (16 * scale).dp, vertical = (8 * scale).dp),
        shape = CircleShape,
        border = border,
        modifier = modifier,
    ) {
        Text(
            bot.name,
            fontWeight = FontWeight.Medium,
            style = MaterialTheme.typography.titleMedium.copy(
                fontSize = MaterialTheme.typography.titleMedium.fontSize * scale,
            ),
            maxLines = 1,
            softWrap = false,
        )
        // Unread count inside the button, e.g. «אילן ③»; no badge at 0.
        if (bot.unreadCount > 0) {
            Spacer(Modifier.width(6.dp))
            Surface(
                color = Color.White,
                contentColor = color,
                shape = CircleShape,
            ) {
                Text(
                    bot.unreadCount.toString(),
                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 1.dp),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    softWrap = false,
                )
            }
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
    onToggleMomPick: (ChatMessage, MomArticle, Boolean) -> Unit = { _, _, _ -> },
    scrollResyncNonce: Long = 0L,
    /** «קריאה מאוחרת» markedAt by message id; header shown above those cards (B2). */
    readLaterMarkedAt: Map<String, Long> = emptyMap(),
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
    var zoom by remember {
        mutableStateOf<Triple<ChatMessage, List<Pair<String, String>>, Int>?>(null)
    }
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
            contentPadding = PaddingValues(top = 8.dp, bottom = 88.dp),
        ) {
            rows.forEachIndexed { rowIndex, row ->
                when (row) {
                    is ChatRow.Day -> item(key = "day-${row.key}") {
                        // Centered light grey pill, e.g. «היום · 28.12».
                        Box(
                            Modifier.fillMaxWidth().padding(vertical = 8.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Surface(
                                color = Color(0xFFE8ECF1),
                                contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                shape = CircleShape,
                            ) {
                                Text(
                                    row.label,
                                    modifier = Modifier.padding(
                                        horizontal = 14.dp,
                                        vertical = 4.dp,
                                    ),
                                    textAlign = TextAlign.Center,
                                    style = MaterialTheme.typography.labelLarge,
                                    maxLines = 1,
                                    softWrap = false,
                                )
                            }
                        }
                    }
                    is ChatRow.Routine -> stickyHeader(key = row.key) {
                        Text(
                            row.title,
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(FeedBackground)
                                .padding(horizontal = 20.dp, vertical = 8.dp),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                    is ChatRow.Message -> item(key = row.message.id) {
                      Column {
                        readLaterMarkedAt[row.message.id]?.let { markedAt ->
                            ReadLaterEntryHeader(
                                botId = row.message.botId,
                                name = row.message.botName,
                                colorHex = row.message.botColor,
                                markedAt = markedAt,
                                modifier = Modifier.padding(horizontal = 12.dp),
                            )
                        }
                        MessageBubble(
                            message = row.message,
                            highlight = highlightId == row.message.id,
                            onImage = { images, index -> zoom = Triple(row.message, images, index) },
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
                            onToggleMomPick = { article, expanded ->
                                onToggleMomPick(row.message, article, expanded)
                            },
                        )
                      }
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
    zoom?.let { (message, images, index) ->
        val current = images.getOrElse(index) { "" to "" }
        ZoomableImageDialog(
            url = current.second,
            alt = current.first,
            images = images,
            initialIndex = index,
            onDismiss = { zoom = null },
            onSave = { url, alt -> onSaveImage(message, url, alt) },
        )
    }
    table?.let { FullscreenTable(table = it, onDismiss = { table = null }) }
}

@Composable
private fun MessageBubble(
    message: ChatMessage,
    highlight: Boolean,
    onImage: (List<Pair<String, String>>, Int) -> Unit,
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
    onToggleMomPick: (MomArticle, Boolean) -> Unit = { _, _ -> },
) {
    val context = LocalContext.current
    val botColor = remember(message.botColor, message.botId) {
        rgbColor(parseHexColor(message.botColor) ?: fallbackColor(message.botId))
    }
    val background by animateColorAsState(
        if (highlight) Color(0xFFDCEBFA) else Color.White,
        animationSpec = tween(400),
        label = "highlight",
    )
    val extendedBody = message.extendedBody?.takeIf { it.isNotBlank() }
    // «לאמא, פתוח» delivery starts open; closing works, and a reload
    // shows it open again (R161-22), so this is not saveable state.
    var extendedOpen by remember(message.id, message.content, extendedBody) {
        mutableStateOf(extendedBodyStartsOpen(message.content, extendedBody))
    }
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
    val annotations = LocalAnnotations.current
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
    val imageGroups = remember(segments) { consecutiveImageSegmentGroups(segments) }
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
    fun shareArticleImage(text: String) {
        shareCardAsImage(
            context,
            shareCardContent(
                botName = message.botName,
                botColorHex = message.botColor,
                title = "",
                bodyText = text,
                highlights = annotations.state.highlightsFor(message.id)
                    .map { it.text }
                    .filter { it in text },
                dateLabel = formatBroadcastStamp(message.displayAt()),
            ),
            copyScope,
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
            .padding(horizontal = 12.dp, vertical = 5.dp)
            .shadow(1.dp, RoundedCornerShape(16.dp))
            .clip(RoundedCornerShape(16.dp))
            .background(background)
            .border(1.dp, Color(0xFFE3E8EF), RoundedCornerShape(16.dp))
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
        // Top row: the time alone on the right; on the left the small
        // «אחר כך» pill next to the bookmark. FlowRow so a huge font wraps
        // the whole left group instead of clipping a label.
        FlowRow(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp).padding(top = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                formatBroadcastStamp(message.displayAt()),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier.padding(vertical = 10.dp),
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    color = if (readLaterMarked) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        Color(0xFFEEF2F7)
                    },
                    contentColor = if (readLaterMarked) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    shape = CircleShape,
                    border = BorderStroke(1.dp, Color(0xFFDCE3EC)),
                    modifier = Modifier
                        .semantics {
                            contentDescription = if (readLaterMarked) {
                                "הסר מקריאה מאוחרת"
                            } else {
                                "קריאה מאוחרת"
                            }
                        }
                        .clickable(onClick = onToggleReadLater),
                ) {
                    Row(
                        Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = if (readLaterMarked) {
                                Icons.Filled.Schedule
                            } else {
                                Icons.Outlined.Schedule
                            },
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(5.dp))
                        Text(
                            if (readLaterMarked) "✓ אחר כך" else "אחר כך",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                }
                IconButton(
                    onClick = onBookmark,
                    modifier = Modifier.size(40.dp),
                ) {
                    Icon(
                        imageVector = if (bookmarked) {
                            Icons.Filled.Bookmark
                        } else {
                            Icons.Outlined.BookmarkBorder
                        },
                        contentDescription = if (bookmarked) "שמור בשמורים" else "שמור לשמורים",
                    )
                }
            }
        }
        val partCount = message.partCount
        val partIndex = message.partIndex
        if (partCount != null && partCount > 1 && partIndex != null) {
            // «חלק 1 מתוך 3» pill with progress dots.
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(top = 6.dp),
            ) {
                Surface(
                    color = Color(0xFFE8EEF5),
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    shape = CircleShape,
                ) {
                    Row(
                        Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            "חלק $partIndex מתוך $partCount",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            softWrap = false,
                        )
                        Spacer(Modifier.width(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            repeat(partCount) { dot ->
                                Box(
                                    Modifier
                                        .size(7.dp)
                                        .clip(CircleShape)
                                        .background(
                                            if (dot == partIndex - 1) {
                                                botColor
                                            } else {
                                                Color(0xFFC4CFDB)
                                            },
                                        ),
                                )
                            }
                        }
                    }
                }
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
                item(
                    key = MarkerKey,
                    label = if (
                        annotations.state.isHighlighted(
                            message.id,
                            selectionState.selectedTexts.joinToString("\n") { it.text }.trim(),
                        )
                    ) {
                        "הסר מרקר"
                    } else {
                        "סמן במרקר"
                    },
                ) {
                    val selected = selectionState.selectedTexts.joinToString("\n") { it.text }.trim()
                    if (selected.isNotBlank()) {
                        annotations.onToggleHighlight(message.id, selected)
                    }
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
                                onShareArticleImage = { article ->
                                    shareArticleImage(
                                        postCopyArticleText(message, article),
                                    )
                                },
                                onShareFeedbackImage = { item ->
                                    shareArticleImage(
                                        postCopyFeedbackText(message, item),
                                    )
                                },
                                expansionAccentColor = botColor,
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
                                if (poster != null && poster.url.isNotBlank() && clip.thumbUrl.isNotBlank() && poster.url != clip.thumbUrl &&
                                    youtubeVideoId(clip.pageUrl.ifBlank { clip.url }) == null
                                ) {
                                    ChatImage(
                                        url = poster.url,
                                        alt = poster.alt,
                                        onClick = { onImage(listOf(poster.alt to poster.url), 0) },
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
                            // Consecutive images of one article form one
                            // carousel (R161-4); a single stays single.
                            val group = imageGroups.firstOrNull {
                                segmentIndex in it
                            }.orEmpty()
                            if (group.size > 1) {
                                if (segmentIndex == group.first()) {
                                    val groupImages = group.mapNotNull { index ->
                                        val imageSegment =
                                            segments[index] as VideoSegment.Image
                                        message.images.getOrNull(imageSegment.index)
                                            ?.takeIf { it.url.isNotBlank() }
                                            ?.let { it.alt to it.url }
                                    }
                                    if (groupImages.size > 1) {
                                        ImageCarouselRow(
                                            images = groupImages,
                                            onImage = onImage,
                                            onSaveImage = onSaveImage,
                                        )
                                    } else {
                                        groupImages.firstOrNull()?.let { (alt, url) ->
                                            ChatImage(
                                                url = url,
                                                alt = alt,
                                                onClick = { onImage(groupImages, 0) },
                                                onSave = { onSaveImage(url, alt) },
                                            )
                                        }
                                    }
                                }
                            } else {
                                val image = message.images.getOrNull(segment.index)
                                if (image != null && image.url.isNotBlank()) {
                                    ChatImage(
                                        url = image.url,
                                        alt = image.alt,
                                        onClick = {
                                            onImage(listOf(image.alt to image.url), 0)
                                        },
                                        onSave = { onSaveImage(image.url, image.alt) },
                                    )
                                }
                            }
                        }
                    }
                    // Feedback row after the article's trailing media
                    // (R161-15): rows deferred past image/video segments
                    // are drawn here, below the media and its controls.
                    if (segment !is VideoSegment.Text) {
                        segmentArticleRows.filter {
                            it.segmentIndex == segmentIndex && it.anchorBlockIndex == -1
                        }.forEach { row ->
                            val article = row.article
                            ArticleActionRow(
                                rating = feedbackRatings[
                                    momPickMapKey(message.id, article.itemKey),
                                ],
                                onRate = { rating ->
                                    onRateFeedback(article.itemKey, article.text, rating)
                                },
                                momStatus = momPickStatuses[
                                    momPickMapKey(message.id, article.itemKey),
                                ],
                                onToggleMomPick = { expanded ->
                                    onToggleMomPick(article, expanded)
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 4.dp, vertical = 2.dp),
                                onCopyPost = { copyArticlePost(article, share = false) },
                                onSharePost = { copyArticlePost(article, share = true) },
                                onShareImage = {
                                    shareArticleImage(postCopyArticleText(message, article))
                                },
                            )
                        }
                        segmentFeedbackRows.filter {
                            it.segmentIndex == segmentIndex && it.anchorBlockIndex == -1
                        }.forEach { row ->
                            val momArticle = row.momArticle
                            ArticleActionRow(
                                rating = feedbackRatings[
                                    feedbackMapKey(message.id, row.item.itemKey),
                                ],
                                onRate = { rating ->
                                    onRateFeedback(row.item.itemKey, row.item.text, rating)
                                },
                                momStatus = momArticle?.let {
                                    momPickStatuses[momPickMapKey(message.id, it.itemKey)]
                                },
                                onToggleMomPick = momArticle?.let { article ->
                                    { expanded: Boolean ->
                                        onToggleMomPick(article, expanded)
                                    }
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 4.dp, vertical = 2.dp),
                                onCopyPost = {
                                    if (momArticle != null) {
                                        copyArticlePost(momArticle, share = false)
                                    } else {
                                        copyFeedbackPost(row.item, share = false)
                                    }
                                },
                                onSharePost = {
                                    if (momArticle != null) {
                                        copyArticlePost(momArticle, share = true)
                                    } else {
                                        copyFeedbackPost(row.item, share = true)
                                    }
                                },
                                onShareImage = {
                                    shareArticleImage(
                                        if (momArticle != null) {
                                            postCopyArticleText(message, momArticle)
                                        } else {
                                            postCopyFeedbackText(message, row.item)
                                        },
                                    )
                                },
                            )
                        }
                    }
                }
                val trailingImages = message.images.filterIndexed { index, image ->
                    index !in usedImageIndexes && image.url.isNotBlank() && image.url !in inlineImages
                }
                if (trailingImages.size > 1) {
                    ImageCarouselRow(
                        images = trailingImages.map { it.alt to it.url },
                        onImage = onImage,
                        onSaveImage = onSaveImage,
                    )
                } else {
                trailingImages.forEach { image ->
                    ChatImage(
                        url = image.url,
                        alt = image.alt,
                        onClick = { onImage(listOf(image.alt to image.url), 0) },
                        onSave = { onSaveImage(image.url, image.alt) },
                    )
                }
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
            if (extendedOpen) {
                ExpansionBox(
                    accentColor = botColor,
                    modifier = Modifier.padding(horizontal = 16.dp).padding(top = 8.dp),
                ) {
                    MarkdownBlocks(
                        markdown = stripExpandedOpenMarkers(extendedBody),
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
                        onShareFeedbackImage = { item ->
                            shareArticleImage(
                                postCopyFeedbackText(
                                    message.copy(content = extendedBody),
                                    item,
                                ),
                            )
                        },
                        expansionAccentColor = botColor,
                    )
                }
            }
            ExpansionPill(open = extendedOpen, onClick = { extendedOpen = !extendedOpen })
        }
        if (onRequestDelete != null || (!perItemFeedback && !momBulletDigest)) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp)
                    .padding(top = 4.dp, bottom = 10.dp),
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
                    // Visible «שיתוף» (A104-2) + «שתף כתמונה» (R7-2) next
                    // to Copy on every post card (feed + read-later share
                    // this card); long press on Copy still shares too.
                    SharePostButton(onSharePost = { copyWholePost(share = true) })
                    ShareImageButton(
                        onShareImage = {
                            shareCardAsImage(
                                context,
                                shareCardForMessage(
                                    message = message,
                                    highlights = annotations.state
                                        .highlightsFor(message.id)
                                        .map { it.text },
                                    dateLabel = formatBroadcastStamp(message.displayAt()),
                                ),
                                copyScope,
                            )
                        },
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
                        onClick = { onToggleMomPick(wholeMomArticle, false) },
                        onLongPress = { onToggleMomPick(wholeMomArticle, true) },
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
