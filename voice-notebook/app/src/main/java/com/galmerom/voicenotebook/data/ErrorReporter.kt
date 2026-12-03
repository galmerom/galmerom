package com.galmerom.voicenotebook.data

import android.content.Context
import android.content.pm.ApplicationInfo
import android.util.Log
import com.galmerom.voicenotebook.domain.TranscriptionFailure
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.firestore.firestore

class ErrorReporter(private val context: Context) {
    fun report(
        failure: TranscriptionFailure,
        error: Throwable?,
        audioBytes: Long,
        hebrewReason: String,
    ) {
        val chain = if (error == null) {
            "none"
        } else {
            generateSequence(error) { it.cause }.take(6).joinToString(" | ") {
                "${it.javaClass.simpleName}: ${it.message.orEmpty()}"
            }.take(4000)
        }
        val debuggable = (context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0
        val fields = hashMapOf<String, Any>(
            "timestamp" to Timestamp.now(),
            "app_version" to "1.0",
            "exception_class" to (error?.javaClass?.simpleName?.ifBlank { "none" } ?: "none").take(200),
            "message" to (error?.message ?: "none").take(1500),
            "cause_chain" to chain,
            "model_name" to "gemini-3.8-flash",
            "app_check_status" to when {
                failure == TranscriptionFailure.APP_CHECK -> "denied"
                debuggable -> "debug-provider"
                else -> "play-integrity"
            },
            "audio_bytes" to audioBytes.coerceIn(0L, Int.MAX_VALUE.toLong()).toInt(),
            "audio_ms" to 0,
            "hebrew_reason" to hebrewReason.take(300),
        )
        runCatching {
            Firebase.firestore.collection(COLLECTION).add(fields)
                .addOnFailureListener { Log.w(TAG, "vn_errors write failed: ${it.javaClass.simpleName}") }
        }.onFailure { Log.w(TAG, "vn_errors write failed: ${it.javaClass.simpleName}") }
    }

    private companion object {
        const val TAG = "VoiceNotebook"
        const val COLLECTION = "vn_errors"
    }
}
