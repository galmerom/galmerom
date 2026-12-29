package com.galmerom.meetupspeakers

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
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** A LinkedIn link shared into the app (ACTION_SEND). [nonce] makes repeats distinct. */
data class SharedLinkRequest(val text: String, val nonce: Int)

private enum class MainTab(val hebrew: String, val iconRes: Int) {
    SPEAKERS("מרצים", R.drawable.ic_nav_people),
    COMMUNITIES("קהילות", R.drawable.ic_nav_communities),
    RELEVANCE("מעניינים", R.drawable.ic_nav_star),
}

private sealed interface Overlay {
    data class SpeakerDetail(val speakerId: String, val sequenceIds: List<String> = emptyList()) : Overlay
    data class QuickAdd(val initialText: String) : Overlay
    data class CommunityEvents(val communityId: String) : Overlay
}

/**
 * App shell: right-side drawer, bottom navigation (מרצים · קהילות · מעניינים,
 * right to left), and overlay screens. In Hebrew RTL the start side is the
 * RIGHT side, so the drawer opens from the right and the first bottom-nav
 * item sits on the right. System-bar insets are applied on every screen.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AppShell(
    prefs: DisplayPreferences,
    onTheme: (AppThemeId) -> Unit,
    onFontSize: (FontSizeLevel) -> Unit,
    appState: AppState,
    sharedLink: SharedLinkRequest? = null,
) {
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    val uiState by appState.state.collectAsState()
    var tab by remember { mutableStateOf(MainTab.SPEAKERS) }
    var showCategoryManagement by remember { mutableStateOf(false) }
    var showListManagement by remember { mutableStateOf(false) }
    var overlay by remember { mutableStateOf<Overlay?>(null) }
    val listsSelection = remember { ListsScreenSelection() }
    LaunchedEffect(tab) {
        if (tab != MainTab.RELEVANCE) {
            listsSelection.selectedListId = null
            listsSelection.initialApplied = false
            listsSelection.userChose = false
        }
    }
    val speakerListState = remember { SpeakerListState() }

    val context = LocalContext.current
    LaunchedEffect(uiState.speakers, uiState.blocklist) {
        applyPendingCategories(context, uiState.visibleSpeakers) { speakerId, categoryIds ->
            appState.setSpeakerCustomCategories(speakerId, categoryIds)
        }
    }

    LaunchedEffect(sharedLink?.nonce) {
        if (sharedLink != null) {
            overlay = Overlay.QuickAdd(sharedLink.text)
        }
    }

    BackHandler(enabled = overlay != null) { overlay = null }

    val openMenu: () -> Unit = { scope.launch { drawerState.open() } }

    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            ModalDrawerSheet(
                modifier = Modifier.statusBarsPadding().navigationBarsPadding(),
                drawerContainerColor = MaterialTheme.colorScheme.surface,
            ) {
                Column(modifier = Modifier.fillMaxHeight()) {
                SideMenuContent(
                    prefs = prefs,
                    onTheme = onTheme,
                    onFontSize = onFontSize,
                    metaState = uiState.metaState,
                    onManageCategories = {
                        scope.launch { drawerState.close() }
                        showCategoryManagement = true
                    },
                    onManageLists = {
                        scope.launch { drawerState.close() }
                        showListManagement = true
                    },
                    modifier = Modifier.weight(1f),
                )
                AppVersionFooter()
                }
            }
        },
    ) {
        Scaffold(
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            bottomBar = {
                if (overlay == null) {
                    // Default NavigationBar insets keep it above the system navigation bar.
                    // R106-5: explicit light-blue indicator, visible in every theme.
                    Column {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        NavigationBar(
                            containerColor = BottomNavColors.container,
                            tonalElevation = 0.dp,
                        ) {
                            MainTab.entries.forEach { item ->
                                NavigationBarItem(
                                    selected = tab == item,
                                    onClick = { tab = item },
                                    icon = { Icon(painterResource(item.iconRes), contentDescription = item.hebrew) },
                                    label = {
                                        Text(
                                            item.hebrew,
                                            fontWeight = if (tab == item) FontWeight.Bold else FontWeight.Normal,
                                            maxLines = 1,
                                            softWrap = false,
                                        )
                                    },
                                    colors = NavigationBarItemDefaults.colors(
                                        indicatorColor = BottomNavColors.indicator,
                                        selectedIconColor = BottomNavColors.selectedContent,
                                        selectedTextColor = BottomNavColors.selectedContent,
                                        unselectedIconColor = BottomNavColors.unselectedContent,
                                        unselectedTextColor = BottomNavColors.unselectedContent,
                                    ),
                                )
                            }
                        }
                    }
                }
            },
        ) { inner ->
            Box(
                modifier = Modifier
                    .padding(inner)
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background),
            ) {
                Column(modifier = Modifier.fillMaxSize()) {
                    uiState.message?.let { message ->
                        StatusBanner(message)
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
                            horizontalArrangement = Arrangement.End,
                        ) {
                            Text(
                                text = "סגירה",
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier
                                    .clickable { appState.showMessage(null) }
                                    .padding(6.dp),
                            )
                        }
                    }
                    Box(modifier = Modifier.weight(1f)) {
                        when (val current = overlay) {
                            is Overlay.SpeakerDetail -> {
                                val speaker = uiState.speakersById[current.speakerId]
                                if (speaker != null && isVisible(speaker, uiState.blocklist)) {
                                    SpeakerDetailScreen(
                                        speaker = speaker,
                                        appState = appState,
                                        uiState = uiState,
                                        onOpenMenu = openMenu,
                                        onBack = { overlay = null },
                                        sequenceIds = current.sequenceIds,
                                        onNavigate = { id ->
                                            overlay = Overlay.SpeakerDetail(id, current.sequenceIds)
                                        },
                                    )
                                } else {
                                    EmptyMessage("המרצה לא נמצא במאגר.")
                                }
                            }
                            is Overlay.QuickAdd -> QuickAddScreen(
                                uiState = uiState,
                                initialText = current.initialText,
                                appState = appState,
                                onOpenMenu = openMenu,
                                onBack = { overlay = null },
                                onOpenSpeaker = { id -> overlay = Overlay.SpeakerDetail(id) },
                            )
                            is Overlay.CommunityEvents -> {
                                val community = uiState.communities
                                    .firstOrNull { it.id == current.communityId }
                                if (community != null) {
                                    CommunityEventsScreen(
                                        community = community,
                                        uiState = uiState,
                                        appState = appState,
                                        onOpenMenu = openMenu,
                                        onBack = { overlay = null },
                                        onOpenSpeaker = { id, sequence ->
                                            overlay = Overlay.SpeakerDetail(id, sequence)
                                        },
                                    )
                                } else {
                                    EmptyMessage("הקהילה לא נמצאה במאגר.")
                                }
                            }
                            null -> when (tab) {
                                MainTab.SPEAKERS -> SpeakerListScreen(
                                    uiState = uiState,
                                    listState = speakerListState,
                                    onOpenMenu = openMenu,
                                    onAddFromLink = { overlay = Overlay.QuickAdd("") },
                                    onOpenSpeaker = { id, sequence ->
                                        overlay = Overlay.SpeakerDetail(id, sequence)
                                    },
                                    onSetRelevance = { id, relevance ->
                                        appState.setRelevance(id, relevance)
                                    },
                                    onSaveSpeakerLists = { speaker, checked, ids ->
                                        appState.saveSpeakerLists(speaker, checked, ids)
                                    },
                                    onCreateList = { name ->
                                        appState.createSpeakerList(name)
                                    },
                                )
                                MainTab.COMMUNITIES -> CommunitiesScreen(
                                    uiState = uiState,
                                    onOpenMenu = openMenu,
                                    onOpenCommunity = { id ->
                                        overlay = Overlay.CommunityEvents(id)
                                    },
                                )
                                MainTab.RELEVANCE -> RelevanceScreen(
                                    uiState = uiState,
                                    listsSelection = listsSelection,
                                    onOpenMenu = openMenu,
                                    onOpenSpeaker = { id, sequence ->
                                        overlay = Overlay.SpeakerDetail(id, sequence)
                                    },
                                    onSetRelevance = { id, relevance ->
                                        appState.setRelevance(id, relevance)
                                    },
                                    onCreateList = { name ->
                                        appState.createSpeakerList(name)
                                    },
                                    onRenameList = { listId, name ->
                                        appState.renameSpeakerList(listId, name)
                                    },
                                    onDeleteList = { listId ->
                                        appState.deleteSpeakerList(listId)
                                    },
                                    onRemoveFromList = { listId, speakerId ->
                                        appState.setSpeakerListMembership(
                                            listId,
                                            speakerId,
                                            included = false,
                                        )
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showListManagement) {
        ListManagementDialog(
            lists = uiState.speakerLists,
            speakerCounts = uiState.speakerLists.associate { list ->
                list.id to speakersInNamedList(list, uiState.speakers, uiState.blocklist).size
            },
            hiddenListIds = uiState.hiddenSpeakerListIds.toSet(),
            onHide = { list -> appState.hideSpeakerList(list.id) },
            onRestore = { list -> appState.restoreSpeakerList(list.id) },
            onRename = { list, name -> appState.renameSpeakerList(list.id, name) },
            onDelete = { list -> appState.deleteSpeakerList(list.id) },
            onAdd = { name -> appState.createSpeakerList(name) },
            onDismiss = { showListManagement = false },
        )
    }

    if (showCategoryManagement) {
        CategoryManagementDialog(
            builtInDomains = uiState.taxonomy.domains.ifEmpty { Domains.ALL },
            hiddenBuiltInDomains = uiState.hiddenBuiltInDomains,
            customCategories = uiState.customCategories,
            customCounts = uiState.customCategories.associate { category ->
                category.id to visibleSpeakers(uiState.speakers, uiState.blocklist)
                    .count { category.id in it.customCategoryIds }
            },
            builtInCounts = (uiState.taxonomy.domains.ifEmpty { Domains.ALL })
                .associateWith { domain ->
                    visibleSpeakers(uiState.speakers, uiState.blocklist)
                        .count { domain in it.domains }
                },
            onHideBuiltIn = { domain -> appState.hideBuiltInCategory(domain) },
            onRestoreBuiltIn = { domain -> appState.restoreBuiltInCategory(domain) },
            onRenameCustom = { category, name ->
                appState.renameCustomCategory(category.id, name)
            },
            onDeleteCustom = { category ->
                appState.deleteCustomCategory(category.id)
            },
            onAddCustom = { name -> appState.addCustomCategory(name) },
            onDismiss = { showCategoryManagement = false },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SideMenuContent(
    prefs: DisplayPreferences,
    onTheme: (AppThemeId) -> Unit,
    onFontSize: (FontSizeLevel) -> Unit,
    metaState: MetaState,
    onManageCategories: () -> Unit,
    onManageLists: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
    ) {
        Text(
            AppConfig.APP_NAME,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
        )
        Text("הגדרות תצוגה ועדכון", style = MaterialTheme.typography.bodyMedium)
        Spacer(Modifier.height(16.dp))

        Text(
            "ניהול",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth().clickable { onManageLists() }.padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier.size(36.dp).clip(RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center,
            ) { Text("☰", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold) }
            Spacer(Modifier.size(12.dp))
            Text("ניהול רשימות", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        }
        Row(
            modifier = Modifier.fillMaxWidth().clickable { onManageCategories() }.padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier.size(36.dp).clip(RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center,
            ) { Text("▦", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold) }
            Spacer(Modifier.size(12.dp))
            Text("ניהול קטגוריות", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.height(16.dp))

        Text(
            "תצוגה",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(8.dp))
        Text("צבעים", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        FlowRow(
            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            AppThemeId.entries.forEach { theme ->
                val active = theme == prefs.theme
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color(theme.backgroundArgb))
                        .border(
                            width = if (active) 2.dp else 1.dp,
                            color = if (active) Color(theme.accentArgb)
                            else MaterialTheme.colorScheme.outlineVariant,
                            shape = RoundedCornerShape(14.dp),
                        )
                        .clickable { onTheme(theme) }
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                ) {
                    Box(
                        Modifier.size(28.dp).clip(CircleShape)
                            .background(Color(theme.accentArgb)),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (active) Text("✓", color = Color.White, fontWeight = FontWeight.Bold)
                    }
                    Text(
                        theme.hebrew,
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            }
        }
        Spacer(Modifier.height(8.dp))

        Text("גודל גופן", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FontSizeLevel.entries.forEach { level ->
                FilterChip(
                    selected = level == prefs.fontSize,
                    onClick = { onFontSize(level) },
                    label = {
                        Text(
                            level.hebrew,
                            fontSize = (14f * level.scale).sp,
                            maxLines = 1,
                            softWrap = false,
                        )
                    },
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            "כך ייראה הטקסט באפליקציה",
            fontSize = (16f * prefs.fontSize.scale).sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(16.dp))

        Text(
            "עדכון שבועי אוטומטי",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
        )
        Text(text = weeklyUpdateText(metaState), style = MaterialTheme.typography.bodySmall)
    }
}

private fun weeklyUpdateText(metaState: MetaState): String {
    val lines = mutableListOf("המאגר מתעדכן פעם בשבוע בלילה, בין 01:00 ל־06:00 שעון ישראל.")
    metaState.lastWeeklyUpdateAtMillis?.let { millis ->
        val formatted = SimpleDateFormat("dd.MM.yyyy HH:mm", Locale("he", "IL"))
            .format(Date(millis))
        lines += "עדכון אחרון: " + formatted
    }
    if (metaState.lastWeeklyUpdateStatus.isNotBlank()) {
        lines += "מצב העדכון האחרון: " + when (metaState.lastWeeklyUpdateStatus) {
            "ok" -> "הצליח"
            "failed" -> "נכשל"
            else -> metaState.lastWeeklyUpdateStatus
        }
    }
    metaState.speakerCount?.let { lines += "מרצים במאגר: " + it }
    metaState.communityCount?.let { lines += "קהילות במאגר: " + it }
    metaState.newThisWeekCount?.let { lines += "חדשים השבוע: " + it }
    return lines.joinToString("\n")
}
