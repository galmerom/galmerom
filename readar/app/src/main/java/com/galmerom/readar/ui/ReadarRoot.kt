package com.galmerom.readar.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.galmerom.readar.R
import com.galmerom.readar.confirm.ConfirmActivity
import com.galmerom.readar.domain.Themes
import com.galmerom.readar.record.RecordingService
import com.galmerom.readar.record.RecordingSession
import kotlinx.coroutines.launch

@Composable
fun ReadarRoot(vm: ReadarViewModel, askMic: Boolean) {
    val state by vm.state.collectAsStateWithLifecycle()
    val density = LocalDensity.current
    CompositionLocalProvider(
        LocalLayoutDirection provides LayoutDirection.Rtl,
        LocalDensity provides Density(density.density, density.fontScale * state.settings.fontScale),
    ) {
        ReadarTheme(Themes.byId(state.settings.themeId)) {
            val context = LocalContext.current
            val drawerState = rememberDrawerState(DrawerValue.Closed)
            val scope = rememberCoroutineScope()
            val micLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
                if (granted) RecordingService.start(context)
                else vm.setBanner("כדי להקליט המלצה צריך לאשר את המיקרופון.")
            }
            val notifyLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
            val recording by RecordingSession.active.collectAsStateWithLifecycle()
            LaunchedEffect(askMic) {
                val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                    PackageManager.PERMISSION_GRANTED
                if (askMic && !granted) micLauncher.launch(Manifest.permission.RECORD_AUDIO)
                if (android.os.Build.VERSION.SDK_INT >= 33 &&
                    ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
                    PackageManager.PERMISSION_GRANTED
                ) {
                    notifyLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
            }
            fun toggleMic() {
                if (RecordingService.active) {
                    RecordingService.requestStop { path ->
                        if (path != null) {
                            context.startActivity(
                                Intent(context, ConfirmActivity::class.java).putExtra(ConfirmActivity.EXTRA_PATH, path),
                            )
                        } else {
                            vm.setBanner("ההקלטה קצרה מדי ולא נשמרה.")
                        }
                    }
                } else if (
                    ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                    PackageManager.PERMISSION_GRANTED
                ) {
                    RecordingService.start(context)
                } else {
                    micLauncher.launch(Manifest.permission.RECORD_AUDIO)
                }
            }
            ModalNavigationDrawer(
                drawerState = drawerState,
                drawerContent = {
                    ModalDrawerSheet(
                        windowInsets = WindowInsets.safeDrawing,
                        drawerContainerColor = MaterialTheme.colorScheme.surface,
                    ) {
                        Text("Readar", modifier = Modifier.padding(16.dp), style = MaterialTheme.typography.headlineSmall)
                        DrawerItem("בית") { vm.go(Screen.Home); scope.launch { drawerState.close() } }
                        DrawerItem("ארכיון") { vm.openArchive(); scope.launch { drawerState.close() } }
                        DrawerItem("אנשים") { vm.go(Screen.People); scope.launch { drawerState.close() } }
                        DrawerItem("סטטיסטיקה שנתית") { vm.go(Screen.Stats); scope.launch { drawerState.close() } }
                        DrawerItem("משקלי המלצה") { vm.go(Screen.Weights); scope.launch { drawerState.close() } }
                        DrawerItem("גודל פונט") { vm.go(Screen.Font); scope.launch { drawerState.close() } }
                        DrawerItem("ייצוא") { vm.go(Screen.Export); scope.launch { drawerState.close() } }
                        DrawerItem("ערכת צבע") { vm.go(Screen.Themes); scope.launch { drawerState.close() } }
                        DrawerItem("צבעי ז׳אנר") { vm.go(Screen.Genres); scope.launch { drawerState.close() } }
                        DrawerItem("חשבון Google") { vm.go(Screen.Account); scope.launch { drawerState.close() } }
                    }
                },
            ) {
                Column(
                    Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.background)
                        .statusBarsPadding()
                        .navigationBarsPadding()
                        .imePadding(),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { scope.launch { drawerState.open() } }) {
                            Icon(Icons.Filled.Menu, contentDescription = "תפריט")
                        }
                        Text("Readar", modifier = Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                        IconButton(onClick = { vm.refresh(announce = true) }) {
                            Icon(Icons.Filled.Refresh, contentDescription = "רענון")
                        }
                        IconButton(onClick = { toggleMic() }) {
                            Image(
                                painterResource(if (recording) R.drawable.widget_mic_recording else R.drawable.widget_mic),
                                contentDescription = if (recording) "עצירת הקלטה" else "הקלטת המלצה",
                                modifier = Modifier.size(36.dp),
                                contentScale = ContentScale.Fit,
                            )
                        }
                        IconButton(onClick = { vm.popup(Popup.Manual()) }) {
                            Icon(Icons.Filled.Add, contentDescription = "המלצה ידנית")
                        }
                    }
                    state.banner?.let { BannerBar(it) { vm.setBanner(null) } }
                    Box(Modifier.weight(1f)) {
                        when {
                            state.gate is Gate.Loading -> EmptyNote("רגע, Readar נפתח…")
                            state.gate is Gate.SignedOut -> SignedOut(state, vm)
                            state.screen == Screen.Home -> HomePane(state, vm, Modifier.fillMaxSize())
                            else -> SidePage(state, vm)
                        }
                    }
                }
            }
            Popups(state, vm, onMic = { toggleMic() })
        }
    }
}

@Composable
private fun DrawerItem(label: String, onClick: () -> Unit) {
    NavigationDrawerItem(label = { Text(label) }, selected = false, onClick = onClick)
}

@Composable
private fun SignedOut(state: HomeState, vm: ReadarViewModel) {
    val context = LocalContext.current
    Column(Modifier.fillMaxSize().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text("כדי לשמור את הספרים בענן צריך להיכנס עם חשבון Google של איילת.", textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        state.authError?.let { Text(it, modifier = Modifier.padding(top = 12.dp)) }
        Button(
            onClick = { vm.signIn(context) },
            enabled = !state.signingIn,
            modifier = Modifier.padding(top = 16.dp),
        ) { Text(if (state.signingIn) "מתחברת…" else "כניסה עם Google") }
        if (state.pending.isNotEmpty()) {
            Text("יש ${state.pending.size} הקלטות שמחכות בטלפון ויסונכרנו אחרי הכניסה.", modifier = Modifier.padding(top = 12.dp))
        }
    }
}
