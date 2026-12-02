package com.galmerom.voicenotebook.data

import android.app.PendingIntent
import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.util.Log
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.Scope
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

const val DRIVE_FOLDER_NAME = "פנקס רעיונות קולי"
private const val AUDIO_FOLDER_NAME = "audio"
private const val IDEAS_FILE_NAME = "ideas.json"
private const val DRIVE_FILE_SCOPE = "https://www.googleapis.com/auth/drive.file"
private const val FOLDER_MIME = "application/vnd.google-apps.folder"

sealed interface DriveAuth {
    data class Ready(val token: String) : DriveAuth
    data class Resolution(val pending: PendingIntent) : DriveAuth
    data class Failed(val message: String) : DriveAuth
}

enum class BackupOutcome {
    Success,
    Skipped,
    NeedsUser,
    Retry,
}

class DriveBackup(
    private val context: Context,
    private val repository: NotebookRepository,
    private val settings: SettingsStore,
) {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val gate = Mutex()

    suspend fun authorize(): DriveAuth {
        return try {
            val request = AuthorizationRequest.builder()
                .setRequestedScopes(listOf(Scope(DRIVE_FILE_SCOPE)))
                .build()
            val result = Identity.getAuthorizationClient(context).authorize(request).await()
            val token = result.accessToken
            val pending = result.pendingIntent
            if (!token.isNullOrBlank()) {
                DriveAuth.Ready(token)
            } else if (result.hasResolution() && pending != null) {
                DriveAuth.Resolution(pending)
            } else {
                DriveAuth.Failed("לא התקבל אישור מ-Google Drive")
            }
        } catch (error: Exception) {
            Log.w(TAG, "drive authorize failed: ${error.javaClass.simpleName}")
            DriveAuth.Failed("החיבור ל-Google Drive נכשל")
        }
    }

    suspend fun backup(): BackupOutcome = gate.withLock {
        withContext(Dispatchers.IO) {
        if (!online()) return@withContext BackupOutcome.Retry
        when (val auth = authorize()) {
            is DriveAuth.Failed -> {
                settings.setError(auth.message)
                BackupOutcome.Retry
            }
            is DriveAuth.Resolution -> {
                if (!settings.current().driveConnected) {
                    BackupOutcome.Skipped
                } else {
                    settings.setError("צריך להתחבר מחדש ל-Google Drive")
                    BackupOutcome.NeedsUser
                }
            }
            is DriveAuth.Ready -> upload(auth.token)
        }
        }
    }

    suspend fun restore(): String = gate.withLock {
        withContext(Dispatchers.IO) {
        if (!online()) return@withContext "אין חיבור לרשת"
        val token = when (val auth = authorize()) {
            is DriveAuth.Ready -> auth.token
            is DriveAuth.Resolution -> return@withContext "צריך להתחבר ל-Google Drive"
            is DriveAuth.Failed -> return@withContext auth.message
        }
        try {
            val folderId = findChild(token, "root", DRIVE_FOLDER_NAME, folder = true)
                ?: return@withContext "לא נמצא גיבוי"
            val audioId = findChild(token, folderId, AUDIO_FOLDER_NAME, folder = true)
            val ideasId = findChild(token, folderId, IDEAS_FILE_NAME, folder = false)
                ?: return@withContext "לא נמצא גיבוי"
            val bytes = download(token, ideasId)
            val document = json.decodeFromString<BackupDocument>(bytes.toString(Charsets.UTF_8))
            repository.mergeBackup(document)
            settings.setDriveIds(folderId, audioId.orEmpty(), ideasId)
            var missing = 0
            for (idea in document.ideas) {
                for (clip in idea.clips) {
                    val local = AudioFiles.file(context, clip.fileName)
                    if (local.isFile && local.length() > 0L) continue
                    val remoteId = clip.driveFileId
                        ?: audioId?.let { findChild(token, it, clip.fileName, folder = false) }
                    if (remoteId == null) {
                        missing += 1
                        continue
                    }
                    val audio = download(token, remoteId)
                    local.parentFile?.mkdirs()
                    local.writeBytes(audio)
                    repository.setClipDriveId(clip.id, remoteId)
                }
            }
            if (missing == 0) "השחזור הושלם" else "השחזור הושלם, חלק מההקלטות לא ירדו"
        } catch (error: DriveNeedsUser) {
            settings.setError("צריך להתחבר מחדש ל-Google Drive")
            "צריך להתחבר מחדש ל-Google Drive"
        } catch (error: Exception) {
            Log.w(TAG, "drive restore failed: ${error.javaClass.simpleName}")
            "השחזור נכשל"
        }
        }
    }

    private suspend fun upload(token: String): BackupOutcome {
        return try {
            val snap = settings.current()
            val folderId = ensureFolder(token, snap.folderId, DRIVE_FOLDER_NAME, "root")
            val audioId = ensureFolder(token, snap.audioFolderId, AUDIO_FOLDER_NAME, folderId)
            settings.setDriveIds(folderId, audioId, snap.ideasFileId)
            for (clip in repository.allClips()) {
                if (!clip.driveFileId.isNullOrBlank()) continue
                val file = AudioFiles.file(context, clip.fileName)
                if (!file.isFile) continue
                val existing = findChild(token, audioId, clip.fileName, folder = false)
                val id = existing ?: uploadNew(
                    token = token,
                    parentId = audioId,
                    name = clip.fileName,
                    bytes = file.readBytes(),
                    mime = "audio/mp4",
                )
                repository.setClipDriveId(clip.id, id)
            }
            val payload = json.encodeToString(repository.exportDocument()).toByteArray(Charsets.UTF_8)
            val hash = AudioFiles.md5(payload)
            val latest = settings.current()
            val ideasId = latest.ideasFileId ?: findChild(token, folderId, IDEAS_FILE_NAME, folder = false)
            val storedId = if (ideasId == null) {
                uploadNew(token, folderId, IDEAS_FILE_NAME, payload, "application/json")
            } else {
                if (hash != latest.ideasHash) {
                    updateFile(token, ideasId, IDEAS_FILE_NAME, payload, "application/json")
                }
                ideasId
            }
            settings.setDriveIds(folderId, audioId, storedId)
            settings.setBackupSuccess(System.currentTimeMillis(), hash)
            BackupOutcome.Success
        } catch (error: DriveNeedsUser) {
            settings.setError("צריך להתחבר מחדש ל-Google Drive")
            BackupOutcome.NeedsUser
        } catch (error: Exception) {
            Log.w(TAG, "drive backup failed: ${error.javaClass.simpleName}")
            settings.setError("הגיבוי לא הושלם. ננסה שוב.")
            BackupOutcome.Retry
        }
    }

    private fun ensureFolder(token: String, knownId: String?, name: String, parent: String): String {
        if (!knownId.isNullOrBlank() && exists(token, knownId)) return knownId
        return findChild(token, parent, name, folder = true) ?: createFolder(token, name, parent)
    }

    private fun exists(token: String, id: String): Boolean {
        val reply = http("GET", "https://www.googleapis.com/drive/v3/files/$id?fields=id", token)
        return reply.code in 200..299
    }

    private fun findChild(token: String, parent: String, name: String, folder: Boolean): String? {
        val mime = if (folder) " and mimeType = '$FOLDER_MIME'" else " and mimeType != '$FOLDER_MIME'"
        val query = "name = '${escape(name)}' and '$parent' in parents and trashed = false$mime"
        val url = "https://www.googleapis.com/drive/v3/files?q=${urlEncode(query)}&fields=files(id,name)&spaces=drive&pageSize=5"
        val reply = http("GET", url, token)
        if (reply.code == 401 || reply.code == 403) throw DriveNeedsUser()
        if (reply.code !in 200..299) throw IllegalStateException("drive list ${reply.code}")
        val parsed = json.decodeFromString<DriveList>(reply.body.toString(Charsets.UTF_8))
        return parsed.files.firstOrNull()?.id
    }

    private fun createFolder(token: String, name: String, parent: String): String {
        val body = """{"name":${jsonString(name)},"mimeType":"$FOLDER_MIME","parents":[${jsonString(parent)}]}"""
            .toByteArray(Charsets.UTF_8)
        val reply = http(
            "POST",
            "https://www.googleapis.com/drive/v3/files?fields=id",
            token,
            body,
            "application/json; charset=UTF-8",
        )
        return readId(reply)
    }

    private fun uploadNew(token: String, parentId: String, name: String, bytes: ByteArray, mime: String): String {
        val meta = """{"name":${jsonString(name)},"parents":[${jsonString(parentId)}]}"""
        val (contentType, body) = multipart(meta, bytes, mime)
        val reply = http(
            "POST",
            "https://www.googleapis.com/upload/drive/v3/files?uploadType=multipart&fields=id",
            token,
            body,
            contentType,
        )
        return readId(reply)
    }

    private fun updateFile(token: String, fileId: String, name: String, bytes: ByteArray, mime: String) {
        val meta = """{"name":${jsonString(name)}}"""
        val (contentType, body) = multipart(meta, bytes, mime)
        val reply = http(
            "PATCH",
            "https://www.googleapis.com/upload/drive/v3/files/$fileId?uploadType=multipart&fields=id",
            token,
            body,
            contentType,
        )
        readId(reply)
    }

    private fun download(token: String, fileId: String): ByteArray {
        val reply = http("GET", "https://www.googleapis.com/drive/v3/files/$fileId?alt=media", token)
        if (reply.code == 401 || reply.code == 403) throw DriveNeedsUser()
        if (reply.code !in 200..299) throw IllegalStateException("drive download ${reply.code}")
        return reply.body
    }

    private fun readId(reply: HttpReply): String {
        if (reply.code == 401 || reply.code == 403) throw DriveNeedsUser()
        if (reply.code !in 200..299) throw IllegalStateException("drive write ${reply.code}")
        return json.decodeFromString<DriveId>(reply.body.toString(Charsets.UTF_8)).id
    }

    private fun http(
        method: String,
        url: String,
        token: String,
        body: ByteArray? = null,
        contentType: String? = null,
    ): HttpReply {
        val connection = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = 20_000
            readTimeout = 120_000
            setRequestProperty("Authorization", "Bearer $token")
            if (contentType != null) setRequestProperty("Content-Type", contentType)
            doInput = true
            if (body != null) {
                doOutput = true
                outputStream.use { it.write(body) }
            }
        }
        return try {
            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val bytes = stream?.use { it.readBytes() } ?: ByteArray(0)
            HttpReply(code, bytes)
        } finally {
            connection.disconnect()
        }
    }

    private fun online(): Boolean {
        val manager = context.getSystemService(ConnectivityManager::class.java) ?: return false
        val network = manager.activeNetwork ?: return false
        val capabilities = manager.getNetworkCapabilities(network) ?: return false
        return capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    private fun multipart(meta: String, media: ByteArray, mime: String): Pair<String, ByteArray> {
        val boundary = "vn${java.util.UUID.randomUUID().toString().replace("-", "")}"
        val header = (
            "--$boundary\r\n" +
                "Content-Type: application/json; charset=UTF-8\r\n\r\n" +
                meta +
                "\r\n--$boundary\r\n" +
                "Content-Type: $mime\r\n\r\n"
            ).toByteArray(Charsets.UTF_8)
        val footer = "\r\n--$boundary--\r\n".toByteArray(Charsets.UTF_8)
        val body = ByteArray(header.size + media.size + footer.size)
        header.copyInto(body)
        media.copyInto(body, header.size)
        footer.copyInto(body, header.size + media.size)
        return "multipart/related; boundary=$boundary" to body
    }

    private fun escape(name: String): String = name.replace("\\", "\\\\").replace("'", "\\'")

    private fun urlEncode(value: String): String = URLEncoder.encode(value, Charsets.UTF_8.name())

    private fun jsonString(value: String): String = buildString {
        append('"')
        value.forEach { ch ->
            when (ch) {
                '\\' -> append("\\\\")
                '"' -> append("\\\"")
                '\n' -> append("\\n")
                else -> append(ch)
            }
        }
        append('"')
    }

    private data class HttpReply(val code: Int, val body: ByteArray)

    private class DriveNeedsUser : RuntimeException()

    @Serializable
    private data class DriveList(val files: List<DriveItem> = emptyList())

    @Serializable
    private data class DriveItem(val id: String, val name: String = "")

    @Serializable
    private data class DriveId(val id: String)

    private companion object {
        const val TAG = "VoiceNotebook"
    }
}
