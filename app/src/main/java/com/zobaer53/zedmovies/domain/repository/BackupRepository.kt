package com.zobaer53.zedmovies.domain.repository

import com.zobaer53.zedmovies.domain.model.settings.BackupResult
import com.zobaer53.zedmovies.domain.model.settings.BackupStatus
import kotlinx.coroutines.flow.Flow

/** Exports the user's own data (wish list, watch history, settings) to a folder they pick. */
interface BackupRepository {
    val status: Flow<BackupStatus>

    /** Remembers [treeUri] (from ACTION_OPEN_DOCUMENT_TREE) and takes its persistable permission. */
    suspend fun setFolder(treeUri: String)

    /** Turns automatic export (after data changes and periodically) on or off. */
    suspend fun setAutoExport(enabled: Boolean)

    suspend fun exportNow(): BackupResult

    /** Restores from a backup file (from ACTION_OPEN_DOCUMENT), merging into existing data. */
    suspend fun importFrom(fileUri: String): BackupResult
}
