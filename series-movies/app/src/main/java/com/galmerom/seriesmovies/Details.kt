package com.galmerom.seriesmovies

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import java.time.LocalDate

// ---------------------------------------------------------------- title details (6.1)

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun TitleDetailsScreen(controller: AppController, screen: Screen.Details) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val initial = controller.itemByKey(screen.tmdbKey) ?: screen.draft
    if (initial == null) {
        EmptyMessage("הכותר לא נמצא ברשימה.")
        return
    }
    var item by remember(screen.tmdbKey) { mutableStateOf(initial) }
    var showDelete by remember { mutableStateOf(false) }
    var showShare by remember { mutableStateOf(false) }
    var showSeasonUpdate by remember { mutableStateOf(false) }
    var showWatchedDate by remember { mutableStateOf(false) }
    var editingNotes by remember { mutableStateOf(false) }
    var notesDraft by remember(screen.tmdbKey) { mutableStateOf(initial.notes) }
    var sharonDraft by remember(screen.tmdbKey) { mutableStateOf(initial.sharonOpinion ?: "") }
    var tarbutiExpanded by remember { mutableStateOf(false) }
    var secondChanceQuestion by remember { mutableStateOf("") }

    fun update(updated: TitleItem, changed: List<String>, toast: String? = null) {
        val stamped = updated.copy(updatedAt = System.currentTimeMillis())
        item = stamped
        controller.saveItem(stamped, changed, toast)
    }

    // Enrich from TMDB (through the server function) when data is missing.
    LaunchedEffect(screen.tmdbKey) {
        if (item.tmdbId <= 0) return@LaunchedEffect
        if (item.cast.isNotEmpty() && !item.providersIL.isEmpty && item.trailerKey != null) {
            return@LaunchedEffect
        }
        runCatching {
            var enriched = item
            val details = controller.tmdb.details(item.type, item.tmdbId)
            enriched = enriched.copy(
                titleHe = enriched.titleHe.ifBlank { details.titleHe },
                titleEn = enriched.titleEn.ifBlank { details.titleEn },
                originalTitle = enriched.originalTitle.ifBlank { details.originalTitle },
                year = enriched.year ?: details.year,
                yearEnd = enriched.yearEnd ?: details.yearEnd,
                posterPath = enriched.posterPath ?: details.posterPath,
                backdropPath = enriched.backdropPath ?: details.backdropPath,
                overviewHe = enriched.overviewHe.ifBlank { details.overviewHe },
                genres = enriched.genres.ifEmpty { details.genres },
                tmdbStatus = enriched.tmdbStatus ?: details.tmdbStatus,
                seriesType = enriched.seriesType ?: details.seriesType,
                seasonsCount = enriched.seasonsCount ?: details.seasonsCount,
                episodesCount = enriched.episodesCount ?: details.episodesCount,
                episodeRuntime = enriched.episodeRuntime ?: details.episodeRuntime,
                movieRuntime = enriched.movieRuntime ?: details.movieRuntime,
                creators = enriched.creators.ifEmpty { details.creators },
                nextSeasonNumber = enriched.nextSeasonNumber ?: details.nextSeasonNumber,
                nextSeasonAirDate = enriched.nextSeasonAirDate ?: details.nextSeasonAirDate,
            )
            if (enriched.cast.isEmpty()) {
                enriched = enriched.copy(
                    cast = controller.tmdb.credits(item.type, item.tmdbId),
                )
            }
            if (enriched.providersIL.isEmpty) {
                enriched = enriched.copy(
                    providersIL = controller.tmdb.watchProvidersIl(item.type, item.tmdbId),
                )
            }
            if (enriched.trailerKey == null) {
                enriched = enriched.copy(
                    trailerKey = controller.tmdb.trailerKey(item.type, item.tmdbId),
                )
            }
            if (enriched != item) {
                item = enriched
                if (controller.itemByKey(item.tmdbKey) != null) {
                    controller.saveItem(enriched, listOf("tmdbEnrichment"))
                }
            }
        }.onFailure { error ->
            if (error !is TmdbUnavailableException) {
                ErrorReporter.report(context, error, "tmdb_enrich_details")
            }
        }
    }

    val threads = controller.threads
        .filter { it.tmdbKey == item.tmdbKey }
        .sortedByDescending { it.createdAt }

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            PosterImage(
                posterPath = item.posterPath,
                title = item.displayTitle,
                modifier = Modifier.size(width = 132.dp, height = 198.dp),
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    bidi(item.displayTitle),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                )
                val english = item.titleEn.ifBlank { item.originalTitle }
                if (english.isNotBlank() && english != item.displayTitle) {
                    Text(bidi(english), style = MaterialTheme.typography.bodyLarge)
                }
                val meta = mutableListOf(item.type.hebrew)
                item.year?.let { y ->
                    meta += if (item.yearEnd != null && item.yearEnd != y) {
                        "$y–${item.yearEnd}"
                    } else {
                        y.toString()
                    }
                }
                if (item.genres.isNotEmpty()) meta += item.genres.joinToString(", ")
                Text(meta.joinToString(" · "), style = MaterialTheme.typography.bodyLarge)
                TagRow(titleTags(item))
                TmdbTags.durationText(item)?.let {
                    Text(it, style = MaterialTheme.typography.bodyLarge)
                }
                if (item.hasNewSeasonTag) {
                    SecondaryActionButton("ראיתי שיוצאת עונה חדשה", onClick = {
                        update(
                            item.copy(
                                newSeasonAvailable = item.newSeasonAvailable?.copy(seen = true),
                            ),
                            listOf("newSeasonAvailable"),
                        )
                    })
                }
            }
        }

        RatingPicker(
            rating = item.rating,
            onRatingChange = { update(item.copy(rating = it), listOf("rating")) },
        )
        Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("חודש ושנת צפייה:", fontWeight = FontWeight.Bold)
            SecondaryActionButton(
                HebrewDates.monthYear(item.watchedMonth, item.watchedYear) ?: "לא נרשם — לחץ להוספה",
                onClick = { showWatchedDate = true },
            )
        }

        SectionTitle("סטטוס")
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            statusesFor(item.type).forEach { status ->
                FilterChip(
                    selected = item.status == status,
                    onClick = {
                        val now = LocalDate.now()
                        update(
                            item.copy(
                                status = status,
                                watchedMonth = if (status == WatchStatus.WATCHED) {
                                    item.watchedMonth ?: now.monthValue
                                } else {
                                    item.watchedMonth
                                },
                                watchedYear = if (status == WatchStatus.WATCHED) {
                                    item.watchedYear ?: now.year
                                } else {
                                    item.watchedYear
                                },
                                droppedAt = if (status == WatchStatus.DROPPED) {
                                    System.currentTimeMillis()
                                } else {
                                    item.droppedAt
                                },
                            ),
                            listOf("status"),
                        )
                    },
                    label = { Text(status.hebrew) },
                )
            }
        }

        if (item.type == TitleType.SERIES) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    progressText(item)?.let { "הגעתי ל$it" } ?: "עוד לא רשמתי לאיזו עונה הגעתי",
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.weight(1f),
                )
                SecondaryActionButton("עדכון", onClick = { showSeasonUpdate = true })
            }
        }

        // + שרון toggle and «דעת שרון» (6.6)
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = item.watchedWithSharon,
                onClick = {
                    update(
                        item.copy(watchedWithSharon = !item.watchedWithSharon),
                        listOf("watchedWithSharon"),
                    )
                },
                label = { Text(if (item.watchedWithSharon) "✓ עם שרון" else "+ שרון") },
            )
            if (item.watchedWithSharon) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OutlinedTextField(
                        value = sharonDraft,
                        onValueChange = { sharonDraft = it },
                        label = { Text("דעת שרון") },
                        modifier = Modifier.weight(1f),
                        singleLine = true,
                    )
                    SecondaryActionButton("שמור", onClick = {
                        update(
                            item.copy(sharonOpinion = sharonDraft.ifBlank { null }),
                            listOf("sharonOpinion"),
                            "דעת שרון נשמרה",
                        )
                    })
                }
            }
        }

        // ההערות שלי — the important card (6.1)
        Column(
            modifier = Modifier.fillMaxWidth()
                .background(StatusColors.notesCardBackground, RoundedCornerShape(16.dp))
                .border(2.dp, StatusColors.notesCardBorder, RoundedCornerShape(16.dp))
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "ההערות שלי",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f),
                )
                SecondaryActionButton(
                    if (editingNotes) "שמירה" else "עריכה",
                    onClick = {
                        if (editingNotes) {
                            update(item.copy(notes = notesDraft), listOf("notes"), "ההערה נשמרה")
                            editingNotes = false
                        } else {
                            notesDraft = item.notes
                            editingNotes = true
                        }
                    },
                )
            }
            if (editingNotes) {
                OutlinedTextField(
                    value = notesDraft,
                    onValueChange = { notesDraft = it },
                    label = { Text("ההערות שלי") },
                    modifier = Modifier.fillMaxWidth().height(180.dp),
                    minLines = 6,
                )
            } else {
                Text(
                    item.notes.ifBlank { "עוד לא כתבת הערה על הכותר הזה." },
                    style = MaterialTheme.typography.bodyLarge,
                )
            }
            val tarbutiReason = item.tarbutiReason
            if (!tarbutiReason.isNullOrBlank()) {
                Text(
                    "למה תרבותי המליץ: " + ReasonFormatter.stripBold(tarbutiReason),
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }

        RecommendedByEditor(item) { value ->
            update(item.copy(recommendedBy = value), listOf("recommendedBy"))
        }

        if (item.status == WatchStatus.DROPPED) {
            var dropDraft by remember(item.tmdbKey) { mutableStateOf(item.dropReason ?: "") }
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SectionTitle("למה פרשתי?")
                ChipFlow(
                    options = listOf("משעמם", "מצמרר מדי", "לא התחברתי"),
                    selected = dropDraft.ifBlank { null },
                    onSelect = { dropDraft = it ?: "" },
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = dropDraft,
                        onValueChange = { dropDraft = it },
                        label = { Text("סיבת פרישה") },
                        modifier = Modifier.weight(1f),
                    )
                    SecondaryActionButton("שמור", onClick = {
                        update(item.copy(dropReason = dropDraft.ifBlank { null }), listOf("dropReason"))
                    })
                }
            }
        }

        if (item.overviewHe.isNotBlank()) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                SectionTitle("תקציר")
                Text(item.overviewHe, style = MaterialTheme.typography.bodyLarge)
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SectionTitle("איפה לצפות בישראל")
            if (item.providersIL.isEmpty) {
                Text("לא נמצא מידע על צפייה בישראל")
            } else {
                TagRow(item.providersIL.allNames.map { it to Color(0xFF37474F) })
            }
            MoridimTag(item)
        }

        // Cast strip + «איפה ראיתי אותו?!» (6.10)
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                SectionTitle("שחקנים ובמאי")
                Box(modifier = Modifier.weight(1f))
                SecondaryActionButton("דרג שחקנים", onClick = {
                    controller.navigate(Screen.RateActors(item.tmdbKey))
                })
            }
            if (item.creators.isNotEmpty()) {
                Text(
                    "יוצרים/במאי: " + item.creators.joinToString(", ") { bidi(it.displayName) },
                    style = MaterialTheme.typography.bodyLarge,
                )
            }
            if (item.cast.isEmpty()) {
                Text("אין עדיין מידע על שחקנים. המידע יגיע כשהחיבור לשרת יופעל.")
            } else {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    items(item.cast, key = { it.id }) { member ->
                        val previous = ActorLogic.previousRating(
                            member.id, item.tmdbKey, controller.actorRatings,
                        )
                        Column(
                            modifier = Modifier.width(110.dp)
                                .clickable {
                                    controller.navigate(
                                        Screen.Actor(member.id, member.displayName, member.profilePath),
                                    )
                                },
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            ProfileImage(member.profilePath, member.displayName, Modifier.size(72.dp))
                            Text(bidi(member.displayName), fontWeight = FontWeight.Bold)
                            if (member.characterHe.isNotBlank() || member.characterEn.isNotBlank()) {
                                Text(
                                    bidi(member.characterHe.ifBlank { member.characterEn }),
                                    style = MaterialTheme.typography.bodySmall,
                                )
                            }
                            if (previous != null) {
                                TagRow(listOf(ActorLogic.badgeText(previous) to StatusColors.newSeason))
                            }
                        }
                    }
                }
            }
        }

        // «מתרבותי על הסדרה» collapsible (6.11)
        Column(
            modifier = Modifier.fillMaxWidth()
                .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(16.dp))
                .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(16.dp))
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().clickable {
                    tarbutiExpanded = !tarbutiExpanded
                    if (tarbutiExpanded) {
                        threads.filter { !it.read }.forEach { controller.markThreadRead(it) }
                        if (item.tarbutiUnread) {
                            update(item.copy(tarbutiUnread = false), listOf("tarbutiUnread"))
                        }
                    }
                },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "מתרבותי על הסדרה",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f),
                )
                if (threads.any { it.status == "answered" && !it.read }) {
                    TagRow(listOf("תשובה חדשה" to StatusColors.newBadge))
                }
                Text(if (tarbutiExpanded) "▲" else "▼")
            }
            if (tarbutiExpanded) {
                SecondaryActionButton("תזכיר לי מה היה", onClick = {
                    controller.createThread(
                        TarbutiThread(
                            tmdbKey = item.tmdbKey,
                            kind = "recap",
                            season = item.season,
                            question = "תזכיר לי מה היה בעונה הקודמת, כולל הדמויות והיחסים ביניהן, בלי ספוילרים.",
                            status = "requested",
                            createdAt = System.currentTimeMillis(),
                        ),
                        "הבקשה נשלחה לתרבותי, התשובה תופיע כאן",
                    )
                })
                OutlinedTextField(
                    value = secondChanceQuestion,
                    onValueChange = { secondChanceQuestion = it },
                    label = { Text("כדאי לתת עוד צ׳אנס? שאל שאלה מדויקת") },
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 2,
                )
                SecondaryActionButton("שאל את תרבותי", onClick = {
                    if (secondChanceQuestion.isBlank()) {
                        controller.toast("כתוב שאלה קודם")
                    } else {
                        controller.createThread(
                            TarbutiThread(
                                tmdbKey = item.tmdbKey,
                                kind = "second_chance",
                                season = item.season,
                                question = secondChanceQuestion.trim(),
                                status = "requested",
                                createdAt = System.currentTimeMillis(),
                            ),
                            "השאלה נשלחה לתרבותי, התשובה תופיע כאן",
                        )
                        secondChanceQuestion = ""
                    }
                })
                if (threads.isEmpty()) {
                    Text("עוד לא שאלת את תרבותי על הכותר הזה.")
                }
                threads.forEach { thread ->
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            when (thread.kind) {
                                "recap" -> "תזכיר לי מה היה"
                                "second_chance" -> "כדאי לתת עוד צ׳אנס?"
                                else -> "שאלה לתרבותי"
                            },
                            fontWeight = FontWeight.Bold,
                        )
                        if (thread.question.isNotBlank()) Text(thread.question)
                        if (thread.status == "answered" && thread.answerHe.isNotBlank()) {
                            ReasonBox(thread.answerHe, title = "✦ תשובת תרבותי")
                        } else {
                            Text("ממתין לתשובה מתרבותי…")
                        }
                    }
                }
            }
        }

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            SecondaryActionButton(
                if (ExternalLinks.hasTrailer(item)) "טריילר ב־YouTube" else "חפש טריילר",
                onClick = { openTrailer(context, item) },
            )
            SecondaryActionButton("מורידים", onClick = { openMoridim(context, item) })
        }
        PrimaryActionButton(
            "שתף המלצה לווטסאפ",
            onClick = { showShare = true },
            modifier = Modifier.fillMaxWidth().height(54.dp),
        )
        SecondaryActionButton("מחיקת הכותר", onClick = { showDelete = true })
        Box(modifier = Modifier.navigationBarsPadding())
    }

    if (showSeasonUpdate) {
        SeasonUpdateDialog(
            item = item,
            onDismiss = { showSeasonUpdate = false },
            onSave = { season, episode, completed, seasonRating ->
                val ratings = item.seasonRatings.toMutableMap()
                if (season != null) {
                    if (seasonRating != null) ratings[season] = seasonRating else ratings.remove(season)
                }
                update(
                    item.copy(
                        season = season,
                        episode = episode,
                        seasonCompleted = completed,
                        seasonRatings = Ratings.cleanSeasonRatings(ratings),
                    ),
                    listOf("season", "episode", "seasonRatings"),
                    "עודכן",
                )
                showSeasonUpdate = false
            },
        )
    }
    if (showWatchedDate) {
        WatchedDateDialog(
            item = item,
            onDismiss = { showWatchedDate = false },
            onSave = { month, year ->
                update(
                    item.copy(watchedMonth = month, watchedYear = year),
                    listOf("watchedMonth", "watchedYear"),
                )
                showWatchedDate = false
            },
        )
    }
    if (showDelete) {
        DeleteConfirmationDialog(
            item = item,
            onDismiss = { showDelete = false },
            onConfirm = {
                controller.deleteItem(item)
                showDelete = false
                controller.back()
            },
        )
    }
    if (showShare) {
        WhatsappShareDialog(item = item, onDismiss = { showShare = false })
    }
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun RecommendedByEditor(item: TitleItem, onSave: (String?) -> Unit) {
    var draft by remember(item.tmdbKey) { mutableStateOf(item.recommendedBy ?: "") }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionTitle("מי המליץ לי")
        ChipFlow(
            options = listOf("תרבותי", "חבר", "כתבה"),
            selected = draft.ifBlank { null },
            onSelect = { draft = it ?: "" },
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = draft,
                onValueChange = { draft = it },
                label = { Text("מי המליץ לי") },
                modifier = Modifier.weight(1f),
                singleLine = true,
            )
            SecondaryActionButton("שמור", onClick = { onSave(draft.ifBlank { null }) })
        }
    }
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun SeasonUpdateDialog(
    item: TitleItem,
    onDismiss: () -> Unit,
    onSave: (Int?, Int?, Boolean, Double?) -> Unit,
) {
    var seasonText by remember { mutableStateOf(item.season?.toString() ?: "") }
    var episodeText by remember { mutableStateOf(item.episode?.toString() ?: "") }
    var completed by remember { mutableStateOf(item.seasonCompleted) }
    val season = seasonText.toIntOrNull()
    var seasonRating by remember(season) {
        mutableStateOf(season?.let { item.seasonRatings[it] })
    }
    OpaqueAppDialog(
        title = "עדכון עונה",
        onDismiss = onDismiss,
        confirmText = "שמירה",
        dismissText = "ביטול",
        onConfirm = { onSave(season, episodeText.toIntOrNull(), completed, seasonRating) },
    ) {
        Column(
            modifier = Modifier.navigationBarsPadding().verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = seasonText,
                    onValueChange = { seasonText = it.filter { c -> c.isDigit() } },
                    label = { Text("הגעתי לעונה") },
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
            FilterChip(
                selected = completed,
                onClick = { completed = !completed },
                label = { Text("העונה הושלמה") },
            )
            Text("ציון לעונה הזאת (אופציונלי, אפשר להשאיר ריק)", fontWeight = FontWeight.Bold)
            RatingPicker(rating = seasonRating, onRatingChange = { seasonRating = it })
        }
    }
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun WatchedDateDialog(
    item: TitleItem,
    onDismiss: () -> Unit,
    onSave: (Int?, Int?) -> Unit,
) {
    val now = LocalDate.now()
    var month by remember { mutableStateOf(item.watchedMonth ?: now.monthValue) }
    var year by remember { mutableStateOf(item.watchedYear ?: now.year) }
    OpaqueAppDialog(
        title = "חודש ושנת צפייה",
        onDismiss = onDismiss,
        confirmText = "שמירה",
        dismissText = "ביטול",
        onConfirm = { onSave(month, year) },
    ) {
        Column(
            modifier = Modifier.navigationBarsPadding().verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                HebrewDates.MONTHS.forEachIndexed { index, name ->
                    FilterChip(
                        selected = month == index + 1,
                        onClick = { month = index + 1 },
                        label = { Text(name) },
                    )
                }
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SecondaryActionButton("−", onClick = { year -= 1 })
                Text(year.toString(), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                SecondaryActionButton("+", onClick = { year += 1 })
            }
        }
    }
}

// ---------------------------------------------------------------- actor screen (6.2)

@Composable
fun ActorScreen(controller: AppController, screen: Screen.Actor) {
    val rating = controller.actorRatings.firstOrNull { it.personId == screen.personId }
    val myTitles = ActorLogic.titlesOfPerson(screen.personId, controller.items)
    var more by remember(screen.personId) { mutableStateOf<List<TmdbSearchResult>>(emptyList()) }
    var moreError by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(screen.personId) {
        runCatching { controller.tmdb.personCredits(screen.personId) }
            .onSuccess { results ->
                val known = controller.items.map { it.tmdbKey }.toSet()
                more = results.filter { it.tmdbKey !in known }
            }
            .onFailure { error ->
                moreError = (error as? TmdbUnavailableException)?.message
                    ?: ServerFunctionConfig.OFFLINE_MESSAGE_HE
            }
    }

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ProfileImage(screen.profilePath ?: rating?.profilePath, screen.name, Modifier.size(96.dp))
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(bidi(screen.name), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                rating?.rating?.let {
                    Text("הציון שלי: " + Ratings.format(it) + " ★", style = MaterialTheme.typography.titleMedium)
                }
            }
        }
        if (rating != null && rating.titles.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                SectionTitle("ההערות שלי עליו")
                rating.titles.forEach { titleRating ->
                    Text(
                        buildString {
                            append(titleRating.titleHe)
                            titleRating.rating?.let { append(" — ").append(Ratings.format(it)).append(" ★") }
                            if (titleRating.note.isNotBlank()) append(": ").append(titleRating.note)
                        },
                        style = MaterialTheme.typography.bodyLarge,
                    )
                }
            }
        }
        SectionTitle("מה כבר ראית איתו/איתה")
        if (myTitles.isEmpty()) {
            Text("אין כותרים מהרשימה שלך עם השחקן הזה.")
        } else {
            myTitles.forEach { item ->
                TitleCard(item = item, onClick = { controller.openDetails(item) })
            }
        }
        SectionTitle("עוד דברים שלו/שלה עם ציון גבוה")
        when {
            moreError != null -> Text(moreError!!)
            more.isEmpty() -> Text("אין כרגע הצעות נוספות.")
            else -> more.forEach { result ->
                Row(
                    modifier = Modifier.fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(12.dp))
                        .padding(10.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    PosterImage(
                        result.posterPath, result.displayTitle,
                        Modifier.size(width = 56.dp, height = 84.dp),
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(bidi(result.displayTitle), fontWeight = FontWeight.Bold)
                        Text(
                            listOfNotNull(
                                result.type.hebrew,
                                result.year?.toString(),
                                result.tmdbRating?.let { "TMDB " + Ratings.format(it) },
                            ).joinToString(" · "),
                        )
                    }
                    SecondaryActionButton("רוצה לראות", onClick = {
                        controller.saveItem(
                            result.toTitleItem(WatchStatus.WANT, System.currentTimeMillis()),
                            listOf("status"),
                            "נוסף ל«רוצה לראות»",
                        )
                    })
                }
            }
        }
        Box(modifier = Modifier.navigationBarsPadding())
    }
}

