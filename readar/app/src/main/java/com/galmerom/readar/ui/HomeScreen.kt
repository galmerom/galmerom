package com.galmerom.readar.ui

import android.media.MediaPlayer
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.galmerom.readar.domain.BookGroup
import com.galmerom.readar.domain.PendingAudio
import com.galmerom.readar.domain.Recommendation
import com.galmerom.readar.domain.SELF_ID
import com.galmerom.readar.domain.activeGroups
import com.galmerom.readar.domain.buildGroups
import com.galmerom.readar.domain.displayAuthor
import com.galmerom.readar.domain.displayTitle
import com.galmerom.readar.R
import com.galmerom.readar.domain.formatRecommendationDate
import com.galmerom.readar.domain.genreColor
import com.galmerom.readar.domain.fitScale
import com.galmerom.readar.domain.isNewGroup
import com.galmerom.readar.domain.layoutBubbles
import com.galmerom.readar.domain.matchesPending
import com.galmerom.readar.domain.matchesQuery
import com.galmerom.readar.domain.mineAndOthers
import com.galmerom.readar.domain.pendingRecommendations
import com.galmerom.readar.domain.personName
import com.galmerom.readar.domain.radarGroups
import com.galmerom.readar.domain.scoreLabel
import com.galmerom.readar.domain.sortGroups
import com.galmerom.readar.domain.sortGroupsNewFirst
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

private sealed interface FeedRow {
    val key: String

    data class Queue(val item: PendingAudio) : FeedRow { override val key = "q-${item.id}" }
    data class Waiting(val rec: Recommendation) : FeedRow { override val key = "w-${rec.id}" }
    data class Heading(val title: String) : FeedRow { override val key = "h-$title" }
    data class Card(val group: BookGroup, val fresh: Boolean) : FeedRow { override val key = "b-${group.book.id}" }
    data object Line : FeedRow { override val key = "line" }
}

@Composable
fun HomePane(state: HomeState, vm: ReadarViewModel, modifier: Modifier = Modifier) {
    val fraction by animateFloatAsState(
        targetValue = if (state.radarOpen) 1f else 0.35f,
        animationSpec = tween(420),
        label = "radar",
    )
    val groups = remember(state.books, state.recs, state.settings.weights) {
        buildGroups(state.books, state.recs, state.settings.weights)
    }
    val radar = remember(groups) { radarGroups(groups) }
    Column(modifier.fillMaxSize()) {
        Split(
            fraction = fraction,
            radar = {
                Radar(
                    groups = radar,
                    open = state.radarOpen,
                    genreColors = state.settings.genreColors,
                    onToggle = vm::toggleRadar,
                    onOpen = vm::openBook,
                )
            },
            feed = {
                Feed(
                    state = state,
                    vm = vm,
                    groups = groups,
                )
            },
        )
    }
}

@Composable
private fun Split(
    fraction: Float,
    radar: @Composable () -> Unit,
    feed: @Composable () -> Unit,
) {
    Layout(
        content = {
            Box(Modifier.fillMaxSize()) { radar() }
            Box(Modifier.fillMaxSize()) { feed() }
        },
        modifier = Modifier.fillMaxSize(),
    ) { measurables, constraints ->
        val radarHeight = (constraints.maxHeight * fraction).roundToInt().coerceIn(0, constraints.maxHeight)
        val feedHeight = (constraints.maxHeight - radarHeight).coerceAtLeast(0)
        val radarPlaceable = measurables[0].measure(
            constraints.copy(minHeight = radarHeight, maxHeight = radarHeight),
        )
        val feedPlaceable = measurables[1].measure(
            constraints.copy(minHeight = feedHeight, maxHeight = feedHeight),
        )
        layout(constraints.maxWidth, constraints.maxHeight) {
            radarPlaceable.place(0, 0)
            feedPlaceable.place(0, radarHeight)
        }
    }
}

