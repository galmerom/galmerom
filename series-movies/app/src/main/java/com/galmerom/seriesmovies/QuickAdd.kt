package com.galmerom.seriesmovies

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.util.Locale

/**
 * Quick add (SPEC 6.3): live TMDB search in Hebrew and English, voice dictation
 * in Hebrew, one large note field, free vertical scrolling (never squeezed
 * into one screen height).
 */
@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun QuickAddScreen(controller: AppController, screen: Screen.QuickAdd) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var query by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<TmdbSearchResult>>(emptyList()) }
    var searching by remember { mutableStateOf(false) }
    var searchError by remember { mutableStateOf<String?>(null) }
    var selected by remember { mutableStateOf<TmdbSearchResult?>(null) }
    var manualTitle by remember { mutableStateOf("") }
    var manualType by remember { mutableStateOf(TitleType.SERIES) }
    var showManual by remember { mutableStateOf(false) }

    var status by remember { mutableStateOf(WatchStatus.WANT) }
    var rating by remember { mutableStateOf<Double?>(null) }
    var seasonText by remember { mutableStateOf("") }
    var episodeText by remember { mutableStateOf("") }
    // The single note field (6.3): large, multi-line, grows with the text.
    var note by remember { mutableStateOf("") }
    var recommendedBy by remember { mutableStateOf("") }
    var dropReason by remember { mutableStateOf("") }
    var voiceMessage by remember { mutableStateOf<String?>(null) }
    var micDenied by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }

    fun applyVoiceText(text: String) {
        val parsed = VoiceParser.parse(text)
        fun apply(result: VoiceParseResult) {
            if (result.titleQuery.isNotBlank()) query = result.titleQuery
            result.status?.let { status = it }
            result.season?.let { seasonText = it.toString() }
            result.episode?.let { episodeText = it.toString() }
            result.rating?.let { rating = it }
            result.recommendedBy?.let { recommendedBy = it }
            result.dropReason?.let { dropReason = it }
            // One note field only: the dictation itself is the note when nothing else was said.
            note = result.note.ifBlank { text }
            voiceMessage = "שמעתי: «$text»"
        }
        if (parsed.needsServerParse) {
            scope.launch {
                runCatching { controller.voiceParser.parse(text) }
                    .onSuccess { apply(it) }
                    .onFailure { error ->
                        apply(parsed)
                        voiceMessage = "שמעתי: «$text». לא הצלחתי לפענח את שם הכותר — " +
                            "אפשר לבחור אותו מהחיפוש או להוסיף ידנית."
                        if (error !is TmdbUnavailableException) {
                            ErrorReporter.report(context, error, "voice_parse_server")
                        }
                    }
            }
        } else {
            apply(parsed)
        }
    }

    val speechLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val spoken = result.data
                ?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
                ?.firstOrNull()
            if (!spoken.isNullOrBlank()) {
                applyVoiceText(spoken)
            } else {
                voiceMessage = "לא שמעתי כלום. נסה שוב או הקלד את שם הכותר."
            }
        }
    }

    fun launchSpeech() {
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "he-IL")
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "he-IL")
            putExtra(RecognizerIntent.EXTRA_PROMPT, "אמור שם של סדרה או סרט, ומה חשבת עליו")
        }
        runCatching { speechLauncher.launch(intent) }
            .onFailure { error ->
                voiceMessage = "ההכתבה הקולית לא זמינה במכשיר הזה."
                ErrorReporter.report(context, error, "speech_recognizer_launch")
            }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            micDenied = false
            launchSpeech()
        } else {
            micDenied = true
            voiceMessage = "בלי הרשאת מיקרופון אי אפשר להכתיב. אפשר לאשר בהגדרות."
        }
    }

    fun startVoice() {
        val granted = ContextCompat.checkSelfPermission(
            context, Manifest.permission.RECORD_AUDIO,
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) launchSpeech() else permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
    }

    LaunchedEffect(Unit) {
        when {
            !screen.voiceText.isNullOrBlank() -> applyVoiceText(screen.voiceText)
            screen.startVoice -> startVoice()
        }
    }

    // Live search: 300ms after typing stops, Hebrew first, English fallback (6.3).
    LaunchedEffect(query) {
        if (query.trim().length < 2) {
            results = emptyList()
            return@LaunchedEffect
        }
        delay(300)
        searching = true
        searchError = null
        runCatching {
            val hebrew = controller.tmdb.search(query.trim(), "he-IL")
            if (hebrew.isNotEmpty()) hebrew else controller.tmdb.search(query.trim(), "en-US")
        }.onSuccess { results = it }
            .onFailure { error ->
                searchError = (error as? TmdbUnavailableException)?.message
                    ?: ServerFunctionConfig.OFFLINE_MESSAGE_HE
                if (error !is TmdbUnavailableException) {
                    ErrorReporter.report(context, error, "tmdb_search_quick_add")
                }
            }
        searching = false
    }

    val existing = selected?.let { controller.itemByKey(it.tmdbKey) }

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it; selected = null },
                label = { Text("חפש סדרה או סרט (עברית או אנגלית)") },
                modifier = Modifier.weight(1f),
                singleLine = true,
            )
            Button(
                onClick = { startVoice() },
                shape = RoundedCornerShape(14.dp),
            ) {
                Icon(Icons.Filled.Mic, contentDescription = null)
                Text(" הכתבה", maxLines = 1, softWrap = false)
            }
        }
        voiceMessage?.let { Text(it, style = MaterialTheme.typography.bodyLarge) }
        if (micDenied) {
            SecondaryActionButton("פתח הגדרות", onClick = {
                runCatching {
                    context.startActivity(
                        Intent(
                            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                            Uri.parse("package:" + context.packageName),
                        ),
                    )
                }.onFailure { ErrorReporter.report(context, it, "open_app_settings") }
            })
        }
        if (searching) Text("מחפש…")
        searchError?.let { error ->
            ErrorMessage(error)
            SecondaryActionButton("הוסף ידנית בלי חיפוש", onClick = {
                showManual = true
                manualTitle = query
            })
        }
        if (query.trim().length >= 2 && !searching && results.isEmpty() && searchError == null) {
            Text("לא נמצאו תוצאות לשם הזה.")
            SecondaryActionButton("הוסף ידנית", onClick = {
                showManual = true
                manualTitle = query
            })
        }

        results.forEach { result ->
            val already = controller.itemByKey(result.tmdbKey)
            Row(
                modifier = Modifier.fillMaxWidth()
                    .background(
                        if (selected?.tmdbKey == result.tmdbKey) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            MaterialTheme.colorScheme.surface
                        },
                        RoundedCornerShape(12.dp),
                    )
                    .padding(10.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                PosterImage(
                    result.posterPath, result.displayTitle,
                    Modifier.size(width = 56.dp, height = 84.dp),
                    onClick = { selected = result },
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(bidi(result.displayTitle), fontWeight = FontWeight.Bold)
                    if (result.titleEn.isNotBlank() && result.titleEn != result.displayTitle) {
                        Text(bidi(result.titleEn), style = MaterialTheme.typography.bodyMedium)
                    }
                    Text(
                        listOfNotNull(result.type.hebrew, result.year?.toString())
                            .joinToString(" · "),
                    )
                    if (already != null) {
                        Text("כבר ברשימה שלך", color = StatusColors.watched, fontWeight = FontWeight.Bold)
                    }
                }
                if (already != null) {
                    SecondaryActionButton("פתח", onClick = { controller.openDetails(already) })
                } else {
                    SecondaryActionButton(
                        if (selected?.tmdbKey == result.tmdbKey) "נבחר" else "בחר",
                        onClick = { selected = result },
                    )
                }
            }
        }

        if (showManual) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SectionTitle("הוספה ידנית")
                OutlinedTextField(
                    value = manualTitle,
                    onValueChange = { manualTitle = it },
                    label = { Text("שם הכותר") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    SoftChip(
                        selected = manualType == TitleType.SERIES,
                        label = "סדרה",
                        onClick = { manualType = TitleType.SERIES },
                    )
                    SoftChip(
                        selected = manualType == TitleType.MOVIE,
                        label = "סרט",
                        onClick = { manualType = TitleType.MOVIE },
                    )
                }
            }
        }

        if (selected != null || showManual) {
            SectionCard {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                SectionTitle(
                    "פרטי ההוספה — " +
                        (selected?.displayTitle ?: manualTitle.ifBlank { "כותר חדש" }),
                )
                Text("סטטוס", fontWeight = FontWeight.Bold)
                StatusDropdown(
                    current = status,
                    options = statusesFor(selected?.type ?: manualType),
                    onSelect = { status = it },
                )
                RatingPicker(rating = rating, onRatingChange = { rating = it })
                if ((selected?.type ?: manualType) == TitleType.SERIES) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = seasonText,
                            onValueChange = { seasonText = it.filter { c -> c.isDigit() } },
                            label = { Text("עונה") },
                            modifier = Modifier.weight(1f),
                            singleLine = true,
                        )
                        OutlinedTextField(
                            value = episodeText,
                            onValueChange = { episodeText = it.filter { c -> c.isDigit() } },
                            label = { Text("פרק (אופציונלי)") },
                            modifier = Modifier.weight(1f),
                            singleLine = true,
                        )
                    }
                }
                if (status == WatchStatus.WANT) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("מי המליץ לי", fontWeight = FontWeight.Bold)
                        ChipFlow(
                            options = listOf("תרבותי", "חבר", "כתבה"),
                            selected = recommendedBy.ifBlank { null },
                            onSelect = { recommendedBy = it ?: "" },
                        )
                        OutlinedTextField(
                            value = recommendedBy,
                            onValueChange = { recommendedBy = it },
                            label = { Text("מי המליץ לי (אופציונלי)") },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                        )
                    }
                }
                if (status == WatchStatus.DROPPED) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("למה פרשתי?", fontWeight = FontWeight.Bold)
                        ChipFlow(
                            options = listOf("משעמם", "מצמרר מדי", "לא התחברתי"),
                            selected = dropReason.ifBlank { null },
                            onSelect = { dropReason = it ?: "" },
                        )
                        OutlinedTextField(
                            value = dropReason,
                            onValueChange = { dropReason = it },
                            label = { Text("סיבת פרישה") },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                        )
                    }
                }
                // The one and only note field, large (5-6 lines) and growing (6.3).
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("הערה (מההקלטה)") },
                    modifier = Modifier.fillMaxWidth().height(170.dp),
                    minLines = 6,
                )
                PrimaryActionButton(
                    if (saving) "שומר…" else "שמירה",
                    onClick = {
                        if (saving) return@PrimaryActionButton
                        val now = System.currentTimeMillis()
                        val today = LocalDate.now()
                        val base = selected?.toTitleItem(status, now) ?: run {
                            val title = manualTitle.trim()
                            if (title.isBlank()) {
                                controller.toast("כתוב שם של כותר קודם")
                                return@PrimaryActionButton
                            }
                            TitleItem(
                                tmdbKey = "manual_" + title.lowercase(Locale.ROOT)
                                    .replace(Regex("[^\\p{L}\\p{N}]+"), "_"),
                                type = manualType,
                                titleHe = title,
                                status = status,
                                source = "app",
                                createdAt = now,
                                updatedAt = now,
                            )
                        }
                        if (existing != null) {
                            controller.openDetails(existing)
                            return@PrimaryActionButton
                        }
                        saving = true
                        scope.launch {
                            var item = base.copy(
                                status = status,
                                rating = rating,
                                season = seasonText.toIntOrNull(),
                                episode = episodeText.toIntOrNull(),
                                notes = note.trim(),
                                recommendedBy = recommendedBy.ifBlank { null },
                                dropReason = dropReason.ifBlank { null },
                                watchedMonth = if (status == WatchStatus.WATCHED) {
                                    today.monthValue
                                } else {
                                    null
                                },
                                watchedYear = if (status == WatchStatus.WATCHED) {
                                    today.year
                                } else {
                                    null
                                },
                                source = if (screen.startVoice || screen.voiceText != null) {
                                    "voice"
                                } else {
                                    "app"
                                },
                                updatedAt = now,
                            )
                            // Best-effort enrichment; failure never blocks saving.
                            if (item.tmdbId > 0) {
                                runCatching {
                                    val details = controller.tmdb.details(item.type, item.tmdbId)
                                    item = item.copy(
                                        overviewHe = item.overviewHe.ifBlank { details.overviewHe },
                                        genres = item.genres.ifEmpty { details.genres },
                                        tmdbStatus = details.tmdbStatus,
                                        seriesType = details.seriesType,
                                        seasonsCount = details.seasonsCount,
                                        episodesCount = details.episodesCount,
                                        episodeRuntime = details.episodeRuntime,
                                        movieRuntime = details.movieRuntime,
                                        creators = details.creators,
                                        nextSeasonNumber = details.nextSeasonNumber,
                                        nextSeasonAirDate = details.nextSeasonAirDate,
                                        cast = controller.tmdb.credits(item.type, item.tmdbId),
                                        providersIL = controller.tmdb.watchProvidersIl(
                                            item.type, item.tmdbId,
                                        ),
                                        trailerKey = controller.tmdb.trailerKey(
                                            item.type, item.tmdbId,
                                        ),
                                    )
                                }.onFailure { error ->
                                    if (error !is TmdbUnavailableException) {
                                        ErrorReporter.report(context, error, "tmdb_enrich_add")
                                    }
                                }
                            }
                            controller.saveItem(
                                item,
                                listOf("status", "rating", "notes"),
                                "«" + item.displayTitle + "» נוסף לרשימה",
                            )
                            saving = false
                            controller.back()
                        }
                    },
                    modifier = Modifier.fillMaxWidth().height(56.dp),
                )
            }
            }
        }
        Box(modifier = Modifier.navigationBarsPadding())
    }
}
