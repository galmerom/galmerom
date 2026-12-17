package com.galmerom.karmielnow

import android.app.Application
import android.content.Context
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.galmerom.karmielnow.data.AirReading
import com.galmerom.karmielnow.data.AirRepository
import com.galmerom.karmielnow.data.CacheFile
import com.galmerom.karmielnow.data.FeedCache
import com.galmerom.karmielnow.data.KnBundle
import com.galmerom.karmielnow.data.KnRepository
import com.galmerom.karmielnow.data.OpenMeteoClient
import com.galmerom.karmielnow.data.SettingsStore
import com.galmerom.karmielnow.domain.AlertItem
import com.galmerom.karmielnow.domain.AppSettings
import com.galmerom.karmielnow.domain.EventItem
import com.galmerom.karmielnow.domain.FEED_ALERTS
import com.galmerom.karmielnow.domain.FEED_CINEMA
import com.galmerom.karmielnow.domain.FEED_EVENTS
import com.galmerom.karmielnow.domain.FEED_NEWS
import com.galmerom.karmielnow.domain.FEED_RAIL
import com.galmerom.karmielnow.domain.Film
import com.galmerom.karmielnow.domain.MetaRow
import com.galmerom.karmielnow.domain.Course
import com.galmerom.karmielnow.domain.NewsItem
import com.galmerom.karmielnow.domain.Outing
import com.galmerom.karmielnow.domain.Protocol
import com.galmerom.karmielnow.domain.mergeAstronomy
import com.galmerom.karmielnow.domain.ScrollAnchor
import com.galmerom.karmielnow.domain.WEB_CLIENT_ID
import com.galmerom.karmielnow.domain.WeatherSnapshot
import com.galmerom.karmielnow.data.DealsRepository
import com.galmerom.karmielnow.data.PlacesRepository
import com.galmerom.karmielnow.data.TrucksRepository
import com.galmerom.karmielnow.domain.YNET_TOPIC
import com.galmerom.karmielnow.data.RolesRepository
import com.galmerom.karmielnow.domain.UserRole
import com.galmerom.karmielnow.domain.resolveRole
import com.galmerom.karmielnow.domain.roleWire
import com.galmerom.karmielnow.domain.isMedUser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.galmerom.karmielnow.domain.migrateTheme
import com.google.firebase.messaging.FirebaseMessaging
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.tasks.await

sealed interface Gate {
    data object Loading : Gate
    data object SignedOut : Gate
    data class Denied(val email: String?) : Gate
    data class Ready(val uid: String, val email: String, val role: UserRole) : Gate
}

data class UiState(
    val gate: Gate = Gate.Loading,
    val settings: AppSettings = AppSettings(),
    val news: List<NewsItem> = emptyList(),
    val alerts: List<AlertItem> = emptyList(),
    val events: List<EventItem> = emptyList(),
    val cinema: List<Film> = emptyList(),
    val weather: WeatherSnapshot? = null,
    val liveWeather: WeatherSnapshot? = null,
    val air: AirReading? = null,
    val meta: Map<String, MetaRow> = emptyMap(),
    val cursors: Map<String, Long> = emptyMap(),
    val refreshing: Boolean = false,
    val weatherRefreshing: Boolean = false,
    val signingIn: Boolean = false,
    val authError: String? = null,
    val banner: String? = null,
    val settingsLoaded: Boolean = false,
    val placeSeen: List<Long?> = emptyList(),
    val truckSeen: List<Long?> = emptyList(),
    val dealSeen: List<Long?> = emptyList(),
    val outings: Map<String, List<Outing>> = emptyMap(),
    val trails: List<Outing>? = null,
    val tours: List<Outing>? = null,
    val courses: List<Course>? = null,
    val protocols: List<Protocol>? = null,
    val galHidden: Map<String, Set<String>> = emptyMap(),
    val myHidden: Map<String, Set<String>> = emptyMap(),
    val hideNote: String? = null,
)

class KarmielNowViewModel(app: Application) : AndroidViewModel(app) {
    private val store = SettingsStore(app)
    private val cache = FeedCache(app)
    private val repo = KnRepository()
    private val rolesRepo = RolesRepository()
    private val airRepo = AirRepository()
    private val meteo = OpenMeteoClient()
    private val auth = FirebaseAuth.getInstance()
    private val settingsMutex = Mutex()
    private val settingsReady = CompletableDeferred<Unit>()

