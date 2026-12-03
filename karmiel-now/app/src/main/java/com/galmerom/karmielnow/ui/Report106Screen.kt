package com.galmerom.karmielnow.ui

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.Geocoder
import android.location.Location
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.core.location.LocationManagerCompat
import com.galmerom.karmielnow.domain.WHATSAPP_106_JID
import com.galmerom.karmielnow.domain.WHATSAPP_106_WA
import com.galmerom.karmielnow.domain.report106Text
import java.io.File
import java.net.URLEncoder
import java.util.Locale
import java.util.concurrent.Executors

@Composable
fun Report106Screen() {
    val context = LocalContext.current
    var description by remember { mutableStateOf("") }
    var address by remember { mutableStateOf("") }
    var lat by remember { mutableStateOf(32.919) }
    var lng by remember { mutableStateOf(35.296) }
    var photos by remember { mutableStateOf(listOf<Uri>()) }
    var preview by remember { mutableStateOf("") }
    fun rebuild() {
        preview = report106Text(description, address.ifBlank { "כרמיאל" }, lat, lng, System.currentTimeMillis(), photos.size)
    }
    val shoot = rememberCameraShot("r106") { uri ->
        photos = photos + uri
        rebuild()
    }
    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia()) { uris ->
        if (uris.isNotEmpty()) photos = photos + uris
        rebuild()
    }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { granted ->
        if (granted.values.any { it }) locate(context) { location, line ->
            location?.let { lat = it.latitude; lng = it.longitude }
            if (!line.isNullOrBlank()) address = line
            rebuild()
        }
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
        Button(onClick = shoot, modifier = Modifier.fillMaxWidth()) { Text("צלם") }
        TextButton(onClick = { gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }) {
            Text("מהגלריה")
        }
        photos.forEachIndexed { index, uri ->
            Row {
                Text("תמונה ${index + 1}", modifier = Modifier.weight(1f))
                TextButton(onClick = { photos = photos.filterNot { it == uri }; rebuild() }) { Text("✕") }
            }
        }
        OutlinedTextField(description, { description = it; rebuild() }, label = { Text("מה הבעיה?") }, modifier = Modifier.fillMaxWidth())
        Button(onClick = {
            val needed = listOf(Manifest.permission.ACCESS_COARSE_LOCATION, Manifest.permission.ACCESS_FINE_LOCATION)
            val ok = needed.all { ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED }
            if (ok) {
                locate(context) { location, line ->
                    location?.let { lat = it.latitude; lng = it.longitude }
                    if (!line.isNullOrBlank()) address = line
                    rebuild()
                }
            } else {
                permission.launch(needed.toTypedArray())
            }
        }) { Text("מיקום") }
        OutlinedTextField(address, { address = it; rebuild() }, label = { Text("כתובת") }, modifier = Modifier.fillMaxWidth())
        Text("תצוגה מקדימה", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 8.dp))
        OutlinedTextField(preview, { preview = it }, modifier = Modifier.fillMaxWidth(), minLines = 6)
        Button(onClick = {
            if (preview.isBlank()) rebuild()
            shareWhatsApp(context, preview.ifBlank { report106Text(description, address, lat, lng, System.currentTimeMillis(), photos.size) }, photos)
        }, modifier = Modifier.fillMaxWidth()) { Text("שליחה בווטסאפ ל-106") }
        TextButton(onClick = {
            val clipboard = context.getSystemService(ClipboardManager::class.java)
            clipboard.setPrimaryClip(ClipData.newPlainText("106", preview))
            Toast.makeText(context, "הטקסט הועתק", Toast.LENGTH_SHORT).show()
        }) { Text("העתק טקסט") }
    }
}

private const val CAMERA_BLOCKED = "לא ניתן לפתוח את המצלמה"

