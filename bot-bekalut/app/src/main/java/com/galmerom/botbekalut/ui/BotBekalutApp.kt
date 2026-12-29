package com.galmerom.botbekalut.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.galmerom.botbekalut.BotBekalutViewModel
import com.galmerom.botbekalut.Gate
import com.galmerom.botbekalut.LaunchArgs
import com.galmerom.botbekalut.domain.FontSizeId
import com.galmerom.botbekalut.domain.LineSpacingId
import com.galmerom.botbekalut.domain.SavedSnippet
import com.galmerom.botbekalut.domain.SearchSource
import com.galmerom.botbekalut.domain.ThemeId
import com.galmerom.botbekalut.domain.isGalEmail
import com.galmerom.botbekalut.ui.theme.BotBekalutTheme
import kotlinx.coroutines.launch

@Composable
fun BotBekalutApp(launch: LaunchArgs) {
    val viewModel: BotBekalutViewModel = viewModel()
    val state by viewModel.state.collectAsStateWithLifecycle()
    val scroll by viewModel.scroll.collectAsStateWithLifecycle()
    val saved by viewModel.saved.collectAsStateWithLifecycle()
    val uiConfig by viewModel.uiConfig.collectAsStateWithLifecycle()
    // Refresh quietly whenever the app comes back to the foreground (no-op until signed in).
    LifecycleEventEffect(Lifecycle.Event.ON_START) {
        viewModel.refresh(userInitiated = false)
        viewModel.refreshUiConfig()
    }
    BotBekalutTheme(
        theme = ThemeId.fromId(state.settings.themeId),
        font = FontSizeId.fromId(state.settings.fontScale),
        lineSpacing = LineSpacingId.fromId(state.settings.lineSpacing),
    ) {
      CompositionLocalProvider(
        LocalUiConfig provides uiConfig,
        LocalAnnotations provides LocalAnnotationsUi(
            state = state.localAnnotations,
            onSetNote = viewModel::setSavedNote,
            onCreateTag = viewModel::createTag,
            onToggleSavedTag = viewModel::toggleSavedTag,
            onRenameTag = viewModel::renameTag,
            onDeleteTag = viewModel::deleteTag,
            onToggleHighlight = viewModel::toggleHighlight,
        ),
      ) {
        when (val gate = state.gate) {
            Gate.Loading -> Centered { CircularProgressIndicator() }
            Gate.SignedOut -> SignInPane(
                signingIn = state.signingIn,
                error = state.authError,
                onSignIn = { viewModel.signIn(it) },
            )
            is Gate.Denied -> DeniedPane(email = gate.email, onSignOut = viewModel::signOut)
            is Gate.Ready -> {
                NotificationPermission(state.settings.askedNotificationPermission, viewModel::markNotificationAsked)
                ReadyPane(
                    state = state,
                    scroll = scroll,
                    saved = saved,
                    launch = launch,
                    viewModel = viewModel,
                )
            }
        }
      }
    }
}

