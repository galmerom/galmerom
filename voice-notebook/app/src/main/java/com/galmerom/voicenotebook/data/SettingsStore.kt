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

/**
 * General font-size levels (APP_RULES 19/20). [MEDIUM] is the regular size and
 * the minimum: the app font is never scaled below it. [scale] multiplies the
 * system font scale, so a larger system setting is still respected.
 */
enum class FontSizeLevel(val id: String, val scale: Float) {
    MEDIUM("medium", 1.0f),
    LARGE("large", 1.2f),
    EXTRA_LARGE("extra_large", 1.4f),
    GIANT("giant", 1.6f),
    ;

    companion object {
        fun fromId(id: String?): FontSizeLevel = entries.firstOrNull { it.id == id } ?: MEDIUM
    }
}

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
    val quietStart: String = "22:00",
    val quietEnd: String = "08:00",
    val ringtoneUri: String? = null,
    val fontSizeId: String = FontSizeLevel.MEDIUM.id,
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
            quietStart = prefs[Keys.quietStart] ?: "22:00",
            quietEnd = prefs[Keys.quietEnd] ?: "08:00",
            ringtoneUri = prefs[Keys.ringtone]?.takeIf { it.isNotBlank() },
            fontSizeId = FontSizeLevel.fromId(prefs[Keys.fontSize]).id,
        )
    }

    suspend fun current(): SettingsSnapshot = flow.first()

    suspend fun setTheme(id: String) = edit { it[Keys.theme] = id }

    suspend fun setFontSize(level: FontSizeLevel) = edit { it[Keys.fontSize] = level.id }

    suspend fun setNotifyAfterTranscription(enabled: Boolean) = edit { it[Keys.notifyAfter] = enabled }

    suspend fun setDeviceTokenSent(sent: Boolean) = edit { it[Keys.deviceTokenSent] = sent }

    suspend fun setQuietHours(start: String, end: String) = edit {
        it[Keys.quietStart] = start
        it[Keys.quietEnd] = end
    }

    suspend fun setRingtone(uri: String?) = edit { it[Keys.ringtone] = uri.orEmpty() }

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
        val quietStart = stringPreferencesKey("quiet_start")
        val quietEnd = stringPreferencesKey("quiet_end")
        val ringtone = stringPreferencesKey("ringtone_uri")
        val fontSize = stringPreferencesKey("font_size")
    }
}
