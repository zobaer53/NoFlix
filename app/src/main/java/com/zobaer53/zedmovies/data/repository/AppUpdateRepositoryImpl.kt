package com.zobaer53.zedmovies.data.repository

import com.zobaer53.zedmovies.BuildConfig
import com.zobaer53.zedmovies.data.common.dispatcher.Dispatcher
import com.zobaer53.zedmovies.data.common.dispatcher.zedMoviesDispatchers.IO
import com.zobaer53.zedmovies.data.mapper.asAppRelease
import com.zobaer53.zedmovies.data.network.api.GitHubApi
import com.zobaer53.zedmovies.data.update.UpdateCache
import com.zobaer53.zedmovies.data.update.updateStateFor
import com.zobaer53.zedmovies.domain.model.update.AppRelease
import com.zobaer53.zedmovies.domain.model.update.AppUpdateError
import com.zobaer53.zedmovies.domain.model.update.AppUpdateState
import com.zobaer53.zedmovies.domain.model.update.AppVersion
import com.zobaer53.zedmovies.domain.repository.AppUpdateRepository
import java.io.File
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import okhttp3.Call
import okhttp3.Request
import retrofit2.HttpException

/**
 * The update checker behind Settings' "App updates": it compares the installed version with
 * GitHub's latest release, downloads that release's APK into the cache and reports progress.
 *
 * One instance per process, so the download survives leaving the Settings screen, and a check
 * found before the screen opened is still there when it does.
 */
