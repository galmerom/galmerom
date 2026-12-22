package com.galmerom.karmielnow.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.galmerom.karmielnow.data.ArtistShow
import com.galmerom.karmielnow.data.ArtistsRepository
import com.galmerom.karmielnow.data.canAddArtist
import com.galmerom.karmielnow.data.filterFavoriteNorthShows
import com.galmerom.karmielnow.data.isNewArtistShow
import com.galmerom.karmielnow.domain.formatEventWhen
import kotlinx.coroutines.launch

/**
 * «אמנים מועדפים» (item 14): add/remove favorite artists and list their
 * upcoming north shows. Screen id "artists" (wired by the coordinator in
 * KarmielNowApp, reachable from the side menu).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ArtistsScreen(uid: String) {
    val context = LocalContext.current
    val repo = remember { ArtistsRepository(context) }
    val scope = rememberCoroutineScope()
    val artistsFlow = remember(uid) { repo.listenArtists(uid) }
    val showsFlow = remember { repo.listenNorthShows() }
    val artists by artistsFlow.collectAsState(initial = emptyList())
    val allShows by showsFlow.collectAsState(initial = emptyList())
    var newName by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    // Captured once per entry so «חדש» marks stay while the screen is open.
    val lastSeenAt = remember(uid) { repo.lastSeenShowsAt(uid) }
    val shows = filterFavoriteNorthShows(allShows, artists, System.currentTimeMillis())

    LaunchedEffect(uid) { repo.ensureSeeded(uid) }
    LaunchedEffect(uid, shows.isNotEmpty()) {
        if (shows.isNotEmpty()) repo.markShowsSeen(uid)
    }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .navigationBarsPadding()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text("אמנים מועדפים", style = MaterialTheme.typography.headlineSmall)
        Text(
            "הופעות של האמנים האלה בצפון יופיעו כאן ובאירועים, ונקבל התראה כשמתפרסמת הופעה חדשה.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        OutlinedTextField(
            value = newName,
            onValueChange = {
                newName = it
                error = null
            },
            label = { Text("שם האמן") },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
        )
        Button(
            onClick = {
                when {
                    newName.isBlank() -> error = "צריך לכתוב שם של אמן"
                    !canAddArtist(newName, artists) -> error = "האמן הזה כבר ברשימה"
                    else -> {
                        val name = newName.trim()
                        newName = ""
                        scope.launch {
                            runCatching { repo.addArtist(uid, name) }
                                .onFailure { error = "ההוספה נכשלה, נסה שוב" }
                        }
                    }
                }
            },
            modifier = Modifier.fillMaxWidth(),
        ) { Text("הוסף אמן") }
        error?.let { Text(it, color = MaterialTheme.colorScheme.error) }

        if (artists.isEmpty()) {
            Text("עדיין אין אמנים מועדפים.", style = MaterialTheme.typography.bodyLarge)
        } else {
            artists.forEach { artist ->
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        artist.nameHe,
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = {
                        scope.launch { runCatching { repo.removeArtist(uid, artist.id) } }
                    }) { Text("מחק") }
                }
            }
        }

        Text(
            "הופעות קרובות בצפון",
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.padding(top = 16.dp),
        )
        if (shows.isEmpty()) {
            Text(
                "אין כרגע הופעות קרובות של האמנים המועדפים בצפון.",
                style = MaterialTheme.typography.bodyLarge,
            )
        } else {
            shows.forEach { show ->
                ArtistShowCard(show, isNew = isNewArtistShow(show, lastSeenAt))
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ArtistShowCard(show: ArtistShow, isNew: Boolean) {
    val context = LocalContext.current
    Card(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "★ אמן מועדף",
                    color = MaterialTheme.colorScheme.primary,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                )
                if (isNew) {
                    Text(
                        "חדש",
                        color = MaterialTheme.colorScheme.primary,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
            Text(
                show.artistHe.ifBlank { show.title },
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )
            if (show.title.isNotBlank() && show.title != show.artistHe) {
                Text(show.title, style = MaterialTheme.typography.bodyLarge)
            }
            Text(formatEventWhen(show.startAt), style = MaterialTheme.typography.bodyMedium)
            if (show.venue.isNotBlank()) {
                Text(show.venue, style = MaterialTheme.typography.bodyMedium)
            }
            when {
                show.soldOut -> Text(
                    "אזלו הכרטיסים",
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Bold,
                )
                show.price.isNotBlank() -> Text(show.price, style = MaterialTheme.typography.bodyMedium)
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (show.url.isNotBlank()) {
                    TextButton(onClick = { openHttp(context, show.url) }) { Text("לכרטיסים") }
                }
                WazeButton(wazeUrl = show.wazeUrl)
            }
        }
    }
}
