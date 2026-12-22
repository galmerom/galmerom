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
            showWatch(message)
            return
        }
        if (data["kind"].orEmpty() in ARTIST_KINDS) {
            showArtistShow(message)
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

    private fun showArtistShow(message: RemoteMessage) {
        ensureArtistChannel(this)
        val data = message.data
        val title = data["title"] ?: message.notification?.title ?: "אמן מועדף"
        val body = data["body"] ?: message.notification?.body ?: "הופעה חדשה של אמן מועדף"
        val url = data["url"].orEmpty()
        val open = if (url.startsWith("http://") || url.startsWith("https://")) {
            Intent(Intent.ACTION_VIEW, android.net.Uri.parse(url))
        } else {
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
                putExtra("kind", data["kind"].orEmpty())
                putExtra("show_id", data["show_id"].orEmpty())
            }
        }
        val pending = PendingIntent.getActivity(
            this,
            ("artist:" + data["show_id"].orEmpty() + url).hashCode(),
            open,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(this, ARTIST_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setAutoCancel(true)
            .setContentIntent(pending)
            .build()
        getSystemService(NotificationManager::class.java)
            .notify(("artist:" + data["show_id"].orEmpty()).hashCode(), notification)
    }

    private fun showWatch(message: RemoteMessage) {
        val data = message.data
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
        val title = data["title"] ?: message.notification?.title
            ?: if (watchKind == "medicine") "תרופות" else "חיפוש רופא"
        val body = data["body"] ?: message.notification?.body ?: "עדכון מעקב"
        val notification = NotificationCompat.Builder(this, WATCH_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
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
const val ARTIST_CHANNEL_ID = "kn_artists"

/** Push kinds the server may use for a new favorite-artist show (item 14). */
private val ARTIST_KINDS = setOf("kn_artist", "kn_artist_show", "artist_show")

fun ensureArtistChannel(context: Context) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
    val manager = context.getSystemService(NotificationManager::class.java)
    val channel = NotificationChannel(ARTIST_CHANNEL_ID, "אמנים מועדפים", NotificationManager.IMPORTANCE_DEFAULT)
    channel.description = "הופעות חדשות של אמנים מועדפים"
    manager.createNotificationChannel(channel)
}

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
