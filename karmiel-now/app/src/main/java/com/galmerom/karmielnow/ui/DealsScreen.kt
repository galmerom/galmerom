package com.galmerom.karmielnow.ui

import android.app.Application
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import android.content.Intent
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Category
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.galmerom.karmielnow.data.AppConfigRepository
import com.galmerom.karmielnow.data.DealCard
import com.galmerom.karmielnow.data.DealsRepository
import com.galmerom.karmielnow.data.SignRead
import com.galmerom.karmielnow.data.SignRecognizer
import com.galmerom.karmielnow.domain.DealChain
import com.galmerom.karmielnow.domain.dealChainDisplayName
import com.galmerom.karmielnow.domain.checkCardPassword
import com.galmerom.karmielnow.domain.DealsCatalog
import com.galmerom.karmielnow.domain.dealCategories
import com.galmerom.karmielnow.domain.dealCategoryLabel
import com.galmerom.karmielnow.domain.dealChainBenefitCount
import com.galmerom.karmielnow.domain.dealChainTopDiscount
import com.galmerom.karmielnow.domain.formatDiscountPct
import com.galmerom.karmielnow.domain.filterDealChains
import com.galmerom.karmielnow.domain.sortedDealBenefits
import com.galmerom.karmielnow.domain.suggestChains
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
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
    var localOnly by remember { mutableStateOf(false) }
    var clubFilter by remember { mutableStateOf("") }
    var categoryFilter by remember { mutableStateOf("") }
    var benefitClub by remember { mutableStateOf("") }
    // R110-7: search text from before a chain was opened, restored on back.
    var queryBeforeChain by remember { mutableStateOf("") }
    var showFilterSheet by remember { mutableStateOf(false) }
    var hint by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    val focus = remember { FocusRequester() }
    val scope = rememberCoroutineScope()
    val recognizer = remember { SignRecognizer() }
    var cameraUri by remember { mutableStateOf<Uri?>(null) }
    LaunchedEffect(Unit) { model.load() }
    // R110-7/R110-8: opening a chain saves the search and keeps the selected club.
    fun openChain(chain: DealChain) {
        queryBeforeChain = query
        benefitClub = clubFilter
        chosen = chain
        hint = null
        query = chain.nameHe
    }
    fun backToList() {
        chosen = null
        query = queryBeforeChain
    }
    // System back (and the top bar back, which dispatches it) restores the search.
    BackHandler(enabled = chosen != null) { backToList() }
    fun applyPhoto(uri: Uri) {
        if (busy) return
        scope.launch {
            busy = true
            hint = null
            val outcome = withContext(Dispatchers.IO) { recognizer.recognize(context, uri, catalog.chains) }
            busy = false
            when (outcome) {
                is SignRead.Matched -> openChain(outcome.chain)
                is SignRead.Unknown -> {
                    chosen = null
                    hint = outcome.message
                }
                is SignRead.Failed -> {
                    chosen = null
                    hint = outcome.message
                }
            }
        }
    }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val uri = cameraUri
        if (ok && uri != null) applyPhoto(uri)
    }
    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) applyPhoto(uri)
    }
    val suggestions = if (chosen == null && query.isNotBlank()) suggestChains(query, catalog.chains) else emptyList()
    var cards by remember { mutableStateOf(emptyList<DealCard>()) }
    var ask by remember { mutableStateOf<DealCard?>(null) }
    var typed by remember { mutableStateOf("") }
    var passwordNote by remember { mutableStateOf<String?>(null) }
    var cardMessage by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) { cards = AppConfigRepository().load().cards }
    // Existing list filters, now behind one «סינון» button (R109-2).
    val dealClubs = catalog.chains.flatMap { it.benefits }
        .map { it.clubHe.ifBlank { it.club } }.filter { it.isNotBlank() }.distinct().sorted()
    val dealCategoryOptions = dealCategories(catalog.chains)
    val listedChains = filterDealChains(
        if (query.isBlank()) catalog.chains else suggestions,
        localOnly,
        clubFilter,
        categoryFilter,
    )
    val activeDealFilters = buildList {
        if (localOnly) add(ActiveFilter("מקומי בכרמיאל") { localOnly = false })
        if (clubFilter.isNotBlank()) add(ActiveFilter("מועדון: $clubFilter") { clubFilter = "" })
        if (categoryFilter.isNotBlank()) {
            val label = dealCategoryOptions.firstOrNull { it.first == categoryFilter }?.second ?: categoryFilter
            add(ActiveFilter("קטגוריה: $label") { categoryFilter = "" })
        }
    }
    val activeDealCount = activeFilterCount(
        listOf(localOnly, clubFilter.isNotBlank(), categoryFilter.isNotBlank()),
    )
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
        // Sign photo and gallery in one row (R4-4).
        Row(
            Modifier.fillMaxWidth().padding(top = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Button(onClick = {
                val dir = File(context.cacheDir, "camera").apply { mkdirs() }
                val file = File(dir, "deal-${System.currentTimeMillis()}.jpg").apply { createNewFile() }
                val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
                cameraUri = uri
                camera.launch(uri)
            }, modifier = Modifier.weight(1f)) { Text("צילום", maxLines = 1, softWrap = false) }
            Button(
                onClick = { gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                modifier = Modifier.weight(1f),
            ) { Text("בחירה מהגלריה", maxLines = 1, softWrap = false) }
        }
        if (busy) Text("מזהה את השלט…", style = MaterialTheme.typography.bodyLarge)
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
        ) {
            OutlinedTextField(
                query,
                { query = it; chosen = null; hint = null },
                label = { Text("או כתוב שם של חנות או רשת") },
                modifier = Modifier.weight(1f).focusRequester(focus),
            )
            UnifiedFilterButton(activeDealCount) { showFilterSheet = true }
        }
        ActiveFilterChips(activeDealFilters)
        if (showFilterSheet) {
            UnifiedFilterSheet(
                resultLabel = "הצג ${listedChains.size} רשתות",
                onReset = { localOnly = false; clubFilter = ""; categoryFilter = "" },
                onDismiss = { showFilterSheet = false },
            ) {
                FilterSection("מקום", Icons.Outlined.Place) {
                    FilterChipGroup {
                        FilterOptionChip("מקומי בכרמיאל", localOnly) { localOnly = !localOnly }
                    }
                }
                FilterSection("מועדון", Icons.Outlined.Groups) {
                    FilterChipGroup {
                        FilterOptionChip("הכל", clubFilter.isBlank()) { clubFilter = "" }
                        dealClubs.forEach { club ->
                            FilterOptionChip(club, clubFilter == club) { clubFilter = club }
                        }
                    }
                }
                FilterSection("קטגוריה", Icons.Outlined.Category) {
                    FilterChipGroup {
                        FilterOptionChip("הכל", categoryFilter.isBlank()) { categoryFilter = "" }
                        // R110-6: Hebrew label shown, raw category id filters.
                        dealCategoryOptions.forEach { (categoryId, categoryLabel) ->
                            FilterOptionChip(categoryLabel, categoryFilter == categoryId) { categoryFilter = categoryId }
                        }
                    }
                }
            }
        }
        hint?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        val card = ask
        if (card != null) {
            AlertDialog(
                onDismissRequest = { ask = null },
                containerColor = androidx.compose.ui.graphics.Color.White,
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
                containerColor = androidx.compose.ui.graphics.Color.White,
                title = { Text("כרטיס") },
                text = { Text(text) },
                confirmButton = { TextButton(onClick = { cardMessage = null }) { Text("סגור") } },
            )
        }
        val chain = chosen
        if (chain != null) {
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                TextButton(onClick = { backToList() }) { Text("חזרה לרשימה") }
                Text(
                    dealChainDisplayName(chain),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                )
                if (chain.benefits.isEmpty()) Text("לא מצאתי הטבה ידועה ברשת הזאת")
                // Club filter for this chain's benefits (R4-5).
                val clubs = chain.benefits.map { it.clubHe.ifBlank { it.club } }
                    .filter { it.isNotBlank() }.distinct().sorted()
                if (clubs.size > 1) {
                    FilterBar {
                        FilterChipToggle("כל המועדונים", benefitClub.isBlank()) { benefitClub = "" }
                        clubs.forEach { club ->
                            FilterChipToggle(club, benefitClub == club) { benefitClub = club }
                        }
                    }
                }
                // Benefits sorted by discount, highest first (R4-5), each in
                // its own rounded box with how-to-use text (R110-9/R110-5).
                sortedDealBenefits(chain, benefitClub).forEach { benefit ->
                    DealBenefitBox(benefit) { url -> openHttp(context, url) }
                }
            }
        } else {
            // Compact chain list on entry (R4-4), before any search.
            val listed = listedChains
            LazyColumn(
                Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(listed, key = { it.chainId.ifBlank { it.nameHe } }) { item ->
                    val fresh = (item.firstSeenAt ?: 0L) > dotFloor
                    // R110-9: one white rounded card per chain, discount badge,
                    // Hebrew + English name, category and local mark. Stats
                    // follow the selected club (R110-8).
                    Surface(
                        Modifier.fillMaxWidth().clickable { openChain(item) },
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surface,
                    ) {
                        Row(
                            Modifier.fillMaxWidth().padding(14.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            dealChainTopDiscount(item, clubFilter)?.let { top ->
                                Text(
                                    "עד ${formatDiscountPct(top)}%",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    maxLines = 1,
                                    softWrap = false,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(50))
                                        .background(MaterialTheme.colorScheme.primaryContainer)
                                        .padding(horizontal = 10.dp, vertical = 6.dp),
                                )
                            }
                            Column(Modifier.weight(1f)) {
                                Text(
                                    dealChainDisplayName(item) + if (fresh) " · חדש" else "",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                )
                                Text(
                                    listOfNotNull(
                                        dealCategoryLabel(item).ifBlank { null },
                                        if (item.localKarmiel) "מקומי בכרמיאל" else null,
                                        "${dealChainBenefitCount(item, clubFilter)} הטבות",
                                    ).joinToString(" · "),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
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
