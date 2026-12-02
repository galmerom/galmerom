package com.galmerom.karmielnow

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import com.galmerom.karmielnow.domain.YNET_TOPIC
import com.galmerom.karmielnow.domain.ynetNotice
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage

const val YNET_CHANNEL_ID = YNET_TOPIC

class YnetMessagingService : FirebaseMessagingService() {
    override fun onMessageReceived(message: RemoteMessage) {
        val data = message.data
        if (ynetNotice(data) == null) return
        ensureYnetChannel(this)
        val title = message.notification?.title ?: "ynet כרמיאל"
        val body = message.notification?.body ?: data["title"].orEmpty()
        val open = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            data.forEach { (key, value) -> putExtra(key, value) }
        }
        val pending = PendingIntent.getActivity(
            this,
            data["ids"].orEmpty().hashCode(),
            open,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(this, YNET_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setAutoCancel(true)
            .setContentIntent(pending)
            .build()
        val manager = getSystemService(NotificationManager::class.java)
        manager.notify(YNET_CHANNEL_ID.hashCode(), notification)
    }
}

fun ensureYnetChannel(context: Context) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
    val manager = context.getSystemService(NotificationManager::class.java)
    val channel = NotificationChannel(
        YNET_CHANNEL_ID,
        "ynet כרמיאל",
        NotificationManager.IMPORTANCE_DEFAULT,
    )
    channel.description = "ידיעות ynet על כרמיאל"
    manager.createNotificationChannel(channel)
}
