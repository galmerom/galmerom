package com.galmerom.voicenotebook.record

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
import androidx.glance.appwidget.updateAll
import com.galmerom.voicenotebook.VoiceNotebookApp
import com.galmerom.voicenotebook.data.NewClip
import com.galmerom.voicenotebook.data.TranscribeOutcome
import com.galmerom.voicenotebook.domain.SilenceWatch
import com.galmerom.voicenotebook.widget.RecordWidget
import com.galmerom.voicenotebook.work.BackupScheduler
import com.galmerom.voicenotebook.work.TranscribeScheduler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class RecordingService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var recorder: MediaRecorder? = null
    private var current: NewClip? = null
    private var silenceJob: Job? = null
    private var clockJob: Job? = null

    override fun onBind(intent: Intent?) = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        android.util.Log.i("VoiceNotebook", "onStartCommand action=${intent?.action}")
        AppNotifications.ensure(this)
        when (intent?.action) {
            ACTION_STOP -> {
                if (recorder == null && !RecordingSession.state.value.active) {
                    startInForeground(AppNotifications.recording(this), microphone = false)
                    stopForeground(STOP_FOREGROUND_REMOVE)
                    stopSelf()
                } else {
                    stopRecording()
                }
            }
            else -> {
                if (RecordingSession.state.value.active || recorder != null) return START_NOT_STICKY
                if (!hasMic()) {
                    showMicNeeded()
                    return START_NOT_STICKY
                }
                startInForeground(AppNotifications.recording(this), microphone = true)
                val appendId = intent?.getStringExtra(EXTRA_IDEA_ID)
                scope.launch { beginRecording(appendId) }
            }
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        val rec = recorder
        val created = current
        recorder = null
        current = null
        silenceJob?.cancel()
        clockJob?.cancel()
        if (rec != null) {
            runCatching { rec.stop() }
            runCatching { rec.release() }
            RecordingSession.state.value = RecordingSession.Ui()
            refreshWidget()
            if (created != null) {
                val app = application as VoiceNotebookApp
                app.scope.launch {
                    app.repository.finalizeClip(created.clipId)
                    TranscribeScheduler.enqueue(app, created.ideaId, created.clipId)
                    BackupScheduler.enqueueSoon(app)
                }
            }
        }
        scope.cancel()
        super.onDestroy()
    }

    private suspend fun beginRecording(appendId: String?) {
        val app = application as VoiceNotebookApp
        val created = try {
            app.repository.createRecording(appendId)
        } catch (_: Exception) {
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return
        }
        val media = if (Build.VERSION.SDK_INT >= 31) MediaRecorder(this) else @Suppress("DEPRECATION") MediaRecorder()
        try {
            media.setAudioSource(MediaRecorder.AudioSource.MIC)
            media.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            media.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            media.setAudioEncodingBitRate(64_000)
            media.setAudioSamplingRate(44_100)
            media.setAudioChannels(1)
            media.setOutputFile(created.file.absolutePath)
            media.prepare()
            media.start()
        } catch (_: Exception) {
            runCatching { media.release() }
            app.repository.abandonFailedRecording(created)
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return
        }
        recorder = media
        current = created
        RecordingSession.state.value = RecordingSession.Ui(
            active = true,
            ideaId = created.ideaId,
            startedAt = System.currentTimeMillis(),
        )
        vibrate()
        startMonitors()
        refreshWidget()
        BackupScheduler.enqueueSoon(app)
    }

    private fun stopRecording() {
        val rec = recorder
        val created = current
        recorder = null
        current = null
        silenceJob?.cancel()
        clockJob?.cancel()
        RecordingSession.state.value = RecordingSession.Ui()
        if (rec != null) {
            vibrate()
            runCatching { rec.stop() }
            runCatching { rec.release() }
        }
        refreshWidget()
        if (created == null) {
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return
        }
        val manager = getSystemService(android.app.NotificationManager::class.java)
        manager.notify(AppNotifications.RECORDING_ID, AppNotifications.transcribing(this))
        val app = application as VoiceNotebookApp
        app.scope.launch {
            app.repository.finalizeClip(created.clipId)
            val outcome = app.transcriber.transcribeClip(created.ideaId, created.clipId)
            if (outcome == TranscribeOutcome.Retry) {
                TranscribeScheduler.enqueue(app, created.ideaId, created.clipId)
            }
            BackupScheduler.enqueueSoon(app)
            withContext(Dispatchers.Main) {
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
            }
        }
    }

    private fun showMicNeeded() {
        val notification = AppNotifications.micNeeded(this)
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(
                AppNotifications.RECORDING_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SHORT_SERVICE,
            )
        } else {
            startForeground(AppNotifications.RECORDING_ID, notification)
        }
        stopForeground(STOP_FOREGROUND_DETACH)
        stopSelf()
    }

    private fun startInForeground(notification: android.app.Notification, microphone: Boolean) {
        if (Build.VERSION.SDK_INT >= 34 && microphone) {
            startForeground(
                AppNotifications.RECORDING_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE,
            )
        } else {
            startForeground(AppNotifications.RECORDING_ID, notification)
        }
    }

    private fun startMonitors() {
        silenceJob?.cancel()
        clockJob?.cancel()
        silenceJob = scope.launch {
            var quietSince = System.currentTimeMillis()
            while (recorder != null) {
                delay(500)
                val active = recorder ?: break
                val amplitude = runCatching { active.maxAmplitude }.getOrDefault(0)
                val now = System.currentTimeMillis()
                quietSince = SilenceWatch.nextQuietStart(quietSince, now, amplitude)
                if (SilenceWatch.shouldStop(quietSince, now)) {
                    stopRecording()
                    break
                }
            }
        }
        clockJob = scope.launch {
            while (RecordingSession.state.value.active) {
                refreshWidget()
                delay(1000)
            }
        }
    }

    private fun refreshWidget() {
        val app = application as? VoiceNotebookApp ?: return
        app.scope.launch {
            runCatching { RecordWidget().updateAll(this@RecordingService) }
        }
    }

    private fun vibrate() {
        val vibrator = if (Build.VERSION.SDK_INT >= 31) {
            (getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager).defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
        }
        if (!vibrator.hasVibrator()) return
        if (Build.VERSION.SDK_INT >= 26) {
            vibrator.vibrate(VibrationEffect.createOneShot(40, VibrationEffect.DEFAULT_AMPLITUDE))
        } else {
            @Suppress("DEPRECATION")
            vibrator.vibrate(40)
        }
    }

    private fun hasMic(): Boolean =
        ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

    companion object {
        const val ACTION_START = "com.galmerom.voicenotebook.START"
        const val ACTION_STOP = "com.galmerom.voicenotebook.STOP"
        const val EXTRA_IDEA_ID = "ideaId"
    }
}
