package com.galmerom.seriesmovies

import android.content.Context
import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FabPosition
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class AppTab(val hebrew: String) {
    SERIES("סדרות"),
    MOVIES("סרטים"),
    WANT("רוצה לראות"),
    TARBUTI("תרבותי"),
}

sealed interface Screen {
    data class Tab(val tab: AppTab) : Screen
    /** Same details screen from every tab (decision 4); [draft] for a title not saved yet. */
    data class Details(val tmdbKey: String, val draft: TitleItem? = null) : Screen
    data class Actor(val personId: Long, val name: String, val profilePath: String? = null) : Screen
    data class RateActors(val tmdbKey: String) : Screen
    data object MyActors : Screen
    data object Stats : Screen
    data object Returning : Screen
    data class QuickAdd(val voiceText: String? = null, val startVoice: Boolean = false) : Screen
}

/** Shared UI state + actions, so every screen behaves the same way (decision 4). */
class AppController(
    val context: Context,
    val repository: FirestoreRepository,
    val prefsStore: PrefsStore,
    val scope: CoroutineScope,
    val tmdb: TmdbClient = ServerTmdbClient(),
    val voiceParser: VoiceParseClient = ServerVoiceParseClient(),
) {
    var items by mutableStateOf<List<TitleItem>>(emptyList())
    var recommendations by mutableStateOf<List<Recommendation>>(emptyList())
    var requests by mutableStateOf<List<RecommendationRequest>>(emptyList())
    var actorRatings by mutableStateOf<List<ActorRating>>(emptyList())
    var threads by mutableStateOf<List<TarbutiThread>>(emptyList())
    var loading by mutableStateOf(true)
    var loadError by mutableStateOf<String?>(null)
    var syncFromCache by mutableStateOf(true)
    var syncPendingWrites by mutableStateOf(false)
    var searchQuery by mutableStateOf("")
    var message by mutableStateOf<String?>(null)

    val backStack = mutableStateListOf<Screen>(Screen.Tab(AppTab.SERIES))
    val current: Screen get() = backStack.last()

    fun navigate(screen: Screen) {
        backStack.add(screen)
    }

    fun openTab(tab: AppTab) {
        backStack.clear()
        backStack.add(Screen.Tab(tab))
        searchQuery = ""
    }

    fun back(): Boolean {
        if (backStack.size <= 1) return false
        backStack.removeAt(backStack.lastIndex)
        return true
    }

    fun openDetails(item: TitleItem) = navigate(Screen.Details(item.tmdbKey, item))

    fun itemByKey(key: String): TitleItem? = items.firstOrNull { it.tmdbKey == key && !it.deleted }

    fun toast(text: String) {
        message = text
    }

    fun saveItem(item: TitleItem, changedFields: List<String> = listOf("upsert"), toastText: String? = null) {
        // Optimistic local update; Firestore listener confirms.
        items = items.filter { it.tmdbKey != item.tmdbKey } + item
        scope.launch {
            runCatching { repository.saveItem(item, changedFields) }
                .onSuccess { toastText?.let { toast(it) } }
                .onFailure { toast("השמירה נכשלה. הנתונים נשמרו במכשיר ויעלו כשהחיבור יחזור.") }
        }
    }

    fun deleteItem(item: TitleItem) {
        items = items.filter { it.tmdbKey != item.tmdbKey }
        scope.launch {
            runCatching { repository.softDeleteItem(item) }
                .onSuccess { toast("«" + item.displayTitle + "» נמחק מהרשימה") }
                .onFailure { toast("המחיקה תסונכרן כשהחיבור יחזור.") }
        }
    }

    fun createRequest(request: RecommendationRequest, toastText: String) {
        scope.launch {
            runCatching { repository.createRecommendationRequest(request) }
                .onSuccess { toast(toastText) }
                .onFailure { toast("שליחת הבקשה נכשלה. נסה שוב עוד רגע.") }
        }
    }

    fun decideRecommendation(recommendation: Recommendation, status: String) {
        recommendations = recommendations.map {
            if (it.id == recommendation.id) it.copy(status = status, isNew = false) else it
        }
        scope.launch { repository.decideRecommendation(recommendation, status) }
    }

    fun markRecommendationSeen(id: String) {
        recommendations = recommendations.map { if (it.id == id) it.copy(isNew = false) else it }
        scope.launch { repository.markRecommendationSeen(id) }
    }

    fun saveActorRating(rating: ActorRating) {
        actorRatings = actorRatings.filter { it.personId != rating.personId } + rating
        scope.launch {
            runCatching { repository.saveActorRating(rating) }
                .onFailure { toast("שמירת ציון השחקן נכשלה.") }
        }
    }

    fun createThread(thread: TarbutiThread, toastText: String) {
        scope.launch {
            runCatching { repository.createTarbutiThread(thread) }
                .onSuccess { toast(toastText) }
                .onFailure { toast("שליחת הבקשה לתרבותי נכשלה.") }
        }
    }

    fun markThreadRead(thread: TarbutiThread) {
        threads = threads.map { if (it.id == thread.id) it.copy(read = true) else it }
        scope.launch { repository.markThreadRead(thread.id) }
    }

    fun syncNow() {
        scope.launch {
            repository.syncNow()
                .onSuccess { millis ->
                    prefsStore.setLastSyncAt(millis)
                    toast("הסנכרון הושלם")
                }
                .onFailure { toast("אין חיבור לאינטרנט. מוצגים הנתונים השמורים.") }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AppShell(preferences: AppPreferences, prefsStore: PrefsStore) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val controller = remember {
        AppController(
            context = context.applicationContext,
            repository = FirestoreRepository(context.applicationContext),
            prefsStore = prefsStore,
            scope = scope,
        )
    }
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(Unit) {
        CrashReporter.setStage("app_shell")
        controller.repository.ensureSignedIn()
            .onFailure {
                controller.loadError = "אין חיבור לאינטרנט. מוצגים הנתונים השמורים."
            }
        launch {
            controller.repository.itemsFlow { sync ->
                controller.syncFromCache = sync.fromCache
                controller.syncPendingWrites = sync.hasPendingWrites
                if (!sync.fromCache) {
                    scope.launch { prefsStore.setLastSyncAt(System.currentTimeMillis()) }
                }
            }.collect { loaded ->
                controller.items = loaded
                controller.loading = false
            }
        }
        launch { controller.repository.recommendationsFlow().collect { controller.recommendations = it } }
        launch { controller.repository.requestsFlow().collect { controller.requests = it } }
        launch { controller.repository.actorRatingsFlow().collect { controller.actorRatings = it } }
        launch { controller.repository.tarbutiThreadsFlow().collect { controller.threads = it } }
    }

    LaunchedEffect(controller.message) {
        val text = controller.message
        if (text != null) {
            snackbarHostState.showSnackbar(text)
            controller.message = null
        }
    }

    BackHandler(enabled = controller.backStack.size > 1) { controller.back() }

    val current = controller.current
    val isTab = current is Screen.Tab
    val title = when (current) {
        is Screen.Tab -> current.tab.hebrew
        is Screen.Details -> controller.itemByKey(current.tmdbKey)?.displayTitle
            ?: current.draft?.displayTitle ?: "פרטי כותר"
        is Screen.Actor -> current.name
        is Screen.RateActors -> "דירוג שחקנים"
        Screen.MyActors -> "השחקנים שלי"
        Screen.Stats -> "הטופ שלי וסטטיסטיקות"
        Screen.Returning -> "חוזרות בקרוב"
        is Screen.QuickAdd -> "הוספה מהירה"
    }
    val tarbutiHasNew = controller.recommendations.any { it.isNew } ||
        controller.threads.any { it.status == "answered" && !it.read }

    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            ModalDrawerSheet(
                modifier = Modifier.statusBarsPadding().navigationBarsPadding(),
                drawerContainerColor = MaterialTheme.colorScheme.surface,
            ) {
                DrawerContent(
                    controller = controller,
                    preferences = preferences,
                    onNavigate = { screen ->
                        scope.launch { drawerState.close() }
                        controller.navigate(screen)
                    },
                )
            }
        },
    ) {
        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing.only(
                WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom,
            ),
            topBar = {
                Column {
                    TopAppBar(
                        colors = TopAppBarDefaults.topAppBarColors(
                            containerColor = MaterialTheme.colorScheme.background,
                            titleContentColor = MaterialTheme.colorScheme.onBackground,
                            navigationIconContentColor = MaterialTheme.colorScheme.onBackground,
                            actionIconContentColor = MaterialTheme.colorScheme.onBackground,
                        ),
                        title = {
                            Text(
                                bidi(title),
                                fontWeight = FontWeight.Bold,
                                style = MaterialTheme.typography.headlineSmall,
                                maxLines = 1,
                            )
                        },
                        navigationIcon = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                // Menu button on the right (start side in RTL), drawer opens from the right.
                                IconButton(onClick = { scope.launch { drawerState.open() } }) {
                                    Icon(Icons.Filled.Menu, contentDescription = "תפריט")
                                }
                                if (!isTab) {
                                    IconButton(onClick = { controller.back() }) {
                                        Icon(
                                            Icons.AutoMirrored.Filled.ArrowBack,
                                            contentDescription = "חזרה",
                                        )
                                    }
                                }
                            }
                        },
                        actions = {
                            if (isTab) {
                                IconButton(onClick = {
                                    controller.searchQuery =
                                        if (controller.searchQuery.isEmpty()) " " else ""
                                }) {
                                    Icon(Icons.Filled.Search, contentDescription = "חיפוש")
                                }
                            }
                        },
                        windowInsets = WindowInsets.safeDrawing.only(
                            WindowInsetsSides.Top + WindowInsetsSides.Horizontal,
                        ),
                    )
                    if (isTab && controller.searchQuery.isNotEmpty()) {
                        OutlinedTextField(
                            value = controller.searchQuery.trimStart(),
                            onValueChange = { controller.searchQuery = it.ifEmpty { " " } },
                            label = { Text("חיפוש ברשימה") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                        )
                    }
                }
            },
            bottomBar = {
                if (isTab) {
                    NavigationBar(
                        modifier = Modifier.navigationBarsPadding(),
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                        contentColor = MaterialTheme.colorScheme.onSurface,
                        tonalElevation = 0.dp,
                    ) {
                        AppTab.entries.forEach { tab ->
                            val selected = (current as? Screen.Tab)?.tab == tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = { controller.openTab(tab) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = MaterialTheme.colorScheme.primary,
                                    selectedTextColor = MaterialTheme.colorScheme.primary,
                                    indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                ),
                                icon = {
                                    if (tab == AppTab.TARBUTI && tarbutiHasNew) {
                                        BadgedBox(
                                            badge = {
                                                Badge(containerColor = StatusColors.newBadge)
                                            },
                                        ) {
                                            Icon(tabIcon(tab), contentDescription = tab.hebrew)
                                        }
                                    } else {
                                        Icon(tabIcon(tab), contentDescription = tab.hebrew)
                                    }
                                },
                                label = {
                                    Text(
                                        tab.hebrew,
                                        fontWeight = if (selected) {
                                            FontWeight.Bold
                                        } else {
                                            FontWeight.Normal
                                        },
                                        maxLines = 1,
                                        softWrap = false,
                                    )
                                },
                            )
                        }
                    }
                }
            },
            floatingActionButtonPosition = FabPosition.End,
            floatingActionButton = {
                if (isTab) {
                    Column(
                        modifier = Modifier.navigationBarsPadding(),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        // White microphone above the dark blue + (mockup 01).
                        FloatingActionButton(
                            onClick = { controller.navigate(Screen.QuickAdd(startVoice = true)) },
                            modifier = Modifier.size(56.dp),
                            shape = RoundedCornerShape(18.dp),
                            containerColor = MaterialTheme.colorScheme.surface,
                            contentColor = MaterialTheme.colorScheme.primary,
                            elevation = FloatingActionButtonDefaults.elevation(
                                defaultElevation = 6.dp,
                            ),
                        ) {
                            Icon(Icons.Filled.Mic, contentDescription = "הוספה בקול")
                        }
                        FloatingActionButton(
                            onClick = { controller.navigate(Screen.QuickAdd()) },
                            modifier = Modifier.size(64.dp),
                            shape = RoundedCornerShape(20.dp),
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = Color.White,
                            elevation = FloatingActionButtonDefaults.elevation(
                                defaultElevation = 8.dp,
                            ),
                        ) {
                            Icon(
                                Icons.Filled.Add,
                                contentDescription = "הוספה",
                                modifier = Modifier.size(32.dp),
                            )
                        }
                    }
                }
            },
            snackbarHost = { SnackbarHost(snackbarHostState) },
        ) { innerPadding ->
            Box(
                modifier = Modifier.padding(innerPadding).fillMaxSize()
                    .background(MaterialTheme.colorScheme.background),
            ) {
                when (current) {
                    is Screen.Tab -> when (current.tab) {
                        AppTab.SERIES -> TitleListScreen(controller, preferences, TitleType.SERIES)
                        AppTab.MOVIES -> TitleListScreen(controller, preferences, TitleType.MOVIE)
                        AppTab.WANT -> WantScreen(controller, preferences)
                        AppTab.TARBUTI -> TarbutiScreen(controller)
                    }
                    is Screen.Details -> TitleDetailsScreen(controller, current)
                    is Screen.Actor -> ActorScreen(controller, current)
                    is Screen.RateActors -> RateActorsScreen(controller, current.tmdbKey)
                    Screen.MyActors -> MyActorsScreen(controller)
                    Screen.Stats -> StatsScreen(controller)
                    Screen.Returning -> ReturningScreen(controller)
                    is Screen.QuickAdd -> QuickAddScreen(controller, current)
                }
            }
        }
    }
}

