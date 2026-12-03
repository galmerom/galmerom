package com.galmerom.voicenotebook.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.settingsDataStore by preferencesDataStore("voice_notebook_settings")

data class SettingsSnapshot(
    val themeId: String = "blue",
    val driveConnected: Boolean = false,
    val lastBackupAt: Long? = null,
    val backupError: String? = null,
    val folderId: String? = null,
    val audioFolderId: String? = null,
    val ideasFileId: String? = null,
    val ideasHash: String? = null,
    val notifyAfterTranscription: Boolean = true,
    val deviceTokenSent: Boolean = false,
)

class SettingsStore(private val context: Context) {
    val flow: Flow<SettingsSnapshot> = context.settingsDataStore.data.map { prefs ->
        SettingsSnapshot(
            themeId = prefs[Keys.theme] ?: "blue",
            driveConnected = prefs[Keys.connected] ?: false,
            lastBackupAt = prefs[Keys.lastBackup],
            backupError = prefs[Keys.error]?.takeIf { it.isNotBlank() },
            folderId = prefs[Keys.folder]?.takeIf { it.isNotBlank() },
            audioFolderId = prefs[Keys.audioFolder]?.takeIf { it.isNotBlank() },
            ideasFileId = prefs[Keys.ideasFile]?.takeIf { it.isNotBlank() },
            ideasHash = prefs[Keys.ideasHash]?.takeIf { it.isNotBlank() },
            notifyAfterTranscription = prefs[Keys.notifyAfter] ?: true,
            deviceTokenSent = prefs[Keys.deviceTokenSent] ?: false,
        )
    }

    suspend fun current(): SettingsSnapshot = flow.first()

    suspend fun setTheme(id: String) = edit { it[Keys.theme] = id }

    suspend fun setNotifyAfterTranscription(enabled: Boolean) = edit { it[Keys.notifyAfter] = enabled }

    suspend fun setDeviceTokenSent(sent: Boolean) = edit { it[Keys.deviceTokenSent] = sent }

    suspend fun setConnected(connected: Boolean) = edit { it[Keys.connected] = connected }

    suspend fun setError(message: String?) = edit { it[Keys.error] = message.orEmpty() }

    suspend fun setDriveIds(folderId: String, audioFolderId: String, ideasFileId: String?) = edit {
        it[Keys.folder] = folderId
        it[Keys.audioFolder] = audioFolderId
        it[Keys.ideasFile] = ideasFileId.orEmpty()
        it[Keys.connected] = true
    }

    suspend fun setBackupSuccess(at: Long, hash: String) = edit {
        it[Keys.lastBackup] = at
        it[Keys.ideasHash] = hash
        it[Keys.error] = ""
        it[Keys.connected] = true
    }

    private suspend fun edit(block: (androidx.datastore.preferences.core.MutablePreferences) -> Unit) {
        context.settingsDataStore.edit(block)
    }

    private object Keys {
        val theme = stringPreferencesKey("theme")
        val connected = booleanPreferencesKey("drive_connected")
        val lastBackup = longPreferencesKey("last_backup")
        val error = stringPreferencesKey("backup_error")
        val folder = stringPreferencesKey("drive_folder")
        val audioFolder = stringPreferencesKey("drive_audio_folder")
        val ideasFile = stringPreferencesKey("drive_ideas_file")
        val ideasHash = stringPreferencesKey("ideas_hash")
        val notifyAfter = booleanPreferencesKey("notify_after_transcription")
        val deviceTokenSent = booleanPreferencesKey("device_token_sent")
    }
}
