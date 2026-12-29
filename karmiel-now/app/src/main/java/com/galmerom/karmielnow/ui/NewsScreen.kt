package com.galmerom.karmielnow.ui

import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Article
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import coil3.compose.AsyncImage
import com.galmerom.karmielnow.UiState
import com.galmerom.karmielnow.domain.FEED_NEWS
import com.galmerom.karmielnow.domain.NEWS_CHIP_CATEGORIES
import com.galmerom.karmielnow.domain.newsSummaryHasControl
import com.galmerom.karmielnow.domain.NewsItem
import com.galmerom.karmielnow.domain.buildNewsSearchIndex
import com.galmerom.karmielnow.domain.filterNewsBySearch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.withContext
import com.galmerom.karmielnow.domain.applyHeartsOnly
import com.galmerom.karmielnow.domain.applyHiddenFeed
import com.galmerom.karmielnow.domain.applyOnlyNew
import com.galmerom.karmielnow.domain.feedStaleBanner
import com.galmerom.karmielnow.domain.filterNewsCategory
import com.galmerom.karmielnow.domain.formatFeedStamp
import com.galmerom.karmielnow.domain.freshnessLabel
import com.galmerom.karmielnow.domain.freshnessMillis
import com.galmerom.karmielnow.domain.newsDisplayTitle
import com.galmerom.karmielnow.domain.newsForHome
import com.galmerom.karmielnow.domain.newsLinks
import com.galmerom.karmielnow.domain.splitNew

/**
 * News feed.
 *
 * [onYnetAlerts] is the same `setYnetAlerts` the side menu uses (item 8): it
 * writes `settings.ynetAlerts` and subscribes/unsubscribes the news topic, so
 * this switch and the side-menu switch always show the same state. The checked
 * state is read from `state.settings.ynetAlerts` (default `true`). The default
 * no-op keeps existing call sites compiling until the caller wires it; with the
 * no-op the switch simply stays at the stored value.
 */
