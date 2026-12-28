package com.galmerom.meetupspeakers

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.text.BidiFormatter
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage

/** English names/links inside Hebrew text must not be reversed. */
fun bidi(text: String): String = BidiFormatter.getInstance().unicodeWrap(text)

fun openUrl(context: Context, url: String): Boolean {
    if (url.isBlank()) return false
    return try {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        true
    } catch (e: Exception) {
        false
    }
}

/**
 * Top bar for every screen: menu button on the RIGHT (start in RTL), title in
 * the center, optional action on the left. Starts below the status bar.
 */
@Composable
fun AppTopBar(
    title: String,
    onOpenMenu: () -> Unit,
    modifier: Modifier = Modifier,
    titleMaxLines: Int = 2,
    action: @Composable () -> Unit = {},
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        OutlinedButton(onClick = onOpenMenu) { Text("≡", fontSize = 20.sp) }
        // Title wraps only between words (maxLines = 2). If the longest word
        // alone is wider than the space left, shrink the title font so the
        // word fits whole instead of breaking mid-word (1.0.5).
        BoxWithConstraints(modifier = Modifier.weight(1f).padding(horizontal = 8.dp)) {
            val titleStyle = MaterialTheme.typography.titleLarge
            val baseFontSizeSp = titleStyle.fontSize.value
            val textMeasurer = rememberTextMeasurer()
            // Single-line titles (1.0.7 speakers list) fit the whole title;
            // two-line titles fit the longest word, as before.
            val longestWord = if (titleMaxLines == 1) {
                title
            } else {
                title.split(Regex("\\s+")).maxByOrNull { it.length } ?: title
            }
            val longestWordWidthPx = textMeasurer.measure(
                text = longestWord,
                style = titleStyle.copy(fontWeight = FontWeight.Bold),
                maxLines = 1,
                softWrap = false,
            ).size.width
            val fittedFontSizeSp = topBarTitleFontSizeSp(
                baseFontSizeSp = baseFontSizeSp,
                longestWordWidthPx = longestWordWidthPx,
                availableWidthPx = constraints.maxWidth,
            )
            if (titleMaxLines == 1) {
                Text(
                    text = title,
                    style = titleStyle,
                    fontSize = fittedFontSizeSp.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.fillMaxWidth(),
                )
            } else {
                Text(
                    text = title,
                    style = titleStyle,
                    fontSize = fittedFontSizeSp.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
        Box(contentAlignment = Alignment.Center) { action() }
    }
}

/**
 * Title font size for [AppTopBar]: the base size when the longest word fits
 * the available width, otherwise scaled down proportionally (never below
 * 12sp) so the word is not split in the middle.
 */
fun topBarTitleFontSizeSp(baseFontSizeSp: Float, longestWordWidthPx: Int, availableWidthPx: Int): Float {
    if (longestWordWidthPx <= 0 || availableWidthPx <= 0) return baseFontSizeSp
    if (longestWordWidthPx <= availableWidthPx) return baseFontSizeSp
    val scaled = baseFontSizeSp * availableWidthPx.toFloat() / longestWordWidthPx.toFloat()
    return scaled.coerceAtLeast(12f)
}

/** Meetup-count font size: 18sp, smaller from 100 so 3 digits fit the circle. */
fun meetupCountFontSizeSp(count: Int): Float = if (count >= 100) 14f else 18f

/** Compact dropdown (never a wall of buttons when there are many choices). */
@Composable
fun CompactDropdown(
    label: String,
    valueText: String,
    options: List<String>,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = ButtonDefaults.ContentPadding,
    displayText: String? = null,
) {
    var expanded by remember { mutableStateOf(false) }
    Box(modifier = modifier) {
        OutlinedButton(onClick = { expanded = true }, contentPadding = contentPadding) {
            Text(
                displayText ?: (label + ": " + valueText + " ▾"),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            options.forEachIndexed { index, option ->
                DropdownMenuItem(
                    text = { Text(option) },
                    onClick = {
                        expanded = false
                        onSelect(index)
                    },
                )
            }
        }
    }
}

@Composable
fun TagChip(
    text: String,
    container: Color,
    content: Color,
    modifier: Modifier = Modifier,
    highlightTerms: List<String> = emptyList(),
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(container)
            .padding(horizontal = 10.dp, vertical = 4.dp),
    ) {
        HighlightedText(
            text = text,
            terms = highlightTerms,
            style = MaterialTheme.typography.labelMedium,
            color = content,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TagFlow(content: @Composable () -> Unit) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) { content() }
}

/** Text with soft-yellow highlighting of matched keyword terms. */
@Composable
fun HighlightedText(
    text: String,
    terms: List<String>,
    style: TextStyle,
    color: Color = Color.Unspecified,
    modifier: Modifier = Modifier,
    fontWeight: FontWeight? = null,
    maxLines: Int = Int.MAX_VALUE,
) {
    val ranges = remember(text, terms) { highlightRanges(text, terms) }
    if (ranges.isEmpty()) {
        Text(
            text = text,
            style = style,
            color = color,
            modifier = modifier,
            fontWeight = fontWeight,
            maxLines = maxLines,
        )
        return
    }
    val annotated = remember(text, ranges) {
        buildAnnotatedString {
            var cursor = 0
            for (range in ranges) {
                if (range.first > cursor) append(text.substring(cursor, range.first))
                withStyle(SpanStyle(background = StatusColors.searchHighlight)) {
                    append(text.substring(range.first, range.last + 1))
                }
                cursor = range.last + 1
            }
            if (cursor < text.length) append(text.substring(cursor))
        }
    }
    Text(
        text = annotated,
        style = style,
        color = color,
        modifier = modifier,
        fontWeight = fontWeight,
        maxLines = maxLines,
    )
}

/** Five whole stars in one row. Tapping is enabled only when [onTap] is given. */
@Composable
fun StarsRow(
    rating: Int?,
    modifier: Modifier = Modifier,
    starSizeSp: Int = 22,
    onTap: ((Int) -> Unit)? = null,
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(StatusColors.ratingPillBackground)
            .padding(horizontal = 8.dp, vertical = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        for (star in 1..5) {
            val filled = rating != null && star <= rating
            Text(
                text = if (filled) "★" else "☆",
                fontSize = starSizeSp.sp,
                color = if (filled) StatusColors.star else Color(0xFFB9C6D8),
                modifier = if (onTap != null) {
                    Modifier.clickable { onTap(star) }.padding(horizontal = 2.dp)
                } else {
                    Modifier
                },
            )
        }
    }
}

/** Green circle with the meetup count; tapping shows the tooltip text. */
@Composable
fun MeetupCountCircle(count: Int, modifier: Modifier = Modifier, size: Dp = 44.dp) {
    var showTooltip by remember { mutableStateOf(false) }
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(StatusColors.meetupCountCircle)
            .clickable { showTooltip = true },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = count.toString(),
            color = Color.White,
            fontWeight = FontWeight.Bold,
            fontSize = meetupCountFontSizeSp(count).sp,
            textAlign = TextAlign.Center,
            maxLines = 1,
            softWrap = false,
        )
    }
    if (showTooltip) {
        OpaqueAppDialog(
            title = MEETUP_COUNT_TOOLTIP,
            onDismiss = { showTooltip = false },
            dismissText = "סגירה",
        ) {
            Text(count.toString() + " מיטאפים בשנתיים האחרונות")
        }
    }
}

/** Speaker photo from Storage, or a clean initials circle when empty/failed. */
@Composable
fun SpeakerPhoto(speaker: Speaker, size: Dp = 64.dp, modifier: Modifier = Modifier) {
    var failed by remember(speaker.photoUrl) { mutableStateOf(false) }
    if (speaker.photoUrl.isNotBlank() && !failed) {
        AsyncImage(
            model = speaker.photoUrl,
            contentDescription = speaker.name,
            modifier = modifier.size(size).clip(CircleShape),
            contentScale = ContentScale.Crop,
            onError = { failed = true },
        )
    } else {
        InitialsCircle(name = speaker.name, size = size, modifier = modifier)
    }
}

@Composable
fun InitialsCircle(name: String, size: Dp = 56.dp, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.primaryContainer)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = initials(name),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onPrimaryContainer,
        )
    }
}

@Composable
fun SectionCard(
    title: String,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(16.dp),
    ) {
        androidx.compose.foundation.layout.Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            content()
        }
    }
}

@Composable
fun EmptyMessage(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyLarge,
        textAlign = TextAlign.Center,
        modifier = modifier.fillMaxWidth().padding(24.dp),
    )
}

@Composable
fun StatusBanner(message: String, modifier: Modifier = Modifier) {
    Card(
        modifier = modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFFFFF3E0)),
        shape = RoundedCornerShape(12.dp),
    ) {
        Text(
            text = message,
            modifier = Modifier.padding(14.dp),
            style = MaterialTheme.typography.bodyMedium,
            color = Color(0xFF5D4037),
        )
    }
}

/** Constant status colors across all themes (QA-21). */
fun outreachColor(status: OutreachStatus): Color = when (status) {
    OutreachStatus.NOT_CONTACTED -> StatusColors.outreachNotContacted
    OutreachStatus.CONTACTED -> StatusColors.outreachContacted
    OutreachStatus.AGREED -> StatusColors.outreachAgreed
    OutreachStatus.DECLINED -> StatusColors.outreachDeclined
    OutreachStatus.SPOKE_HERE -> StatusColors.outreachSpokeHere
}
