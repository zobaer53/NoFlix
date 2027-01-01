package com.zobaer53.zedmovies.domain.usecase

import com.zobaer53.zedmovies.domain.model.download.DownloadOption
import com.zobaer53.zedmovies.domain.repository.DownloadRepository
import javax.inject.Inject

class StartDownloadUseCase @Inject constructor(
    private val repository: DownloadRepository
) {
    suspend operator fun invoke(option: DownloadOption, fileName: String) =
        repository.startDownload(option, fileName)
}
