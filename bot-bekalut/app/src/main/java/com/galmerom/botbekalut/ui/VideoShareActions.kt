package com.galmerom.botbekalut.ui

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.galmerom.botbekalut.domain.SHARED_VIDEOS_DIR
import com.galmerom.botbekalut.domain.VideoSharePlan
import com.galmerom.botbekalut.domain.localFilePathOf
import com.galmerom.botbekalut.domain.videoSharePlan
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/**
 * Video share (1.1.2). A direct video file is downloaded once into
 * `cacheDir/shared_videos/` (reused on the next share) and shared as the
 * video file through the existing FileProvider
 * (`${applicationId}.fileprovider`, `cache-path shared_videos/`).
 * A YouTube link — and any other video page that is not a file — is shared
 * as its URL in `text/plain`.
 */

private fun sharedVideosDir(context: Context): File =
    File(context.cacheDir, SHARED_VIDEOS_DIR).apply { mkdirs() }

/** Returns the cached video file for [plan], downloading it if needed. */
private fun prepareSharedVideoFile(context: Context, plan: VideoSharePlan.FileShare): File? {
    val target = File(sharedVideosDir(context), plan.cacheFileName)
    if (target.isFile && target.length() > 0L) return target
    val temp = File(target.parentFile, target.name + ".part")
    return try {
        val localPath = localFilePathOf(plan.url)
        val copied = when {
            localPath != null -> File(localPath).inputStream().use { input ->
                temp.outputStream().use { output -> input.copyTo(output) }
                true
            }
            plan.url.startsWith("content:") ->
                context.contentResolver.openInputStream(Uri.parse(plan.url))?.use { input ->
                    temp.outputStream().use { output -> input.copyTo(output) }
                    true
                } == true
            else -> {
                val connection = (URL(plan.url).openConnection() as HttpURLConnection).apply {
                    instanceFollowRedirects = true
                    connectTimeout = 20_000
                    readTimeout = 120_000
                }
                try {
                    connection.connect()
                    if (connection.responseCode !in 200..299) {
                        false
                    } else {
                        connection.inputStream.use { input ->
                            temp.outputStream().use { output -> input.copyTo(output) }
                        }
                        true
                    }
                } finally {
                    connection.disconnect()
                }
            }
        }
        if (copied && temp.length() > 0L && temp.renameTo(target)) target else null
    } catch (_: Exception) {
        null
    } finally {
        if (temp.exists()) runCatching { temp.delete() }
    }
}

private fun launchShare(context: Context, intent: Intent) {
    runCatching {
        context.startActivity(
            Intent.createChooser(intent, "שיתוף סרטון").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }.onFailure {
        Toast.makeText(context, "לא ניתן לשתף את הסרטון", Toast.LENGTH_SHORT).show()
    }
}

private fun shareVideoLink(context: Context, url: String) {
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, url)
    }
    launchShare(context, intent)
}

private fun shareVideoFile(context: Context, file: File, mimeType: String) {
    val uri = runCatching {
        FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    }.getOrNull()
    if (uri == null) {
        Toast.makeText(context, "לא ניתן לשתף את הסרטון", Toast.LENGTH_SHORT).show()
        return
    }
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = mimeType
        putExtra(Intent.EXTRA_STREAM, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        clipData = ClipData.newUri(context.contentResolver, file.name, uri)
    }
    launchShare(context, intent)
}

/**
 * Shares [url]. [onLoading] reports true while a video file is being
 * fetched (not when it is already cached) so the button can show a spinner.
 */
fun shareVideo(
    context: Context,
    url: String,
    scope: CoroutineScope,
    onLoading: (Boolean) -> Unit = {},
) {
    when (val plan = videoSharePlan(url)) {
        VideoSharePlan.None ->
            Toast.makeText(context, "לא ניתן לשתף את הסרטון", Toast.LENGTH_SHORT).show()
        is VideoSharePlan.LinkShare -> shareVideoLink(context, plan.url)
        is VideoSharePlan.FileShare -> {
            val cached = File(File(context.cacheDir, SHARED_VIDEOS_DIR), plan.cacheFileName)
            val alreadyCached = cached.isFile && cached.length() > 0L
            if (!alreadyCached) {
                onLoading(true)
                Toast.makeText(context, "מכין את הסרטון לשיתוף…", Toast.LENGTH_SHORT).show()
            }
            scope.launch {
                val file = withContext(Dispatchers.IO) {
                    runCatching { prepareSharedVideoFile(context, plan) }.getOrNull()
                }
                onLoading(false)
                if (file == null) {
                    Toast.makeText(context, "לא ניתן לשתף את הסרטון", Toast.LENGTH_LONG).show()
                } else {
                    shareVideoFile(context, file, plan.mimeType)
                }
            }
        }
    }
}

/**
 * Share icon button for a video (inline card, preview card, saved card and
 * fullscreen players). Shows a small spinner while the video file is being
 * fetched for sharing.
 */
@Composable
fun VideoShareButton(
    url: String,
    modifier: Modifier = Modifier,
    tint: Color = Color.Unspecified,
    overlay: Boolean = false,
) {
    if (url.isBlank()) return
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var loading by remember(url) { mutableStateOf(false) }
    val buttonModifier = if (overlay) {
        modifier
            .size(40.dp)
            .background(Color.Black.copy(alpha = 0.45f), CircleShape)
    } else {
        modifier
    }
    IconButton(
        onClick = {
            if (!loading) {
                shareVideo(context, url, scope) { loading = it }
            }
        },
        modifier = buttonModifier,
    ) {
        if (loading) {
            CircularProgressIndicator(
                modifier = Modifier.size(20.dp),
                strokeWidth = 2.dp,
                color = if (overlay) Color.White else tint.takeOrDefault(),
            )
        } else {
            Icon(
                Icons.Filled.Share,
                contentDescription = "שיתוף סרטון",
                tint = if (overlay) Color.White else tint,
            )
        }
    }
}

@Composable
private fun Color.takeOrDefault(): Color =
    if (this == Color.Unspecified) androidx.compose.material3.LocalContentColor.current else this

/** Small overlay share button placed on a video preview card. */
@Composable
fun VideoShareOverlayButton(url: String, modifier: Modifier = Modifier) {
    Box(modifier, contentAlignment = Alignment.Center) {
        VideoShareButton(url = url, overlay = true)
    }
}