@Composable
private fun Radar(
    groups: List<BookGroup>,
    open: Boolean,
    genreColors: Map<String, Long>,
    onToggle: () -> Unit,
    onOpen: (String) -> Unit,
) {
    val slots = remember(groups) { layoutBubbles(groups.map { it.book.id to it.score }) }
    val byId = remember(groups) { groups.associateBy { it.book.id } }
    val scale = remember { mutableFloatStateOf(1f) }
    val pan = remember { mutableStateOf(Offset.Zero) }
    var fitted by remember(slots) { mutableStateOf(false) }
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    Box(
        Modifier
            .fillMaxSize()
            .clipToBounds()
            .pointerInput(slots, rtl) {
                detectTransformGestures { _, delta, zoom, _ ->
                    scale.floatValue = (scale.floatValue * zoom).coerceIn(0.35f, 6f)
                    val dx = if (rtl) -delta.x else delta.x
                    pan.value += Offset(dx, delta.y)
                }
            }
            .pointerInput(slots) {
                detectTapGestures { tap ->
                    val center = Offset(size.width / 2f, size.height / 2f)
                    val current = scale.floatValue.coerceAtLeast(0.2f)
                    val virtual = Offset(
                        (tap.x - center.x - pan.value.x) / current,
                        (tap.y - center.y - pan.value.y) / current,
                    )
                    val hit = slots
                        .filter { slot ->
                            hypot(slot.cx - virtual.x, slot.cy - virtual.y) <= slot.radius + 48f / current
                        }
                        .minByOrNull { hypot(it.cx - virtual.x, it.cy - virtual.y) }
                    if (hit != null) onOpen(hit.id)
                }
            },
    ) {
        if (groups.isEmpty()) {
            EmptyNote("עדיין אין ספרים בפיד. המלצה קולית או כפתור + יוסיפו את הבועה הראשונה.")
        }
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val density = LocalDensity.current
            LaunchedEffect(slots, maxWidth, maxHeight) {
                if (!fitted && slots.isNotEmpty()) {
                    val widthPx = with(density) { maxWidth.toPx() }
                    val heightPx = with(density) { maxHeight.toPx() }
                    scale.floatValue = fitScale(slots, widthPx, heightPx)
                    pan.value = Offset.Zero
                    fitted = true
                }
            }
            val centerX = with(density) { maxWidth.toPx() } / 2f
            val centerY = with(density) { maxHeight.toPx() } / 2f
            slots.forEach { slot ->
                val group = byId[slot.id] ?: return@forEach
                val left = centerX + pan.value.x + (slot.cx - slot.radius) * scale.floatValue
                val top = centerY + pan.value.y + (slot.cy - slot.radius) * scale.floatValue
                val diameter = slot.radius * 2f * scale.floatValue
                ScoreBubble(
                    group = group,
                    diameterPx = diameter,
                    bubbleColor = Color(genreColor(group.book.genre, genreColors)),
                    modifier = Modifier.offset { IntOffset(left.roundToInt(), top.roundToInt()) },
                )
            }
        }
        IconButton(
            onClick = onToggle,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 12.dp)
                .shadow(6.dp, CircleShape)
                .clip(CircleShape)
                .background(Color.White),
        ) {
            Icon(
                if (open) Icons.Filled.KeyboardArrowDown else Icons.Filled.KeyboardArrowUp,
                contentDescription = if (open) "פתיחת הפיד" else "חזרה לרדאר",
            )
        }
    }
}

@Composable
private fun ScoreBubble(group: BookGroup, diameterPx: Float, bubbleColor: Color, modifier: Modifier) {
    val density = LocalDensity.current
    val diameter = with(density) { diameterPx.toDp() }
    val titleSize = with(density) { (diameterPx * 0.16f).coerceIn(18f, 40f).toSp() }
    val scoreSize = with(density) { (diameterPx * 0.09f).coerceIn(14f, 24f).toSp() }
    val base = bubbleColor
    val light = lerp(base, Color.White, 0.46f)
    val deep = lerp(base, Color(0xFF2A2118), 0.34f)
    val model = coverModel(group.book)
    Box(
        modifier
            .width(diameter)
            .shadow(14.dp, CircleShape, clip = false)
            .size(diameter)
            .clip(CircleShape)
            .background(
                Brush.radialGradient(
                    colors = listOf(light, base, deep),
                    center = Offset(diameterPx * 0.32f, diameterPx * 0.28f),
                    radius = diameterPx * 0.85f,
                ),
            ),
        contentAlignment = Alignment.Center,
    ) {
        var failed by remember(model) { mutableStateOf(false) }
        if (model != null && !failed) {
            coil3.compose.AsyncImage(
                model = model,
                contentDescription = group.book.displayTitle(),
                modifier = Modifier.fillMaxSize(),
                contentScale = androidx.compose.ui.layout.ContentScale.Fit,
                onError = { failed = true },
            )
            Box(
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .background(Color(0xF21A1A1A))
                    .padding(horizontal = 8.dp, vertical = 6.dp),
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                    Text(
                        group.book.displayTitle(),
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = titleSize,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        scoreLabel(group.score),
                        color = Color(0xFFFFE08A),
                        fontWeight = FontWeight.SemiBold,
                        fontSize = scoreSize,
                        maxLines = 1,
                    )
                }
            }
        } else {
            Column(
                Modifier.padding(horizontal = diameter * 0.08f),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Image(
                    painterResource(R.drawable.ic_default_cover),
                    contentDescription = "כריכת ברירת מחדל",
                    modifier = Modifier.fillMaxWidth(0.55f),
                    contentScale = androidx.compose.ui.layout.ContentScale.Fit,
                )
                Text(
                    group.book.displayTitle(),
                    color = Color(0xFF1A1A1A),
                    fontWeight = FontWeight.Bold,
                    fontSize = titleSize,
                    lineHeight = titleSize * 1.15f,
                    textAlign = TextAlign.Center,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    scoreLabel(group.score),
                    color = Color(0xFF3A2A1C),
                    fontWeight = FontWeight.SemiBold,
                    fontSize = scoreSize,
                    maxLines = 1,
                )
            }
        }
        Box(
            Modifier
                .align(Alignment.TopStart)
                .padding(start = diameter * 0.16f, top = diameter * 0.12f)
                .size(diameter * 0.22f)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.38f)),
        )
    }
}

