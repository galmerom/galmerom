package com.galmerom.botbekalut.ui

import android.widget.Toast
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.exoplayer.ExoPlayer
import coil.compose.AsyncImage
import com.galmerom.botbekalut.data.VideoDownloader
import com.galmerom.botbekalut.domain.ChatVideo
import com.galmerom.botbekalut.domain.inlineVideoFrameRatio
import kotlinx.coroutines.delay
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

private const val PLAYBACK_TIMEOUT_MS = 15_000L

@Composable
fun InlineVideo(
    video: ChatVideo,
    playbackKey: String,
    activeKey: String?,
    onActivate: (String) -> Unit,
    players: InlinePlayers,
    fullscreen: Boolean,
    onFullscreen: (String, ExoPlayer) -> Unit,
    onSave: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var player by remember(playbackKey) { mutableStateOf(players.get(playbackKey)) }
    var failed by remember(playbackKey) { mutableStateOf(false) }
    var thumbFailed by remember(video.thumbUrl) { mutableStateOf(false) }
    var buffering by remember(playbackKey) { mutableStateOf(false) }
    var firstFrame by remember(playbackKey) { mutableStateOf(false) }
    var startAttempt by remember(playbackKey) { mutableStateOf(0) }
    // Inline frame ratio: 16:9 until the real video size is known, then a taller
    // frame for portrait videos (see inlineVideoFrameRatio), capped at about 60%
    // of the screen height and never more than about 500dp tall.
    val configuration = LocalConfiguration.current
    val maxFrameHeightDp = minOf(configuration.screenHeightDp * 0.6f, 500f).coerceAtLeast(200f)
    val frameWidthDp = (configuration.screenWidthDp - 32).coerceAtLeast(200)
    val maxHeightToWidth = maxFrameHeightDp / frameWidthDp
    var frameRatio by remember(playbackKey) { mutableFloatStateOf(16f / 9f) }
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
    // V1-3: closing fullscreen stops/releases playback and returns to the
    // thumbnail card; the video never continues playing inline.
    var wasFullscreen by remember(playbackKey) { mutableStateOf(false) }
    LaunchedEffect(fullscreen) {
        if (fullscreen) {
            wasFullscreen = true
        } else if (wasFullscreen) {
            wasFullscreen = false
            player?.release()
            players.release(playbackKey)
            player = null
            firstFrame = false
            buffering = false
        }
    }
    LaunchedEffect(player, startAttempt) {
        val current = player ?: return@LaunchedEffect
        firstFrame = false
        buffering = true
        delay(PLAYBACK_TIMEOUT_MS)
        if (!firstFrame && !failed) failed = true
    }
    DisposableEffect(player) {
        val current = player
        if (current == null) return@DisposableEffect onDispose {}
        fun applyVideoSize(size: VideoSize) {
            frameRatio = inlineVideoFrameRatio(
                videoWidth = size.width,
                videoHeight = size.height,
                maxHeightToWidth = maxHeightToWidth,
                pixelWidthHeightRatio = size.pixelWidthHeightRatio,
                rotationDegrees = size.unappliedRotationDegrees,
            )
        }
        applyVideoSize(current.videoSize)
        val listener = object : Player.Listener {
            override fun onVideoSizeChanged(videoSize: VideoSize) {
                applyVideoSize(videoSize)
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                buffering = playbackState == Player.STATE_BUFFERING
            }

            override fun onRenderedFirstFrame() {
                firstFrame = true
                buffering = false
            }

            override fun onPlayerError(error: PlaybackException) {
                failed = true
            }
        }
        current.addListener(listener)
        onDispose { current.removeListener(listener) }
    }
    val videoLauncher = rememberFullscreenVideoLauncher(
        onDirectVideo = {
            onActivate(playbackKey)
            val created = startPlayer(context, video.url) {
                failed = true
            }
            players.put(playbackKey, created)
            player = created
            startAttempt += 1
            onFullscreen(playbackKey, created)
        },
    )
    Column(modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp)) {
        if (failed) {
            Text("לא ניתן להפעיל", style = MaterialTheme.typography.bodyLarge)
            TextButton(onClick = {
                failed = false
                firstFrame = false
                player?.release()
                players.release(playbackKey)
                player = null
                videoLauncher.launch(video.url, knownVideoCard = true)
            }) {
                Text("נסה שוב")
            }
            TextButton(onClick = { openChatLink(context, video.pageUrl.ifBlank { video.url }) }) {
                Text("פתח בקישור המקורי")
            }
        } else if (player == null) {
            val startPlay: () -> Unit = {
                // V1-1/V1-2: a direct-video tap opens fullscreen at once
                // through the shared helper decision, never inline.
                videoLauncher.launch(video.url, knownVideoCard = true)
            }
            MediaWithSaveMenu(
                onClick = startPlay,
                onSave = onSave,
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
                    .clip(MaterialTheme.shapes.medium)
                    .background(Color.Black),
            ) {
            Box(
                Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                if (video.thumbUrl.isNotBlank() && !thumbFailed) {
                    AsyncImage(
                        model = video.thumbUrl,
                        contentDescription = video.name.ifBlank { "סרטון" },
                        contentScale = ContentScale.Crop,
                        alignment = Alignment.Center,
                        modifier = Modifier.fillMaxSize(),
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
            }
        } else {
            // Playing only in fullscreen (V1-1): the card shows a black
            // placeholder behind the fullscreen dialog, never an inline
            // player. Closing fullscreen releases the player (above).
            Box(
                Modifier
                    .fillMaxWidth()
                    .animateContentSize()
                    .aspectRatio(frameRatio)
                    .clip(MaterialTheme.shapes.medium)
                    .clipToBounds()
                    .background(Color.Black),
                contentAlignment = Alignment.Center,
            ) {
                if (buffering && !firstFrame) {
                    CircularProgressIndicator(color = Color.White)
                }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(
                onClick = {
                    val current = player
                    if (current != null) {
                        onFullscreen(playbackKey, current)
                    } else if (!failed) {
                        videoLauncher.launch(video.url, knownVideoCard = true)
                    }
                },
                enabled = !failed,
            ) {
                Icon(Icons.Filled.Fullscreen, contentDescription = "מסך מלא")
            }
            // Share the video file (1.1.2).
            VideoShareButton(url = video.url)
            IconButton(
                onClick = {
                    scope.launch {
                        Toast.makeText(context, "מוריד…", Toast.LENGTH_SHORT).show()
                        val ok = VideoDownloader.download(context, video.url)
                        Toast.makeText(
                            context,
                            if (ok) "הסרטון נשמר בסרטים › בוט בקלות" else "לא ניתן להוריד את הסרטון",
                            Toast.LENGTH_LONG,
                        ).show()
                    }
                },
            ) {
                Icon(Icons.Filled.Download, contentDescription = "הורדה")
            }
        }
    }
    videoLauncher.Content()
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