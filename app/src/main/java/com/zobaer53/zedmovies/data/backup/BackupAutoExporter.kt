package com.zobaer53.zedmovies.data.backup

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.time.Duration.Companion.seconds

/**
 * Keeps the backup file current while auto export is on: after the wish list, the watch history
 * or an exported preference changes, it schedules an export (WorkManager, so it also runs if the
 * app is closed meanwhile), plus a daily one. Turning auto export off cancels both.
 */
@Singleton
class BackupAutoExporter @Inject constructor(
    private val repository: BackupRepositoryImpl,
    private val scheduler: BackupWorkScheduler
) {
    /** Runs until cancelled; call it from an app-wide scope off the main thread. */
    @OptIn(ExperimentalCoroutinesApi::class)
    suspend fun run() {
        repository.status
            .map { it.autoExport && it.folderUri != null }
            .distinctUntilChanged()
            .collectLatest { enabled ->
                if (!enabled) {
                    scheduler.cancelAll()
                    return@collectLatest
                }
                scheduler.schedulePeriodicExport()
                dataChanges().collect { scheduler.scheduleExport() }
            }
    }

    /** Emits after user data changes, skipping the current state and coalescing bursts. */
    @OptIn(FlowPreview::class)
    private fun dataChanges(): Flow<Unit> = combine(
        repository.observeWishlist(),
        repository.observeLastWatchedEpisodes(),
        repository.exportedPreferences
    ) { wishlist, episodes, preferences -> Triple(wishlist, episodes, preferences) }
        .distinctUntilChanged()
        .drop(1)
        // The player can report progress every few seconds; WorkManager only needs the last one.
        .debounce(2.seconds)
        .map { }
}
