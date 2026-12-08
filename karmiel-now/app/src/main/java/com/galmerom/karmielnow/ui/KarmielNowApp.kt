@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.galmerom.karmielnow.ui

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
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
import com.galmerom.karmielnow.domain.newsBadgeCount
import com.galmerom.karmielnow.domain.newsForFeed
import com.galmerom.karmielnow.domain.railForFeed
import com.galmerom.karmielnow.domain.unreadCount
import com.galmerom.karmielnow.ui.theme.KarmielNowTheme
import kotlinx.coroutines.launch

private fun screenTitle(id: String): String = when (id) {
    "home" -> "כרמיאל עכשיו"
    "weather" -> "מזג אוויר"
    "food" -> "מסעדות"
    "news" -> "חדשות"
    "events" -> "אירועים"
    "deals" -> "מבצעים"
    "report" -> "דיווח לעירייה"
    "cinema" -> "קולנוע"
    "trucks" -> "פודטראקים"
    "info", "info-yard", "info-terem", "info-pharmacies", "info-vet" -> "מידע"
    "shabbat", "shabbat-food", "shabbat-super", "shabbat-pharm", "shabbat-leisure" -> "פתוח בשבת"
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
            is Gate.Ready -> Home(viewModel = viewModel, email = gate.email, notice = notice)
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
private fun Home(viewModel: KarmielNowViewModel, email: String, notice: com.galmerom.karmielnow.domain.YnetNotice?) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val snackbar = androidx.compose.runtime.remember { SnackbarHostState() }
    var stackRaw by rememberSaveable { mutableStateOf("home") }
    val stack = stackRaw.split(',').filter { it.isNotBlank() }
    val screen = stack.last()
    val now = System.currentTimeMillis()
    val medId by MedInbox.requestId.collectAsStateWithLifecycle()
    val docId by DocInbox.requestId.collectAsStateWithLifecycle()
    var floors by androidx.compose.runtime.remember { mutableStateOf(mapOf<String, Long>()) }
    LaunchedEffect(medId) {
        if (!medId.isNullOrBlank() && com.galmerom.karmielnow.domain.isMedUser(email)) stackRaw = "home,medicines"
    }
    LaunchedEffect(docId) {
        if (!docId.isNullOrBlank()) stackRaw = "home,doctors"
    }
    LaunchedEffect(screen) {
        if (screen != "home") floors = floors + (screen to viewModel.markOpened(screen))
    }
    if (stack.size > 1 && notice == null) BackHandler { stackRaw = stack.dropLast(1).joinToString(",") }
    LaunchedEffect(Unit) {
        viewModel.toasts.collect { snackbar.showSnackbar(it) }
    }
    ModalNavigationDrawer(
        drawerState = drawerState,
        gesturesEnabled = screen == "home",
        drawerContent = {
            ModalDrawerSheet {
                SideMenu(
                    settings = state.settings,
                    email = email,
                    onTheme = viewModel::setTheme,
                    onFont = viewModel::setFont,
                    onYnetAlerts = viewModel::setYnetAlerts,
                    onSignOut = {
                        scope.launch { drawerState.close() }
                        viewModel.signOut()
                    },
                )
            }
        },
    ) {
        Scaffold(
            snackbarHost = { SnackbarHost(snackbar) },
            topBar = {
                TopAppBar(
                    title = { Text(if (notice != null) "ynet כרמיאל" else screenTitle(screen)) },
                    navigationIcon = {
                        if (screen == "home") {
                            IconButton(onClick = { scope.launch { drawerState.open() } }) {
                                Icon(Icons.Filled.Menu, contentDescription = "תפריט")
                            }
                        } else {
                            TextButton(onClick = { stackRaw = stack.dropLast(1).joinToString(",") }) { Text("חזרה") }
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
                            now = now,
                            floors = floors,
                            medRequest = medId,
                            docRequest = docId,
                            onOpen = { id -> stackRaw = (stack + id).joinToString(",") },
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
    now: Long,
    floors: Map<String, Long>,
    medRequest: String?,
    docRequest: String?,
    onOpen: (String) -> Unit,
) {
    val uid = (state.gate as Gate.Ready).uid
    val name = FirebaseAuth.getInstance().currentUser?.displayName.orEmpty().ifBlank { email }
    val install = state.settings.installTime
    fun floor(id: String) = com.galmerom.karmielnow.domain.badgeFloor(state.settings.openedAt[id] ?: 0L, install)
    val card = state.liveWeather?.card ?: state.weather?.card
    when (screen) {
        "home" -> HomeScreen(
            rows = listOf(
                listOf(
                    HomeIcon("מזג אוויר", weatherHomeIcon(com.galmerom.karmielnow.domain.homeWeatherIcon(card?.now?.code, card?.day?.rainPct, card?.day?.max, card?.day?.min))) { onOpen("weather") },
                    HomeIcon("מסעדות", com.galmerom.karmielnow.R.drawable.kn_home_restaurants, com.galmerom.karmielnow.domain.badgeLabel(com.galmerom.karmielnow.domain.countNewer(state.placeSeen, floor("food")))) { onOpen("food") },
                    HomeIcon("חדשות", com.galmerom.karmielnow.R.drawable.kn_home_news, com.galmerom.karmielnow.domain.badgeLabel(newsBadgeCount(state.news, state.settings.openedAt["news"] ?: 0L, install, now))) { onOpen("news") },
                ),
                listOf(
                    HomeIcon("אירועים", com.galmerom.karmielnow.R.drawable.kn_home_events, com.galmerom.karmielnow.domain.badgeLabel(com.galmerom.karmielnow.domain.eventBadgeCount(state.events, state.settings.openedAt["events"] ?: 0L, install, now))) { onOpen("events") },
                    HomeIcon("מבצעים", com.galmerom.karmielnow.R.drawable.kn_home_deals, com.galmerom.karmielnow.domain.badgeLabel(com.galmerom.karmielnow.domain.countNewer(state.dealSeen, floor("deals")))) { onOpen("deals") },
                    HomeIcon("דיווח לעירייה", com.galmerom.karmielnow.R.drawable.kn_home_report106) { onOpen("report") },
                ),
                listOf(
                    HomeIcon("קולנוע", com.galmerom.karmielnow.R.drawable.kn_home_cinema, com.galmerom.karmielnow.domain.badgeLabel(com.galmerom.karmielnow.domain.cinemaBadgeCount(state.cinema, state.settings.openedAt["cinema"] ?: 0L, install))) { onOpen("cinema") },
                    HomeIcon("פודטראקים", com.galmerom.karmielnow.R.drawable.kn_home_foodtrucks, com.galmerom.karmielnow.domain.badgeLabel(com.galmerom.karmielnow.domain.countNewer(state.truckSeen, floor("trucks")))) { onOpen("trucks") },
                    HomeIcon("מידע", com.galmerom.karmielnow.R.drawable.kn_home_info) { onOpen("info") },
                ),
                listOf(
                    HomeIcon("פתוח בשבת", com.galmerom.karmielnow.R.drawable.kn_home_shabbat) { onOpen("shabbat") },
                    HomeIcon("תרופות", com.galmerom.karmielnow.R.drawable.kn_home_medicines) { onOpen("medicines") },
                    HomeIcon("חיפוש רופא", com.galmerom.karmielnow.R.drawable.kn_home_doctors) { onOpen("doctors") },
                ),
            ),
        )
        "weather" -> NowScreen(state, now, viewModelRefresh(state))
        "food" -> FoodScreen(uid, email, name, now, state.refreshing, floors["food"] ?: floor("food"))
        "news" -> NewsScreen(state, now, floors["news"] ?: floor("news"))
        "events" -> EventsScreen(state, now, floors["events"] ?: floor("events"))
        "deals" -> DealsScreen(floors["deals"] ?: floor("deals"))
        "report" -> Report106Screen()
        "cinema" -> CinemaScreen(state, now, floors["cinema"] ?: floor("cinema"))
        "trucks" -> TrucksScreen(email, now, state.refreshing, floors["trucks"] ?: floor("trucks"))
        "info" -> InfoMenu { onOpen("info-$it") }
        "info-yard" -> YardWastePage()
        "info-terem" -> TeremPage(now)
        "info-pharmacies" -> PharmacyPage(now)
        "info-vet" -> VetPage(now)
        "shabbat" -> ShabbatMenu { id -> onOpen(if (id == "food") "shabbat-food" else "shabbat-$id") }
        "shabbat-food" -> ShabbatScreen(uid, email, name, now, state.refreshing)
        "shabbat-supermarket" -> ShabbatServicePage("supermarket", now)
        "shabbat-pharmacy" -> ShabbatServicePage("pharmacy", now)
        "shabbat-leisure" -> ShabbatServicePage("leisure", now)
        "medicines" -> MedicinesScreen(email, uid, medRequest)
        "doctors" -> DoctorSearchScreen(email, uid, docRequest)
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

private fun firebasePlaceholder(context: Context): Boolean {
    val id = context.resources.getIdentifier("google_api_key", "string", context.packageName)
    if (id == 0) return true
    return context.getString(id) == PLACEHOLDER_API_KEY
}
