package com.galmerom.meetupspeakers

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/** «רשימות»: default «מעניינים», custom named lists, «לא רלוונטיים». */
@Composable
fun RelevanceScreen(
    uiState: AppUiState,
    onOpenMenu: () -> Unit,
    onOpenSpeaker: (String) -> Unit,
    onSetRelevance: (String, Relevance) -> Unit,
    modifier: Modifier = Modifier,
    onCreateList: (String) -> Unit = {},
    onRenameList: (String, String) -> Unit = { _, _ -> },
    onDeleteList: (String) -> Unit = {},
    onRemoveFromList: (String, String) -> Unit = { _, _ -> },
) {
    var tab by remember { mutableStateOf(Relevance.INTERESTING) }
    var search by remember { mutableStateOf("") }
    var selectedListId by remember { mutableStateOf<String?>(null) }
    var showCreateDialog by remember { mutableStateOf(false) }
    var showRenameDialog by remember { mutableStateOf(false) }
    var showDeleteDialog by remember { mutableStateOf(false) }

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
    val activeListLabel = if (activeList == null) {
        "מעניינים (" + interesting.size + ")"
    } else {
        activeList.name + " (" + activeSpeakers.size + ")"
    }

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
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 12.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CompactDropdown(
                    label = "רשימה",
                    valueText = activeListLabel,
                    options = listOptions,
                    onSelect = { index ->
                        selectedListId = if (index == 0) {
                            null
                        } else {
                            activeLists[index - 1].id
                        }
                        appliedSearch = search
                    },
                )
                OutlinedButton(onClick = { showCreateDialog = true }) {
                    Text(
                        "+ רשימה חדשה",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (activeList != null) {
                    OutlinedButton(onClick = { showRenameDialog = true }) {
                        Text(
                            "שינוי שם",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    OutlinedButton(onClick = { showDeleteDialog = true }) {
                        Text(
                            "מחיקת רשימה",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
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
                        onOpen = { onOpenSpeaker(speaker.id) },
                        bottomContent = {
                            // Lists: exactly two buttons. «לא רלוונטיים»
                            // keeps its three existing buttons.
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                OutlinedButton(
                                    onClick = { onOpenSpeaker(speaker.id) },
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
                TagFlow {
                    community.topics.forEach { topic ->
                        TagChip(
                            text = topic,
                            container = MaterialTheme.colorScheme.primaryContainer,
                            content = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                    }
                    if (community.source.isNotBlank()) {
                        TagChip(
                            text = community.source,
                            container = Color(0xFFE3F2FD),
                            content = Color(0xFF1565C0),
                        )
                    }
                }
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(StatusColors.meetupCountCircle)
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = community.eventsCount.toString(),
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 18.sp,
                    )
                }
                Text("אירועים", style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}

/** Meetups of one community (mockup 06). */
@Composable
fun CommunityEventsScreen(
    community: Community,
    uiState: AppUiState,
    appState: AppState,
    onOpenMenu: () -> Unit,
    onBack: () -> Unit,
    onOpenSpeaker: (String) -> Unit,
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
                OutlinedButton(onClick = onBack) { Text("חזרה ›") }
            },
        )
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 8.dp),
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
                    Text(
                        text = community.eventsCount.toString() + " אירועים בשנתיים האחרונות",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
            if (community.url.isNotBlank()) {
                Button(onClick = { openUrl(context, community.url) }) {
                    Text("דף הקהילה")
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

@Composable
private fun EventCard(
    event: CommunityEvent,
    speakers: List<Speaker>,
    onOpenSpeaker: (String) -> Unit,
) {
    val context = LocalContext.current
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
            if (event.title.isNotBlank()) {
                Text(
                    text = event.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                )
            }
            val meta = listOf(formatDateDisplay(event.date), event.city)
                .filter { it.isNotBlank() }
                .joinToString(" · ")
            if (meta.isNotBlank()) {
                Text(
                    text = meta,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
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
                            onClick = { onOpenSpeaker(speaker.id) },
                            label = { Text(bidi(speaker.name)) },
                        )
                    }
                }
            }
            if (event.url.isNotBlank()) {
                OutlinedButton(onClick = { openUrl(context, event.url) }) {
                    Text("דף האירוע")
                }
            }
        }
    }
}