// ---------------------------------------------------------------- rate actors (6.10)

@Composable
fun RateActorsScreen(controller: AppController, tmdbKey: String) {
    val item = controller.itemByKey(tmdbKey)
    if (item == null) {
        EmptyMessage("הכותר לא נמצא ברשימה.")
        return
    }
    var cast by remember(tmdbKey) { mutableStateOf(item.cast) }
    var loadError by remember { mutableStateOf<String?>(null) }
    var characterQuery by remember { mutableStateOf("") }
    var showCharacterSearch by remember { mutableStateOf(false) }

    LaunchedEffect(tmdbKey) {
        if (cast.isEmpty() && item.tmdbId > 0) {
            runCatching { controller.tmdb.credits(item.type, item.tmdbId) }
                .onSuccess { loaded ->
                    cast = loaded
                    if (loaded.isNotEmpty()) {
                        controller.saveItem(item.copy(cast = loaded), listOf("cast"))
                    }
                }
                .onFailure { error ->
                    loadError = (error as? TmdbUnavailableException)?.message
                        ?: ServerFunctionConfig.OFFLINE_MESSAGE_HE
                }
        }
    }

    val visibleCast = if (characterQuery.isBlank()) {
        cast
    } else {
        ActorLogic.findByCharacter(cast, characterQuery)
    }

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text(
            "דירוג שחקנים — " + item.displayTitle,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
        )
        SecondaryActionButton(
            if (showCharacterSearch) "סגור חיפוש דמות" else "+ חפש דמות משנה",
            onClick = { showCharacterSearch = !showCharacterSearch },
        )
        if (showCharacterSearch) {
            OutlinedTextField(
                value = characterQuery,
                onValueChange = { characterQuery = it },
                label = { Text("שם הדמות…") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
            )
        }
        when {
            loadError != null && cast.isEmpty() -> ErrorMessage(loadError!!)
            cast.isEmpty() -> EmptyMessage("טוען את רשימת השחקנים…")
            visibleCast.isEmpty() -> EmptyMessage("לא נמצאה דמות בשם הזה בכותר הזה.")
            else -> visibleCast.forEach { member ->
                ActorRatingRow(controller, item, member)
            }
        }
        Box(modifier = Modifier.navigationBarsPadding())
    }
}