@Composable
private fun BoxWithConstraints(
    modifier: Modifier,
    content: @Composable androidx.compose.foundation.layout.BoxWithConstraintsScope.() -> Unit,
) {
    androidx.compose.foundation.layout.BoxWithConstraints(modifier, content = content)
}

@Composable
private fun Feed(state: HomeState, vm: ReadarViewModel, groups: List<BookGroup>) {
    val filtered = groups.filter { matchesQuery(it, state.search, state.genre) }
    val (mine, others) = mineAndOthers(filtered, state.personFilter)
    val orderedMine = if (state.newFirst) sortGroupsNewFirst(mine, state.feedMark) else sortGroups(mine)
    val orderedOthers = if (state.newFirst) sortGroupsNewFirst(others, state.feedMark) else sortGroups(others)
    val waiting = pendingRecommendations(state.recs).filter { matchesPending(it, state.search) }
    val otherPeople = activeGroups(groups)
        .filter { it.book.recipientId != SELF_ID }
        .map { it.book.recipientId }
        .distinct()
    val genres = groups.map { it.book.genre }.filter { it.isNotBlank() }.distinct().sorted()
    val rows = buildList {
        state.pending.forEach { add(FeedRow.Queue(it)) }
        if (waiting.isNotEmpty()) {
            add(FeedRow.Heading("ממתין לשיוך"))
            waiting.forEach { add(FeedRow.Waiting(it)) }
        }
        orderedMine.forEach { add(FeedRow.Card(it, isNewGroup(it, state.feedMark))) }
        if (orderedOthers.isNotEmpty() || otherPeople.isNotEmpty()) {
            add(FeedRow.Line)
            orderedOthers.forEach { add(FeedRow.Card(it, isNewGroup(it, state.feedMark))) }
        }
    }
    val listState = rememberLazyListState()
    var showJump by remember { mutableStateOf(false) }
    var jumped by remember(state.feedMark) { mutableStateOf(false) }
    LaunchedEffect(state.scrollToBookId, rows) {
        val id = state.scrollToBookId ?: return@LaunchedEffect
        val index = rows.indexOfFirst { it is FeedRow.Card && it.group.book.id == id }
        if (index >= 0) listState.animateScrollToItem(index)
        vm.consumeScroll()
    }
    LaunchedEffect(rows, state.radarOpen) {
        if (state.radarOpen || jumped) return@LaunchedEffect
        val index = rows.indexOfFirst { it is FeedRow.Card && it.fresh }
        if (index >= 0) {
            listState.scrollToItem(index)
            jumped = true
        }
    }
    LaunchedEffect(listState) {
        var last = 0
        androidx.compose.runtime.snapshotFlow {
            listState.firstVisibleItemIndex * 100_000 + listState.firstVisibleItemScrollOffset
        }.collect { pos ->
            if (pos + 40 < last) showJump = true
            val info = listState.layoutInfo
            val lastVisible = info.visibleItemsInfo.lastOrNull()?.index ?: 0
            if (info.totalItemsCount == 0 || lastVisible >= info.totalItemsCount - 1) showJump = false
            last = pos
        }
    }
    val player = rememberPlayer()
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            OutlinedTextField(
                value = state.search,
                onValueChange = vm::setSearch,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
                singleLine = true,
                label = { Text("חיפוש") },
            )
            Row(
                Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                FilterChip(selected = state.genre == null, onClick = { vm.setGenre(null) }, label = { Text("כל הז׳אנרים") })
                genres.forEach { genre ->
                    FilterChip(selected = state.genre == genre, onClick = { vm.setGenre(genre) }, label = { Text(genre) })
                }
                FilterChip(selected = state.newFirst, onClick = vm::toggleNewFirst, label = { Text("חדשים") })
            }
            if (rows.isEmpty()) {
                EmptyNote(
                    if (state.search.isNotBlank() || state.genre != null) {
                        "אין ספרים שמתאימים לחיפוש."
                    } else {
                        "הפיד ריק. לחצי על המיקרופון או על + כדי להוסיף המלצה."
                    },
                )
            } else {
                LazyColumn(
                    state = listState,
                    contentPadding = PaddingValues(bottom = 88.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp),
                ) {
                    items(rows, key = { it.key }) { row ->
                        when (row) {
                            is FeedRow.Queue -> QueueCard(row.item, vm)
                            is FeedRow.Waiting -> WaitingCard(row.rec, vm)
                            is FeedRow.Heading -> Text(row.title, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 8.dp))
                            is FeedRow.Line -> OthersHeader(state, otherPeople, vm)
                            is FeedRow.Card -> BookCard(
                                group = row.group,
                                fresh = row.fresh,
                                expanded = state.expandedBookId == row.group.book.id,
                                peopleName = personName(state.people, row.group.book.recipientId),
                                showRecipient = row.group.book.recipientId != SELF_ID,
                                player = player,
                                vm = vm,
                                context = context,
                                genreColors = state.settings.genreColors,
                            )
                        }
                    }
                }
            }
        }
        if (showJump && rows.size > 4) {
            IconButton(
                onClick = {
                    scope.launch {
                        if (rows.isNotEmpty()) listState.animateScrollToItem(rows.lastIndex)
                        showJump = false
                    }
                },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(12.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary),
            ) {
                Icon(Icons.Filled.KeyboardArrowDown, contentDescription = "לפריט האחרון", tint = Color.White)
            }
        }
    }
}

