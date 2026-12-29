package com.galmerom.botbekalut.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.galmerom.botbekalut.domain.LocalAnnotationsState
import com.galmerom.botbekalut.domain.decodeLocalAnnotations
import com.galmerom.botbekalut.domain.encodeLocalAnnotations
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map

private val Context.localAnnotationsDataStore by preferencesDataStore(
    name = "bot_bekalut_local_annotations",
)

/**
 * Local-only storage for personal notes, tags and yellow highlights (1.1.1).
 * Deliberately a separate DataStore from SettingsStore: AppSettings syncs to
 * Firestore users/{uid}/settings, and `saved/{id}` documents are
 * non-updatable, so annotations must stay on the device without touching
 * Firestore data or rules. Notes survive app restarts.
 */
class LocalAnnotationsStore(private val context: Context) {
    private val stateKey = stringPreferencesKey("state")

    val state: Flow<LocalAnnotationsState> = context.localAnnotationsDataStore.data
        .map { prefs -> decodeLocalAnnotations(prefs[stateKey]) }
        .catch { emit(LocalAnnotationsState()) }

    suspend fun update(block: (LocalAnnotationsState) -> LocalAnnotationsState) {
        context.localAnnotationsDataStore.edit { prefs ->
            val current = decodeLocalAnnotations(prefs[stateKey])
            prefs[stateKey] = encodeLocalAnnotations(block(current))
        }
    }
}
