package com.galmerom.meetupspeakers

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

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
) {
    var showResetDialog by remember { mutableStateOf(false) }
    val filters = listState.filters
    val keywordState = listState.keywordState

    val results = remember(
        uiState.speakers, uiState.blocklist, filters, keywordState,
        uiState.synonymGroups, listState.sort,
    ) {
        applySpeakerQuery(
            speakers = uiState.speakers,
            blocklist = uiState.blocklist,
            filters = filters,
            keywordState = keywordState,
            synonymGroups = uiState.synonymGroups,
            sort = listState.sort,
        )
    }
    val subcategoryOptions = remember(uiState.taxonomy, filters.domain, uiState.speakers) {
        subcategoryOptions(uiState.taxonomy, filters.domain, uiState.visibleSpeakers)
    }

    // Scroll back to the top when the sort, the filters or the keyword search
    // changes, so the first speaker of the new result is at the top. The
    // remembered values live in SpeakerListState (outside composition), so
    // simply re-entering this screen does not scroll.
    LaunchedEffect(listState.sort, filters, keywordState) {
        val changed = listState.rememberedSort != null &&
            (listState.rememberedSort != listState.sort ||
                listState.rememberedFilters != filters ||
                listState.rememberedKeywordState != keywordState)
        listState.rememberedSort = listState.sort
        listState.rememberedFilters = filters
        listState.rememberedKeywordState = keywordState
        if (changed && results.isNotEmpty()) {
            listState.listState.scrollToItem(0)
        }
    }

    Column(modifier = modifier.fillMaxSize()) {
        AppTopBar(
            title = AppConfig.APP_NAME,
            onOpenMenu = onOpenMenu,
            action = {
                OutlinedButton(onClick = { showResetDialog = true }) {
                    Text("איפוס רלוונטיות")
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
            val domainOptions = listOf("הכל") + uiState.taxonomy.domains.ifEmpty { Domains.ALL }
            CompactDropdown(
                label = "תחום",
                valueText = filters.domain ?: "הכל",
                options = domainOptions,
                onSelect = { index ->
                    val domain = if (index == 0) null else domainOptions[index]
                    listState.filters = filters.withDomain(
                        domain, uiState.taxonomy, uiState.visibleSpeakers,
                    )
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

        // 2) Keyword search BELOW the filter row (locked placement, mockup 08).
        Column(modifier = Modifier.padding(horizontal = 12.dp)) {
            OutlinedTextField(
                value = keywordState.text,
                onValueChange = { listState.keywordState = keywordState.copy(text = it) },
                placeholder = {
                    Text("חיפוש לפי שם מרצה, חברה או מילות מפתח (מופרדות בפסיק)")
                },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            if (keywordState.keywords.isNotEmpty()) {
                Spacer(Modifier.height(6.dp))
                TagFlow {
                    keywordState.keywords.forEach { keyword ->
                        FilterChip(
                            selected = true,
                            onClick = {
                                listState.keywordState = keywordState.remove(keyword)
                            },
                            label = { Text(keyword + " ×") },
                        )
                    }
                }
                Spacer(Modifier.height(4.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text("התאמה:", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                    FilterChip(
                        selected = keywordState.mode == KeywordMode.ANY,
                        onClick = {
                            listState.keywordState = keywordState.copy(mode = KeywordMode.ANY)
                        },
                        label = { Text(KeywordMode.ANY.hebrew) },
                    )
                    FilterChip(
                        selected = keywordState.mode == KeywordMode.ALL,
                        onClick = {
                            listState.keywordState = keywordState.copy(mode = KeywordMode.ALL)
                        },
                        label = { Text(KeywordMode.ALL.hebrew) },
                    )
                    Spacer(Modifier.weight(1f))
                    TextButton(onClick = { listState.keywordState = keywordState.clear() }) {
                        Text("נקה")
                    }
                }
                Text(
                    text = if (keywordState.mode == KeywordMode.ANY) {
                        "מרצים שמתאימים לפחות לאחת ממילות המפתח"
                    } else {
                        "מרצים שמתאימים לכל מילות המפתח"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        // 3) Result count and sort indicator.
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "נמצאו " + results.size + " מרצים",
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1f),
            )
            CompactDropdown(
                label = "⇅ מיון",
                valueText = listState.sort.hebrew,
                options = SpeakerSort.entries.map { it.hebrew },
                onSelect = { index -> listState.sort = SpeakerSort.entries[index] },
            )
        }

        // 4) Speaker cards.
        if (results.isEmpty()) {
            if (uiState.status.kind == RepoStatusKind.LOADING) {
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
                        onOpen = { onOpenSpeaker(result.speaker.id) },
                        bottomContent = {
                            RelevanceButtons(
                                speaker = result.speaker,
                                onInteresting = {
                                    onSetRelevance(result.speaker.id, Relevance.INTERESTING)
                                },
                                onIrrelevant = {
                                    onSetRelevance(result.speaker.id, Relevance.IRRELEVANT)
                                },
                            )
                        },
                    )
                }
                item { Spacer(Modifier.height(72.dp)) }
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