@Composable
private fun ActorRatingRow(controller: AppController, item: TitleItem, member: CastMember) {
    val existing = controller.actorRatings.firstOrNull { it.personId == member.id }
    val existingTitle = existing?.titles?.firstOrNull { it.tmdbKey == item.tmdbKey }
    var rating by remember(member.id, item.tmdbKey) { mutableStateOf(existingTitle?.rating ?: existing?.rating) }
    var note by remember(member.id, item.tmdbKey) { mutableStateOf(existingTitle?.note ?: "") }
    val previous = ActorLogic.previousRating(member.id, item.tmdbKey, controller.actorRatings)

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ProfileImage(member.profilePath, member.displayName, Modifier.size(64.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(bidi(member.displayName), fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                    val character = member.characterHe.ifBlank { member.characterEn }
                    if (character.isNotBlank()) {
                        Text(bidi(character), style = MaterialTheme.typography.bodyMedium)
                    }
                    if (member.roleHe.isNotBlank()) {
                        Text(member.roleHe, style = MaterialTheme.typography.bodySmall)
                    }
                    if (previous != null) {
                        TagRow(listOf(ActorLogic.badgeText(previous) to StatusColors.newSeason))
                    }
                }
            }
            RatingPicker(rating = rating, onRatingChange = { rating = it })
            OutlinedTextField(
                value = note,
                onValueChange = { note = it },
                label = { Text("הערה קצרה (אופציונלי)") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
            )
            PrimaryActionButton("שמור ציון לשחקן", onClick = {
                val now = System.currentTimeMillis()
                val titles = (existing?.titles ?: emptyList())
                    .filter { it.tmdbKey != item.tmdbKey } + ActorTitleRating(
                    tmdbKey = item.tmdbKey,
                    titleHe = item.displayTitle,
                    characterHe = member.characterHe,
                    characterEn = member.characterEn,
                    roleHe = member.roleHe,
                    rating = rating,
                    note = note.trim(),
                    updatedAt = now,
                )
                controller.saveActorRating(
                    ActorRating(
                        personId = member.id,
                        nameHe = member.nameHe,
                        nameEn = member.nameEn,
                        profilePath = member.profilePath,
                        rating = rating ?: existing?.rating,
                        titles = titles,
                        updatedAt = now,
                    ),
                )
                controller.toast("הציון של " + member.displayName + " נשמר")
            })
        }
    }
}

