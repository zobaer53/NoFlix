package com.zobaer53.zedmovies.data.backup

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import dagger.hilt.android.qualifiers.ApplicationContext
import java.time.Duration
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Schedules [BackupExportWorker]. Uses WorkManager's default initialization (the ad filter
 * relies on it too), so the worker gets its dependencies through a Hilt entry point.
 */
@Singleton
class BackupWorkScheduler @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val workManager get() = WorkManager.getInstance(context)

    /**
     * Exports after [delay]. Each call replaces the pending one, so a burst of changes leads to a
     * single export once they stop.
     */
    fun scheduleExport(delay: Duration = AFTER_CHANGE) {
        val request = OneTimeWorkRequestBuilder<BackupExportWorker>()
            .setInitialDelay(delay)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, Duration.ofMinutes(1))
            .build()
        workManager.enqueueUniqueWork(EXPORT_WORK, ExistingWorkPolicy.REPLACE, request)
    }

    /** A daily export as a safety net (e.g. the file was deleted, or a change was missed). */
    fun schedulePeriodicExport() {
        val request = PeriodicWorkRequestBuilder<BackupExportWorker>(Duration.ofDays(1))
            .setInitialDelay(Duration.ofDays(1))
            .build()
        workManager.enqueueUniquePeriodicWork(
            PERIODIC_EXPORT_WORK,
            ExistingPeriodicWorkPolicy.KEEP,
            request
        )
    }

    fun cancelAll() {
        workManager.cancelUniqueWork(EXPORT_WORK)
        workManager.cancelUniqueWork(PERIODIC_EXPORT_WORK)
    }

    companion object {
        val SOON: Duration = Duration.ofSeconds(2)
        val AFTER_CHANGE: Duration = Duration.ofSeconds(8)

        private const val EXPORT_WORK = "backup-export"
        private const val PERIODIC_EXPORT_WORK = "backup-export-daily"
    }
}
