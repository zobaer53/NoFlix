package com.zobaer53.zedmovies.domain.repository

import com.zobaer53.zedmovies.data.common.result.ZedMoviesResult
import com.zobaer53.zedmovies.domain.model.download.DownloadOption
import com.zobaer53.zedmovies.domain.model.download.DownloadSeason
import com.zobaer53.zedmovies.domain.model.download.DownloadStart
import com.zobaer53.zedmovies.domain.model.download.DownloadTarget

interface DownloadRepository {
    /** The links that work right now, best first. Empty when none do. */
    suspend fun getDownloadOptions(target: DownloadTarget): ZedMoviesResult<List<DownloadOption>>

    /** The seasons of a TV show that have episodes, specials (season 0) only if there is nothing else. */
    suspend fun getSeasons(tvShowId: Int): ZedMoviesResult<List<DownloadSeason>>

    /** Checks the link once more, then hands the file to the system's downloader. */
    suspend fun startDownload(option: DownloadOption, fileName: String): DownloadStart
}
