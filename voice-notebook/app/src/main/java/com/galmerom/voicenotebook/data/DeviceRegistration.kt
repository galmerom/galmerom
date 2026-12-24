package com.galmerom.voicenotebook.data

import android.os.Build
import android.util.Log
import com.galmerom.voicenotebook.domain.VnPayloads
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.firestore.firestore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class DeviceRegistration(
    private val settings: SettingsStore,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    suspend fun upload(token: String, force: Boolean) {
        if (token.length !in 30..64) return
        if (!force && settings.current().deviceTokenSent) return
        val built = VnPayloads.deviceFields(
            token = token,
            appVersion = com.galmerom.voicenotebook.BuildConfig.VERSION_NAME,
            createdAtMillis = System.currentTimeMillis(),
            deviceModel = Build.MODEL,
        )
        val fields = linkedMapOf<String, Any>()
        built.forEach { (key, value) ->
            fields[key] = if (key == "created_at" && value is Long) timestampOf(value) else value
        }
        try {
            Firebase.firestore.collection(COLLECTION).document(token).set(fields)
                .addOnSuccessListener {
                    scope.launch { settings.setDeviceTokenSent(true) }
                }
                .addOnFailureListener { error ->
                    Log.w(TAG, "vn_devices write failed: ${publicError(error, token)}")
                }
        } catch (error: Exception) {
            Log.w(TAG, "vn_devices write failed: ${publicError(error, token)}")
        }
    }

    private fun timestampOf(millis: Long): Timestamp {
        val seconds = millis / 1000
        val nanos = ((millis % 1000) * 1_000_000).toInt()
        return Timestamp(seconds, nanos)
    }

    private fun publicError(error: Exception, token: String): String {
        val text = "${error.javaClass.simpleName}: ${error.message.orEmpty()}"
        return text.replace(token, "[redacted]").take(400)
    }

    private companion object {
        const val TAG = "VoiceNotebook"
        const val COLLECTION = "vn_devices"
    }
}
