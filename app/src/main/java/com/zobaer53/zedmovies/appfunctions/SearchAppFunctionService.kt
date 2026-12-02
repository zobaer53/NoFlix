package com.zobaer53.zedmovies.appfunctions

import androidx.annotation.RequiresApi
import androidx.appfunctions.AppFunctionAppUnknownException
import androidx.appfunctions.AppFunctionDeclaration
import androidx.appfunctions.AppFunctionException
import androidx.appfunctions.AppFunctionInvalidArgumentException
import androidx.appfunctions.AppFunctionSerializable
import androidx.appfunctions.AppFunctionService
import androidx.appfunctions.AppFunctionServiceEntryPoint
import androidx.appfunctions.AppFunctionStringValueConstraint
import com.zobaer53.zedmovies.data.common.result.ZedMoviesResult
import com.zobaer53.zedmovies.domain.model.MovieModel
import com.zobaer53.zedmovies.domain.model.TvShowModel
import com.zobaer53.zedmovies.domain.usecase.SearchMoviesFirstPageUseCase
import com.zobaer53.zedmovies.domain.usecase.SearchTvShowsFirstPageUseCase
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlin.coroutines.cancellation.CancellationException
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext

/** A movie or TV show returned by the search function. */
@AppFunctionSerializable(isDescribedByKDoc = true)
data class SearchResult(
    /** The Movie Database (TMDB) ID. Together with type, it identifies the title. */
    val tmdbId: Int,
    /** The title of the movie or TV show. */
    val title: String,
    /** "movie" for a movie, "tv" for a TV show. */
    @property:AppFunctionStringValueConstraint(enumValues = ["movie", "tv"])
    val type: String,
    /** The release year (first air year for TV shows), or null when unknown. */
    val year: Int?,
    /** The average user rating on TMDB, from 0 to 10, or null when nobody has rated it yet. */
    val rating: Double?,
    /** A short plot summary, or null when there is none. */
    val overview: String?
)

@RequiresApi(36)
@AndroidEntryPoint
@AppFunctionServiceEntryPoint(
    serviceName = "SearchAppFunctionService",
    appFunctionXmlFileName = "search_app_function_service"
)
abstract class BaseSearchAppFunctionService : AppFunctionService() {
    @Inject internal lateinit var searchMovies: SearchMoviesFirstPageUseCase
    @Inject internal lateinit var searchTvShows: SearchTvShowsFirstPageUseCase

    /**
     * Searches movies and TV shows by title. Returns up to 5 movies followed by up to 5 TV shows,
     * most relevant first.
     *
     * @param query The title or part of it, for example "dune" or "breaking bad". Put a year in
     *   year instead of here.
     * @param year Only return titles released in this year (first aired, for TV shows), for
     *   example 2021. Leave it out to search all years.
     * @return The matching movies and TV shows; empty when nothing matches.
     */
    @AppFunctionDeclaration(isDescribedByKDoc = true)
    suspend fun search(query: String, year: Int? = null): List<SearchResult> {
        val title = query.trim()
        if (title.isEmpty()) throw AppFunctionInvalidArgumentException("query must not be blank")
        if (year != null && year !in 1870..2200) {
            throw AppFunctionInvalidArgumentException("year must be a four-digit year, such as 2021")
        }
        // Platform calls arrive on the main thread.
        return withContext(Dispatchers.IO) {
            try {
                coroutineScope {
                    val movies = async { searchMovies(title, year).valueOrThrow() }
                    val tvShows = async { searchTvShows(title, year).valueOrThrow() }
                    movies.await().take(MAX_PER_TYPE).map(MovieModel::asSearchResult) +
                        tvShows.await().take(MAX_PER_TYPE).map(TvShowModel::asSearchResult)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: AppFunctionException) {
                throw e
            } catch (@Suppress("TooGenericExceptionCaught") e: Exception) {
                // Only AppFunctionExceptions may reach the caller; a TMDB or network failure is ours.
                throw AppFunctionAppUnknownException(
                    "Couldn't reach The Movie Database. Check the internet connection and try again."
                )
            }
        }
    }

    private companion object {
        const val MAX_PER_TYPE = 5
    }
}

private fun <T> ZedMoviesResult<T>.valueOrThrow(): T = when (this) {
    is ZedMoviesResult.Success -> value
    is ZedMoviesResult.Failure -> throw error
    is ZedMoviesResult.Loading -> error("unexpected $this")
}

private fun MovieModel.asSearchResult() = SearchResult(
    tmdbId = id,
    title = title,
    type = "movie",
    year = releaseDate?.year,
    rating = rating(voteAverage, voteCount),
    overview = shortOverview(overview)
)

private fun TvShowModel.asSearchResult() = SearchResult(
    tmdbId = id,
    title = name,
    type = "tv",
    year = firstAirDate?.year,
    rating = rating(voteAverage, voteCount),
    overview = shortOverview(overview)
)

internal fun rating(voteAverage: Double, voteCount: Int): Double? =
    if (voteCount > 0) (voteAverage * 10).roundToInt() / 10.0 else null

/** Keeps answers small: the first [MAX_OVERVIEW] characters, cut at a word. */
internal fun shortOverview(overview: String): String? {
    val text = overview.trim().ifEmpty { return null }
    if (text.length <= MAX_OVERVIEW) return text
    return text.take(MAX_OVERVIEW).substringBeforeLast(' ').trimEnd(',', ';', ':', '.') + "…"
}

internal const val MAX_OVERVIEW = 200
