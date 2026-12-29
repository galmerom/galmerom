package com.galmerom.karmielnow.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.galmerom.karmielnow.UiState
import com.galmerom.karmielnow.domain.FilmCard
import com.galmerom.karmielnow.domain.cinemaLabel
import com.galmerom.karmielnow.domain.applyHeartsOnly
import com.galmerom.karmielnow.domain.groupFilms
import com.galmerom.karmielnow.domain.splitFilmSections
import com.galmerom.karmielnow.domain.screeningDayGroups

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CinemaScreen(state: UiState, now: Long, dotFloor: Long) {
    var todayOnly by remember { mutableStateOf(true) }
    var byFilm by remember { mutableStateOf(true) }
    var outside by remember { mutableStateOf(false) }
    var showKids by remember { mutableStateOf(false) }
    var heartsOnly by remember { mutableStateOf(false) }
    var zoom by remember { mutableStateOf<String?>(null) }
    var expanded by remember { mutableStateOf(setOf<String>()) }
    val hearts = rememberFeedHearts("cinema")
    val cards = applyHeartsOnly(groupFilms(state.cinema, now, todayOnly, outside), heartsOnly, hearts.ids) { it.filmKey }
    val (regular, special, kids) = splitFilmSections(cards)
    val listState = rememberLazyListState()
    Column(Modifier.fillMaxSize().padding(horizontal = 12.dp)) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            TextButton(onClick = { todayOnly = !todayOnly }) { Text(if (todayOnly) "היום" else "השבוע") }
            TextButton(onClick = { byFilm = !byFilm }) { Text(if (byFilm) "לפי סרט" else "לפי יום") }
            TextButton(onClick = { outside = !outside }) { Text(if (outside) "✓ מחוץ לכרמיאל" else "סרטים מחוץ לכרמיאל") }
            FilterChipToggle("סרטי ילדים", showKids) { showKids = !showKids }
            HeartFilterToggle(heartsOnly, onToggle = { heartsOnly = !heartsOnly })
        }
        hearts.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        Box(Modifier.weight(1f)) {
        LazyColumn(state = listState, modifier = Modifier.fillMaxSize()) {
            items(regular, key = { it.filmKey }) { card ->
                FilmRow(
                    card,
                    byFilm,
                    todayOnly,
                    now,
                    dotFloor,
                    state,
                    expanded = card.filmKey in expanded,
                    onSynopsis = {
                        expanded = if (card.filmKey in expanded) expanded - card.filmKey else expanded + card.filmKey
                    },
                    hearted = card.filmKey in hearts.ids,
                    onHeart = { hearts.toggle(card.filmKey) },
                ) { card.posterUrl?.let { zoom = it } }
            }
            if (special.isNotEmpty()) {
                item { Text("הקרנות מיוחדות", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(vertical = 8.dp)) }
            }
            items(special, key = { "s:${it.filmKey}" }) { card ->
                val rowKey = "s:${card.filmKey}"
                FilmRow(
                    card,
                    byFilm,
                    todayOnly,
                    now,
                    dotFloor,
                    state,
                    expanded = rowKey in expanded,
                    onSynopsis = {
                        expanded = if (rowKey in expanded) expanded - rowKey else expanded + rowKey
                    },
                    hearted = card.filmKey in hearts.ids,
                    onHeart = { hearts.toggle(card.filmKey) },
                ) { card.posterUrl?.let { zoom = it } }
            }
            if (showKids && kids.isNotEmpty()) {
                item { Text("סרטי ילדים", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(vertical = 8.dp)) }
            }
            if (showKids) items(kids, key = { "k:${it.filmKey}" }) { card ->
                val rowKey = "k:${card.filmKey}"
                FilmRow(
                    card,
                    byFilm,
                    todayOnly,
                    now,
                    dotFloor,
                    state,
                    expanded = rowKey in expanded,
                    onSynopsis = {
                        expanded = if (rowKey in expanded) expanded - rowKey else expanded + rowKey
                    },
                    hearted = card.filmKey in hearts.ids,
                    onHeart = { hearts.toggle(card.filmKey) },
                ) { card.posterUrl?.let { zoom = it } }
            }
        }
        FeedScrollbar(listState)
        }
    }
    zoom?.let { ZoomImageScreen(url = it) { zoom = null } }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FilmRow(
    card: FilmCard,
    byFilm: Boolean,
    todayOnly: Boolean,
    now: Long,
    dotFloor: Long,
    state: UiState,
    expanded: Boolean,
    onSynopsis: () -> Unit,
    hearted: Boolean = false,
    onHeart: () -> Unit = {},
    onPoster: () -> Unit,
) {
    val context = LocalContext.current
    val fresh = state.cinema.any { (it.filmKey ?: it.title) == card.filmKey && (it.firstSeenAt ?: 0L) > dotFloor }
    FeedCard(false, null) {
        if (fresh) Text("חדש", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge)
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
            if (!card.posterUrl.isNullOrBlank()) {
                AsyncImage(
                    card.posterUrl,
                    contentDescription = card.title,
                    modifier = Modifier.width(96.dp).height(140.dp).clip(RoundedCornerShape(8.dp)).clickable(onClick = onPoster),
                )
            } else {
                Surface(Modifier.size(88.dp, 124.dp), shape = RoundedCornerShape(8.dp), color = MaterialTheme.colorScheme.surfaceVariant) {
                    Text(card.title.take(1), modifier = Modifier.padding(28.dp), style = MaterialTheme.typography.headlineMedium)
                }
            }
            Column(Modifier.padding(start = 10.dp).weight(1f)) {
                Text(card.title, style = MaterialTheme.typography.titleMedium)
                card.synopsis?.let {
                    Text(
                        it,
                        maxLines = if (expanded) Int.MAX_VALUE else 3,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.clickable(onClick = onSynopsis),
                    )
                }
                // No age rating on cinema cards (item 10): running time only,
                // with the favorite heart at its End (left in RTL) instead of
                // on an empty row above the poster.
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        card.minutes?.let { "$it דק׳" }.orEmpty(),
                        style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier.weight(1f),
                    )
                    HeartToggle(hearted, onHeart)
                }
                if (!card.trailerUrl.isNullOrBlank()) {
                    TextButton(onClick = { openHttp(context, card.trailerUrl) }) { Text("טריילר") }
                }
            }
        }
        // Screening times across the full card width (R2-4), below the poster row.
        card.cinemas.forEach { block ->
                val where = listOf(cinemaLabel(block.cinema), block.city).filter { it.isNotBlank() }.joinToString(" · ")
                Text(where, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
                screeningDayGroups(block.screenings, todayOnly, now).forEach { group ->
                    if (!todayOnly) {
                        // Date once per group; uniform flags once beside it.
                        val header = listOf(group.dateLabel, group.commonFlags)
                            .filter { it.isNotBlank() }.joinToString(" · ")
                        Text(
                            header,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(top = 4.dp),
                        )
                    } else if (group.commonFlags.isNotBlank()) {
                        // «היום»: no date text at all, but keep uniform flags.
                        Text(
                            group.commonFlags,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(top = 4.dp),
                        )
                    }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.padding(top = 4.dp),
                    ) {
                        group.times.forEach { chip ->
                            // Every screening time is a ticket button (R2-5) when it has a URL.
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = if (chip.url.isNotBlank()) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                                modifier = if (chip.url.isBlank()) Modifier else Modifier.clickable { openHttp(context, chip.url) },
                            ) {
                                Text(
                                    listOf(chip.timeLabel, chip.flags)
                                        .filter { it.isNotBlank() }.joinToString(" · "),
                                    style = MaterialTheme.typography.bodyMedium,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                )
                            }
                        }
                    }
                }
        }
    }
}