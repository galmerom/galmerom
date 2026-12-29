package com.galmerom.karmielnow.ui

import android.app.Application
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.galmerom.karmielnow.data.KnRepository
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

data class FeedHearts(
    val ids: Set<String>,
    val toggle: (String) -> Unit,
    val error: String?,
)

class FavoritesViewModel(app: Application) : AndroidViewModel(app) {
    private val repo = KnRepository()
    private val flows = mutableMapOf<String, MutableStateFlow<Set<String>>>()
    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error

    fun flow(screen: String): StateFlow<Set<String>> =
        flows.getOrPut(screen) { MutableStateFlow(emptySet()) }

    fun ensure(uid: String, screen: String) {
        if (uid.isBlank()) return
        viewModelScope.launch {
            val ids = repo.loadMyFavorites(uid, screen)
            if (ids == null) {
                _error.value = "לא הצלחתי לטעון את הלבבות."
            } else {
                flows.getOrPut(screen) { MutableStateFlow(emptySet()) }.value = ids
                _error.value = null
            }
        }
    }

    fun toggle(uid: String, screen: String, id: String) {
        if (uid.isBlank()) {
            _error.value = "צריך להתחבר כדי לשמור לב."
            return
        }
        val flow = flows.getOrPut(screen) { MutableStateFlow(emptySet()) }
        val add = id !in flow.value
        val previous = flow.value
        flow.value = if (add) previous + id else previous - id
        viewModelScope.launch {
            val ok = repo.changeFavorite(uid, screen, id, add)
            if (!ok) {
                flow.value = previous
                _error.value = "שמירת הלב נכשלה. נסו שוב."
            }
        }
    }
}

@Composable
fun rememberFeedHearts(screen: String): FeedHearts {
    val uid = FirebaseAuth.getInstance().currentUser?.uid.orEmpty()
    val model: FavoritesViewModel = viewModel()
    val flow = remember(screen) { model.flow(screen) }
    val ids by flow.collectAsState()
    val error by model.error.collectAsState()
    LaunchedEffect(uid, screen) { model.ensure(uid, screen) }
    return FeedHearts(ids, { model.toggle(uid, screen, it) }, error)
}

@Composable
fun HeartFilterToggle(on: Boolean, onToggle: () -> Unit, modifier: Modifier = Modifier) {
    IconButton(onClick = onToggle, modifier = modifier) {
        Icon(
            if (on) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
            contentDescription = if (on) "כל הלבבות" else "הצגת כל הפריטים",
            tint = if (on) Color(0xFFE53935) else MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Composable
fun FeedTitleRow(
    title: String,
    hearted: Boolean,
    onHeart: () -> Unit,
    modifier: Modifier = Modifier,
    titleModifier: Modifier = Modifier,
    trailing: @Composable () -> Unit = {},
) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(title, style = MaterialTheme.typography.titleMedium, modifier = titleModifier.weight(1f))
        trailing()
        HeartToggle(hearted, onHeart)
    }
}

@Composable
fun FeedSearchBar(
    query: String,
    onQueryChange: (String) -> Unit,
    label: String,
    heartsOnly: Boolean,
    onHeartsOnly: () -> Unit,
    modifier: Modifier = Modifier,
    trailing: @Composable () -> Unit = {},
) {
    // Compact rounded search field (R109-11): pill shape, about 48dp high.
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        androidx.compose.material3.OutlinedTextField(
            query,
            onQueryChange,
            placeholder = { Text(label, maxLines = 1) },
            singleLine = true,
            shape = androidx.compose.foundation.shape.RoundedCornerShape(50),
            modifier = Modifier.weight(1f).heightIn(min = 48.dp),
        )
        HeartFilterToggle(heartsOnly, onHeartsOnly)
        trailing()
    }
}

@Composable
fun CardFeedActions(
    expanded: Boolean,
    canExpand: Boolean,
    onExpand: (() -> Unit)?,
    hiddenOnly: Boolean,
    onHide: (() -> Unit)?,
) {
    Row(modifier = Modifier.fillMaxWidth()) {
        if (canExpand && onExpand != null) {
            TextButton(onClick = onExpand) {
                Text(if (expanded) "סגור הרחבה" else "הרחבה")
            }
        }
        if (onHide != null) {
            TextButton(onClick = onHide) {
                Text(if (hiddenOnly) "בטל הסתרה" else "הסתר")
            }
        }
    }
}

@Composable
fun HeartToggle(on: Boolean, onToggle: () -> Unit) {
    IconButton(onClick = onToggle) {
        Icon(
            if (on) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
            contentDescription = if (on) "הסרת לב" else "לב",
            tint = if (on) Color(0xFFE53935) else MaterialTheme.colorScheme.onSurface,
        )
    }
}