// ---------------------------------------------------------------- my actors

@Composable
fun MyActorsScreen(controller: AppController) {
    val actors = ActorLogic.myActors(controller.actorRatings)
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (actors.isEmpty()) {
            EmptyMessage("עוד לא דירגת שחקנים. פתח כותר ולחץ על «דרג שחקנים».")
        }
        actors.forEach { actor ->
            val myTitles = ActorLogic.titlesOfPerson(actor.personId, controller.items)
            val seriesCount = myTitles.count { it.type == TitleType.SERIES }
            val movieCount = myTitles.count { it.type != TitleType.SERIES }
            Card(
                modifier = Modifier.fillMaxWidth().clickable {
                    controller.navigate(Screen.Actor(actor.personId, actor.displayName, actor.profilePath))
                },
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(14.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ProfileImage(actor.profilePath, actor.displayName, Modifier.size(72.dp))
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(bidi(actor.displayName), fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                        val best = actor.rating
                            ?: actor.titles.mapNotNull { it.rating }.maxOrNull()
                        if (best != null) {
                            Text("הציון שלי: " + Ratings.format(best) + " ★")
                        }
                        val counts = mutableListOf<String>()
                        if (seriesCount > 0) counts += "$seriesCount סדרות"
                        if (movieCount > 0) counts += "$movieCount סרטים"
                        if (counts.isNotEmpty()) Text(counts.joinToString(" · "))
                        if (myTitles.isNotEmpty()) {
                            Text(myTitles.joinToString(", ") { it.displayTitle })
                        }
                    }
                }
            }
        }
        Box(modifier = Modifier.navigationBarsPadding())
    }
}

