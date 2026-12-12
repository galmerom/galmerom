package com.galmerom.readar.ui

import android.Manifest
import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Surface
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.FileProvider
import coil3.compose.AsyncImage
import com.galmerom.readar.data.BookHit
import com.galmerom.readar.domain.Book
import com.galmerom.readar.domain.FontScale
import com.galmerom.readar.domain.OTHER_ID
import com.galmerom.readar.domain.Recommendation
import com.galmerom.readar.domain.SELF_ID
import com.galmerom.readar.domain.Themes
import com.galmerom.readar.domain.Weights
import com.galmerom.readar.domain.alreadyReadLabel
import com.galmerom.readar.domain.archiveGroups
import com.galmerom.readar.domain.buildGroups
import com.galmerom.readar.domain.displayAuthor
import com.galmerom.readar.domain.displayTitle
import com.galmerom.readar.domain.matchesQuery
import com.galmerom.readar.domain.personName
import com.galmerom.readar.domain.titleHintFromLink
import com.galmerom.readar.domain.yearStats
import java.io.File
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlinx.coroutines.delay

@Composable
fun SidePage(state: HomeState, vm: ReadarViewModel) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        TextButton(onClick = { vm.go(Screen.Home) }) { Text("חזרה") }
        when (state.screen) {
            Screen.Archive -> ArchivePage(state, vm)
            Screen.People -> PeoplePage(state, vm)
            Screen.Stats -> StatsPage(state)
            Screen.Weights -> WeightsPage(state, vm)
            Screen.Font -> FontPage(state, vm)
            Screen.Export -> ExportPage(vm)
            Screen.Themes -> ThemesPage(state, vm)
            Screen.Genres -> GenresPage(state, vm)
            Screen.Account -> AccountPage(state, vm)
            Screen.Home -> Unit
        }
    }
}

@Composable
private fun ArchivePage(state: HomeState, vm: ReadarViewModel) {
    Text("ארכיון", style = MaterialTheme.typography.headlineSmall)
    OutlinedTextField(state.search, vm::setSearch, modifier = Modifier.fillMaxWidth(), label = { Text("חיפוש") }, singleLine = true)
    val groups = archiveGroups(buildGroups(state.books, state.recs, state.settings.weights))
        .filter { matchesQuery(it, state.search, state.genre) }
    val player = rememberPlayer()
    if (groups.isEmpty()) {
        Text("הארכיון ריק. ספרים שסימנת «קראתי» יופיעו כאן.")
    }
    groups.forEach { group ->
        BookCard(
            group = group,
            fresh = state.archiveMark > 0L && (group.book.archivedAt ?: 0L) > state.archiveMark,
            expanded = state.expandedBookId == group.book.id,
            peopleName = personName(state.people, group.book.recipientId),
            showRecipient = false,
            player = player,
            vm = vm,
            context = LocalContext.current,
        )
        if (group.book.review?.isNotBlank() == true) Text("ביקורת: ${group.book.review}")
        Row {
            TextButton(onClick = { vm.popup(Popup.Review(group.book.id)) }) { Text("עריכת ביקורת") }
            TextButton(onClick = { vm.restore(group.book.id) }) { Text("החזר לפיד") }
        }
    }
}

@Composable
private fun PeoplePage(state: HomeState, vm: ReadarViewModel) {
    Text("אנשים", style = MaterialTheme.typography.headlineSmall)
    Text("כל המלצה אפשר לשייך למישהו אחר. מחיקת שם מעבירה את ההמלצות שלו אל «אחר».")
    state.people.forEach { person ->
        Card(Modifier.fillMaxWidth()) {
            Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(person.name, modifier = Modifier.weight(1f), fontWeight = FontWeight.Bold)
                if (!person.locked) {
                    TextButton(onClick = { vm.popup(Popup.PersonName(person.id)) }) { Text("עריכה") }
                    TextButton(onClick = { vm.popup(Popup.DeletePerson(person.id)) }) { Text("מחיקה") }
                }
            }
        }
    }
    Button(onClick = { vm.popup(Popup.PersonName(null)) }) { Text("הוספת אדם") }
}

