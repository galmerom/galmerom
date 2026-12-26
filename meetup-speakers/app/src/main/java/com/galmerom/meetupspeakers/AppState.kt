package com.galmerom.meetupspeakers

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

data class AppUiState(
    val speakers: List<Speaker> = emptyList(),
    val communities: List<Community> = emptyList(),
    val metaState: MetaState = MetaState(),
    val taxonomy: Taxonomy = Taxonomy(),
    val synonymGroups: List<List<String>> = synonymGroupsWithRemote(emptyList()),
    val blocklist: Blocklist = Blocklist(),
    val customCategories: List<CustomCategory> = emptyList(),
    val hiddenBuiltInDomains: List<String> = emptyList(),
    val customCategoriesLoaded: Boolean = false,
    val speakerLists: List<NamedSpeakerList> = emptyList(),
    val hiddenSpeakerListIds: List<String> = emptyList(),
    val status: RepoStatus = RepoStatus(),
    val eventsByCommunity: Map<String, List<CommunityEvent>> = emptyMap(),
    val message: String? = null,
) {
    val speakersById: Map<String, Speaker> get() = speakers.associateBy { it.id }
    val visibleSpeakers: List<Speaker> get() = visibleSpeakers(speakers, blocklist)
}

/**
 * Small state holder (no extra ViewModel dependency): collects the repository
 * flows and forwards user actions. Write failures surface as a Hebrew message;
 * Firestore queues writes while offline, so they sync when the connection returns.
 */
