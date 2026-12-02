package com.zobaer53.zedmovies.domain.model.update

import java.io.File

/**
 * Where the update checker is. One state at a time: a check finds an update, the update gets
 * downloaded, and the downloaded APK is waiting to be handed to Android's installer.
 */
sealed interface AppUpdateState {
    /** Nothing has been checked yet (or the silent startup check failed and stayed quiet). */
    data object Idle : AppUpdateState

    data object Checking : AppUpdateState

    /** The installed version is the latest release, or GitHub has nothing newer to install. */
    data object UpToDate : AppUpdateState

    /** A newer release with an APK exists; nothing is downloaded yet. */
    data class Available(val release: AppRelease) : AppUpdateState

    /**
     * [progressFraction] is 0..1, or 0 when the size isn't known yet ([totalBytes] is 0 then).
     */
    data class Downloading(
        val release: AppRelease,
        val progressFraction: Float,
        val downloadedBytes: Long,
        val totalBytes: Long
    ) : AppUpdateState

    /** The APK is downloaded (and checked for size) and can be installed. */
    data class ReadyToInstall(val release: AppRelease, val apkFile: File) : AppUpdateState

    /** [release] is set when the failure happened while downloading it. */
    data class Error(
        val errorType: AppUpdateError,
        val release: AppRelease? = null
    ) : AppUpdateState
}

enum class AppUpdateError {
    /** GitHub couldn't be reached (no connection, DNS, timeout). */
    OFFLINE,

    /** GitHub's unauthenticated request limit (60 per hour) is used up. */
    RATE_LIMITED,

    /** The repository has no published release yet. */
    NOT_FOUND,

    SERVER,

    /** The latest release has no version or APK this app can install. */
    INVALID_RELEASE,

    DOWNLOAD_FAILED,

    STORAGE
}

/** Whether Settings should say there is something to do; drives the tab's badge. */
val AppUpdateState.needsAttention: Boolean
    get() = this is AppUpdateState.Available ||
        this is AppUpdateState.Downloading ||
        this is AppUpdateState.ReadyToInstall