@Composable
private fun StatsPage(state: HomeState) {
    val year = ZonedDateTime.now(ZoneId.of("Asia/Jerusalem")).year
    val stats = yearStats(state.books, state.recs, year)
    Text("סטטיסטיקה $year", style = MaterialTheme.typography.headlineSmall)
    Text("ספרים שנקראו השנה: ${stats.booksRead}")
    Text(
        if (stats.averageRating == null) "עדיין אין דירוג ממוצע."
        else "דירוג ממוצע: ${"%.1f".format(stats.averageRating)}★",
    )
    if (stats.topGenres.isEmpty()) {
        Text("עדיין אין ז׳אנרים אהובים. הם יופיעו אחרי שתסמני ספרים כ«קראתי».")
    } else {
        Text("ז׳אנרים אהובים:")
        stats.topGenres.forEach { (genre, count) -> Text("$genre — $count") }
    }
    Text(stats.bestRecommender?.let { "הממליץ הכי מדויק: $it" } ?: "עדיין אין ממליץ מצטיין. צריך דירוגים ושם של «ממי ההמלצה».")
}

@Composable
private fun WeightsPage(state: HomeState, vm: ReadarViewModel) {
    Text("משקלי המלצה", style = MaterialTheme.typography.headlineSmall)
    Text("שינוי כאן מחשב מחדש את הציון ואת גודל הבועות של כל הספרים.")
    val current = state.settings.weights.values
    var fields by remember(current) { mutableStateOf(current.map { it.toString() }) }
    fields.forEachIndexed { index, value ->
        OutlinedTextField(
            value = value,
            onValueChange = { typed -> fields = fields.toMutableList().also { it[index] = typed } },
            label = { Text("${index + 1} ספרים") },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
        )
    }
    Row {
        Button(onClick = {
            val parsed = fields.map { it.toDoubleOrNull() }
            if (parsed.any { it == null || it <= 0.0 }) {
                vm.setBanner("כל משקל צריך להיות מספר גדול מאפס.")
            } else {
                vm.setWeights(Weights(parsed.filterNotNull()))
                vm.setBanner("המשקלים עודכנו, והציונים חושבו מחדש.")
            }
        }) { Text("שמירה") }
        TextButton(onClick = {
            fields = Weights.DEFAULT_WEIGHTS.map { it.toString() }
            vm.setWeights(Weights())
        }) { Text("ברירת מחדל") }
    }
}

@Composable
private fun FontPage(state: HomeState, vm: ReadarViewModel) {
    Text("גודל פונט", style = MaterialTheme.typography.headlineSmall)
    Text("אפשר גם להקטין, לא רק להגדיל.")
    Text("גודל נוכחי: ${"%.0f".format(state.settings.fontScale * 100)}%")
    Text("ככה נראה טקסט של ספר בפיד.", style = MaterialTheme.typography.titleLarge)
    Row {
        Button(onClick = { vm.setFont(FontScale.smaller(state.settings.fontScale)) }) { Text("קטן יותר") }
        Button(onClick = { vm.setFont(FontScale.larger(state.settings.fontScale)) }) { Text("גדול יותר") }
    }
}

@Composable
private fun ExportPage(vm: ReadarViewModel) {
    val context = LocalContext.current
    Text("ייצוא רשימת ספרים", style = MaterialTheme.typography.headlineSmall)
    Button(onClick = { vm.export(context, asJson = false) }) { Text("טקסט") }
    Button(onClick = { vm.export(context, asJson = true) }) { Text("JSON") }
}

