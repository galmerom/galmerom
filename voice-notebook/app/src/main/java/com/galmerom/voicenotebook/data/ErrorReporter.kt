package com.galmerom.voicenotebook.data

import android.content.Context
import android.content.pm.ApplicationInfo
import android.util.Log
import com.galmerom.voicenotebook.domain.TranscriptionFailure
import com.galmerom.voicenotebook.domain.VnPayloads
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.firestore.firestore

class ErrorReporter(private val context: Context) {
    fun report(
        failure: TranscriptionFailure,
        error: Throwable?,
        audioBytes: Long,
        audioMs: Long,
        hebrewReason: String,
    ) {
        val chain = if (error == null) {
            "none"
        } else {
            generateSequence(error) { it.cause }.take(6).joinToString(" | ") {
                "${it.javaClass.simpleName}: ${it.message.orEmpty()}"
            }
        }
        val debuggable = (context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0
        val built = VnPayloads.errorFields(
            timestampMillis = System.currentTimeMillis(),
            appVersion = com.galmerom.voicenotebook.BuildConfig.VERSION_NAME,
            exceptionClass = error?.javaClass?.simpleName ?: "none",
            message = error?.message ?: "none",
            causeChain = chain,
            modelName = "gemini-3.8-flash",
            appCheckStatus = when {
                failure == TranscriptionFailure.APP_CHECK -> "denied"
                debuggable -> "debug-provider"
                else -> "play-integrity"
            },
            audioBytes = audioBytes,
            audioMs = audioMs,
            hebrewReason = hebrewReason,
        )
        val fields = linkedMapOf<String, Any>()
        built.forEach { (key, value) ->
            fields[key] = if (key == "timestamp" && value is Long) timestampOf(value) else value
        }
        try {
            Firebase.firestore.collection(COLLECTION).add(fields)
                .addOnFailureListener { failure ->
                    Log.w(TAG, "vn_errors write failed: ${publicError(failure)}")
                }
        } catch (error: Exception) {
            Log.w(TAG, "vn_errors write failed: ${publicError(error)}")
        }
    }

    private fun timestampOf(millis: Long): Timestamp {
        val seconds = millis / 1000
        val nanos = ((millis % 1000) * 1_000_000).toInt()
        return Timestamp(seconds, nanos)
    }

    private fun publicError(error: Exception): String {
        val text = "${error.javaClass.simpleName}: ${error.message.orEmpty()}"
        return text.replace(TOKEN_LIKE, "[redacted]").take(400)
    }

    private companion object {
        const val TAG = "VoiceNotebook"
        const val COLLECTION = "vn_errors"
        val TOKEN_LIKE = Regex("[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}")
    }
}
