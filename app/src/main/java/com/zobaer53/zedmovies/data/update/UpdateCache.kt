package com.zobaer53.zedmovies.data.update

import com.zobaer53.zedmovies.domain.model.update.AppRelease
import com.zobaer53.zedmovies.domain.model.update.AppUpdateState
import java.io.File
import java.io.IOException

/**
 * The downloaded update APKs, under the app's cache directory (`cacheDir/updates`).
 *
 * A download is written to a `.tmp` file first and only renamed to the release's `.apk` once it
 * is complete and its size checks out: a cancelled or failed download can never be mistaken for
 * an installable one. The finished file's name carries the version, so checking again after a
 * restart finds it and skips the download.
 *
 * It takes a [File] instead of a Context so the whole policy can be unit tested on the JVM.
 */
internal class UpdateCache(private val directory: File) {

    /** `NoFlix-3.0.8.apk`, the name the release's asset has too. */
    fun apkFile(release: AppRelease): File = File(directory, "$APK_PREFIX${release.version}.apk")

    fun tempFile(release: AppRelease): File = File(directory, "${apkFile(release).name}$TEMP_SUFFIX")

    /**
     * The finished APK for [release], when it is already downloaded and at the expected size
     * (or of any size when GitHub didn't report one).
     */
    fun cachedApk(release: AppRelease): File? = apkFile(release).takeIf { apk ->
        apk.isFile && apk.length() > 0 && (release.assetSize <= 0 || apk.length() == release.assetSize)
    }

    /** Creates the directory and drops what an earlier download (or another version) left. */
    fun prepareDownload(release: AppRelease) {
        if (!directory.isDirectory && !directory.mkdirs()) {
            throw IOException("Can't create the update cache directory: $directory")
        }
        cleanup(release)
        tempFile(release).delete()
        // Whatever was there under this name was incomplete or the wrong size: start over.
        apkFile(release).delete()
    }

    /**
     * Deletes every file that isn't the [release]'s finished APK or the partial file of its
     * download, so older versions don't pile up in the cache.
     */
    fun cleanup(release: AppRelease?) {
        val keep = buildSet {
            release?.let {
                add(apkFile(it).name)
                add(tempFile(it).name)
            }
        }
        directory.listFiles()
            ?.filter { it.isFile && it.name !in keep }
            ?.forEach { it.delete() }
    }

    /** Moves a completed `.tmp` file into place; falls back to a copy on file systems where a rename across names fails. */
    fun promote(release: AppRelease, temp: File): File {
        val target = apkFile(release)
        target.delete()
        if (!temp.renameTo(target)) {
            temp.copyTo(target, overwrite = true)
            temp.delete()
        }
        return target
    }

    companion object {
        /** Under the cache directory; Android may clear it, which just means downloading again. */
        const val DIRECTORY_NAME = "updates"
        const val APK_PREFIX = "NoFlix-"
        const val TEMP_SUFFIX = ".tmp"
    }
}

/**
 * The state to show after a check found [release]: a download from an earlier session that is
 * still cached is ready to install straight away, so the UI never asks for it twice.
 */
internal fun updateStateFor(release: AppRelease?, cache: UpdateCache): AppUpdateState = when {
    release == null -> AppUpdateState.UpToDate
    else -> cache.cachedApk(release)
        ?.let { AppUpdateState.ReadyToInstall(release, it) }
        ?: AppUpdateState.Available(release)
}