    private val _state = MutableStateFlow(UiState())
    val state = _state.asStateFlow()

    private val _toasts = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val toasts = _toasts.asSharedFlow()

    private var activeUid: String? = null
    private var remoteWrite: kotlinx.coroutines.Job? = null

    private val authListener = FirebaseAuth.AuthStateListener { firebaseAuth ->
        viewModelScope.launch { onAuth(firebaseAuth.currentUser) }
    }

    init {
        viewModelScope.launch {
            var first = true
            store.settings.collect { incoming ->
                var settings = incoming
                if (!settings.themeMigrated) {
                    settings = migrateTheme(settings)
                    store.update { settings }
                    return@collect
                }
                if (settings.installTime == 0L) {
                    settings = settings.copy(installTime = System.currentTimeMillis())
                    store.update { settings }
                    return@collect
                }
                _state.update { it.copy(settings = settings, settingsLoaded = true) }
                if (first) {
                    first = false
                    settingsReady.complete(Unit)
                    syncYnetTopic(settings.ynetAlerts)
                }
            }
        }
        auth.addAuthStateListener(authListener)
    }

    fun signIn(context: Context) {
        if (_state.value.signingIn) return
        viewModelScope.launch {
            _state.update { it.copy(signingIn = true, authError = null) }
            try {
                val credentialManager = CredentialManager.create(context)
                val option = GetSignInWithGoogleOption.Builder(WEB_CLIENT_ID).build()
                val request = GetCredentialRequest.Builder().addCredentialOption(option).build()
                val result = credentialManager.getCredential(context, request)
                val credential = result.credential
                if (
                    credential !is CustomCredential ||
                    credential.type != GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
                ) {
                    _state.update { it.copy(signingIn = false, authError = "הכניסה נכשלה. נסה שוב.") }
                    return@launch
                }
                val idToken = GoogleIdTokenCredential.createFrom(credential.data).idToken
                val firebaseCredential = GoogleAuthProvider.getCredential(idToken, null)
                auth.signInWithCredential(firebaseCredential).await()
                _state.update { it.copy(signingIn = false, authError = null) }
            } catch (_: GetCredentialCancellationException) {
                _state.update { it.copy(signingIn = false, authError = "הכניסה בוטלה.") }
            } catch (_: Exception) {
                _state.update { it.copy(signingIn = false, authError = "הכניסה נכשלה. נסה שוב.") }
            }
        }
    }

    fun signOut() {
        viewModelScope.launch {
            runCatching {
                CredentialManager.create(getApplication()).clearCredentialState(ClearCredentialStateRequest())
            }
            cache.clear()
            syncMedTopic(activeUid, false)
            activeUid = null
            auth.signOut()
            _state.update {
                it.copy(
                    gate = Gate.SignedOut,
                    news = emptyList(),
                    alerts = emptyList(),
                    events = emptyList(),
                    cinema = emptyList(),
                    weather = null,
                    liveWeather = null,
                    air = null,
                    meta = emptyMap(),
                    cursors = emptyMap(),
                    refreshing = false,
                    signingIn = false,
                    banner = null,
                    outings = emptyMap(),
                    trails = null,
                    tours = null,
                    courses = null,
                    protocols = null,
                    galHidden = emptyMap(),
                    myHidden = emptyMap(),
                    hideNote = null,
                )
            }
        }
    }

    fun hidePlace(screen: String, id: String, add: Boolean) {
        val uid = (_state.value.gate as? Gate.Ready)?.uid ?: return
        viewModelScope.launch {
            val saved = runCatching { repo.changeHidden(uid, screen, id, add) }.getOrDefault(false)
            if (!saved) {
                _state.update { it.copy(hideNote = "לא הצלחתי לשמור את ההסתרה. נסה שוב כשיש חיבור.") }
                return@launch
            }
            _state.update { current ->
                val set = current.myHidden[screen].orEmpty()
                val next = if (add) set + id else set - id
                current.copy(myHidden = current.myHidden + (screen to next), hideNote = null)
            }
        }
    }

    fun clearHideNote() {
        _state.update { it.copy(hideNote = null) }
    }

    fun refresh(userInitiated: Boolean) {
        val uid = (_state.value.gate as? Gate.Ready)?.uid ?: return
        viewModelScope.launch { refreshNow(uid, userInitiated) }
    }

