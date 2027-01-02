

package com.zobaer53.zedmovies.ui.search

import android.util.Log
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ExperimentalAnimationApi
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Text
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusManager
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.paging.LoadState
import androidx.paging.compose.LazyPagingItems
import androidx.paging.compose.collectAsLazyPagingItems
import com.zobaer53.zedmovies.ui.designsystem.component.zedMoviesIconButton
import com.zobaer53.zedmovies.ui.designsystem.component.ZedMoviesSwipeRefresh
import com.zobaer53.zedmovies.ui.designsystem.component.zedMoviesTextField
import com.zobaer53.zedmovies.ui.designsystem.theme.zedMoviesTheme
import com.zobaer53.zedmovies.data.model.ActiveFilter
import com.zobaer53.zedmovies.data.model.MediaType
import com.zobaer53.zedmovies.data.model.Movie
import com.zobaer53.zedmovies.data.model.SearchFilters
import com.zobaer53.zedmovies.data.model.TvShow
import com.zobaer53.zedmovies.ui.smallcomponent.MediaTabPager
import com.zobaer53.zedmovies.ui.smallcomponent.common.MediaTab
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import com.zobaer53.zedmovies.R
import com.zobaer53.zedmovies.ui.smallcomponent.MoviesAndTvShowsContainer
import com.zobaer53.zedmovies.ui.smallcomponent.MoviesContainer
import com.zobaer53.zedmovies.ui.smallcomponent.TvShowsContainer
import com.zobaer53.zedmovies.ui.smallcomponent.mapper.asUserMessage
import com.zobaer53.zedmovies.ui.smallcomponent.zedMoviesCenteredError

@Composable
internal fun SearchRoute(
    onSeeAllClick: (MediaType.Common) -> Unit,
    onMovieClick: (Int) -> Unit,
    onTvShowClick: (Int) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: SearchViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val searchMovies = uiState.searchMovies.collectAsLazyPagingItems()
    val searchTvShows = uiState.searchTvShows.collectAsLazyPagingItems()
    SearchScreen(
        modifier = modifier,
        uiState = uiState,
        searchMovies = searchMovies,
        searchTvShows = searchTvShows,
        onRefresh = { viewModel.onEvent(SearchEvent.Refresh) },
        onQueryChange = { viewModel.onEvent(SearchEvent.ChangeQuery(it)) },
        onApplyFilters = { viewModel.onEvent(SearchEvent.ApplyFilters(it)) },
        onRemoveFilter = { viewModel.onEvent(SearchEvent.RemoveFilter(it)) },
        onResetFilters = { viewModel.onEvent(SearchEvent.ResetFilters) },
        onLoadFilterOptions = { viewModel.onEvent(SearchEvent.LoadFilterOptions) },
        onSeeAllClick = onSeeAllClick,
        onMovieClick = onMovieClick,
        onTvShowClick = onTvShowClick,
        onRetry = { viewModel.onEvent(SearchEvent.Retry) },
        onOfflineModeClick = { viewModel.onEvent(SearchEvent.ClearError) }
    )
}

