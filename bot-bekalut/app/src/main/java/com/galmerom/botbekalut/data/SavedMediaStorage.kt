package com.galmerom.botbekalut.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

object SavedMediaStorage {
    private const val DIR = "saved_media"

    fun localFile(context: Context, fileName: String): File =
        File(context.filesDir, "$DIR/$fileName")

    fun deleteLocal(context: Context, fileName: String?) {
        if (fileName.isNullOrBlank()) return
        runCatching { localFile(context, fileName).delete() }
    }

    suspend fun download(context: Context, url: String, fileName: String): Boolean = withContext(Dispatchers.IO) {
        if (url.isBlank() || fileName.isBlank()) return@withContext false
        val target = localFile(context, fileName)
        target.parentFile?.mkdirs()
        val connection = (URL(url).openConnection() as HttpURLConnection).apply {
            instanceFollowRedirects = true
            connectTimeout = 20_000
            readTimeout = 120_000
        }
        try {
            connection.connect()
            if (connection.responseCode !in 200..299) return@withContext false
            connection.inputStream.use { input ->
                target.outputStream().use { output -> input.copyTo(output) }
            }
            target.length() > 0L
        } catch (_: Exception) {
            false
        } finally {
            connection.disconnect()
        }
    }
}