package com.galmerom.botbekalut.ui

import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.widget.Toast
import androidx.core.content.FileProvider
import coil.imageLoader
import coil.memory.MemoryCache
import com.galmerom.botbekalut.domain.MomMedia
import com.galmerom.botbekalut.domain.PostCopyPlan
import com.galmerom.botbekalut.domain.postMediaFileExtension
import com.galmerom.botbekalut.domain.postMediaLinkUrl
import com.galmerom.botbekalut.domain.postMediaMimeType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/**
 * Android side of «העתק תמונה» / «העתק פוסט» (1.0.22). Media files are
 * written to `cacheDir/shared/` (the only directory `res/xml/file_paths.xml`
 * exposes) and handed out as `content://` URIs through the FileProvider
 * declared in the manifest with authority `${applicationId}.fileprovider`.
 */

private fun sharedDir(context: Context): File =
    File(context.cacheDir, "shared").apply { mkdirs() }

private fun sharedFile(context: Context, media: MomMedia): File {
    val digest = MessageDigest.getInstance("SHA-256")
        .digest("${media.type}\n${media.url}".toByteArray())
        .joinToString("") { "%02x".format(it) }
        .take(24)
    return File(sharedDir(context), "post_$digest${postMediaFileExtension(media)}")
}

private fun sharedUri(context: Context, file: File): Uri =
    FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)

private fun downloadTo(url: String, target: File): Boolean {
    val connection = (URL(url).openConnection() as HttpURLConnection).apply {
        instanceFollowRedirects = true
        connectTimeout = 20_000
        readTimeout = 120_000
    }
    return try {
        connection.connect()
        if (connection.responseCode !in 200..299) return false
        val temp = File(target.parentFile, target.name + ".part")
        connection.inputStream.use { input ->
            temp.outputStream().use { output -> input.copyTo(output) }
        }
        if (temp.length() <= 0L) {
            temp.delete()
            false
        } else {
            if (target.exists()) target.delete()
            temp.renameTo(target) || run {
                temp.copyTo(target, overwrite = true)
                temp.delete()
                target.length() > 0L
            }
        }
    } catch (_: Exception) {
        false
    } finally {
        connection.disconnect()
    }
}

/** Image bytes from Coil's memory cache when present, else a download. */
private fun imageFile(context: Context, media: MomMedia): File? {
    val target = sharedFile(context, media)
    if (target.isFile && target.length() > 0L) return target
    val bitmap = runCatching {
        context.imageLoader.memoryCache?.get(MemoryCache.Key(media.url))?.bitmap
    }.getOrNull()
    if (bitmap != null) {
        val wrote = runCatching {
            target.outputStream().use { output ->
                if (target.name.endsWith(".png")) {
                    bitmap.compress(Bitmap.CompressFormat.PNG, 100, output)
                } else {
                    bitmap.compress(Bitmap.CompressFormat.JPEG, 95, output)
                }
            }
        }.getOrDefault(false)
        if (wrote && target.length() > 0L) return target
        target.delete()
    }
    return target.takeIf { downloadTo(media.url, it) }
}

private fun mediaFile(context: Context, media: MomMedia): File? =
    if (media.type == "image") {
        imageFile(context, media)
    } else {
        val target = sharedFile(context, media)
        if (target.isFile && target.length() > 0L) {
            target
        } else {
            target.takeIf { downloadTo(media.url, it) }
        }
    }

/** «העתק תמונה»: copy the image file itself to the clipboard. */
fun copyImageToClipboard(context: Context, url: String, scope: CoroutineScope) {
    scope.launch {
        val uri = withContext(Dispatchers.IO) {
            runCatching {
                imageFile(context, MomMedia(type = "image", url = url))
                    ?.let { sharedUri(context, it) }
            }.getOrNull()
        }
        if (uri == null) {
            Toast.makeText(context, "לא ניתן להעתיק את התמונה", Toast.LENGTH_SHORT).show()
            return@launch
        }
        val clipboard = context.getSystemService(ClipboardManager::class.java)
        if (clipboard == null) {
            Toast.makeText(context, "לא ניתן להעתיק את התמונה", Toast.LENGTH_SHORT).show()
            return@launch
        }
        clipboard.setPrimaryClip(ClipData.newUri(context.contentResolver, "image", uri))
        Toast.makeText(context, "התמונה הועתקה", Toast.LENGTH_SHORT).show()
    }
}

