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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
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
        // Dark navy header (mockup 02): poster, title, meta, status pill.
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = StatusColors.navyHeader),
            elevation = CardDefaults.cardElevation(defaultElevation = 4.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(16.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                PosterImage(
                    posterPath = item.posterPath,
                    title = item.displayTitle,
                    modifier = Modifier.size(width = 110.dp, height = 165.dp),
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        bidi(item.displayTitle),
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                    )
                    val english = item.titleEn.ifBlank { item.originalTitle }
                    if (english.isNotBlank() && english != item.displayTitle) {
                        Text(
                            bidi(english),
                            style = MaterialTheme.typography.bodyLarge,
                            color = Color.White.copy(alpha = 0.85f),
                        )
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
                    Text(
                        meta.joinToString(" · "),
                        style = MaterialTheme.typography.bodyLarge,
                        color = Color.White.copy(alpha = 0.85f),
                    )
                    TagRow(titleTags(item))
                    TmdbTags.durationText(item)?.let {
                        Text(
                            it,
                            style = MaterialTheme.typography.bodyLarge,
                            color = Color.White.copy(alpha = 0.85f),
                        )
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
        }

        // Rating + watch date tiles in one white card (mockup 02, fix 8).
        SectionCard {
            RatingPicker(
                rating = item.rating,
                onRatingChange = { update(item.copy(rating = it), listOf("rating")) },
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    Icons.Filled.CalendarMonth,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                )
                Text("צפיתי ב:", fontWeight = FontWeight.Bold)
                SecondaryActionButton(
                    HebrewDates.monthYear(item.watchedMonth, item.watchedYear)
                        ?: "לא נרשם — לחץ להוספה",
                    onClick = { showWatchedDate = true },
                )
            }
        }

        SectionCard(title = "סטטוס והתקדמות") {
            StatusDropdown(
                current = item.status,
                options = statusesFor(item.type),
                onSelect = { status ->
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
            )
            if (item.type == TitleType.SERIES) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        progressText(item)?.let { "הגעתי ל$it" }
                            ?: "עוד לא רשמתי לאיזו עונה הגעתי",
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.weight(1f),
                    )
                    SecondaryActionButton("עדכון", onClick = { showSeasonUpdate = true })
                }
            }
            // Compact «+ שרון» toggle (mockup 02).
            SoftChip(
                selected = item.watchedWithSharon,
                label = if (item.watchedWithSharon) "עם שרון" else "+ שרון",
                icon = if (item.watchedWithSharon) Icons.Filled.Check else null,
                onClick = {
                    update(
                        item.copy(watchedWithSharon = !item.watchedWithSharon),
                        listOf("watchedWithSharon"),
                    )
                },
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
            SectionCard(title = "תקציר") {
                Text(item.overviewHe, style = MaterialTheme.typography.bodyLarge)
            }
        }

        SectionCard(title = "איפה לצפות בישראל") {
            if (item.providersIL.isEmpty) {
                Text("לא נמצא מידע על צפייה בישראל")
            } else {
                TagRow(item.providersIL.allNames.map { it to Color(0xFF37474F) })
            }
            MoridimTag(item)
        }

        // Cast strip + «איפה ראיתי אותו?!» (6.10)
        SectionCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                SectionTitle("שחקנים")
                Box(modifier = Modifier.weight(1f))
                PrimaryActionButton("דרג שחקנים", onClick = {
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
                Icon(
                    Icons.Filled.AutoAwesome,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                )
                Text(
                    "מתרבותי על הסדרה",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f),
                )
                if (threads.any { it.status == "answered" && !it.read }) {
                    TagRow(listOf("תשובה חדשה" to StatusColors.newBadge))
                }
                Icon(
                    if (tarbutiExpanded) {
                        Icons.Filled.KeyboardArrowUp
                    } else {
                        Icons.Filled.KeyboardArrowDown
                    },
                    contentDescription = if (tarbutiExpanded) "סגור" else "פתח",
                )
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
                            ReasonBox(thread.answerHe, title = "תשובת תרבותי")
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
        WhatsappButton(
            "שתף המלצה לווטסאפ",
            onClick = { showShare = true },
            modifier = Modifier.fillMaxWidth(),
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
            SoftChip(
                selected = completed,
                label = "העונה הושלמה",
                icon = if (completed) Icons.Filled.Check else null,
                onClick = { completed = !completed },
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
            var monthMenuOpen by remember { mutableStateOf(false) }
            Box {
                Surface(
                    modifier = Modifier.clip(RoundedCornerShape(14.dp))
                        .clickable { monthMenuOpen = true },
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Filled.CalendarMonth, contentDescription = null)
                        Text(
                            HebrewDates.MONTHS[month - 1],
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            softWrap = false,
                        )
                        Icon(Icons.Filled.KeyboardArrowDown, contentDescription = "בחירת חודש")
                    }
                }
                DropdownMenu(
                    expanded = monthMenuOpen,
                    onDismissRequest = { monthMenuOpen = false },
                ) {
                    HebrewDates.MONTHS.forEachIndexed { index, name ->
                        DropdownMenuItem(
                            text = { Text(name, maxLines = 1, softWrap = false) },
                            leadingIcon = if (month == index + 1) {
                                { Icon(Icons.Filled.Check, contentDescription = null) }
                            } else {
                                null
                            },
                            onClick = {
                                month = index + 1
                                monthMenuOpen = false
                            },
                        )
                    }
                }
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SecondaryActionButton("−", onClick = { year -= 1 })
                Text(
                    year.toString(),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                )
                SecondaryActionButton("+", onClick = { year += 1 })
            }
        }
    }
}

