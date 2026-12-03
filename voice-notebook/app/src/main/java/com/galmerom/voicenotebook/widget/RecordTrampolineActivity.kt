package com.galmerom.voicenotebook.widget

import android.app.Activity
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import androidx.core.content.ContextCompat
import com.galmerom.voicenotebook.domain.RecordingToggle
import com.galmerom.voicenotebook.record.RecordingService
import java.lang.ref.WeakReference

/**
 * A widget broadcast can start a microphone foreground service, but Android 14+
 * will not deliver microphone audio unless the app is in the foreground when
 * startForeground(TYPE_MICROPHONE) runs. This activity is that foreground.
 * It stays resumed until the service has entered the foreground, then finishes.
 * The service itself publishes the widget RemoteViews after it changes state.
 */
class RecordTrampolineActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= 27) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        }
        RecordingService.trampoline = WeakReference(this)
        val action = when (RecordingToggle.next(RecordingService.active)) {
            RecordingToggle.STOP -> RecordingService.ACTION_STOP
            else -> RecordingService.ACTION_START
        }
        val requestCode = if (action == RecordingService.ACTION_STOP) REQUEST_STOP else REQUEST_START
        val service = Intent(this, RecordingService::class.java).setAction(action)
        try {
            // Distinct request codes so a STOP intent cannot overwrite START.
            // Sent while this activity is resumed, the same condition as the in-app button.
            android.app.PendingIntent.getForegroundService(
                this,
                requestCode,
                service,
                android.app.PendingIntent.FLAG_UPDATE_CURRENT or android.app.PendingIntent.FLAG_IMMUTABLE,
            ).send()
        } catch (_: Throwable) {
            try {
                ContextCompat.startForegroundService(this, service)
            } catch (again: Throwable) {
                android.util.Log.w("VoiceNotebook", "widget trampoline failed: ${again.javaClass.simpleName}")
                finish()
                return
            }
        }
        Handler(Looper.getMainLooper()).postDelayed({
            if (!isFinishing) finish()
        }, 1_500)
    }

    companion object {
        private const val REQUEST_START = 41
        private const val REQUEST_STOP = 42
    }
}
