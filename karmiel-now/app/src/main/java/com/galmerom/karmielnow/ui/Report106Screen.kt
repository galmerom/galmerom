package com.galmerom.karmielnow.ui

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.location.Address
import android.location.Geocoder
import android.location.Location
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.core.location.LocationManagerCompat
import coil3.compose.AsyncImage
import com.galmerom.karmielnow.BuildConfig
import com.galmerom.karmielnow.domain.ReportMapSource
import com.galmerom.karmielnow.domain.WHATSAPP_106_JID
import com.galmerom.karmielnow.domain.WHATSAPP_106_WA
import com.galmerom.karmielnow.domain.chooseMapSource
import com.galmerom.karmielnow.domain.googleStaticMapUrl
import com.galmerom.karmielnow.domain.hebrewStreetAddress
import com.galmerom.karmielnow.domain.isMapImageResponse
import com.galmerom.karmielnow.domain.openStreetMapStaticUrl
import com.galmerom.karmielnow.domain.report106Text
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale
import java.util.concurrent.Executors

@Composable
fun Report106Screen() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var description by remember { mutableStateOf("") }
    var address by remember { mutableStateOf("") }
    var lat by remember { mutableStateOf(32.919) }
    var lng by remember { mutableStateOf(35.296) }
    var photos by remember { mutableStateOf(listOf<Uri>()) }
    // R7-5: auto-created map image with a red pin; counts as an attached image.
    var mapImage by remember { mutableStateOf<Uri?>(null) }
    var mapLoading by remember { mutableStateOf(false) }
    // R110-16: map/location failure message with retry; last location kept for retry.
    var mapError by remember { mutableStateOf<String?>(null) }
    var lastLocation by remember { mutableStateOf<Location?>(null) }
    var mapRequest by remember { mutableStateOf(0) }
    var preview by remember { mutableStateOf("") }
    fun attachedCount() = photos.size + if (mapImage != null) 1 else 0
    fun rebuild(attached: Int = attachedCount()) {
        // R110-15: no map link line in the preview when a map image is attached.
        preview = report106Text(
            description,
            address.ifBlank { "כרמיאל" },
            lat,
            lng,
            System.currentTimeMillis(),
            attached,
            mapImageAttached = mapImage != null,
        )
    }
    fun fetchMap(location: Location) {
        val request = ++mapRequest
        lastLocation = location
        // R110-16: location changed — clear the previous map image at once, so
        // a failed new map never keeps the old location's map attached.
        mapImage = null
        mapError = null
        mapLoading = true
        rebuild(photos.size)
        scope.launch {
            val uri = withContext(Dispatchers.IO) {
                fetchMapImage(context, location.latitude, location.longitude)
            }
            if (request != mapRequest) return@launch
            mapLoading = false
            if (uri != null) {
                mapImage = uri
                rebuild(photos.size + 1)
            } else {
                // R110-16: Google and OpenStreetMap both failed — say so, with retry.
                mapImage = null
                mapError = "לא הצלחנו להכין תמונת מפה. אפשר לנסות שוב או לשלוח בלי מפה."
                rebuild(photos.size)
            }
        }
    }
    fun onLocated(location: Location?, line: String?) {
        if (location == null) {
            // R110-16: no location received — tell the user, with retry.
            mapError = "לא התקבל מיקום. אפשר לנסות שוב."
        } else {
            lat = location.latitude
            lng = location.longitude
            fetchMap(location)
        }
        if (!line.isNullOrBlank()) address = line
        rebuild()
    }
    val shoot = rememberCameraShot("r106") { uri ->
        photos = photos + uri
        rebuild(photos.size + if (mapImage != null) 1 else 0)
    }
    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia()) { uris ->
        if (uris.isNotEmpty()) photos = photos + uris
        rebuild(photos.size + if (mapImage != null) 1 else 0)
    }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { granted ->
        if (granted.values.any { it }) {
            locate(context) { location, line -> onLocated(location, line) }
        } else {
            mapError = "לא התקבל מיקום. אפשר לנסות שוב."
        }
    }
    fun requestLocation() {
        val needed = listOf(Manifest.permission.ACCESS_COARSE_LOCATION, Manifest.permission.ACCESS_FINE_LOCATION)
        val ok = needed.all { ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED }
        if (ok) {
            locate(context) { location, line -> onLocated(location, line) }
        } else {
            permission.launch(needed.toTypedArray())
        }
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
        // R7-4: «צלם» and «מהגלריה» in one row.
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = shoot, modifier = Modifier.weight(1f)) { Text("צלם", maxLines = 1) }
            OutlinedButton(
                onClick = { gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                modifier = Modifier.weight(1f),
            ) { Text("מהגלריה", maxLines = 1) }
        }
        // R7-4: attached photos as thumbnails, each with a ✕ remove button.
        photos.withIndex().chunked(2).forEach { pair ->
            Row(
                Modifier.fillMaxWidth().padding(top = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                pair.forEach { (index, uri) ->
                    Box(Modifier.weight(1f)) {
                        AsyncImage(
                            uri,
                            contentDescription = "תמונה מצורפת ${index + 1}",
                            modifier = Modifier.fillMaxWidth().height(110.dp).clip(RoundedCornerShape(12.dp)),
                            contentScale = ContentScale.Crop,
                        )
                        IconButton(
                            onClick = {
                                photos = photos.filterIndexed { i, _ -> i != index }
                                rebuild(photos.size + if (mapImage != null) 1 else 0)
                            },
                            modifier = Modifier.align(Alignment.TopEnd).padding(4.dp)
                                .size(40.dp).background(Color.Black.copy(alpha = 0.55f), CircleShape),
                        ) { Text("✕", color = Color.White) }
                    }
                }
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
        }
        OutlinedTextField(description, { description = it; rebuild() }, label = { Text("מה הבעיה?") }, modifier = Modifier.fillMaxWidth())
        // R7-5: «המיקום שלי» next to the address field, in one row.
        Row(
            Modifier.fillMaxWidth().padding(top = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OutlinedTextField(address, { address = it; rebuild() }, label = { Text("כתובת") }, modifier = Modifier.weight(1f))
            Button(onClick = { requestLocation() }) { Text("המיקום שלי", maxLines = 1) }
        }
        Text(
            "הכתובת והמיקום במפה יצורפו לדיווח",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 4.dp),
        )
        if (mapLoading) {
            Text("מכין תמונת מפה…", style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 8.dp))
        }
        // R110-16: short error message with a retry action.
        mapError?.let { error ->
            Row(
                Modifier.fillMaxWidth().padding(top = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    error,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.weight(1f),
                )
                OutlinedButton(
                    onClick = {
                        val location = lastLocation
                        if (location != null) fetchMap(location) else requestLocation()
                    },
                    shape = RoundedCornerShape(50),
                ) { Text("נסה שוב", maxLines = 1, softWrap = false) }
            }
        }
        mapImage?.let { uri ->
            AsyncImage(
                uri,
                contentDescription = "מפת המיקום שתצורף לדיווח",
                modifier = Modifier.fillMaxWidth().height(160.dp).padding(top = 8.dp).clip(RoundedCornerShape(12.dp)),
                contentScale = ContentScale.Crop,
            )
        }
        Text("תצוגה מקדימה", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 8.dp))
        OutlinedTextField(preview, { preview = it }, modifier = Modifier.fillMaxWidth(), minLines = 6)
        // R110-16: sending is disabled while the map is loading.
        Button(
            onClick = {
                if (mapLoading) return@Button
                if (preview.isBlank()) rebuild()
                val attached = photos + listOfNotNull(mapImage)
                shareWhatsApp(
                    context,
                    preview.ifBlank {
                        report106Text(
                            description,
                            address,
                            lat,
                            lng,
                            System.currentTimeMillis(),
                            attached.size,
                            mapImageAttached = mapImage != null,
                        )
                    },
                    attached,
                )
            },
            enabled = !mapLoading,
            modifier = Modifier.fillMaxWidth(),
        ) { Text(if (mapLoading) "מכין מפה…" else "שליחה בווטסאפ ל-106") }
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
    // R7-5: nearest street + house number in Hebrew, address line as fallback.
    fun streetOf(address: Address?): String? = address?.let {
        hebrewStreetAddress(it.thoroughfare, it.subThoroughfare, it.getAddressLine(0))
    }
    if (Build.VERSION.SDK_INT >= 33) {
        geocoder.getFromLocation(location.latitude, location.longitude, 1) { list ->
            done(streetOf(list.firstOrNull()))
        }
    } else {
        @Suppress("DEPRECATION")
        val line = runCatching {
            streetOf(geocoder.getFromLocation(location.latitude, location.longitude, 1)?.firstOrNull())
        }.getOrNull()
        done(line)
    }
}