// ---------------------------------------------------------------- actor screen (6.2)

@Composable
fun ActorScreen(controller: AppController, screen: Screen.Actor) {
    val rating = controller.actorRatings.firstOrNull { it.personId == screen.personId }
    var profileRating by remember(screen.personId, rating?.personId) {
        mutableStateOf(rating?.rating)
    }
    var profileNote by remember(screen.personId, rating?.personId) {
        mutableStateOf(rating?.note ?: "")
    }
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
                rating?.rating?.let { RatingPill(it) }
            }
        }
        // Rate the actor directly on the profile (079 section 4).
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            RatingPicker(rating = profileRating, onRatingChange = { newRating ->
                profileRating = newRating
                controller.saveActorRating(
                    ActorLogic.profileRatingOnlySave(
                        existing = rating,
                        personId = screen.personId,
                        name = screen.name,
                        profilePath = screen.profilePath,
                        rating = newRating,
                        nowMillis = System.currentTimeMillis(),
                    ),
                )
                controller.toast("הציון של " + screen.name + " נשמר")
            })
            OutlinedTextField(
                value = profileNote,
                onValueChange = { profileNote = it },
                label = { Text("+ הערה קצרה") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
            )
            PrimaryActionButton("שמור הערה", onClick = {
                controller.saveActorRating(
                    ActorLogic.profileNoteOnlySave(
                        existing = rating,
                        personId = screen.personId,
                        name = screen.name,
                        profilePath = screen.profilePath,
                        note = profileNote,
                        nowMillis = System.currentTimeMillis(),
                    ),
                )
                controller.toast("ההערה נשמרה")
            })
        }
        if (rating != null && rating.titles.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                SectionTitle("ההערות שלי עליו")
                rating.titles.forEach { titleRating ->
                    Text(
                        buildString {
                            append(titleRating.titleHe)
                            titleRating.rating?.let { append(" — ").append(Ratings.format(it)) }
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
                TitleCard(
                    item = item,
                    onClick = { controller.openDetails(item) },
                    characterLine = ActorLogic.characterForTitle(
                        screen.personId, item, rating,
                    ).ifBlank { null },
                )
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
                        if (result.displayCharacter.isNotBlank()) {
                            Text(bidi("בתפקיד: " + result.displayCharacter))
                        }
                        Text(
                            listOfNotNull(
                                result.type.hebrew,
                                result.year?.toString(),
                                result.tmdbRating?.let { "TMDB " + Ratings.formatTmdb(it) },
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
    // Full cast (079 section 7): imported titles already carry 8-10 main
    // actors, so the full credits must be fetched even when cast is not
    // empty, once per title in this session.
    var fullCastFetched by remember(tmdbKey) { mutableStateOf(false) }
    var fullCastLoading by remember(tmdbKey) { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    fun fetchFullCast() {
        if (item.tmdbId <= 0 || fullCastFetched || fullCastLoading) return
        fullCastLoading = true
        scope.launch {
            runCatching { controller.tmdb.credits(item.type, item.tmdbId) }
                .onSuccess { loaded ->
                    fullCastFetched = true
                    val merged = ActorLogic.mergeCast(cast, loaded)
                    cast = merged
                    if (merged != item.cast) {
                        controller.saveItem(item.copy(cast = merged), listOf("cast"))
                    }
                }
                .onFailure { error ->
                    // Keep showing the stored cast; error only when empty.
                    if (cast.isEmpty()) {
                        loadError = (error as? TmdbUnavailableException)?.message
                            ?: ServerFunctionConfig.OFFLINE_MESSAGE_HE
                    }
                }
            fullCastLoading = false
        }
    }

    LaunchedEffect(tmdbKey) { fetchFullCast() }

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
        Box(
            modifier = Modifier.fillMaxWidth()
                .border(
                    1.dp,
                    MaterialTheme.colorScheme.outline,
                    RoundedCornerShape(16.dp),
                )
                .clickable {
                    showCharacterSearch = !showCharacterSearch
                    if (showCharacterSearch) fetchFullCast()
                }
                .padding(16.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                if (showCharacterSearch) "סגור חיפוש דמות" else "+ חפש דמות משנה",
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
            )
        }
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
                ProfileImage(
                    member.profilePath, member.displayName,
                    Modifier.size(64.dp).clickable {
                        controller.navigate(
                            Screen.Actor(member.id, member.displayName, member.profilePath),
                        )
                    },
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        bidi(member.displayName),
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.clickable {
                            controller.navigate(
                                Screen.Actor(member.id, member.displayName, member.profilePath),
                            )
                        },
                    )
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
                    RatingPill(rating)
                }
            }
            RatingPicker(rating = rating, onRatingChange = { newRating ->
                rating = newRating
                controller.saveActorRating(
                    ActorLogic.titleRatingOnlySave(
                        existing = existing,
                        item = item,
                        member = member,
                        rating = newRating,
                        nowMillis = System.currentTimeMillis(),
                    ),
                )
                controller.toast("הציון של " + member.displayName + " נשמר")
            })
            OutlinedTextField(
                value = note,
                onValueChange = { note = it },
                label = { Text("+ הערה קצרה") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
            )
            PrimaryActionButton("שמור הערה", onClick = {
                controller.saveActorRating(
                    ActorLogic.titleNoteOnlySave(
                        existing = existing,
                        item = item,
                        member = member,
                        note = note,
                        nowMillis = System.currentTimeMillis(),
                    ),
                )
                controller.toast("ההערה נשמרה")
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
        actors.forEachIndexed { index, actor ->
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
                    Text(
                        (index + 1).toString(),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = StatusColors.starAmber,
                    )
                    ProfileImage(actor.profilePath, actor.displayName, Modifier.size(72.dp))
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(bidi(actor.displayName), fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                        val best = actor.rating
                            ?: actor.titles.mapNotNull { it.rating }.maxOrNull()
                        if (best != null) {
                            RatingPill(best)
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

@Composable
fun StatsScreen(controller: AppController) {
    val context = LocalContext.current
    var topCount by remember { mutableStateOf(5) }
    var year by remember { mutableStateOf(LocalDate.now().year) }
    val top = Statistics.top(controller.items, topCount)
    val (seriesThisYear, moviesThisYear) = Statistics.watchedInYear(controller.items, year)
    val recommenders = Statistics.recommenderReliability(controller.items)
    val dropped = Statistics.dropped(controller.items)
    val thisYear = LocalDate.now().year

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // «הטופ שלי בכל הזמנים» white card, segmented top 5/10 (mockup 07).
        SectionCard {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    Icons.Filled.EmojiEvents,
                    contentDescription = null,
                    tint = StatusColors.starAmber,
                )
                SectionTitle("הטופ שלי בכל הזמנים")
                Box(modifier = Modifier.weight(1f))
                SegmentedControl(
                    labels = listOf("טופ 5", "טופ 10"),
                    selectedIndex = if (topCount == 5) 0 else 1,
                    onSelect = { topCount = if (it == 0) 5 else 10 },
                )
            }
            if (top.isEmpty()) {
                EmptyMessage("עוד אין כותרים עם ציון.")
            }
            top.forEachIndexed { index, item ->
                Row(
                    modifier = Modifier.fillMaxWidth()
                        .clickable { controller.openDetails(item) }
                        .padding(vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        (index + 1).toString(),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = StatusColors.starAmber,
                    )
                    PosterImage(
                        item.posterPath,
                        item.displayTitle,
                        Modifier.size(width = 44.dp, height = 66.dp),
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            bidi(item.displayTitle),
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            item.type.hebrew,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    RatingPill(item.rating)
                }
            }
            if (top.isNotEmpty()) {
                WhatsappButton(
                    "שתף את הטופ שלי",
                    onClick = {
                        shareTextToWhatsapp(context, WhatsappShare.topText(top), "שתף את הטופ שלי")
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }

        // «כמה ראיתי השנה»: year segmented/stepper + light-blue tiles.
        SectionCard {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    Icons.Filled.CalendarMonth,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                )
                SectionTitle("כמה ראיתי השנה")
                Box(modifier = Modifier.weight(1f))
                SegmentedControl(
                    labels = listOf(thisYear.toString(), (thisYear - 1).toString()),
                    selectedIndex = if (year == thisYear) 0 else 1,
                    onSelect = { year = if (it == 0) thisYear else thisYear - 1 },
                )
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SecondaryActionButton("שנה קודמת", onClick = { year -= 1 })
                Text(
                    year.toString(),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f),
                    textAlign = TextAlign.Center,
                )
                SecondaryActionButton("שנה הבאה", onClick = { year += 1 })
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Surface(
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                ) {
                    Column(
                        modifier = Modifier.padding(vertical = 16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            seriesThisYear.toString(),
                            style = MaterialTheme.typography.headlineLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        Text("סדרות", style = MaterialTheme.typography.bodyLarge)
                    }
                }
                Surface(
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                ) {
                    Column(
                        modifier = Modifier.padding(vertical = 16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            moviesThisYear.toString(),
                            style = MaterialTheme.typography.headlineLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        Text("סרטים", style = MaterialTheme.typography.bodyLarge)
                    }
                }
            }
        }

        // «אמינות ממליצים»: avatar circle, name, count, average pill.
        SectionCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                SectionTitle("אמינות ממליצים")
                Box(modifier = Modifier.weight(1f))
                Text(
                    "לפי ממוצע",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            if (recommenders.isEmpty()) {
                EmptyMessage("עוד אין נתונים על ממליצים.")
            }
            recommenders.forEach { stats ->
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier.size(44.dp).clip(
                            androidx.compose.foundation.shape.CircleShape,
                        ).background(MaterialTheme.colorScheme.primary),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            stats.name.firstOrNull()?.toString() ?: "?",
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.titleMedium,
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(stats.name, fontWeight = FontWeight.Bold)
                        Text(
                            stats.count.toString() + " כותרים",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    stats.averageRating?.let { RatingPill(Ratings.snap(it)) }
                }
            }
        }

        // «פרשתי»: compact rows with status tag.
        SectionCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                SectionTitle("פרשתי")
                Box(modifier = Modifier.weight(1f))
                if (dropped.isNotEmpty()) {
                    Text(
                        dropped.size.toString() + " כותרים",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
            if (dropped.isEmpty()) {
                EmptyMessage("לא פרשת מאף כותר.")
            }
            dropped.forEach { item ->
                Row(
                    modifier = Modifier.fillMaxWidth()
                        .clickable { controller.openDetails(item) }
                        .padding(vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TagRow(listOf("פרשתי" to StatusColors.dropped))
                    Text(
                        bidi(item.displayTitle),
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (!item.dropReason.isNullOrBlank()) {
                        Text(
                            item.dropReason,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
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
        Text(
            "סדרות שראית ועדיין רצות, עם תאריך העונה הבאה מ־TMDB",
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (returning.isEmpty()) {
            EmptyMessage("אין סדרות עם תאריך עלייה מתוכנן לעונה הבאה.")
        }
        returning.forEach { item ->
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                ),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    PosterImage(
                        posterPath = item.posterPath,
                        title = item.displayTitle,
                        modifier = Modifier.size(width = 84.dp, height = 126.dp),
                        onClick = { controller.openDetails(item) },
                    )
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            bidi(item.displayTitle),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                        )
                        item.nextSeasonNumber?.let {
                            Text(
                                "עונה " + it,
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        val airDate = item.nextSeasonAirDate ?: ""
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = MaterialTheme.colorScheme.primaryContainer,
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    Icons.Filled.CalendarMonth,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                    tint = MaterialTheme.colorScheme.primary,
                                )
                                Text(
                                    ReturningSoon.monthYearHe(airDate),
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary,
                                    maxLines = 1,
                                    softWrap = false,
                                )
                            }
                        }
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
            }
        }
        Box(modifier = Modifier.navigationBarsPadding())
    }
}
