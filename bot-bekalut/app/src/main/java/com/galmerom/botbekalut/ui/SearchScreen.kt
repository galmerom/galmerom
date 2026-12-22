package com.galmerom.botbekalut.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.galmerom.botbekalut.domain.ChatMessage
import com.galmerom.botbekalut.domain.ReadLaterState
import com.galmerom.botbekalut.domain.SavedSnippet
import com.galmerom.botbekalut.domain.SearchHit
import com.galmerom.botbekalut.domain.SearchSource
import com.galmerom.botbekalut.domain.buildSearchDocuments
import com.galmerom.botbekalut.domain.formatBroadcastStamp
import com.galmerom.botbekalut.domain.searchDocuments

/**
 * Full-text search over all loaded bot messages, «שמורים», and
 * «קריאה מאוחרת». Shown as an overlay above the feed, so closing it returns
 * to the previous view and scroll position untouched; the query and filter
 * are plain `remember` state and are discarded on close. The search entry
 * point lives in the row under the top bar, so the top bar itself does not
 * get crowded at the large font sizes.
 */
@Composable
fun SearchScreen(
    feedMessages: List<ChatMessage>,
    saved: List<SavedSnippet>,
    readLater: ReadLaterState,
    locallyDeletedIds: Set<String>,
    onBack: () -> Unit,
    onOpenHit: (SearchHit) -> Unit,
    modifier: Modifier = Modifier,
) {
    var query by remember { mutableStateOf("") }
    var sourceFilter by remember { mutableStateOf<SearchSource?>(null) }
    val documents = remember(feedMessages, saved, readLater, locallyDeletedIds) {
        buildSearchDocuments(feedMessages, saved, readLater, locallyDeletedIds)
    }
    val hits = remember(documents, query, sourceFilter) {
        searchDocuments(documents, query, sourceFilter)
    }
    val focusRequester = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    LaunchedEffect(Unit) {
        runCatching { focusRequester.requestFocus() }
    }
    Column(
        modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp, vertical = 6.dp),
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "חזרה")
            }
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier
                    .weight(1f)
                    .focusRequester(focusRequester),
                singleLine = true,
                placeholder = { Text("חיפוש בכל ההודעות") },
                leadingIcon = {
                    Icon(Icons.Filled.Search, contentDescription = null)
                },
                trailingIcon = if (query.isNotEmpty()) {
                    {
                        IconButton(onClick = { query = "" }) {
                            Icon(Icons.Filled.Close, contentDescription = "נקה חיפוש")
                        }
                    }
                } else {
                    null
                },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { keyboard?.hide() }),
            )
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FilterChip(
                selected = sourceFilter == null,
                onClick = { sourceFilter = null },
                label = { Text("הכל") },
            )
            SearchSource.entries.forEach { source ->
                FilterChip(
                    selected = sourceFilter == source,
                    onClick = {
                        sourceFilter = if (sourceFilter == source) null else source
                    },
                    label = { Text(source.label) },
                )
            }
        }
        when {
            query.isBlank() -> SearchHint(
                "חיפוש בכל הבוטים, בשמורים ובקריאה מאוחרת",
            )
            hits.isEmpty() -> SearchHint("לא נמצאו תוצאות")
            else -> {
                Text(
                    "נמצאו ${hits.size} תוצאות",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                )
                LazyColumn(Modifier.fillMaxSize()) {
                    items(
                        hits,
                        key = { hit ->
                            "${hit.source.name}|${hit.savedId.orEmpty()}|${hit.messageId}"
                        },
                    ) { hit ->
                        SearchHitRow(hit = hit, onClick = { onOpenHit(hit) })
                        HorizontalDivider()
                    }
                }
            }
        }
    }
}

@Composable
private fun SearchHint(text: String) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text(
            text,
            style = MaterialTheme.typography.titleLarge,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(24.dp),
        )
    }
}

@Composable
private fun SearchHitRow(hit: SearchHit, onClick: () -> Unit) {
    val highlightBackground = MaterialTheme.colorScheme.primaryContainer
    val highlightColor = MaterialTheme.colorScheme.onPrimaryContainer
    val snippet = remember(hit.snippet, hit.matchStart, hit.matchLength) {
        buildAnnotatedString {
            append(hit.snippet)
            val start = hit.matchStart.coerceIn(0, hit.snippet.length)
            val end = (hit.matchStart + hit.matchLength).coerceIn(start, hit.snippet.length)
            if (end > start) {
                addStyle(
                    SpanStyle(
                        background = highlightBackground,
                        color = highlightColor,
                        fontWeight = FontWeight.Bold,
                    ),
                    start,
                    end,
                )
            }
        }
    }
    Column(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Surface(
                shape = RoundedCornerShape(50),
                color = when (hit.source) {
                    SearchSource.Feed -> MaterialTheme.colorScheme.primaryContainer
                    SearchSource.Saved -> MaterialTheme.colorScheme.secondaryContainer
                    SearchSource.ReadLater -> MaterialTheme.colorScheme.tertiaryContainer
                },
                contentColor = when (hit.source) {
                    SearchSource.Feed -> MaterialTheme.colorScheme.onPrimaryContainer
                    SearchSource.Saved -> MaterialTheme.colorScheme.onSecondaryContainer
                    SearchSource.ReadLater -> MaterialTheme.colorScheme.onTertiaryContainer
                },
            ) {
                Text(
                    hit.sourceLabel,
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
                    maxLines = 1,
                )
            }
            Text(
                hit.botName,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(start = 8.dp),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                formatBroadcastStamp(hit.timestamp),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 8.dp),
                maxLines = 1,
            )
        }
        if (hit.title.isNotBlank()) {
            Text(
                hit.title,
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(top = 6.dp),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Text(
            snippet,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 4.dp),
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