// ---------------------------------------------------------------- stats (6.13)

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun StatsScreen(controller: AppController) {
    val context = LocalContext.current
    var topCount by remember { mutableStateOf(5) }
    var year by remember { mutableStateOf(LocalDate.now().year) }
    val top = Statistics.top(controller.items, topCount)
    val (seriesThisYear, moviesThisYear) = Statistics.watchedInYear(controller.items, year)
    val recommenders = Statistics.recommenderReliability(controller.items)
    val dropped = Statistics.dropped(controller.items)

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                SectionTitle("הטופ שלי")
                Box(modifier = Modifier.weight(1f))
                FilterChip(
                    selected = topCount == 5,
                    onClick = { topCount = 5 },
                    label = { Text("טופ 5") },
                )
                FilterChip(
                    selected = topCount == 10,
                    onClick = { topCount = 10 },
                    label = { Text("טופ 10") },
                )
            }
            if (top.isEmpty()) {
                Text("עוד אין כותרים עם ציון.")
            }
            top.forEachIndexed { index, item ->
                Row(
                    modifier = Modifier.fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(12.dp))
                        .clickable { controller.openDetails(item) }
                        .padding(10.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        (index + 1).toString(),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                    )
                    PosterImage(item.posterPath, item.displayTitle, Modifier.size(width = 48.dp, height = 72.dp))
                    Text(bidi(item.displayTitle), modifier = Modifier.weight(1f), fontWeight = FontWeight.Bold)
                    Text(Ratings.format(item.rating) + " ★", style = MaterialTheme.typography.titleMedium)
                }
            }
            if (top.isNotEmpty()) {
                PrimaryActionButton("שתף את הטופ שלי", onClick = {
                    shareTextToWhatsapp(context, WhatsappShare.topText(top), "שתף את הטופ שלי")
                })
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            SectionTitle("כמה ראיתי השנה")
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SecondaryActionButton("−", onClick = { year -= 1 })
                Text(year.toString(), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                SecondaryActionButton("+", onClick = { year += 1 })
            }
            Text(
                "$seriesThisYear סדרות · $moviesThisYear סרטים",
                style = MaterialTheme.typography.bodyLarge,
            )
        }

        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            SectionTitle("אמינות ממליצים")
            if (recommenders.isEmpty()) {
                Text("עוד אין נתונים על ממליצים.")
            }
            recommenders.forEach { stats ->
                Text(
                    buildString {
                        append(stats.name).append(": ").append(stats.count).append(" כותרים")
                        stats.averageRating?.let {
                            append(" · ממוצע הציונים שלי ")
                                .append(Ratings.format(Ratings.snap(it)))
                        }
                    },
                    style = MaterialTheme.typography.bodyLarge,
                )
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            SectionTitle("פרשתי")
            if (dropped.isEmpty()) {
                Text("לא פרשת מאף כותר.")
            }
            dropped.forEach { item ->
                TitleCard(item = item, onClick = { controller.openDetails(item) })
            }
        }

        SecondaryActionButton("השחקנים שלי", onClick = {
            controller.navigate(Screen.MyActors)
        })
        Box(modifier = Modifier.navigationBarsPadding())
    }
}

