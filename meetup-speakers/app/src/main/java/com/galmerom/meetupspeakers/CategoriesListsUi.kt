package com.galmerom.meetupspeakers

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

/**
 * Compact dialogs for custom categories and named lists (1.0.2).
 * Choices are always a scrollable checkbox list, never a wall of buttons.
 */

@Composable
fun AddCategoryDialog(
    existingNames: List<String>,
    onDismiss: () -> Unit,
    onAdd: (String) -> Unit,
) {
    var name by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    OpaqueAppDialog(
        title = "הוספת קטגוריה",
        onDismiss = onDismiss,
        confirmText = "הוספה",
        dismissText = "ביטול",
        onConfirm = {
            when (validateNewCategoryName(name, existingNames)) {
                CategoryNameCheck.BLANK -> error = "צריך להזין שם קטגוריה."
                CategoryNameCheck.DUPLICATE -> error = "הקטגוריה כבר קיימת."
                CategoryNameCheck.TOO_LONG ->
                    error = "שם הקטגוריה ארוך מדי. עד 40 תווים."
                CategoryNameCheck.VALID -> onAdd(name.trim())
            }
        },
    ) {
        OutlinedTextField(
            value = name,
            onValueChange = {
                name = it
                error = null
            },
            placeholder = { Text("שם הקטגוריה", maxLines = 1) },
            singleLine = true,
            maxLines = 1,
            modifier = Modifier.fillMaxWidth(),
        )
        error?.let { Text(it, color = StatusColors.irrelevant) }
    }
}

@Composable
fun ListNameDialog(
    title: String,
    initialName: String,
    existingNames: List<String>,
    confirmText: String,
    onDismiss: () -> Unit,
    onConfirmName: (String) -> Unit,
) {
    var name by remember(initialName) { mutableStateOf(initialName) }
    var error by remember { mutableStateOf<String?>(null) }
    OpaqueAppDialog(
        title = title,
        onDismiss = onDismiss,
        confirmText = confirmText,
        dismissText = "ביטול",
        onConfirm = {
            when (validateListName(name, existingNames)) {
                ListNameCheck.BLANK -> error = "צריך להזין שם רשימה."
                ListNameCheck.DUPLICATE -> error = "הרשימה כבר קיימת."
                ListNameCheck.TOO_LONG -> error = "שם הרשימה ארוך מדי. עד 60 תווים."
                ListNameCheck.VALID -> onConfirmName(name.trim())
            }
        },
    ) {
        OutlinedTextField(
            value = name,
            onValueChange = {
                name = it
                error = null
            },
            placeholder = { Text("שם הרשימה", maxLines = 1) },
            singleLine = true,
            maxLines = 1,
            modifier = Modifier.fillMaxWidth(),
        )
        error?.let { Text(it, color = StatusColors.irrelevant) }
    }
}

/** One checkbox row inside a scrollable dialog list. */
@Composable
fun CheckboxRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    trailingText: String? = null,
) {
    Row(
        modifier = Modifier.fillMaxWidth().clickable { onCheckedChange(!checked) },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Checkbox(checked = checked, onCheckedChange = onCheckedChange)
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (trailingText != null) {
            Text(
                text = trailingText,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** Scrollable column for dialog checkbox lists (bounded height). */
@Composable
fun ScrollableCheckboxColumn(content: @Composable () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 320.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        content()
    }
}

/** Compact «+ …» text action used inside dialogs and filter rows. */
@Composable
fun AddActionButton(text: String, onClick: () -> Unit) {
    TextButton(onClick = onClick) {
        Text(text, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}


// ------------------------------------------------------------ 1.0.9 management dialogs

/**
 * Opaque management dialog shell (1.0.9): bold title on the right, circular
 * close button on the left, divider, scrollable content and a sticky footer
 * button that stays visible below the list. Same opaque white surface and
 * 24 dp corners as [OpaqueAppDialog], which keeps its bottom buttons for
 * every other dialog.
 */
@Composable
private fun ManagementDialogShell(
    title: String,
    footerText: String,
    onFooterClick: () -> Unit,
    onDismiss: () -> Unit,
    content: @Composable () -> Unit,
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier.padding(24.dp).fillMaxWidth().alpha(1f),
            shape = RoundedCornerShape(24.dp),
            color = OpaqueSurface,
            contentColor = OpaqueOnSurface,
            tonalElevation = 0.dp,
            shadowElevation = 8.dp,
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = OpaqueOnSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surfaceVariant),
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_close),
                            contentDescription = "סגירה",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 460.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    content()
                }
                Button(
                    onClick = onFooterClick,
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                    ),
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                ) {
                    Text(
                        text = footerText,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

/** One rounded item card in a management dialog (1.0.9). */
@Composable
private fun ManagementCard(content: @Composable () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .border(
                width = 1.dp,
                color = MaterialTheme.colorScheme.outlineVariant,
                shape = RoundedCornerShape(16.dp),
            )
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        content()
    }
}

/** Small «מוסתרת» pill badge next to a hidden item name. */
@Composable
private fun HiddenBadge() {
    Text(
        text = "מוסתרת",
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .padding(horizontal = 10.dp, vertical = 3.dp),
    )
}

/** Small light-blue speaker-count badge: «N מרצים» / «אין מרצים» (C3, D3). */
@Composable
private fun SpeakerCountBadge(count: Int) {
    Text(
        text = speakerCountBadgeText(count),
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.Bold,
        color = Color(0xFF1565C0),
        maxLines = 1,
        softWrap = false,
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(Color(0xFFE3EDF9))
            .padding(horizontal = 10.dp, vertical = 3.dp),
    )
}

/**
 * Bold item name on the right, then the speaker-count badge when a count
 * was supplied, then the «מוסתרת» badge when hidden.
 */
@Composable
private fun ManagementNameRow(name: String, hidden: Boolean, count: Int? = null) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = name,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = if (hidden) {
                MaterialTheme.colorScheme.onSurfaceVariant
            } else {
                MaterialTheme.colorScheme.onSurface
            },
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false),
        )
        if (count != null) SpeakerCountBadge(count)
        if (hidden) HiddenBadge()
    }
}