@Composable
private fun ReadyPane(
    state: com.galmerom.botbekalut.UiState,
    scroll: com.galmerom.botbekalut.ScrollCommand?,
    saved: List<SavedSnippet>,
    launch: LaunchArgs,
    viewModel: BotBekalutViewModel,
) {
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    var showPages by remember { mutableStateOf(false) }
    var showSaved by remember { mutableStateOf(false) }
    var showReadLater by remember { mutableStateOf(false) }
    var showSearch by remember { mutableStateOf(false) }
    var savedFocusId by remember { mutableStateOf<String?>(null) }
    var savedFocusNonce by remember { mutableLongStateOf(0L) }
    var readLaterFocusId by remember { mutableStateOf<String?>(null) }
    var readLaterFocusNonce by remember { mutableLongStateOf(0L) }
    val context = LocalContext.current
    LaunchedEffect(launch.botId, launch.openUnread, launch.issuedAt) {
        viewModel.consumeLaunch(launch.botId, launch.openUnread, launch.issuedAt)
    }
    LaunchedEffect(Unit) {
        viewModel.toasts.collect { snackbar.showSnackbar(it) }
    }
    LaunchedEffect(Unit) {
        // Undo snackbar after delete / «נקה» (1.1.0), auto-dismisses.
        viewModel.undoEvents.collect { event ->
            val result = snackbar.showSnackbar(
                message = event.message,
                actionLabel = "ביטול",
                duration = SnackbarDuration.Short,
            )
            if (result == SnackbarResult.ActionPerformed) viewModel.performUndo()
        }
    }
    BackHandler(enabled = showPages || showSaved || showReadLater || showSearch) {
        if (showSearch) {
            // Closing search returns to the feed exactly as it was: ChatPane
            // stayed composed underneath the search overlay.
            showSearch = false
        } else {
            showPages = false
            showSaved = false
            showReadLater = false
        }
    }
    val notificationsGranted = if (Build.VERSION.SDK_INT < 33) {
        true
    } else {
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
    }
    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            ModalDrawerSheet {
                SideMenu(
                    settings = state.settings,
                    notificationsGranted = notificationsGranted,
                    onTheme = viewModel::setTheme,
                    onFont = viewModel::setFont,
                    onLineSpacing = viewModel::setLineSpacing,
                    onMute = viewModel::setMuted,
                    onMove = viewModel::moveBot,
                    onPages = {
                        showSaved = false
                        showReadLater = false
                        showSearch = false
                        showPages = true
                        scope.launch { drawerState.close() }
                    },
                    onSaved = {
                        showPages = false
                        showReadLater = false
                        showSearch = false
                        savedFocusId = null
                        showSaved = true
                        viewModel.reloadSaved()
                        scope.launch { drawerState.close() }
                    },
                    onReadLater = {
                        showPages = false
                        showSaved = false
                        showSearch = false
                        readLaterFocusId = null
                        showReadLater = true
                        scope.launch { drawerState.close() }
                    },
                    readLaterCount = state.readLater.entries.size,
                    onPullScheduled = {
                        viewModel.pullScheduledNow()
                        scope.launch { drawerState.close() }
                    },
                    onBotFullHistory = { botId, botName ->
                        viewModel.loadAllBotMessages(botId, botName)
                        scope.launch { drawerState.close() }
                    },
                    onSignOut = {
                        scope.launch { drawerState.close() }
                        viewModel.signOut()
                    },
                )
            }
        },
    ) {
        Scaffold(snackbarHost = { SnackbarHost(snackbar) }) { padding ->
            Box(Modifier.fillMaxSize().padding(padding)) {
                ChatPane(
                    state = state,
                    scroll = scroll,
                    onOpenDrawer = { scope.launch { drawerState.open() } },
                    onRefresh = { viewModel.refresh(userInitiated = true) },
                    onBotSettled = viewModel::onBotSettled,
                    onSelectBot = viewModel::selectBotManually,
                    onRevealUnread = viewModel::revealUnread,
                    onSaveAnchor = viewModel::saveAnchor,
                    onMarkRead = viewModel::markReadToEnd,
                    onClear = viewModel::clearFeed,
                    onPullAllFromDatabase = viewModel::pullAllUnreadFromDatabase,
                    onLoadAllFromDatabase = viewModel::loadAllBotMessages,
                    onDeleteMessage = viewModel::deleteMessageLocally,
                    onSaveSnippet = viewModel::saveSnippet,
                    onSaveFullMessage = viewModel::saveFullMessage,
                    onSaveImage = viewModel::saveImageToSaved,
                    onSaveVideo = viewModel::saveVideoToSaved,
                    savedMessageIds = saved.map { it.messageId }.filter { it.isNotBlank() }.toSet(),
                    readLaterIds = state.readLater.entries.map { it.message.id }.toSet(),
                    onToggleReadLater = viewModel::toggleReadLater,
                    databaseHistoryBotId = state.databaseHistoryBotId,
                    databaseHistorySessionDeletedIds = state.databaseHistorySessionDeletedIds,
                    databaseHistoryLoading = state.databaseHistoryLoading,
                    onExitDatabaseHistory = viewModel::exitBotDatabaseHistory,
                    newsItemSelection = state.newsItemSelection,
                    onSelectNewsItem = viewModel::selectNewsItem,
                    onMessageTapped = viewModel::onMessageTapped,
                    onClearNewsItemSelection = viewModel::clearNewsItemSelection,
                    feedbackRatings = state.feedbackRatings,
                    onRateFeedback = viewModel::rateFeedback,
                    momAllowed = isGalEmail((state.gate as? Gate.Ready)?.email),
                    momPickStatuses = state.momPickStatuses,
                    onToggleMomPick = viewModel::toggleMomPick,
                    scrollResyncNonce = state.scrollResyncNonce,
                    onScrollResync = viewModel::requestScrollResync,
                    onOpenSearch = {
                        viewModel.reloadSaved()
                        showSearch = true
                    },
                    onOpenReadLater = {
                        showPages = false
                        showSaved = false
                        showSearch = false
                        readLaterFocusId = null
                        showReadLater = true
                    },
                )
                if (showSearch) {
                    SearchScreen(
                        feedMessages = state.messages,
                        saved = saved,
                        readLater = state.readLater,
                        locallyDeletedIds = state.settings.locallyDeletedMessageIds +
                            state.settings.movedToReadLaterMessageIds +
                            state.databaseHistorySessionDeletedIds,
                        onBack = { showSearch = false },
                        onOpenHit = { hit ->
                            showSearch = false
                            when (hit.source) {
                                SearchSource.Feed -> {
                                    showPages = false
                                    showSaved = false
                                    showReadLater = false
                                    viewModel.openFeedMessage(hit.botId, hit.messageId)
                                }
                                SearchSource.Saved -> {
                                    showPages = false
                                    showReadLater = false
                                    savedFocusId = hit.savedId
                                    savedFocusNonce = System.nanoTime()
                                    showSaved = true
                                    viewModel.reloadSaved()
                                }
                                SearchSource.ReadLater -> {
                                    showPages = false
                                    showSaved = false
                                    readLaterFocusId = hit.messageId
                                    readLaterFocusNonce = System.nanoTime()
                                    showReadLater = true
                                }
                            }
                        },
                        modifier = Modifier.fillMaxSize()
                            .background(MaterialTheme.colorScheme.background),
                    )
                } else if (showReadLater) {
                    ReadLaterScreen(
                        readLater = state.readLater,
                        savedMessageIds = saved.map { it.messageId }
                            .filter { it.isNotBlank() }.toSet(),
                        onBack = { showReadLater = false },
                        onToggleReadLater = viewModel::toggleReadLater,
                        onRemoveFromReadLater = viewModel::removeFromReadLater,
                        onClearReadLater = viewModel::clearReadLaterFeed,
                        onSaveReadLaterAnchor = viewModel::saveReadLaterAnchor,
                        onSaveSnippet = viewModel::saveSnippet,
                        onSaveFullMessage = viewModel::saveFullMessage,
                        onSaveImage = viewModel::saveImageToSaved,
                        onSaveVideo = viewModel::saveVideoToSaved,
                        newsItemSelection = state.newsItemSelection,
                        onSelectNewsItem = viewModel::selectNewsItem,
                        onMessageTapped = viewModel::onMessageTapped,
                        onClearNewsItemSelection = viewModel::clearNewsItemSelection,
                        feedbackRatings = state.feedbackRatings,
                        onRateFeedback = viewModel::rateFeedback,
                        momAllowed = isGalEmail((state.gate as? Gate.Ready)?.email),
                        momPickStatuses = state.momPickStatuses,
                        onToggleMomPick = viewModel::toggleMomPick,
                        modifier = Modifier.fillMaxSize()
                            .background(MaterialTheme.colorScheme.background),
                        focusMessageId = readLaterFocusId,
                        focusNonce = readLaterFocusNonce,
                    )
                } else if (showSaved) {
                    SavedScreen(
                        snippets = saved,
                        onBack = { showSaved = false },
                        onDelete = viewModel::deleteSaved,
                        modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background),
                        focusSavedId = savedFocusId,
                        focusNonce = savedFocusNonce,
                    )
                } else if (showPages) {
                    PagesScreen(
                        pages = state.pages,
                        hidden = state.hiddenPageIds,
                        order = state.settings.botOrder,
                        onBack = { showPages = false },
                        onHidden = viewModel::setPageHidden,
                        modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background),
                    )
                }
            }
        }
    }
}

