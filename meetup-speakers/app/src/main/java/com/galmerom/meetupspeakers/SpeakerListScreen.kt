package com.galmerom.meetupspeakers

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.IconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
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

/** One explicit or automatic smart-search run (1.1.0, section E1). */
private data class SmartSearchRequest(
    val generation: Int,
    val index: SpeakerSearchIndex,
    val filters: SpeakerFilters,
    val keywordState: KeywordState,
    val sort: SpeakerSort,
    val scrollToTop: Boolean,
)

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

/** Active smart-search chip label, for example «✨ construction ×» (R106-2). */
fun smartSearchChipLabel(query: String): String = "✨ " + query.trim() + " ×"

/** Blank text never starts a smart search; it only arms [SpeakerListState.smartPending]. */
fun shouldStartSmartSearch(text: String): Boolean = text.isNotBlank()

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

    /**
     * Smart search state (1.1.0, section E1), kept here like [results] so
     * returning from a speaker card keeps the smart results on screen.
     * [smartResults] are the smart results before any disambiguation chip
     * (section E2) is applied; null while a smart run is in flight.
     */
    var smartActive by mutableStateOf(false)
    var smartText by mutableStateOf("")
    var smartResults by mutableStateOf<List<SpeakerSearchResult>?>(null)
    var smartExpandedUsed by mutableStateOf(false)

    /** Smart search chosen while the field was empty (1.2.0, R106-2). */
    var smartPending by mutableStateOf(false)

    /** Smart search requested before the index finished loading (R106-2). */
    var smartWaitingForIndex by mutableStateOf(false)

    /** Active ambiguous-term chip choice (section E2), null when none. */
    var disambiguationChoice by mutableStateOf<DisambiguationChoice?>(null)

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
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SpeakerListScreen(
    uiState: AppUiState,
    listState: SpeakerListState,
    onOpenMenu: () -> Unit,
    onOpenSpeaker: (String, List<String>) -> Unit,
    onSetRelevance: (String, Relevance) -> Unit,
    modifier: Modifier = Modifier,
    onSaveSpeakerLists: (Speaker, Boolean, Set<String>) -> Unit = { _, _, _ -> },
    onCreateList: (String) -> Unit = {},
    onAddFromLink: () -> Unit = {},
) {
    var showSearchTip by remember { mutableStateOf(false) }
    val keyboardController = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    var listsDialogSpeakerId by remember { mutableStateOf<String?>(null) }
    val searchFocusRequester = remember { FocusRequester() }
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
    var smartRequest by remember { mutableStateOf<SmartSearchRequest?>(null) }
    var smartRequestGeneration by remember { mutableStateOf(0) }
    // Bumped when returning from smart to regular search, so the regular
    // query reruns even when its other inputs did not change.
    var regularRequest by remember { mutableStateOf(0) }
    var previousQueryParams by remember {
        mutableStateOf<Triple<SpeakerFilters, SpeakerSort, KeywordMode>?>(null)
    }

    // Runs smart search immediately (no debounce) for the current text,
    // filters, mode and sort. The run itself is in the effect below.
    fun requestSmartSearch(scrollToTop: Boolean) {
        val currentKeywordState = listState.keywordState
        if (!shouldStartSmartSearch(currentKeywordState.text)) return
        val currentIndex = searchIndex
        if (currentIndex == null) {
            // R106-2: remember the request; it runs when the index is ready.
            if (listState.smartText != currentKeywordState.text) {
                listState.smartResults = null
                listState.smartExpandedUsed = false
            }
            listState.smartActive = true
            listState.smartText = currentKeywordState.text
            listState.smartWaitingForIndex = true
            return
        }
        listState.smartWaitingForIndex = false
        if (listState.smartText != currentKeywordState.text) {
            // New text: do not keep showing the previous smart results.
            listState.smartResults = null
            listState.smartExpandedUsed = false
        }
        listState.smartActive = true
        listState.smartText = currentKeywordState.text
        smartRequestGeneration++
        smartRequest = SmartSearchRequest(
            generation = smartRequestGeneration,
            index = currentIndex,
            filters = listState.filters,
            keywordState = currentKeywordState,
            sort = listState.sort,
            scrollToTop = scrollToTop,
        )
    }

    // «חפש», the regular-search menu option, clearing and «איפוס» return to
    // regular search with the text currently in the field, at once.
    fun returnToRegularSearch() {
        listState.smartPending = false
        listState.smartWaitingForIndex = false
        listState.smartActive = false
        listState.smartText = ""
        listState.smartResults = null
        listState.smartExpandedUsed = false
        appliedKeywordState = listState.keywordState
        queryGeneration++
        regularRequest++
    }

    // Changing the text returns to regular search; text that is no longer
    // ambiguous also hides the chips and clears their filter (E2).
    fun onSearchTextChanged(newText: String) {
        if (newText.isBlank()) {
            listState.smartWaitingForIndex = false
        }
        if (listState.smartActive && newText != listState.smartText) {
            listState.smartActive = false
            listState.smartText = ""
            listState.smartResults = null
            listState.smartExpandedUsed = false
            regularRequest++
        }
        if (ambiguousKindFor(newText) == null) {
            listState.disambiguationChoice = null
        }
    }

    // Immediate changes (dropdown filters, sort, ANY/ALL toggle) apply the
    // text currently in the field at once, with no debounce delay. The
    // generation bump invalidates any query started with the older state.
    // While smart search is active they rerun smart search instead, so it
    // keeps respecting the filters, mode and sort.
    LaunchedEffect(filters, listState.sort, keywordState.mode) {
        queryGeneration++
        appliedKeywordState = listState.keywordState
        val params = Triple(filters, listState.sort, keywordState.mode)
        val previous = previousQueryParams
        previousQueryParams = params
        if (previous != null && previous != params && listState.smartActive) {
            requestSmartSearch(scrollToTop = true)
        }
    }
    LaunchedEffect(keywordState.text) {
        delay(250)
        appliedKeywordState = appliedKeywordState.copy(text = keywordState.text)
    }

    // Smart search run, off the main thread on the existing index. A
    // newer request, leaving smart search or changing the text discards
    // an older result. Previous smart results stay on screen while a
    // rerun (filters/sort/mode/index change) is in flight.
    LaunchedEffect(smartRequest) {
        val request = smartRequest ?: return@LaunchedEffect
        val outcome = withContext(Dispatchers.Default) {
            smartSearch(
                index = request.index,
                filters = request.filters,
                keywordState = request.keywordState,
                sort = request.sort,
            )
        }
        if (smartRequest != request || !listState.smartActive ||
            listState.smartText != request.keywordState.text
        ) {
            return@LaunchedEffect
        }
        listState.smartResults = outcome.results
        listState.smartExpandedUsed = outcome.expandedUsed
        if (request.scrollToTop && outcome.results.isNotEmpty()) {
            listState.listState.scrollToItem(0)
        }
    }
    // A rebuilt index (speakers/categories changed) refreshes an active
    // smart search without scrolling, so returning from a card or a data
    // update never shows stale smart results.
    LaunchedEffect(searchIndex) {
        if (searchIndex != null && listState.smartActive) {
            // A request that waited for the index keeps its scroll-to-top.
            requestSmartSearch(scrollToTop = listState.smartWaitingForIndex)
        }
    }

    // Run the query off the main thread. A newer query cancels the older
    // LaunchedEffect, and the generation check makes sure an older result
    // can never overwrite a newer one. Previous results stay on screen
    // while the query runs.
    val index = searchIndex
    LaunchedEffect(
        index, filters, listState.sort, appliedKeywordState,
        uiState.synonymGroups, regularRequest,
    ) {
        // While smart search is active its results are shown instead;
        // returning to regular search bumps regularRequest and reruns.
        if (index == null || listState.smartActive) return@LaunchedEffect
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
    // Ambiguous-term chips (E2): shown for the current text, in regular
    // and smart search alike. A choice that does not belong to the
    // current kind (or to no kind) is cleared.
    val ambiguousKind = ambiguousKindFor(keywordState.text)
    LaunchedEffect(ambiguousKind) {
        val choice = listState.disambiguationChoice
        val valid = when (ambiguousKind) {
            AmbiguousKind.ARCHITECT ->
                choice == DisambiguationChoice.BUILDING ||
                    choice == DisambiguationChoice.TECH
            AmbiguousKind.DESIGNER ->
                choice == DisambiguationChoice.PRODUCT_UX ||
                    choice == DisambiguationChoice.INTERIOR_INDUSTRIAL
            null -> false
        }
        if (!valid && choice != null) listState.disambiguationChoice = null
    }
    val baseResults = if (listState.smartActive) {
        listState.smartResults
    } else {
        listState.results
    }
    // Filtered pool for the «אדריכלות ובנייה» additions: active filters
    // applied and «לא רלוונטי» hidden, exactly like the results.
    val disambiguationPool = remember(index, filters, listState.sort) {
        val filtered = index?.entries
            ?.filter { it.speaker.relevance != Relevance.IRRELEVANT }
            ?.filter { matchesFilters(it.speaker, filters) }
            ?.map { it.speaker }
            ?: emptyList()
        // Sorted like the results, so «אדריכלות ובנייה» additions that
        // applyDisambiguation appends in pool order stay in sort order.
        sortSpeakers(filtered, listState.sort).map { SpeakerSearchResult(it) }
    }
    val results = remember(
        baseResults,
        listState.disambiguationChoice,
        disambiguationPool,
        uiState.customCategories,
    ) {
        baseResults?.let { base ->
            applyDisambiguation(
                results = base,
                choice = listState.disambiguationChoice,
                pool = disambiguationPool,
                customCategories = uiState.customCategories,
            )
        } ?: emptyList()
    }
    // Ordered ids currently on screen, for «הקודם»/«הבא» in the card (D2).
    val displayedIds = remember(results) { results.map { it.speaker.id } }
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
                // R106-1: compact «+ הוספה» pill at the top-left.
                Button(
                    onClick = onAddFromLink,
                    shape = RoundedCornerShape(50),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.primary,
                    ),
                    border = BorderStroke(
                        1.dp,
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.25f),
                    ),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    modifier = Modifier.heightIn(min = 40.dp),
                ) {
                    Text(
                        "+ הוספה",
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        softWrap = false,
                    )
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
                .padding(horizontal = 12.dp, vertical = 6.dp),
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
                    onValueChange = {
                        onSearchTextChanged(it)
                        listState.keywordState = keywordState.copy(text = it)
                    },
                    placeholder = {
                        Text(
                            "חיפוש מרצה, חברה או מילת מפתח",
                            maxLines = 1,
                            softWrap = false,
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
                                    listState.disambiguationChoice = null
                                    returnToRegularSearch()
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
                        .focusRequester(searchFocusRequester)
                        .searchLongPressTip { showSearchTip = true },
                )
                SplitSearchButton(
                    smartSelected = listState.smartActive || listState.smartPending,
                    onSearch = {
                        // R106-2: pending smart search runs once here;
                        // otherwise regular search at once, no debounce.
                        if (listState.smartPending &&
                            shouldStartSmartSearch(keywordState.text)
                        ) {
                            listState.smartPending = false
                            requestSmartSearch(scrollToTop = true)
                        } else {
                            returnToRegularSearch()
                        }
                        keyboardController?.hide()
                        focusManager.clearFocus()
                    },
                    onSelectRegular = {
                        listState.smartPending = false
                        returnToRegularSearch()
                    },
                    onSelectSmart = {
                        if (shouldStartSmartSearch(keywordState.text)) {
                            listState.smartPending = false
                            requestSmartSearch(scrollToTop = true)
                            keyboardController?.hide()
                            focusManager.clearFocus()
                        } else {
                            // Empty field: arm smart search and focus the field.
                            listState.smartPending = true
                            searchFocusRequester.requestFocus()
                            keyboardController?.show()
                        }
                    },
                )
            }
            // Ambiguous-term chips (E2), directly below the search row.
            // Tapping the active chip again clears the filter. The row
            // scrolls sideways instead of clipping at very large fonts.
            if (ambiguousKind != null) {
                val chipOptions = when (ambiguousKind) {
                    AmbiguousKind.ARCHITECT -> listOf(
                        DisambiguationChoice.BUILDING to "אדריכלות ובנייה",
                        DisambiguationChoice.TECH to "תוכנה והייטק",
                    )
                    AmbiguousKind.DESIGNER -> listOf(
                        DisambiguationChoice.PRODUCT_UX to "עיצוב מוצר ו־UX/UI",
                        DisambiguationChoice.INTERIOR_INDUSTRIAL to
                            "אדריכלות, פנים ותעשייתי",
                    )
                }
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    chipOptions.forEach { (choice, label) ->
                        val selected = listState.disambiguationChoice == choice
                        FilterChip(
                            selected = selected,
                            onClick = {
                                listState.disambiguationChoice =
                                    if (selected) null else choice
                            },
                            label = {
                                Text(label, maxLines = 1, softWrap = false)
                            },
                        )
                    }
                }
            }
            // R106-2: active smart search is one chip below the search
            // row (after any disambiguation chips), with compact status.
            if (listState.smartActive) {
                Spacer(Modifier.height(6.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    FilterChip(
                        selected = true,
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor =
                                MaterialTheme.colorScheme.primaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.primary,
                        ),
                        border = BorderStroke(
                            1.dp,
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.35f),
                        ),
                        onClick = {
                            listState.keywordState = keywordState.clear()
                            listState.disambiguationChoice = null
                            returnToRegularSearch()
                        },
                        label = {
                            Text(
                                smartSearchChipLabel(bidi(listState.smartText.trim())),
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis,
                            )
                        },
                    )
                    if (listState.smartResults == null) {
                        Text(
                            "מחפש…",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            softWrap = false,
                        )
                    } else if (listState.smartExpandedUsed) {
                        Text(
                            "כולל תוצאות קרובות",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                }
            }
            if (!listState.smartActive && keywordState.keywords.isNotEmpty()) {
                Spacer(Modifier.height(6.dp))
                TagFlow {
                    keywordState.keywords.forEach { keyword ->
                        FilterChip(
                            selected = true,
                            onClick = {
                                val updated = keywordState.remove(keyword)
                                listState.keywordState = updated
                                if (ambiguousKindFor(updated.text) == null) {
                                    listState.disambiguationChoice = null
                                }
                                returnToRegularSearch()
                            },
                            label = {
                                Text(
                                    "× " + keyword,
                                    maxLines = 1,
                                    softWrap = false,
                                )
                            },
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
                        listState.disambiguationChoice = null
                        returnToRegularSearch()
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
            if (baseResults == null || uiState.status.kind == RepoStatusKind.LOADING) {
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
                    speakersEmptyMessage(
                        hasKeywords = keywordState.keywords.isNotEmpty(),
                        customCategoryId = filters.customCategoryId,
                        customCategoryMemberCount = filters.customCategoryId?.let { id ->
                            uiState.visibleSpeakers.count { id in it.customCategoryIds }
                        } ?: 0,
                    ),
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
                        onOpen = { onOpenSpeaker(result.speaker.id, displayedIds) },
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
                item { Spacer(Modifier.height(16.dp)) }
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

/**
 * Split «חפש | ▾» button (1.2.0, R106-2): the main part searches at once,
 * the arrow part only opens the regular/smart menu. Solid primary pill,
 * 56dp high, white content, also with an empty field.
 */
@Composable
private fun SplitSearchButton(
    smartSelected: Boolean,
    onSearch: () -> Unit,
    onSelectRegular: () -> Unit,
    onSelectSmart: () -> Unit,
) {
    var menuExpanded by remember { mutableStateOf(false) }
    Box {
        Row(
            modifier = Modifier
                .height(56.dp)
                .clip(RoundedCornerShape(50))
                .background(MaterialTheme.colorScheme.primary),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .clickable { onSearch() }
                    .padding(horizontal = 16.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text("חפש",
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    softWrap = false,
                )
            }
            Box(
                modifier = Modifier
                    .padding(vertical = 10.dp)
                    .width(1.dp)
                    .fillMaxHeight()
                    .background(Color.White.copy(alpha = 0.4f)),
            )
            Box(
                modifier = Modifier
                    .width(44.dp)
                    .fillMaxHeight()
                    .clickable { menuExpanded = true }
                    .semantics { contentDescription = "אפשרויות חיפוש" },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_chevron),
                    contentDescription = "אפשרויות חיפוש",
                    tint = Color.White,
                    modifier = Modifier
                        .size(24.dp)
                        .rotate(if (menuExpanded) 180f else 0f),
                )
            }
        }
        DropdownMenu(
            expanded = menuExpanded,
            onDismissRequest = { menuExpanded = false },
            modifier = Modifier
                .clip(RoundedCornerShape(16.dp))
                .background(MaterialTheme.colorScheme.surface),
        ) {
            DropdownMenuItem(
                text = {
                    Column {
                        Text("חיפוש רגיל", maxLines = 1, softWrap = false)
                        Text(
                            "התאמה ישירה ומילים נרדפות",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
                trailingIcon = {
                    if (!smartSelected) {
                        Text("✓", color = MaterialTheme.colorScheme.primary)
                    }
                },
                modifier = if (!smartSelected) {
                    Modifier.background(MaterialTheme.colorScheme.primaryContainer)
                } else {
                    Modifier
                },
                onClick = {
                    menuExpanded = false
                    onSelectRegular()
                },
            )
            DropdownMenuItem(
                text = {
                    Column {
                        Text("✨ חיפוש חכם", maxLines = 1, softWrap = false)
                        Text(
                            "הרחבה דו־לשונית ותחומי קשר",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
                trailingIcon = {
                    if (smartSelected) {
                        Text("✓", color = MaterialTheme.colorScheme.primary)
                    }
                },
                modifier = if (smartSelected) {
                    Modifier.background(MaterialTheme.colorScheme.primaryContainer)
                } else {
                    Modifier
                },
                onClick = {
                    menuExpanded = false
                    onSelectSmart()
                },
            )
        }
    }
}
