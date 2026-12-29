package com.galmerom.meetupspeakers

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/**
 * «רשימות»: default «מעניינים», custom named lists, «לא רלוונטיים».
 * [onOpenSpeaker] also receives the ids of the speakers currently shown,
 * in display order, for previous/next navigation in the speaker card.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RelevanceScreen(
    uiState: AppUiState,
    onOpenMenu: () -> Unit,
    onOpenSpeaker: (String, List<String>) -> Unit,
    onSetRelevance: (String, Relevance) -> Unit,
    modifier: Modifier = Modifier,
    onCreateList: (String) -> Unit = {},
    onRenameList: (String, String) -> Unit = { _, _ -> },
    onDeleteList: (String) -> Unit = {},
    onRemoveFromList: (String, String) -> Unit = { _, _ -> },
    listsSelection: ListsScreenSelection = remember { ListsScreenSelection() },
) {
    var tab by remember { mutableStateOf(Relevance.INTERESTING) }
    var search by remember { mutableStateOf("") }
    var selectedListId by remember { mutableStateOf(listsSelection.selectedListId) }
    // 1.1.2: once per visit to the tab, open on the first custom list when
    // Sharon has custom lists (the default «מעניינים» list is unused).
    var initialListApplied by remember { mutableStateOf(listsSelection.initialApplied) }
    var showCreateDialog by remember { mutableStateOf(false) }
    var showRenameDialog by remember { mutableStateOf(false) }
    var showDeleteDialog by remember { mutableStateOf(false) }
    var showListMenu by remember { mutableStateOf(false) }
    val context = LocalContext.current

    val visible = uiState.visibleSpeakers
    val interesting = visible.filter { it.relevance == Relevance.INTERESTING }
    val irrelevant = visible.filter { it.relevance == Relevance.IRRELEVANT }
    // Hidden lists never appear here; if the shown list becomes hidden
    // (also from the other phone) the screen falls back to «מעניינים».
    val activeLists = visibleSpeakerLists(
        uiState.speakerLists,
        uiState.hiddenSpeakerListIds.toSet(),
    )
    val activeList = activeLists.firstOrNull { it.id == selectedListId }
    LaunchedEffect(selectedListId, activeLists, uiState.speakerLists) {
        if (selectedListId != null &&
            uiState.speakerLists.isNotEmpty() &&
            activeLists.none { it.id == selectedListId }
        ) {
            selectedListId = null
        }
    }
    LaunchedEffect(activeLists, initialListApplied) {
        if (!initialListApplied && activeLists.isNotEmpty()) {
            initialListApplied = true
            listsSelection.initialApplied = true
            if (!listsSelection.userChose) {
                selectedListId = initialListsScreenListId(activeLists)
            }
        }
    }
    LaunchedEffect(selectedListId) {
        listsSelection.selectedListId = selectedListId
    }
    val activeSpeakers = when {
        tab == Relevance.IRRELEVANT ->
            sortSpeakers(irrelevant, SpeakerSort.SHARON_RATING)
        activeList != null ->
            speakersInNamedList(activeList, uiState.speakers, uiState.blocklist)
        else -> sortSpeakers(interesting, SpeakerSort.SHARON_RATING)
    }
    // Search index (1.0.6): rebuilt in the background only when the
    // speakers, the blocklist or the custom categories change.
    var searchIndex by remember { mutableStateOf<SpeakerSearchIndex?>(null) }
    LaunchedEffect(uiState.speakers, uiState.blocklist, uiState.customCategories) {
        searchIndex = withContext(Dispatchers.Default) {
            buildSpeakerSearchIndex(
                uiState.speakers,
                uiState.blocklist,
                uiState.customCategories,
            )
        }
    }
    // The text field stays immediate; the query is debounced by 250 ms
    // and runs off the main thread, keeping the previous results while it
    // runs. Switching tab or list syncs the applied search at once.
    var appliedSearch by remember { mutableStateOf(search) }
    LaunchedEffect(search) {
        delay(250)
        appliedSearch = search
    }
    var current by remember { mutableStateOf<List<Speaker>?>(null) }
    var queryGeneration by remember { mutableStateOf(0) }
    val index = searchIndex
    LaunchedEffect(
        index, activeSpeakers, appliedSearch,
        uiState.synonymGroups, uiState.customCategories,
    ) {
        if (index == null) return@LaunchedEffect
        val generation = ++queryGeneration
        val newCurrent = withContext(Dispatchers.Default) {
            searchInList(
                index,
                activeSpeakers,
                appliedSearch,
                uiState.synonymGroups,
                uiState.customCategories,
            )
        }
        if (generation == queryGeneration) {
            current = newCurrent
        }
    }
    val shownSpeakers = current ?: emptyList()
    val listOptions = listOf("מעניינים (" + interesting.size + ")") +
        activeLists.map { list ->
            list.name + " (" +
                speakersInNamedList(list, uiState.speakers, uiState.blocklist).size + ")"
        }
    val activeListName = activeList?.name ?: "מעניינים"
    val activeListCount = if (activeList == null) interesting.size else activeSpeakers.size
    // Ids in the order currently displayed (after search), for prev/next.
    val displayedSpeakerIds = shownSpeakers.map { it.id }

    Column(modifier = modifier.fillMaxSize()) {
        AppTopBar(title = "רשימות", onOpenMenu = onOpenMenu)
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            FilterChip(
                selected = tab == Relevance.INTERESTING,
                onClick = { tab = Relevance.INTERESTING; appliedSearch = search },
                label = {
                    Text(
                        "רשימות",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
            )
            FilterChip(
                selected = tab == Relevance.IRRELEVANT,
                onClick = { tab = Relevance.IRRELEVANT; appliedSearch = search },
                label = {
                    Text(
                        "לא רלוונטיים (" + irrelevant.size + ")",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
            )
        }
        if (tab == Relevance.INTERESTING) {
            // A5: full-width selector on its own row (name + count +
            // chevron), with the blue «שיתוף» button next to it (D1).
            // The selector takes the remaining width, so a long list name
            // ellipsizes instead of wrapping at large font sizes.
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(modifier = Modifier.weight(1f)) {
                    OutlinedButton(
                        onClick = { showListMenu = true },
                        modifier = Modifier.fillMaxWidth(),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                    ) {
                        Text(
                            text = bidi(activeListName),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Start,
                            modifier = Modifier.weight(1f),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "(" + activeListCount + ")",
                            maxLines = 1,
                            softWrap = false,
                        )
                        Spacer(Modifier.width(4.dp))
                        Icon(
                            painter = painterResource(R.drawable.ic_chevron),
                            contentDescription = null,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    DropdownMenu(
                        expanded = showListMenu,
                        onDismissRequest = { showListMenu = false },
                    ) {
                        listOptions.forEachIndexed { index, option ->
                            DropdownMenuItem(
                                text = { Text(option) },
                                onClick = {
                                    showListMenu = false
                                    listsSelection.userChose = true
                                    initialListApplied = true
                                    listsSelection.initialApplied = true
                                    selectedListId = if (index == 0) {
                                        null
                                    } else {
                                        activeLists[index - 1].id
                                    }
                                    appliedSearch = search
                                },
                            )
                        }
                    }
                }
                Button(
                    onClick = {
                        // Share the speakers currently shown (after search).
                        val shareIntent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_SUBJECT, activeListName)
                            putExtra(
                                Intent.EXTRA_TEXT,
                                listShareText(activeListName, shownSpeakers),
                            )
                        }
                        try {
                            context.startActivity(
                                Intent.createChooser(shareIntent, "שיתוף רשימה"),
                            )
                        } catch (e: Exception) {
                            // No app can receive the share; nothing to do.
                        }
                    },
                    enabled = shownSpeakers.isNotEmpty(),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFF1565C0),
                        contentColor = Color.White,
                    ),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_share),
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text("שיתוף", maxLines = 1, softWrap = false)
                }
            }
            // List actions on the row below; the row may wrap as a whole
            // at large font sizes, but a single label never breaks.
            FlowRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedButton(onClick = { showCreateDialog = true }) {
                    Text("+ רשימה חדשה", maxLines = 1, softWrap = false)
                }
                if (activeList != null) {
                    OutlinedButton(onClick = { showRenameDialog = true }) {
                        Text("שינוי שם", maxLines = 1, softWrap = false)
                    }
                    OutlinedButton(onClick = { showDeleteDialog = true }) {
                        Text("מחיקת רשימה", maxLines = 1, softWrap = false)
                    }
                }
            }
        }
        OutlinedTextField(
            value = search,
            onValueChange = { search = it },
            placeholder = {
                Text(
                    "חיפוש ברשימה הזו",
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            },
            singleLine = true,
            maxLines = 1,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
        )
        if (current == null) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                CircularProgressIndicator()
            }
        } else if (shownSpeakers.isEmpty()) {
            EmptyMessage(
                if (tab == Relevance.IRRELEVANT) {
                    "אין מרצים לא רלוונטיים ברשימה הזו"
                } else {
                    "אין מרצים ברשימה הזו"
                },
            )
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(shownSpeakers, key = { it.id }) { speaker ->
                    SpeakerCard(
                        speaker = speaker,
                        customCategoryNames = customCategoryNamesFor(
                            speaker,
                            uiState.customCategories,
                        ),
                        onOpen = { onOpenSpeaker(speaker.id, displayedSpeakerIds) },
                        bottomContent = {
                            // Lists: exactly two buttons. «לא רלוונטיים»
                            // keeps its three existing buttons.
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                OutlinedButton(
                                    onClick = {
                                        onOpenSpeaker(speaker.id, displayedSpeakerIds)
                                    },
                                    modifier = Modifier.weight(1f),
                                    contentPadding = PaddingValues(
                                        horizontal = 4.dp,
                                        vertical = 8.dp,
                                    ),
                                ) {
                                    Text(
                                        "פתיחת כרטיס",
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                if (tab == Relevance.IRRELEVANT) {
                                    OutlinedButton(
                                        onClick = {
                                            onSetRelevance(
                                                speaker.id,
                                                Relevance.INTERESTING,
                                            )
                                        },
                                        modifier = Modifier.weight(1f),
                                        contentPadding = PaddingValues(
                                            horizontal = 4.dp,
                                            vertical = 8.dp,
                                        ),
                                    ) {
                                        Text(
                                            "העברה למעניינים",
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                                OutlinedButton(
                                    onClick = {
                                        val listForRemoval = activeList
                                        if (tab == Relevance.IRRELEVANT ||
                                            listForRemoval == null
                                        ) {
                                            onSetRelevance(speaker.id, Relevance.NONE)
                                        } else {
                                            onRemoveFromList(listForRemoval.id, speaker.id)
                                        }
                                    },
                                    modifier = Modifier.weight(1f),
                                    contentPadding = PaddingValues(
                                        horizontal = 4.dp,
                                        vertical = 8.dp,
                                    ),
                                ) {
                                    Text(
                                        "הסרה",
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        },
                    )
                }
                item { Spacer(Modifier.height(24.dp)) }
            }
        }
    }

    if (showCreateDialog) {
        ListNameDialog(
            title = "רשימה חדשה",
            initialName = "",
            existingNames = listOf("מעניינים") + uiState.speakerLists.map { it.name },
            confirmText = "הוספה",
            onDismiss = { showCreateDialog = false },
            onConfirmName = { name ->
                showCreateDialog = false
                onCreateList(name)
            },
        )
    }
    val renameTarget = activeList
    if (showRenameDialog && renameTarget != null) {
        ListNameDialog(
            title = "שינוי שם רשימה",
            initialName = renameTarget.name,
            existingNames = listOf("מעניינים") +
                uiState.speakerLists.filter { it.id != renameTarget.id }.map { it.name },
            confirmText = "שמירה",
            onDismiss = { showRenameDialog = false },
            onConfirmName = { name ->
                showRenameDialog = false
                onRenameList(renameTarget.id, name)
            },
        )
    }
    val deleteTarget = activeList
    if (showDeleteDialog && deleteTarget != null) {
        OpaqueAppDialog(
            title = "מחיקת רשימה",
            onDismiss = { showDeleteDialog = false },
            confirmText = "מחיקה",
            dismissText = "ביטול",
            onConfirm = {
                showDeleteDialog = false
                selectedListId = null
                onDeleteList(deleteTarget.id)
            },
        ) {
            Text("למחוק את הרשימה? המרצים עצמם לא יימחקו.")
        }
    }
}

/** «קהילות» (mockup 05). */
@Composable
fun CommunitiesScreen(
    uiState: AppUiState,
    onOpenMenu: () -> Unit,
    onOpenCommunity: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var filters by remember { mutableStateOf(CommunityFilters()) }
    val results = remember(uiState.communities, filters) {
        filterCommunities(uiState.communities, filters)
    }

    Column(modifier = modifier.fillMaxSize()) {
        AppTopBar(
            title = "קהילות (" + uiState.communities.size + ")",
            onOpenMenu = onOpenMenu,
        )
        OutlinedTextField(
            value = filters.search,
            onValueChange = { filters = filters.copy(search = it) },
            placeholder = { Text("חיפוש קהילה, עיר או נושא") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            val regionOptions = listOf("הכל") + CommunityFilters.REGIONS
            CompactDropdown(
                label = "אזור",
                valueText = filters.region ?: "הכל",
                options = regionOptions,
                onSelect = { index ->
                    filters = filters.copy(region = if (index == 0) null else regionOptions[index])
                },
            )
            val topicOptions = listOf("הכל") + Domains.ALL
            CompactDropdown(
                label = "נושא",
                valueText = filters.topic ?: "הכל",
                options = topicOptions,
                onSelect = { index ->
                    filters = filters.copy(topic = if (index == 0) null else topicOptions[index])
                },
            )
            val sourceOptions = listOf("הכל") + CommunityFilters.SOURCES
            CompactDropdown(
                label = "מקור",
                valueText = filters.source ?: "הכל",
                options = sourceOptions,
                onSelect = { index ->
                    filters = filters.copy(source = if (index == 0) null else sourceOptions[index])
                },
            )
            CompactDropdown(
                label = "⇅ מיון",
                valueText = filters.sort.hebrew,
                options = CommunitySort.entries.map { it.hebrew },
                onSelect = { index -> filters = filters.copy(sort = CommunitySort.entries[index]) },
            )
        }
        if (results.isEmpty()) {
            EmptyMessage(
                if (uiState.status.kind == RepoStatusKind.LOADING) {
                    "טוען קהילות…"
                } else {
                    "אין קהילות שמתאימות לסינון"
                },
            )
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(results, key = { it.id }) { community ->
                    CommunityCard(
                        community = community,
                        onOpen = { onOpenCommunity(community.id) },
                    )
                }
                item { Spacer(Modifier.height(24.dp)) }
            }
        }
    }
}

