package com.galmerom.karmielnow.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL

class WebhookClient {
    suspend fun post(hook: Webhook, kind: String, reqId: String): Boolean = withContext(Dispatchers.IO) {
        if (hook.url.isBlank()) return@withContext false
        runCatching {
            val conn = (URL(hook.url).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 10_000
                readTimeout = 10_000
                doOutput = true
                setRequestProperty("Content-Type", "application/json")
                if (hook.headerName.isNotBlank() && hook.headerValue.isNotBlank()) {
                    setRequestProperty(hook.headerName, hook.headerValue)
                }
            }
            val body = """{"kind":${jsonString(kind)},"req_id":${jsonString(reqId)}}"""
            conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            val code = conn.responseCode
            conn.disconnect()
            code in 200..299
        }.getOrDefault(false)
    }
}

private fun jsonString(value: String): String =
    buildString {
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
