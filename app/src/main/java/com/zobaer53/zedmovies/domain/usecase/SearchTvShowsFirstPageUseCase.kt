package com.zobaer53.zedmovies.domain.usecase

import com.zobaer53.zedmovies.domain.repository.TvShowRepository
import javax.inject.Inject

/** The first page of [SearchTvShowsUseCase]'s results in one request (no paging). */
class SearchTvShowsFirstPageUseCase @Inject constructor(private val repository: TvShowRepository) {
    suspend operator fun invoke(query: String, year: Int? = null) = repository.searchFirstPage(query, year)
}
