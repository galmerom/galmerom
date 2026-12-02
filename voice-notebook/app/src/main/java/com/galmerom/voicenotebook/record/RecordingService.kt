package com.galmerom.voicenotebook.record

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.media.MediaRecorder
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.galmerom.voicenotebook.LaunchBus
import com.galmerom.voicenotebook.R
import com.galmerom.voicenotebook.VoiceNotebookApp
import com.galmerom.voicenotebook.backup.DriveBackupWorker
import com.galmerom.voicenotebook.transcribe.TranscribeWorker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import android.app.Service
import java.io.File

class RecordingService : Service() {
    private val handlerThread = HandlerThread("voice-recorder").apply { start() }
    private val handler = Handler(handlerThread.looper)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var recorder: MediaRecorder? = null
    private var file: File? = null
    private var startedAt = 0L
    private var targetIdeaId: Long? = null
    private var capturing = false

    override fun onBind(intent: Intent?) = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        AppNotifications.create(this)
        when (intent?.action) {
            ACTION_STOP -> handler.post { stopAndSave() }
            else -> beginForegroundThenCapture(intent)
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        handler.post {
            releaseRecorder(deleteFile = false)
        }
        handlerThread.quitSafely()
        super.onDestroy()
    }

    private fun beginForegroundThenCapture(intent: Intent?) {
        if (!hasMicPermission()) {
            LaunchBus.askRecord()
            stopSelf()
            return
        }
        val ideaExtra = intent?.getLongExtra(EXTRA_IDEA_ID, NO_IDEA) ?: NO_IDEA
        val ideaId = ideaExtra.takeIf { it > 0 }
        startInForeground()
        handler.post { startCapture(ideaId) }
    }

    private fun startCapture(ideaId: Long?) {
        if (capturing) return
        val output = (application as VoiceNotebookApp).graph.repository.newAudioFile()
        val created = createRecorder(output)
        if (created == null) {
            output.delete()
            RecordingBus.idle()
            stopInForeground()
            return
        }
        recorder = created
        file = output
        targetIdeaId = ideaId
        startedAt = System.currentTimeMillis()
        capturing = true
        RecordingBus.started(ideaId)
    }

    private fun stopAndSave() {
        if (!capturing) {
            stopInForeground()
            return
        }
        val output = file
        val ideaId = targetIdeaId
        val duration = (System.currentTimeMillis() - startedAt).coerceAtLeast(0L)
        val kept = releaseRecorder(deleteFile = false)
        capturing = false
        RecordingBus.idle()
        if (!kept || output == null || output.length() < MIN_BYTES) {
            output?.delete()
            stopInForeground()
            return
        }
        scope.launch {
            val repository = (application as VoiceNotebookApp).graph.repository
            val saved = if (ideaId != null && repository.getIdea(ideaId) != null) {
                repository.addClip(ideaId, output.name, duration)
            } else {
                repository.createIdeaWithClip(output.name, duration)
            }
            if (saved != null) {
                TranscribeWorker.enqueue(applicationContext, saved.ideaId, saved.clipId)
                DriveBackupWorker.enqueue(applicationContext, immediate = false)
            }
            withContext(Dispatchers.Main) { stopInForeground() }
        }
    }

    private fun createRecorder(output: File): MediaRecorder? =
        try {
            val mediaRecorder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                MediaRecorder(this)
            } else {
                @Suppress("DEPRECATION")
                MediaRecorder()
            }
            mediaRecorder.setAudioSource(MediaRecorder.AudioSource.MIC)
            mediaRecorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            mediaRecorder.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            mediaRecorder.setAudioChannels(1)
            mediaRecorder.setAudioSamplingRate(16_000)
            mediaRecorder.setAudioEncodingBitRate(64_000)
            mediaRecorder.setOutputFile(output.absolutePath)
            mediaRecorder.prepare()
            mediaRecorder.start()
            mediaRecorder
        } catch (_: Exception) {
            null
        }

    private fun releaseRecorder(deleteFile: Boolean): Boolean {
        val current = recorder
        recorder = null
        val stopped = try {
            current?.stop()
            true
        } catch (_: RuntimeException) {
            false
        }
        try {
            current?.release()
        } catch (_: Exception) {
            // Already released or never started.
        }
        if (deleteFile) file?.delete()
        if (!stopped) file = null
        return stopped
    }

    private fun startInForeground() {
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
        } else {
            0
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIFICATION_ID, notification(), type)
        } else {
            startForeground(NOTIFICATION_ID, notification())
        }
    }

    private fun stopInForeground() {
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun notification(): Notification {
        val stop = PendingIntent.getService(
            this,
            1,
            Intent(this, RecordingService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Builder(this, AppNotifications.CHANNEL_RECORDING)
            .setSmallIcon(R.drawable.ic_stat_mic)
            .setContentTitle("מקליט רעיון")
            .setContentText("ההקלטה נמשכת עד שלוחצים על עצור")
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .addAction(R.drawable.ic_stat_stop, "עצור", stop)
            .build()
    }

    private fun hasMicPermission(): Boolean =
        ContextCompat.checkSelfPermission(this, android.Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED

    companion object {
        const val ACTION_START = "com.galmerom.voicenotebook.START"
        const val ACTION_STOP = "com.galmerom.voicenotebook.STOP"
        const val EXTRA_IDEA_ID = "idea_id"
        private const val NO_IDEA = -1L
        private const val NOTIFICATION_ID = 42
        private const val MIN_BYTES = 800L

        fun start(context: Context, ideaId: Long?) {
            val intent = Intent(context, RecordingService::class.java).setAction(ACTION_START)
            if (ideaId != null) intent.putExtra(EXTRA_IDEA_ID, ideaId)
            ContextCompat.startForegroundService(context, intent)
        }

        fun stop(context: Context) {
            context.startService(Intent(context, RecordingService::class.java).setAction(ACTION_STOP))
        }
    }
}

object AppNotifications {
    const val CHANNEL_RECORDING = "recording"
    const val CHANNEL_REMINDERS = "reminders"

    fun create(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        val recording = NotificationChannel(
            CHANNEL_RECORDING,
            "הקלטה",
            NotificationManager.IMPORTANCE_LOW,
        ).apply { description = "התראה בזמן הקלטת רעיון" }
        val reminders = NotificationChannel(
            CHANNEL_REMINDERS,
            "תזכורות",
            NotificationManager.IMPORTANCE_HIGH,
        ).apply { description = "תזכורות לרעיונות" }
        manager.createNotificationChannel(recording)
        manager.createNotificationChannel(reminders)
    }
}
