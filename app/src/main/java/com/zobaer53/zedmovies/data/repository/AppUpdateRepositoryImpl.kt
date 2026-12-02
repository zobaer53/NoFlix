package com.zobaer53.zedmovies.data.repository

import android.content.Context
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
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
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
    @ApplicationContext context: Context,
    private val gitHubApi: GitHubApi,
    @Dispatcher(IO) private val ioDispatcher: CoroutineDispatcher
) : AppUpdateRepository {

    private val cache = UpdateCache(File(context.cacheDir, UpdateCache.DIRECTORY_NAME))
    private val scope = CoroutineScope(SupervisorJob() + ioDispatcher)
    private val checkMutex = Mutex()
    private var downloadJob: Job? = null

    private val _state = MutableStateFlow<AppUpdateState>(AppUpdateState.Idle)
    override val state: StateFlow<AppUpdateState> = _state.asStateFlow()

    override suspend fun checkForUpdate(quiet: Boolean) {
        // A second check (startup and a tap, say) would only repeat the same request.
        if (!checkMutex.tryLock()) return
        try {
            withContext(ioDispatcher) { runCheck(quiet) }
        } finally {
            checkMutex.unlock()
        }
    }

    override fun downloadUpdate() {
        if (downloadJob?.isActive == true) return
        val release = when (val current = _state.value) {
            is AppUpdateState.Available -> current.release
            // The download failed before and the user tapped Retry on that error.
            is AppUpdateState.Error -> current.release ?: return
            else -> return
        }
        downloadJob = scope.launch { download(release) }
    }

    override fun cancelDownload() {
        downloadJob?.cancel()
        downloadJob = null
    }

    private suspend fun runCheck(quiet: Boolean) {
        _state.value = AppUpdateState.Checking
        val release = try {
            gitHubApi.releaseService.getLatestRelease().asAppRelease()
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (error: Exception) {
            _state.value = error.asCheckState(quiet)
            return
        }

        val currentVersion = AppVersion.parse(BuildConfig.VERSION_NAME)
        val newerRelease = release?.takeIf { currentVersion != null && it.version > currentVersion }
        // Older downloads (and half-written files) have no use once a newer version is here.
        cache.cleanup(newerRelease)
        _state.value = when {
            release != null -> updateStateFor(newerRelease, cache)
            quiet -> AppUpdateState.Idle
            else -> AppUpdateState.Error(AppUpdateError.INVALID_RELEASE)
        }
    }

    private suspend fun download(release: AppRelease) {
        val tempFile = cache.tempFile(release)
        try {
            cache.prepareDownload(release)
            _state.value = AppUpdateState.Downloading(release, 0f, 0, release.assetSize)
            downloadTo(release, tempFile)
            if (release.assetSize > 0 && tempFile.length() != release.assetSize) {
                throw IOException("Downloaded ${tempFile.length()} bytes, expected ${release.assetSize}")
            }
            _state.value = AppUpdateState.ReadyToInstall(release, cache.promote(release, tempFile))
        } catch (cancellation: CancellationException) {
            tempFile.delete()
            _state.value = updateStateFor(release, cache)
            throw cancellation
        } catch (error: Exception) {
            tempFile.delete()
            _state.value = AppUpdateState.Error(error.asDownloadError(), release)
        }
    }

    private fun downloadTo(release: AppRelease, targetFile: File) {
        val request = Request.Builder().url(release.assetUrl).build()
        gitHubApi.client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw IOException("GitHub answered ${response.code}")
            val body = response.body ?: throw IOException("The response had no APK data")
            val totalBytes = body.contentLength().takeIf { it > 0 } ?: release.assetSize
            reportProgress(release, 0, totalBytes)

            body.byteStream().use { input ->
                targetFile.outputStream().buffered().use { output ->
                    val buffer = ByteArray(BufferSizeBytes)
                    var downloadedBytes = 0L
                    var lastReportedBytes = 0L
                    var lastReportedAt = nowMillis()
                    while (true) {
                        val read = input.read(buffer)
                        if (read < 0) break
                        output.write(buffer, 0, read)
                        downloadedBytes += read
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
    }

    /** Throttled by the caller: a StateFlow write per read buffer would recompose the UI for nothing. */
    private fun reportProgress(release: AppRelease, downloadedBytes: Long, totalBytes: Long) {
        val fraction = if (totalBytes > 0) {
            (downloadedBytes.toDouble() / totalBytes).toFloat().coerceIn(0f, 1f)
        } else {
            0f
        }
        _state.value = AppUpdateState.Downloading(release, fraction, downloadedBytes, totalBytes)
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
