package com.galmerom.readar.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.Image
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import coil3.compose.AsyncImage
import com.galmerom.readar.R
import com.galmerom.readar.domain.Book
import com.galmerom.readar.domain.displayAuthor
import com.galmerom.readar.domain.displayTitle
import com.galmerom.readar.domain.genreColor
import com.galmerom.readar.domain.scoreLabel
import java.io.File

fun coverModel(book: Book): Any? {
    val local = book.localCover?.let(::File)?.takeIf { it.isFile }
    if (local != null) return local
    return book.coverUrl?.takeIf { it.isNotBlank() }
}

@Composable
fun GenreCover(
    title: String,
    author: String,
    genre: String,
    modifier: Modifier = Modifier,
    genreColors: Map<String, Long> = emptyMap(),
) {
    val ink = Color(0xFF1A1A1A)
    Box(
        modifier.background(Color(genreColor(genre, genreColors))),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier.padding(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Image(
                painterResource(R.drawable.ic_default_cover),
                contentDescription = "כריכת ברירת מחדל",
                modifier = Modifier.fillMaxWidth(0.62f),
                contentScale = ContentScale.Fit,
            )
            Text(
                title.ifBlank { "ספר" },
                color = ink,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                maxLines = 4,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.titleMedium,
            )
            if (author.isNotBlank()) {
                Text(
                    author,
                    color = ink.copy(alpha = 0.8f),
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
    }
}

@Composable
fun BookCover(
    book: Book,
    modifier: Modifier = Modifier,
    onZoom: (() -> Unit)? = null,
    genreColors: Map<String, Long> = emptyMap(),
) {
    val model = coverModel(book)
    val shape = RoundedCornerShape(12.dp)
    var failed by remember(model) { mutableStateOf(false) }
    if (model == null || failed) {
        GenreCover(book.displayTitle(), book.displayAuthor(), book.genre, modifier.clip(shape), genreColors)
    } else {
        val zoom = if (onZoom != null) Modifier.clickable(onClick = onZoom) else Modifier
        AsyncImage(
            model = model,
            contentDescription = "כריכת ${book.displayTitle()}",
            modifier = modifier
                .clip(shape)
                .background(Color(genreColor(book.genre, genreColors)))
                .then(zoom),
            contentScale = ContentScale.Fit,
            onError = { failed = true },
        )
    }
}

@Composable
fun ScoreText(score: Double, modifier: Modifier = Modifier) {
    Text(
        scoreLabel(score),
        modifier = modifier,
        color = MaterialTheme.colorScheme.primary,
        fontWeight = FontWeight.Bold,
        style = MaterialTheme.typography.titleMedium,
    )
}

@Composable
fun WeightIcons(
    count: Int,
    size: TextUnit = 32.sp,
    onPick: ((Int) -> Unit)? = null,
) {
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
        for (index in 1..5) {
            Text(
                "📖",
                fontSize = size,
                modifier = Modifier
                    .alpha(if (index <= count) 1f else 0.28f)
                    .then(if (onPick != null) Modifier.clickable { onPick(index) } else Modifier)
                    .padding(2.dp),
            )
        }
    }
}

@Composable
fun EmptyNote(text: String, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
        Text(text, textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyLarge)
    }
}

@Composable
fun BannerBar(text: String, onClose: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.primaryContainer)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        Text("סגירה", modifier = Modifier.clickable(onClick = onClose).padding(8.dp), fontWeight = FontWeight.Bold)
    }
}
