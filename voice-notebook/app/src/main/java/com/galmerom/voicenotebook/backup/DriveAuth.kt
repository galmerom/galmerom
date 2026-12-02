package com.galmerom.voicenotebook.backup

import android.app.Activity
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.Scope
import kotlinx.coroutines.tasks.await

sealed interface DriveAuthOutcome {
    data class Ready(val accessToken: String, val email: String?) : DriveAuthOutcome
    data class NeedsConsent(val pendingIntent: PendingIntent) : DriveAuthOutcome
    data class Failed(val message: String) : DriveAuthOutcome
}

class DriveAuth(private val context: Context) {
    suspend fun authorize(): DriveAuthOutcome =
        try {
            val result = Identity.getAuthorizationClient(context).authorize(request()).await()
            val token = result.accessToken
            when {
                result.hasResolution() && result.pendingIntent != null ->
                    DriveAuthOutcome.NeedsConsent(result.pendingIntent!!)
                !token.isNullOrBlank() ->
                    DriveAuthOutcome.Ready(token, result.emailOrNull())
                else -> DriveAuthOutcome.Failed("לא התקבל אישור ל-Google Drive")
            }
        } catch (error: Exception) {
            if (error is kotlinx.coroutines.CancellationException) throw error
            DriveAuthOutcome.Failed(error.message ?: "ההתחברות ל-Google נכשלה")
        }

    fun tokenFromConsent(data: Intent): DriveAuthOutcome =
        try {
            val result = Identity.getAuthorizationClient(context).getAuthorizationResultFromIntent(data)
            val token = result.accessToken
            if (token.isNullOrBlank()) {
                DriveAuthOutcome.Failed("לא התקבל אישור ל-Google Drive")
            } else {
                DriveAuthOutcome.Ready(token, result.emailOrNull())
            }
        } catch (error: Exception) {
            if (error is kotlinx.coroutines.CancellationException) throw error
            DriveAuthOutcome.Failed(error.message ?: "ההתחברות ל-Google נכשלה")
        }

    private fun request(): AuthorizationRequest =
        AuthorizationRequest.builder()
            .setRequestedScopes(listOf(Scope(DRIVE_FILE_SCOPE)))
            .build()

    private fun com.google.android.gms.auth.api.identity.AuthorizationResult.emailOrNull(): String? =
        runCatching { toGoogleSignInAccount()?.email }.getOrNull()

    companion object {
        const val DRIVE_FILE_SCOPE = "https://www.googleapis.com/auth/drive.file"

        fun forActivity(activity: Activity) = DriveAuth(activity)
    }
}