@Composable
internal fun rememberCameraShot(prefix: String, onShot: (Uri) -> Unit): () -> Unit {
    val context = LocalContext.current
    val shot by rememberUpdatedState(onShot)
    var pending by remember { mutableStateOf<Uri?>(null) }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val uri = pending
        if (ok && uri != null) shot(uri)
    }
    fun open() {
        val uri = launchAppCamera(context, camera, prefix)
        if (uri == null) Toast.makeText(context, CAMERA_BLOCKED, Toast.LENGTH_SHORT).show()
        else pending = uri
    }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) open() else Toast.makeText(context, CAMERA_BLOCKED, Toast.LENGTH_SHORT).show()
    }
    return {
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        if (granted) open() else ask.launch(Manifest.permission.CAMERA)
    }
}

internal fun launchAppCamera(context: Context, launcher: ActivityResultLauncher<Uri>, prefix: String): Uri? = try {
    val dir = File(context.cacheDir, "camera").apply { mkdirs() }
    val file = File(dir, "$prefix-${System.currentTimeMillis()}.jpg")
    if (!file.exists()) file.createNewFile()
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
    launcher.launch(uri)
    uri
} catch (_: Exception) {
    null
}

private fun locate(context: Context, done: (Location?, String?) -> Unit) {
    val manager = context.getSystemService(android.location.LocationManager::class.java)
    val provider = when {
        LocationManagerCompat.isLocationEnabled(manager) && manager.isProviderEnabled(android.location.LocationManager.NETWORK_PROVIDER) ->
            android.location.LocationManager.NETWORK_PROVIDER
        manager.isProviderEnabled(android.location.LocationManager.GPS_PROVIDER) -> android.location.LocationManager.GPS_PROVIDER
        else -> {
            done(null, null)
            return
        }
    }
    val executor = Executors.newSingleThreadExecutor()
    if (Build.VERSION.SDK_INT >= 30) {
        manager.getCurrentLocation(provider, null, executor, java.util.function.Consumer { location ->
            deliver(context, location, done)
        })
    } else {
        @Suppress("DEPRECATION")
        deliver(context, manager.getLastKnownLocation(provider), done)
    }
}

private fun deliver(context: Context, location: Location?, done: (Location?, String?) -> Unit) {
    if (location == null) {
        android.os.Handler(context.mainLooper).post { done(null, null) }
    } else {
        geocode(context, location) { line ->
            android.os.Handler(context.mainLooper).post { done(location, line) }
        }
    }
}

private fun geocode(context: Context, location: Location, done: (String?) -> Unit) {
    val geocoder = Geocoder(context, Locale.forLanguageTag("he"))
    if (Build.VERSION.SDK_INT >= 33) {
        geocoder.getFromLocation(location.latitude, location.longitude, 1) { list ->
            done(list.firstOrNull()?.getAddressLine(0))
        }
    } else {
        @Suppress("DEPRECATION")
        val line = runCatching {
            geocoder.getFromLocation(location.latitude, location.longitude, 1)?.firstOrNull()?.getAddressLine(0)
        }.getOrNull()
        done(line)
    }
}

private fun shareWhatsApp(context: Context, text: String, photos: List<Uri>) {
    if (photos.isEmpty()) {
        val url = "$WHATSAPP_106_WA?text=" + URLEncoder.encode(text, "UTF-8")
        openHttp(context, url)
        return
    }
    val send = Intent(if (photos.size == 1) Intent.ACTION_SEND else Intent.ACTION_SEND_MULTIPLE).apply {
        type = "image/jpeg"
        putExtra(Intent.EXTRA_TEXT, text)
        putExtra("jid", WHATSAPP_106_JID)
        if (photos.size == 1) putExtra(Intent.EXTRA_STREAM, photos.first())
        else putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(photos))
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        setPackage("com.whatsapp")
    }
    try {
        context.startActivity(send)
    } catch (_: Exception) {
        send.setPackage(null)
        context.startActivity(Intent.createChooser(send, "שיתוף"))
    }
}