@Composable
fun NewsScreen(
    state: UiState,
    now: Long,
    dotFloor: Long,
    onYnetAlerts: (Boolean) -> Unit = {},
) {
    val context = LocalContext.current
    val hearts = rememberFeedHearts("news")
    val hidden = rememberFeedHidden("news")
    var category by remember { mutableStateOf("all") }
    var onlyNew by remember { mutableStateOf(false) }
    var heartsOnly by remember { mutableStateOf(false) }
    var hiddenOnly by remember { mutableStateOf(false) }
    var showFilterSheet by remember { mutableStateOf(false) }
    val (compact, toggleCompact) = rememberCompactView("news")
    var zoom by remember { mutableStateOf<String?>(null) }
    var video by remember { mutableStateOf<NewsItem?>(null) }
    var query by rememberSaveable { mutableStateOf("") }
    var debouncedQuery by remember { mutableStateOf("") }
    var searchIndex by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var matchedIds by remember { mutableStateOf<Set<String>?>(null) }
    // Fast search (R3-5, APP_RULES 23): index built when the news data
    // changes, 250 ms typing debounce, filtering on Dispatchers.Default.
    LaunchedEffect(state.news) {
        searchIndex = withContext(Dispatchers.Default) { buildNewsSearchIndex(state.news) }
    }
    LaunchedEffect(Unit) {
        snapshotFlow { query }.collectLatest { typed ->
            if (typed.isBlank()) {
                debouncedQuery = ""
            } else {
                delay(250)
                debouncedQuery = typed
            }
        }
    }
    LaunchedEffect(searchIndex, debouncedQuery, state.news) {
        matchedIds = if (debouncedQuery.isBlank()) {
            null
        } else {
            withContext(Dispatchers.Default) {
                filterNewsBySearch(state.news, searchIndex, debouncedQuery).map { it.id }.toSet()
            }
        }
    }
    val searchIds = matchedIds
    val filteredAll = applyHiddenFeed(
        applyHeartsOnly(
            applyOnlyNew(filterNewsCategory(newsForHome(state.news, now), category), onlyNew, { it.firstSeenAt }, dotFloor),
            heartsOnly,
            hearts.ids,
        ) { it.id },
        hidden.ids,
        hiddenOnly,
    ) { it.id }
    val filtered = if (searchIds == null) filteredAll else filteredAll.filter { it.id in searchIds }
    val activeFilters = buildList {
        if (category != "all") {
            add(
                ActiveFilter(NEWS_CHIP_CATEGORIES.firstOrNull { it.first == category }?.second ?: category) {
                    category = "all"
                },
            )
        }
        if (onlyNew) add(ActiveFilter("חדשים") { onlyNew = false })
        if (hiddenOnly) add(ActiveFilter("מוסתרים") { hiddenOnly = false })
    }
    val filterCount = activeFilterCount(listOf(category != "all", onlyNew, hiddenOnly))
    Column(Modifier.fillMaxSize()) {
        FeedSearchBar(
            query,
            { query = it },
            "חיפוש בחדשות",
            heartsOnly,
            { heartsOnly = !heartsOnly },
            Modifier.padding(horizontal = 12.dp, vertical = 2.dp),
            trailing = {
                UnifiedFilterButton(filterCount, onClick = { showFilterSheet = true })
                ViewSwitcher(compact, toggleCompact)
            },
        )
        ActiveFilterChips(activeFilters, Modifier.padding(horizontal = 12.dp))
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp),
            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
        ) {
            Text(
                "התראות חדשות",
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.weight(1f),
            )
            Switch(checked = state.settings.ynetAlerts, onCheckedChange = onYnetAlerts)
        }
        hearts.error?.let { Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(horizontal = 12.dp)) }
        hidden.error?.let { Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(horizontal = 12.dp)) }
        MetaLine(freshnessLabel(freshnessMillis(state.meta, FEED_NEWS, filtered.map { it.publishedAt }), now))
        feedStaleBanner(state.meta, FEED_NEWS, "חלק ממקורות החדשות לא התעדכנו זמנית")?.let { MetaLine(it) }
        if (filtered.isEmpty()) {
            EmptyNote(
                when {
                    debouncedQuery.isNotBlank() -> "לא נמצאו חדשות בחיפוש"
                    hiddenOnly -> "אין פריטים מוסתרים."
                    heartsOnly -> "אין לבבות בסינון הזה."
                    onlyNew -> "אין ידיעות חדשות."
                    else -> "אין ידיעות להצגה."
                },
            )
        }
        val (freshRaw, rest) = splitNew(filtered, { it.firstSeenAt }, dotFloor)
        val fresh = freshRaw.sortedByDescending { it.firstSeenAt ?: 0L }
        ScrollableFeed(Modifier.weight(1f)) {
            if (fresh.isNotEmpty()) {
                item(key = "new-header") { NewSectionHeader() }
                items(fresh, key = { "new-${it.id}" }) { item ->
                    NewsCard(
                        item,
                        true,
                        item.id in hearts.ids,
                        { hearts.toggle(item.id) },
                        hiddenOnly,
                        { hidden.toggle(item.id, !hiddenOnly) },
                        { zoom = item.imageUrl },
                        { video = item },
                        compact,
                    )
                }
                item(key = "new-end") { NewSectionEnd() }
            }
            items(rest, key = { it.id }) { item ->
                NewsCard(
                    item,
                    false,
                    item.id in hearts.ids,
                    { hearts.toggle(item.id) },
                    hiddenOnly,
                    { hidden.toggle(item.id, !hiddenOnly) },
                    { zoom = item.imageUrl },
                    { video = item },
                    compact,
                )
            }
        }
    }
    if (showFilterSheet) {
        UnifiedFilterSheet(
            resultLabel = "הצג ${filtered.size} כתבות",
            onReset = {
                category = "all"
                onlyNew = false
                hiddenOnly = false
            },
            onDismiss = { showFilterSheet = false },
        ) {
            FilterSection("מקורות", Icons.Outlined.Article) {
                FilterChipGroup {
                    NEWS_CHIP_CATEGORIES.forEach { (id, label) ->
                        FilterOptionChip(label, category == id) { category = id }
                    }
                }
            }
            FilterSection("עוד אפשרויות", Icons.Outlined.Tune) {
                FilterChipGroup {
                    FilterOptionChip("חדשים", onlyNew) { onlyNew = !onlyNew }
                    FilterOptionChip("מוסתרים", hiddenOnly) { hiddenOnly = !hiddenOnly }
                }
            }
        }
    }
    zoom?.let { url ->
        Dialog(onDismissRequest = { zoom = null }) {
            androidx.compose.material3.Surface(color = androidx.compose.ui.graphics.Color.White) {
                AsyncImage(url, contentDescription = "תמונה", modifier = Modifier.fillMaxWidth(), contentScale = ContentScale.Fit)
            }
        }
    }
    video?.let { item -> VideoDialog(item) { video = null } }
}