@Singleton
class AppUpdateRepositoryImpl @Inject constructor(
    private val cache: UpdateCache,
    private val gitHubApi: GitHubApi,
    @Dispatcher(IO) private val ioDispatcher: CoroutineDispatcher
) : AppUpdateRepository {

    private val scope = CoroutineScope(SupervisorJob() + ioDispatcher)
    private val checkMutex = Mutex()

    /**
     * Downloads are serialized: a cancelled download is still deleting its partial file for a
     * moment, and a second one must not write to the same `.tmp` file meanwhile.
     */
    private val downloadMutex = Mutex()

    /** Guards [downloadJob]; the UI thread starts and cancels downloads from several call sites. */
    private val downloadLock = Any()
    private var downloadJob: Job? = null

    /**
     * The download's call while it is in flight. Cancelling the job alone doesn't stop a thread
     * blocked in [java.io.InputStream.read]: only closing the socket does, and that is what
     * [cancelDownload] needs to do the moment the user taps Cancel.
     */
    @Volatile
    private var activeCall: Call? = null

    private val _state = MutableStateFlow<AppUpdateState>(AppUpdateState.Idle)
    override val state: StateFlow<AppUpdateState> = _state.asStateFlow()

    override suspend fun checkForUpdate(quiet: Boolean) {
        // A check never touches a download: it would replace the progress with Checking/Idle and
        // its cache cleanup would delete the file the download is writing.
        if (isDownloading()) return
        // A second check (startup and a tap, say) would only repeat the same request.
        if (!checkMutex.tryLock()) return
        try {
            withContext(ioDispatcher) { runCheck(quiet) }
        } finally {
            checkMutex.unlock()
        }
    }

    override fun downloadUpdate() {
        if (isDownloading()) return
        val release = when (val current = _state.value) {
            is AppUpdateState.Available -> current.release
            // A cancelled download that is still cleaning up after itself.
            is AppUpdateState.Downloading -> current.release
            // The download failed before and the user tapped Retry on that error.
            is AppUpdateState.Error -> current.release ?: return
            else -> return
        }
        startDownload(release)
    }

    /**
     * Starts downloading [release]: [downloadUpdate] hands it the release the check found, and a
     * JVM test hands it one served from a local HTTP server.
     */
    internal fun startDownload(release: AppRelease) {
        synchronized(downloadLock) {
            if (downloadJob?.isActive == true) return
            val job = scope.launch { download(release) }
            downloadJob = job
            // Cleared only by the job it belongs to: a newer download may already have replaced it.
            job.invokeOnCompletion {
                synchronized(downloadLock) {
                    if (downloadJob === job) downloadJob = null
                }
            }
        }
    }

    override fun cancelDownload() {
        val job = synchronized(downloadLock) { downloadJob }
        job?.cancel()
        // Cancelling the job doesn't unblock a read already waiting on the socket: closing the
        // call does, and only then can the download release the lock the next one waits for.
        activeCall?.cancel()
        // Flip the UI right away instead of waiting for the socket to close; the download itself
        // then deletes its partial file and repeats the same state.
        val current = _state.value
        if (current is AppUpdateState.Downloading) {
            _state.value = updateStateFor(current.release, cache)
        }
    }

    override fun revalidate() {
        val ready = _state.value as? AppUpdateState.ReadyToInstall ?: return
        // Android may empty the cache directory: offer the download again instead of handing the
        // installer a file that isn't there.
        if (cache.cachedApk(ready.release) == null) {
            _state.value = AppUpdateState.Available(ready.release)
        }
    }

    private fun isDownloading(): Boolean =
        synchronized(downloadLock) { downloadJob?.isActive == true }

    private suspend fun runCheck(quiet: Boolean) {
        // The download may have started while this check was waiting for the dispatcher.
        if (isDownloading()) return
        val previous = _state.value
        _state.value = AppUpdateState.Checking
        val release = try {
            gitHubApi.releaseService.getLatestRelease().asAppRelease()
        } catch (cancellation: CancellationException) {
            _state.value = previous
            throw cancellation
        } catch (error: Exception) {
            // A downloaded APK that is still cached outlives a failed check: keep Install there.
            _state.value = previous.installableOrNull() ?: error.asCheckState(quiet)
            return
        }

        val currentVersion = AppVersion.parse(BuildConfig.VERSION_NAME)
        val newerRelease = release?.takeIf { currentVersion != null && it.version > currentVersion }
        // Older downloads (and half-written files) have no use once a newer version is here.
        cache.cleanup(newerRelease)
        _state.value = when {
            // A cached APK for the latest release stays ReadyToInstall instead of Download.
            release != null -> updateStateFor(newerRelease, cache)
            quiet -> AppUpdateState.Idle
            else -> AppUpdateState.Error(AppUpdateError.INVALID_RELEASE)
        }
    }

    private suspend fun download(release: AppRelease) {
        downloadMutex.lock()
        try {
            val tempFile = cache.tempFile(release)
            try {
                cache.prepareDownload(release)
                reportProgress(release, 0, release.assetSize)
                downloadTo(release, tempFile)
                if (release.assetSize > 0 && tempFile.length() != release.assetSize) {
                    throw IOException("Downloaded ${tempFile.length()} bytes, expected ${release.assetSize}")
                }
                _state.value = AppUpdateState.ReadyToInstall(release, cache.promote(release, tempFile))
            } catch (error: Exception) {
                // Cancelling the call closes its socket, so a read in flight fails with an
                // IOException: that is the user's Cancel, not a failed download.
                val cancelled = error is CancellationException || !currentCoroutineContext().isActive
                tempFile.delete()
                if (cancelled) {
                    _state.value = updateStateFor(release, cache)
                    throw error as? CancellationException ?: CancellationException("Download cancelled")
                }
                _state.value = AppUpdateState.Error(error.asDownloadError(), release)
            }
        } finally {
            downloadMutex.unlock()
        }
    }

    private suspend fun downloadTo(release: AppRelease, targetFile: File) = coroutineScope {
        val request = Request.Builder().url(release.assetUrl).build()
        val call = gitHubApi.client.newCall(request)
        // A thread blocked in a read only notices a cancel when the socket closes, so both ways a
        // download can be cancelled close it at once: cancelDownload() through activeCall, and
        // this child job when the download's own scope is cancelled instead.
        val watcher = launch {
            try {
                awaitCancellation()
            } finally {
                call.cancel()
            }
        }
        activeCall = call
        try {
            call.execute().use { response ->
                if (!response.isSuccessful) throw IOException("GitHub answered ${response.code}")
                val body = response.body
                val totalBytes = body.contentLength().takeIf { it > 0 } ?: release.assetSize
                // The ceiling holds even when a size was declared: a server that announces more
                // than the ceiling must not be able to talk the download past it.
                if (totalBytes > MaxDownloadBytes) {
                    throw IOException("The APK is larger than $MaxDownloadBytes bytes")
                }
                // When neither GitHub nor the response reported a size, stop at the ceiling
                // instead of letting an endless response fill the disk.
                val limitBytes = if (totalBytes > 0) totalBytes else MaxDownloadBytes
                reportProgress(release, 0, totalBytes)

                body.byteStream().use { input ->
                    targetFile.outputStream().buffered().use { output ->
                        val buffer = ByteArray(BufferSizeBytes)
                        var downloadedBytes = 0L
                        var lastReportedBytes = 0L
                        var lastReportedAt = nowMillis()
                        while (true) {
                            // Also covers a server that keeps sending after the call was cancelled.
                            currentCoroutineContext().ensureActive()
                            val read = input.read(buffer)
                            if (read < 0) break
                            downloadedBytes += read
                            if (downloadedBytes > limitBytes) {
                                throw IOException("The APK is larger than $limitBytes bytes")
                            }
                            output.write(buffer, 0, read)
                            val now = nowMillis()
                            if (downloadedBytes - lastReportedBytes >= ProgressStepBytes ||
                                now - lastReportedAt >= ProgressIntervalMillis
                            ) {
                                lastReportedBytes = downloadedBytes
                                lastReportedAt = now
                                reportProgress(release, downloadedBytes, totalBytes)
                            }
                        }
                    }
                }
            }
        } finally {
            if (activeCall === call) activeCall = null
            // Its own finally closes the call; this just stops the child from outliving the download.
            watcher.cancel()
        }
    }

    /**
     * Throttled by the caller: a StateFlow write per read buffer would recompose the UI for
     * nothing. A cancelled download must not repaint the progress bar for one last frame either.
     */
    private suspend fun reportProgress(release: AppRelease, downloadedBytes: Long, totalBytes: Long) {
        if (!currentCoroutineContext().isActive) return
        val fraction = if (totalBytes > 0) {
            (downloadedBytes.toDouble() / totalBytes).toFloat().coerceIn(0f, 1f)
        } else {
            0f
        }
        _state.value = AppUpdateState.Downloading(release, fraction, downloadedBytes, totalBytes)
    }

    /** The state to fall back to when a check fails: a downloaded APK that is still cached. */
    private fun AppUpdateState.installableOrNull(): AppUpdateState? {
        val ready = this as? AppUpdateState.ReadyToInstall ?: return null
        return updateStateFor(ready.release, cache)
            .takeIf { it is AppUpdateState.ReadyToInstall }
    }
}

