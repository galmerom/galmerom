package com.galmerom.seriesmovies

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.text.BidiFormatter
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import coil.compose.AsyncImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.net.URL

/** English names inside Hebrew text keep their punctuation order (SPEC 12.1). */
fun bidi(text: String): String =
    if (text.isBlank()) text else BidiFormatter.getInstance().unicodeWrap(text)

fun posterUrl(posterPath: String?, size: String = "w500"): String? = when {
    posterPath.isNullOrBlank() -> null
    posterPath.startsWith("http") -> posterPath
    else -> "https://image.tmdb.org/t/p/" + size + posterPath
}

@Composable
fun PosterImage(
    posterPath: String?,
    title: String,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop,
    onClick: (() -> Unit)? = null,
) {
    var showFull by remember { mutableStateOf(false) }
    val url = posterUrl(posterPath)
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .clickable(enabled = url != null) {
                if (onClick != null) onClick() else showFull = true
            },
        contentAlignment = Alignment.Center,
    ) {
        if (url != null) {
            AsyncImage(
                model = url,
                contentDescription = "פוסטר של $title",
                modifier = Modifier.matchParentSize(),
                contentScale = contentScale,
            )
        } else {
            Icon(Icons.Filled.Movie, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(36.dp))
        }
    }
    // QA-25: tapping a poster opens it full-size without cropping.
    if (showFull && url != null) {
        OpaqueAppDialog(
            title = title,
            onDismiss = { showFull = false },
            dismissText = "סגור",
        ) {
            AsyncImage(
                model = posterUrl(posterPath, "original"),
                contentDescription = "פוסטר של $title בגודל מלא",
                modifier = Modifier.fillMaxWidth().heightIn(max = 560.dp),
                contentScale = ContentScale.Fit,
            )
        }
    }
}

@Composable
fun ProfileImage(profilePath: String?, name: String, modifier: Modifier = Modifier.size(56.dp)) {
    val url = posterUrl(profilePath, "w185")
    Box(
        modifier = modifier.clip(CircleShape).background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center,
    ) {
        if (url != null) {
            AsyncImage(
                model = url,
                contentDescription = "תמונה של $name",
                modifier = Modifier.matchParentSize(),
                contentScale = ContentScale.Crop,
                // TMDB headshots are vertical: bias to the top so heads are
                // never cropped inside circular avatars (075 fix 7).
                alignment = Alignment.TopCenter,
            )
        } else {
            val initials = name.split(" ").mapNotNull { it.firstOrNull() }.take(2).joinToString("")
            Text(initials.ifBlank { "?" }, style = MaterialTheme.typography.titleMedium)
        }
    }
}

/**
 * Soft pill chip matching the approved mockups: no heavy outline, selected
 * is light blue (theme tint) with bold accent text. Text never wraps.
 */
@Composable
fun SoftChip(
    selected: Boolean,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
) {
    Surface(
        modifier = modifier.clip(RoundedCornerShape(50)).clickable(onClick = onClick),
        shape = RoundedCornerShape(50),
        color = if (selected) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surface
        },
        border = if (selected) {
            null
        } else {
            androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        },
        shadowElevation = if (selected) 0.dp else 1.dp,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 9.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (icon != null) {
                Icon(
                    icon,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                    tint = if (selected) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
            }
            Text(
                label,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Visible,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                color = if (selected) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurface
                },
                style = MaterialTheme.typography.labelLarge,
            )
        }
    }
}

/** One horizontally scrollable row of soft chips (RTL starts at the right). */
@Composable
fun SoftChipRow(
    labels: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyRow(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp),
    ) {
        items(labels.indices.toList()) { index ->
            SoftChip(
                selected = index == selectedIndex,
                label = labels[index],
                onClick = { onSelect(index) },
            )
        }
    }
}

/**
 * Compact segmented control (Tarbuti mode, top 5/10, year): light track,
 * white selected segment, single line at every font size.
 */