private fun openArticle(context: android.content.Context, item: NewsItem) {
    if (item.url.isNotBlank()) openHttp(context, item.url)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun NewsCard(
    item: NewsItem,
    isNew: Boolean,
    hearted: Boolean,
    onHeart: () -> Unit,
    hiddenOnly: Boolean,
    onHide: () -> Unit,
    onImage: () -> Unit,
    onVideo: () -> Unit,
    compact: Boolean = false,
) {
    val context = LocalContext.current
    var summaryExpanded by remember(item.id, item.summary) { mutableStateOf(false) }
    var summaryOverflows by remember(item.id, item.summary) { mutableStateOf(false) }
    FeedCard(highlighted = false, onClick = { openArticle(context, item) }) {
        if (compact) {
            // Compact card (R109-4): small image, title and one line, no
            // separate button rows; tapping the card opens the article.
            if (isNew) Text("חדש", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Column(Modifier.weight(1f)) {
                    FeedTitleRow(
                        newsDisplayTitle(item),
                        hearted,
                        onHeart,
                        titleModifier = Modifier.clickable { openArticle(context, item) },
                    )
                    Text(
                        item.summaryLine?.takeIf { it.isNotBlank() }
                            ?: item.summary?.takeIf { it.isNotBlank() }
                            ?: formatFeedStamp(item.publishedAt),
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                when (item.mediaKind) {
                    "image" -> {
                        val url = item.imageUrl?.takeIf { it.isNotBlank() }
                        if (url != null) NewsThumb(url, newsDisplayTitle(item), onImage)
                    }
                    "video" -> {
                        val thumb = item.videoThumbUrl?.takeIf { it.isNotBlank() } ?: item.imageUrl?.takeIf { it.isNotBlank() }
                        if (thumb != null) NewsThumb(thumb, "סרטון", onVideo, playMark = true)
                    }
                }
            }
            return@FeedCard
        }
        // Full card (R109-3/R109-5): image or video thumbnail full width at
        // the top of the white rounded card; tapping opens it full screen.
        when (item.mediaKind) {
            "image" -> FullWidthPhoto(item.imageUrl, newsDisplayTitle(item), onImage)
            "video" -> {
                val thumb = item.videoThumbUrl?.takeIf { it.isNotBlank() } ?: item.imageUrl?.takeIf { it.isNotBlank() }
                if (thumb != null) {
                    Box(Modifier.fillMaxWidth().clickable(onClick = onVideo)) {
                        FullWidthPhoto(thumb, "סרטון", onVideo)
                        Text(
                            "▶",
                            style = MaterialTheme.typography.headlineLarge,
                            color = androidx.compose.ui.graphics.Color.White,
                            modifier = Modifier.align(Alignment.Center),
                        )
                    }
                } else {
                    TextButton(onClick = onVideo) { Text("▶ סרטון") }
                }
            }
        }
        if (isNew) Text("חדש", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge)
        if (item.category == "alerts") {
            Text(
                "התרעה · ${item.alertKindHe.orEmpty()}",
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.labelLarge,
            )
            item.area?.takeIf { it.isNotBlank() }?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
            item.until?.let { Text("עד ${com.galmerom.karmielnow.domain.formatClock(it)}", style = MaterialTheme.typography.bodyMedium) }
        }
        FeedTitleRow(
            newsDisplayTitle(item),
            hearted,
            onHeart,
            titleModifier = Modifier.clickable { openArticle(context, item) },
        )
        item.summaryLine?.takeIf { it.isNotBlank() }?.let {
            Text(it, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.fillMaxWidth())
        }
        item.summary?.takeIf { it.isNotBlank() }?.let { summary ->
            // Collapsed summary: up to 7 lines (R109-6), decided by rendered
            // visual lines, not by counting line breaks.
            Text(
                summary,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = if (summaryExpanded) Int.MAX_VALUE else 7,
                overflow = TextOverflow.Ellipsis,
                onTextLayout = { layout ->
                    if (!summaryExpanded) summaryOverflows = layout.hasVisualOverflow
                },
                modifier = Modifier.fillMaxWidth().clickable {
                    if (newsSummaryHasControl(summary, summaryOverflows, summaryExpanded)) {
                        summaryExpanded = !summaryExpanded
                    }
                },
            )
            if (newsSummaryHasControl(summary, summaryOverflows, summaryExpanded)) {
                TextButton(onClick = { summaryExpanded = !summaryExpanded }) {
                    Text(if (summaryExpanded) "הסתר טקסט" else "קרא עוד")
                }
            }
        }
        // One bottom row (R109-7): date and source, «לכתבה המלאה ›», and the
        // hide action on the left (end side in RTL).
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FlowRow(
                modifier = Modifier.weight(1f),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(formatFeedStamp(item.publishedAt), style = MaterialTheme.typography.labelLarge)
                newsLinks(item).forEach { source ->
                    val label = source.name.ifBlank { "מקור" }
                    Text(
                        "· $label",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = if (source.url.isBlank()) Modifier else Modifier.clickable { openHttp(context, source.url) },
                    )
                }
                if (item.url.isNotBlank()) {
                    Text(
                        "לכתבה המלאה ›",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.clickable { openArticle(context, item) },
                    )
                }
            }
            TextButton(onClick = onHide) {
                Text(if (hiddenOnly) "בטל הסתרה" else "הסתר", maxLines = 1, softWrap = false)
            }
        }
    }
}

@Composable
private fun NewsThumb(url: String, description: String, onClick: () -> Unit, playMark: Boolean = false) {
    var failed by remember(url) { mutableStateOf(false) }
    if (failed) {
        if (playMark) TextButton(onClick = onClick) { Text("▶ סרטון") }
        return
    }
    Box(Modifier.clickable(onClick = onClick)) {
        SideThumbnail(url, 0, description, null, width = 110.dp, height = 82.dp)
        if (playMark) {
            Text(
                "▶",
                style = MaterialTheme.typography.headlineMedium,
                modifier = Modifier.align(androidx.compose.ui.Alignment.Center),
            )
        }
    }
}

@Composable
private fun VideoDialog(item: NewsItem, onClose: () -> Unit) {
    val context = LocalContext.current
    var failed by remember { mutableStateOf(item.videoUrl.isNullOrBlank()) }
    val player = remember(item.id) {
        ExoPlayer.Builder(context).build().apply {
            item.videoUrl?.let {
                setMediaItem(MediaItem.fromUri(it))
                prepare()
                playWhenReady = true
            }
            addListener(object : Player.Listener {
                override fun onPlayerError(error: PlaybackException) { failed = true }
            })
        }
    }
    DisposableEffect(player) { onDispose { player.release() } }
    Dialog(onDismissRequest = onClose) {
        Column(Modifier.fillMaxWidth().background(androidx.compose.ui.graphics.Color.White)) {
            if (!failed) {
                AndroidView(
                    factory = { PlayerView(it).apply { this.player = player } },
                    modifier = Modifier.fillMaxWidth().aspectRatio(16f / 9f),
                )
            } else if (!item.embedUrl.isNullOrBlank()) {
                AndroidView(
                    factory = { ctx ->
                        WebView(ctx).apply {
                            webViewClient = WebViewClient()
                            settings.javaScriptEnabled = true
                            loadUrl(item.embedUrl)
                        }
                    },
                    modifier = Modifier.fillMaxWidth().aspectRatio(16f / 9f),
                )
            } else {
                Text("לא ניתן לנגן את הסרטון.")
            }
            TextButton(onClick = onClose) { Text("סגור") }
        }
    }
}