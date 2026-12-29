@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.galmerom.karmielnow.ui

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.outlined.Article
import androidx.compose.material.icons.outlined.Event
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.Nightlight
import androidx.compose.material.icons.outlined.Restaurant
import androidx.compose.material.icons.outlined.WbSunny
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.galmerom.karmielnow.Gate
import com.galmerom.karmielnow.KarmielNowViewModel
import com.google.firebase.auth.FirebaseAuth
import com.galmerom.karmielnow.domain.FEED_CINEMA
import com.galmerom.karmielnow.domain.FEED_EVENTS
import com.galmerom.karmielnow.domain.FEED_NEWS
import com.galmerom.karmielnow.domain.FontSizeId
import com.galmerom.karmielnow.domain.PLACEHOLDER_API_KEY
import com.galmerom.karmielnow.domain.ThemeId
import com.galmerom.karmielnow.domain.alertsForFeed
import com.galmerom.karmielnow.domain.cinemaLists
import com.galmerom.karmielnow.domain.filmTime
import com.galmerom.karmielnow.CrashReporter
import com.galmerom.karmielnow.domain.newsBadgeCount
import com.galmerom.karmielnow.domain.newsForFeed
import com.galmerom.karmielnow.domain.railForFeed
import com.galmerom.karmielnow.domain.unreadCount
import com.galmerom.karmielnow.ui.theme.KarmielNowTheme
import kotlinx.coroutines.launch

/** R110-10: top bar title per screen id. */
internal fun screenTitle(id: String): String = when (id) {
    "home" -> "כרמיאל עכשיו"
    "getaway" -> "לאן יוצאים"
    "out-nature" -> "טיולים ושבילים"
    "out-park" -> "שמורות וגנים לאומיים"
    "out-attraction" -> "אטרקציות"
    "out-museum" -> "מוזיאונים ומורשת"
    "out-farm" -> "משקים ויקבים"
    "out-tour" -> "סיורים מודרכים"
    "out-leisure" -> "בילוי"
    "courses" -> "חוגים"
    "weather" -> "מזג אוויר"
    "food" -> "מסעדות"
    "news" -> "חדשות"
    "events" -> "אירועים"
    "deals" -> "מבצעים"
    "report" -> "דיווח לעירייה"
    "cinema" -> "קולנוע"
    "trucks" -> "פודטראקים"
    "info-protocols" -> "פרוטוקולים"
    "info", "info-yard", "info-terem", "info-pharmacies", "info-vet", "info-shabbat", "info-library", "info-blood" -> "מידע"
    "shabbat", "shabbat-food", "shabbat-supermarket", "shabbat-pharmacy", "shabbat-leisure" -> "פתוח בשבת"
    "health" -> "רפואה"
    "artists" -> "אמנים מועדפים"
    "medicines" -> "תרופות"
    "doctors" -> "חיפוש רופא"
    else -> "כרמיאל עכשיו"
}

@Composable
fun KarmielNowApp(viewModel: KarmielNowViewModel = viewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val notice by YnetInbox.notice.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_START) { viewModel.refresh(userInitiated = false) }
    YnetPermissionRequest(state.settingsLoaded && state.settings.ynetAlerts)
    val context = LocalContext.current
    KarmielNowTheme(
        theme = ThemeId.fromId(state.settings.themeId),
        font = FontSizeId.fromId(state.settings.fontScale),
    ) {
        when (val gate = state.gate) {
            Gate.Loading -> Centered { CircularProgressIndicator() }
            Gate.SignedOut -> SignInPane(
                signingIn = state.signingIn,
                error = state.authError,
                onSignIn = viewModel::signIn,
            )
            is Gate.Denied -> DeniedPane(email = gate.email, onSignOut = viewModel::signOut)
            is Gate.Ready -> Home(viewModel = viewModel, email = gate.email, role = gate.role, notice = notice)
        }
        val article = notice
        if (article != null && state.gate !is Gate.Ready) {
            YnetArticleScreen(
                notice = article,
                signedIn = false,
                onClose = { YnetInbox.clear(context) },
            )
        }
    }
}

