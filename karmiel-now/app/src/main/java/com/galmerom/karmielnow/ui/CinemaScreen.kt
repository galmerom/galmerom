package com.galmerom.karmielnow.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.galmerom.karmielnow.UiState
import com.galmerom.karmielnow.domain.FEED_CINEMA
import com.galmerom.karmielnow.domain.Film
import com.galmerom.karmielnow.domain.cinemaLabel
import com.galmerom.karmielnow.domain.cinemaLists
import com.galmerom.karmielnow.domain.firstUnreadIndex
import com.galmerom.karmielnow.domain.filmTime
import com.galmerom.karmielnow.domain.formatEventWhen
import com.galmerom.karmielnow.domain.freshnessLabel
import com.galmerom.karmielnow.domain.freshnessMillis
import com.galmerom.karmielnow.domain.metaError
import com.galmerom.karmielnow.domain.screeningFlags

private const val SPECIAL_HEADER = "special-header"

@Composable
fun CinemaScreen(
    state: UiState,
    now: Long,
    onAnchor: (String, Int) -> Unit,
    onMarkRead: (String, Long, String) -> Unit,
) {
    val context = LocalContext.current
    var kiryon by rememberSaveable { mutableStateOf(false) }
    var cinemall by rememberSaveable { mutableStateOf(false) }
    val lists = cinemaLists(state.cinema, now, kiryon, cinemall)
    val rows = buildList {
        lists.regular.forEach { add(it) }
        if (lists.special.isNotEmpty()) add(null)
        lists.special.forEach { add(it) }
    }
    val ids = rows.map { film -> film?.id ?: SPECIAL_HEADER }
    val times = (lists.regular + lists.special).map { filmTime(it) }
    val cursor = state.cursors[FEED_CINEMA] ?: 0L
    val unreadFilm = firstUnreadIndex(times, cursor)?.let { (lists.regular + lists.special)[it].id }
    Column(Modifier.fillMaxSize()) {
    MetaLine(freshnessLabel(freshnessMillis(state.meta, FEED_CINEMA, times), now))
    metaError(state.meta, FEED_CINEMA)?.let { MetaLine("בעיה בעדכון: $it") }
    Row {
        TextButton(onClick = { kiryon = !kiryon }) {
            Text(if (kiryon) "✓ קריון" else "קריון")
        }
        TextButton(onClick = { cinemall = !cinemall }) {
            Text(if (cinemall) "✓ סינמול" else "סינמול")
        }
    }
    Text(
        "מובילנד והוט כרמיאל מוצגים כברירת מחדל",
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    if (lists.regular.isEmpty() && lists.special.isEmpty()) {
        EmptyNote("אין הקרנות להצגה.")
        return@Column
    }
    Box(Modifier.weight(1f).fillMaxWidth()) {
    key(kiryon, cinemall) {
        UnreadColumn(
            ids = ids,
            unreadId = unreadFilm,
            anchor = state.settings.anchors[FEED_CINEMA],
            onAnchor = onAnchor,
            onReachedEnd = {
                (lists.regular + lists.special).maxByOrNull { filmTime(it) }?.let {
                    onMarkRead(FEED_CINEMA, filmTime(it), it.id)
                }
            },
        ) { index, highlighted ->
            val film = rows[index]
            if (film == null) {
                Text(
                    "הקרנות מיוחדות",
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.padding(vertical = 8.dp),
                )
            } else {
                FilmCard(film, highlighted) { url -> openHttp(context, url) }
            }
        }
    }
    }
    }
}

@Composable
private fun FilmCard(film: Film, highlighted: Boolean, onLink: (String) -> Unit) {
    FeedCard(highlighted, null) {
        Text(cinemaLabel(film.cinema), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        DirectedText(film.title, MaterialTheme.typography.titleMedium)
        val facts = listOfNotNull(film.age?.let { "גיל $it" }, film.minutes?.let { "$it דק׳" }, film.genres.takeIf { it.isNotEmpty() }?.joinToString(", "))
        if (facts.isNotEmpty()) MetaLine(facts.joinToString(" · "))
        film.synopsis?.let { DirectedText(it, MaterialTheme.typography.bodyMedium, maxLines = 5) }
        film.screenings.forEach { screening ->
            val flags = screeningFlags(screening)
            val line = formatEventWhen(screening.start) + if (flags.isBlank()) "" else " · $flags"
            if (screening.url.isBlank()) {
                MetaLine(line)
            } else {
                TextButton(onClick = { onLink(screening.url) }) { Text(line) }
            }
        }
    }
}
