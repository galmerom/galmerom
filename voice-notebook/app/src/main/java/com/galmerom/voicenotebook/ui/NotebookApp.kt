package com.galmerom.voicenotebook.ui

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.media.RingtoneManager
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.galmerom.voicenotebook.R
import com.galmerom.voicenotebook.VoiceNotebookApp
import com.galmerom.voicenotebook.data.FontSizeLevel
import com.galmerom.voicenotebook.domain.Themes
import com.galmerom.voicenotebook.record.RecordingSession
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private object Routes {
    const val MAIN = "main"
    const val ARCHIVE = "archive"
    const val CATEGORIES = "categories"
    const val SETTINGS = "settings"
    const val BACKUP = "backup"
    const val IDEA = "idea/{id}"
    fun idea(id: String) = "idea/$id"
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NotebookApp(pendingIdeaId: String?, onIdeaConsumed: () -> Unit) {
    val viewModel: NotebookViewModel = viewModel()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val theme = Themes.byId(settings.themeId)
    NotebookTheme(theme, fontScale = FontSizeLevel.fromId(settings.fontSizeId).scale) {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
            NotebookScaffold(viewModel, pendingIdeaId, onIdeaConsumed)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NotebookScaffold(
    viewModel: NotebookViewModel,
    pendingIdeaId: String?,
    onIdeaConsumed: () -> Unit,
) {
    val context = LocalContext.current
    val ringtonePicker = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            @Suppress("DEPRECATION")
            val uri = result.data?.getParcelableExtra<Uri>(RingtoneManager.EXTRA_RINGTONE_PICKED_URI)
            viewModel.setRingtone(uri?.toString())
        }
    }
    val nav = rememberNavController()
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val ideas by viewModel.ideas.collectAsStateWithLifecycle()
    val categories by viewModel.categories.collectAsStateWithLifecycle()
    val clips by viewModel.clips.collectAsStateWithLifecycle()
    val reminders by viewModel.reminders.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val recording by viewModel.recording.collectAsStateWithLifecycle()
    val permissions by viewModel.permissions.collectAsStateWithLifecycle()
    val backStack by nav.currentBackStackEntryAsState()
    val route = backStack?.destination?.route ?: Routes.MAIN
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(recording.active) {
        while (recording.active) {
            now = System.currentTimeMillis()
            delay(1000)
        }
    }
    LaunchedEffect(Unit) {
        viewModel.messages.collect { snackbar.showSnackbar(it) }
    }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) viewModel.refreshPermissions()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        viewModel.refreshPermissions()
    }
    LaunchedEffect(Unit) {
        val needed = buildList {
            if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
                add(Manifest.permission.RECORD_AUDIO)
            }
            if (Build.VERSION.SDK_INT >= 33 &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED
            ) {
                add(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
        if (needed.isNotEmpty()) permissionLauncher.launch(needed.toTypedArray())
    }
    val settingsLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        viewModel.refreshPermissions()
    }
    val driveLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { result ->
        val data = result.data
        if (result.resultCode == Activity.RESULT_OK && data != null) viewModel.onDriveConsent(data)
    }
    LaunchedEffect(pendingIdeaId) {
        val id = pendingIdeaId ?: return@LaunchedEffect
        nav.navigate(Routes.idea(id))
        onIdeaConsumed()
    }
    fun go(target: String) {
        scope.launch { drawerState.close() }
        nav.navigate(target) {
            popUpTo(nav.graph.findStartDestination().id) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }
    val title = when {
        route.startsWith("idea/") -> "רעיון"
        route == Routes.ARCHIVE -> "ארכיון"
        route == Routes.CATEGORIES -> "קטגוריות"
        route == Routes.SETTINGS -> stringResource(R.string.settings_title)
        route == Routes.BACKUP -> "גיבוי"
        else -> "פנקס רעיונות קולי"
    }
    // RTL (LocalLayoutDirection.Rtl above): the drawer anchors to Start, which
    // is the right side, and the TopAppBar navigation icon sits at Start too,
    // so the menu button is on the right and the drawer opens from the right
    // (APP_RULES 20).
    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            // safeDrawing insets keep the drawer title and controls clear of
            // the status bar and the navigation bar (APP_RULES 10/21).
            ModalDrawerSheet(windowInsets = WindowInsets.safeDrawing) {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    Text(
                        "פנקס רעיונות קולי",
                        style = MaterialTheme.typography.titleLarge,
                        modifier = Modifier.padding(16.dp),
                    )
                    NavigationDrawerItem(label = { Text("רעיונות") }, selected = route == Routes.MAIN, onClick = { go(Routes.MAIN) })
                    NavigationDrawerItem(label = { Text("ארכיון") }, selected = route == Routes.ARCHIVE, onClick = { go(Routes.ARCHIVE) })
                    NavigationDrawerItem(label = { Text("קטגוריות") }, selected = route == Routes.CATEGORIES, onClick = { go(Routes.CATEGORIES) })
                    NavigationDrawerItem(
                        label = { Text(stringResource(R.string.settings_title)) },
                        selected = route == Routes.SETTINGS,
                        onClick = { go(Routes.SETTINGS) },
                    )
                    NavigationDrawerItem(label = { Text("גיבוי") }, selected = route == Routes.BACKUP, onClick = { go(Routes.BACKUP) })
                    ThemePicker(selectedId = settings.themeId, onSelect = viewModel::setTheme)
                    FontSizePicker(
                        selected = FontSizeLevel.fromId(settings.fontSizeId),
                        onSelect = { level ->
                            val app = context.applicationContext as? VoiceNotebookApp
                            scope.launch { app?.settings?.setFontSize(level) }
                        },
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text("התראה אחרי תמלול", modifier = Modifier.weight(1f))
                        Switch(
                            checked = settings.notifyAfterTranscription,
                            onCheckedChange = viewModel::setNotifyAfterTranscription,
                        )
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            if (settings.deviceTokenSent) {
                                "מזהה מכשיר לאבטחה: נשלח"
                            } else {
                                "מזהה מכשיר לאבטחה: לא נשלח"
                            },
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(onClick = viewModel::resendDeviceToken) { Text("שלח שוב") }
                    }
                    Spacer(Modifier.height(16.dp))
                }
            }
        },
    ) {
        Scaffold(
            // Explicit safe-drawing insets: no screen content under the status
            // bar or the navigation bar on any route (APP_RULES 10/21).
            contentWindowInsets = WindowInsets.safeDrawing,
            containerColor = MaterialTheme.colorScheme.background,
            snackbarHost = { SnackbarHost(snackbar) },
            topBar = {
                TopAppBar(
                    windowInsets = WindowInsets.safeDrawing.only(
                        WindowInsetsSides.Top + WindowInsetsSides.Horizontal,
                    ),
                    title = { Text(title) },
                    navigationIcon = {
                        IconButton(onClick = { scope.launch { drawerState.open() } }) {
                            Icon(Icons.Filled.Menu, contentDescription = "תפריט")
                        }
                    },
                )
            },
            floatingActionButton = {
                if (route == Routes.MAIN) {
                    ExtendedFloatingActionButton(
                        onClick = { viewModel.toggleRecording(null) },
                        icon = {
                            Icon(
                                if (recording.active) Icons.Filled.Stop else Icons.Filled.Mic,
                                contentDescription = null,
                            )
                        },
                        text = {
                            Text(
                                if (recording.active) {
                                    "עצור ${RecordingSession.formatElapsed(recording.startedAt, now)}"
                                } else {
                                    "הקלט"
                                },
                            )
                        },
                        containerColor = if (recording.active) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                    )
                }
            },
        ) { padding ->
            Column(Modifier.padding(padding).imePadding()) {
                if (route == Routes.MAIN) {
                    PermissionBanners(
                        mic = permissions.mic,
                        notifications = permissions.notifications,
                        exactAlarm = permissions.exactAlarm,
                        onMic = {
                            permissionLauncher.launch(arrayOf(Manifest.permission.RECORD_AUDIO))
                        },
                        onNotifications = {
                            settingsLauncher.launch(
                                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                                    data = Uri.parse("package:${context.packageName}")
                                },
                            )
                        },
                        onExact = {
                            if (Build.VERSION.SDK_INT >= 31) {
                                settingsLauncher.launch(
                                    Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
                                        data = Uri.parse("package:${context.packageName}")
                                    },
                                )
                            }
                        },
                    )
                }
                NavHost(
                    navController = nav,
                    startDestination = Routes.MAIN,
                    modifier = Modifier.weight(1f),
                ) {
                    composable(Routes.MAIN) {
                        MainScreen(
                            categories,
                            ideas,
                            onOpen = { nav.navigate(Routes.idea(it)) },
                            onRetry = viewModel::retryTranscription,
                            onAssignCategory = viewModel::setCategory,
                            onCreateCategory = viewModel::createCategoryFor,
                            onDeleteCategory = viewModel::deleteCategory,
                            remindedIds = reminders.map { it.ideaId }.toSet(),
                        )
                    }
                    composable(Routes.ARCHIVE) {
                        ArchiveScreen(ideas, onOpen = { nav.navigate(Routes.idea(it)) })
                    }
                    composable(Routes.CATEGORIES) {
                        CategoriesScreen(
                            categories = categories,
                            onAdd = viewModel::addCategory,
                            onRename = viewModel::renameCategory,
                            onDelete = viewModel::deleteCategory,
                        )
                    }
                    composable(Routes.BACKUP) {
                        BackupScreen(
                            settings = settings,
                            onConnect = {
                                viewModel.requestDriveConsent { pending ->
                                    driveLauncher.launch(
                                        androidx.activity.result.IntentSenderRequest.Builder(pending.intentSender).build(),
                                    )
                                }
                            },
                            onRestore = viewModel::restore,
                        )
                    }
                    composable(Routes.SETTINGS) {
                        AppSettingsScreen(
                            settings = settings,
                            onQuietHours = viewModel::setQuietHours,
                            onPickRingtone = {
                                val intent = Intent(RingtoneManager.ACTION_RINGTONE_PICKER).apply {
                                    putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_ALARM)
                                    putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, true)
                                    putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, false)
                                    settings.ringtoneUri?.let { putExtra(RingtoneManager.EXTRA_RINGTONE_EXISTING_URI, Uri.parse(it)) }
                                }
                                ringtonePicker.launch(intent)
                            },
                        )
                    }
                    composable(Routes.IDEA) { entry ->
                        val id = entry.arguments?.getString("id")
                        val idea = ideas.firstOrNull { it.id == id }
                        if (idea == null) {
                            Text("הרעיון לא נמצא", modifier = Modifier.padding(24.dp))
                        } else {
                            IdeaScreen(
                                idea = idea,
                                categories = categories,
                                clips = clips,
                                recordingThis = recording.active && recording.ideaId == idea.id,
                                onSave = { title, transcript -> viewModel.saveText(idea.id, title, transcript) },
                                onCategory = { viewModel.setCategory(idea.id, it) },
                                onStatus = { viewModel.setStatus(idea.id, it) },
                                onReminder = { viewModel.setReminder(idea.id, it) },
                                reminders = reminders.filter { it.ideaId == idea.id },
                                onAddReminder = { at, kind, recurrence -> viewModel.addReminder(idea.id, at, kind, recurrence) },
                                onCancelReminder = viewModel::cancelReminder,
                                onConfirmSuggestion = { viewModel.confirmSuggestion(idea.id) },
                                onDismissSuggestion = { viewModel.dismissSuggestion(idea.id) },
                                onRecord = { viewModel.toggleRecording(idea.id) },
                                onRetry = { viewModel.retryTranscription(idea.id) },
                                onCreateCategory = { viewModel.createCategoryFor(idea.id, it) },
                                onDelete = {
                                    viewModel.deleteIdea(idea.id)
                                    nav.popBackStack()
                                },
                                onBack = { nav.popBackStack() },
                                onMessage = { text -> scope.launch { snackbar.showSnackbar(text) } },
                            )
                        }
                    }
                }
            }
        }
    }
}
