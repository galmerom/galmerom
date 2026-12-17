package com.galmerom.karmielnow.ui

import android.app.Activity
import android.content.Context
import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.galmerom.karmielnow.data.KnRepository
import com.galmerom.karmielnow.domain.YnetArticle
import com.galmerom.karmielnow.domain.YnetNotice
import com.galmerom.karmielnow.domain.ynetNotice
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

object YnetInbox {
    private val pending = MutableStateFlow<YnetNotice?>(null)
    val notice: StateFlow<YnetNotice?> = pending.asStateFlow()

    fun offer(intent: Intent?) {
        val extras = intent?.extras ?: return
        val data = extras.keySet().mapNotNull { key -> extras.getString(key)?.let { key to it } }.toMap()
        ynetNotice(data)?.let { pending.value = it }
    }

    fun clear(context: Context) {
        pending.value = null
        (context as? Activity)?.intent?.removeExtra("type")
    }
}

@Composable
fun YnetArticleScreen(notice: YnetNotice, signedIn: Boolean, onClose: () -> Unit) {
    val context = LocalContext.current
    var loaded by remember(notice) { mutableStateOf<List<YnetArticle>?>(null) }
    val multiple = notice.ids.size > 1
    LaunchedEffect(notice.ids, signedIn) {
        if (!multiple || !signedIn) return@LaunchedEffect
        loaded = runCatching { KnRepository().newsByIds(notice.ids) }.getOrNull()
    }
    BackHandler(onBack = onClose)
    val first = YnetArticle(
        id = notice.ids.firstOrNull().orEmpty(),
        title = notice.title,
        text = notice.text,
        url = notice.url,
    )
    val rows = loaded?.mapIndexed { index, article ->
        if (index == 0) {
            article.copy(
                title = article.title.ifBlank { notice.title },
                text = article.text.ifBlank { notice.text },
                url = article.url.ifBlank { notice.url },
            )
        } else {
            article
        }
    } ?: listOf(first)
    Column(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        TextButton(onClick = onClose) { Text("חזרה") }
        Text("ynet כרמיאל", style = MaterialTheme.typography.headlineSmall)
        if (multiple && loaded == null) {
            Text(
                if (signedIn) "טוען את שאר הידיעות…" else "שאר הידיעות ייטענו אחרי הכניסה.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        rows.forEach { article ->
            if (article.title.isNotBlank()) {
                Text(article.title, style = MaterialTheme.typography.titleLarge)
            }
            if (article.text.isNotBlank()) {
                DirectedText(article.text, MaterialTheme.typography.bodyLarge)
            }
            if (article.url.isNotBlank()) {
                TextButton(onClick = { openHttp(context, article.url) }, modifier = Modifier.fillMaxWidth()) {
                    Text("לכתבה ב-ynet")
                }
            }
            HorizontalDivider()
        }
    }
}