@Composable
private fun GenresPage(state: HomeState, vm: ReadarViewModel) {
    val names = (com.galmerom.readar.domain.builtinGenres + state.books.map { it.genre.trim() })
        .filter { it.isNotBlank() }
        .distinct()
        .sorted()
    var editing by remember { mutableStateOf<String?>(null) }
    Text("צבעי ז׳אנר", style = MaterialTheme.typography.headlineSmall)
    Text("הרקע של הבועה נצבע לפי הז׳אנר. הכריכה יושבת מעליו.")
    names.forEach { name ->
        val color = com.galmerom.readar.domain.genreColor(name, state.settings.genreColors)
        Row(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(Color.White)
                .clickable { editing = name }
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(Modifier.size(36.dp).clip(CircleShape).background(Color(color)))
            Text(name, modifier = Modifier.weight(1f), color = Color(0xFF1A1A1A), fontWeight = FontWeight.Bold)
        }
    }
    TextButton(onClick = vm::resetGenreColors) { Text("איפוס לברירת מחדל") }
    editing?.let { name ->
        Dialog(onDismissRequest = { editing = null }, properties = dialogProperties) {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = DialogSurface,
                contentColor = DialogInk,
                tonalElevation = 0.dp,
                shadowElevation = 16.dp,
                modifier = Modifier.statusBarsPadding().navigationBarsPadding(),
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("צבע ל$name", fontWeight = FontWeight.Bold, color = DialogInk)
                    com.galmerom.readar.domain.genreSwatches.chunked(4).forEach { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            row.forEach { swatch ->
                                Box(
                                    Modifier
                                        .size(44.dp)
                                        .clip(CircleShape)
                                        .background(Color(swatch))
                                        .clickable {
                                            vm.setGenreColor(name, swatch)
                                            editing = null
                                        },
                                )
                            }
                        }
                    }
                    TextButton(onClick = { editing = null }) { Text("ביטול") }
                }
            }
        }
    }
}

