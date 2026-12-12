package com.zobaer53.zedmovies.data.network.api

import com.zobaer53.zedmovies.BuildConfig
import com.zobaer53.zedmovies.domain.model.update.AppRelease
import com.zobaer53.zedmovies.domain.model.update.ReleaseLinks
import java.io.IOException
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.Call
import okhttp3.Callback
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response

/** github.com answered the update check with something other than the latest release. */
class GitHubStatusException(val code: Int) : IOException("GitHub answered $code")

/**
 * github.com, used for the app's own releases.
 *
 * It has its own [OkHttpClient] and must never share the TMDB one: that client adds the movie
 * API's key to every request it makes, and TMDB's key must not be sent to GitHub. Nothing here
 * carries over from it either (no cookies, no TMDB headers).
 */
@Singleton
class GitHubApi internal constructor(private val latestReleaseUrl: String) {
    @Inject
    constructor() : this(ReleaseLinks.LATEST)

    /** Shared with the APK download: a release's asset URL redirects to GitHub's file host. */
    val client: OkHttpClient = OkHttpClient.Builder()
        .addInterceptor(gitHubHeadersInterceptor())
        .connectTimeout(ConnectTimeoutSeconds, TimeUnit.SECONDS)
        .readTimeout(ReadTimeoutSeconds, TimeUnit.SECONDS)
        // An APK is installed, so it must never arrive over a downgraded connection: HTTPS to
        // HTTPS redirects (GitHub's asset CDN) still follow, HTTPS to HTTP ones don't.
        .followSslRedirects(false)
        .build()

    /** The version check reads where the redirect points instead of following it. */
    private val redirectClient by lazy { client.newBuilder().followRedirects(false).build() }

    /**
     * The newest release, read from where [ReleaseLinks.LATEST] redirects to; null when its tag
     * isn't a version. Only the tag is taken from the answer: the download URL is always built
     * on GitHub's own address. Throws [GitHubStatusException] for any other answer (404 when
     * nothing is released yet) and [IOException] when GitHub can't be reached.
     */
    internal suspend fun latestRelease(): AppRelease? {
        val request = Request.Builder().url(latestReleaseUrl).head().build()
        val (code, location) = redirectClient.newCall(request).awaitRedirect()
        val path = location
            ?.takeIf { code in RedirectCodes }
            ?.let(request.url::resolve)
            ?.pathSegments
            ?: throw GitHubStatusException(code)
        return when {
            path.getOrNull(path.size - 2) == "tag" -> ReleaseLinks.release(path.last())
            // A repository without releases redirects to its empty release list.
            path.lastOrNull() == "releases" -> throw GitHubStatusException(HttpNotFound)
            else -> throw GitHubStatusException(code)
        }
    }
}

/** The status code and Location header; cancelling the coroutine cancels the request. */
private suspend fun Call.awaitRedirect(): Pair<Int, String?> =
    suspendCancellableCoroutine { continuation ->
        continuation.invokeOnCancellation { cancel() }
        enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                continuation.resumeWithException(e)
            }

            override fun onResponse(call: Call, response: Response) {
                continuation.resume(response.use { it.code to it.header("Location") })
            }
        })
    }

/** GitHub identifies the caller by User-Agent. */
private fun gitHubHeadersInterceptor() = Interceptor { chain ->
    chain.proceed(
        chain.request().newBuilder()
            .header("User-Agent", "NoFlix/${BuildConfig.VERSION_NAME}")
            .build()
    )
}

private val RedirectCodes = setOf(301, 302, 303, 307, 308)
private const val HttpNotFound = 404
private const val ConnectTimeoutSeconds = 15L

// APKs are tens of MB: the default 10 s read timeout aborts a slow download mid-file.
private const val ReadTimeoutSeconds = 60L
