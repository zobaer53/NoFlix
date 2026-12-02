package com.zobaer53.zedmovies.data.backup

import android.util.Log
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import com.zobaer53.zedmovies.data.backup.model.BackupFile
import com.zobaer53.zedmovies.data.backup.model.PreferenceBackup
import com.zobaer53.zedmovies.data.database.source.BackupDatabaseDataSource
import com.zobaer53.zedmovies.data.database.util.zedMoviesVersionProvider
import com.zobaer53.zedmovies.domain.model.settings.BackupResult
import com.zobaer53.zedmovies.domain.model.settings.BackupStatus
import com.zobaer53.zedmovies.domain.repository.BackupRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.IOException
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class BackupRepositoryImpl @Inject constructor(
    private val dataStore: DataStore<Preferences>,
    private val database: BackupDatabaseDataSource,
    private val documents: BackupDocumentStore,
    private val scheduler: BackupWorkScheduler,
    private val versionProvider: zedMoviesVersionProvider
) : BackupRepository {
    /** Exports and imports never overlap (manual export, the worker and a restore). */
    private val mutex = Mutex()

    override val status: Flow<BackupStatus> = dataStore.data
        .map { preferences ->
            BackupStatus(
                folderUri = preferences[BackupPreferenceKeys.FOLDER_URI],
                folderName = preferences[BackupPreferenceKeys.FOLDER_NAME],
                autoExport = preferences[BackupPreferenceKeys.AUTO_EXPORT] ?: false,
                lastExportEpochMillis = preferences[BackupPreferenceKeys.LAST_EXPORT_EPOCH_MILLIS]
            )
        }
        .distinctUntilChanged()

    /** The preferences that go into a backup, for change detection. */
    internal val exportedPreferences: Flow<Map<String, PreferenceBackup>> =
        dataStore.data.map { it.asBackup() }.distinctUntilChanged()

    internal fun observeWishlist() = database.observeWishlist()
    internal fun observeLastWatchedEpisodes() = database.observeLastWatchedEpisodes()

    override suspend fun setFolder(treeUri: String) {
        val previous = dataStore.data.first()[BackupPreferenceKeys.FOLDER_URI]
        val name = try {
            withContext(Dispatchers.IO) {
                documents.takePermission(treeUri)
                documents.folderName(treeUri)
            }
        } catch (e: SecurityException) {
            Log.w(TAG, "Can't keep access to the picked folder", e)
            return
        }
        val autoExport = dataStore.edit { preferences ->
            preferences[BackupPreferenceKeys.FOLDER_URI] = treeUri
            if (name != null) {
                preferences[BackupPreferenceKeys.FOLDER_NAME] = name
            } else {
                preferences.remove(BackupPreferenceKeys.FOLDER_NAME)
            }
        }[BackupPreferenceKeys.AUTO_EXPORT] ?: false
        if (previous != null && previous != treeUri) documents.releasePermission(previous)
        if (autoExport) scheduler.scheduleExport(BackupWorkScheduler.SOON)
    }

    override suspend fun setAutoExport(enabled: Boolean) {
        val folder = dataStore.edit { it[BackupPreferenceKeys.AUTO_EXPORT] = enabled }[BackupPreferenceKeys.FOLDER_URI]
        // BackupAutoExporter schedules the periodic export and cancels everything when disabled;
        // turning it on also brings the file up to date right away.
        if (enabled && folder != null) scheduler.scheduleExport(BackupWorkScheduler.SOON)
    }

    override suspend fun exportNow(): BackupResult = mutex.withLock {
        withContext(Dispatchers.IO) { export() }
    }

    /** The worker's export: skipped (as a success) if auto export was turned off meanwhile. */
    internal suspend fun exportIfAutoEnabled(): BackupResult? = mutex.withLock {
        withContext(Dispatchers.IO) {
            val preferences = dataStore.data.first()
            if (preferences[BackupPreferenceKeys.AUTO_EXPORT] != true) null else export()
        }
    }

    private suspend fun export(): BackupResult {
        val preferences = dataStore.data.first()
        val folder = preferences[BackupPreferenceKeys.FOLDER_URI]
            ?: return BackupResult.Failure(BackupResult.Reason.NO_FOLDER)
        return try {
            val now = System.currentTimeMillis()
            val backup = BackupFile(
                exportedAt = Instant.ofEpochMilli(now).toString(),
                exportedAtEpochMillis = now,
                appVersionName = versionProvider.version,
                wishlist = database.getWishlist().map { it.asBackup() },
                lastWatchedEpisodes = database.getLastWatchedEpisodes().map { it.asBackup() },
                preferences = preferences.asBackup()
            )
            documents.write(folder, BACKUP_FILE_NAME, BackupSerializer.encode(backup).toByteArray())
            dataStore.edit { it[BackupPreferenceKeys.LAST_EXPORT_EPOCH_MILLIS] = now }
            BackupResult.Success(BACKUP_FILE_NAME, backup.itemCount)
        } catch (e: CancellationException) {
            throw e
        } catch (e: FolderUnavailableException) {
            Log.w(TAG, "Export folder unavailable", e)
            BackupResult.Failure(BackupResult.Reason.FOLDER_UNAVAILABLE)
        } catch (e: IOException) {
            Log.w(TAG, "Export failed", e)
            BackupResult.Failure(BackupResult.Reason.IO_ERROR)
        } catch (e: RuntimeException) {
            // Providers report many failures as IllegalArgument/IllegalState/Unsupported.
            Log.w(TAG, "Export failed", e)
            BackupResult.Failure(BackupResult.Reason.IO_ERROR)
        }
    }

    override suspend fun importFrom(fileUri: String): BackupResult = mutex.withLock {
        withContext(Dispatchers.IO) {
            try {
                val backup = BackupSerializer.decode(documents.read(fileUri))
                database.merge(
                    wishlist = backup.wishlist.mapNotNull { it.asEntityOrNull() },
                    episodes = backup.lastWatchedEpisodes.mapNotNull { it.asEntityOrNull() },
                    resolveEpisode = ::mergeLastWatchedEpisode
                )
                if (backup.preferences.isNotEmpty()) {
                    dataStore.edit { it.restore(backup.preferences) }
                }
                BackupResult.Success(fileDisplayName(fileUri), backup.itemCount)
            } catch (e: CancellationException) {
                throw e
            } catch (e: InvalidBackupException) {
                Log.w(TAG, "Not a valid backup", e)
                BackupResult.Failure(BackupResult.Reason.INVALID_FILE)
            } catch (e: IOException) {
                Log.w(TAG, "Import failed", e)
                BackupResult.Failure(BackupResult.Reason.IO_ERROR)
            } catch (e: RuntimeException) {
                // SecurityException (permission), provider and database errors.
                Log.w(TAG, "Import failed", e)
                BackupResult.Failure(BackupResult.Reason.IO_ERROR)
            }
        }
    }

    private fun fileDisplayName(fileUri: String): String =
        documents.displayName(fileUri) ?: BACKUP_FILE_NAME

    companion object {
        const val BACKUP_FILE_NAME = "NoFlix-backup.json"
        private const val TAG = "NoFlixBackup"
    }
}
