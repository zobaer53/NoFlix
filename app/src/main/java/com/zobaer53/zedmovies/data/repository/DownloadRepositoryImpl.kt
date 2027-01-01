package com.zobaer53.zedmovies.data.repository

import com.zobaer53.zedmovies.BuildConfig
import com.zobaer53.zedmovies.data.common.dispatcher.Dispatcher
import com.zobaer53.zedmovies.data.common.dispatcher.zedMoviesDispatchers.IO
import com.zobaer53.zedmovies.data.common.result.ZedMoviesResult
import com.zobaer53.zedmovies.data.download.FileDownloader
import com.zobaer53.zedmovies.data.download.asDownloadOption
import com.zobaer53.zedmovies.data.download.sortedForDisplay
import com.zobaer53.zedmovies.data.network.api.DownloadApi
import com.zobaer53.zedmovies.data.network.api.service.TvShowService
import com.zobaer53.zedmovies.domain.model.download.DownloadOption
import com.zobaer53.zedmovies.domain.model.download.DownloadSeason
import com.zobaer53.zedmovies.domain.model.download.DownloadStart
import com.zobaer53.zedmovies.domain.model.download.DownloadTarget
import com.zobaer53.zedmovies.domain.repository.DownloadRepository
import com.zobaer53.zedmovies.ui.webview.streamSiteName
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext

class DownloadRepositoryImpl @Inject constructor(
    private val downloadApi: DownloadApi,
    private val tvShowService: TvShowService,
    private val fileDownloader: FileDownloader,
    @Dispatcher(IO) private val ioDispatcher: CoroutineDispatcher
) : DownloadRepository {

    override suspend fun getDownloadOptions(
        target: DownloadTarget
    ): ZedMoviesResult<List<DownloadOption>> = withContext(ioDispatcher) {
        try {
            val siteName = streamSiteName(BuildConfig.ALT_STREAM_BASE_URL)
            val options = downloadApi.getLinks(target)
                .mapNotNull { it.asDownloadOption(siteName) }
                .distinctBy { it.url }
            ZedMoviesResult.success(options.probed().sortedForDisplay())
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (error: Exception) {
            ZedMoviesResult.failure<List<DownloadOption>>(error)
        }
    }

    override suspend fun getSeasons(tvShowId: Int): ZedMoviesResult<List<DownloadSeason>> =
        when (val result = tvShowService.getSeasons(tvShowId)) {
            is ZedMoviesResult.Success -> {
                val seasons = result.value.seasons
                    .filter { it.episodeCount > 0 }
                    .map { DownloadSeason(it.seasonNumber, it.episodeCount) }
                    .sortedBy { it.number }
                ZedMoviesResult.success(seasons.filter { it.number > 0 }.ifEmpty { seasons })
            }

            is ZedMoviesResult.Failure -> ZedMoviesResult.failure<List<DownloadSeason>>(result.error)
            is ZedMoviesResult.Loading -> ZedMoviesResult.loading()
        }

    override suspend fun startDownload(option: DownloadOption, fileName: String): DownloadStart =
        withContext(ioDispatcher) {
            when {
                !downloadApi.isStillDownloadable(option.url) -> DownloadStart.LinkDead
                fileDownloader.enqueue(option.url, fileName) -> DownloadStart.Started
                else -> DownloadStart.Failed
            }
        }

    private suspend fun List<DownloadOption>.probed(): List<DownloadOption> = coroutineScope {
        val permits = Semaphore(ParallelProbes)
        map { option ->
            async { option.takeIf { permits.withPermit { downloadApi.isDownloadable(it.url) } } }
        }.awaitAll().filterNotNull()
    }
}

private const val ParallelProbes = 4