@Composable
private fun OthersHeader(state: HomeState, ids: List<String>, vm: ReadarViewModel) {
    Column(Modifier.padding(top = 12.dp)) {
        Text("לאחרים", fontWeight = FontWeight.Bold)
        Spacer(
            Modifier
                .padding(vertical = 6.dp)
                .fillMaxWidth()
                .height(2.dp)
                .background(MaterialTheme.colorScheme.primary),
        )
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            FilterChip(selected = state.personFilter == null, onClick = { vm.setPersonFilter(null) }, label = { Text("הכול") })
            ids.forEach { id ->
                FilterChip(
                    selected = state.personFilter == id,
                    onClick = { vm.setPersonFilter(id) },
                    label = { Text(personName(state.people, id)) },
                )
            }
        }
    }
}

@Composable
private fun QueueCard(item: PendingAudio, vm: ReadarViewModel) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(item.error ?: "הקלטה ממתינה לתמלול", fontWeight = FontWeight.Bold)
            Text("ההקלטה שמורה בטלפון ותסונכרן כשיהיה חיבור.")
            Row {
                TextButton(onClick = { vm.retryPending(item.id) }) { Text("נסי שוב") }
                TextButton(onClick = { vm.discardPending(item.id) }) { Text("בטלי") }
            }
        }
    }
}

@Composable
private fun WaitingCard(rec: Recommendation, vm: ReadarViewModel) {
    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("ממתין לשיוך", fontWeight = FontWeight.Bold)
            Text(rec.transcript.ifBlank { "אין תמלול. אפשר לשייך ידנית." })
            TextButton(onClick = { vm.popup(Popup.Assign(rec.id)) }) { Text("שייך לספר") }
        }
    }
}