@Composable
fun SegmentedControl(
    labels: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    icons: List<ImageVector?> = emptyList(),
    fillWidth: Boolean = false,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(50),
        color = MaterialTheme.colorScheme.surfaceVariant,
    ) {
        Row(
            modifier = Modifier.then(if (fillWidth) Modifier.fillMaxWidth() else Modifier)
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            labels.forEachIndexed { index, label ->
                val selected = index == selectedIndex
                Surface(
                    modifier = Modifier.then(if (fillWidth) Modifier.weight(1f) else Modifier)
                        .clip(RoundedCornerShape(50))
                        .clickable { onSelect(index) },
                    shape = RoundedCornerShape(50),
                    color = if (selected) {
                        MaterialTheme.colorScheme.surface
                    } else {
                        Color.Transparent
                    },
                    shadowElevation = if (selected) 2.dp else 0.dp,
                ) {
                    Row(
                        modifier = Modifier.then(
                            if (fillWidth) Modifier.fillMaxWidth() else Modifier,
                        ).padding(horizontal = 16.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(
                            6.dp,
                            Alignment.CenterHorizontally,
                        ),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        icons.getOrNull(index)?.let { icon ->
                            Icon(
                                icon,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                                tint = MaterialTheme.colorScheme.primary,
                            )
                        }
                        Text(
                            label,
                            maxLines = 1,
                            softWrap = false,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                            color = if (selected) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                }
            }
        }
    }
}

/** White rounded section card used across details/stats/actors (mockups). */
@Composable
fun SectionCard(
    modifier: Modifier = Modifier,
    title: String? = null,
    content: @Composable () -> Unit,
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (title != null) SectionTitle(title)
            content()
        }
    }
}

/** Amber rating pill with a vector star, as in the mockups. */
@Composable
fun RatingPill(rating: Double?, modifier: Modifier = Modifier) {
    if (rating == null) return
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(50),
        color = StatusColors.ratingPillBackground,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                Ratings.format(rating),
                fontWeight = FontWeight.Bold,
                color = StatusColors.ratingPillText,
                style = MaterialTheme.typography.labelLarge,
                maxLines = 1,
                softWrap = false,
            )
            Icon(
                Icons.Filled.Star,
                contentDescription = null,
                modifier = Modifier.size(16.dp),
                tint = StatusColors.starAmber,
            )
        }
    }
}

/** Green WhatsApp share button (mockups); share icon, no emoji. */
@Composable
fun WhatsappButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Button(
        onClick = onClick,
        modifier = modifier.height(54.dp),
        shape = RoundedCornerShape(16.dp),
        colors = androidx.compose.material3.ButtonDefaults.buttonColors(
            containerColor = StatusColors.whatsappGreen,
            contentColor = Color.White,
        ),
    ) {
        Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(20.dp))
        Text(
            "  " + text,
            fontWeight = FontWeight.Bold,
            style = MaterialTheme.typography.titleMedium,
            maxLines = 1,
            softWrap = false,
        )
    }
}

/**
 * Single-choice chips in ONE horizontally scrollable row. Standing rule
 * (075): never a multi-row wall of options anywhere in the app.
 */