    fun refreshWeather() {
        if (_state.value.weatherRefreshing) return
        viewModelScope.launch {
            _state.update { it.copy(weatherRefreshing = true, banner = null) }
            val card = runCatching { meteo.fetchKarmiel() }.getOrNull()
            if (card == null) {
                _state.update { it.copy(weatherRefreshing = false) }
                _toasts.emit("רענון מזג האוויר נכשל")
            } else {
                val warnings = _state.value.weather?.warnings.orEmpty()
                _state.update {
                    it.copy(
                        weatherRefreshing = false,
                        liveWeather = WeatherSnapshot(
                            card = card,
                            warnings = warnings,
                            updatedAt = System.currentTimeMillis(),
                            fromPhone = true,
                        ),
                    )
                }
            }
        }
    }

    fun setTheme(themeId: String) = updateSettings { it.copy(themeId = themeId) }

    fun setFont(fontId: String) = updateSettings { it.copy(fontScale = fontId) }

    fun setYnetAlerts(enabled: Boolean) {
        updateSettings { it.copy(ynetAlerts = enabled) }
        syncYnetTopic(enabled)
    }

    fun rememberNewEvents(freshIds: Set<String>, liveIds: Set<String>) {
        val current = _state.value.settings.seenNewEventIds.toSet()
        val next = (current + freshIds).intersect(liveIds)
        if (next == current) return
        updateSettings { it.copy(seenNewEventIds = next.sorted()) }
    }

    fun markOpened(screen: String): Long {
        val settings = _state.value.settings
        val previous = maxOf(settings.openedAt[screen] ?: 0L, settings.installTime)
        updateSettings { it.copy(openedAt = it.openedAt + (screen to System.currentTimeMillis())) }
        return previous
    }

    private var medUid: String? = null
    private var docUid: String? = null

    private fun syncMedTopic(uid: String?, enabled: Boolean) {
        val id = uid ?: medUid ?: return
        viewModelScope.launch {
            val messaging = com.google.firebase.messaging.FirebaseMessaging.getInstance()
            runCatching {
                if (enabled) {
                    messaging.subscribeToTopic("kn_med_$id").await()
                    medUid = id
                } else {
                    messaging.unsubscribeFromTopic("kn_med_$id").await()
                }
            }
        }
    }

    private fun syncDocTopic(uid: String?, enabled: Boolean) {
        val id = uid ?: docUid ?: return
        viewModelScope.launch {
            val messaging = com.google.firebase.messaging.FirebaseMessaging.getInstance()
            runCatching {
                if (enabled) {
                    messaging.subscribeToTopic("kn_doc_$id").await()
                    docUid = id
                } else {
                    messaging.unsubscribeFromTopic("kn_doc_$id").await()
                }
            }
        }
    }

    fun saveAnchor(feed: String, itemId: String, offset: Int) {
        val current = _state.value.settings.anchors[feed]
        if (current?.itemId == itemId && current.offset == offset) return
        updateSettings { it.copy(anchors = it.anchors + (feed to ScrollAnchor(itemId, offset))) }
    }

    fun markRead(feed: String, readAt: Long, itemId: String) {
        val current = _state.value.cursors[feed] ?: 0L
        if (readAt <= current) return
        _state.update { it.copy(cursors = it.cursors + (feed to readAt)) }
        val uid = (_state.value.gate as? Gate.Ready)?.uid ?: return
        viewModelScope.launch {
            runCatching { repo.saveCursor(uid, feed, readAt, itemId) }
            persistCache()
        }
    }

    override fun onCleared() {
        auth.removeAuthStateListener(authListener)
    }

