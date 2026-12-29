package com.galmerom.botbekalut.data

import android.content.ContentValues
import android.content.Context
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import com.galmerom.botbekalut.domain.ChatVideo
import com.galmerom.botbekalut.domain.VIDEO_DOWNLOAD_FOLDER
import com.galmerom.botbekalut.domain.displayName
import com.galmerom.botbekalut.domain.isDirectVideo
import com.galmerom.botbekalut.domain.videoDownloadMimeType
import com.galmerom.botbekalut.domain.videoDownloadRelativePath
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/**
 * Saves a direct video file to the device gallery/Movies (1.1.2 fix).
 *
 * Before 1.1.2 this inserted `RELATIVE_PATH = "Movies/בוט בקלות"` into
 * the Downloads collection (the Downloads collection); on Android 10+ the Downloads
 * collection only accepts paths under `Download/`, so the insert threw
 * `IllegalArgumentException` and every download failed. The video is now
 * inserted into [MediaStore.Video.Media.EXTERNAL_CONTENT_URI] with
 * `RELATIVE_PATH = Movies/בוט בקלות` (a path the video collection accepts).
 * If that insert still fails, the file falls back to the app's own Movies
 * folder on external storage (no permission needed). No extra permission.
 * Drive downloads are not supported here.
 */
object VideoDownloader {
    suspend fun download(context: Context, url: String): Boolean = withContext(Dispatchers.IO) {
        if (!isDirectVideo(url)) return@withContext false
        val name = displayName(ChatVideo(url = url)).replace(Regex("""[\\/:*?"<>|]"""), "_")
        val connection = runCatching {
            (URL(url).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = true
                connectTimeout = 20_000
                readTimeout = 60_000
            }
        }.getOrNull() ?: return@withContext false
        try {
            connection.connect()
            if (connection.responseCode !in 200..299) return@withContext false
            // Download to a temp file first, so a failed MediaStore write can
            // still be retried into the fallback folder from the full file.
            val temp = File.createTempFile("video_download", ".part", context.cacheDir)
            try {
                connection.inputStream.use { input ->
                    temp.outputStream().use { output -> input.copyTo(output) }
                }
                if (temp.length() <= 0L) return@withContext false
                if (Build.VERSION.SDK_INT >= 29) {
                    val saved = runCatching { saveToMediaStore(context, temp, name, url) }
                        .getOrDefault(false)
                    if (saved) return@withContext true
                }
                // Android 9 and below, or MediaStore failed: the app-specific
                // Movies folder (no permission needed).
                saveToAppMovies(context, temp, name)
            } finally {
                runCatching { temp.delete() }
            }
        } catch (_: Exception) {
            false
        } finally {
            connection.disconnect()
        }
    }

    /** Android 10+: insert into the video collection under Movies/בוט בקלות. */
    private fun saveToMediaStore(
        context: Context,
        source: File,
        name: String,
        url: String,
    ): Boolean {
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Video.Media.DISPLAY_NAME, name)
            put(MediaStore.Video.Media.MIME_TYPE, videoDownloadMimeType(url))
            put(MediaStore.Video.Media.RELATIVE_PATH, videoDownloadRelativePath())
            put(MediaStore.Video.Media.IS_PENDING, 1)
        }
        val uri = resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
            ?: return false
        val wrote = try {
            resolver.openOutputStream(uri)?.use { output ->
                source.inputStream().use { input -> input.copyTo(output) }
                output.flush()
                true
            } == true
        } catch (_: Exception) {
            false
        }
        if (!wrote) {
            runCatching { resolver.delete(uri, null, null) }
            return false
        }
        val done = ContentValues().apply { put(MediaStore.Video.Media.IS_PENDING, 0) }
        runCatching { resolver.update(uri, done, null, null) }
        return true
    }

    private fun saveToAppMovies(context: Context, source: File, name: String): Boolean {
        val dir = File(context.getExternalFilesDir(Environment.DIRECTORY_MOVIES), VIDEO_DOWNLOAD_FOLDER)
        if (!dir.exists() && !dir.mkdirs()) return false
        val file = File(dir, name)
        return try {
            source.inputStream().use { input ->
                file.outputStream().use { output -> input.copyTo(output) }
            }
            file.length() > 0L
        } catch (_: Exception) {
            runCatching { file.delete() }
            false
        }
    }
}