@Composable
private fun ThemesPage(state: HomeState, vm: ReadarViewModel) {
    Text("ערכת צבע", style = MaterialTheme.typography.headlineSmall)
    Text("הערכה משנה את צבע ההדגשה וגם את גוון הרקע.")
    Themes.options.forEach { option ->
        Row(
            Modifier
                .fillMaxWidth()
                .clip(androidx.compose.foundation.shape.RoundedCornerShape(12.dp))
                .background(Color(option.background))
                .clickable { vm.setTheme(option.id) }
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(Modifier.size(28.dp).clip(CircleShape).background(Color(option.accent)))
            Box(Modifier.size(28.dp).clip(CircleShape).background(Color(option.highlight)))
            Text(option.name, color = Color(option.accent), fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            if (state.settings.themeId == option.id) Text("נבחרה")
        }
    }
}

@Composable
private fun AccountPage(state: HomeState, vm: ReadarViewModel) {
    val context = LocalContext.current
    Text("חשבון Google", style = MaterialTheme.typography.headlineSmall)
    Text("התמלול רץ דרך Firebase, בלי מפתח ובלי הגדרה נוספת.")
    when (val gate = state.gate) {
        is Gate.Ready -> {
            Text(gate.email ?: "מחוברת")
            Button(onClick = vm::signOut) { Text("יציאה") }
        }
        else -> {
            state.authError?.let { Text(it) }
            Button(onClick = { vm.signIn(context) }, enabled = !state.signingIn) {
                Text(if (state.signingIn) "מתחברת…" else "כניסה עם Google")
            }
        }
    }
}

@Composable
fun PopupHost(state: HomeState, vm: ReadarViewModel, onMic: () -> Unit) {
    val popup = state.popup ?: return
    when (popup) {
        is Popup.Manual -> ManualDialog(popup.link, popup.title, state, vm, onMic)
        is Popup.Share -> ManualDialog(linkFrom(popup.raw), titleHintFromLink(popup.raw).orEmpty(), state, vm, onMic, popup.raw)
        is Popup.EditBook -> EditBookDialog(popup.bookId, state, vm)
        is Popup.EditRec -> EditRecDialog(popup.recId, state, vm)
        is Popup.DeleteBook -> ConfirmDialog("למחוק את הספר?", "הספר וכל ההמלצות שלו יימחקו.") {
            vm.deleteBook(popup.bookId)
        }
        is Popup.DeleteRec -> ConfirmDialog("למחוק את ההמלצה?", "אפשר להוסיף אותה שוב בהקלטה חדשה.") {
            vm.deleteRec(popup.recId)
        }
        is Popup.Read -> ReadDialog(popup.bookId, state, vm)
        is Popup.ArchiveChoice -> ChoiceDialog(popup.recId, state, vm)
        is Popup.Zoom -> ZoomDialog(popup.title, popup.model) { vm.popup(null) }
        is Popup.Assign -> AssignDialog(popup.recId, state, vm)
        is Popup.Merge -> PickBookDialog("לאחד עם איזה ספר?", popup.bookId, state) { vm.merge(popup.bookId, it) }
        is Popup.Move -> PickBookDialog("להעביר את ההמלצה לאיזה ספר?", null, state) { vm.moveRec(popup.recId, it) }
        is Popup.Reassign -> PickPersonDialog(state) { vm.reassign(popup.recId, it) }
        is Popup.PersonName -> PersonDialog(popup.personId, state, vm)
        is Popup.DeletePerson -> {
            val name = state.people.find { it.id == popup.personId }?.name ?: ""
            ConfirmDialog("למחוק את $name?", "ההמלצות של $name יעברו אל «אחר».") { vm.deletePerson(popup.personId) }
        }
        is Popup.Review -> ReviewDialog(popup.bookId, state, vm)
    }
}

@Composable
private fun ManualDialog(
    presetLink: String,
    presetTitle: String,
    state: HomeState,
    vm: ReadarViewModel,
    onMic: () -> Unit,
    rawShare: String = "",
) {
    var title by remember { mutableStateOf(presetTitle) }
    var author by remember { mutableStateOf("") }
    var genre by remember { mutableStateOf("") }
    var cover by remember { mutableStateOf<String?>(null) }
    var volume by remember { mutableStateOf<String?>(null) }
    var icons by remember { mutableIntStateOf(3) }
    var fromWhom by remember { mutableStateOf("") }
    var link by remember { mutableStateOf(presetLink) }
    var note by remember { mutableStateOf(if (presetLink.isBlank()) rawShare else "") }
    var recipient by remember { mutableStateOf(SELF_ID) }
    var hits by remember { mutableStateOf<List<BookHit>>(emptyList()) }
    LaunchedEffect(title) {
        if (title.trim().length < 2) {
            hits = emptyList()
            return@LaunchedEffect
        }
        delay(400)
        hits = runCatching { vm.lookup(title) }.getOrDefault(emptyList())
    }
    LaunchedEffect(link) {
        if (title.isBlank() && link.startsWith("http")) {
            vm.pageTitle(link)?.let { title = it }
        }
    }
    FormDialog(if (rawShare.isBlank()) "המלצה ידנית" else "הוספה מקישור") {
        if (rawShare.isNotBlank()) Text("אפשר להקליט או להקליד. הקישור כבר ממולא.")
        OutlinedTextField(title, { title = it }, label = { Text("שם הספר או הערה") }, modifier = Modifier.fillMaxWidth())
        hits.take(4).forEach { hit ->
            Text(
                "${hit.title} — ${hit.author}",
                modifier = Modifier.fillMaxWidth().clickable {
                    title = hit.title
                    author = hit.author
                    genre = hit.genre
                    cover = hit.coverUrl
                    volume = hit.volumeKey
                    hits = emptyList()
                }.padding(vertical = 4.dp),
            )
        }
        OutlinedTextField(author, { author = it }, label = { Text("מחבר") }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(genre, { genre = it }, label = { Text("ז׳אנר") }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(fromWhom, { fromWhom = it }, label = { Text("ממי ההמלצה") }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(link, { link = it }, label = { Text("קישור") }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(note, { note = it }, label = { Text("הערה") }, modifier = Modifier.fillMaxWidth())
        Text("משקל")
        WeightIcons(icons) { icons = it }
        Text("נמען")
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            state.people.forEach { person ->
                FilterChip(selected = recipient == person.id, onClick = { recipient = person.id }, label = { Text(person.name) })
            }
        }
        Row {
            Button(onClick = {
                vm.manualAdd(
                    titles = listOf(title),
                    authors = listOf(author),
                    genre = genre,
                    coverUrl = cover,
                    volumeKey = volume,
                    icons = icons,
                    fromWhom = fromWhom,
                    link = link,
                    recipientId = recipient,
                    note = note.ifBlank { title },
                )
            }) { Text("שמירה") }
            TextButton(onClick = onMic) { Text("הקלטה") }
            TextButton(onClick = { vm.popup(null) }) { Text("ביטול") }
        }
    }
}

@Composable
private fun EditBookDialog(bookId: String, state: HomeState, vm: ReadarViewModel) {
    val book = state.books.find { it.id == bookId } ?: return
    var title by remember { mutableStateOf(book.displayTitle()) }
    var author by remember { mutableStateOf(book.displayAuthor()) }
    var genre by remember { mutableStateOf(book.genre) }
    val context = LocalContext.current
    val cameraUri = remember { mutableStateOf<Uri?>(null) }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val uri = cameraUri.value
        if (ok && uri != null) readCover(context, uri, bookId, vm)
    }
    val permit = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (!granted) {
            vm.setBanner("כדי לצלם כריכה צריך לאשר את המצלמה.")
            return@rememberLauncherForActivityResult
        }
        val uri = captureUri(context)
        cameraUri.value = uri
        camera.launch(uri)
    }
    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) readCover(context, uri, bookId, vm)
    }
    FormDialog("עריכת ספר") {
        OutlinedTextField(title, { title = it }, modifier = Modifier.fillMaxWidth(), label = { Text("שם") })
        OutlinedTextField(author, { author = it }, modifier = Modifier.fillMaxWidth(), label = { Text("מחבר") })
        OutlinedTextField(genre, { genre = it }, modifier = Modifier.fillMaxWidth(), label = { Text("ז׳אנר") })
        Row {
            TextButton(onClick = { permit.launch(Manifest.permission.CAMERA) }) { Text("מצלמה") }
            TextButton(onClick = { gallery.launch("image/*") }) { Text("גלריה") }
        }
        Row {
            Button(onClick = {
                vm.saveBook(book.copy(titles = listOf(title).filter { it.isNotBlank() }, authors = listOf(author).filter { it.isNotBlank() }, genre = genre))
                vm.popup(null)
            }) { Text("שמירה") }
            TextButton(onClick = { vm.popup(null) }) { Text("ביטול") }
        }
    }
}