@Composable
private fun CommunityCard(community: Community, onOpen: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth().clickable { onOpen() },
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(16.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.Top,
        ) {
            InitialsCircle(name = community.name, size = 56.dp)
            Column(
                modifier = Modifier.weight(1f).padding(horizontal = 10.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = bidi(community.name),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
                if (community.locationText.isNotBlank()) {
                    Text(
                        text = community.locationText,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                // A4: calm, muted grey-blue tags, cohesive across cards;
                // the source tag uses the same calm style.
                TagFlow {
                    community.topics.forEach { topic ->
                        TagChip(
                            text = topic,
                            container = Color(0xFFEEF2F7),
                            content = Color(0xFF546E7A),
                        )
                    }
                    if (community.source.isNotBlank()) {
                        TagChip(
                            text = community.source,
                            container = Color(0xFFEEF2F7),
                            content = Color(0xFF546E7A),
                        )
                    }
                }
            }
            // A4: light-blue pill «N אירועים» + chevron on one line,
            // replacing the green square. The chevron points left, the
            // forward direction in RTL.
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(Color(0xFFE3F2FD))
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = community.eventsCount.toString() + " אירועים",
                    color = Color(0xFF1565C0),
                    fontWeight = FontWeight.Bold,
                    style = MaterialTheme.typography.labelMedium,
                    maxLines = 1,
                    softWrap = false,
                )
                Icon(
                    painter = painterResource(R.drawable.ic_chevron),
                    contentDescription = null,
                    tint = Color(0xFF1565C0),
                    modifier = Modifier
                        .size(16.dp)
                        .graphicsLayer { rotationZ = 90f },
                )
            }
        }
    }
}