@Composable
fun BookCard(
    group: BookGroup,
    fresh: Boolean,
    expanded: Boolean,
    peopleName: String,
    showRecipient: Boolean,
    player: ClipPlayer,
    vm: ReadarViewModel,
    context: android.content.Context,
    genreColors: Map<String, Long> = emptyMap(),
) {
    val highlight by animateColorAsState(
        if (fresh) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
        label = "fresh",
    )
    Card(
        modifier = Modifier.fillMaxWidth().clickable { vm.expand(group.book.id) },
        colors = CardDefaults.cardColors(containerColor = highlight),
    ) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                BookCover(
                    group.book,
                    Modifier.size(84.dp),
                    onZoom = coverModel(group.book)?.let { model ->
                        { vm.popup(Popup.Zoom(group.book.displayTitle(), model)) }
                    },
                    genreColors = genreColors,
                )
                Column(Modifier.weight(1f)) {
                    Text(group.book.displayTitle(), style = MaterialTheme.typography.titleLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    if (group.book.displayAuthor().isNotBlank()) {
                        Text(group.book.displayAuthor(), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    if (group.book.genre.isNotBlank()) {
                        Text(group.book.genre, color = MaterialTheme.colorScheme.secondary, style = MaterialTheme.typography.labelLarge)
                    }
                    if (showRecipient) Text("ל$peopleName", fontWeight = FontWeight.SemiBold)
                }
                ScoreText(group.score)
            }
            if (expanded) {
                group.recommendations.forEach { rec -> RecommendationBlock(rec, group, player, vm) }
                Row(Modifier.horizontalScroll(rememberScrollState())) {
                    TextButton(onClick = { vm.popup(Popup.Read(group.book.id)) }) { Text("קראתי") }
                    TextButton(onClick = { vm.popup(Popup.EditBook(group.book.id)) }) { Text("עריכה") }
                    TextButton(onClick = { vm.shareBook(context, group.book.id) }) { Text("וואטסאפ") }
                    TextButton(onClick = { vm.popup(Popup.Merge(group.book.id)) }) { Text("איחוד") }
                    TextButton(onClick = { vm.popup(Popup.DeleteBook(group.book.id)) }) { Text("מחיקה") }
                }
            }
        }
    }
}

@Composable
private fun RecommendationBlock(
    rec: Recommendation,
    group: BookGroup,
    player: ClipPlayer,
    vm: ReadarViewModel,
) {
    val context = LocalContext.current
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(formatRecommendationDate(rec.createdAt), style = MaterialTheme.typography.labelLarge)
        WeightIcons(rec.bookIcons, size = 34.sp)
        if (rec.fromWhom.isNotBlank()) Text("ממי: ${rec.fromWhom}")
        if (!rec.link.isNullOrBlank()) {
            Text(
                rec.link,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.clickable { vm.openLink(context, rec.link) },
            )
        }
        if (rec.transcript.isNotBlank()) Text(rec.transcript)
        val source = rec.audioLocal?.takeIf { java.io.File(it).isFile } ?: rec.audioRemote
        if (source != null) {
            val playing = player.playingId == rec.id
            Text(
                if (playing) "❚❚" else "▶",
                color = MaterialTheme.colorScheme.primary,
                fontSize = 48.sp,
                modifier = Modifier
                    .semantics { contentDescription = if (playing) "עצירת ההשמעה" else "השמעת ההקלטה" }
                    .clickable { player.toggle(rec.id, source) }
                    .padding(8.dp),
            )
        }
        if (rec.needsArchiveChoice) {
            TextButton(onClick = { vm.popup(Popup.ArchiveChoice(rec.id)) }) { Text("כבר קראת — החלטה") }
        }
        Row(Modifier.horizontalScroll(rememberScrollState())) {
            TextButton(onClick = { vm.popup(Popup.EditRec(rec.id)) }) { Text("עריכה") }
            TextButton(onClick = { vm.popup(Popup.Move(rec.id)) }) { Text("העברה לספר") }
            TextButton(onClick = { vm.popup(Popup.Reassign(rec.id)) }) { Text("שיוך לאדם") }
            TextButton(onClick = { vm.popup(Popup.DeleteRec(rec.id)) }) { Text("מחיקה") }
        }
    }
}

class ClipPlayer {
    var playingId by mutableStateOf<String?>(null)
    private var player: MediaPlayer? = null

    fun toggle(id: String, source: String) {
        if (playingId == id) {
            stop()
            return
        }
        stop()
        val media = MediaPlayer()
        try {
            media.setDataSource(source)
            media.setOnCompletionListener { stop() }
            media.prepare()
            media.start()
            player = media
            playingId = id
        } catch (_: Exception) {
            media.release()
            playingId = null
        }
    }

    fun stop() {
        runCatching { player?.stop() }
        runCatching { player?.release() }
        player = null
        playingId = null
    }
}

@Composable
fun rememberPlayer(): ClipPlayer {
    val player = remember { ClipPlayer() }
    DisposableEffect(player) { onDispose { player.stop() } }
    return player
}
