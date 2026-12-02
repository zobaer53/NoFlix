
package com.zobaer53.zedmovies.domain.repository

import androidx.paging.PagingData
import com.zobaer53.zedmovies.data.common.result.ZedMoviesResult
import com.zobaer53.zedmovies.domain.model.MediaTypeModel
import com.zobaer53.zedmovies.domain.model.MovieModel
import com.zobaer53.zedmovies.domain.model.SearchFiltersModel
import kotlinx.coroutines.flow.Flow

interface MovieRepository {
    fun getByMediaType(mediaTypeModel: MediaTypeModel.Movie): Flow<ZedMoviesResult<List<MovieModel>>>
    fun getPagingByMediaType(mediaTypeModel: MediaTypeModel.Movie): Flow<PagingData<MovieModel>>
    fun search(query: String, filters: SearchFiltersModel): Flow<PagingData<MovieModel>>

    /**
     * The first page of the same search, most relevant first, in one request: for one-shot
     * callers such as the AppFunction. [year]: release year (movies), or null for any.
     */
    suspend fun searchFirstPage(query: String, year: Int? = null): ZedMoviesResult<List<MovieModel>>

    fun discover(filters: SearchFiltersModel): Flow<PagingData<MovieModel>>
}
