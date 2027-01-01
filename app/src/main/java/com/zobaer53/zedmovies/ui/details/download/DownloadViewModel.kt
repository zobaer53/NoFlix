package com.zobaer53.zedmovies.ui.details.download

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.zobaer53.zedmovies.data.common.result.ZedMoviesResult
import com.zobaer53.zedmovies.data.download.episodeFileName
import com.zobaer53.zedmovies.data.download.movieFileName
import com.zobaer53.zedmovies.domain.model.download.DownloadOption
import com.zobaer53.zedmovies.domain.model.download.DownloadSeason
import com.zobaer53.zedmovies.domain.model.download.DownloadStart
import com.zobaer53.zedmovies.domain.model.download.DownloadTarget
import com.zobaer53.zedmovies.domain.usecase.GetDownloadOptionsUseCase
import com.zobaer53.zedmovies.domain.usecase.GetDownloadSeasonsUseCase
import com.zobaer53.zedmovies.domain.usecase.StartDownloadUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** The title the sheet was opened for. */
data class DownloadTitle(
    val tmdbId: Int,
    val isTvShow: Boolean,
    val title: String,
    val year: String
)

data class DownloadUiState(
    val seasons: List<DownloadSeason> = emptyList(),
    val selectedSeason: Int? = null,
    /** The episode whose links are shown; null while choosing one. */
    val episode: Int? = null,
    val links: DownloadLinksState = DownloadLinksState.Loading,
    /** The link being checked and handed to the downloader. */
    val startingUrl: String? = null,
    /** The outcome to tell the user about, until [DownloadViewModel.startHandled]. */
    val start: DownloadStart? = null
)

sealed interface DownloadLinksState {
    /** Loading the seasons of a TV show, or the links of a title. */
    data object Loading : DownloadLinksState

    data object ChooseEpisode : DownloadLinksState

    data class Options(val options: List<DownloadOption>) : DownloadLinksState

    /** Nothing works, or the API couldn't be reached. */
    data object Unavailable : DownloadLinksState
}

@HiltViewModel
class DownloadViewModel @Inject constructor(
    private val getDownloadOptions: GetDownloadOptionsUseCase,
    private val getDownloadSeasons: GetDownloadSeasonsUseCase,
    private val startDownload: StartDownloadUseCase
) : ViewModel() {
    private val _uiState = MutableStateFlow(DownloadUiState())
    val uiState = _uiState.asStateFlow()

    private var title: DownloadTitle? = null
    private var job: Job? = null
    private var startJob: Job? = null

    /** [initialSeason] is the season to preselect, the last watched one. */
    fun open(title: DownloadTitle, initialSeason: Int?) {
        if (this.title == title) return
        // A link still being checked belongs to the previous title.
        startJob?.cancel()
        this.title = title
        _uiState.value = DownloadUiState(selectedSeason = initialSeason)
        if (title.isTvShow) loadSeasons() else loadOptions()
    }

    /** Stops whatever is still loading or being checked. */
    fun close() {
        job?.cancel()
        startJob?.cancel()
        title = null
        // The next title must not open on this one's options.
        _uiState.value = DownloadUiState()
    }

    fun selectSeason(season: Int) = _uiState.update { it.copy(selectedSeason = season) }

    fun selectEpisode(episode: Int) {
        _uiState.update { it.copy(episode = episode) }
        loadOptions()
    }

    fun changeEpisode() {
        job?.cancel()
        startJob?.cancel()
        _uiState.update {
            it.copy(episode = null, links = DownloadLinksState.ChooseEpisode, startingUrl = null)
        }
    }

    fun retry() {
        val title = title ?: return
        if (title.isTvShow && _uiState.value.episode == null) loadSeasons() else loadOptions()
    }

    /** One at a time; the outcome arrives in [DownloadUiState.start]. */
    fun download(option: DownloadOption) {
        val title = title ?: return
        val state = _uiState.value
        if (state.startingUrl != null) return
        val fileName = if (title.isTvShow) {
            val season = state.selectedSeason ?: return
            val episode = state.episode ?: return
            episodeFileName(title.title, season, episode, option.extension)
        } else {
            movieFileName(title.title, title.year, option.extension)
        }
        _uiState.update { it.copy(startingUrl = option.url, start = null) }
        startJob = viewModelScope.launch {
            val start = startDownload(option, fileName)
            _uiState.update {
                val links = if (start == DownloadStart.LinkDead) it.links.without(option) else it.links
                it.copy(links = links, startingUrl = null, start = start)
            }
        }
    }

    fun startHandled() = _uiState.update { it.copy(start = null) }

    private fun DownloadLinksState.without(option: DownloadOption): DownloadLinksState {
        if (this !is DownloadLinksState.Options) return this
        val left = options.filterNot { it.url == option.url }
        return if (left.isEmpty()) DownloadLinksState.Unavailable else DownloadLinksState.Options(left)
    }

    private fun loadSeasons() {
        val title = title ?: return
        load {
            val seasons = (getDownloadSeasons(title.tmdbId) as? ZedMoviesResult.Success)?.value
            if (seasons.isNullOrEmpty()) {
                _uiState.update { it.copy(links = DownloadLinksState.Unavailable) }
            } else {
                _uiState.update { state ->
                    val selected = seasons.firstOrNull { it.number == state.selectedSeason }
                        ?: seasons.first()
                    state.copy(
                        seasons = seasons,
                        selectedSeason = selected.number,
                        links = DownloadLinksState.ChooseEpisode
                    )
                }
            }
        }
    }

    private fun loadOptions() {
        val title = title ?: return
        val state = _uiState.value
        val target = if (title.isTvShow) {
            DownloadTarget.Episode(
                tmdbId = title.tmdbId,
                season = state.selectedSeason ?: return,
                episode = state.episode ?: return
            )
        } else {
            DownloadTarget.Movie(title.tmdbId)
        }
        load {
            val options = (getDownloadOptions(target) as? ZedMoviesResult.Success)?.value
            val links = if (options.isNullOrEmpty()) {
                DownloadLinksState.Unavailable
            } else {
                DownloadLinksState.Options(options)
            }
            _uiState.update { it.copy(links = links) }
        }
    }

    private fun load(block: suspend () -> Unit) {
        job?.cancel()
        _uiState.update { it.copy(links = DownloadLinksState.Loading) }
        job = viewModelScope.launch { block() }
    }
}
