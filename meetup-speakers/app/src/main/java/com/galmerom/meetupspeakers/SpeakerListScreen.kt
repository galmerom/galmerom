package com.galmerom.meetupspeakers

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.IconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/** Long-press explanation on the search bar (1.0.7, Gal's request). */
const val SEARCH_COMMA_TIP =
    "ניתן להכניס מילים מרובות מופרדות בפסיק כדי לחפש מספר מונחים ביחד."

/** 1.0.8 (Gal's request): comma-separated words are OR by default; the long-press dialog lets the user switch to AND. */
const val SEARCH_MODE_CHOICE_TITLE = "סוג החיפוש למילים מופרדות בפסיק"
const val SEARCH_MODE_ANY_LABEL = "לפחות אחת (OR)"
const val SEARCH_MODE_ANY_HINT = "מספיק שאחת המילים תופיע (ברירת מחדל)"
const val SEARCH_MODE_ALL_LABEL = "כל המילים (AND)"
const val SEARCH_MODE_ALL_HINT = "כל המילים חייבות להופיע"

/**
 * Detects a long press without consuming any pointer event
 * ([PointerEventPass.Initial] observation only), so the text field keeps
 * receiving every touch: normal tap, typing, selection and paste are
 * unchanged. The tip is shown when the finger is released after a long
 * press, so it cannot be dismissed by that same touch.
 */
@Composable
private fun Modifier.searchLongPressTip(onLongPress: () -> Unit): Modifier {
    val currentOnLongPress by rememberUpdatedState(onLongPress)
    return pointerInput(Unit) {
        awaitPointerEventScope {
            while (true) {
                awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                val releasedEarly = withTimeoutOrNull(
                    viewConfiguration.longPressTimeoutMillis,
                ) {
                    var released = false
                    while (!released) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        if (event.changes.any { it.changedToUpIgnoreConsumed() }) {
                            released = true
                        }
                    }
                    true
                }
                if (releasedEarly == null) {
                    var released = false
                    while (!released) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        if (event.changes.any { it.changedToUpIgnoreConsumed() }) {
                            released = true
                        }
                    }
                    currentOnLongPress()
                }
            }
        }
    }
}

/** List UI state kept in the shell, so returning from a card does not reset or jump. */
class SpeakerListState {
    var filters by mutableStateOf(SpeakerFilters())
    var keywordState by mutableStateOf(KeywordState())
    var sort by mutableStateOf(SpeakerSort.SHARON_RATING)
    val listState = LazyListState()

    /**
     * Last sort/filters/keyword the list was shown with, remembered outside
     * composition. The screen scrolls to the top only when the current values
     * differ from these, so returning from a speaker card or switching tabs
     * and coming back keeps the scroll position. Null until first shown.
     */
    var rememberedSort: SpeakerSort? = null
    var rememberedFilters: SpeakerFilters? = null
    var rememberedKeywordState: KeywordState? = null

    /**
     * Last query results, kept outside composition so returning from a
     * speaker card shows them at once and a background query never causes
     * a blank flash. Null until the first query finishes.
     */
    var results by mutableStateOf<List<SpeakerSearchResult>?>(null)

    /** Cached search index and the exact inputs it was built from. */
    var cachedSearchIndex: SpeakerSearchIndex? = null
    var cachedIndexSpeakers: List<Speaker>? = null
    var cachedIndexBlocklist: Blocklist? = null
    var cachedIndexCategories: List<CustomCategory>? = null
}

/**
 * Speaker list (mockups 01 + 08, locked decisions win):
 * one filter-dropdown row, keyword search BELOW it, count + sort, cards.
 */