    private suspend fun onAuth(user: FirebaseUser?) {
        settingsReady.await()
        if (user == null) {
            if (_state.value.gate !is Gate.SignedOut) {
                activeUid = null
                _state.update { it.copy(gate = Gate.SignedOut, refreshing = false, signingIn = false) }
            }
            return
        }
        if (user.uid == activeUid && _state.value.gate is Gate.Ready) return
        runCatching { user.reload().await() }
        val fresh = auth.currentUser ?: user
        val email = fresh.email
        if (!fresh.isEmailVerified) {
            activeUid = null
            _state.update { it.copy(gate = Gate.Denied(email), signingIn = false, refreshing = false) }
            return
        }
        val settings = _state.value.settings
        var role = resolveRole(email, settings.cachedUserRole.ifBlank { null })
        if (role == null) {
            val docRole = runCatching { rolesRepo.loadRole(email.orEmpty()) }.getOrNull()
            role = resolveRole(email, docRole)
        }
        if (role == null) {
            activeUid = null
            _state.update { it.copy(gate = Gate.Denied(email), signingIn = false, refreshing = false) }
            return
        }
        if (roleWire(role) != settings.cachedUserRole) {
            store.update { it.copy(cachedUserRole = roleWire(role)) }
        }
        activeUid = fresh.uid
        syncMedTopic(fresh.uid, isMedUser(role))
        syncDocTopic(fresh.uid, true)
        viewModelScope.launch {
            val docRole = runCatching { rolesRepo.loadRole(email.orEmpty()) }.getOrNull()
            val freshRole = resolveRole(email, docRole)
            if (freshRole == null) {
                activeUid = null
                _state.update { it.copy(gate = Gate.Denied(email), signingIn = false) }
                return@launch
            }
            if (freshRole == role) return@launch
            store.update { it.copy(cachedUserRole = roleWire(freshRole)) }
            _state.update { current ->
                val ready = current.gate as? Gate.Ready ?: return@update current
                current.copy(gate = ready.copy(role = freshRole))
            }
        }
        val cached = cache.load()
        _state.update {
            it.copy(
                gate = Gate.Ready(fresh.uid, email ?: "", role),
                news = cached.news,
                alerts = cached.alerts,
                events = cached.events,
                cinema = cached.cinema,
                weather = cached.weather,
                meta = cached.meta,
                cursors = cached.cursors,
                signingIn = false,
                authError = null,
            )
        }
        pullRemoteSettings(fresh.uid)
        refreshNow(fresh.uid, userInitiated = false)
    }

    private suspend fun refreshNow(uid: String, userInitiated: Boolean) {
        val before = fingerprint(_state.value)
        _state.update { it.copy(refreshing = true) }
        val bundle = runCatching { repo.load(uid) }.getOrElse {
            KnBundle(failed = true)
        }
        val catalog = runCatching { repo.loadCatalog(uid) }.getOrNull()
        val air = runCatching { airRepo.load() }.getOrNull()
        var localCursors = emptyMap<String, Long>()
        var after = before
        _state.update { current ->
            localCursors = current.cursors
            val baseNews = bundle.news ?: current.news.filter { it.kind != "astro" }
            val astro = catalog?.astronomy ?: current.news.filter { it.kind == "astro" }
            val merged = current.copy(
                news = mergeAstronomy(baseNews, astro),
                alerts = bundle.alerts ?: current.alerts,
                events = bundle.events ?: current.events,
                cinema = bundle.cinema ?: current.cinema,
                weather = if (bundle.weatherLoaded) bundle.weather else current.weather,
                air = air ?: current.air,
                meta = bundle.meta ?: current.meta,
                cursors = mergeCursors(current.cursors, bundle.cursors),
                refreshing = false,
                banner = bannerFor(bundle, current),
                outings = mergeOutings(current.outings, catalog?.outings),
                trails = catalog?.trails ?: current.trails,
                tours = catalog?.tours ?: current.tours,
                courses = catalog?.courses ?: current.courses,
                protocols = catalog?.protocols ?: current.protocols,
                galHidden = mergeHidden(current.galHidden, catalog?.galHidden),
                myHidden = mergeHidden(current.myHidden, catalog?.myHidden),
            )
            after = fingerprint(merged)
            merged
        }
        if (bundle.news != null || bundle.alerts != null || bundle.events != null || bundle.cinema != null) {
            persistCache()
        }
        pushAheadCursors(uid, localCursors, bundle.cursors)
        val places = runCatching { withContext(Dispatchers.Default) { PlacesRepository().load() } }.getOrNull()
        val trucks = runCatching { withContext(Dispatchers.Default) { TrucksRepository().load() } }.getOrNull()
        val deals = runCatching { withContext(Dispatchers.Default) { DealsRepository().load() } }.getOrNull()
        _state.update {
            it.copy(
                placeSeen = places?.map { place -> place.firstSeenAt } ?: it.placeSeen,
                truckSeen = trucks?.map { truck -> truck.firstSeen } ?: it.truckSeen,
                dealSeen = deals?.chains?.map { chain -> chain.firstSeenAt } ?: it.dealSeen,
            )
        }
        if (userInitiated) {
            when {
                bundle.failed && bundle.news == null && bundle.alerts == null -> _toasts.emit("הרענון נכשל")
                after == before -> _toasts.emit("אין עדכונים חדשים")
            }
        }
    }