/**
 * Tap: copy the whole post (text first, then one `content://` item per
 * image/video). Long press ([share] = true): «שתף את כל הפוסט» through the
 * system chooser. Media that fails to download falls back to its link in
 * the text, so the post still carries it.
 */
fun copyOrSharePost(
    context: Context,
    plan: PostCopyPlan,
    scope: CoroutineScope,
    share: Boolean,
) {
    scope.launch {
        val needsVideoDownload = plan.fileMedia.any { media ->
            media.type == "video" &&
                !sharedFile(context, media).let { it.isFile && it.length() > 0L }
        }
        if (needsVideoDownload) {
            Toast.makeText(context, "מכין וידאו…", Toast.LENGTH_SHORT).show()
        }
        val prepared = withContext(Dispatchers.IO) {
            plan.fileMedia.map { media ->
                media to runCatching { mediaFile(context, media) }.getOrNull()
            }
        }
        val uris = mutableListOf<Uri>()
        val mimeTypes = mutableListOf<String>()
        var text = plan.text
        prepared.forEach { (media, file) ->
            val uri = file?.let { runCatching { sharedUri(context, it) }.getOrNull() }
            if (uri != null) {
                uris += uri
                mimeTypes += postMediaMimeType(media)
            } else {
                val link = postMediaLinkUrl(media)
                if (link.isNotBlank() && link !in text) {
                    text = listOf(text, link).filter { it.isNotBlank() }
                        .joinToString("\n")
                }
            }
        }
        if (share) {
            sharePost(context, text, uris, mimeTypes)
        } else {
            copyPostClip(context, text, uris, mimeTypes)
            Toast.makeText(context, "הפוסט הועתק", Toast.LENGTH_SHORT).show()
        }
    }
}

private fun postClipData(text: String, uris: List<Uri>, mimeTypes: List<String>): ClipData {
    val description = ClipDescription(
        "post",
        (listOf("text/plain") + mimeTypes).distinct().toTypedArray(),
    )
    val clip = ClipData(description, ClipData.Item(text))
    uris.forEach { uri -> clip.addItem(ClipData.Item(uri)) }
    return clip
}

private fun copyPostClip(
    context: Context,
    text: String,
    uris: List<Uri>,
    mimeTypes: List<String>,
) {
    val clipboard = context.getSystemService(ClipboardManager::class.java) ?: return
    clipboard.setPrimaryClip(postClipData(text, uris, mimeTypes))
}

private fun sharePost(
    context: Context,
    text: String,
    uris: List<Uri>,
    mimeTypes: List<String>,
) {
    val intent = when {
        uris.isEmpty() -> Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
        }
        uris.size == 1 -> Intent(Intent.ACTION_SEND).apply {
            type = mimeTypes.single()
            putExtra(Intent.EXTRA_TEXT, text)
            putExtra(Intent.EXTRA_STREAM, uris.single())
        }
        else -> Intent(Intent.ACTION_SEND_MULTIPLE).apply {
            type = when {
                mimeTypes.all { it.startsWith("image/") } -> "image/*"
                mimeTypes.all { it.startsWith("video/") } -> "video/*"
                else -> "*/*"
            }
            putExtra(Intent.EXTRA_TEXT, text)
            putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(uris))
        }
    }
    if (uris.isNotEmpty()) {
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        // Carrying the URIs in the intent ClipData grants read access to all
        // of them, including the EXTRA_STREAM items of ACTION_SEND_MULTIPLE.
        intent.clipData = postClipData(text, uris, mimeTypes)
    }
    runCatching {
        context.startActivity(Intent.createChooser(intent, "שתף את כל הפוסט"))
    }
}
