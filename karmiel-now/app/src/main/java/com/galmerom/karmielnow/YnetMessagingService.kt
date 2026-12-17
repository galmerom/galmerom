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
        if (data["kind"] == "kn_med") {
            showMed(data["req_id"].orEmpty())
            return
        }
        if (data["kind"] == "kn_doc") {
            showDoc(data["req_id"].orEmpty(), message.notification?.body ?: "תוצאות חיפוש הרופא מוכנות")
            return
        }
        if (data["kind"] == "kn_watch") {
            showWatch(data)
            return
        }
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

    private fun showMed(requestId: String) {
        ensureMedChannel(this)
        val open = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra("kind", "kn_med")
            putExtra("req_id", requestId)
        }
        val pending = PendingIntent.getActivity(
            this,
            requestId.hashCode(),
            open,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val body = "התשובה על התרופה מוכנה"
        val notification = NotificationCompat.Builder(this, MED_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("תרופות")
            .setContentText(body)
            .setAutoCancel(true)
            .setContentIntent(pending)
            .build()
        getSystemService(NotificationManager::class.java).notify(MED_CHANNEL_ID.hashCode(), notification)
    }

    private fun showWatch(data: Map<String, String>) {
        ensureWatchChannel(this)
        val watchId = data["watch_id"].orEmpty()
        val watchKind = data["watch_kind"].orEmpty()
        val open = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra("kind", "kn_watch")
            putExtra("watch_id", watchId)
            putExtra("watch_kind", watchKind)
        }
        val pending = PendingIntent.getActivity(
            this,
            ("watch:$watchId").hashCode(),
            open,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val title = if (watchKind == "medicine") "תרופות" else "חיפוש רופא"
        val body = data["body"] ?: "עדכון מעקב"
        val notification = NotificationCompat.Builder(this, WATCH_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(title)
            .setContentText(body)
            .setAutoCancel(true)
            .setContentIntent(pending)
            .build()
        getSystemService(NotificationManager::class.java).notify(("watch:$watchId").hashCode(), notification)
    }

    private fun showDoc(requestId: String, body: String) {
        ensureDocChannel(this)
        val open = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra("kind", "kn_doc")
            putExtra("req_id", requestId)
        }
        val pending = PendingIntent.getActivity(
            this,
            ("doc:$requestId").hashCode(),
            open,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(this, DOC_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("חיפוש רופא")
            .setContentText(body)
            .setAutoCancel(true)
            .setContentIntent(pending)
            .build()
        getSystemService(NotificationManager::class.java).notify(DOC_CHANNEL_ID.hashCode(), notification)
    }
}

const val MED_CHANNEL_ID = "kn_med"
const val DOC_CHANNEL_ID = "kn_doc"
const val WATCH_CHANNEL_ID = "kn_watch"

fun ensureWatchChannel(context: Context) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
    val manager = context.getSystemService(NotificationManager::class.java)
    val channel = NotificationChannel(WATCH_CHANNEL_ID, "מעקבים", NotificationManager.IMPORTANCE_DEFAULT)
    channel.description = "עדכוני מעקב רופא ותרופות"
    manager.createNotificationChannel(channel)
}

fun ensureDocChannel(context: Context) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
    val manager = context.getSystemService(NotificationManager::class.java)
    val channel = NotificationChannel(DOC_CHANNEL_ID, "חיפוש רופא", NotificationManager.IMPORTANCE_DEFAULT)
    channel.description = "תוצאות חיפוש רופא"
    manager.createNotificationChannel(channel)
}

fun ensureMedChannel(context: Context) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
    val manager = context.getSystemService(NotificationManager::class.java)
    val channel = NotificationChannel(MED_CHANNEL_ID, "תרופות", NotificationManager.IMPORTANCE_DEFAULT)
    channel.description = "תשובות על תרופות"
    manager.createNotificationChannel(channel)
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