@Composable
private fun SignInPane(
    signingIn: Boolean,
    error: String?,
    onSignIn: (android.content.Context) -> Unit,
) {
    val context = LocalContext.current
    Column(
        Modifier.fillMaxSize().padding(28.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("בוט בקלות", style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center)
        Text(
            "הודעות מהבוטים, 24 השעות האחרונות.",
            style = MaterialTheme.typography.bodyLarge,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 12.dp, bottom = 28.dp),
        )
        Button(onClick = { onSignIn(context) }, enabled = !signingIn, modifier = Modifier.fillMaxWidth()) {
            Text(if (signingIn) "מתחבר…" else "כניסה עם Google", style = MaterialTheme.typography.titleMedium)
        }
        if (!error.isNullOrBlank()) {
            Text(
                error,
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodyLarge,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 16.dp),
            )
        }
    }
}

@Composable
private fun DeniedPane(email: String?, onSignOut: () -> Unit) {
    Column(
        Modifier.fillMaxSize().padding(28.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("לחשבון הזה אין גישה", style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
        Text(
            "האפליקציה זמינה רק לחשבון המורשה.",
            style = MaterialTheme.typography.bodyLarge,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 12.dp),
        )
        if (!email.isNullOrBlank()) {
            Text(email, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 8.dp))
        }
        Button(onClick = onSignOut, modifier = Modifier.padding(top = 24.dp).fillMaxWidth()) {
            Text("יציאה", style = MaterialTheme.typography.titleMedium)
        }
    }
}

@Composable
private fun Centered(content: @Composable () -> Unit) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { content() }
}

@Composable
private fun NotificationPermission(asked: Boolean, onAsked: () -> Unit) {
    if (Build.VERSION.SDK_INT < 33 || asked) return
    val context = LocalContext.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { onAsked() }
    LaunchedEffect(asked) {
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS,
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) onAsked() else launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
    }
}