/** Compact action pill with a small icon before the label (right in RTL). */
@Composable
private fun ManagementActionPill(
    label: String,
    iconRes: Int,
    background: Color,
    foreground: Color,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .heightIn(min = 36.dp)
            .clip(RoundedCornerShape(50))
            .background(background)
            .clickable { onClick() }
            .padding(horizontal = 12.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = null,
            tint = foreground,
            modifier = Modifier.size(17.dp),
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = foreground,
            maxLines = 1,
            softWrap = false,
        )
    }
}

/** «הסתר» / «החזר» pill: eye-off / eye, soft neutral gray. */
@Composable
private fun HideRestorePill(hidden: Boolean, onClick: () -> Unit) {
    ManagementActionPill(
        label = if (hidden) "החזר" else "הסתר",
        iconRes = if (hidden) R.drawable.ic_visibility else R.drawable.ic_visibility_off,
        background = OpaqueSurface,
        foreground = MaterialTheme.colorScheme.onSurfaceVariant,
        onClick = onClick,
    )
}

/** «שינוי שם» pill: pencil, soft blue tint. */
@Composable
private fun RenamePill(onClick: () -> Unit) {
    ManagementActionPill(
        label = "שינוי שם",
        iconRes = R.drawable.ic_edit,
        background = MaterialTheme.colorScheme.primaryContainer,
        foreground = MaterialTheme.colorScheme.primary,
        onClick = onClick,
    )
}

/** «מחיקה» pill: trash, red on a soft red tint, at the left end. */
@Composable
private fun DeletePill(onClick: () -> Unit) {
    ManagementActionPill(
        label = "מחיקה",
        iconRes = R.drawable.ic_delete,
        background = Color(0xFFFDECEC),
        foreground = Color(0xFFC62828),
        onClick = onClick,
    )
}

/** Small muted section label, aligned to the right. */
@Composable
private fun ManagementSectionLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
    )
}