/** The error to show for a failed check; a quiet startup check stays silent instead. */
private fun Throwable.asCheckState(quiet: Boolean): AppUpdateState {
    if (quiet) return AppUpdateState.Idle
    return AppUpdateState.Error(
        when (this) {
            is HttpException -> when (code()) {
                HttpNotFound -> AppUpdateError.NOT_FOUND
                HttpForbidden, HttpTooManyRequests -> AppUpdateError.RATE_LIMITED
                else -> AppUpdateError.SERVER
            }
            is SerializationException -> AppUpdateError.INVALID_RELEASE
            is IOException -> AppUpdateError.OFFLINE
            else -> AppUpdateError.SERVER
        }
    )
}

/** A full disk fails the write (ENOSPC) and deserves its own message. */
private fun Throwable.asDownloadError(): AppUpdateError {
    val text = message.orEmpty()
    val outOfSpace = text.contains("ENOSPC", ignoreCase = true) ||
        text.contains("no space left", ignoreCase = true)
    return if (this is IOException && outOfSpace) {
        AppUpdateError.STORAGE
    } else {
        AppUpdateError.DOWNLOAD_FAILED
    }
}

private fun nowMillis(): Long = System.nanoTime() / NanosPerMilli

private const val BufferSizeBytes = 64 * 1024
private const val ProgressStepBytes = 256 * 1024L
private const val ProgressIntervalMillis = 200L
private const val NanosPerMilli = 1_000_000L
private const val HttpNotFound = 404
private const val HttpForbidden = 403
private const val HttpTooManyRequests = 429

/**
 * The most an update may ever be, whether or not a size was declared: an APK that large is not
 * an update, and downloading it would only fill the cache.
 */
private const val MaxDownloadBytes = 200L * 1024 * 1024
