package com.galmerom.readar.data

import android.util.Base64
import com.galmerom.readar.domain.CloudAnalysis
import com.galmerom.readar.domain.parseCloudAnalysis
import com.google.firebase.auth.FirebaseAuth
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject

class TranscriptionException(message: String) : Exception(message)

class GeminiGateway {
    private val client = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(90, TimeUnit.SECONDS)
        .writeTimeout(60, TimeUnit.SECONDS)
        .build()

    suspend fun transcribe(file: File): String = analyzeAudio(file).transcript

    suspend fun analyzeAudio(file: File): CloudAnalysis = withContext(Dispatchers.IO) {
        if (file.length() > MAX_BYTES) {
            throw TranscriptionException("ההקלטה ארוכה מדי לתמלול.")
        }
        val body = JSONObject()
            .put("audioBase64", Base64.encodeToString(file.readBytes(), Base64.NO_WRAP))
            .put("mimeType", "audio/mp4")
        post(body)
    }

    suspend fun analyzeText(text: String): CloudAnalysis = withContext(Dispatchers.IO) {
        post(JSONObject().put("text", text))
    }

    private suspend fun post(body: JSONObject): CloudAnalysis {
        val token = idToken()
        val request = Request.Builder()
            .url(ENDPOINT)
            .header("Authorization", "Bearer $token")
            .header("Content-Type", "application/json")
            .post(body.toString().toRequestBody(JSON))
            .build()
        val raw = try {
            client.newCall(request).execute().use { response ->
                val payload = response.body?.string().orEmpty()
                if (!response.isSuccessful) fail(response.code, payload)
                payload
            }
        } catch (error: TranscriptionException) {
            throw error
        } catch (error: IOException) {
            throw TranscriptionException(networkMessage(error))
        }
        val analysis = parseCloudAnalysis(raw)
        if (analysis.transcript.isBlank() && analysis.books is com.galmerom.readar.domain.ParseOutcome.Invalid) {
            throw TranscriptionException("התמלול חזר בלי טקסט. נסי שוב.")
        }
        return analysis
    }

    private suspend fun idToken(): String {
        val user = FirebaseAuth.getInstance().currentUser
            ?: throw TranscriptionException("צריך להתחבר לחשבון Google לפני התמלול.")
        val token = runCatching { user.getIdToken(false).await().token }.getOrElse {
            throw TranscriptionException("לא הצלחתי לאשר את הכניסה. נסי להתחבר מחדש.")
        }
        if (token.isNullOrBlank()) {
            throw TranscriptionException("לא הצלחתי לאשר את הכניסה. נסי להתחבר מחדש.")
        }
        return token
    }

    private fun fail(code: Int, body: String): Nothing {
        val detail = body.trim().replace(Regex("\\s+"), " ").take(80)
        val message = when (code) {
            401 -> "התמלול נדחה (401). צריך להתחבר מחדש לחשבון Google."
            403 -> "התמלול נחסם (403)."
            502, 503, 504 -> "שרת התמלול לא זמין ($code). נסי שוב בעוד רגע."
            else -> if (detail.isBlank()) "התמלול נכשל (HTTP $code)." else "התמלול נכשל (HTTP $code): $detail"
        }
        throw TranscriptionException(message)
    }

    private fun networkMessage(error: IOException): String {
        val detail = error.message?.take(60).orEmpty()
        return if (detail.contains("timeout", ignoreCase = true)) {
            "התמלול ארך יותר מדי ונותק. נסי שוב."
        } else {
            "אין חיבור לשרת התמלול. נסי שוב כשיחזור האינטרנט."
        }
    }

    private companion object {
        const val ENDPOINT = "https://europe-west1-readar-books.cloudfunctions.net/transcribeRecommendation"
        const val MAX_BYTES = 14_000_000
        val JSON = "application/json; charset=utf-8".toMediaType()
    }
}
