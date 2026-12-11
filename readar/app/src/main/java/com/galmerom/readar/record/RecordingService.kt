package com.galmerom.readar.record

import android.Manifest
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.media.MediaRecorder
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.core.content.ContextCompat
import com.galmerom.readar.widget.WidgetStore
import com.galmerom.readar.widget.Widgets
import java.io.File
import java.util.UUID

class RecordingService : Service() {
    private var recorder: MediaRecorder? = null
    private var file: File? = null

    override fun onCreate() {
        super.onCreate()
        instance = this
    }

    override fun onBind(intent: Intent?) = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        AppNotifications.ensure(this)
        when (intent?.action) {
            ACTION_STOP -> stopAndThen { path -> openConfirm(path) }
            else -> begin()
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        if (instance === this) instance = null
        if (recorder != null) {
            runCatching { recorder?.stop() }
            runCatching { recorder?.release() }
            recorder = null
        }
        active = false
        RecordingSession.active.value = false
        super.onDestroy()
    }

    private fun begin() {
        if (active || recorder != null) return
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            active = false
            RecordingSession.active.value = false
            startInForeground(AppNotifications.micNeeded(this), microphone = false)
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return
        }
        active = true
        RecordingSession.active.value = true
        WidgetStore.setRecording(this, true)
        Widgets.push(this)
        try {
            startInForeground(AppNotifications.recording(this), microphone = true)
        } catch (_: Throwable) {
            failStart()
            return
        }
        val out = File(filesDir, "audio/${UUID.randomUUID()}.m4a").apply { parentFile?.mkdirs() }
        val media = if (Build.VERSION.SDK_INT >= 31) MediaRecorder(this) else @Suppress("DEPRECATION") MediaRecorder()
        try {
            media.setAudioSource(MediaRecorder.AudioSource.MIC)
            media.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            media.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            media.setAudioEncodingBitRate(64_000)
            media.setAudioSamplingRate(44_100)
            media.setAudioChannels(1)
            media.setOutputFile(out.absolutePath)
            media.prepare()
            media.start()
        } catch (_: Exception) {
            runCatching { media.release() }
            out.delete()
            failStart()
            return
        }
        recorder = media
        file = out
        vibrate()
        Widgets.push(this)
    }

    fun stopAndThen(done: (String?) -> Unit) {
        val rec = recorder
        val out = file
        recorder = null
        file = null
        active = false
        RecordingSession.active.value = false
        WidgetStore.setRecording(this, false)
        Widgets.push(this)
        val path = if (rec == null || out == null) {
            null
        } else {
            val stopped = runCatching {
                rec.stop()
                rec.release()
            }.isSuccess
            if (stopped && out.isFile && out.length() > 800L) out.absolutePath else {
                out.delete()
                null
            }
        }
        runCatching { stopForeground(STOP_FOREGROUND_REMOVE) }
        stopSelf()
        done(path)
    }

    private fun openConfirm(path: String?) {
        if (path == null) return
        val confirm = Intent(this, com.galmerom.readar.confirm.ConfirmActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
            putExtra(com.galmerom.readar.confirm.ConfirmActivity.EXTRA_PATH, path)
        }
        runCatching { startActivity(confirm) }
    }

    private fun failStart() {
        active = false
        RecordingSession.active.value = false
        WidgetStore.setRecording(this, false)
        Widgets.push(this)
        runCatching { stopForeground(STOP_FOREGROUND_REMOVE) }
        stopSelf()
    }

    private fun startInForeground(notification: android.app.Notification, microphone: Boolean) {
        if (Build.VERSION.SDK_INT >= 34 && microphone) {
            startForeground(AppNotifications.RECORDING_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE)
        } else {
            startForeground(AppNotifications.RECORDING_ID, notification)
        }
    }

    private fun vibrate() {
        val vibrator = if (Build.VERSION.SDK_INT >= 31) {
            getSystemService(VibratorManager::class.java)?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            getSystemService(Vibrator::class.java)
        }
        vibrator?.vibrate(VibrationEffect.createOneShot(30, VibrationEffect.DEFAULT_AMPLITUDE))
    }

    companion object {
        const val ACTION_START = "com.galmerom.readar.START"
        const val ACTION_STOP = "com.galmerom.readar.STOP"

        @Volatile
        var active: Boolean = false

        @Volatile
        private var instance: RecordingService? = null

        fun requestStop(done: (String?) -> Unit) {
            val service = instance
            if (service == null) {
                active = false
                done(null)
                return
            }
            service.stopAndThen(done)
        }

        fun start(context: Context) {
            val intent = Intent(context, RecordingService::class.java).setAction(ACTION_START)
            ContextCompat.startForegroundService(context, intent)
        }
    }
}
