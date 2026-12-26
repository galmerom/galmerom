package com.galmerom.meetupspeakers

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/**
 * Speaker card (mockups 01/08 with the locked decisions):
 * city only when known, north badges only when true, 5 stars + green
 * meetup-count circle, no automatic-score text anywhere.
 */
@Composable
fun SpeakerCard(
    speaker: Speaker,
    modifier: Modifier = Modifier,
    matches: List<KeywordMatch> = emptyList(),
    customCategoryNames: List<String> = emptyList(),
    onOpen: () -> Unit = {},
    bottomContent: @Composable () -> Unit = {},
) {
    val highlightTerms = matches.flatMap { listOf(it.keyword, it.matchedTerm) }
    Card(
        modifier = modifier.fillMaxWidth().clickable { onOpen() },
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(16.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.Top) {
                SpeakerPhoto(speaker = speaker, size = 64.dp)
                Column(
                    modifier = Modifier.weight(1f).padding(horizontal = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    HighlightedText(
                        text = bidi(speaker.name),
                        terms = highlightTerms,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    if (speaker.companyTitle.isNotBlank()) {
                        HighlightedText(
                            text = speaker.companyTitle,
                            terms = highlightTerms,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    // Residence city only when known; otherwise nothing at all.
                    speaker.displayCity?.let { city ->
                        Text(
                            text = city,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    StarsRow(rating = speaker.sharonRating)
                    Spacer(Modifier.height(6.dp))
                    MeetupCountCircle(count = greenCircleCount(speaker))
                }
            }

            speaker.recentTalk?.let { talk ->
                Spacer(Modifier.height(8.dp))
                HighlightedText(
                    text = talk.displayTitle,
                    terms = highlightTerms,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }

            Spacer(Modifier.height(8.dp))
            SpeakerTags(
                speaker = speaker,
                highlightTerms = highlightTerms,
                customCategoryNames = customCategoryNames,
            )

            if (matches.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text("התאמה:", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                    TagFlow {
                        matches.forEach { match ->
                            TagChip(
                                text = match.label,
                                container = StatusColors.searchHighlight,
                                content = Color(0xFF5D4037),
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(10.dp))
            bottomContent()
        }
    }
}

@Composable
fun SpeakerTags(
    speaker: Speaker,
    highlightTerms: List<String> = emptyList(),
    customCategoryNames: List<String> = emptyList(),
) {
    TagFlow {
        speaker.domains.forEach { domain ->
            TagChip(
                text = domain,
                container = MaterialTheme.colorScheme.primaryContainer,
                content = MaterialTheme.colorScheme.onPrimaryContainer,
                highlightTerms = highlightTerms,
            )
        }
        speaker.subcategories.forEach { subcategory ->
            TagChip(
                text = subcategory,
                container = Color(0xFFE0F2F1),
                content = Color(0xFF00695C),
                highlightTerms = highlightTerms,
            )
        }
        customCategoryNames.forEach { categoryName ->
            TagChip(
                text = categoryName,
                container = Color(0xFFFFF3E0),
                content = Color(0xFFE65100),
                highlightTerms = highlightTerms,
            )
        }
        northBadges(speaker).forEach { badge ->
            TagChip(
                text = badge,
                container = Color(0xFFE8F5E9),
                content = StatusColors.northBadge,
            )
        }
        if (isNewThisWeek(speaker.addedAtMillis, System.currentTimeMillis())) {
            TagChip(
                text = "חדש השבוע",
                container = Color(0xFFFFF3E0),
                content = StatusColors.newThisWeek,
            )
        }
        TagChip(
            text = speaker.outreachStatus.hebrew,
            container = outreachColor(speaker.outreachStatus).copy(alpha = 0.14f),
            content = outreachColor(speaker.outreachStatus),
        )
    }
}

/** «✓ מעניין» on the right, «✕ לא רלוונטי» on the left (mockup 08). */
@Composable
fun RelevanceButtons(
    speaker: Speaker,
    onInteresting: () -> Unit,
    onIrrelevant: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (speaker.relevance == Relevance.INTERESTING) {
            Button(
                onClick = onInteresting,
                modifier = Modifier.weight(1f),
                colors = ButtonDefaults.buttonColors(containerColor = StatusColors.interesting),
            ) { Text("✓ מעניין") }
        } else {
            OutlinedButton(onClick = onInteresting, modifier = Modifier.weight(1f)) {
                Text("✓ מעניין", color = StatusColors.interesting)
            }
        }
        if (speaker.relevance == Relevance.IRRELEVANT) {
            Button(
                onClick = onIrrelevant,
                modifier = Modifier.weight(1f),
                colors = ButtonDefaults.buttonColors(containerColor = StatusColors.irrelevant),
            ) { Text("✕ לא רלוונטי") }
        } else {
            OutlinedButton(onClick = onIrrelevant, modifier = Modifier.weight(1f)) {
                Text("✕ לא רלוונטי", color = StatusColors.irrelevant)
            }
        }
    }
}
