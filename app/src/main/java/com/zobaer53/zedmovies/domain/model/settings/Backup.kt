package com.zobaer53.zedmovies.domain.model.settings

/**
 * Where the user's data is exported. [folderUri] is a Storage Access Framework tree URI the
 * app holds a persistable permission for; files there survive an uninstall.
 */
data class BackupStatus(
    val folderUri: String? = null,
    val folderName: String? = null,
    val autoExport: Boolean = false,
    val lastExportEpochMillis: Long? = null
)

sealed interface BackupResult {
    /** [items]: how many records (wish list entries, watched episodes, …) were written or read. */
    data class Success(val fileName: String, val items: Int) : BackupResult

    data class Failure(val reason: Reason) : BackupResult

    enum class Reason {
        /** No export folder chosen yet. */
        NO_FOLDER,

        /** The folder was deleted or the app lost its permission: pick it again. */
        FOLDER_UNAVAILABLE,

        /** The chosen file isn't a NoFlix backup, or is from a newer app version. */
        INVALID_FILE,

        /** Any other read/write error. */
        IO_ERROR
    }
}
