package com.galmerom.botbekalut.ui

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import com.galmerom.botbekalut.data.VideoDownloader
import com.galmerom.botbekalut.domain.ChatVideo
import kotlinx.coroutines.launch

/** Players owned by the chat screen, so a feed row can leave composition without stopping playback. */
class InlinePlayers {
    var fullscreenKey: String? = null
    private val players = mutableMapOf<String, ExoPlayer>()
    private val composed = mutableMapOf<String, Int>()

    fun get(key: String): ExoPlayer? = players[key]

    fun put(key: String, player: ExoPlayer) {
        val previous = players.put(key, player)
        if (previous != null && previous !== player) previous.release()
    }

    fun release(key: String) {
        players.remove(key)?.release()
    }

    fun releaseExcept(key: String) {
        players.keys.filter { it != key }.toList().forEach { release(it) }
    }

    fun releaseAll() {
        players.values.toList().forEach { it.release() }
        players.clear()
        composed.clear()
    }

    fun markComposed(key: String) {
        composed[key] = (composed[key] ?: 0) + 1
    }

    /** @return true when another composition of this key is still on screen. */
    fun markGone(key: String): Boolean {
        val next = (composed[key] ?: 0) - 1
        if (next <= 0) {
            composed.remove(key)
            return false
        }
        composed[key] = next
        return true
    }

    fun isComposed(key: String): Boolean = (composed[key] ?: 0) > 0
}

@Composable
fun InlineVideo(
    video: ChatVideo,
    playbackKey: String,
    activeKey: String?,
    onActivate: (String) -> Unit,
    players: InlinePlayers,
    fullscreen: Boolean,
    onFullscreen: (String, ExoPlayer) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var player by remember(playbackKey) { mutableStateOf(players.get(playbackKey)) }
    var failed by remember(playbackKey) { mutableStateOf(false) }
    var thumbFailed by remember(video.thumbUrl) { mutableStateOf(false) }
    DisposableEffect(playbackKey) {
        players.markComposed(playbackKey)
        onDispose {
            val stillShown = players.markGone(playbackKey)
            if (!stillShown && players.fullscreenKey != playbackKey) players.release(playbackKey)
        }
    }
    LaunchedEffect(activeKey) {
        if (activeKey != null && activeKey != playbackKey && player != null) player = null
    }
    Column(modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)) {
        if (failed) {
            Text("לא ניתן להפעיל את הסרטון", style = MaterialTheme.typography.bodyLarge)
            TextButton(onClick = { openChatLink(context, video.pageUrl.ifBlank { video.url }) }) {
                Text("פתח בקישור המקורי")
            }
        } else if (player == null) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
                    .clip(MaterialTheme.shapes.medium)
                    .background(Color.Black)
                    .clickable {
                        onActivate(playbackKey)
                        val created = startPlayer(context, video.url) { failed = true }
                        players.put(playbackKey, created)
                        player = created
                    },
                contentAlignment = Alignment.Center,
            ) {
                if (video.thumbUrl.isNotBlank() && !thumbFailed) {
                    AsyncImage(
                        model = video.thumbUrl,
                        contentDescription = video.name.ifBlank { "סרטון" },
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.matchParentSize(),
                        onError = { thumbFailed = true },
                    )
                }
                Box(
                    Modifier.size(56.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.55f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Filled.PlayArrow, contentDescription = "ניגון", tint = Color.White, modifier = Modifier.size(36.dp))
                }
            }
        } else if (fullscreen) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
                    .clip(MaterialTheme.shapes.medium)
                    .background(Color.Black),
            )
        } else {
            AndroidView(
                factory = { viewContext -> PlayerView(viewContext).apply { useController = true } },
                update = { it.player = player },
                onRelease = { it.player = null },
                modifier = Modifier.fillMaxWidth().aspectRatio(16f / 9f),
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(
                onClick = { player?.let { onFullscreen(playbackKey, it) } },
                enabled = player != null && !failed,
            ) {
                Icon(Icons.Filled.Fullscreen, contentDescription = "מסך מלא")
            }
            IconButton(
                onClick = {
                    scope.launch {
                        Toast.makeText(context, "מוריד…", Toast.LENGTH_SHORT).show()
                        val ok = VideoDownloader.download(context, video.url)
                        Toast.makeText(
                            context,
                            if (ok) "נשמר בהורדות" else "לא ניתן להוריד",
                            Toast.LENGTH_LONG,
                        ).show()
                    }
                },
            ) {
                Icon(Icons.Filled.Download, contentDescription = "הורדה")
            }
        }
    }
}

private fun startPlayer(context: android.content.Context, url: String, onError: () -> Unit): ExoPlayer =
    ExoPlayer.Builder(context).build().apply {
        setMediaItem(MediaItem.fromUri(url))
        volume = 1f
        addListener(object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) {
                pause()
                onError()
            }
        })
        prepare()
        playWhenReady = true
    }