@Composable
fun ChipFlow(
    options: List<String>,
    selected: String?,
    onSelect: (String?) -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyRow(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(options) { option ->
            SoftChip(
                selected = selected == option,
                label = option,
                onClick = { onSelect(if (selected == option) null else option) },
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TagRow(tags: List<Pair<String, Color>>, modifier: Modifier = Modifier) {
    if (tags.isEmpty()) return
    FlowRow(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        tags.forEach { (label, color) ->
            Surface(shape = RoundedCornerShape(50), color = color.copy(alpha = 0.16f)) {
                Text(
                    label,
                    color = color,
                    style = MaterialTheme.typography.labelMedium,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                )
            }
        }
    }
}

fun titleTags(item: TitleItem): List<Pair<String, Color>> {
    val tags = mutableListOf<Pair<String, Color>>()
    if (item.hasNewSeasonTag) tags += "עונה חדשה!" to StatusColors.newSeason
    tags += item.status.hebrew to StatusColors.forStatus(item.status)
    TmdbTags.statusTag(item)?.let { tag ->
        tags += tag to if (tag == "בוטלה בלי סוף") StatusColors.canceled else Color(0xFF546E7A)
    }
    if (item.watchedWithSharon) tags += "עם שרון" to StatusColors.withSharon
    if (item.tarbutiUnread) tags += "תשובה מתרבותי" to StatusColors.newBadge
    return tags
}

/**
 * Compact rating control (075, Gal's explicit rule): NEVER a multi-row grid
 * of 1..10 buttons. One card with a large score badge, -0.5/+0.5 stepper,
 * and a single horizontally scrollable wheel row of half-point values.
 * Tapping the selected value again clears the rating.
 */
@Composable
fun RatingPicker(
    rating: Double?,
    onRatingChange: (Double?) -> Unit,
    modifier: Modifier = Modifier,
) {
    // Wheel order is 10 down to 1 (079 section 2); in RTL the first item
    // sits on the right, so an unrated wheel opens showing 10 on the right.
    val values = Ratings.VALUES
    val selectedIndex = values.indexOfFirst { it == rating }
    val listState = rememberLazyListState(
        initialFirstVisibleItemIndex = if (selectedIndex > 2) selectedIndex - 2 else 0,
    )
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    "הציון שלי",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    if (rating == null) "עוד לא דירגתי" else "מתוך 10 · בחצאים",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            // Stepper: -0.5 / badge / +0.5 (RTL: minus on the right side of badge row end)
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier.size(44.dp).clip(CircleShape).clickable {
                    onRatingChange(Ratings.step(rating, -Ratings.STEP))
                },
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(Icons.Filled.Remove, contentDescription = "הורד חצי נקודה")
                }
            }
            Surface(shape = RoundedCornerShape(14.dp), color = StatusColors.ratingPillBackground) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        if (rating == null) "—" else Ratings.format(rating),
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = StatusColors.ratingPillText,
                        maxLines = 1,
                        softWrap = false,
                    )
                    Icon(
                        Icons.Filled.Star,
                        contentDescription = null,
                        tint = StatusColors.starAmber,
                        modifier = Modifier.size(22.dp),
                    )
                }
            }
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier.size(44.dp).clip(CircleShape).clickable {
                    onRatingChange(Ratings.step(rating, Ratings.STEP))
                },
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(Icons.Filled.Add, contentDescription = "הוסף חצי נקודה")
                }
            }
        }
        LazyRow(
            state = listState,
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            items(values) { value ->
                SoftChip(
                    selected = rating == value,
                    label = Ratings.format(value),
                    onClick = { onRatingChange(if (rating == value) null else value) },
                )
            }
        }
        if (rating != null) {
            TextButton(onClick = { onRatingChange(null) }) { Text("נקה ציון") }
        }
    }
}

@Composable
fun EmptyMessage(text: String, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 48.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text,
            style = MaterialTheme.typography.bodyLarge,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
fun ErrorMessage(text: String, onRetry: (() -> Unit)? = null) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(text, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.error)
        if (onRetry != null) {
            OutlinedButton(onClick = onRetry) { Text("נסה שוב") }
        }
    }
}

/**
 * «למה תרבותי המליץ» — option C (SPEC 5.4): tall fixed-height box, internal
 * scrolling with a visible scrollbar on the left, formatted headings and
 * bullets with a bold lead, light-yellow background. Text is never cut.
 */
@Composable
fun ReasonBox(reasonHe: String, modifier: Modifier = Modifier, title: String = "למה תרבותי המליץ") {
    val blocks = remember(reasonHe) { ReasonFormatter.parse(reasonHe) }
    val scrollState = rememberScrollState()
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(StatusColors.reasonBoxBackground, RoundedCornerShape(12.dp))
            .border(1.dp, StatusColors.notesCardBorder, RoundedCornerShape(12.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                Icons.Filled.AutoAwesome,
                contentDescription = null,
                modifier = Modifier.size(20.dp),
                tint = StatusColors.starAmber,
            )
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        }
        Row(modifier = Modifier.fillMaxWidth().heightIn(max = 340.dp)) {
            Column(
                modifier = Modifier.weight(1f).verticalScroll(scrollState),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (blocks.isEmpty()) {
                    Text(reasonHe, style = MaterialTheme.typography.bodyLarge)
                }
                blocks.forEach { block ->
                    when (block) {
                        is ReasonBlock.Heading -> Text(
                            bidi(block.text),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                        )
                        is ReasonBlock.Bullet -> Text(
                            buildString {
                                append("• ")
                                if (!block.boldLead.isNullOrBlank()) {
                                    append(block.boldLead).append(" – ")
                                }
                                append(block.text)
                            },
                            style = MaterialTheme.typography.bodyLarge,
                        )
                        is ReasonBlock.Paragraph -> Text(
                            bidi(block.text),
                            style = MaterialTheme.typography.bodyLarge,
                        )
                    }
                }
            }
            // Visible internal scrollbar on the left (end side in RTL).
            if (scrollState.maxValue > 0) {
                val fraction = scrollState.value.toFloat() / scrollState.maxValue.toFloat()
                Box(
                    modifier = Modifier.width(6.dp).fillMaxHeight()
                        .background(Color(0xFFE0E0E0), RoundedCornerShape(3.dp)),
                ) {
                    Box(
                        modifier = Modifier.fillMaxWidth().height(64.dp)
                            .align(Alignment.TopCenter)
                            .padding(top = (fraction * 200).dp)
                            .background(MaterialTheme.colorScheme.primary, RoundedCornerShape(3.dp)),
                    )
                }
            }
        }
    }
}