@Suppress("LongParameterList")
@OptIn(ExperimentalAnimationApi::class)
@Composable
private fun SearchScreen(
    uiState: SearchUiState,
    searchMovies: LazyPagingItems<Movie>,
    searchTvShows: LazyPagingItems<TvShow>,
    onRefresh: () -> Unit,
    onQueryChange: (String) -> Unit,
    onApplyFilters: (SearchFilters) -> Unit,
    onRemoveFilter: (ActiveFilter) -> Unit,
    onResetFilters: () -> Unit,
    onLoadFilterOptions: () -> Unit,
    onSeeAllClick: (MediaType.Common) -> Unit,
    onMovieClick: (Int) -> Unit,
    onTvShowClick: (Int) -> Unit,
    onRetry: () -> Unit,
    onOfflineModeClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    var isFiltersSheetOpen by rememberSaveable { mutableStateOf(false) }
    val activeFilters = uiState.filters.activeFilters
    if (isFiltersSheetOpen) {
        FiltersSheet(
            filters = uiState.filters,
            isSearchTextEntered = uiState.query.isNotBlank(),
            options = uiState.filterOptions,
            isOptionsLoading = uiState.isFilterOptionsLoading,
            optionsError = uiState.filterOptionsError,
            onLoadOptions = onLoadFilterOptions,
            onApply = onApplyFilters,
            onDismiss = { isFiltersSheetOpen = false }
        )
    }
    Column(
        modifier = modifier
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .fillMaxSize()
    ) {
        SearchTextField(
            query = uiState.query,
            onQueryChange = onQueryChange,
            activeFilterCount = activeFilters.size,
            onFiltersClick = { isFiltersSheetOpen = true }
        )
        AnimatedVisibility(visible = activeFilters.isNotEmpty()) {
            Column(modifier = Modifier.padding(bottom = zedMoviesTheme.spacing.small)) {
                ActiveFiltersRow(
                    filters = activeFilters,
                    onRemove = onRemoveFilter,
                    onClearAll = onResetFilters
                )
                if (uiState.query.isNotBlank() && uiState.filters.hasSearchIgnoredFilters) {
                    Text(
                        modifier = Modifier.padding(horizontal = zedMoviesTheme.spacing.extraMedium),
                        text = stringResource(id = R.string.filters_search_ignored_hint),
                        style = zedMoviesTheme.typography.regular.h6,
                        color = zedMoviesTheme.colors.textSecondary
                    )
                }
            }
        }
        AnimatedContent(targetState = uiState.isSearching, label = "") { isSearching ->
            if (isSearching) {
                val isFiltered = uiState.filters.isActive
                val pagerState = rememberPagerState(pageCount = { MediaTab.values().size })
                // Results open on Movies, so a show that only exists under Tv Shows (or the other
                // way round) would look like it isn't there: move to the tab that matches the query.
                LaunchedEffect(uiState.query, uiState.filters, searchMovies, searchTvShows) {
                    // Let the new search replace the previous results before reading them.
                    delay(SEARCH_SETTLE_DELAY_MS)
                    snapshotFlow {
                        searchMovies.loadState.refresh !is LoadState.Loading &&
                            searchTvShows.loadState.refresh !is LoadState.Loading
                    }.first { it }
                    suggestedSearchTab(
                        query = uiState.query,
                        // A search can have no results, where peek(0) would throw.
                        topMovie = searchMovies.itemSnapshotList.firstOrNull()?.title,
                        topTvShow = searchTvShows.itemSnapshotList.firstOrNull()?.name,
                        current = MediaTab.values()[pagerState.currentPage]
                    )?.let { pagerState.animateScrollToPage(it.ordinal) }
                }
                MediaTabPager(
                    pagerState = pagerState,
                    moviesTabContent = {
                        if (uiState.unmatchableMovieGenres.isNotEmpty()) {
                            NoFilterResults(
                                modifier = Modifier.fillMaxSize(),
                                onClearFilters = onResetFilters,
                                unmatchableGenres = uiState.unmatchableMovieGenres
                            )
                        } else if (isFiltered) {
                            MoviesContainer(
                                movies = searchMovies,
                                onClick = onMovieClick,
                                emptyContent = {
                                    NoFilterResults(
                                        modifier = Modifier.fillParentMaxSize(),
                                        onClearFilters = onResetFilters
                                    )
                                }
                            )
                        } else {
                            MoviesContainer(movies = searchMovies, onClick = onMovieClick)
                        }
                    },
                    tvShowsTabContent = {
                        if (uiState.unmatchableTvShowGenres.isNotEmpty()) {
                            NoFilterResults(
                                modifier = Modifier.fillMaxSize(),
                                onClearFilters = onResetFilters,
                                unmatchableGenres = uiState.unmatchableTvShowGenres,
                                isTvShows = true
                            )
                        } else if (isFiltered) {
                            TvShowsContainer(
                                tvShows = searchTvShows,
                                onClick = onTvShowClick,
                                emptyContent = {
                                    NoFilterResults(
                                        modifier = Modifier.fillParentMaxSize(),
                                        onClearFilters = onResetFilters
                                    )
                                }
                            )
                        } else {
                            TvShowsContainer(tvShows = searchTvShows, onClick = onTvShowClick)
                        }
                    }
                )
            } else {
                ZedMoviesSwipeRefresh(
                    isRefreshing = uiState.isLoading,
                    onRefresh = onRefresh
                ) {
                    if (uiState.error != null) {
                        zedMoviesCenteredError(
                            errorMessage = uiState.error.asUserMessage(),
                            onRetry = onRetry,
                            shouldShowOfflineMode = uiState.isOfflineModeAvailable,
                            onOfflineModeClick = onOfflineModeClick
                        )
                    }
                  //   else {

                    //if (uiState.error != null) {
                        /*  zedMoviesCenteredError(
                              errorMessage = uiState.error.asUserMessage(),
                              onRetry = onRetry,
                              shouldShowOfflineMode = uiState.isOfflineModeAvailable,
                              onOfflineModeClick = onOfflineModeClick
                          )*/
                        if(uiState.movies.containsKey(MediaType.Movie.Discover)){
                            Log.i("error1","ui state error msg ${uiState.error?.message} " +
                                    " asUserMessage ${uiState.error?.asUserMessage()} " +
                                    " localizedMessage ${uiState.error?.cause}" +
                                    "--- Dis")
                        }else if(uiState.movies.containsKey(MediaType.Movie.TopRated)){
                            Log.i("error1","ui state error msg ${uiState.error?.message} " +
                                    " asUserMessage ${uiState.error?.asUserMessage()} " +
                                    " localizedMessage ${uiState.error?.cause}" +
                                    "--- top")
                        }
                        else if(uiState.movies.containsKey(MediaType.Movie.NowPlaying)){
                            Log.i("error1","ui state error msg ${uiState.error?.message} " +
                                    " asUserMessage ${uiState.error?.asUserMessage()} " +
                                    " localizedMessage ${uiState.error?.cause}" +
                                    "---- now playing")

                        }else if(uiState.movies.containsKey(MediaType.Movie.Upcoming)){
                            Log.i("error1","ui state error msg ${uiState.error?.message} " +
                                    " asUserMessage ${uiState.error?.asUserMessage()} " +
                                    " localizedMessage ${uiState.error?.cause}" +
                                    "--- upcomig")

                        }else if(uiState.movies.containsKey(MediaType.Movie.Popular)){
                            Log.i("error1","ui state error msg ${uiState.error?.message} " +
                                    " asUserMessage ${uiState.error?.asUserMessage()} " +
                                    " localizedMessage ${uiState.error?.cause}" +
                                    "--- popular")

                        }else if(uiState.movies.containsKey(MediaType.Movie.Trending)){
                            Log.i("error1","ui state error msg ${uiState.error?.message} " +
                                    " asUserMessage ${uiState.error?.asUserMessage()} " +
                                    " localizedMessage ${uiState.error?.cause}" +
                                    "---- trending")
                        }
                   // }
                        SuggestionsContent(
                            movies = uiState.movies,
                            tvShows = uiState.tvShows,
                            onSeeAllClick = onSeeAllClick,
                            onMovieClick = onMovieClick,
                            onTvShowClick = onTvShowClick
                        )
                   // }
                }
            }
        }
    }
}

