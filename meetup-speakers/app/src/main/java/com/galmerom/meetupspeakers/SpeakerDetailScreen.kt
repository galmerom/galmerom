package com.galmerom.meetupspeakers

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.provider.ContactsContract
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ScrollState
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

/**
 * Speaker card screen. 1.1.0: soft-blue header card with LinkedIn and
 * «פרטי קשר» buttons (A2, B3), «הקודם»/«הבא» navigation inside the
 * sequence the card was opened from (D2), a labeled «סטטוס פנייה» row
 * (B4), a «קטגוריות שהוספת» section (C4) and a compact empty-talks line.
 * Moving to another speaker resets every per-speaker field (notes are
 * keyed by speaker id), so unsaved notes are never carried over.
 */
@Composable
fun SpeakerDetailScreen(
    speaker: Speaker,
    appState: AppState,
    onOpenMenu: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    uiState: AppUiState = AppUiState(),
    sequenceIds: List<String> = emptyList(),
    onNavigate: (String) -> Unit = {},
) {
    val context = LocalContext.current
    var showDeleteDialog by remember(speaker.id) { mutableStateOf(false) }
    var showContactDialog by remember(speaker.id) { mutableStateOf(false) }
    var showListsDialog by remember(speaker.id) { mutableStateOf(false) }
    var showCategoryDialog by remember(speaker.id) { mutableStateOf(false) }
    var showAddCategoryDialog by remember(speaker.id) { mutableStateOf(false) }
    var categorySelection by remember(speaker.id) {
        mutableStateOf(speaker.customCategoryIds.toSet())
    }
    var contactNotes by remember(speaker.id) { mutableStateOf(speaker.contactNotes) }
    var notes by remember(speaker.id) { mutableStateOf(speaker.notes) }
    var contactLink by remember(speaker.id) {
        mutableStateOf(contactLinkUri(context, speaker.id))
    }
    val scrollState = remember(speaker.id) { ScrollState(0) }
    val hasContactDetails = speaker.contactNotes.isNotBlank() || contactLink != null

    // Categories chosen in quick add before this speaker existed are stored
    // locally; apply them (once, as a union) when the speaker is shown.
    LaunchedEffect(speaker.id, speaker.linkedinUrl) {
        applyPendingCategories(context, listOf(speaker)) { speakerId, categoryIds ->
            appState.setSpeakerCustomCategories(speakerId, categoryIds)
        }
    }

    // Native single-contact picker (C2): the temporary grant from the
    // picker allows building the lookup URI; no contacts permission and no
    // contact fields are read.
    val contactPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        val pickedUri = result.data?.data
        if (result.resultCode == Activity.RESULT_OK && pickedUri != null) {
            val lookupUri = try {
                ContactsContract.Contacts.getLookupUri(context.contentResolver, pickedUri)
                    ?.toString() ?: pickedUri.toString()
            } catch (e: Exception) {
                pickedUri.toString()
            }
            setContactLinkUri(context, speaker.id, lookupUri)
            contactLink = lookupUri
            appState.showMessage("המרצה חובר לאיש קשר.")
        }
    }
    fun launchContactPicker() {
        try {
            contactPicker.launch(
                Intent(Intent.ACTION_PICK, ContactsContract.Contacts.CONTENT_URI),
            )
        } catch (e: Exception) {
            appState.showMessage("לא נמצאה אפליקציית אנשי קשר במכשיר.")
        }
    }

    Column(modifier = modifier.fillMaxSize()) {
        AppTopBar(
            title = "כרטיס מרצה",
            onOpenMenu = onOpenMenu,
            action = {
                // R106-6: circular icon-only back arrow (right in RTL).
                IconButton(
                    onClick = onBack,
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(Color.White)
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_chevron),
                        contentDescription = "חזרה",
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(24.dp).rotate(-90f),
                    )
                }
            },
        )
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(scrollState)
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Soft-blue rounded header card: photo, name, role/company,
            // city, delete at the top corner, LinkedIn + «פרטי קשר».
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(
                    containerColor = Color(0xFFEEF4FC),
                ),
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(verticalAlignment = Alignment.Top) {
                        // Tapping the profile photo opens the contact
                        // details dialog. A small green dot marks that
                        // contact details are saved.
                        Box(
                            modifier = Modifier
                                .semantics { contentDescription = "פרטי קשר" }
                                .clickable {
                                    contactNotes = speaker.contactNotes
                                    showContactDialog = true
                                },
                        ) {
                            SpeakerPhoto(speaker = speaker, size = 88.dp)
                            if (hasContactDetails) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.BottomEnd)
                                        .size(18.dp)
                                        .clip(CircleShape)
                                        .background(StatusColors.interesting)
                                        .border(
                                            2.dp,
                                            Color(0xFFEEF4FC),
                                            CircleShape,
                                        ),
                                )
                            }
                        }
                        Column(
                            modifier = Modifier.weight(1f).padding(horizontal = 12.dp),
                        ) {
                            Text(
                                text = bidi(speaker.name),
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.Bold,
                            )
                            // R106-4: organization and role on separate lines.
                            if (speaker.company.isNotBlank()) {
                                Text(
                                    text = bidi(speaker.company.trim()),
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            if (speaker.title.isNotBlank()) {
                                Text(
                                    text = bidi(speaker.title.trim()),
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
                        // R106-6: subtle icon-only trash; confirmation unchanged.
                        IconButton(
                            onClick = { showDeleteDialog = true },
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(Color.White),
                        ) {
                            Icon(
                                Icons.Outlined.Delete,
                                contentDescription = "מחיקה",
                                tint = Color(0xFFB65A5A),
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Button(
                            onClick = {
                                if (!openUrl(context, speaker.linkedinUrl)) {
                                    appState.showMessage(
                                        "לא נמצא קישור LinkedIn למרצה הזה.",
                                    )
                                }
                            },
                            modifier = Modifier.weight(1f),
                            enabled = speaker.linkedinUrl.isNotBlank(),
                        ) {
                            Text(
                                "LinkedIn",
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        OutlinedButton(
                            onClick = {
                                contactNotes = speaker.contactNotes
                                showContactDialog = true
                            },
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_phone),
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                "פרטי קשר",
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (hasContactDetails) {
                                Spacer(Modifier.width(6.dp))
                                Box(
                                    modifier = Modifier
                                        .size(9.dp)
                                        .clip(CircleShape)
                                        .background(StatusColors.interesting),
                                )
                            }
                        }
                    }
                }
            }

            // R106-6: rating and notes directly under the blue header.
            SectionCard(title = "דירוג והערות") {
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
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                    )
                    MeetupCountCircle(count = greenCircleCount(speaker), size = 44.dp)
                }

                Text(
                    text = "הערות של שרון",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                )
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

            // «הקודם» on the right, «N מתוך M» in the middle, «הבא» on
            // the left; hidden without a sequence containing this speaker.
            val sequenceIndex = sequenceIds.indexOf(speaker.id)
            if (sequenceIds.size >= 2 && sequenceIndex >= 0) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedButton(
                        onClick = { onNavigate(sequenceIds[sequenceIndex - 1]) },
                        enabled = sequenceIndex > 0,
                        contentPadding = PaddingValues(
                            horizontal = 14.dp,
                            vertical = 8.dp,
                        ),
                    ) {
                        Text("› הקודם", maxLines = 1, softWrap = false)
                    }
                    Box(
                        modifier = Modifier.weight(1f),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = prevNextPositionText(
                                sequenceIndex,
                                sequenceIds.size,
                            ),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    OutlinedButton(
                        onClick = { onNavigate(sequenceIds[sequenceIndex + 1]) },
                        enabled = sequenceIndex < sequenceIds.lastIndex,
                        contentPadding = PaddingValues(
                            horizontal = 14.dp,
                            vertical = 8.dp,
                        ),
                    ) {
                        Text("הבא ‹", maxLines = 1, softWrap = false)
                    }
                }
            }

            // Custom categories and outreach status have their own
            // sections below, so the tags do not repeat them here.
            SpeakerTags(
                speaker = speaker,
                customCategoryNames = customCategoryNamesFor(
                    speaker,
                    uiState.customCategories,
                ),
                showOutreachStatus = false,
                showCustomCategories = false,
            )

            SectionCard(title = "קטגוריות שהוספת") {
                val assignedNames = customCategoryNamesFor(
                    speaker,
                    uiState.customCategories,
                )
                if (assignedNames.isEmpty()) {
                    Text(
                        text = "עדיין לא שויכה קטגוריה למרצה הזה.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    TagFlow {
                        assignedNames.forEach { categoryName ->
                            TagChip(
                                text = categoryName,
                                container = Color(0xFFFFF3E0),
                                content = Color(0xFFE65100),
                            )
                        }
                    }
                }
                DashedAssignButton {
                    categorySelection = speaker.customCategoryIds.toSet()
                    showCategoryDialog = true
                }
            }

            RelevanceButtons(
                speaker = speaker,
                onInteresting = { showListsDialog = true },
                onIrrelevant = {},
                interestingActive = isInterestingActive(
                    speaker,
                    uiState.speakerLists,
                    uiState.hiddenSpeakerListIds.toSet(),
                ),
                showIrrelevant = false,
            )

            if (speaker.headline.isNotBlank() && speaker.headline != speaker.title) {
                Text(text = speaker.headline, style = MaterialTheme.typography.bodyMedium)
            }
            if (showSummaryCard(speaker.headline, speaker.shortBio)) {
                SectionCard(title = "תקציר") {
                    Text(text = speaker.shortBio, style = MaterialTheme.typography.bodyMedium)
                }
            }

            // Dedicated labeled outreach-status row with a colored
            // dropdown pill (B4); it no longer sits in the rating row.
            OutreachStatusRow(
                status = speaker.outreachStatus,
                onSelect = { status -> appState.setOutreach(speaker.id, status) },
            )

            val talks = talksNewestFirst(speaker).take(5)
            if (talks.isEmpty()) {
                // One compact muted line instead of the bulky empty card.
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(horizontal = 4.dp),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_calendar),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = "אין הרצאות קודמות במאגר",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                SectionCard(title = "הרצאות קודמות") {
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

            Spacer(Modifier.height(24.dp))
        }
    }

    if (showCategoryDialog) {
        OpaqueAppDialog(
            title = "קטגוריות שהוספת",
            onDismiss = { showCategoryDialog = false },
            confirmText = "שמירה",
            dismissText = "ביטול",
            onConfirm = {
                showCategoryDialog = false
                val ordered = uiState.customCategories.map { it.id }
                    .filter { it in categorySelection }
                // Keep ids that are not in the loaded list (for example a
                // category that has not loaded yet) instead of wiping them.
                val unknown = categorySelection.filter { it !in ordered }
                appState.setSpeakerCustomCategories(speaker.id, ordered + unknown)
            },
        ) {
            Text(
                text = "אפשר לבחור יותר מקטגוריה אחת",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (uiState.customCategories.isEmpty()) {
                Text(
                    text = "עדיין אין קטגוריות שהוספת.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                ScrollableCheckboxColumn {
                    uiState.customCategories.forEach { category ->
                        CheckboxRow(
                            label = category.name,
                            checked = category.id in categorySelection,
                            onCheckedChange = { checked ->
                                categorySelection = if (checked) {
                                    categorySelection + category.id
                                } else {
                                    categorySelection - category.id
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
            existingNames = uiState.taxonomy.domains.ifEmpty { Domains.ALL } +
                uiState.customCategories.map { it.name },
            onDismiss = { showAddCategoryDialog = false },
            onAdd = { name ->
                showAddCategoryDialog = false
                appState.addCustomCategory(name)
            },
        )
    }

    if (showListsDialog) {
        val activeLists = visibleSpeakerLists(
            uiState.speakerLists,
            uiState.hiddenSpeakerListIds.toSet(),
        )
        SpeakerListsAssignmentDialog(
            speaker = speaker,
            activeLists = activeLists,
            interestingCount = interestingSpeakers(
                uiState.speakers,
                uiState.blocklist,
            ).size,
            listCounts = activeLists.associate { list ->
                list.id to speakersInNamedList(
                    list,
                    uiState.speakers,
                    uiState.blocklist,
                ).size
            },
            allListNames = uiState.speakerLists.map { it.name },
            onCreateList = { name -> appState.createSpeakerList(name) },
            onSave = { interestingChecked, selectedListIds ->
                showListsDialog = false
                appState.saveSpeakerLists(
                    speaker = speaker,
                    interestingChecked = interestingChecked,
                    selectedListIds = selectedListIds,
                )
            },
            onDismiss = { showListsDialog = false },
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
            // Link to a phone contact (C2), stored locally on this phone.
            val linkedUri = contactLink
            if (linkedUri == null) {
                OutlinedButton(onClick = { launchContactPicker() }) {
                    Icon(
                        painter = painterResource(R.drawable.ic_phone),
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text("חבר לאיש קשר", maxLines = 1, softWrap = false)
                }
            } else {
                TagFlow {
                    OutlinedButton(
                        onClick = {
                            try {
                                context.startActivity(
                                    Intent(Intent.ACTION_VIEW, Uri.parse(linkedUri)),
                                )
                            } catch (e: Exception) {
                                appState.showMessage("לא ניתן לפתוח את איש הקשר.")
                            }
                        },
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_phone),
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("פתח באנשי הקשר", maxLines = 1, softWrap = false)
                    }
                    TextButton(onClick = { launchContactPicker() }) {
                        Text("שינוי", maxLines = 1, softWrap = false)
                    }
                    TextButton(
                        onClick = {
                            setContactLinkUri(context, speaker.id, null)
                            contactLink = null
                        },
                    ) {
                        Text(
                            "ניתוק",
                            color = StatusColors.irrelevant,
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                }
            }
        }
    }
}

/** «סטטוס פנייה» label with the current status as a colored dropdown pill. */
@Composable
private fun OutreachStatusRow(
    status: OutreachStatus,
    onSelect: (OutreachStatus) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    val color = outreachColor(status)
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = "סטטוס פנייה",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            softWrap = false,
        )
        Box(modifier = Modifier.weight(1f)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(50))
                    .background(color.copy(alpha = 0.14f))
                    .border(1.dp, color, RoundedCornerShape(50))
                    .clickable { expanded = true }
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = status.hebrew,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Bold,
                    color = color,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "▾",
                    style = MaterialTheme.typography.bodyLarge,
                    color = color,
                    maxLines = 1,
                    softWrap = false,
                )
            }
            DropdownMenu(
                expanded = expanded,
                onDismissRequest = { expanded = false },
            ) {
                OutreachStatus.entries.forEach { option ->
                    DropdownMenuItem(
                        text = { Text(option.hebrew) },
                        onClick = {
                            expanded = false
                            onSelect(option)
                        },
                    )
                }
            }
        }
    }
}

/** Dashed «+ שיוך לקטגוריה» button (C4). */
@Composable
private fun DashedAssignButton(onClick: () -> Unit) {
    val dashColor = MaterialTheme.colorScheme.primary
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .drawBehind {
                drawRoundRect(
                    color = dashColor,
                    cornerRadius = CornerRadius(size.height / 2f),
                    style = Stroke(
                        width = 1.5.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(
                            floatArrayOf(12f, 9f),
                        ),
                    ),
                )
            }
            .clickable { onClick() }
            .padding(horizontal = 18.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = "+ שיוך לקטגוריה",
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            color = dashColor,
            maxLines = 1,
            softWrap = false,
        )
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

/**
 * Quick add from a LinkedIn link. 1.1.0: one-tap «הדבקה» inside the
 * LinkedIn field and a «קטגוריות שהוספת» multi-select (C1). For an
 * existing speaker the chosen categories are unioned in on save; for a
 * new pending speaker they are stored locally, keyed by the normalized
 * LinkedIn URL, and applied once when the speaker appears.
 */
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
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    var linkText by remember(initialText) { mutableStateOf(initialText) }
    var selectedDomains by remember { mutableStateOf<Set<String>>(emptySet()) }
    var selectedSubcategories by remember { mutableStateOf<List<String>>(emptyList()) }
    var selectedCustomCategoryIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var newSubcategory by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var pasteMessage by remember { mutableStateOf<String?>(null) }
    var saved by remember { mutableStateOf(false) }

    // Apply locally stored categories as soon as their speaker is visible
    // in the loaded speakers (also done on the speaker card itself).
    LaunchedEffect(uiState.speakers, uiState.blocklist) {
        applyPendingCategories(context, uiState.visibleSpeakers) { speakerId, ids ->
            appState.setSpeakerCustomCategories(speakerId, ids)
        }
    }

    val outcome = remember(linkText, uiState.speakers, uiState.blocklist) {
        if (linkText.isBlank()) null
        else decideQuickAdd(linkText, uiState.speakers, uiState.blocklist)
    }
    val subcategoryPool = remember(uiState.taxonomy, selectedDomains, uiState.speakers) {
        selectedDomains.flatMap { domain ->
            subcategoryOptions(uiState.taxonomy, domain, uiState.visibleSpeakers)
        }.distinct()
    }

    fun orderedSelectedCustomIds(): List<String> =
        uiState.customCategories.map { it.id }
            .filter { it in selectedCustomCategoryIds }

    fun openExistingWithCategories(existing: Speaker) {
        val selected = orderedSelectedCustomIds()
        if (selected.isNotEmpty()) {
            val union = pendingCategoriesUnion(existing.customCategoryIds, selected)
            if (union != existing.customCategoryIds) {
                appState.setSpeakerCustomCategories(existing.id, union)
                appState.showMessage("הקטגוריות נוספו למרצה.")
            }
        }
        onOpenSpeaker(existing.id)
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
                    pasteMessage = null
                    saved = false
                },
                label = { Text("קישור LinkedIn") },
                placeholder = { Text("https://www.linkedin.com/in/…") },
                singleLine = false,
                trailingIcon = {
                    TextButton(
                        onClick = {
                            val pasted = clipboard.getText()?.text?.trim().orEmpty()
                            if (pasted.isEmpty()) {
                                pasteMessage = "לוח ההעתקה ריק."
                            } else {
                                linkText = pasted
                                error = null
                                pasteMessage = null
                                saved = false
                            }
                        },
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_paste),
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(4.dp))
                        Text("הדבקה", maxLines = 1, softWrap = false)
                    }
                },
                modifier = Modifier.fillMaxWidth(),
            )
            pasteMessage?.let { message ->
                Text(message, color = StatusColors.irrelevant)
            }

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
                            onOpen = { openExistingWithCategories(existing) },
                        )
                        Button(onClick = { openExistingWithCategories(existing) }) {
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

            SectionCard(title = "קטגוריות שהוספת") {
                if (uiState.customCategories.isEmpty()) {
                    Text(
                        text = "עדיין אין קטגוריות שהוספת.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    Text(
                        text = "אפשר לבחור יותר מקטגוריה אחת",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    TagFlow {
                        uiState.customCategories.forEach { category ->
                            FilterChip(
                                selected = category.id in selectedCustomCategoryIds,
                                onClick = {
                                    selectedCustomCategoryIds =
                                        if (category.id in selectedCustomCategoryIds) {
                                            selectedCustomCategoryIds - category.id
                                        } else {
                                            selectedCustomCategoryIds + category.id
                                        }
                                },
                                label = { Text(category.name) },
                            )
                        }
                    }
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
                            current.existing?.let { openExistingWithCategories(it) }
                        current.decision == QuickAddDecision.CREATE_PENDING -> {
                            val normalizedUrl = current.normalizedUrl.orEmpty()
                            // The pending document may not carry extra
                            // fields, so the chosen categories wait locally
                            // under the normalized URL until the speaker
                            // appears, then they are unioned in once.
                            storePendingCustomCategories(
                                context,
                                normalizedUrl,
                                orderedSelectedCustomIds(),
                            )
                            appState.createPending(
                                PendingSpeaker(
                                    linkedinUrl = normalizedUrl,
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
