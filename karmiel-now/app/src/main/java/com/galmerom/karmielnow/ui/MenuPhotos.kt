package com.galmerom.karmielnow.ui

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.galmerom.karmielnow.domain.Place
import kotlinx.coroutines.launch
import java.io.File

interface MenuPhotoStore {
    fun uploadMenu(place: Place, email: String, images: List<ByteArray>, onDone: (Boolean) -> Unit)
    suspend fun menuPhoto(id: String): ByteArray?
}

@Composable
fun MenuUploadButton(
    place: Place,
    email: String,
    progress: String?,
    viewModel: MenuPhotoStore,
    /** R109-16: in the restaurant list a subtle outlined button; on the page the full button. */
    subtle: Boolean = false,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var chooser by remember { mutableStateOf(false) }
    var askAnother by remember { mutableStateOf(false) }
    val shots = remember { mutableListOf<Uri>() }
    var cameraUri by remember { mutableStateOf<Uri?>(null) }
    fun read(uri: Uri): ByteArray? = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
    fun upload(uris: List<Uri>) {
        val bytes = uris.mapNotNull { read(it) }
        if (bytes.isEmpty()) return
        viewModel.uploadMenu(place, email, bytes) { ok ->
            if (ok) {
                Toast.makeText(context, "התפריט הועלה, יפוענח בריצה הקרובה", Toast.LENGTH_LONG).show()
            }
        }
    }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val uri = cameraUri
        if (ok && uri != null) {
            shots += uri
            askAnother = true
        }
    }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (!granted) {
            Toast.makeText(context, "אין הרשאת מצלמה.", Toast.LENGTH_SHORT).show()
            return@rememberLauncherForActivityResult
        }
        val uri = newCameraUri(context)
        cameraUri = uri
        camera.launch(uri)
    }
    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia()) { uris ->
        if (uris.isNotEmpty()) upload(uris)
    }
    if (subtle) {
        OutlinedButton(
            onClick = { chooser = true },
            enabled = progress == null,
            shape = RoundedCornerShape(50),
        ) {
            Text(if (progress == null) "העלאת תפריט" else progress)
        }
    } else {
        Button(
            onClick = { chooser = true },
            enabled = progress == null,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(if (progress == null) "העלאת תפריט" else progress)
        }
    }
    if (progress != null) {
        LinearProgressIndicator(Modifier.fillMaxWidth())
    }
    if (chooser) {
        AlertDialog(
            onDismissRequest = { chooser = false },
            title = { Text("העלאת תפריט") },
            text = { Text("אפשר לצלם כמה תמונות ברצף, או לבחור כמה מהגלריה.") },
            confirmButton = {
                TextButton(onClick = {
                    chooser = false
                    shots.clear()
                    val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                        PackageManager.PERMISSION_GRANTED
                    if (granted) {
                        val uri = newCameraUri(context)
                        cameraUri = uri
                        camera.launch(uri)
                    } else {
                        permission.launch(Manifest.permission.CAMERA)
                    }
                }) { Text("מצלמה") }
            },
            dismissButton = {
                TextButton(onClick = {
                    chooser = false
                    gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                }) { Text("גלריה") }
            },
        )
    }
    if (askAnother) {
        AlertDialog(
            onDismissRequest = { askAnother = false },
            title = { Text("נוספה תמונה") },
            text = { Text("${shots.size} תמונות") },
            confirmButton = {
                TextButton(onClick = {
                    askAnother = false
                    val uri = newCameraUri(context)
                    cameraUri = uri
                    camera.launch(uri)
                }) { Text("עוד תמונה") }
            },
            dismissButton = {
                TextButton(onClick = {
                    askAnother = false
                    val taken = shots.toList()
                    shots.clear()
                    scope.launch { upload(taken) }
                }) { Text("סיימתי") }
            },
        )
    }
}

private fun newCameraUri(context: android.content.Context): Uri {
    val dir = File(context.cacheDir, "camera").apply { mkdirs() }
    val file = File(dir, "menu-${System.currentTimeMillis()}.jpg")
    file.createNewFile()
    return FileProvider.getUriForFile(context, "${context.packageName}.files", file)
}

@Composable
fun MenuPhotoSection(
    ids: List<String>,
    viewModel: MenuPhotoStore,
) {
    var zoom by remember { mutableStateOf<ImageBitmap?>(null) }
    Column(verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)) {
        ids.forEach { id ->
            MenuPhotoThumb(id, viewModel) { zoom = it }
        }
    }
    val bitmap = zoom
    if (bitmap != null) {
        Dialog(
            onDismissRequest = { zoom = null },
            properties = DialogProperties(usePlatformDefaultWidth = false),
        ) {
            ZoomPhoto(bitmap) { zoom = null }
        }
    }
}

@Composable
private fun MenuPhotoThumb(id: String, viewModel: MenuPhotoStore, onOpen: (ImageBitmap) -> Unit) {
    var bitmap by remember(id) { mutableStateOf<ImageBitmap?>(null) }
    var failed by remember(id) { mutableStateOf(false) }
    LaunchedEffect(id) {
        val bytes = viewModel.menuPhoto(id)
        val decoded = bytes?.let { BitmapFactory.decodeByteArray(it, 0, it.size)?.asImageBitmap() }
        bitmap = decoded
        failed = decoded == null
    }
    val image = bitmap
    if (image != null) {
        Image(
            image,
            contentDescription = "תמונת תפריט",
            modifier = Modifier
                .fillMaxWidth()
                .height(220.dp)
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .clickable { onOpen(image) },
            contentScale = ContentScale.Fit,
        )
    } else if (failed) {
        Text("לא נטענה תמונה.", style = MaterialTheme.typography.bodyMedium)
    } else {
        Text("טוען תמונה…", style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun ZoomPhoto(bitmap: ImageBitmap, onClose: () -> Unit) {
    var scale by remember { mutableStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        Image(
            bitmap,
            contentDescription = "תפריט מוגדל",
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    detectTransformGestures { _, pan, zoom, _ ->
                        scale = (scale * zoom).coerceIn(1f, 6f)
                        offset += pan
                    }
                }
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                    translationX = offset.x
                    translationY = offset.y
                },
            contentScale = ContentScale.Fit,
        )
        TextButton(onClick = onClose, modifier = Modifier.align(Alignment.TopStart).padding(12.dp)) {
            Text("סגור", color = Color.White, style = MaterialTheme.typography.titleMedium)
        }
    }
}