/**
 * «ניהול קטגוריות» (1.0.3), opened from the right-side drawer: hide or
 * restore built-in categories, rename or delete custom categories, and add
 * a new one. One scrollable list, never a wall of buttons.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CategoryManagementDialog(
    builtInDomains: List<String>,
    hiddenBuiltInDomains: List<String>,
    customCategories: List<CustomCategory>,
    customCounts: Map<String, Int> = emptyMap(),
    builtInCounts: Map<String, Int> = emptyMap(),
    onHideBuiltIn: (String) -> Unit,
    onRestoreBuiltIn: (String) -> Unit,
    onRenameCustom: (CustomCategory, String) -> Unit,
    onDeleteCustom: (CustomCategory) -> Unit,
    onAddCustom: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var renameTarget by remember { mutableStateOf<CustomCategory?>(null) }
    var deleteTarget by remember { mutableStateOf<CustomCategory?>(null) }
    var showAddDialog by remember { mutableStateOf(false) }
    val existingNames = builtInDomains + customCategories.map { it.name }

    ManagementDialogShell(
        title = "ניהול קטגוריות",
        footerText = "+ הוסף קטגוריה",
        onFooterClick = { showAddDialog = true },
        onDismiss = onDismiss,
    ) {
        ManagementSectionLabel("קטגוריות מובנות")
        builtInDomains.forEach { domain ->
            val hidden = domain in hiddenBuiltInDomains
            ManagementCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = domain,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = if (hidden) {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        builtInCounts[domain]?.let { count ->
                            SpeakerCountBadge(count)
                        }
                        if (hidden) HiddenBadge()
                    }
                    HideRestorePill(hidden = hidden) {
                        if (hidden) onRestoreBuiltIn(domain) else onHideBuiltIn(domain)
                    }
                }
            }
        }
        if (customCategories.isNotEmpty()) {
            ManagementSectionLabel("קטגוריות שהוספת")
            customCategories.forEach { category ->
                ManagementCard {
                    ManagementNameRow(
                        name = category.name,
                        hidden = false,
                        count = customCounts[category.id],
                    )
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        RenamePill { renameTarget = category }
                        DeletePill { deleteTarget = category }
                    }
                }
            }
        }
    }

    renameTarget?.let { category ->
        RenameCategoryDialog(
            category = category,
            existingNames = existingNames,
            onDismiss = { renameTarget = null },
            onRename = { name ->
                renameTarget = null
                onRenameCustom(category, name)
            },
        )
    }

    deleteTarget?.let { category ->
        OpaqueAppDialog(
            title = "מחיקת קטגוריה",
            onDismiss = { deleteTarget = null },
            confirmText = "מחיקה",
            dismissText = "ביטול",
            onConfirm = {
                deleteTarget = null
                onDeleteCustom(category)
            },
        ) {
            Text("למחוק את הקטגוריה? המרצים עצמם לא יימחקו.")
        }
    }

    if (showAddDialog) {
        AddCategoryDialog(
            existingNames = existingNames,
            onDismiss = { showAddDialog = false },
            onAdd = { name ->
                showAddDialog = false
                onAddCustom(name)
            },
        )
    }
}

/** Single-line rename dialog, prefilled; keeping the same name is allowed. */
@Composable
fun RenameCategoryDialog(
    category: CustomCategory,
    existingNames: List<String>,
    onDismiss: () -> Unit,
    onRename: (String) -> Unit,
) {
    var name by remember(category.id) { mutableStateOf(category.name) }
    var error by remember { mutableStateOf<String?>(null) }
    OpaqueAppDialog(
        title = "שינוי שם קטגוריה",
        onDismiss = onDismiss,
        confirmText = "שמירה",
        dismissText = "ביטול",
        onConfirm = {
            when (validateRenameCategoryName(name, existingNames, category.name)) {
                CategoryNameCheck.BLANK -> error = "צריך להזין שם קטגוריה."
                CategoryNameCheck.DUPLICATE -> error = "הקטגוריה כבר קיימת."
                CategoryNameCheck.TOO_LONG ->
                    error = "שם הקטגוריה ארוך מדי. עד 40 תווים."
                CategoryNameCheck.VALID -> onRename(name.trim())
            }
        },
    ) {
        OutlinedTextField(
            value = name,
            onValueChange = {
                name = it
                error = null
            },
            placeholder = { Text("שם הקטגוריה", maxLines = 1) },
            singleLine = true,
            maxLines = 1,
            modifier = Modifier.fillMaxWidth(),
        )
        error?.let { Text(it, color = StatusColors.irrelevant) }
    }
}

/**
 * «שיוך לרשימות» (1.0.4), opened by «✓ מעניין»: multi-select over
 * «מעניינים» and every active (non-hidden) custom list, each with its
 * visible-speaker count. Nothing changes until «שמירה». A newly created
 * list appears checked and the dialog stays open.
 */
