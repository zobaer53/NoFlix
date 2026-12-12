package com.zobaer53.zedmovies.domain.repository

import com.zobaer53.zedmovies.domain.model.update.AppRelease
import com.zobaer53.zedmovies.domain.model.update.AppUpdateState
import kotlinx.coroutines.flow.StateFlow

/**
 * Checks GitHub for a newer release, downloads its APK into the app's cache and reports how far
 * it got. Installing the APK is the UI layer's job: it needs an Activity and the user's
 * permission for "install unknown apps".
 */
interface AppUpdateRepository {
    val state: StateFlow<AppUpdateState>

    /**
     * Checks the latest GitHub release once. [quiet] is for the automatic check at startup:
     * when it fails (offline, rate limited) the state stays [AppUpdateState.Idle] instead of
     * showing an error the user didn't ask for.
     */
    suspend fun checkForUpdate(quiet: Boolean = false)

    /** Starts downloading the APK of the release found by [checkForUpdate]. */
    fun downloadUpdate()

    /** Downloads [release], one the user picked on the release page rather than one checked. */
    fun downloadRelease(release: AppRelease)

    /** Stops a download in progress and deletes its partial file. */
    fun cancelDownload()

    /**
     * Checks that a downloaded APK is still cached before it is installed. Android may empty the
     * app's cache directory, and a [AppUpdateState.ReadyToInstall] whose file is gone goes back
     * to [AppUpdateState.Available] so the user downloads it again instead of handing the
     * installer a missing file.
     */
    fun revalidate()
}
