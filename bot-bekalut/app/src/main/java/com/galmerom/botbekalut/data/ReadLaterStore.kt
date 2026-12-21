package com.galmerom.botbekalut.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.galmerom.botbekalut.domain.ReadLaterState
import com.galmerom.botbekalut.domain.decodeReadLaterState
import com.galmerom.botbekalut.domain.encodeReadLaterState
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map

private val Context.readLaterDataStore by preferencesDataStore(name = "bot_bekalut_read_later")

/**
 * Local-only storage for «קריאה מאוחרת». Deliberately a separate DataStore from
 * SettingsStore: AppSettings syncs to Firestore users/{uid}/settings, and the
 * read-later queue must stay on the device without touching Firestore data or rules.
 */
class ReadLaterStore(private val context: Context) {
    private val stateKey = stringPreferencesKey("state")

    val state: Flow<ReadLaterState> = context.readLaterDataStore.data
        .map { prefs -> decodeReadLaterState(prefs[stateKey]) }
        .catch { emit(ReadLaterState()) }

    suspend fun update(block: (ReadLaterState) -> ReadLaterState) {
        context.readLaterDataStore.edit { prefs ->
            val current = decodeReadLaterState(prefs[stateKey])
            prefs[stateKey] = encodeReadLaterState(block(current))
        }
    }
}
