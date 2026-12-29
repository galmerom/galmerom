package com.galmerom.meetupspeakers

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

/**
 * Speaker card (mockups 01/08, card updated in 1.0.4):
 * city only when known, north badges only when true, numeric rating badge
 * under the photo, LinkedIn button above the green meetup-count circle,
 * no outreach status tag and no automatic-score text anywhere.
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
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    SpeakerPhoto(speaker = speaker, size = 64.dp)
                    Spacer(Modifier.height(4.dp))
                    SharonRatingBadge(rating = speaker.sharonRating)
                }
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
                    // R106-4: organization and role on separate lines.
                    if (speaker.company.isNotBlank()) {
                        HighlightedText(
                            text = bidi(speaker.company.trim()),
                            terms = highlightTerms,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (speaker.title.isNotBlank()) {
                        HighlightedText(
                            text = bidi(speaker.title.trim()),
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
                    LinkedInCardButton(linkedinUrl = speaker.linkedinUrl)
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
                showOutreachStatus = false,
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
    showOutreachStatus: Boolean = true,
    showCustomCategories: Boolean = true,
) {
    TagFlow {
        speaker.domains.forEach { domain ->
            TagChip(
                text = domain,
                container = SpeakerTagColors.background,
                content = SpeakerTagColors.content,
                highlightTerms = highlightTerms,
            )
        }
        speaker.subcategories.forEach { subcategory ->
            TagChip(
                text = subcategory,
                container = SpeakerTagColors.background,
                content = SpeakerTagColors.content,
                highlightTerms = highlightTerms,
            )
        }
        // The detail screen shows custom categories in their own section
        // (C4), so it passes showCustomCategories = false to avoid repeats.
        if (showCustomCategories) {
            customCategoryNames.forEach { categoryName ->
                TagChip(
                    text = categoryName,
                    container = SpeakerTagColors.background,
                    content = SpeakerTagColors.content,
                    highlightTerms = highlightTerms,
                )
            }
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
        if (showOutreachStatus) {
            TagChip(
                text = speaker.outreachStatus.hebrew,
                container = outreachColor(speaker.outreachStatus).copy(alpha = 0.14f),
                content = outreachColor(speaker.outreachStatus),
            )
        }
    }
}

/**
 * «✓ מעניין» on the right, «✕ לא רלוונטי» on the left (mockup 08).
 * [interestingActive] drives the filled style (1.0.4: also when the speaker
 * belongs to an active custom list); the detail screen hides the
 * irrelevant button with [showIrrelevant].
 */
@Composable
fun RelevanceButtons(
    speaker: Speaker,
    onInteresting: () -> Unit,
    onIrrelevant: () -> Unit,
    interestingActive: Boolean = speaker.relevance == Relevance.INTERESTING,
    showIrrelevant: Boolean = true,
) {
    // A1 (1.1.0): both labels stay on one line and both buttons keep the
    // same height, also at Large font and above. Slim horizontal padding
    // leaves the label itself as much room as possible.
    val buttonPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp)
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        val buttonModifier = Modifier.weight(1f).height(48.dp)
        if (interestingActive) {
            Button(
                onClick = onInteresting,
                modifier = buttonModifier,
                colors = ButtonDefaults.buttonColors(containerColor = StatusColors.interesting),
                contentPadding = buttonPadding,
            ) {
                Text(
                    "✓ מעניין",
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        } else {
            OutlinedButton(
                onClick = onInteresting,
                modifier = buttonModifier,
                contentPadding = buttonPadding,
            ) {
                Text(
                    "✓ מעניין",
                    color = StatusColors.interesting,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (showIrrelevant) {
            if (speaker.relevance == Relevance.IRRELEVANT) {
                Button(
                    onClick = onIrrelevant,
                    modifier = buttonModifier,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = StatusColors.irrelevant,
                    ),
                    contentPadding = buttonPadding,
                ) {
                    Text(
                        "✕ לא רלוונטי",
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            } else {
                OutlinedButton(
                    onClick = onIrrelevant,
                    modifier = buttonModifier,
                    contentPadding = buttonPadding,
                ) {
                    Text(
                        "✕ לא רלוונטי",
                        color = StatusColors.irrelevant,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

/** Numeric rating badge under the photo (1.0.4); «—» in gray when unrated. */
@Composable
fun SharonRatingBadge(rating: Int?, modifier: Modifier = Modifier) {
    val rated = validRating(rating) != null
    Box(
        modifier = modifier
            .border(
                width = 1.dp,
                color = if (rated) Color(0xFFE3B341) else Color(0xFFD5DCE6),
                shape = RoundedCornerShape(50),
            )
            .background(
                color = if (rated) Color(0xFFFFF1D6) else Color(0xFFEEF1F5),
                shape = RoundedCornerShape(50),
            )
            .padding(horizontal = 14.dp, vertical = 2.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = sharonRatingBadgeText(rating),
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            color = if (rated) Color(0xFF8A5A00) else Color(0xFF8A99AA),
            maxLines = 1,
        )
    }
}

/**
 * LinkedIn button in the top corner of the list card (1.0.4): official blue
 * rounded square with a white «in» logo drawn on Canvas. A blank URL renders
 * the muted disabled state and tapping does nothing; the tap never opens
 * the speaker detail.
 */
@Composable
fun LinkedInCardButton(linkedinUrl: String, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val enabled = linkedinUrl.isNotBlank()
    val background = if (enabled) Color(0xFF0A66C2) else Color(0xFFD8E1EC)
    val logo = if (enabled) Color.White else Color(0xFF8A99AA)
    Box(
        modifier = modifier
            .size(44.dp)
            .background(background, RoundedCornerShape(12.dp))
            .semantics { contentDescription = "LinkedIn" }
            .clickable(enabled = enabled) { openUrl(context, linkedinUrl) },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.size(24.dp)) {
            val w = size.width
            val h = size.height
            val stroke = w * 0.17f
            // Dot of the «i».
            drawCircle(
                color = logo,
                radius = w * 0.095f,
                center = Offset(w * 0.20f, h * 0.18f),
            )
            // Stem of the «i».
            drawLine(
                color = logo,
                start = Offset(w * 0.20f, h * 0.40f),
                end = Offset(w * 0.20f, h * 0.84f),
                strokeWidth = stroke,
                cap = StrokeCap.Round,
            )
            // The «n»: left stem, arch, right stem.
            val nPath = Path().apply {
                moveTo(w * 0.44f, h * 0.84f)
                lineTo(w * 0.44f, h * 0.40f)
                cubicTo(w * 0.44f, h * 0.30f, w * 0.52f, h * 0.30f, w * 0.62f, h * 0.33f)
                cubicTo(w * 0.76f, h * 0.36f, w * 0.82f, h * 0.42f, w * 0.82f, h * 0.56f)
                lineTo(w * 0.82f, h * 0.84f)
            }
            drawPath(
                path = nPath,
                color = logo,
                style = Stroke(width = stroke, cap = StrokeCap.Round),
            )
        }
    }
}
