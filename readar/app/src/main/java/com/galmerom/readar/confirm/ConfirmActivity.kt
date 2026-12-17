package com.galmerom.readar.confirm

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.galmerom.readar.ReadarApp
import com.galmerom.readar.data.AppSettings
import com.galmerom.readar.data.hebrewError
import com.galmerom.readar.data.isOnline
import com.galmerom.readar.domain.CONFIRM_DEFAULT_ICONS
import com.galmerom.readar.domain.Themes
import com.galmerom.readar.ui.ReadarTheme
import com.galmerom.readar.ui.WeightIcons
import java.io.File
import kotlinx.coroutines.launch

class ConfirmActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val path = intent.getStringExtra(EXTRA_PATH)
        if (path.isNullOrBlank()) {
            finish()
            return
        }
        val app = application as ReadarApp
        setContent {
            val settings by app.settings.flow.collectAsStateWithLifecycle(AppSettings())
            val density = LocalDensity.current
            CompositionLocalProvider(
                LocalLayoutDirection provides LayoutDirection.Rtl,
                LocalDensity provides Density(density.density, density.fontScale * settings.fontScale),
            ) {
                ReadarTheme(Themes.byId(settings.themeId)) {
                    ConfirmDialog(
                        path = path,
                        app = app,
                        onClose = { finish() },
                    )
                }
            }
        }
    }

    companion object {
        const val EXTRA_PATH = "path"
    }
}

private sealed interface Phase {
    data object Loading : Phase
    data object Offline : Phase
    data class Ready(val text: String) : Phase
    data class Failed(val message: String) : Phase
}

@Composable
private fun ConfirmDialog(path: String, app: ReadarApp, onClose: () -> Unit) {
    var phase by remember { mutableStateOf<Phase>(Phase.Loading) }
    var text by remember { mutableStateOf("") }
    var icons by remember { mutableIntStateOf(CONFIRM_DEFAULT_ICONS) }
    var attempt by remember { mutableIntStateOf(0) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(path, attempt) {
        if (!File(path).isFile) {
            phase = Phase.Failed("קובץ ההקלטה לא נמצא.")
            return@LaunchedEffect
        }
        if (!app.isOnline()) {
            phase = Phase.Offline
            return@LaunchedEffect
        }
        phase = Phase.Loading
        val result = runCatching { app.gemini.transcribe(File(path)) }
        result.onSuccess { spoken ->
            text = spoken
            phase = Phase.Ready(spoken)
        }.onFailure { error ->
            phase = Phase.Failed(hebrewError(error, "התמלול נכשל. אפשר לשמור את ההקלטה לתור ולנסות שוב אחר כך."))
        }
    }
    Box(
        Modifier
            .fillMaxSize()
            .background(Color(0xCC000000))
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
            .padding(24.dp),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = Color(0xFFFFFFFF),
            contentColor = Color(0xFF1A1A1A),
            tonalElevation = 0.dp,
            shadowElevation = 16.dp,
        ) {
            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("אישור הקלטה", style = MaterialTheme.typography.titleLarge)
                when (val current = phase) {
                    Phase.Loading -> {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            CircularProgressIndicator()
                            Text("מתמללת את ההקלטה…")
                        }
                    }
                    Phase.Offline -> Text("אין אינטרנט כרגע. באישור ההקלטה תישמר בטלפון, ותתומלל ותסונכרן לבד כשיחזור החיבור.")
                    is Phase.Ready -> {
                        Text("אפשר לתקן את התמלול לפני שההמלצה נכנסת לפיד.")
                        OutlinedTextField(
                            value = text,
                            onValueChange = { text = it },
                            modifier = Modifier.fillMaxWidth(),
                            minLines = 3,
                            label = { Text("תמלול") },
                        )
                    }
                    is Phase.Failed -> Text(current.message)
                }
                Text("עוצמת ההמלצה")
                WeightIcons(count = icons, size = 40.sp, onPick = { chosen -> icons = chosen })
                Spacer(Modifier.height(4.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = {
                            scope.launch {
                                val transcript = when (phase) {
                                    is Phase.Ready -> text
                                    else -> null
                                }
                                app.repository.enqueueRecording(path, transcript, icons)
                                onClose()
                            }
                        },
                        enabled = phase !is Phase.Loading,
                    ) { Text("אשר") }
                    OutlinedButton(
                        onClick = {
                            File(path).delete()
                            onClose()
                        },
                    ) { Text("בטל") }
                    if (phase is Phase.Failed) {
                        TextButton(onClick = { attempt += 1 }) { Text("נסי שוב") }
                    }
                }
            }
        }
    }
}
