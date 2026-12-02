package com.galmerom.voicenotebook.ui

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.lightColorScheme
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.galmerom.voicenotebook.LaunchBus
import com.galmerom.voicenotebook.LaunchCommand
import com.galmerom.voicenotebook.backup.DriveAuth
import com.galmerom.voicenotebook.backup.DriveAuthOutcome
import com.galmerom.voicenotebook.record.RecordingBus
import com.galmerom.voicenotebook.record.RecordingService
import com.galmerom.voicenotebook.ui.theme.paletteById
import androidx.glance.appwidget.updateAll
import com.galmerom.voicenotebook.widget.RecordWidget
import com.google.firebase.FirebaseApp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NotebookApp(vm: NotebookViewModel = viewModel()) {
    val settings by vm.settings.collectAsStateWithLifecycle()
    val palette = paletteById(settings.themeId)
    val scheme = lightColorScheme(
        primary = palette.accent,
        onPrimary = Color.White,
        primaryContainer = palette.accent.copy(alpha = 0.16f),
        onPrimaryContainer = palette.ink,
        secondary = palette.accent,
        onSecondary = Color.White,
        background = palette.background,
        onBackground = palette.ink,
        surface = palette.surface,
        onSurface = palette.ink,
        surfaceVariant = palette.accent.copy(alpha = 0.12f),
        onSurfaceVariant = palette.ink.copy(alpha = 0.75f),
        error = Color(0xFFB3261E),
        onError = Color.White,
        outline = palette.accent.copy(alpha = 0.45f),
    )
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        MaterialTheme(colorScheme = scheme) {
            Surface(modifier = Modifier.fillMaxSize(), color = scheme.background) {
                NotebookScaffold(vm)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NotebookScaffold(vm: NotebookViewModel) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val settings by vm.settings.collectAsStateWithLifecycle()
    val categories by vm.categories.collectAsStateWithLifecycle()
    val home by vm.home.collectAsStateWithLifecycle()
    val searchResults by vm.searchResults.collectAsStateWithLifecycle()
    val recording by RecordingBus.state.collectAsStateWithLifecycle()
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(recording.active) {
        while (recording.active) {
            now = System.currentTimeMillis()
            delay(500)
        }
    }
    val firebaseReady = remember { FirebaseApp.getApps(context).isNotEmpty() }
    var pendingIdea by remember { mutableStateOf<Long?>(null) }
    val permissions = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { granted ->
        scope.launch { RecordWidget().updateAll(context) }
        if (granted[Manifest.permission.RECORD_AUDIO] == true) {
            RecordingService.start(context, pendingIdea)
        }
    }
    fun startRecording(ideaId: Long?) {
        val active = RecordingBus.state.value
        if (active.active) {
            if (active.ideaId != ideaId && ideaId != null) {
                Toast.makeText(context, "הקלטה אחרת פעילה", Toast.LENGTH_SHORT).show()
                return
            }
            RecordingService.stop(context)
            return
        }
        val micGranted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
        if (!micGranted) {
            pendingIdea = ideaId
            val needed = buildList {
                add(Manifest.permission.RECORD_AUDIO)
                if (Build.VERSION.SDK_INT >= 33) add(Manifest.permission.POST_NOTIFICATIONS)
            }
            permissions.launch(needed.toTypedArray())
            return
        }
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            permissions.launch(arrayOf(Manifest.permission.POST_NOTIFICATIONS))
        }
        RecordingService.start(context, ideaId)
        scope.launch { RecordWidget().updateAll(context) }
    }
    val consent = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { result ->
        val data = result.data
        if (result.resultCode == Activity.RESULT_OK && data != null) {
            when (val outcome = DriveAuth(context).tokenFromConsent(data)) {
                is DriveAuthOutcome.Ready -> vm.onDriveReady(outcome.email)
                is DriveAuthOutcome.Failed -> vm.onDriveFailed(outcome.message)
                is DriveAuthOutcome.NeedsConsent -> vm.onDriveFailed("נדרש אישור ל-Google Drive")
            }
        }
    }
    fun connectDrive() {
        val activity = context as? Activity ?: return
        scope.launch {
            when (val outcome = DriveAuth(activity).authorize()) {
                is DriveAuthOutcome.Ready -> vm.onDriveReady(outcome.email)
                is DriveAuthOutcome.NeedsConsent -> consent.launch(
                    androidx.activity.result.IntentSenderRequest.Builder(outcome.pendingIntent.intentSender).build(),
                )
                is DriveAuthOutcome.Failed -> vm.onDriveFailed(outcome.message)
            }
        }
    }
    LaunchedEffect(Unit) {
        vm.messages.collect { message ->
            Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
        }
    }
    LaunchedEffect(Unit) {
        LaunchBus.commands.collect { command ->
            when (command) {
                is LaunchCommand.OpenIdea -> vm.openIdea(command.id)
                LaunchCommand.AskRecord -> startRecording(null)
            }
        }
    }
    BackHandler(enabled = drawerState.isOpen || vm.screen !is Screen.Home) {
        if (drawerState.isOpen) {
            scope.launch { drawerState.close() }
        } else {
            vm.back()
        }
    }
    val title = when (vm.screen) {
        Screen.Home -> "פנקס רעיונות"
        Screen.Search -> "חיפוש"
        Screen.Categories -> "קטגוריות"
        is Screen.Idea -> "רעיון"
    }
    val showRecordBar = vm.screen is Screen.Home || recording.active
    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            DrawerSheet(
                settings = settings,
                screen = vm.screen,
                onHome = {
                    vm.openHome()
                    scope.launch { drawerState.close() }
                },
                onSearch = {
                    vm.openSearch()
                    scope.launch { drawerState.close() }
                },
                onCategories = {
                    vm.openCategories()
                    scope.launch { drawerState.close() }
                },
                onTheme = vm::setTheme,
                onConnect = {
                    connectDrive()
                    scope.launch { drawerState.close() }
                },
                onBackup = {
                    if (settings.driveConsented) vm.backupNow() else connectDrive()
                    scope.launch { drawerState.close() }
                },
            )
        },
    ) {
        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            topBar = {
                TopAppBar(
                    title = { Text(title) },
                    navigationIcon = {
                        IconButton(onClick = { scope.launch { drawerState.open() } }) {
                            Icon(Icons.Filled.Menu, contentDescription = "תפריט")
                        }
                    },
                    actions = {
                        if (vm.screen !is Screen.Search) {
                            IconButton(onClick = vm::openSearch) {
                                Icon(Icons.Filled.Search, contentDescription = "חיפוש")
                            }
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background,
                        titleContentColor = MaterialTheme.colorScheme.onBackground,
                    ),
                )
            },
            bottomBar = {
                if (showRecordBar) {
                    RecordBar(
                        recording = recording.active,
                        elapsedLabel = formatElapsed((now - recording.startedAt).coerceAtLeast(0)),
                        onToggle = {
                            if (recording.active) RecordingService.stop(context) else startRecording(null)
                        },
                    )
                }
            },
        ) { padding ->
            Column(Modifier.fillMaxSize().padding(padding)) {
                if (!firebaseReady && vm.screen is Screen.Home) {
                    Text(
                        "התמלול יפעל אחרי הוספת google-services.json והפעלת Gemini.",
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    )
                }
                when (val screen = vm.screen) {
                    Screen.Home -> HomeScreen(sections = home, onOpen = vm::openIdea, modifier = Modifier.fillMaxSize())
                    Screen.Search -> SearchScreen(
                        query = vm.searchQuery,
                        includeArchive = vm.includeArchive,
                        results = searchResults,
                        categories = categories,
                        onQuery = { vm.searchQuery = it },
                        onArchive = { vm.includeArchive = it },
                        onOpen = vm::openIdea,
                        modifier = Modifier.fillMaxSize(),
                    )
                    Screen.Categories -> CategoriesScreen(
                        categories = categories,
                        onRename = vm::renameCategory,
                        onDelete = vm::deleteCategory,
                        onAdd = vm::addCategory,
                        modifier = Modifier.fillMaxSize(),
                    )
                    is Screen.Idea -> IdeaRoute(
                        vm = vm,
                        ideaId = screen.id,
                        categories = categories,
                        recordingThisIdea = recording.active && recording.ideaId == screen.id,
                        onRecord = { startRecording(screen.id) },
                        onStop = { RecordingService.stop(context) },
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
        }
    }
}

@Composable
private fun IdeaRoute(
    vm: NotebookViewModel,
    ideaId: Long,
    categories: List<com.galmerom.voicenotebook.data.CategoryEntity>,
    recordingThisIdea: Boolean,
    onRecord: () -> Unit,
    onStop: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val idea by vm.observeIdea(ideaId).collectAsStateWithLifecycle(initialValue = null)
    val clips by vm.observeClips(ideaId).collectAsStateWithLifecycle(initialValue = emptyList())
    val current = idea
    if (current == null) {
        Text("הרעיון לא נמצא", modifier = modifier.padding(24.dp))
    } else {
        IdeaScreen(
            idea = current,
            clips = clips,
            categories = categories,
            recordingThisIdea = recordingThisIdea,
            audioFile = vm::audioFile,
            onTitle = { vm.saveTitle(ideaId, it) },
            onText = { vm.saveText(ideaId, it) },
            onCategory = { vm.saveCategory(ideaId, it) },
            onStatus = { vm.saveStatus(ideaId, it) },
            onReminder = { vm.setReminder(ideaId, it) },
            onRecord = onRecord,
            onStop = onStop,
            onRetry = { vm.retryTranscription(current, clips) },
            modifier = modifier,
        )
    }
}
