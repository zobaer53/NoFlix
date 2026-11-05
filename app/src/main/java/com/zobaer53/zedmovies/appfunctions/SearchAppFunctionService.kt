package com.zobaer53.zedmovies.appfunctions

import androidx.annotation.RequiresApi
import androidx.appfunctions.AppFunctionDeclaration
import androidx.appfunctions.AppFunctionInvalidArgumentException
import androidx.appfunctions.AppFunctionSerializable
import androidx.appfunctions.AppFunctionService
import androidx.appfunctions.AppFunctionServiceEntryPoint
import androidx.appfunctions.AppFunctionSystemUnknownException
import androidx.paging.LoadState
import androidx.paging.PagingData
import androidx.paging.PagingDataEvent
import androidx.paging.PagingDataPresenter
import com.zobaer53.zedmovies.domain.usecase.SearchMoviesUseCase
import com.zobaer53.zedmovies.domain.usecase.SearchTvShowsUseCase
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** A movie or TV show returned by the search function. */
@AppFunctionSerializable(isDescribedByKDoc = true)
data class SearchResult(
    /** The title of the movie or TV show. */
    val title: String,
    /** Either "movie" or "tv". */
    val type: String,
    /** The release year (first air year for TV shows), or null when unknown. */
    val year: Int?
)

@RequiresApi(36)
@AndroidEntryPoint
@AppFunctionServiceEntryPoint(
    serviceName = "SearchAppFunctionService",
    appFunctionXmlFileName = "search_app_function_service"
)
abstract class BaseSearchAppFunctionService : AppFunctionService() {
    @Inject internal lateinit var searchMovies: SearchMoviesUseCase
    @Inject internal lateinit var searchTvShows: SearchTvShowsUseCase

    /**
     * Searches The Movie Database for movies and TV shows by title, the same search as the app's
     * Search tab. Returns up to 5 movies followed by up to 5 TV shows, most relevant first.
     *
     * @param query Title or part of a title to look for, for example "dune" or "breaking bad".
     * @return The matching titles; empty when nothing matches.
     */
    @AppFunctionDeclaration(isDescribedByKDoc = true)
    suspend fun search(query: String): List<SearchResult> = coroutineScope {
        if (query.isBlank()) throw AppFunctionInvalidArgumentException("query must not be blank")
        val movies = async { searchMovies(query.trim()).firstPage() }
        val tvShows = async { searchTvShows(query.trim()).firstPage() }
        movies.await().take(MAX_PER_TYPE).map { SearchResult(it.title, "movie", it.releaseDate?.year) } +
            tvShows.await().take(MAX_PER_TYPE).map { SearchResult(it.name, "tv", it.firstAirDate?.year) }
    }

    private companion object {
        const val MAX_PER_TYPE = 5
    }
}

/** Loads the first page of a paged search, the same pages the Search tab shows. */
private suspend fun <T : Any> Flow<PagingData<T>>.firstPage(): List<T> = coroutineScope {
    val presenter = object : PagingDataPresenter<T>() {
        override suspend fun presentPagingDataEvent(event: PagingDataEvent<T>) = Unit
    }
    val collecting = launch { collectLatest(presenter::collectFrom) }
    val refresh = presenter.loadStateFlow.filterNotNull().first {
        it.refresh is LoadState.Error ||
            it.refresh is LoadState.NotLoading && (presenter.size > 0 || it.append.endOfPaginationReached)
    }.refresh
    collecting.cancel()
    if (refresh is LoadState.Error) {
        throw AppFunctionSystemUnknownException("Search failed: ${refresh.error.message}")
    }
    presenter.snapshot().items
}