@Composable
private fun EditRecDialog(recId: String, state: HomeState, vm: ReadarViewModel) {
    val rec = state.recs.find { it.id == recId } ?: return
    var text by remember { mutableStateOf(rec.transcript) }
    var fromWhom by remember { mutableStateOf(rec.fromWhom) }
    var link by remember { mutableStateOf(rec.link.orEmpty()) }
    var icons by remember { mutableIntStateOf(rec.bookIcons.coerceIn(1, 5)) }
    FormDialog("עריכת המלצה") {
        WeightIcons(icons) { icons = it }
        OutlinedTextField(fromWhom, { fromWhom = it }, modifier = Modifier.fillMaxWidth(), label = { Text("ממי") })
        OutlinedTextField(link, { link = it }, modifier = Modifier.fillMaxWidth(), label = { Text("קישור") })
        OutlinedTextField(text, { text = it }, modifier = Modifier.fillMaxWidth(), label = { Text("תמלול") }, minLines = 3)
        Row {
            Button(onClick = {
                vm.saveRec(rec.copy(transcript = text, fromWhom = fromWhom, link = link.ifBlank { null }, bookIcons = icons))
                vm.popup(null)
            }) { Text("שמירה") }
            TextButton(onClick = { vm.popup(null) }) { Text("ביטול") }
        }
    }
}

@Composable
private fun ReadDialog(bookId: String, state: HomeState, vm: ReadarViewModel) {
    val book = state.books.find { it.id == bookId }
    var stars by remember { mutableIntStateOf(book?.rating ?: 0) }
    var review by remember { mutableStateOf(book?.review.orEmpty()) }
    FormDialog("קראתי") {
        Text(book?.displayTitle().orEmpty(), fontWeight = FontWeight.Bold)
        Row {
            for (index in 1..5) {
                Text(
                    if (index <= stars) "★" else "☆",
                    modifier = Modifier.clickable { stars = index }.padding(4.dp),
                    style = MaterialTheme.typography.headlineSmall,
                )
            }
        }
        OutlinedTextField(review, { review = it }, modifier = Modifier.fillMaxWidth(), label = { Text("ביקורת (אפשר להשאיר ריק)") })
        Row {
            Button(onClick = {
                if (stars !in 1..5) vm.setBanner("בחרי דירוג של 1 עד 5 כוכבים.")
                else vm.readBook(bookId, stars, review)
            }) { Text("לארכיון") }
            TextButton(onClick = { vm.popup(null) }) { Text("ביטול") }
        }
    }
}

