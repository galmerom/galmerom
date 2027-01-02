package com.galmerom.botbekalut.ui

import android.widget.Toast
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.galmerom.botbekalut.domain.BadgeColor
import com.galmerom.botbekalut.domain.CalloutKind
import com.galmerom.botbekalut.domain.MetricCell
import kotlinx.coroutines.launch

@Composable
fun MessageTableOfContents(
    entries: List<Pair<String, String>>,
    requesters: Map<String, BringIntoViewRequester>,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    FlowRow(
        modifier = modifier.fillMaxWidth().padding(bottom = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        entries.forEach { (anchor, label) ->
            val text = label.ifBlank { anchor }
            AssistChip(
                onClick = {
                    requesters[anchor]?.let { requester ->
                        scope.launch { requester.bringIntoView() }
                    }
                },
                label = { Text(text, maxLines = 1, softWrap = false) },
            )
        }
    }
}

@Composable
fun LinkChipsRow(
    links: List<com.galmerom.botbekalut.domain.Inline.Link>,
    modifier: Modifier = Modifier,
) {
    // Video link chips open fullscreen through the shared helper (V1-1);
    // other links keep opening as before.
    val videoLauncher = rememberFullscreenVideoLauncher()
    FlowRow(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        links.forEach { link ->
            AssistChip(
                onClick = { videoLauncher.launch(link.url) },
                label = {
                    Text(
                        link.compactLabel ?: link.children.joinToString("") {
                            if (it is com.galmerom.botbekalut.domain.Inline.Text) it.value else ""
                        },
                        maxLines = 1,
                        softWrap = false,
                    )
                },
            )
        }
    }
    videoLauncher.Content()
}

@Composable
fun BadgePill(color: BadgeColor, content: @Composable () -> Unit) {
    val (bg, fg) = when (color) {
        BadgeColor.Green -> Color(0xFFE8F5E9) to Color(0xFF2E7D32)
        BadgeColor.Red -> Color(0xFFFFEBEE) to Color(0xFFC62828)
        BadgeColor.Blue -> Color(0xFFE3F2FD) to Color(0xFF1565C0)
        BadgeColor.Yellow -> Color(0xFFFFF8E1) to Color(0xFFF9A825)
        BadgeColor.Gray -> Color(0xFFECEFF1) to Color(0xFF546E7A)
    }
    Surface(
        color = bg,
        contentColor = fg,
        shape = RoundedCornerShape(50),
    ) {
        Box(Modifier.padding(horizontal = 8.dp, vertical = 2.dp)) {
            content()
        }
    }
}

@Composable
fun CalloutCard(kind: CalloutKind, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val (accent, bg, icon) = when (kind) {
        CalloutKind.Tip -> Triple(Color(0xFF2E7D32), Color(0xFFE8F5E9), "💡")
        CalloutKind.Warning -> Triple(Color(0xFFF9A825), Color(0xFFFFF8E1), "⚠️")
        CalloutKind.Info -> Triple(Color(0xFF1565C0), Color(0xFFE3F2FD), "ℹ️")
        CalloutKind.Urgent -> Triple(Color(0xFFC62828), Color(0xFFFFEBEE), "🚨")
    }
    Row(
        modifier
            .fillMaxWidth()
            .background(bg, RoundedCornerShape(12.dp))
            .padding(12.dp),
    ) {
        Box(
            Modifier
                .widthIn(min = 4.dp)
                .height(48.dp)
                .background(accent, RoundedCornerShape(2.dp)),
        )
        Text(icon, modifier = Modifier.padding(horizontal = 8.dp))
        Column(Modifier.weight(1f)) {
            content()
        }
    }
}

@Composable
fun MetricsRow(cells: List<MetricCell>, modifier: Modifier = Modifier) {
    FlowRow(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        cells.forEach { cell ->
            Surface(
                tonalElevation = 2.dp,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.widthIn(min = 96.dp, max = 160.dp),
            ) {
                Column(Modifier.padding(12.dp)) {
                    Text(cell.label, style = MaterialTheme.typography.labelMedium)
                    Text(cell.value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    cell.delta?.let {
                        Text(it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                    }
                }
            }
        }
    }
}

@Composable
fun KeyValueCard(pairs: List<Pair<String, String>>, modifier: Modifier = Modifier) {
    Column(
        modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
            .padding(12.dp),
    ) {
        pairs.forEachIndexed { index, (key, value) ->
            Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                Text(
                    key,
                    modifier = Modifier.weight(0.45f),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    value,
                    modifier = Modifier.weight(0.55f),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                )
            }
            if (index < pairs.lastIndex) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(1.dp)
                        .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
                )
            }
        }
    }
}

@Composable
fun ProgressBarInline(fraction: Float, label: String, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        if (label.isNotBlank()) {
            Text(label, style = MaterialTheme.typography.labelMedium)
        }
        LinearProgressIndicator(
            progress = { fraction.coerceIn(0f, 1f) },
            modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
        )
    }
}

@Composable
fun RatingBadge(score: Float, outOf: Float, modifier: Modifier = Modifier) {
    Surface(
        color = Color(0xFFFFF8E1),
        shape = RoundedCornerShape(50),
        modifier = modifier,
    ) {
        Text(
            "★ ${trimRating(score)}/${trimRating(outOf)}",
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            color = Color(0xFFF9A825),
            fontWeight = FontWeight.SemiBold,
        )
    }
}

private fun trimRating(value: Float): String =
    if (value == value.toLong().toFloat()) value.toLong().toString() else value.toString()

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ImageCarouselRow(
    images: List<Pair<String, String>>,
    onImage: (images: List<Pair<String, String>>, index: Int) -> Unit,
    onSaveImage: ((url: String, alt: String) -> Unit)?,
    modifier: Modifier = Modifier,
) {
    if (images.isEmpty()) return
    val pagerState = rememberPagerState(pageCount = { images.size })
    Box(modifier.fillMaxWidth()) {
        HorizontalPager(state = pagerState, modifier = Modifier.fillMaxWidth()) { page ->
            val (alt, url) = images[page]
            ChatImage(url = url, alt = alt, onClick = { onImage(images, page) }, onSave = onSaveImage?.let { { it(url, alt) } })
        }
        if (images.size > 1) {
            // Readable counter pill on top of the image (1.1.0): dark
            // translucent background, white bold text, one line.
            Surface(
                color = Color.Black.copy(alpha = 0.65f),
                contentColor = Color.White,
                shape = RoundedCornerShape(50),
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(top = 22.dp, start = 12.dp),
            ) {
                Text(
                    "${pagerState.currentPage + 1}/${images.size}",
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }
    }
}

@Composable
fun CopyCodeButton(text: String, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    IconButton(
        onClick = {
            copyPlainText(context, text)
            Toast.makeText(context, "הועתק", Toast.LENGTH_SHORT).show()
        },
        modifier = modifier.size(36.dp),
    ) {
        Icon(Icons.Filled.ContentCopy, contentDescription = "העתקה", modifier = Modifier.size(18.dp))
    }
}