@Composable
private fun Home(
    viewModel: KarmielNowViewModel,
    email: String,
    role: com.galmerom.karmielnow.domain.UserRole,
    notice: com.galmerom.karmielnow.domain.YnetNotice?,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val backDispatcher = LocalOnBackPressedDispatcherOwner.current?.onBackPressedDispatcher
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val snackbar = androidx.compose.runtime.remember { SnackbarHostState() }
    var stackRaw by rememberSaveable { mutableStateOf("home") }
    val stack = stackRaw.split(',').filter { it.isNotBlank() }
    val screen = stack.last()
    val now = System.currentTimeMillis()
    val medId by MedInbox.requestId.collectAsStateWithLifecycle()
    val docId by DocInbox.requestId.collectAsStateWithLifecycle()
    val watchId by WatchInbox.watchId.collectAsStateWithLifecycle()
    val watchKind by WatchInbox.watchKind.collectAsStateWithLifecycle()
    var floors by androidx.compose.runtime.remember { mutableStateOf(mapOf<String, Long>()) }
    LaunchedEffect(medId) {
        if (!medId.isNullOrBlank() && com.galmerom.karmielnow.domain.isMedUser(role)) stackRaw = "home,medicines"
    }
    LaunchedEffect(docId) {
        if (!docId.isNullOrBlank()) stackRaw = "home,doctors"
    }
    LaunchedEffect(watchId, watchKind) {
        if (watchId.isNullOrBlank()) return@LaunchedEffect
        when (watchKind) {
            "medicine" -> stackRaw = "home,medicines"
            else -> stackRaw = "home,doctors"
        }
    }
    LaunchedEffect(role, stackRaw) {
        if (role == com.galmerom.karmielnow.domain.UserRole.RELATIVE && stackRaw.contains("deals")) {
            stackRaw = stackRaw.split(",").filter { it != "deals" }.ifEmpty { listOf("home") }.joinToString(",")
        }
    }
    LaunchedEffect(screen) {
        CrashReporter.setStage(screen)
        if (screen != "home") floors = floors + (screen to viewModel.markOpened(screen))
    }
    LaunchedEffect(Unit) { CrashReporter.flushPending() }
    if (stack.size > 1 && notice == null) BackHandler { stackRaw = stack.dropLast(1).joinToString(",") }
    LaunchedEffect(Unit) {
        viewModel.toasts.collect { snackbar.showSnackbar(it) }
    }
    ModalNavigationDrawer(
        drawerState = drawerState,
        gesturesEnabled = screen == "home",
        drawerContent = {
            ModalDrawerSheet(windowInsets = WindowInsets.safeDrawing) {
                SideMenu(
                    settings = state.settings,
                    email = email,
                    onTheme = viewModel::setTheme,
                    onFont = viewModel::setFont,
                    onYnetAlerts = viewModel::setYnetAlerts,
                    onOpenArtists = {
                        scope.launch { drawerState.close() }
                        stackRaw = (stack + "artists").joinToString(",")
                    },
                    onSignOut = {
                        scope.launch { drawerState.close() }
                        viewModel.signOut()
                    },
                )
            }
        },
    ) {
        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom),
            snackbarHost = { SnackbarHost(snackbar) },
            topBar = {
                TopAppBar(
                    windowInsets = WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal),
                    title = { Text(if (notice != null) "ynet כרמיאל" else screenTitle(screen)) },
                    navigationIcon = {
                        if (screen == "home") {
                            IconButton(onClick = { scope.launch { drawerState.open() } }) {
                                Icon(Icons.Filled.Menu, contentDescription = "תפריט")
                            }
                        } else {
                            TextButton(onClick = { backDispatcher?.onBackPressed() ?: run { stackRaw = stack.dropLast(1).joinToString(",") } }) { Text("חזרה") }
                        }
                    },
                    actions = {
                        if (screen != "home") {
                            TextButton(onClick = { stackRaw = "home" }) { Text("בית") }
                        }
                        IconButton(
                            onClick = { viewModel.refresh(userInitiated = true) },
                            enabled = !state.refreshing,
                        ) {
                            Icon(Icons.Filled.Refresh, contentDescription = "רענון")
                        }
                    },
                )
            },
        ) { padding ->
            Column(Modifier.fillMaxSize().padding(padding)) {
                state.banner?.let { banner ->
                    Text(
                        banner,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    )
                }
                Box(Modifier.weight(1f).fillMaxWidth()) {
                    val article = notice
                    if (article != null) {
                        YnetArticleScreen(
                            notice = article,
                            signedIn = true,
                            onClose = { YnetInbox.clear(context) },
                        )
                    } else {
                        AppPage(
                            screen = screen,
                            state = state,
                            email = email,
                            role = role,
                            now = now,
                            floors = floors,
                            medRequest = medId,
                            docRequest = docId,
                            watchId = watchId,
                            watchKind = watchKind,
                            onOpen = { id ->
                                if (id == "deals" && role == com.galmerom.karmielnow.domain.UserRole.RELATIVE) return@AppPage
                                stackRaw = (stack + id).joinToString(",")
                            },
                            onYnetAlerts = viewModel::setYnetAlerts,
                            onHide = viewModel::hidePlace,
                            onClearNote = viewModel::clearHideNote,
                            onRememberNew = viewModel::rememberNewEvents,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AppPage(
    screen: String,
    state: com.galmerom.karmielnow.UiState,
    email: String,
    role: com.galmerom.karmielnow.domain.UserRole,
    now: Long,
    floors: Map<String, Long>,
    medRequest: String?,
    docRequest: String?,
    watchId: String?,
    watchKind: String?,
    onOpen: (String) -> Unit,
    onYnetAlerts: (Boolean) -> Unit,
    onHide: (String, String, Boolean) -> Unit,
    onClearNote: () -> Unit,
    onRememberNew: (Set<String>, Set<String>) -> Unit,
) {
    val showDeals = com.galmerom.karmielnow.domain.canSeeDeals(role)
    val uid = (state.gate as Gate.Ready).uid
    val name = FirebaseAuth.getInstance().currentUser?.displayName.orEmpty().ifBlank { email }
    val install = state.settings.installTime
    fun floor(id: String) = com.galmerom.karmielnow.domain.badgeFloor(state.settings.openedAt[id] ?: 0L, install)
    val card = state.liveWeather?.card ?: state.weather?.card
    when (screen) {
        "home" -> HomeScreen(
            rows = homeIconRows(role).map { row ->
                row.map { entry ->
                    val open = { onOpen(entry.screen) }
                    when (entry.screen) {
                        "weather" -> HomeIcon(entry.label, weatherHomeIcon(com.galmerom.karmielnow.domain.homeWeatherIcon(card?.now?.code, card?.day?.rainPct, card?.day?.max, card?.day?.min)), onClick = open)
                        "food" -> HomeIcon(entry.label, com.galmerom.karmielnow.R.drawable.kn_home_restaurants, com.galmerom.karmielnow.domain.badgeLabel(com.galmerom.karmielnow.domain.countNewer(state.placeSeen, floor("food"))), onClick = open)
                        "news" -> HomeIcon(entry.label, com.galmerom.karmielnow.R.drawable.kn_home_news, com.galmerom.karmielnow.domain.badgeLabel(newsBadgeCount(state.news, state.settings.openedAt["news"] ?: 0L, install, now)), onClick = open)
                        "events" -> HomeIcon(entry.label, com.galmerom.karmielnow.R.drawable.kn_home_events, com.galmerom.karmielnow.domain.badgeLabel(com.galmerom.karmielnow.domain.eventBadgeCount(state.events, state.settings.openedAt["events"] ?: 0L, install, now)), onClick = open)
                        "deals" -> HomeIcon(entry.label, com.galmerom.karmielnow.R.drawable.kn_home_deals, com.galmerom.karmielnow.domain.badgeLabel(com.galmerom.karmielnow.domain.countNewer(state.dealSeen, floor("deals"))), onClick = open)
                        "getaway" -> HomeIcon(entry.label, com.galmerom.karmielnow.R.drawable.kn_home_getaway, com.galmerom.karmielnow.domain.badgeLabel(getawayBadge(state, install, now)), onClick = open)
                        "cinema" -> HomeIcon(entry.label, com.galmerom.karmielnow.R.drawable.kn_home_cinema, com.galmerom.karmielnow.domain.badgeLabel(com.galmerom.karmielnow.domain.cinemaBadgeCount(state.cinema, state.settings.openedAt["cinema"] ?: 0L, install)), onClick = open)
                        "trucks" -> HomeIcon(entry.label, com.galmerom.karmielnow.R.drawable.kn_home_foodtrucks, com.galmerom.karmielnow.domain.badgeLabel(com.galmerom.karmielnow.domain.countNewer(state.truckSeen, floor("trucks"))), onClick = open)
                        "report" -> HomeIcon(entry.label, com.galmerom.karmielnow.R.drawable.kn_home_report106, onClick = open)
                        "info" -> HomeIcon(entry.label, com.galmerom.karmielnow.R.drawable.kn_home_info, onClick = open)
                        "shabbat" -> HomeIcon(entry.label, com.galmerom.karmielnow.R.drawable.kn_home_shabbat, onClick = open)
                        "info-protocols" -> HomeIcon(
                            entry.label,
                            com.galmerom.karmielnow.R.drawable.kn_info_protocols,
                            com.galmerom.karmielnow.domain.badgeLabel(
                                freshProtocols(state.protocols, floor("info-protocols"), now),
                            ),
                            onClick = open,
                        )
                        "health" -> HomeIcon(entry.label, com.galmerom.karmielnow.R.drawable.kn_home_health, onClick = open)
                        else -> HomeIcon(entry.label, com.galmerom.karmielnow.R.drawable.kn_home_info, onClick = open)
                    }
                }
            },
        )
        "weather" -> NowScreen(state, now, viewModelRefresh(state))
        "food" -> FoodScreen(uid, email, name, now, state.refreshing, floors["food"] ?: floor("food"), showDeals)
        "news" -> NewsScreen(state, now, floors["news"] ?: floor("news"), onYnetAlerts = onYnetAlerts)
        "artists" -> ArtistsScreen(uid)
        "events" -> EventsScreen(
            state,
            now,
            floors["events"] ?: floor("events"),
            state.settings.seenNewEventIds.toSet(),
            onRememberNew,
        )
        "deals" -> if (showDeals) DealsScreen(floors["deals"] ?: floor("deals")) else Text("אין גישה")
        "report" -> Report106Screen()
        "cinema" -> CinemaScreen(state, now, floors["cinema"] ?: floor("cinema"))
        "trucks" -> TrucksScreen(email, now, state.refreshing, floors["trucks"] ?: floor("trucks"))
        "info" -> InfoMenu { onOpen("info-$it") }
        "info-shabbat" -> ShabbatInfoPage()
        "info-library" -> LibraryInfoPage()
        "info-blood" -> BloodInfoPage()
        "info-protocols" -> ProtocolsPage(state.protocols, state.refreshing)
        "getaway" -> GetawayMenu(state, install, now) { onOpen(it) }
        "out-nature" -> OutingsScreen("nature", joinLists(state.trails, state.outings["nature_report"]), state.refreshing, floors["out-nature"] ?: floor("out-nature"), emptySet(), emptySet(), state.hideNote, onHide, onClearNote)
        "out-park" -> outingPage("park", state, floors["out-park"] ?: floor("out-park"), now, onHide, onClearNote)
        "out-attraction" -> outingPage("attraction", state, floors["out-attraction"] ?: floor("out-attraction"), now, onHide, onClearNote)
        "out-museum" -> outingPage("museum", state, floors["out-museum"] ?: floor("out-museum"), now, onHide, onClearNote)
        "out-farm" -> outingPage("farm", state, floors["out-farm"] ?: floor("out-farm"), now, onHide, onClearNote)
        "out-leisure" -> LeisureFeedScreen(now)
        "out-tour" -> OutingsScreen("tour", state.tours, state.refreshing, floors["out-tour"] ?: floor("out-tour"), emptySet(), emptySet(), state.hideNote, onHide, onClearNote)
        "courses" -> CoursesScreen(state.courses, state.refreshing, floors["courses"] ?: floor("courses"))
        "info-yard" -> YardWastePage()
        "info-terem" -> TeremPage(now)
        "info-pharmacies" -> PharmacyPage(now)
        "info-vet" -> VetPage(now)
        "shabbat" -> ShabbatMenu { id -> onOpen(if (id == "food") "shabbat-food" else "shabbat-$id") }
        "shabbat-food" -> ShabbatScreen(uid, email, name, now, state.refreshing, showDeals)
        "shabbat-supermarket" -> ShabbatServicePage("supermarket", now)
        "shabbat-pharmacy" -> ShabbatServicePage("pharmacy", now)
        "shabbat-leisure" -> ShabbatServicePage("leisure", now)
        // «רפואה» sub-menu; Back drops back to home, and from a child screen
        // opened here Back returns to this sub-menu via the stack. Push deep
        // links set the stack to "home,doctors" / "home,medicines" directly,
        // so Back from those still returns home.
        "health" -> HealthMenu { onOpen(it) }
        "medicines" -> MedicinesScreen(email, uid, role, medRequest, watchId.takeIf { watchKind == "medicine" })
        "doctors" -> DoctorSearchScreen(email, uid, role, docRequest, watchId.takeIf { watchKind != "medicine" })
        else -> Text("אין מסך")
    }
}

@Composable
private fun viewModelRefresh(state: com.galmerom.karmielnow.UiState): () -> Unit {
    val owner = androidx.lifecycle.viewmodel.compose.viewModel<com.galmerom.karmielnow.KarmielNowViewModel>()
    return owner::refreshWeather
}

@Composable
private fun SignInPane(
    signingIn: Boolean,
    error: String?,
    onSignIn: (Context) -> Unit,
) {
    val context = LocalContext.current
    val placeholder = firebasePlaceholder(context)
    Column(
        Modifier.fillMaxSize().padding(28.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("כרמיאל עכשיו", style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center)
        Text(
            "חדשות, התראות, רכבת, מזג אוויר, אירועים וקולנוע.",
            style = MaterialTheme.typography.bodyLarge,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 12.dp, bottom = 28.dp),
        )
        Button(onClick = { onSignIn(context) }, enabled = !signingIn && !placeholder, modifier = Modifier.fillMaxWidth()) {
            Text(if (signingIn) "מתחבר…" else "כניסה עם Google", style = MaterialTheme.typography.titleMedium)
        }
        if (placeholder) {
            Text(
                "חסר רישום של האפליקציה ב-Firebase. צריך להחליף את google-services.json ואז לבנות מחדש.",
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodyLarge,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 16.dp),
            )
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
            "האפליקציה פתוחה רק לגל, לשרון ולילדים.",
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
private fun YnetPermissionRequest(enabled: Boolean) {
    val context = LocalContext.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    LaunchedEffect(enabled) {
        if (!enabled || Build.VERSION.SDK_INT < 33) return@LaunchedEffect
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS,
        ) == PackageManager.PERMISSION_GRANTED
        if (!granted) launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
    }
}

@Composable
private fun GetawayMenu(
    state: com.galmerom.karmielnow.UiState,
    install: Long,
    now: Long,
    onOpen: (String) -> Unit,
) {
    fun floor(id: String) = com.galmerom.karmielnow.domain.badgeFloor(state.settings.openedAt[id] ?: 0L, install)
    fun badge(kind: String): String? = when (kind) {
        "courses" -> com.galmerom.karmielnow.domain.badgeLabel(courseBadge(state, install, now))
        else -> {
            val (items, hidden) = outingBundle(state, kind)
            com.galmerom.karmielnow.domain.badgeLabel(freshOutings(items, hidden, floor(kind), now))
        }
    }
    SubMenuScreen(
        getawayMenu().map { entry ->
            RoundIcon(entry.label, getawayIcon(entry.screen), badge(entry.screen)) { onOpen(entry.screen) }
        },
    )
}

private fun getawayIcon(screen: String): Int = when (screen) {
    "out-nature" -> com.galmerom.karmielnow.R.drawable.kn_out_nature
    "out-park" -> com.galmerom.karmielnow.R.drawable.kn_out_parks
    "out-attraction" -> com.galmerom.karmielnow.R.drawable.kn_out_attractions
    "out-museum" -> com.galmerom.karmielnow.R.drawable.kn_out_museums
    "out-farm" -> com.galmerom.karmielnow.R.drawable.kn_out_farms
    "out-tour" -> com.galmerom.karmielnow.R.drawable.kn_out_tours
    "out-leisure" -> com.galmerom.karmielnow.R.drawable.kn_shabbat_leisure
    "courses" -> com.galmerom.karmielnow.R.drawable.kn_home_courses
    else -> com.galmerom.karmielnow.R.drawable.kn_home_getaway
}

@Composable
private fun outingPage(
    kind: String,
    state: com.galmerom.karmielnow.UiState,
    dotFloor: Long,
    now: Long,
    onHide: (String, String, Boolean) -> Unit,
    onClearNote: () -> Unit,
) {
    val (items, gal, mine) = outingSets(state, kind)
    OutingsScreen(kind, items, state.refreshing, dotFloor, gal, mine, state.hideNote, onHide, onClearNote)
}

private fun getawayBadge(state: com.galmerom.karmielnow.UiState, install: Long, now: Long): Int =
    getawayMenu().sumOf { entry ->
        if (entry.screen == "courses") {
            courseBadge(state, install, now)
        } else {
            val floor = com.galmerom.karmielnow.domain.badgeFloor(state.settings.openedAt[entry.screen] ?: 0L, install)
            val (items, hidden) = outingBundle(state, entry.screen)
            freshOutings(items, hidden, floor, now)
        }
    }

private fun courseBadge(state: com.galmerom.karmielnow.UiState, install: Long, now: Long): Int {
    val floor = com.galmerom.karmielnow.domain.badgeFloor(state.settings.openedAt["courses"] ?: 0L, install)
    return state.courses.orEmpty().count { course ->
        com.galmerom.karmielnow.domain.stillCurrent(course.expireAt, now) && (course.firstSeenAt ?: 0L) > floor
    }
}

private fun freshProtocols(items: List<com.galmerom.karmielnow.domain.Protocol>?, floor: Long, now: Long): Int =
    items.orEmpty().count { item ->
        com.galmerom.karmielnow.domain.stillCurrent(item.expireAt, now) && (item.firstSeenAt ?: 0L) > floor
    }

private fun freshOutings(items: List<com.galmerom.karmielnow.domain.Outing>?, hidden: Set<String>, floor: Long, now: Long): Int =
    items.orEmpty().count { item ->
        com.galmerom.karmielnow.domain.stillCurrent(item.expireAt, now) &&
            item.id !in hidden &&
            (item.firstSeenAt ?: 0L) > floor
    }

private fun outingBundle(state: com.galmerom.karmielnow.UiState, key: String): Pair<List<com.galmerom.karmielnow.domain.Outing>?, Set<String>> {
    val (items, gal, mine) = outingSets(state, key.removePrefix("out-").let { if (it == "nature") "nature" else if (it == "tour") "tour" else it })
    return items to (gal + mine)
}

private fun outingSets(
    state: com.galmerom.karmielnow.UiState,
    kind: String,
): Triple<List<com.galmerom.karmielnow.domain.Outing>?, Set<String>, Set<String>> = when (kind) {
    "nature" -> Triple(joinLists(state.trails, state.outings["nature_report"]), emptySet(), emptySet())
    "tour" -> Triple(state.tours, emptySet(), emptySet())
    "farm" -> Triple(
        joinLists(state.outings["farm"], state.outings["winery"]),
        hiddenOf(state.galHidden, "farm", "winery"),
        hiddenOf(state.myHidden, "farm", "winery"),
    )
    else -> Triple(state.outings[kind], state.galHidden[kind].orEmpty(), state.myHidden[kind].orEmpty())
}

private fun hiddenOf(map: Map<String, Set<String>>, vararg keys: String): Set<String> =
    keys.flatMap { map[it].orEmpty() }.toSet()

private fun joinLists(
    first: List<com.galmerom.karmielnow.domain.Outing>?,
    second: List<com.galmerom.karmielnow.domain.Outing>?,
): List<com.galmerom.karmielnow.domain.Outing>? =
    if (first == null && second == null) null else first.orEmpty() + second.orEmpty()

private fun firebasePlaceholder(context: Context): Boolean {
    val id = context.resources.getIdentifier("google_api_key", "string", context.packageName)
    if (id == 0) return true
    return context.getString(id) == PLACEHOLDER_API_KEY
}
