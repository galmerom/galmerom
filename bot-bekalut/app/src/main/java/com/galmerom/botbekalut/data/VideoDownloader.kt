package com.galmerom.botbekalut.data

import android.content.ContentValues
import android.content.Context
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import com.galmerom.botbekalut.domain.ChatVideo
import com.galmerom.botbekalut.domain.displayName
import com.galmerom.botbekalut.domain.isDirectVideo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/** Saves a direct video file. No extra permission. Drive downloads are not supported here. */
object VideoDownloader {
    suspend fun download(context: Context, url: String): Boolean = withContext(Dispatchers.IO) {
        if (!isDirectVideo(url)) return@withContext false
        val name = displayName(ChatVideo(url = url)).replace(Regex("""[\\/:*?"<>|]"""), "_")
        val connection = (URL(url).openConnection() as HttpURLConnection).apply {
            instanceFollowRedirects = true
            connectTimeout = 20_000
            readTimeout = 60_000
        }
        try {
            connection.connect()
            if (connection.responseCode !in 200..299) return@withContext false
            connection.inputStream.use { input ->
                if (Build.VERSION.SDK_INT >= 29) {
                    val values = ContentValues().apply {
                        put(MediaStore.Downloads.DISPLAY_NAME, name)
                        put(MediaStore.Downloads.MIME_TYPE, mimeFor(url))
                        put(MediaStore.Downloads.RELATIVE_PATH, "Movies/בוט בקלות")
                        put(MediaStore.Downloads.IS_PENDING, 1)
                    }
                    val resolver = context.contentResolver
                    val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: return@withContext false
                    val wrote = resolver.openOutputStream(uri)?.use { output -> input.copyTo(output) > 0 } == true
                    values.clear()
                    values.put(MediaStore.Downloads.IS_PENDING, if (wrote) 0 else 1)
                    resolver.update(uri, values, null, null)
                    if (!wrote) resolver.delete(uri, null, null)
                    wrote
                } else {
                    val dir = File(context.getExternalFilesDir(Environment.DIRECTORY_MOVIES), "בוט בקלות")
                    if (!dir.exists() && !dir.mkdirs()) return@withContext false
                    val file = File(dir, name)
                    file.outputStream().use { output -> input.copyTo(output) }
                    file.length() > 0L
                }
            }
        } catch (_: Exception) {
            false
        } finally {
            connection.disconnect()
        }
    }

    private fun mimeFor(url: String): String {
        val path = url.substringBefore('?').substringBefore('#').lowercase()
        return when {
            path.endsWith(".webm") -> "video/webm"
            path.endsWith(".m3u8") -> "application/vnd.apple.mpegurl"
            path.endsWith(".mov") -> "video/quicktime"
            else -> "video/mp4"
        }
    }
}
