package com.zobaer53.zedmovies.domain.usecase

import com.zobaer53.zedmovies.domain.repository.DownloadRepository
import javax.inject.Inject

class GetDownloadSeasonsUseCase @Inject constructor(
    private val repository: DownloadRepository
) {
    suspend operator fun invoke(tvShowId: Int) = repository.getSeasons(tvShowId)
}
