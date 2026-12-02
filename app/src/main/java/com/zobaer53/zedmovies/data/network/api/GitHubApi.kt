package com.zobaer53.zedmovies.data.network.api

import com.zobaer53.zedmovies.BuildConfig
import com.zobaer53.zedmovies.data.network.api.service.GitHubReleaseService
import com.zobaer53.zedmovies.data.network.util.MIMETYPE_JSON
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.serialization.json.Json
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import retrofit2.create

/**
 * GitHub's REST API, used for the app's own releases.
 *
 * It has its own [OkHttpClient] and must never share the TMDB one: that client adds the movie
 * API's key to every request it makes, and TMDB's key must not be sent to GitHub. Nothing here
 * carries over from it either (no cookies, no TMDB headers).
 */
@Singleton
class GitHubApi @Inject constructor() {
    /** Shared with the APK download: a release's asset URL redirects to GitHub's file host. */
    val client: OkHttpClient = OkHttpClient.Builder()
        .addInterceptor(gitHubHeadersInterceptor())
        .connectTimeout(ConnectTimeoutSeconds, TimeUnit.SECONDS)
        .readTimeout(ReadTimeoutSeconds, TimeUnit.SECONDS)
        // An APK is installed, so it must never arrive over a downgraded connection: HTTPS to
        // HTTPS redirects (GitHub's asset CDN) still follow, HTTPS to HTTP ones don't.
        .followSslRedirects(false)
        .build()

    /**
     * `ignoreUnknownKeys` keeps this working when GitHub adds fields, and the format stays
     * reflection-free (the serializers are generated), so R8 release builds need no keep rules.
     */
    private val json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
    }

    internal val releaseService: GitHubReleaseService by lazy {
        Retrofit.Builder()
            .baseUrl(API_URL)
            .client(client)
            .addConverterFactory(json.asConverterFactory(MIMETYPE_JSON))
            .build()
            .create()
    }
}

/** GitHub asks for a versioned Accept header and identifies the caller by User-Agent. */
private fun gitHubHeadersInterceptor() = Interceptor { chain ->
    chain.proceed(
        chain.request().newBuilder()
            .header("Accept", ApiAcceptHeader)
            .header("User-Agent", "NoFlix/${BuildConfig.VERSION_NAME}")
            .build()
    )
}

private const val API_URL = "https://api.github.com/"
private const val ApiAcceptHeader = "application/vnd.github+json"
private const val ConnectTimeoutSeconds = 15L

// APKs are tens of MB: the default 10 s read timeout aborts a slow download mid-file.
private const val ReadTimeoutSeconds = 60L
