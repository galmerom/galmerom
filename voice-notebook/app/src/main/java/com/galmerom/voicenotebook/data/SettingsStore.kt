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

const val DEFAULT_THEME_ID = "sea"

data class NotebookSettings(
    val themeId: String = DEFAULT_THEME_ID,
    val lastBackupAt: Long? = null,
    val driveConsented: Boolean = false,
    val driveFolderId: String? = null,
    val driveEmail: String? = null,
    val backupMessage: String? = null,
)

private val Context.notebookSettings by preferencesDataStore(name = "notebook-settings")

class SettingsStore(private val context: Context) {
    val state: Flow<NotebookSettings> = context.notebookSettings.data.map { prefs ->
        NotebookSettings(
            themeId = prefs[Keys.THEME] ?: DEFAULT_THEME_ID,
            lastBackupAt = prefs[Keys.LAST_BACKUP],
            driveConsented = prefs[Keys.DRIVE_CONSENTED] ?: false,
            driveFolderId = prefs[Keys.DRIVE_FOLDER],
            driveEmail = prefs[Keys.DRIVE_EMAIL],
            backupMessage = prefs[Keys.BACKUP_MESSAGE],
        )
    }

    suspend fun current(): NotebookSettings = state.first()

    suspend fun setTheme(id: String) = edit { it[Keys.THEME] = id }

    suspend fun setLastBackup(epochMs: Long) = edit {
        it[Keys.LAST_BACKUP] = epochMs
        it.remove(Keys.BACKUP_MESSAGE)
    }

    suspend fun setDriveConsented(consented: Boolean) = edit { it[Keys.DRIVE_CONSENTED] = consented }

    suspend fun setDriveFolderId(id: String) = edit { it[Keys.DRIVE_FOLDER] = id }

    suspend fun setDriveEmail(email: String?) = edit {
        if (email.isNullOrBlank()) it.remove(Keys.DRIVE_EMAIL) else it[Keys.DRIVE_EMAIL] = email
    }

    suspend fun setBackupMessage(message: String?) = edit {
        if (message.isNullOrBlank()) it.remove(Keys.BACKUP_MESSAGE) else it[Keys.BACKUP_MESSAGE] = message
    }

    private suspend fun edit(block: (androidx.datastore.preferences.core.MutablePreferences) -> Unit) {
        context.notebookSettings.edit(block)
    }

    private object Keys {
        val THEME = stringPreferencesKey("theme")
        val LAST_BACKUP = longPreferencesKey("last_backup")
        val DRIVE_CONSENTED = booleanPreferencesKey("drive_consented")
        val DRIVE_FOLDER = stringPreferencesKey("drive_folder")
        val DRIVE_EMAIL = stringPreferencesKey("drive_email")
        val BACKUP_MESSAGE = stringPreferencesKey("backup_message")
    }
}
