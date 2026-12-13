package com.galmerom.karmielnow.ui

import android.app.Application
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.galmerom.karmielnow.data.KnRepository
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

data class FeedHidden(
    val ids: Set<String>,
    val toggle: (String, Boolean) -> Unit,
    val error: String?,
)

class HiddenViewModel(app: Application) : AndroidViewModel(app) {
    private val repo = KnRepository()
    private val flows = mutableMapOf<String, MutableStateFlow<Set<String>>>()
    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error

    fun flow(screen: String): StateFlow<Set<String>> =
        flows.getOrPut(screen) { MutableStateFlow(emptySet()) }

    fun ensure(uid: String, screen: String) {
        if (uid.isBlank()) return
        viewModelScope.launch {
            val ids = repo.loadMyHidden(uid, screen)
            if (ids == null) {
                _error.value = "לא הצלחתי לטעון את הרשימה המוסתרת."
            } else {
                flows.getOrPut(screen) { MutableStateFlow(emptySet()) }.value = ids
                _error.value = null
            }
        }
    }

    fun setHidden(uid: String, screen: String, id: String, add: Boolean) {
        if (uid.isBlank()) {
            _error.value = "צריך להתחבר כדי להסתיר פריטים."
            return
        }
        val flow = flows.getOrPut(screen) { MutableStateFlow(emptySet()) }
        val previous = flow.value
        flow.value = if (add) previous + id else previous - id
        viewModelScope.launch {
            val ok = repo.changeHidden(uid, screen, id, add)
            if (!ok) {
                flow.value = previous
                _error.value = "שמירת ההסתרה נכשלה. נסו שוב."
            }
        }
    }
}

@Composable
fun rememberFeedHidden(screen: String): FeedHidden {
    val uid = FirebaseAuth.getInstance().currentUser?.uid.orEmpty()
    val model: HiddenViewModel = viewModel()
    val flow = remember(screen) { model.flow(screen) }
    val ids by flow.collectAsState()
    val error by model.error.collectAsState()
    LaunchedEffect(uid, screen) { model.ensure(uid, screen) }
    return FeedHidden(ids, { id, add -> model.setHidden(uid, screen, id, add) }, error)
}