@Composable
private fun ReviewDialog(bookId: String, state: HomeState, vm: ReadarViewModel) {
    val book = state.books.find { it.id == bookId } ?: return
    var stars by remember { mutableIntStateOf(book.rating ?: 0) }
    var review by remember { mutableStateOf(book.review.orEmpty()) }
    FormDialog("עריכת ביקורת") {
        Row {
            for (index in 1..5) {
                Text(if (index <= stars) "★" else "☆", modifier = Modifier.clickable { stars = index }.padding(4.dp))
            }
        }
        OutlinedTextField(review, { review = it }, modifier = Modifier.fillMaxWidth(), label = { Text("ביקורת") })
        Button(onClick = {
            if (stars in 1..5) vm.saveBook(book.copy(rating = stars, review = review.ifBlank { null }))
            vm.popup(null)
        }) { Text("שמירה") }
    }
}

@Composable
private fun ChoiceDialog(recId: String, state: HomeState, vm: ReadarViewModel) {
    val rec = state.recs.find { it.id == recId }
    val book = state.books.find { it.id == rec?.bookId }
    AlertDialog(
        onDismissRequest = { vm.dismissChoice(recId) },
        containerColor = DialogSurface,
        titleContentColor = DialogInk,
        textContentColor = DialogInk,
        tonalElevation = 0.dp,
        title = { Text(alreadyReadLabel(book?.rating)) },
        text = { Text("${book?.displayTitle().orEmpty()}\nלצרף את ההמלצה לארכיון, או להחזיר את הספר לפיד?") },
        confirmButton = { TextButton(onClick = { vm.chooseArchive(recId, returnToFeed = false) }) { Text("צרף לארכיון") } },
        dismissButton = { TextButton(onClick = { vm.chooseArchive(recId, returnToFeed = true) }) { Text("החזר לפיד") } },
    )
}

