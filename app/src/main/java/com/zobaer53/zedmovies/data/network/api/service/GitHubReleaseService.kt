package com.zobaer53.zedmovies.data.network.api.service

import com.zobaer53.zedmovies.data.network.model.update.NetworkGitHubRelease
import retrofit2.http.GET

/**
 * GitHub's REST API, as a plain Retrofit service: no API key and no ZedMoviesResult wrapper, so
 * failures arrive as [retrofit2.HttpException] or [java.io.IOException] like any other call.
 */
internal interface GitHubReleaseService {
    @GET("repos/zobaer53/NoFlix/releases/latest")
    suspend fun getLatestRelease(): NetworkGitHubRelease
}
