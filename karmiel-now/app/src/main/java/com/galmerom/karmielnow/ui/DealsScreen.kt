package com.galmerom.karmielnow.ui

import android.app.Application
import android.graphics.BitmapFactory
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import android.content.Intent
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.galmerom.karmielnow.data.AppConfigRepository
import com.galmerom.karmielnow.data.DealCard
import com.galmerom.karmielnow.data.DealsRepository
import com.galmerom.karmielnow.domain.DealChain
import com.galmerom.karmielnow.domain.checkCardPassword
import com.galmerom.karmielnow.domain.DealsCatalog
import com.galmerom.karmielnow.domain.matchChain
import com.galmerom.karmielnow.domain.suggestChains
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import com.googlecode.tesseract.android.TessBaseAPI
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.io.File

class DealsViewModel(app: Application) : AndroidViewModel(app) {
    private val repo = DealsRepository()
    private val _state = MutableStateFlow(DealsCatalog())
    val state = _state.asStateFlow()
    var loading by mutableStateOf(false)

    fun load() {
        viewModelScope.launch {
            loading = true
            _state.value = repo.load() ?: _state.value
            loading = false
        }
    }
}

@Composable
fun DealsScreen(dotFloor: Long, model: DealsViewModel = viewModel()) {
    val catalog by model.state.collectAsState()
    val context = LocalContext.current
    var query by remember { mutableStateOf("") }
    var chosen by remember { mutableStateOf<DealChain?>(null) }
    var hint by remember { mutableStateOf<String?>(null) }
    val focus = remember { FocusRequester() }
    val scope = rememberCoroutineScope()
    var cameraUri by remember { mutableStateOf<Uri?>(null) }
    LaunchedEffect(Unit) { model.load() }
    fun applyText(text: String) {
        val hit = matchChain(text, catalog.chains)
        if (hit == null) {
            hint = "לא זיהיתי את הרשת מהתמונה — כתוב את השם"
            chosen = null
        } else {
            hint = null
            chosen = hit
        }
    }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val uri = cameraUri
        if (ok && uri != null) {
            scope.launch {
                val text = withContext(Dispatchers.IO) { readSign(context, uri) }
                context.cacheDir.resolve("deals").deleteRecursively()
                applyText(text)
            }
        }
    }
    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) scope.launch { applyText(withContext(Dispatchers.IO) { readSign(context, uri) }) }
    }
    val suggestions = if (chosen == null && query.isNotBlank()) suggestChains(query, catalog.chains) else emptyList()
    var cards by remember { mutableStateOf(emptyList<DealCard>()) }
    var ask by remember { mutableStateOf<DealCard?>(null) }
    var typed by remember { mutableStateOf("") }
    var passwordNote by remember { mutableStateOf<String?>(null) }
    var cardMessage by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) { cards = AppConfigRepository().load().cards }
    Column(Modifier.fillMaxSize().padding(16.dp)) {
        if (cards.isNotEmpty()) {
            Text("הכרטיסים שלי", style = MaterialTheme.typography.titleMedium)
            cards.forEach { card ->
                Button(
                    onClick = {
                        ask = card
                        typed = ""
                        passwordNote = null
                    },
                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                ) { Text(card.labelHe.ifBlank { card.key }) }
            }
        }
        Text(
            "צלם את החנות או את השלט של הרשת, ואבדוק איזה כרטיס או מועדון נותנים שם הנחה",
            style = MaterialTheme.typography.bodyLarge,
        )
        Button(onClick = {
            val dir = File(context.cacheDir, "camera").apply { mkdirs() }
            val file = File(dir, "deal-${System.currentTimeMillis()}.jpg").apply { createNewFile() }
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
            cameraUri = uri
            camera.launch(uri)
        }, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) { Text("צילום") }
        TextButton(onClick = { gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }) {
            Text("בחירה מהגלריה")
        }
        OutlinedTextField(
            query,
            { query = it; chosen = null; hint = null },
            label = { Text("או כתוב שם של חנות או רשת") },
            modifier = Modifier.fillMaxWidth().focusRequester(focus),
        )
        hint?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        val card = ask
        if (card != null) {
            AlertDialog(
                onDismissRequest = { ask = null },
                title = { Text(card.labelHe.ifBlank { "כרטיס" }) },
                text = {
                    Column {
                        OutlinedTextField(
                            typed,
                            { typed = it; passwordNote = null },
                            label = { Text("סיסמה") },
                            visualTransformation = PasswordVisualTransformation(),
                            modifier = Modifier.fillMaxWidth(),
                        )
                        passwordNote?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                    }
                },
                confirmButton = {
                    TextButton(onClick = {
                        val hashes = card.passwordSha256s
                        val legacy = card.passwordSha256
                        if (hashes.none { it.isNotBlank() } && legacy.isBlank()) {
                            passwordNote = "הכרטיס עוד לא הוגדר"
                        } else if (!checkCardPassword(typed, hashes, legacy)) {
                            passwordNote = "סיסמה שגויה"
                        } else {
                            ask = null
                            if (card.driveUrl.isNotBlank()) {
                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(card.driveUrl)))
                            }
                            if (card.messageHe.isNotBlank()) cardMessage = card.messageHe
                        }
                    }) { Text("אישור") }
                },
                dismissButton = { TextButton(onClick = { ask = null }) { Text("ביטול") } },
            )
        }
        cardMessage?.let { text ->
            AlertDialog(
                onDismissRequest = { cardMessage = null },
                title = { Text("כרטיס") },
                text = { Text(text) },
                confirmButton = { TextButton(onClick = { cardMessage = null }) { Text("סגור") } },
            )
        }
        val chain = chosen
        if (chain != null) {
            Text(chain.nameHe, style = MaterialTheme.typography.headlineSmall)
            TextButton(onClick = { chosen = null }) { Text("זו לא הרשת, תקן") }
            if (chain.benefits.isEmpty()) Text("לא מצאתי הטבה ידועה ברשת הזאת")
            chain.benefits.groupBy { it.clubHe.ifBlank { it.club } }.forEach { (club, rows) ->
                Text(club, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 8.dp))
                rows.forEach { benefit ->
                    val bits = listOfNotNull(
                        benefit.formHe.ifBlank { null },
                        benefit.discountPct?.let { "עד ${it.toInt()}%" },
                        benefit.limits,
                        benefit.onlineHe,
                        benefit.validUntil,
                    )
                    Text(bits.joinToString(" · "), style = MaterialTheme.typography.bodyLarge)
                    benefit.url?.let { url -> TextButton(onClick = { openHttp(context, url) }) { Text("לפרטים") } }
                }
            }
        } else {
            LazyColumn(Modifier.weight(1f)) {
                items(suggestions, key = { it.chainId.ifBlank { it.nameHe } }) { item ->
                    val fresh = (item.firstSeenAt ?: 0L) > dotFloor
                    TextButton(onClick = { chosen = item; query = item.nameHe }) {
                        Text(item.nameHe + if (fresh) " · חדש" else "")
                    }
                }
            }
            if (query.isNotBlank() && suggestions.isEmpty() && !model.loading) {
                Text("לא מצאתי הטבה ידועה ברשת הזאת")
            }
        }
        Text("עוד אין נתונים על MAX וישראכרט", style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 8.dp))
    }
}

private fun readSign(context: android.content.Context, uri: Uri): String {
    val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: return ""
    val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return ""
    val latin = runCatching {
        val image = InputImage.fromBitmap(bitmap, 0)
        kotlinx.coroutines.runBlocking(Dispatchers.IO) {
            TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS).process(image).await().text
        }
    }.getOrDefault("")
    val hebrew = runCatching { tesseractText(context, bitmap) }.getOrDefault("")
    bitmap.recycle()
    return "$latin $hebrew"
}

private fun tesseractText(context: android.content.Context, bitmap: android.graphics.Bitmap): String {
    val root = File(context.filesDir, "tesseract")
    val dir = File(root, "tessdata").apply { mkdirs() }
    listOf("heb.traineddata", "eng.traineddata").forEach { name ->
        val out = File(dir, name)
        if (!out.exists()) context.assets.open("tessdata/$name").use { input -> out.outputStream().use { input.copyTo(it) } }
    }
    val api = TessBaseAPI()
    return try {
        if (!api.init(root.absolutePath, "heb+eng")) return ""
        api.setImage(bitmap)
        api.utF8Text.orEmpty()
    } finally {
        api.recycle()
    }
}