/**
 * R7-5: downloads a static map image with a red pin at the location and
 * saves it where the existing FileProvider can share it (cache/camera).
 * Google first when a key is configured; on any error, a non-image
 * response, or no key, falls back to OpenStreetMap. Runs on the caller's
 * (IO) thread. The key is never logged or shown.
 */
private fun fetchMapImage(context: Context, lat: Double, lng: Double): Uri? {
    val key = BuildConfig.PLACES_API_KEY
    var bytes: ByteArray? = null
    if (chooseMapSource(key.isNotBlank(), googleOk = null) == ReportMapSource.GOOGLE) {
        bytes = downloadImage(googleStaticMapUrl(lat, lng, key))
    }
    if (bytes == null && chooseMapSource(key.isNotBlank(), googleOk = false) == ReportMapSource.OPEN_STREET_MAP) {
        bytes = downloadImage(openStreetMapStaticUrl(lat, lng))
    }
    val image = bytes ?: return null
    return try {
        val dir = File(context.cacheDir, "camera").apply { mkdirs() }
        val file = File(dir, "r106-map-${System.currentTimeMillis()}.png")
        file.writeBytes(image)
        FileProvider.getUriForFile(context, "${context.packageName}.files", file)
    } catch (_: Exception) {
        null
    }
}

/** Image bytes only for a 2xx image response that really decodes as a bitmap. */
private fun downloadImage(url: String): ByteArray? {
    var connection: HttpURLConnection? = null
    return try {
        connection = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 15_000
            readTimeout = 15_000
            setRequestProperty("Accept", "image/*")
            setRequestProperty("User-Agent", "karmiel-now/1.1")
        }
        if (!isMapImageResponse(connection.responseCode, connection.contentType)) {
            null
        } else {
            connection.inputStream.use { it.readBytes() }
                .takeIf { BitmapFactory.decodeByteArray(it, 0, it.size) != null }
        }
    } catch (_: Exception) {
        null
    } finally {
        connection?.disconnect()
    }
}

private fun shareWhatsApp(context: Context, text: String, images: List<Uri>) {
    if (images.isEmpty()) {
        val url = "$WHATSAPP_106_WA?text=" + URLEncoder.encode(text, "UTF-8")
        openHttp(context, url)
        return
    }
    // R7-5: the map image is shared together with the photos.
    val send = Intent(if (images.size == 1) Intent.ACTION_SEND else Intent.ACTION_SEND_MULTIPLE).apply {
        type = "image/*"
        putExtra(Intent.EXTRA_TEXT, text)
        putExtra("jid", WHATSAPP_106_JID)
        if (images.size == 1) putExtra(Intent.EXTRA_STREAM, images.first())
        else putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(images))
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
