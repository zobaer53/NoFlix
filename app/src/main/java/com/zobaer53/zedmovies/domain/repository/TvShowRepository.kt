

package com.zobaer53.zedmovies.domain.repository

import androidx.paging.PagingData
import com.zobaer53.zedmovies.data.common.result.ZedMoviesResult
import com.zobaer53.zedmovies.domain.model.MediaTypeModel
import com.zobaer53.zedmovies.domain.model.TvShowModel
import com.zobaer53.zedmovies.domain.model.SearchFiltersModel
import kotlinx.coroutines.flow.Flow

interface TvShowRepository {
    fun getByMediaType(mediaTypeModel: MediaTypeModel.TvShow): Flow<ZedMoviesResult<List<TvShowModel>>>
    fun getPagingByMediaType(mediaTypeModel: MediaTypeModel.TvShow): Flow<PagingData<TvShowModel>>
    fun search(query: String, filters: SearchFiltersModel): Flow<PagingData<TvShowModel>>

    /**
     * The first page of the same search, most relevant first, in one request: for one-shot
     * callers such as the AppFunction. [year]: release year (first air year), or null for any.
     */
    suspend fun searchFirstPage(query: String, year: Int? = null): ZedMoviesResult<List<TvShowModel>>

    fun discover(filters: SearchFiltersModel): Flow<PagingData<TvShowModel>>
}