/**
 * Meetups of one community. [onOpenSpeaker] also receives the ids of the
 * tapped event's speakers, in display order, for prev/next navigation.
 * No speaker-status chips or status filters here (not approved, B).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CommunityEventsScreen(
    community: Community,
    uiState: AppUiState,
    appState: AppState,
    onOpenMenu: () -> Unit,
    onBack: () -> Unit,
    onOpenSpeaker: (String, List<String>) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    LaunchedEffect(community.id) { appState.loadEvents(community.id) }
    val events = uiState.eventsByCommunity[community.id]
    val speakersById = remember(uiState.speakers) { uiState.speakersById }

    Column(modifier = modifier.fillMaxSize()) {
        AppTopBar(
            title = "מיטאפים של הקהילה",
            onOpenMenu = onOpenMenu,
            action = {
                // B1: circular back button (white circle, subtle border,
                // arrow pointing right in RTL) instead of a text button.
                IconButton(
                    onClick = onBack,
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(Color.White)
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_chevron),
                        contentDescription = "חזרה",
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier
                            .size(24.dp)
                            .graphicsLayer { rotationZ = -90f },
                    )
                }
            },
        )
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // B1: soft-blue rounded header card with a compact outlined
            // «דף הקהילה» button and a green events pill.
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = Color(0xFFEEF4FC)),
                shape = RoundedCornerShape(20.dp),
                elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        InitialsCircle(name = community.name, size = 56.dp)
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = bidi(community.name),
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                            )
                            if (community.locationText.isNotBlank()) {
                                Text(
                                    text = community.locationText,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        if (community.url.isNotBlank()) {
                            OutlinedButton(
                                onClick = { openUrl(context, community.url) },
                                contentPadding = PaddingValues(
                                    horizontal = 12.dp,
                                    vertical = 6.dp,
                                ),
                            ) {
                                Text("דף הקהילה", maxLines = 1, softWrap = false)
                                Spacer(Modifier.width(6.dp))
                                Icon(
                                    painter = painterResource(R.drawable.ic_external),
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                        }
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(StatusColors.meetupCountCircle)
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = community.eventsCount.toString() +
                                    " אירועים בשנתיים האחרונות",
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                style = MaterialTheme.typography.labelMedium,
                                maxLines = 1,
                                softWrap = false,
                            )
                        }
                    }
                }
            }
            when {
                events == null -> EmptyMessage("טוען מיטאפים…")
                events.isEmpty() -> EmptyMessage("אין מיטאפים רשומים לקהילה הזו")
                else -> events.forEach { event ->
                    EventCard(
                        event = event,
                        speakers = eventSpeakers(event, speakersById, uiState.blocklist),
                        onOpenSpeaker = onOpenSpeaker,
                    )
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

/**
 * B2 compact event card: one top row with the boxed date, the city and
 * the «דף האירוע» button; the title below; then the speaker chips.
 * Tapping a chip opens the speaker with this event's speakers as the
 * prev/next sequence.
 */
