package com.zobaer53.zedmovies.domain.usecase

import com.zobaer53.zedmovies.domain.model.download.DownloadTarget
import com.zobaer53.zedmovies.domain.repository.DownloadRepository
import javax.inject.Inject

class GetDownloadOptionsUseCase @Inject constructor(
    private val repository: DownloadRepository
) {
    suspend operator fun invoke(target: DownloadTarget) = repository.getDownloadOptions(target)
}