private fun tabIcon(tab: AppTab): ImageVector = when (tab) {
    AppTab.SERIES -> Icons.Filled.Tv
    AppTab.MOVIES -> Icons.Filled.Movie
    AppTab.WANT -> Icons.Filled.Bookmark
    AppTab.TARBUTI -> Icons.Filled.AutoAwesome
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DrawerContent(
    controller: AppController,
    preferences: AppPreferences,
    onNavigate: (Screen) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var showAbout by remember { mutableStateOf(false) }

    // The drawer itself scrolls vertically, including at the largest font (QA-12).
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Column {
            Text(AppConfig.APP_NAME, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Text("גל", style = MaterialTheme.typography.bodyMedium)
        }
        HorizontalDivider()

        TextActionButton("השחקנים שלי") { onNavigate(Screen.MyActors) }
        TextActionButton("הטופ שלי וסטטיסטיקות") { onNavigate(Screen.Stats) }
        TextActionButton("חוזרות בקרוב") { onNavigate(Screen.Returning) }
        HorizontalDivider()

        SectionTitle("ערכת צבע")
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            AppThemeId.entries.forEach { theme ->
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(
                        modifier = Modifier.size(44.dp).clip(CircleShape)
                            .background(Color(theme.accentArgb))
                            .border(
                                width = if (preferences.theme == theme) 3.dp else 1.dp,
                                color = if (preferences.theme == theme) {
                                    MaterialTheme.colorScheme.onSurface
                                } else {
                                    Color(0xFFBDBDBD)
                                },
                                shape = CircleShape,
                            )
                            .clickable {
                                scope.launch {
                                    controller.prefsStore.setTheme(theme)
                                    controller.repository.savePreferences(
                                        preferences.copy(theme = theme),
                                    )
                                }
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        if (preferences.theme == theme) {
                            Icon(Icons.Filled.Check, contentDescription = null, tint = Color.White)
                        }
                    }
                    Text(theme.hebrew, style = MaterialTheme.typography.labelMedium)
                }
            }
        }

        SectionTitle("גודל גופן")
        androidx.compose.foundation.lazy.LazyRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(FontSizeLevel.entries.size) { index ->
                val level = FontSizeLevel.entries[index]
                SoftChip(
                    selected = preferences.fontSize == level,
                    label = level.hebrew,
                    onClick = {
                        scope.launch {
                            controller.prefsStore.setFontSize(level)
                            controller.repository.savePreferences(
                                preferences.copy(fontSize = level),
                            )
                        }
                    },
                )
            }
        }
        HorizontalDivider()

        SectionTitle("סנכרון עם תרבותי")
        Text(
            syncStatusText(controller, preferences),
            style = MaterialTheme.typography.bodyMedium,
        )
        SecondaryActionButton("סנכרן עכשיו", onClick = { controller.syncNow() })

        SecondaryActionButton("ייצוא הרשימה", onClick = {
            val csv = Exporter.csv(controller.items)
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_SUBJECT, "הרשימה שלי — סדרות וסרטים")
                putExtra(Intent.EXTRA_TEXT, csv)
            }
            runCatching { context.startActivity(Intent.createChooser(intent, "ייצוא הרשימה")) }
                .onFailure { ErrorReporter.report(context, it, "export_list") }
        })

        TextActionButton("אודות") { showAbout = true }
        AppVersionFooter()
    }

    if (showAbout) {
        OpaqueAppDialog(
            title = "אודות",
            onDismiss = { showAbout = false },
            dismissText = "סגור",
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(AppVersionInfo.label, style = MaterialTheme.typography.bodyLarge)
                Text(
                    "כל הסדרות והסרטים שצפית בהם או שתרצה לראות, במקום אחד, " +
                        "עם המלצות מתרבותי.",
                    style = MaterialTheme.typography.bodyLarge,
                )
            }
        }
    }
}

private fun syncStatusText(controller: AppController, preferences: AppPreferences): String {
    val last = preferences.lastSyncAt?.let {
        val format = SimpleDateFormat("dd/MM HH:mm", Locale("he", "IL"))
        "סונכרן לאחרונה: " + format.format(Date(it))
    } ?: "עוד לא סונכרן"
    return when {
        controller.syncPendingWrites -> "$last · יש שינויים שמחכים לעלות"
        controller.syncFromCache -> "$last · מוצגים נתונים שמורים"
        else -> last
    }
}