@Composable
private fun EventCard(
    event: CommunityEvent,
    speakers: List<Speaker>,
    onOpenSpeaker: (String, List<String>) -> Unit,
) {
    val context = LocalContext.current
    val eventSpeakerIds = speakers.map { it.id }
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(16.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                val dateText = formatDateDisplay(event.date)
                if (dateText.isNotBlank()) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color(0xFFE3F2FD))
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = dateText,
                            color = Color(0xFF1565C0),
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.labelLarge,
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                }
                Text(
                    text = event.city,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (event.url.isNotBlank()) {
                    OutlinedButton(
                        onClick = { openUrl(context, event.url) },
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    ) {
                        Text("דף האירוע", maxLines = 1, softWrap = false)
                        Spacer(Modifier.width(4.dp))
                        Icon(
                            painter = painterResource(R.drawable.ic_external),
                            contentDescription = null,
                            modifier = Modifier.size(15.dp),
                        )
                    }
                }
            }
            if (event.title.isNotBlank()) {
                Text(
                    text = event.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                )
            }
            if (speakers.isEmpty()) {
                Text(
                    text = "לא זוהו מרצים באירוע",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                TagFlow {
                    speakers.forEach { speaker ->
                        FilterChip(
                            selected = false,
                            onClick = { onOpenSpeaker(speaker.id, eventSpeakerIds) },
                            label = {
                                Text(
                                    text = bidi(speaker.name),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            },
                        )
                    }
                }
            }
        }
    }
}

/**
 * «רשימות» selection kept in the app shell (1.1.2), so opening a speaker
 * card and coming back keeps the chosen list. Reset when leaving the tab,
 * so each new visit applies the initial selection again.
 */
class ListsScreenSelection {
    var selectedListId: String? = null
    var initialApplied: Boolean = false
    var userChose: Boolean = false
}
