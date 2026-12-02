package com.zobaer53.zedmovies.data.backup

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.zobaer53.zedmovies.domain.model.settings.BackupResult
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent

/**
 * Writes the backup file when auto export is on. Created by WorkManager's default factory (no
 * HiltWorkerFactory), so it looks its dependencies up through [BackupWorkerEntryPoint].
 */
class BackupExportWorker(
    context: Context,
    params: WorkerParameters
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val repository = EntryPointAccessors
            .fromApplication(applicationContext, BackupWorkerEntryPoint::class.java)
            .backupRepository()
        return when (val result = repository.exportIfAutoEnabled()) {
            null, is BackupResult.Success -> Result.success()
            is BackupResult.Failure -> when (result.reason) {
                // Only the user can fix these (pick the folder again); the status shows it.
                BackupResult.Reason.NO_FOLDER,
                BackupResult.Reason.FOLDER_UNAVAILABLE,
                BackupResult.Reason.INVALID_FILE -> Result.failure()
                BackupResult.Reason.IO_ERROR ->
                    if (runAttemptCount < MAX_ATTEMPTS) Result.retry() else Result.failure()
            }
        }
    }

    private companion object {
        const val MAX_ATTEMPTS = 3
    }
}

@EntryPoint
@InstallIn(SingletonComponent::class)
interface BackupWorkerEntryPoint {
    fun backupRepository(): BackupRepositoryImpl
}