@Composable
fun SpeakerListsAssignmentDialog(
    speaker: Speaker,
    activeLists: List<NamedSpeakerList>,
    interestingCount: Int,
    listCounts: Map<String, Int>,
    allListNames: List<String>,
    onCreateList: (String) -> Unit,
    onSave: (Boolean, Set<String>) -> Unit,
    onDismiss: () -> Unit,
) {
    var interestingChecked by remember(speaker.id) {
        mutableStateOf(speaker.relevance == Relevance.INTERESTING)
    }
    var selectedListIds by remember(speaker.id) {
        mutableStateOf(
            activeLists.filter { speaker.id in it.speakerIds }.map { it.id }.toSet(),
        )
    }
    var showCreateDialog by remember { mutableStateOf(false) }
    var pendingNewListName by remember { mutableStateOf<String?>(null) }
    val knownListIds = remember(speaker.id) { activeLists.map { it.id }.toSet() }

    // The created list arrives through the lists flow; check it once it does.
    LaunchedEffect(activeLists, pendingNewListName) {
        val pending = pendingNewListName
        if (pending != null) {
            val created = activeLists.firstOrNull {
                it.id !in knownListIds && it.name == pending
            }
            if (created != null) {
                selectedListIds = selectedListIds + created.id
                pendingNewListName = null
            }
        }
    }

    OpaqueAppDialog(
        title = "שיוך לרשימות",
        onDismiss = onDismiss,
        confirmText = "שמירה",
        dismissText = "ביטול",
        onConfirm = { onSave(interestingChecked, selectedListIds) },
    ) {
        Text(
            text = bidi(speaker.name) + " · אפשר לבחור יותר מרשימה אחת",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        ScrollableCheckboxColumn {
            CheckboxRow(
                label = "מעניינים",
                checked = interestingChecked,
                onCheckedChange = { interestingChecked = it },
                trailingText = interestingCount.toString(),
            )
            activeLists.forEach { list ->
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
                    trailingText = (listCounts[list.id] ?: 0).toString(),
                )
            }
        }
        AddActionButton("+ רשימה חדשה") { showCreateDialog = true }
    }

    if (showCreateDialog) {
        ListNameDialog(
            title = "רשימה חדשה",
            initialName = "",
            existingNames = listOf("מעניינים") + allListNames,
            confirmText = "הוספה",
            onDismiss = { showCreateDialog = false },
            onConfirmName = { name ->
                showCreateDialog = false
                pendingNewListName = name
                onCreateList(name)
            },
        )
    }
}

/**
 * «ניהול רשימות» (1.0.4), opened from the right-side drawer: hide or
 * restore, rename and delete custom lists, and add a new one. Hidden lists
 * keep every speaker. «מעניינים» is built in and is not managed here.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ListManagementDialog(
    lists: List<NamedSpeakerList>,
    hiddenListIds: Set<String>,
    speakerCounts: Map<String, Int> = emptyMap(),
    onHide: (NamedSpeakerList) -> Unit,
    onRestore: (NamedSpeakerList) -> Unit,
    onRename: (NamedSpeakerList, String) -> Unit,
    onDelete: (NamedSpeakerList) -> Unit,
    onAdd: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var renameTarget by remember { mutableStateOf<NamedSpeakerList?>(null) }
    var deleteTarget by remember { mutableStateOf<NamedSpeakerList?>(null) }
    var showAddDialog by remember { mutableStateOf(false) }

    ManagementDialogShell(
        title = "ניהול רשימות",
        footerText = "+ רשימה חדשה",
        onFooterClick = { showAddDialog = true },
        onDismiss = onDismiss,
    ) {
        if (lists.isEmpty()) {
            Text(
                text = "אין רשימות מותאמות.",
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        } else {
            lists.forEach { list ->
                val hidden = list.id in hiddenListIds
                ManagementCard {
                    ManagementNameRow(
                        name = list.name,
                        hidden = hidden,
                        count = speakerCounts[list.id],
                    )
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        HideRestorePill(hidden = hidden) {
                            if (hidden) onRestore(list) else onHide(list)
                        }
                        RenamePill { renameTarget = list }
                        DeletePill { deleteTarget = list }
                    }
                }
            }
        }
    }

    renameTarget?.let { list ->
        ListNameDialog(
            title = "שינוי שם רשימה",
            initialName = list.name,
            existingNames = listOf("מעניינים") +
                lists.filter { it.id != list.id }.map { it.name },
            confirmText = "שמירה",
            onDismiss = { renameTarget = null },
            onConfirmName = { name ->
                renameTarget = null
                onRename(list, name)
            },
        )
    }

    deleteTarget?.let { list ->
        OpaqueAppDialog(
            title = "מחיקת רשימה",
            onDismiss = { deleteTarget = null },
            confirmText = "מחיקה",
            dismissText = "ביטול",
            onConfirm = {
                deleteTarget = null
                onDelete(list)
            },
        ) {
            Text("למחוק את הרשימה? המרצים עצמם לא יימחקו.")
        }
    }

    if (showAddDialog) {
        ListNameDialog(
            title = "רשימה חדשה",
            initialName = "",
            existingNames = listOf("מעניינים") + lists.map { it.name },
            confirmText = "הוספה",
            onDismiss = { showAddDialog = false },
            onConfirmName = { name ->
                showAddDialog = false
                onAdd(name)
            },
        )
    }
}
