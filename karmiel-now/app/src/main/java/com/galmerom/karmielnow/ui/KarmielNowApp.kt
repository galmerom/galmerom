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
import com.galmerom.karmielnow.domain.eventsForFeed
import com.galmerom.karmielnow.domain.filmTime
import com.galmerom.karmielnow.domain.newsForFeed
import com.galmerom.karmielnow.domain.railForFeed
import com.galmerom.karmielnow.domain.unreadCount
import com.galmerom.karmielnow.ui.theme.KarmielNowTheme
import kotlinx.coroutines.launch

private enum class Tab(val label: String, val icon: ImageVector) {
    Now("עכשיו", Icons.Outlined.WbSunny),
    News("חדשות", Icons.Outlined.Article),
    Events("אירועים", Icons.Outlined.Event),
    Cinema("קולנוע", Icons.Outlined.Movie),
    Food("אוכל", Icons.Outlined.Restaurant),
    Shabbat("פתוח בשבת", Icons.Outlined.Nightlight),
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
    var tabName by rememberSaveable { mutableStateOf(Tab.Now.name) }
    var showTrucks by rememberSaveable { mutableStateOf(false) }
    val tab = Tab.valueOf(tabName)
    val now = System.currentTimeMillis()
    if (showTrucks && notice == null) {
        BackHandler { showTrucks = false }
    }
    LaunchedEffect(Unit) {
        viewModel.toasts.collect { snackbar.showSnackbar(it) }
    }
    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            ModalDrawerSheet {
                SideMenu(
                    settings = state.settings,
                    email = email,
                    onTheme = viewModel::setTheme,
                    onFont = viewModel::setFont,
                    onYnetAlerts = viewModel::setYnetAlerts,
                    onTrucks = {
                        scope.launch { drawerState.close() }
                        showTrucks = true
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
            snackbarHost = { SnackbarHost(snackbar) },
            topBar = {
                TopAppBar(
                    title = {
                        Text(
                            when {
                                notice != null -> "ynet כרמיאל"
                                showTrucks -> "פודטראקים"
                                else -> tab.label
                            },
                        )
                    },
                    navigationIcon = {
                        IconButton(onClick = { scope.launch { drawerState.open() } }) {
                            Icon(Icons.Filled.Menu, contentDescription = "תפריט")
                        }
                    },
                    actions = {
                        IconButton(
                            onClick = { viewModel.refresh(userInitiated = true) },
                            enabled = !state.refreshing,
                        ) {
                            Icon(Icons.Filled.Refresh, contentDescription = "רענון")
                        }
                    },
                )
            },
            bottomBar = {
                NavigationBar {
                    Tab.entries.forEach { item ->
                        NavItem(
                            tab = item,
                            selected = tab == item,
                            unread = unreadFor(item, state, now),
                            onClick = {
                                showTrucks = false
                                tabName = item.name
                            },
                        )
                    }
                }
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
                    } else if (showTrucks) {
                        TrucksScreen(email = email, now = now, refreshTick = state.refreshing)
                    } else when (tab) {
                        Tab.Now -> NowScreen(
                            state = state,
                            now = now,
                            onRefreshWeather = viewModel::refreshWeather,
                            onAnchor = { id, offset -> viewModel.saveAnchor("now", id, offset) },
                            onMarkRead = viewModel::markRead,
                            onTrucks = { showTrucks = true },
                        )
                        Tab.News -> NewsScreen(
                            state = state,
                            now = now,
                            onAnchor = { id, offset -> viewModel.saveAnchor(FEED_NEWS, id, offset) },
                            onMarkRead = viewModel::markRead,
                        )
                        Tab.Events -> EventsScreen(
                            state = state,
                            now = now,
                            onAnchor = { id, offset -> viewModel.saveAnchor(FEED_EVENTS, id, offset) },
                            onMarkRead = viewModel::markRead,
                        )
                        Tab.Cinema -> CinemaScreen(
                            state = state,
                            now = now,
                            onAnchor = { id, offset -> viewModel.saveAnchor(FEED_CINEMA, id, offset) },
                            onMarkRead = viewModel::markRead,
                        )
                        Tab.Food -> FoodScreen(
                            uid = (state.gate as Gate.Ready).uid,
                            email = email,
                            displayName = FirebaseAuth.getInstance().currentUser?.displayName.orEmpty().ifBlank { email },
                            now = now,
                            refreshTick = state.refreshing,
                        )
                        Tab.Shabbat -> ShabbatScreen(
                            uid = (state.gate as Gate.Ready).uid,
                            email = email,
                            displayName = FirebaseAuth.getInstance().currentUser?.displayName.orEmpty().ifBlank { email },
                            now = now,
                            refreshTick = state.refreshing,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RowScope.NavItem(tab: Tab, selected: Boolean, unread: Int, onClick: () -> Unit) {
    NavigationBarItem(
        selected = selected,
        onClick = onClick,
        icon = {
            if (unread > 0) {
                BadgedBox(badge = { Badge() }) {
                    Icon(tab.icon, contentDescription = tab.label)
                }
            } else {
                Icon(tab.icon, contentDescription = tab.label)
            }
        },
        label = { Text(tab.label) },
    )
}

private fun unreadFor(tab: Tab, state: com.galmerom.karmielnow.UiState, now: Long): Int = when (tab) {
    Tab.Now -> {
        val alerts = unreadCount(alertsForFeed(state.alerts, now).map { it.postedAt }, state.cursors["alerts"] ?: 0L)
        val rail = unreadCount(railForFeed(state.news, now).map { it.publishedAt }, state.cursors["rail"] ?: 0L)
        alerts + rail
    }
    Tab.News -> unreadCount(newsForFeed(state.news, now).map { it.publishedAt }, state.cursors[FEED_NEWS] ?: 0L)
    Tab.Events -> unreadCount(
        eventsForFeed(state.events, now, showHidden = false, tier = null).map { it.startAt },
        state.cursors[FEED_EVENTS] ?: 0L,
    )
    Tab.Cinema -> {
        val lists = cinemaLists(state.cinema, now, showKiryon = false, showCinemall = false)
        unreadCount((lists.regular + lists.special).map { filmTime(it) }, state.cursors[FEED_CINEMA] ?: 0L)
    }
    Tab.Food, Tab.Shabbat -> 0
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
