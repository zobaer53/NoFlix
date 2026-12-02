package com.zobaer53.zedmovies.data.backup

import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey

/**
 * The backup feature's own settings, kept in the app's Preferences DataStore. They describe this
 * device (a folder permission, a schedule), so they are never exported or restored.
 */
internal object BackupPreferenceKeys {
    val FOLDER_URI = stringPreferencesKey("backup_folder_uri")
    val FOLDER_NAME = stringPreferencesKey("backup_folder_name")
    val AUTO_EXPORT = booleanPreferencesKey("backup_auto_export")
    val LAST_EXPORT_EPOCH_MILLIS = longPreferencesKey("backup_last_export_epoch_millis")

    /** Key names left out of the backup file and ignored when restoring one. */
    val EXCLUDED_NAMES: Set<String> = setOf(
        FOLDER_URI.name,
        FOLDER_NAME.name,
        AUTO_EXPORT.name,
        LAST_EXPORT_EPOCH_MILLIS.name
    )
}