/** Delete confirmation (decision 1), shared by every screen. */
@Composable
fun DeleteConfirmationDialog(item: TitleItem, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    OpaqueAppDialog(
        title = "מחיקת כותר",
        onDismiss = onDismiss,
        confirmText = "מחק",
        dismissText = "ביטול",
        onConfirm = onConfirm,
    ) {
        Text(DeleteFlow.confirmationText(item.displayTitle), style = MaterialTheme.typography.bodyLarge)
    }
}

/** Quick rating sheet after marking watched from «רוצה לראות» (decision 3). */
@Composable
fun QuickRatingDialog(
    item: TitleItem,
    onDismiss: () -> Unit,
    onSave: (Double?, String) -> Unit,
) {
    var rating by remember(item.tmdbKey) { mutableStateOf(item.rating) }
    var note by remember(item.tmdbKey) { mutableStateOf("") }
    OpaqueAppDialog(
        title = "איך היה? " + item.displayTitle,
        onDismiss = onDismiss,
        confirmText = "שמירה",
        dismissText = "סגור בלי ציון",
        onConfirm = { onSave(rating, note) },
    ) {
        Column(
            modifier = Modifier.navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            RatingPicker(rating = rating, onRatingChange = { rating = it })
            OutlinedTextField(
                value = note,
                onValueChange = { note = it },
                label = { Text("הערה (אופציונלי)") },
                modifier = Modifier.fillMaxWidth(),
                minLines = 2,
            )
        }
    }
}

// ---------------------------------------------------------------- external intents

fun openUrl(context: Context, url: String, stage: String) {
    runCatching {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
    }.onFailure {
        ErrorReporter.report(context, it, stage)
    }
}

fun openMoridim(context: Context, item: TitleItem) {
    openUrl(context, item.moridimUrl ?: ExternalLinks.moridimSearchUrl(item), "open_moridim")
}

fun openTrailer(context: Context, item: TitleItem) {
    openUrl(context, ExternalLinks.youtubeTrailerUrl(item), "open_youtube")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MoridimTag(item: TitleItem) {
    val context = LocalContext.current
    when (item.availableOnMoridim) {
        true -> AssistChip(
            onClick = { openMoridim(context, item) },
            label = {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                    Text("קיים במורידים")
                }
            },
            colors = AssistChipDefaults.assistChipColors(
                containerColor = StatusColors.moridimAvailable,
                labelColor = Color.White,
            ),
        )
        false -> AssistChip(
            onClick = { openMoridim(context, item) },
            label = { Text("לא נמצא במורידים") },
            colors = AssistChipDefaults.assistChipColors(
                containerColor = StatusColors.moridimMissing,
                labelColor = Color.White,
            ),
        )
        null -> Unit // unknown: no possibly-wrong tag (SPEC 5.4)
    }
}

/** Share to WhatsApp: poster + formatted text, preview with editable personal line (6.9). */
@Composable
fun WhatsappShareDialog(item: TitleItem, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var personalLine by remember(item.tmdbKey) { mutableStateOf(item.notes) }
    var sending by remember { mutableStateOf(false) }
    OpaqueAppDialog(
        title = "שתף המלצה לווטסאפ",
        onDismiss = onDismiss,
        confirmText = if (sending) "שולח…" else "שלח לווטסאפ",
        dismissText = "ביטול",
        onConfirm = {
            if (!sending) {
                sending = true
                scope.launch {
                    shareToWhatsapp(context, item, personalLine)
                    sending = false
                    onDismiss()
                }
            }
        },
    ) {
        Column(
            modifier = Modifier.navigationBarsPadding().verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                PosterImage(item.posterPath, item.displayTitle, Modifier.size(width = 84.dp, height = 126.dp))
                Text(
                    WhatsappShare.text(item, personalLine),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.weight(1f),
                )
            }
            OutlinedTextField(
                value = personalLine,
                onValueChange = { personalLine = it },
                label = { Text("המשפט האישי שלי") },
                modifier = Modifier.fillMaxWidth(),
                minLines = 2,
            )
        }
    }
}

