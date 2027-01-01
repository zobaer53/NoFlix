package com.zobaer53.zedmovies.data.network.api

import com.zobaer53.zedmovies.BuildConfig
import com.zobaer53.zedmovies.data.download.parseDownloadLinks
import com.zobaer53.zedmovies.data.network.model.download.NetworkDownloadLink
import com.zobaer53.zedmovies.domain.model.download.DownloadTarget
import java.io.IOException
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.Call
import okhttp3.Callback
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response

/** Sent with the probe and with the download itself, so a server answers both alike. */
internal val DownloadUserAgent = "NoFlix/${BuildConfig.VERSION_NAME}"

/**
 * Server 2's download API ([baseUrl] is `ALT_DOWNLOAD_API_URL`) and the files it links to. Like
 * [GitHubApi] it has its own client, so TMDB's key is never sent to it.
 */
@Singleton
class DownloadApi internal constructor(
    private val baseUrl: String,
    probeTimeoutMillis: Long,
    private val retryDelayMillis: Long = RetryDelayMillis
) {
    @Inject
    constructor() : this(BuildConfig.ALT_DOWNLOAD_API_URL, ProbeTimeoutMillis)

    private val client = OkHttpClient.Builder()
        .addInterceptor { chain ->
            chain.proceed(
                chain.request().newBuilder().header("User-Agent", DownloadUserAgent).build()
            )
        }
        .build()

    // The list is gathered from several sources while we wait, which can take a while.
    private val listClient = client.newBuilder()
        .readTimeout(ListTimeoutSeconds, TimeUnit.SECONDS)
        .callTimeout(ListTimeoutSeconds, TimeUnit.SECONDS)
        .build()

    private val probeClient = client.newBuilder()
        .callTimeout(probeTimeoutMillis, TimeUnit.MILLISECONDS)
        .build()

    /** Throws when the API isn't configured, can't be reached or answers something else. */
    internal suspend fun getLinks(target: DownloadTarget): List<NetworkDownloadLink> {
        check(baseUrl.isNotEmpty()) { "Downloads aren't configured" }
        val path = when (target) {
            is DownloadTarget.Movie -> "movie/${target.tmdbId}"
            is DownloadTarget.Episode -> "tv/${target.tmdbId}/${target.season}/${target.episode}"
        }
        val request = Request.Builder().url("$baseUrl/$path").build()
        return listClient.newCall(request).await { response ->
            if (!response.isSuccessful) throw IOException("Download API answered ${response.code}")
            parseDownloadLinks(response.body.string())
        }
    }

    /**
     * Whether [url] hands out a file. Sends what DownloadManager sends first, a plain GET: some
     * servers answer a range request differently (206 to it, 403 to the whole file). Only the
     * status and headers are read, then the request is cancelled so the file isn't fetched.
     */
    internal suspend fun isDownloadable(url: String): Boolean = try {
        val request = Request.Builder()
            .url(url)
            // DownloadManager's; OkHttp would otherwise ask for gzip.
            .header("Accept-Encoding", "identity")
            .build()
        val call = probeClient.newCall(request)
        call.await { response ->
            isFileResponse(response.code, response.header("Content-Type"))
                .also { call.cancel() }
        }
    } catch (_: IOException) {
        false
    } catch (_: IllegalArgumentException) {
        false
    }

    /** [isDownloadable] again before a download: some links only answer every other time. */
    internal suspend fun isStillDownloadable(url: String): Boolean {
        repeat(DownloadProbeAttempts) { attempt ->
            if (attempt > 0) delay(retryDelayMillis)
            if (isDownloadable(url)) return true
        }
        return false
    }
}

/**
 * 200 or 206 with a body that is neither a web page (a browser check) nor JSON (an error like
 * "download quota exceeded").
 */
internal fun isFileResponse(code: Int, contentType: String?): Boolean {
    if (code != 200 && code != 206) return false
    val type = contentType.orEmpty().substringBefore(';').trim().lowercase()
    return type != "text/html" && type != "application/xhtml+xml" && !type.endsWith("json")
}

/** [read] runs on OkHttp's thread; cancelling the coroutine cancels the request. */
private suspend fun <T> Call.await(read: (Response) -> T): T =
    suspendCancellableCoroutine { continuation ->
        continuation.invokeOnCancellation { cancel() }
        enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                continuation.resumeWithException(e)
            }

            override fun onResponse(call: Call, response: Response) {
                val result = runCatching { response.use(read) }
                result.fold(continuation::resume, continuation::resumeWithException)
            }
        })
    }

private const val ProbeTimeoutMillis = 8_000L
private const val ListTimeoutSeconds = 60L
private const val DownloadProbeAttempts = 3
private const val RetryDelayMillis = 1_000L
