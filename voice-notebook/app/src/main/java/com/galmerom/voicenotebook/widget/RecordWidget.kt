package com.galmerom.voicenotebook.widget

import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.compose.ui.graphics.Color
import androidx.core.content.ContextCompat
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalSize
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionSendBroadcast
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.galmerom.voicenotebook.R
import com.galmerom.voicenotebook.record.RecordingService
import com.galmerom.voicenotebook.record.RecordingSession

class RecordWidget : GlanceAppWidget() {
    override val sizeMode: SizeMode = SizeMode.Responsive(
        setOf(
            DpSize(48.dp, 48.dp),
            DpSize(120.dp, 56.dp),
            DpSize(180.dp, 80.dp),
        ),
    )

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val session = RecordingSession.state.value
        val toggle = Intent(context, WidgetToggleReceiver::class.java)
        val label = if (session.active) {
            RecordingSession.formatElapsed(session.startedAt, System.currentTimeMillis())
        } else {
            "הקלט"
        }
        provideContent {
            val iconOnly = LocalSize.current.width < 100.dp && LocalSize.current.height < 100.dp
            val background = if (session.active) Color(0xFFC62828) else Color(0xFF0B1F4B)
            Box(
                modifier = GlanceModifier
                    .fillMaxSize()
                    .background(ColorProvider(background))
                    .clickable(actionSendBroadcast(toggle))
                    .padding(4.dp),
                contentAlignment = Alignment.Center,
            ) {
                if (iconOnly) {
                    Image(
                        provider = ImageProvider(R.drawable.widget_icon1),
                        contentDescription = "הקלט רעיון",
                        modifier = GlanceModifier.fillMaxSize(),
                    )
                } else {
                    Column(horizontalAlignment = Alignment.Horizontal.CenterHorizontally) {
                        Image(
                            provider = ImageProvider(R.drawable.widget_icon1),
                            contentDescription = "הקלט רעיון",
                            modifier = GlanceModifier.size(36.dp),
                        )
                        Text(
                            text = label,
                            style = TextStyle(
                                color = ColorProvider(Color.White),
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                            ),
                        )
                    }
                }
            }
        }
    }
}

class RecordWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = RecordWidget()
}

class WidgetToggleReceiver : android.content.BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val active = RecordingSession.state.value.active
        val next = if (active) RecordingService.ACTION_STOP else RecordingService.ACTION_START
        Log.i("VoiceNotebook", "widget tap active=$active next=$next")
        val service = Intent(context, RecordingService::class.java).setAction(next)
        try {
            ContextCompat.startForegroundService(context, service)
        } catch (error: Throwable) {
            Log.w("VoiceNotebook", "widget service start failed: ${error.javaClass.simpleName}")
        }
    }
}