suspend fun shareToWhatsapp(context: Context, item: TitleItem, personalLine: String) {
    val text = WhatsappShare.text(item, personalLine)
    val posterUri = downloadPosterToCache(context, item)
    val intent = Intent(Intent.ACTION_SEND).apply {
        if (posterUri != null) {
            type = "image/jpeg"
            putExtra(Intent.EXTRA_STREAM, posterUri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        } else {
            type = "text/plain"
        }
        putExtra(Intent.EXTRA_TEXT, text)
    }
    val whatsappIntent = Intent(intent).setPackage("com.whatsapp")
    runCatching { context.startActivity(whatsappIntent) }
        .onFailure {
            runCatching {
                context.startActivity(Intent.createChooser(intent, "שתף המלצה"))
            }.onFailure { ErrorReporter.report(context, it, "whatsapp_share") }
        }
}

fun shareTextToWhatsapp(context: Context, text: String, chooserTitle: String) {
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, text)
    }
    runCatching { context.startActivity(Intent(intent).setPackage("com.whatsapp")) }
        .onFailure {
            runCatching { context.startActivity(Intent.createChooser(intent, chooserTitle)) }
                .onFailure { ErrorReporter.report(context, it, "whatsapp_share_text") }
        }
}

private suspend fun downloadPosterToCache(context: Context, item: TitleItem): Uri? {
    val url = posterUrl(item.posterPath) ?: return null
    return withContext(Dispatchers.IO) {
        runCatching {
            val dir = File(context.cacheDir, "shared_posters").apply { mkdirs() }
            val file = File(dir, item.tmdbKey + ".jpg")
            URL(url).openStream().use { input ->
                file.outputStream().use { output -> input.copyTo(output) }
            }
            FileProvider.getUriForFile(context, context.packageName + ".fileprovider", file)
        }.onFailure {
            ErrorReporter.report(context, it, "poster_download_for_share")
        }.getOrNull()
    }
}

@Composable
fun SectionTitle(text: String) {
    Text(text, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
}

@Composable
fun PrimaryActionButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Button(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
    ) { Text(text, maxLines = 1, softWrap = false) }
}

@Composable
fun SecondaryActionButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    OutlinedButton(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
    ) { Text(text, maxLines = 1, softWrap = false) }
}

@Composable
fun TextActionButton(text: String, onClick: () -> Unit) {
    TextButton(onClick = onClick) { Text(text) }
}

/**
 * Compact status selector (075 fix 9): one rounded dropdown button showing
 * the current status on a single line, instead of a two-row chip grid.
 */
@Composable
fun StatusDropdown(
    current: WatchStatus,
    options: List<WatchStatus>,
    onSelect: (WatchStatus) -> Unit,
    modifier: Modifier = Modifier,
) {
    var expanded by remember { mutableStateOf(false) }
    Box(modifier = modifier) {
        Surface(
            modifier = Modifier.clip(RoundedCornerShape(14.dp)).clickable { expanded = true },
            shape = RoundedCornerShape(14.dp),
            color = StatusColors.forStatus(current).copy(alpha = 0.16f),
            border = androidx.compose.foundation.BorderStroke(
                1.dp,
                StatusColors.forStatus(current).copy(alpha = 0.45f),
            ),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    Icons.Filled.Check,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                    tint = StatusColors.forStatus(current),
                )
                Text(
                    current.hebrew,
                    fontWeight = FontWeight.Bold,
                    color = StatusColors.forStatus(current),
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    softWrap = false,
                )
                Icon(
                    Icons.Filled.KeyboardArrowDown,
                    contentDescription = "בחירת סטטוס",
                    modifier = Modifier.size(20.dp),
                    tint = StatusColors.forStatus(current),
                )
            }
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            options.forEach { status ->
                DropdownMenuItem(
                    text = {
                        Text(
                            status.hebrew,
                            maxLines = 1,
                            softWrap = false,
                            fontWeight = if (status == current) {
                                FontWeight.Bold
                            } else {
                                FontWeight.Normal
                            },
                        )
                    },
                    leadingIcon = if (status == current) {
                        { Icon(Icons.Filled.Check, contentDescription = null) }
                    } else {
                        null
                    },
                    onClick = {
                        expanded = false
                        if (status != current) onSelect(status)
                    },
                )
            }
        }
    }
}