@Composable
fun SpeakerListScreen(
    uiState: AppUiState,
    listState: SpeakerListState,
    onOpenMenu: () -> Unit,
    onOpenSpeaker: (String) -> Unit,
    onSetRelevance: (String, Relevance) -> Unit,
    onResetRelevance: () -> Unit,
    modifier: Modifier = Modifier,
    onSaveSpeakerLists: (Speaker, Boolean, Set<String>) -> Unit = { _, _, _ -> },
    onCreateList: (String) -> Unit = {},
) {
    var showResetDialog by remember { mutableStateOf(false) }
    var showSearchTip by remember { mutableStateOf(false) }
    val keyboardController = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    var listsDialogSpeakerId by remember { mutableStateOf<String?>(null) }
    val filters = listState.filters
    val keywordState = listState.keywordState

    // Search index (1.0.6): rebuilt in the background only when the
    // speakers, the blocklist or the custom categories change.
    var searchIndex by remember {
        mutableStateOf(
            if (listState.cachedIndexSpeakers === uiState.speakers &&
                listState.cachedIndexBlocklist === uiState.blocklist &&
                listState.cachedIndexCategories === uiState.customCategories
            ) {
                listState.cachedSearchIndex
            } else {
                null
            },
        )
    }
    LaunchedEffect(uiState.speakers, uiState.blocklist, uiState.customCategories) {
        if (listState.cachedIndexSpeakers === uiState.speakers &&
            listState.cachedIndexBlocklist === uiState.blocklist &&
            listState.cachedIndexCategories === uiState.customCategories &&
            listState.cachedSearchIndex != null
        ) {
            searchIndex = listState.cachedSearchIndex
            return@LaunchedEffect
        }
        val built = withContext(Dispatchers.Default) {
            buildSpeakerSearchIndex(
                uiState.speakers,
                uiState.blocklist,
                uiState.customCategories,
            )
        }
        listState.cachedSearchIndex = built
        listState.cachedIndexSpeakers = uiState.speakers
        listState.cachedIndexBlocklist = uiState.blocklist
        listState.cachedIndexCategories = uiState.customCategories
        searchIndex = built
    }

    // The text field is bound directly to keywordState.text, so typing is
    // immediate; the query uses the debounced state below. Immediate
    // actions (filters, sort, mode toggle, chip removal, the × clear,
    // «איפוס») sync the applied state at once, with the text
    // currently in the field, so they never wait 250 ms.
    var appliedKeywordState by remember { mutableStateOf(listState.keywordState) }
    var queryGeneration by remember { mutableStateOf(0) }
    // Immediate changes (dropdown filters, sort, ANY/ALL toggle) apply the
    // text currently in the field at once, with no debounce delay. The
    // generation bump invalidates any query started with the older state.
    LaunchedEffect(filters, listState.sort, keywordState.mode) {
        queryGeneration++
        appliedKeywordState = listState.keywordState
    }
    LaunchedEffect(keywordState.text) {
        delay(250)
        appliedKeywordState = appliedKeywordState.copy(text = keywordState.text)
    }

    // Run the query off the main thread. A newer query cancels the older
    // LaunchedEffect, and the generation check makes sure an older result
    // can never overwrite a newer one. Previous results stay on screen
    // while the query runs.
    val index = searchIndex
    LaunchedEffect(
        index, filters, listState.sort, appliedKeywordState,
        uiState.synonymGroups,
    ) {
        if (index == null) return@LaunchedEffect
        val generation = ++queryGeneration
        val newResults = withContext(Dispatchers.Default) {
            applySpeakerQuery(
                index = index,
                filters = filters,
                keywordState = appliedKeywordState,
                synonymGroups = uiState.synonymGroups,
                sort = listState.sort,
            )
        }
        if (generation != queryGeneration) return@LaunchedEffect
        listState.results = newResults
        // Scroll back to the top only when the sort, the filters or the
        // applied keyword search actually changed compared with the
        // remembered values, so re-entering this screen does not scroll.
        val changed = listState.rememberedSort != null &&
            (listState.rememberedSort != listState.sort ||
                listState.rememberedFilters != filters ||
                listState.rememberedKeywordState != appliedKeywordState)
        listState.rememberedSort = listState.sort
        listState.rememberedFilters = filters
        listState.rememberedKeywordState = appliedKeywordState
        if (changed && newResults.isNotEmpty()) {
            listState.listState.scrollToItem(0)
        }
    }
    val results = listState.results ?: emptyList()
    val subcategoryOptions = remember(
        uiState.taxonomy, filters.domain, filters.customCategoryId, uiState.speakers,
    ) {
        if (filters.customCategoryId != null) {
            emptyList()
        } else {
            subcategoryOptions(uiState.taxonomy, filters.domain, uiState.visibleSpeakers)
        }
    }

    // If the selected category was hidden or deleted (also from the other
    // phone), clear that filter automatically. Nothing is cleared before
    // the categories document has loaded. The scroll effect below then
    // returns the list to the top because the filters changed.
    LaunchedEffect(
        uiState.customCategories,
        uiState.hiddenBuiltInDomains,
        uiState.customCategoriesLoaded,
        uiState.taxonomy.domains,
    ) {
        val corrected = filtersAfterCategoryChange(
            filters = listState.filters,
            visibleBuiltInDomains = visibleBuiltInDomains(
                uiState.taxonomy.domains.ifEmpty { Domains.ALL },
                uiState.hiddenBuiltInDomains,
            ),
            existingCustomCategoryIds = uiState.customCategories
                .map { it.id }
                .toSet(),
            categoriesLoaded = uiState.customCategoriesLoaded,
        )
        if (corrected != listState.filters) {
            listState.filters = corrected
        }
    }

    Column(modifier = modifier.fillMaxSize()) {
        AppTopBar(
            title = AppConfig.APP_NAME,
            onOpenMenu = onOpenMenu,
            titleMaxLines = 1,
            action = {
                OutlinedButton(
                    onClick = { showResetDialog = true },
                    modifier = Modifier.height(36.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                ) {
                    Text("איפוס רלוונטיות", fontSize = 13.sp, maxLines = 1)
                }
            },
        )

        if (uiState.status.message.isNotBlank() &&
            uiState.status.kind != RepoStatusKind.READY
        ) {
            StatusBanner(uiState.status.message)
        }

        // 1) One row of filter dropdowns.
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            // Only visible built-in domains and existing custom categories.
            val builtInDomains = visibleBuiltInDomains(
                uiState.taxonomy.domains.ifEmpty { Domains.ALL },
                uiState.hiddenBuiltInDomains,
            )
            val domainOptions = listOf("הכל") + builtInDomains +
                uiState.customCategories.map { it.name }
            val selectedCustomCategory = uiState.customCategories
                .firstOrNull { it.id == filters.customCategoryId }
            CompactDropdown(
                label = "תחום",
                valueText = selectedCustomCategory?.name ?: filters.domain ?: "הכל",
                options = domainOptions,
                onSelect = { index ->
                    listState.filters = when {
                        index == 0 -> filters.withDomain(
                            null, uiState.taxonomy, uiState.visibleSpeakers,
                        )
                        index <= builtInDomains.size -> filters.withDomain(
                            domainOptions[index],
                            uiState.taxonomy,
                            uiState.visibleSpeakers,
                        )
                        else -> filters.withCustomCategory(
                            uiState.customCategories[index - 1 - builtInDomains.size].id,
                        )
                    }
                },
            )
            val subOptions = listOf("הכל") + subcategoryOptions
            CompactDropdown(
                label = "תת־תחום",
                valueText = filters.subcategory ?: "הכל",
                options = subOptions,
                onSelect = { index ->
                    listState.filters = filters.copy(
                        subcategory = if (index == 0) null else subOptions[index],
                    )
                },
            )
            CompactDropdown(
                label = "מגורים",
                valueText = filters.residence.hebrew,
                options = ResidenceFilter.entries.map { it.hebrew },
                onSelect = { index ->
                    listState.filters = filters.copy(
                        residence = ResidenceFilter.entries[index],
                    )
                },
            )
            CompactDropdown(
                label = "הרצה",
                valueText = filters.talkLocation.hebrew,
                options = TalkLocationFilter.entries.map { it.hebrew },
                onSelect = { index ->
                    listState.filters = filters.copy(
                        talkLocation = TalkLocationFilter.entries[index],
                    )
                },
            )
            val outreachOptions = listOf("הכל") + OutreachStatus.entries.map { it.hebrew }
            CompactDropdown(
                label = "פנייה",
                valueText = filters.outreach?.hebrew ?: "הכל",
                options = outreachOptions,
                onSelect = { index ->
                    listState.filters = filters.copy(
                        outreach = if (index == 0) null else OutreachStatus.entries[index - 1],
                    )
                },
            )
        }

        // 2) One search row (1.0.8), RTL right to left: wide search field
        // and the «חפש» button only. The match mode (OR by default) is
        // chosen in the long-press dialog on the field.
        Column(modifier = Modifier.padding(horizontal = 12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = keywordState.text,
                    onValueChange = { listState.keywordState = keywordState.copy(text = it) },
                    placeholder = {
                        Text(
                            "חיפוש מרצה, חברה או מילת מפתח",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                    singleLine = true,
                    maxLines = 1,
                    trailingIcon = if (keywordState.text.isNotEmpty()) {
                        {
                            IconButton(
                                onClick = {
                                    listState.keywordState = keywordState.clear()
                                    appliedKeywordState = listState.keywordState
                                },
                            ) {
                                Text("×", fontSize = 20.sp)
                            }
                        }
                    } else {
                        null
                    },
                    modifier = Modifier
                        .weight(1f)
                        .searchLongPressTip { showSearchTip = true },
                )
                Button(
                    onClick = {
                        // Apply the field text at once, no 250 ms wait.
                        appliedKeywordState = listState.keywordState
                        queryGeneration++
                        keyboardController?.hide()
                        focusManager.clearFocus()
                    },
                    modifier = Modifier.height(56.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                    ),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                ) {
                    Text("חפש", fontWeight = FontWeight.Bold, maxLines = 1)
                }
            }
            if (keywordState.keywords.isNotEmpty()) {
                Spacer(Modifier.height(6.dp))
                TagFlow {
                    keywordState.keywords.forEach { keyword ->
                        FilterChip(
                            selected = true,
                            onClick = {
                                listState.keywordState = keywordState.remove(keyword)
                                appliedKeywordState = listState.keywordState
                            },
                            label = { Text("× " + keyword) },
                        )
                    }
                }
            }
        }

        // 3) Result count (full width, never truncated), compact reset, sort.
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = "נמצאו " + results.size + " מרצים",
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                softWrap = false,
            )
            Spacer(Modifier.weight(1f))
            if (hasActiveFiltersOrSearch(filters, keywordState)) {
                TextButton(
                    onClick = {
                        listState.filters = SpeakerFilters()
                        listState.keywordState = KeywordState()
                        appliedKeywordState = listState.keywordState
                    },
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                ) {
                    Text("איפוס", maxLines = 1, softWrap = false)
                }
            }
            CompactDropdown(
                label = "מיון",
                valueText = listState.sort.hebrew,
                options = SpeakerSort.entries.map { it.hebrew },
                onSelect = { index -> listState.sort = SpeakerSort.entries[index] },
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                displayText = "↕ " + listState.sort.hebrew + " ▾",
            )
        }

        // 4) Speaker cards.
        if (results.isEmpty()) {
            if (listState.results == null || uiState.status.kind == RepoStatusKind.LOADING) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    CircularProgressIndicator()
                    Text(
                        text = "טוען מאגר מרצים…",
                        style = MaterialTheme.typography.bodyLarge,
                        textAlign = TextAlign.Center,
                    )
                }
            } else {
                EmptyMessage(
                    if (keywordState.keywords.isNotEmpty()) {
                        "לא נמצאו מרצים שמתאימים למילות המפתח"
                    } else {
                        "אין מרצים שמתאימים לסינון"
                    },
                )
            }
        } else {
            LazyColumn(
                state = listState.listState,
                modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(results, key = { it.speaker.id }) { result ->
                    SpeakerCard(
                        speaker = result.speaker,
                        matches = result.matches,
                        customCategoryNames = customCategoryNamesFor(
                            result.speaker,
                            uiState.customCategories,
                        ),
                        onOpen = { onOpenSpeaker(result.speaker.id) },
                        bottomContent = {
                            RelevanceButtons(
                                speaker = result.speaker,
                                onInteresting = {
                                    // Opens «שיוך לרשימות»; relevance changes
                                    // only when the dialog is saved.
                                    listsDialogSpeakerId = result.speaker.id
                                },
                                onIrrelevant = {
                                    onSetRelevance(result.speaker.id, Relevance.IRRELEVANT)
                                },
                                interestingActive = isInterestingActive(
                                    result.speaker,
                                    uiState.speakerLists,
                                    uiState.hiddenSpeakerListIds.toSet(),
                                ),
                            )
                        },
                    )
                }
                item { Spacer(Modifier.height(72.dp)) }
            }
        }
    }

    val listsDialogSpeaker = listsDialogSpeakerId?.let { uiState.speakersById[it] }
    if (listsDialogSpeaker != null) {
        val activeLists = visibleSpeakerLists(
            uiState.speakerLists,
            uiState.hiddenSpeakerListIds.toSet(),
        )
        SpeakerListsAssignmentDialog(
            speaker = listsDialogSpeaker,
            activeLists = activeLists,
            interestingCount = interestingSpeakers(
                uiState.speakers,
                uiState.blocklist,
            ).size,
            listCounts = activeLists.associate { list ->
                list.id to speakersInNamedList(
                    list,
                    uiState.speakers,
                    uiState.blocklist,
                ).size
            },
            allListNames = uiState.speakerLists.map { it.name },
            onCreateList = onCreateList,
            onSave = { interestingChecked, selectedListIds ->
                listsDialogSpeakerId = null
                onSaveSpeakerLists(
                    listsDialogSpeaker,
                    interestingChecked,
                    selectedListIds,
                )
            },
            onDismiss = { listsDialogSpeakerId = null },
        )
    }

    if (showSearchTip) {
        OpaqueAppDialog(
            title = "חיפוש עם פסיקים",
            onDismiss = { showSearchTip = false },
            dismissText = "סגור",
        ) {
            Text(SEARCH_COMMA_TIP)
            Text(SEARCH_MODE_CHOICE_TITLE, fontWeight = FontWeight.Bold)
            Column(modifier = Modifier.fillMaxWidth().selectableGroup()) {
                SearchModeOption(
                    label = SEARCH_MODE_ANY_LABEL,
                    hint = SEARCH_MODE_ANY_HINT,
                    selected = keywordState.mode == KeywordMode.ANY,
                    onSelect = {
                        // Changing keywordState.mode re-applies an active search.
                        listState.keywordState = listState.keywordState.copy(mode = KeywordMode.ANY)
                    },
                )
                SearchModeOption(
                    label = SEARCH_MODE_ALL_LABEL,
                    hint = SEARCH_MODE_ALL_HINT,
                    selected = keywordState.mode == KeywordMode.ALL,
                    onSelect = {
                        listState.keywordState = listState.keywordState.copy(mode = KeywordMode.ALL)
                    },
                )
            }
        }
    }

    if (showResetDialog) {
        OpaqueAppDialog(
            title = "איפוס רלוונטיות",
            onDismiss = { showResetDialog = false },
            confirmText = "איפוס",
            onConfirm = {
                showResetDialog = false
                onResetRelevance()
            },
        ) {
            Text("האם לאפס רלוונטיות לכל המרצים?")
        }
    }
}

/** One radio option in the long-press search dialog (1.0.8). The whole row is clickable; RTL layout puts the radio on the right. */
@Composable
private fun SearchModeOption(
    label: String,
    hint: String,
    selected: Boolean,
    onSelect: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .selectable(selected = selected, role = Role.RadioButton, onClick = onSelect)
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = null)
        Spacer(Modifier.width(8.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(label, fontWeight = FontWeight.Bold)
            Text(hint, style = MaterialTheme.typography.bodySmall)
        }
    }
}