// ---------------------------------------------------------------- returning soon (6.14)

@Composable
fun ReturningScreen(controller: AppController) {
    val today = LocalDate.now().toString()
    val returning = ReturningSoon.list(controller.items, today)
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (returning.isEmpty()) {
            EmptyMessage("אין סדרות עם תאריך עלייה מתוכנן לעונה הבאה.")
        }
        returning.forEach { item ->
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                TitleCard(item = item, onClick = { controller.openDetails(item) })
                val airDate = item.nextSeasonAirDate ?: ""
                Text(
                    buildString {
                        item.nextSeasonNumber?.let { append("עונה ").append(it).append(" · ") }
                        append(ReturningSoon.monthYearHe(airDate))
                    },
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Bold,
                )
                SecondaryActionButton("תזכיר לי מה היה", onClick = {
                    controller.createThread(
                        TarbutiThread(
                            tmdbKey = item.tmdbKey,
                            kind = "recap",
                            season = item.season,
                            question = "תזכיר לי מה היה בעונה הקודמת, כולל הדמויות והיחסים ביניהן, בלי ספוילרים.",
                            status = "requested",
                            createdAt = System.currentTimeMillis(),
                        ),
                        "הבקשה נשלחה לתרבותי, התשובה תופיע בפרטי הסדרה",
                    )
                })
            }
        }
        Box(modifier = Modifier.navigationBarsPadding())
    }
}
