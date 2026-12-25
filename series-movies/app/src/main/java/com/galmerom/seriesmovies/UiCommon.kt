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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.ui.text.font.FontWeight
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
            Text("🎬", style = MaterialTheme.typography.headlineMedium)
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
            )
        } else {
            val initials = name.split(" ").mapNotNull { it.firstOrNull() }.take(2).joinToString("")
            Text(initials.ifBlank { "?" }, style = MaterialTheme.typography.titleMedium)
        }
    }
}

/** Chips that wrap to the next line at large font sizes (QA-17). */
@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun ChipFlow(
    options: List<String>,
    selected: String?,
    onSelect: (String?) -> Unit,
    modifier: Modifier = Modifier,
) {
    FlowRow(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        options.forEach { option ->
            FilterChip(
                selected = selected == option,
                onClick = { onSelect(if (selected == option) null else option) },
                label = { Text(option) },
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
            Surface(shape = RoundedCornerShape(50), color = color) {
                Text(
                    label,
                    color = Color.White,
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
    if (item.watchedWithSharon) tags += "✓ עם שרון" to StatusColors.withSharon
    if (item.tarbutiUnread) tags += "תשובה מתרבותי" to StatusColors.newBadge
    return tags
}

/** Half-point rating picker: 1..10 in 0.5 steps, wrapping at large fonts. */
@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun RatingPicker(
    rating: Double?,
    onRatingChange: (Double?) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            "הציון שלי: " + if (rating == null) "עוד לא דירגתי" else Ratings.format(rating) + " ★",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Ratings.VALUES.forEach { value ->
                FilterChip(
                    selected = rating == value,
                    onClick = { onRatingChange(if (rating == value) null else value) },
                    label = { Text(Ratings.format(value)) },
                )
            }
        }
    }
}

@Composable
fun EmptyMessage(text: String, modifier: Modifier = Modifier) {
    Box(modifier = modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
        Text(text, style = MaterialTheme.typography.bodyLarge)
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
fun ReasonBox(reasonHe: String, modifier: Modifier = Modifier, title: String = "✦ למה תרבותי המליץ") {
    val blocks = remember(reasonHe) { ReasonFormatter.parse(reasonHe) }
    val scrollState = rememberScrollState()
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(StatusColors.reasonBoxBackground, RoundedCornerShape(12.dp))
            .border(1.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(12.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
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
            label = { Text("✓ קיים במורידים") },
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
    Button(onClick = onClick, modifier = modifier) { Text(text) }
}

@Composable
fun SecondaryActionButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    OutlinedButton(onClick = onClick, modifier = modifier) { Text(text) }
}

@Composable
fun TextActionButton(text: String, onClick: () -> Unit) {
    TextButton(onClick = onClick) { Text(text) }
}
