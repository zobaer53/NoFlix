package com.zobaer53.zedmovies.domain.usecase

import com.zobaer53.zedmovies.domain.repository.MovieRepository
import javax.inject.Inject

/** The first page of [SearchMoviesUseCase]'s results in one request (no paging). */
class SearchMoviesFirstPageUseCase @Inject constructor(private val repository: MovieRepository) {
    suspend operator fun invoke(query: String, year: Int? = null) = repository.searchFirstPage(query, year)
}
