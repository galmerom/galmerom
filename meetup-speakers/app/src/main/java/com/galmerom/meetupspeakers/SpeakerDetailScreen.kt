package com.galmerom.meetupspeakers

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

/** Speaker card screen (mockup 02 with the locked decisions). */
@Composable
fun SpeakerDetailScreen(
    speaker: Speaker,
    appState: AppState,
    onOpenMenu: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    uiState: AppUiState = AppUiState(),
) {
    val context = LocalContext.current
    var showDeleteDialog by remember { mutableStateOf(false) }
    var showContactDialog by remember { mutableStateOf(false) }
    var showCategoriesDialog by remember { mutableStateOf(false) }
    var showListsDialog by remember { mutableStateOf(false) }
    var showAddCategoryDialog by remember { mutableStateOf(false) }
    var showCreateListDialog by remember { mutableStateOf(false) }
    var selectedCategoryIds by remember(speaker.id) {
        mutableStateOf(speaker.customCategoryIds.toSet())
    }
    var interestingChecked by remember(speaker.id) {
        mutableStateOf(speaker.relevance == Relevance.INTERESTING)
    }
    var selectedListIds by remember(speaker.id) { mutableStateOf<Set<String>>(emptySet()) }
    var contactNotes by remember(speaker.id) { mutableStateOf(speaker.contactNotes) }
    var notes by remember(speaker.id) { mutableStateOf(speaker.notes) }

    Column(modifier = modifier.fillMaxSize()) {
        AppTopBar(
            title = "כרטיס מרצה",
            onOpenMenu = onOpenMenu,
            action = {
                OutlinedButton(onClick = onBack) { Text("חזרה ›") }
            },
        )
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(verticalAlignment = Alignment.Top) {
                // Tapping the profile photo opens the contact details dialog.
                // A small green dot marks that contact details are saved.
                Box(
                    modifier = Modifier
                        .semantics { contentDescription = "פרטי קשר" }
                        .clickable {
                            contactNotes = speaker.contactNotes
                            showContactDialog = true
                        },
                ) {
                    SpeakerPhoto(speaker = speaker, size = 88.dp)
                    if (speaker.contactNotes.isNotBlank()) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .size(18.dp)
                                .clip(CircleShape)
                                .background(StatusColors.interesting)
                                .border(
                                    2.dp,
                                    MaterialTheme.colorScheme.surface,
                                    CircleShape,
                                ),
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f).padding(horizontal = 12.dp)) {
                    Text(
                        text = bidi(speaker.name),
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                    )
                    if (speaker.companyTitle.isNotBlank()) {
                        Text(
                            text = speaker.companyTitle,
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    // City only when known; otherwise nothing.
                    speaker.displayCity?.let { city ->
                        Text(
                            text = city,
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            SpeakerTags(
                speaker = speaker,
                customCategoryNames = customCategoryNamesFor(
                    speaker,
                    uiState.customCategories,
                ),
            )

            if (speaker.headline.isNotBlank() && speaker.headline != speaker.title) {
                Text(text = speaker.headline, style = MaterialTheme.typography.bodyMedium)
            }
            if (showSummaryCard(speaker.headline, speaker.shortBio)) {
                SectionCard(title = "תקציר") {
                    Text(text = speaker.shortBio, style = MaterialTheme.typography.bodyMedium)
                }
            }

            // One compact row: rating dropdown, outreach dropdown, green
            // meetup-count circle. Short labels and small padding keep it on
            // one line also at the largest font size.
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CompactDropdown(
                    label = "ציון",
                    valueText = ratingDropdownValueText(speaker.sharonRating),
                    options = RATING_DROPDOWN_OPTIONS,
                    onSelect = { index ->
                        appState.setRating(speaker.id, ratingForDropdownIndex(index))
                    },
                    modifier = Modifier.weight(0.85f),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                )
                CompactDropdown(
                    label = "פנייה",
                    valueText = speaker.outreachStatus.hebrew,
                    options = OutreachStatus.entries.map { it.hebrew },
                    onSelect = { index ->
                        appState.setOutreach(speaker.id, OutreachStatus.entries[index])
                    },
                    modifier = Modifier.weight(1.15f),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                )
                MeetupCountCircle(count = greenCircleCount(speaker), size = 44.dp)
            }

            SectionCard(title = "הרצאות קודמות") {
                val talks = talksNewestFirst(speaker)
                if (talks.isEmpty()) {
                    Text("אין הרצאות קודמות במאגר.")
                } else {
                    talks.forEachIndexed { index, talk ->
                        if (index > 0) {
                            Spacer(Modifier.height(6.dp))
                            HorizontalDivider()
                            Spacer(Modifier.height(6.dp))
                        }
                        TalkSubCard(talk = talk)
                    }
                }
            }

            SectionCard(title = "הערות של שרון") {
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    placeholder = { Text("הערות חופשיות") },
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 2,
                )
                Button(
                    onClick = {
                        appState.saveNotes(speaker.id, notes) {
                            appState.showMessage("ההערות נשמרו.")
                        }
                    },
                    enabled = notes != speaker.notes,
                ) { Text("שמירת הערות") }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Button(
                    onClick = {
                        if (!openUrl(context, speaker.linkedinUrl)) {
                            appState.showMessage("לא נמצא קישור LinkedIn למרצה הזה.")
                        }
                    },
                    modifier = Modifier.weight(2f),
                    enabled = speaker.linkedinUrl.isNotBlank(),
                ) { Text("LinkedIn") }
                OutlinedButton(
                    onClick = { showDeleteDialog = true },
                    modifier = Modifier.weight(1f),
                ) { Text("מחיקה", color = StatusColors.irrelevant) }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedButton(
                    onClick = {
                        selectedCategoryIds = speaker.customCategoryIds.toSet()
                        showCategoriesDialog = true
                    },
                    modifier = Modifier.weight(1f),
                ) {
                    Text("קטגוריות", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                OutlinedButton(
                    onClick = {
                        interestingChecked =
                            speaker.relevance == Relevance.INTERESTING
                        selectedListIds = uiState.speakerLists
                            .filter { speaker.id in it.speakerIds }
                            .map { it.id }
                            .toSet()
                        showListsDialog = true
                    },
                    modifier = Modifier.weight(1f),
                ) {
                    Text("הוספה לרשימה", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }

            RelevanceButtons(
                speaker = speaker,
                onInteresting = { appState.setRelevance(speaker.id, Relevance.INTERESTING) },
                onIrrelevant = { appState.setRelevance(speaker.id, Relevance.IRRELEVANT) },
            )

            Spacer(Modifier.height(24.dp))
        }
    }

    if (showCategoriesDialog) {
        OpaqueAppDialog(
            title = "קטגוריות",
            onDismiss = { showCategoriesDialog = false },
            confirmText = "שמירה",
            dismissText = "ביטול",
            onConfirm = {
                showCategoriesDialog = false
                appState.setSpeakerCustomCategories(
                    speaker.id,
                    uiState.customCategories
                        .filter { it.id in selectedCategoryIds }
                        .map { it.id },
                )
            },
        ) {
            if (uiState.customCategories.isEmpty()) {
                Text("עדיין אין קטגוריות מותאמות. אפשר להוסיף קטגוריה.")
            } else {
                ScrollableCheckboxColumn {
                    uiState.customCategories.forEach { category ->
                        CheckboxRow(
                            label = category.name,
                            checked = category.id in selectedCategoryIds,
                            onCheckedChange = { checked ->
                                selectedCategoryIds = if (checked) {
                                    selectedCategoryIds + category.id
                                } else {
                                    selectedCategoryIds - category.id
                                }
                            },
                        )
                    }
                }
            }
            AddActionButton("+ הוסף קטגוריה") { showAddCategoryDialog = true }
        }
    }

    if (showAddCategoryDialog) {
        AddCategoryDialog(
            existingNames = Domains.ALL + uiState.taxonomy.domains +
                uiState.customCategories.map { it.name },
            onDismiss = { showAddCategoryDialog = false },
            onAdd = { name ->
                showAddCategoryDialog = false
                appState.addCustomCategory(name)
            },
        )
    }

    if (showListsDialog) {
        OpaqueAppDialog(
            title = "הוספה לרשימה",
            onDismiss = { showListsDialog = false },
            confirmText = "שמירה",
            dismissText = "ביטול",
            onConfirm = {
                showListsDialog = false
                appState.saveSpeakerLists(
                    speaker = speaker,
                    interestingChecked = interestingChecked,
                    selectedListIds = selectedListIds,
                )
            },
        ) {
            ScrollableCheckboxColumn {
                CheckboxRow(
                    label = "מעניינים",
                    checked = interestingChecked,
                    onCheckedChange = { interestingChecked = it },
                )
                uiState.speakerLists.forEach { list ->
                    CheckboxRow(
                        label = list.name,
                        checked = list.id in selectedListIds,
                        onCheckedChange = { checked ->
                            selectedListIds = if (checked) {
                                selectedListIds + list.id
                            } else {
                                selectedListIds - list.id
                            }
                        },
                    )
                }
            }
            AddActionButton("+ רשימה חדשה") { showCreateListDialog = true }
        }
    }

    if (showCreateListDialog) {
        ListNameDialog(
            title = "רשימה חדשה",
            initialName = "",
            existingNames = listOf("מעניינים") + uiState.speakerLists.map { it.name },
            confirmText = "הוספה",
            onDismiss = { showCreateListDialog = false },
            onConfirmName = { name ->
                showCreateListDialog = false
                appState.createSpeakerList(name)
            },
        )
    }

    if (showDeleteDialog) {
        OpaqueAppDialog(
            title = "מחיקת מרצה",
            onDismiss = { showDeleteDialog = false },
            confirmText = "מחיקה",
            onConfirm = {
                showDeleteDialog = false
                appState.softDelete(speaker.id) { onBack() }
            },
        ) {
            Text("למחוק את " + speaker.name + " מהרשימה? המרצה לא יופיע שוב בשום מסך.")
        }
    }

    if (showContactDialog) {
        OpaqueAppDialog(
            title = "פרטי קשר",
            onDismiss = { showContactDialog = false },
            confirmText = "שמירת פרטי קשר",
            dismissText = "ביטול",
            onConfirm = {
                showContactDialog = false
                appState.saveContactNotes(speaker.id, contactNotes) {
                    appState.showMessage("פרטי הקשר נשמרו.")
                }
            },
        ) {
            // The field is prefilled with the saved details, so the same
            // dialog is used both for viewing and for editing them.
            OutlinedTextField(
                value = contactNotes,
                onValueChange = { contactNotes = it },
                placeholder = { Text("טלפון, מייל או פרט קשר אחר") },
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun TalkSubCard(talk: Talk) {
    val context = LocalContext.current
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ),
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            if (talk.displayTitle.isNotBlank()) {
                Text(
                    text = talk.displayTitle,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                )
            }
            val meta = listOf(
                formatDateDisplay(talk.date),
                talk.group,
                talk.city,
            ).filter { it.isNotBlank() }.joinToString(" · ")
            if (meta.isNotBlank()) {
                Text(
                    text = meta,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (talk.summary.isNotBlank()) {
                Text(text = talk.summary, style = MaterialTheme.typography.bodyMedium)
            }
            if (talk.url.isNotBlank()) {
                OutlinedButton(onClick = { openUrl(context, talk.url) }) {
                    Text("דף האירוע")
                }
            }
        }
    }
}

/** Quick add from a LinkedIn link (mockup 04, locked decisions win). */
@Composable
fun QuickAddScreen(
    uiState: AppUiState,
    initialText: String,
    appState: AppState,
    onOpenMenu: () -> Unit,
    onBack: () -> Unit,
    onOpenSpeaker: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var linkText by remember(initialText) { mutableStateOf(initialText) }
    var selectedDomains by remember { mutableStateOf<Set<String>>(emptySet()) }
    var selectedSubcategories by remember { mutableStateOf<List<String>>(emptyList()) }
    var newSubcategory by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var saved by remember { mutableStateOf(false) }

    val outcome = remember(linkText, uiState.speakers, uiState.blocklist) {
        if (linkText.isBlank()) null
        else decideQuickAdd(linkText, uiState.speakers, uiState.blocklist)
    }
    val subcategoryPool = remember(uiState.taxonomy, selectedDomains, uiState.speakers) {
        selectedDomains.flatMap { domain ->
            subcategoryOptions(uiState.taxonomy, domain, uiState.visibleSpeakers)
        }.distinct()
    }

    Column(modifier = modifier.fillMaxSize()) {
        AppTopBar(
            title = "הוספה מהירה",
            onOpenMenu = onOpenMenu,
            action = {
                OutlinedButton(onClick = onBack) { Text("חזרה ›") }
            },
        )
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = "מדביקים או משתפים קישור לפרופיל LinkedIn, והמרצה יתווסף למאגר אחרי העשרה.",
                style = MaterialTheme.typography.bodyMedium,
            )
            OutlinedTextField(
                value = linkText,
                onValueChange = {
                    linkText = it
                    error = null
                    saved = false
                },
                label = { Text("קישור LinkedIn") },
                placeholder = { Text("https://www.linkedin.com/in/…") },
                singleLine = false,
                modifier = Modifier.fillMaxWidth(),
            )

            when (outcome?.decision) {
                QuickAddDecision.INVALID_URL -> Text(
                    text = "זה לא נראה כמו קישור לפרופיל LinkedIn. בדקו את הקישור ונסו שוב.",
                    color = StatusColors.irrelevant,
                )
                QuickAddDecision.BLOCKED -> Text(
                    text = "לא ניתן להוסיף את הקישור הזה למאגר.",
                    color = StatusColors.irrelevant,
                )
                QuickAddDecision.DELETED_BEFORE -> Text(
                    text = "המרצה הזה נמחק בעבר מהמאגר, ולכן לא יוחזר.",
                    color = StatusColors.irrelevant,
                )
                QuickAddDecision.OPEN_EXISTING -> {
                    val existing = outcome.existing
                    if (existing != null) {
                        Text("המרצה כבר נמצא במאגר:")
                        SpeakerCard(
                            speaker = existing,
                            onOpen = { onOpenSpeaker(existing.id) },
                        )
                        Button(onClick = { onOpenSpeaker(existing.id) }) {
                            Text("פתיחת כרטיס המרצה")
                        }
                    }
                }
                QuickAddDecision.CREATE_PENDING -> SectionCard(title = "תצוגה מקדימה") {
                    Text("ממתין להעשרה")
                    Text(
                        text = bidi(outcome.normalizedUrl.orEmpty()),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                null -> Unit
            }

            SectionCard(title = "תחומים") {
                TagFlow {
                    Domains.ALL.forEach { domain ->
                        FilterChip(
                            selected = domain in selectedDomains,
                            onClick = {
                                selectedDomains = if (domain in selectedDomains) {
                                    selectedDomains - domain
                                } else {
                                    selectedDomains + domain
                                }
                            },
                            label = { Text(domain) },
                        )
                    }
                }
            }

            SectionCard(title = "תת־תחומים") {
                if (selectedSubcategories.isNotEmpty()) {
                    TagFlow {
                        selectedSubcategories.forEach { subcategory ->
                            FilterChip(
                                selected = true,
                                onClick = {
                                    selectedSubcategories =
                                        selectedSubcategories.filterNot { it == subcategory }
                                },
                                label = { Text(subcategory + " ×") },
                            )
                        }
                    }
                }
                if (subcategoryPool.isNotEmpty()) {
                    // Compact dropdown instead of a wall of chips when there are many.
                    CompactDropdown(
                        label = "בחירת תת־תחום",
                        valueText = "בחירה",
                        options = subcategoryPool,
                        onSelect = { index ->
                            val chosen = subcategoryPool[index]
                            if (chosen !in selectedSubcategories) {
                                selectedSubcategories = selectedSubcategories + chosen
                            }
                        },
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedTextField(
                        value = newSubcategory,
                        onValueChange = { newSubcategory = it },
                        label = { Text("הוספת תת־תחום") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedButton(
                        onClick = {
                            val value = newSubcategory.trim()
                            if (value.isNotEmpty() && value !in selectedSubcategories) {
                                selectedSubcategories = selectedSubcategories + value
                            }
                            newSubcategory = ""
                        },
                    ) { Text("הוספה") }
                }
            }

            OutlinedTextField(
                value = note,
                onValueChange = { note = it },
                label = { Text("הערה (לא חובה)") },
                modifier = Modifier.fillMaxWidth(),
            )

            error?.let { Text(it, color = StatusColors.irrelevant) }
            if (saved) {
                Text(
                    text = "נשמר למאגר. המרצה יופיע אחרי ההעשרה השבועית.",
                    color = StatusColors.interesting,
                    fontWeight = FontWeight.Bold,
                )
            }

            Button(
                onClick = {
                    val current = outcome
                    when {
                        current == null || current.decision == QuickAddDecision.INVALID_URL ->
                            error = "צריך קישור תקין לפרופיל LinkedIn."
                        current.decision == QuickAddDecision.BLOCKED ->
                            error = "לא ניתן להוסיף את הקישור הזה למאגר."
                        current.decision == QuickAddDecision.DELETED_BEFORE ->
                            error = "המרצה הזה נמחק בעבר מהמאגר, ולכן לא יוחזר."
                        current.decision == QuickAddDecision.OPEN_EXISTING ->
                            current.existing?.let { onOpenSpeaker(it.id) }
                        current.decision == QuickAddDecision.CREATE_PENDING -> {
                            appState.createPending(
                                PendingSpeaker(
                                    linkedinUrl = current.normalizedUrl.orEmpty(),
                                    domains = selectedDomains.toList(),
                                    subcategories = selectedSubcategories,
                                    note = note.trim(),
                                ),
                            ) { saved = true }
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = Color.White,
                ),
            ) { Text("שמור למאגר") }
            Spacer(Modifier.height(24.dp))
        }
    }
}