class AppState(private val repository: SpeakersRepository) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val _state = MutableStateFlow(AppUiState())
    val state: StateFlow<AppUiState> = _state

    fun start() {
        repository.start()
        scope.launch { repository.speakers.collect { v -> update { it.copy(speakers = v) } } }
        scope.launch { repository.communities.collect { v -> update { it.copy(communities = v) } } }
        scope.launch { repository.metaState.collect { v -> update { it.copy(metaState = v) } } }
        scope.launch { repository.taxonomy.collect { v -> update { it.copy(taxonomy = v) } } }
        scope.launch {
            repository.synonymGroups.collect { v -> update { it.copy(synonymGroups = v) } }
        }
        scope.launch { repository.blocklist.collect { v -> update { it.copy(blocklist = v) } } }
        scope.launch {
            repository.customCategories.collect { v ->
                update { it.copy(customCategories = v) }
            }
        }
        scope.launch {
            repository.hiddenBuiltInDomains.collect { v ->
                update { it.copy(hiddenBuiltInDomains = v) }
            }
        }
        scope.launch {
            repository.customCategoriesLoaded.collect { v ->
                update { it.copy(customCategoriesLoaded = v) }
            }
        }
        scope.launch {
            repository.speakerLists.collect { v -> update { it.copy(speakerLists = v) } }
        }
        scope.launch {
            repository.hiddenSpeakerListIds.collect { v ->
                update { it.copy(hiddenSpeakerListIds = v) }
            }
        }
        scope.launch { repository.status.collect { v -> update { it.copy(status = v) } } }
    }

    private fun update(transform: (AppUiState) -> AppUiState) {
        _state.value = transform(_state.value)
    }

    fun showMessage(message: String?) = update { it.copy(message = message) }

    private fun launchWrite(failureMessage: String, block: suspend () -> Unit) {
        scope.launch {
            try {
                block()
            } catch (e: Exception) {
                showMessage(failureMessage)
            }
        }
    }

    fun setRelevance(speakerId: String, relevance: Relevance) =
        launchWrite("השמירה נכשלה. נסו שוב כשיש חיבור.") {
            repository.setRelevance(speakerId, relevance)
        }

    fun setRating(speakerId: String, rating: Int?) =
        launchWrite("שמירת הציון נכשלה. נסו שוב כשיש חיבור.") {
            repository.setRating(speakerId, rating)
        }

    fun setOutreach(speakerId: String, outreach: OutreachStatus) =
        launchWrite("שמירת סטטוס הפנייה נכשלה. נסו שוב כשיש חיבור.") {
            repository.setOutreach(speakerId, outreach)
        }

    fun saveContactNotes(speakerId: String, text: String, onDone: () -> Unit = {}) =
        launchWrite("שמירת פרטי הקשר נכשלה. נסו שוב כשיש חיבור.") {
            repository.saveContactNotes(speakerId, text)
            onDone()
        }

    fun saveNotes(speakerId: String, text: String, onDone: () -> Unit = {}) =
        launchWrite("שמירת ההערות נכשלה. נסו שוב כשיש חיבור.") {
            repository.saveNotes(speakerId, text)
            onDone()
        }

    fun softDelete(speakerId: String, onDone: () -> Unit = {}) =
        launchWrite("המחיקה נכשלה. נסו שוב כשיש חיבור.") {
            repository.softDelete(speakerId)
            onDone()
        }

    fun resetAllRelevance(onDone: () -> Unit = {}) =
        launchWrite("איפוס הרלוונטיות נכשל. נסו שוב כשיש חיבור.") {
            repository.resetAllRelevance()
            onDone()
        }

    fun createPending(pending: PendingSpeaker, onDone: () -> Unit = {}) =
        launchWrite("השמירה למאגר נכשלה. נסו שוב כשיש חיבור.") {
            repository.createPending(pending)
            onDone()
        }

    fun addCustomCategory(name: String, onDone: () -> Unit = {}) =
        launchWrite("השמירה נכשלה. נסו שוב כשיש חיבור.") {
            repository.addCustomCategory(name)
            onDone()
        }

    fun renameCustomCategory(
        categoryId: String,
        name: String,
        onDone: () -> Unit = {},
    ) = launchWrite("השמירה נכשלה. נסו שוב כשיש חיבור.") {
        repository.renameCustomCategory(categoryId, name)
        onDone()
    }

    fun deleteCustomCategory(categoryId: String, onDone: () -> Unit = {}) =
        launchWrite("השמירה נכשלה. נסו שוב כשיש חיבור.") {
            repository.deleteCustomCategory(categoryId)
            onDone()
        }

    fun hideBuiltInCategory(domain: String) =
        launchWrite("השמירה נכשלה. נסו שוב כשיש חיבור.") {
            repository.hideBuiltInCategory(domain)
        }

    fun restoreBuiltInCategory(domain: String) =
        launchWrite("השמירה נכשלה. נסו שוב כשיש חיבור.") {
            repository.restoreBuiltInCategory(domain)
        }

    fun setSpeakerCustomCategories(
        speakerId: String,
        categoryIds: List<String>,
        onDone: () -> Unit = {},
    ) = launchWrite("השמירה נכשלה. נסו שוב כשיש חיבור.") {
        repository.setSpeakerCustomCategories(speakerId, categoryIds)
        onDone()
    }

    fun createSpeakerList(name: String, onDone: () -> Unit = {}) =
        launchWrite("השמירה נכשלה. נסו שוב כשיש חיבור.") {
            repository.createSpeakerList(name)
            onDone()
        }

    fun renameSpeakerList(listId: String, name: String, onDone: () -> Unit = {}) =
        launchWrite("השמירה נכשלה. נסו שוב כשיש חיבור.") {
            repository.renameSpeakerList(listId, name)
            onDone()
        }

    fun deleteSpeakerList(listId: String, onDone: () -> Unit = {}) =
        launchWrite("השמירה נכשלה. נסו שוב כשיש חיבור.") {
            repository.deleteSpeakerList(listId)
            onDone()
        }

    fun hideSpeakerList(listId: String) =
        launchWrite("השמירה נכשלה. נסו שוב כשיש חיבור.") {
            repository.hideSpeakerList(listId)
        }

    fun restoreSpeakerList(listId: String) =
        launchWrite("השמירה נכשלה. נסו שוב כשיש חיבור.") {
            repository.restoreSpeakerList(listId)
        }

    fun setSpeakerListMembership(
        listId: String,
        speakerId: String,
        included: Boolean,
        onDone: () -> Unit = {},
    ) = launchWrite("השמירה נכשלה. נסו שוב כשיש חיבור.") {
        repository.setSpeakerListMembership(listId, speakerId, included)
        onDone()
    }

    /**
     * Applies the speaker-card list selection: «מעניינים» through relevance,
     * custom lists through arrayUnion/arrayRemove membership changes.
     */
    fun saveSpeakerLists(
        speaker: Speaker,
        interestingChecked: Boolean,
        selectedListIds: Set<String>,
        onDone: () -> Unit = {},
    ) = launchWrite("השמירה נכשלה. נסו שוב כשיש חיבור.") {
        if (interestingChecked && speaker.relevance != Relevance.INTERESTING) {
            repository.setRelevance(speaker.id, Relevance.INTERESTING)
        } else if (!interestingChecked && speaker.relevance == Relevance.INTERESTING) {
            repository.setRelevance(speaker.id, Relevance.NONE)
        }
        // Hidden lists are not shown in the dialog; their membership is
        // left exactly as it is (speakerListMembershipChanges skips them).
        val changes = speakerListMembershipChanges(
            speakerId = speaker.id,
            lists = _state.value.speakerLists,
            selectedListIds = selectedListIds,
            hiddenListIds = _state.value.hiddenSpeakerListIds.toSet(),
        )
        for ((listId, wanted) in changes) {
            repository.setSpeakerListMembership(listId, speaker.id, wanted)
        }
        onDone()
    }

    fun loadEvents(communityId: String) {
        if (_state.value.eventsByCommunity.containsKey(communityId)) return
        scope.launch {
            val events = repository.loadEvents(communityId)
            update { it.copy(eventsByCommunity = it.eventsByCommunity + (communityId to events)) }
        }
    }
}