@OptIn(ExperimentalAnimationApi::class)
@Composable
private fun SearchTextField(
    query: String,
    onQueryChange: (String) -> Unit,
    activeFilterCount: Int,
    onFiltersClick: () -> Unit,
    modifier: Modifier = Modifier,
    focusManager: FocusManager = LocalFocusManager.current
) {
    zedMoviesTextField(
        modifier = modifier
            .padding(
                start = zedMoviesTheme.spacing.extraMedium,
                top = zedMoviesTheme.spacing.small,
                end = zedMoviesTheme.spacing.extraMedium,
                bottom = zedMoviesTheme.spacing.extraMedium
            )
            .fillMaxWidth(),
        value = query,
        onValueChange = onQueryChange,
        placeholderResourceId = R.string.search_placeholder,
        iconResourceId = R.drawable.ic_search,
        trailingIcon = {
            Row(
                modifier = Modifier.padding(end = zedMoviesTheme.spacing.small),
                verticalAlignment = Alignment.CenterVertically
            ) {
                AnimatedVisibility(
                    visible = query.isNotEmpty(),
                    enter = fadeIn() + scaleIn(),
                    exit = scaleOut() + fadeOut()
                ) {
                    zedMoviesIconButton(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = stringResource(id = R.string.clear),
                        onClick = { onQueryChange("") }
                    )
                }
                FiltersButton(activeCount = activeFilterCount, onClick = onFiltersClick)
            }
        },
        keyboardOptions = KeyboardOptions(
            capitalization = KeyboardCapitalization.Words,
            imeAction = ImeAction.Search
        ),
        keyboardActions = KeyboardActions(onSearch = { focusManager.clearFocus() })
    )
}

@Composable
private fun SuggestionsContent(
    movies: Map<MediaType.Movie, List<Movie>>,
    tvShows: Map<MediaType.TvShow, List<TvShow>>,
    onSeeAllClick: (MediaType.Common) -> Unit,
    onMovieClick: (Int) -> Unit,
    onTvShowClick: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(zedMoviesTheme.spacing.extraMedium),
        contentPadding = PaddingValues(bottom = zedMoviesTheme.spacing.extraMedium)
    ) {
        item {
            MoviesAndTvShowsContainer(
                titleResourceId = R.string.discover,
                onSeeAllClick = { onSeeAllClick(MediaType.Common.Discover) },
                movies = movies[MediaType.Movie.Discover].orEmpty(),
                tvShows = tvShows[MediaType.TvShow.Discover].orEmpty(),
                onMovieClick = onMovieClick,
                onTvShowClick = onTvShowClick
            )
        }
        item {
            MoviesAndTvShowsContainer(
                titleResourceId = R.string.trending,
                onSeeAllClick = { onSeeAllClick(MediaType.Common.Trending) },
                movies = movies[MediaType.Movie.Trending].orEmpty(),
                tvShows = tvShows[MediaType.TvShow.Trending].orEmpty(),
                onMovieClick = onMovieClick,
                onTvShowClick = onTvShowClick
            )
        }
    }
}


private const val SEARCH_SETTLE_DELAY_MS = 400L