    private fun bannerFor(bundle: KnBundle, current: UiState): String? {
        val familyDenied = bundle.denied && current.gate is Gate.Ready
        if (familyDenied && bundle.news == null && bundle.alerts == null && bundle.events == null) {
            return "החשבון מורשה, אבל Firestore עדיין חוסם את הקריאה. צריך לפרסם את חוקי kn_."
        }
        if (bundle.failed && current.news.isEmpty() && current.alerts.isEmpty() && bundle.news == null) {
            return "אין חיבור, ואין נתונים שמורים בטלפון."
        }
        return null
    }

    private suspend fun pullRemoteSettings(uid: String) {
        val remote = runCatching { repo.loadSettings(uid) }.getOrNull() ?: return
        val local = _state.value.settings
        if (remote.updatedAt > local.updatedAt && remote.themeId != null && remote.fontScale != null) {
            store.update {
                it.copy(
                    themeId = remote.themeId,
                    fontScale = remote.fontScale,
                    homeArea = remote.homeArea ?: it.homeArea,
                    updatedAt = remote.updatedAt,
                )
            }
        }
    }

    private fun syncYnetTopic(enabled: Boolean) {
        viewModelScope.launch {
            val messaging = FirebaseMessaging.getInstance()
            runCatching {
                if (enabled) messaging.subscribeToTopic(YNET_TOPIC).await()
                else messaging.unsubscribeFromTopic(YNET_TOPIC).await()
            }
        }
    }

    private fun updateSettings(block: (AppSettings) -> AppSettings) {
        val uid = (_state.value.gate as? Gate.Ready)?.uid
        viewModelScope.launch {
            val saved = settingsMutex.withLock {
                val now = System.currentTimeMillis()
                store.update { block(it).copy(updatedAt = now) }
            }
            if (uid != null) {
                remoteWrite?.cancel()
                remoteWrite = viewModelScope.launch {
                    runCatching { repo.saveSettings(uid, saved.themeId, saved.fontScale, saved.updatedAt) }
                }
            }
        }
    }

    private suspend fun persistCache() {
        val state = _state.value
        cache.save(
            CacheFile(
                savedAt = System.currentTimeMillis(),
                news = state.news,
                alerts = state.alerts,
                events = state.events,
                cinema = state.cinema,
                weather = state.weather,
                meta = state.meta,
                cursors = state.cursors,
            ),
        )
    }

    private fun mergeCursors(local: Map<String, Long>, remote: Map<String, Long>?): Map<String, Long> {
        if (remote == null) return local
        val keys = local.keys + remote.keys
        return keys.associateWith { feed -> maxOf(local[feed] ?: 0L, remote[feed] ?: 0L) }
    }

    private fun pushAheadCursors(uid: String, local: Map<String, Long>, remote: Map<String, Long>?) {
        if (remote == null) return
        val feeds = listOf(FEED_NEWS, FEED_ALERTS, FEED_RAIL, FEED_EVENTS, FEED_CINEMA)
        feeds.forEach { feed ->
            val here = local[feed] ?: 0L
            val there = remote[feed] ?: 0L
            if (here > there) {
                viewModelScope.launch { runCatching { repo.saveCursor(uid, feed, here, "") } }
            }
        }
    }

    private fun mergeOutings(
        current: Map<String, List<Outing>>,
        incoming: Map<String, List<Outing>?>?,
    ): Map<String, List<Outing>> {
        if (incoming == null) return current
        val next = current.toMutableMap()
        incoming.forEach { (key, value) -> if (value != null) next[key] = value }
        return next
    }

    private fun mergeHidden(
        current: Map<String, Set<String>>,
        incoming: Map<String, Set<String>?>?,
    ): Map<String, Set<String>> {
        if (incoming == null) return current
        val next = current.toMutableMap()
        incoming.forEach { (key, value) -> if (value != null) next[key] = value }
        return next
    }

    private fun fingerprint(state: UiState): String = buildString {
        append(state.news.joinToString(",") { it.id })
        append('|')
        append(state.alerts.joinToString(",") { it.id })
        append('|')
        append(state.events.joinToString(",") { it.id })
        append('|')
        append(state.cinema.joinToString(",") { it.id })
        append('|')
        append(state.weather?.updatedAt ?: 0L)
    }
}