@Composable
private fun AssignDialog(recId: String, state: HomeState, vm: ReadarViewModel) {
    var title by remember { mutableStateOf("") }
    var author by remember { mutableStateOf("") }
    var recipient by remember { mutableStateOf(SELF_ID) }
    FormDialog("שיוך לספר") {
        state.books.filter { !it.archived || it.recipientId != SELF_ID }.take(8).forEach { book ->
            TextButton(onClick = { vm.assign(recId, book.id) }) { Text(book.displayTitle()) }
        }
        OutlinedTextField(title, { title = it }, label = { Text("או ספר חדש") }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(author, { author = it }, label = { Text("מחבר") }, modifier = Modifier.fillMaxWidth())
        Row {
            state.people.forEach { person ->
                FilterChip(selected = recipient == person.id, onClick = { recipient = person.id }, label = { Text(person.name) })
            }
        }
        Button(onClick = { vm.assignNew(recId, title, author, recipient) }) { Text("שיוך") }
        TextButton(onClick = { vm.popup(null) }) { Text("ביטול") }
    }
}

@Composable
private fun PickBookDialog(title: String, exclude: String?, state: HomeState, onPick: (String) -> Unit) {
    val dismiss = LocalDismiss.current
    FormDialog(title) {
        val books = state.books.filter { it.id != exclude }
        if (books.isEmpty()) Text("אין ספר אחר לבחירה.")
        books.forEach { book ->
            TextButton(onClick = { onPick(book.id) }) { Text("${book.displayTitle()} — ${book.displayAuthor()}") }
        }
        TextButton(onClick = dismiss) { Text("ביטול") }
    }
}

@Composable
private fun PickPersonDialog(state: HomeState, onPick: (String) -> Unit) {
    val dismiss = LocalDismiss.current
    FormDialog("שיוך לאדם") {
        Text("אפשר לשייך את ההמלצה הזו למישהו אחר.")
        state.people.forEach { person ->
            TextButton(onClick = { onPick(person.id) }) { Text(person.name) }
        }
        TextButton(onClick = dismiss) { Text("ביטול") }
    }
}

@Composable
private fun PersonDialog(personId: String?, state: HomeState, vm: ReadarViewModel) {
    val existing = state.people.find { it.id == personId }
    var name by remember { mutableStateOf(existing?.name.orEmpty()) }
    FormDialog(if (personId == null) "אדם חדש" else "עריכת שם") {
        OutlinedTextField(name, { name = it }, modifier = Modifier.fillMaxWidth(), label = { Text("שם") })
        Row {
            Button(onClick = {
                if (personId == null) vm.addPerson(name) else vm.renamePerson(personId, name)
                vm.popup(null)
            }) { Text("שמירה") }
            TextButton(onClick = { vm.popup(null) }) { Text("ביטול") }
        }
    }
}

@Composable
private fun ConfirmDialog(title: String, body: String, onYes: () -> Unit) {
    val vmDismiss = LocalDismiss.current
    AlertDialog(
        onDismissRequest = vmDismiss,
        containerColor = DialogSurface,
        titleContentColor = DialogInk,
        textContentColor = DialogInk,
        tonalElevation = 0.dp,
        title = { Text(title) },
        text = { Text(body) },
        confirmButton = { TextButton(onClick = onYes) { Text("מחיקה") } },
        dismissButton = { TextButton(onClick = vmDismiss) { Text("ביטול") } },
    )
}

private val DialogSurface = Color(0xFFFFFFFF)
private val DialogInk = Color(0xFF1A1A1A)
private val dialogProperties = DialogProperties(decorFitsSystemWindows = true, usePlatformDefaultWidth = true)

private val LocalDismiss = androidx.compose.runtime.staticCompositionLocalOf<() -> Unit> { {} }

@Composable
private fun FormDialog(title: String, content: @Composable () -> Unit) {
    val dismiss = LocalDismiss.current
    Dialog(onDismissRequest = dismiss, properties = dialogProperties) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding(),
            shape = RoundedCornerShape(20.dp),
            color = DialogSurface,
            contentColor = DialogInk,
            tonalElevation = 0.dp,
            shadowElevation = 16.dp,
        ) {
            Column(
                Modifier.padding(16.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(title, style = MaterialTheme.typography.titleLarge, color = DialogInk)
                content()
            }
        }
    }
}

@Composable
private fun ZoomDialog(title: String, model: Any, onClose: () -> Unit) {
    Dialog(
        onDismissRequest = onClose,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = true),
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .background(DialogSurface)
                .statusBarsPadding()
                .navigationBarsPadding()
                .clickable(onClick = onClose),
            contentAlignment = Alignment.Center,
        ) {
            AsyncImage(
                model = model,
                contentDescription = title,
                modifier = Modifier.fillMaxSize().padding(16.dp),
                contentScale = ContentScale.Fit,
            )
        }
    }
}

@Composable
private fun ConfirmHost(vm: ReadarViewModel, content: @Composable () -> Unit) {
    androidx.compose.runtime.CompositionLocalProvider(LocalDismiss provides { vm.popup(null) }) {
        content()
    }
}

@Composable
fun Popups(state: HomeState, vm: ReadarViewModel, onMic: () -> Unit) {
    ConfirmHost(vm) { PopupHost(state, vm, onMic) }
}

private fun linkFrom(raw: String): String =
    raw.split(Regex("\\s+")).firstOrNull { it.startsWith("http://") || it.startsWith("https://") }.orEmpty()

private fun captureUri(context: Context): Uri {
    val file = File(context.cacheDir, "covers/capture.jpg").apply { parentFile?.mkdirs() }
    return FileProvider.getUriForFile(context, "${context.packageName}.files", file)
}

private fun readCover(context: Context, uri: Uri, bookId: String, vm: ReadarViewModel) {
    val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: return
    vm.storeCover(bookId, bytes)
}
