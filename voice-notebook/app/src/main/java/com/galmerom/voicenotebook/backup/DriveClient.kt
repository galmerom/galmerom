package com.galmerom.voicenotebook.backup

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.ProtocolException
import java.net.URL
import java.net.URLEncoder
import java.nio.charset.StandardCharsets

class DriveException(val code: Int, message: String) : Exception(message)

class DriveClient {
    private val json = Json { ignoreUnknownKeys = true }

    fun ensureFolder(token: String, cachedId: String?): String {
        if (!cachedId.isNullOrBlank() && fileExists(token, cachedId)) return cachedId
        return findFolder(token) ?: createFolder(token)
    }

    fun upload(
        token: String,
        existingId: String?,
        name: String,
        mimeType: String,
        parentId: String?,
        bytes: ByteArray,
    ): String {
        val metadata = buildJsonObject {
            put("name", name)
            put("mimeType", mimeType)
            if (existingId == null && parentId != null) {
                put("parents", buildJsonArray { add(kotlinx.serialization.json.JsonPrimitive(parentId)) })
            }
        }.toString()
        val boundary = "vn" + System.nanoTime().toString()
        val body = multipart(boundary, metadata, mimeType, bytes)
        val (method, url) = if (existingId == null) {
            "POST" to "https://www.googleapis.com/upload/drive/v3/files?uploadType=multipart&fields=id"
        } else {
            "PATCH" to "https://www.googleapis.com/upload/drive/v3/files/$existingId?uploadType=multipart&fields=id"
        }
        val response = execute(url, method, token, "multipart/related; boundary=$boundary", body)
        if (response.code == 404 && existingId != null) {
            return upload(token, null, name, mimeType, parentId, bytes)
        }
        if (response.code !in 200..299) throw driveError(response)
        val id = json.parseToJsonElement(response.body).jsonObject["id"]?.jsonPrimitive?.contentOrNull
        return id ?: existingId ?: throw DriveException(response.code, "Drive did not return a file id")
    }

    private fun findFolder(token: String): String? {
        val query = "name = '$FOLDER_NAME' and mimeType = 'application/vnd.google-apps.folder' and trashed = false"
        val url = "https://www.googleapis.com/drive/v3/files?spaces=drive&fields=files(id)&q=" +
            URLEncoder.encode(query, StandardCharsets.UTF_8)
        val response = execute(url, "GET", token, null, null)
        if (response.code !in 200..299) throw driveError(response)
        val files = json.parseToJsonElement(response.body).jsonObject["files"] as? JsonArray ?: return null
        return files.firstOrNull()?.jsonObject?.get("id")?.jsonPrimitive?.contentOrNull
    }

    private fun createFolder(token: String): String {
        val metadata = buildJsonObject {
            put("name", FOLDER_NAME)
            put("mimeType", "application/vnd.google-apps.folder")
        }.toString().toByteArray(StandardCharsets.UTF_8)
        val response = execute(
            "https://www.googleapis.com/drive/v3/files?fields=id",
            "POST",
            token,
            "application/json; charset=UTF-8",
            metadata,
        )
        if (response.code !in 200..299) throw driveError(response)
        return json.parseToJsonElement(response.body).jsonObject["id"]?.jsonPrimitive?.content
            ?: throw DriveException(response.code, "Drive did not return a folder id")
    }

    private fun fileExists(token: String, id: String): Boolean {
        val response = execute(
            "https://www.googleapis.com/drive/v3/files/$id?fields=id,trashed",
            "GET",
            token,
            null,
            null,
        )
        if (response.code == 404) return false
        if (response.code !in 200..299) return false
        val trashed = json.parseToJsonElement(response.body).jsonObject["trashed"]?.jsonPrimitive?.content
        return trashed != "true"
    }

    private fun execute(
        url: String,
        method: String,
        token: String,
        contentType: String?,
        body: ByteArray?,
    ): HttpResult {
        val connection = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 20_000
            readTimeout = 120_000
            instanceFollowRedirects = true
            setRequestProperty("Authorization", "Bearer $token")
            if (contentType != null) setRequestProperty("Content-Type", contentType)
        }
        if (method == "PATCH") {
            connection.doOutput = true
            try {
                connection.requestMethod = "PATCH"
            } catch (_: ProtocolException) {
                connection.requestMethod = "POST"
                connection.setRequestProperty("X-HTTP-Method-Override", "PATCH")
            }
        } else {
            connection.requestMethod = method
            if (body != null) connection.doOutput = true
        }
        if (body != null) {
            connection.outputStream.use { it.write(body) }
        }
        val code = connection.responseCode
        val stream = if (code in 200..299) connection.inputStream else connection.errorStream
        val text = stream?.bufferedReader(StandardCharsets.UTF_8)?.use { it.readText() }.orEmpty()
        connection.disconnect()
        return HttpResult(code, text)
    }

    private fun multipart(boundary: String, metadata: String, mimeType: String, bytes: ByteArray): ByteArray {
        val out = ByteArrayOutputStream()
        fun write(text: String) = out.write(text.toByteArray(StandardCharsets.UTF_8))
        write("--$boundary\r\n")
        write("Content-Type: application/json; charset=UTF-8\r\n\r\n")
        write(metadata)
        write("\r\n--$boundary\r\n")
        write("Content-Type: $mimeType\r\n\r\n")
        out.write(bytes)
        write("\r\n--$boundary--\r\n")
        return out.toByteArray()
    }

    private fun driveError(response: HttpResult): DriveException {
        val message = runCatching {
            json.parseToJsonElement(response.body).jsonObject["error"]
                ?.jsonObject?.get("message")?.jsonPrimitive?.contentOrNull
        }.getOrNull()
        return DriveException(response.code, message ?: "Drive החזיר ${response.code}")
    }

    private data class HttpResult(val code: Int, val body: String)

    companion object {
        const val FOLDER_NAME = "פנקס רעיונות"
    }
}
