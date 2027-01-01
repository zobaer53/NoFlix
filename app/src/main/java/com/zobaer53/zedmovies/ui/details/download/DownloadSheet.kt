package com.zobaer53.zedmovies.ui.details.download

import android.widget.Toast
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.zobaer53.zedmovies.R
import com.zobaer53.zedmovies.domain.model.download.DownloadOption
import com.zobaer53.zedmovies.domain.model.download.DownloadSeason
import com.zobaer53.zedmovies.domain.model.download.DownloadStart
import com.zobaer53.zedmovies.ui.designsystem.component.zedMoviesCircularProgressIndicator
import com.zobaer53.zedmovies.ui.designsystem.component.zedMoviesIcon
import com.zobaer53.zedmovies.ui.designsystem.theme.zedMoviesTheme

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DownloadSheet(
    title: DownloadTitle,
    initialSeason: Int?,
    onDismiss: () -> Unit,
    viewModel: DownloadViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    LaunchedEffect(title) { viewModel.open(title, initialSeason) }
    val close = {
        viewModel.close()
        onDismiss()
    }

    LaunchedEffect(uiState.start) {
        val start = uiState.start ?: return@LaunchedEffect
        val started = start == DownloadStart.Started
        Toast.makeText(
            context,
            if (started) R.string.download_started else R.string.download_failed_start,
            Toast.LENGTH_SHORT
        ).show()
        viewModel.startHandled()
        if (started) close()
    }

    ModalBottomSheet(
        onDismissRequest = close,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = zedMoviesTheme.colors.primary,
        contentColor = zedMoviesTheme.colors.textPrimary
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(horizontal = zedMoviesTheme.spacing.extraMedium)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(zedMoviesTheme.spacing.small)
                ) {
                    Text(
                        text = stringResource(id = R.string.download),
                        style = zedMoviesTheme.typography.semiBold.h3
                    )
                    BetaBadge()
                }
                Text(
                    text = title.title,
                    style = zedMoviesTheme.typography.regular.h6,
                    color = zedMoviesTheme.colors.textSecondary
                )
                // Most links the download source lists don't work yet: say so up front.
                Text(
                    text = stringResource(id = R.string.download_beta_note),
                    style = zedMoviesTheme.typography.regular.h6,
                    color = zedMoviesTheme.colors.textSecondary,
                    modifier = Modifier.padding(top = zedMoviesTheme.spacing.small)
                )
            }
            Spacer(modifier = Modifier.height(zedMoviesTheme.spacing.small))

            val season = uiState.selectedSeason
            val episode = uiState.episode
            if (season != null && episode != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = zedMoviesTheme.spacing.extraMedium),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        modifier = Modifier.weight(1f),
                        text = stringResource(id = R.string.download_episode_label, season, episode),
                        style = zedMoviesTheme.typography.semiBold.h5
                    )
                    AccentTextButton(
                        textResourceId = R.string.download_change_episode,
                        onClick = viewModel::changeEpisode
                    )
                }
            }

            when (val links = uiState.links) {
                DownloadLinksState.Loading -> Loading(
                    isCheckingLinks = !title.isTvShow || episode != null
                )

                DownloadLinksState.ChooseEpisode -> EpisodePicker(
                    seasons = uiState.seasons,
                    selectedSeason = season,
                    onSeasonClick = viewModel::selectSeason,
                    onEpisodeClick = viewModel::selectEpisode
                )

                is DownloadLinksState.Options -> Options(
                    options = links.options,
                    startingUrl = uiState.startingUrl,
                    onClick = viewModel::download
                )

                DownloadLinksState.Unavailable -> Unavailable(onRetry = viewModel::retry)
            }
        }
    }
}

@Composable
private fun Loading(isCheckingLinks: Boolean) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(zedMoviesTheme.spacing.extraMedium),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(zedMoviesTheme.spacing.small)
    ) {
        zedMoviesCircularProgressIndicator(modifier = Modifier.size(ProgressSize))
        Text(
            text = stringResource(
                id = if (isCheckingLinks) {
                    R.string.download_checking
                } else {
                    R.string.download_loading_episodes
                }
            ),
            style = zedMoviesTheme.typography.regular.h6,
            color = zedMoviesTheme.colors.textSecondary
        )
    }
}

@Composable
private fun Unavailable(onRetry: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(zedMoviesTheme.spacing.extraMedium),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = stringResource(id = R.string.download_none),
            style = zedMoviesTheme.typography.medium.h5,
            textAlign = TextAlign.Center
        )
        AccentTextButton(textResourceId = R.string.download_retry, onClick = onRetry)
    }
}

@Composable
private fun AccentTextButton(textResourceId: Int, onClick: () -> Unit) {
    TextButton(onClick = onClick) {
        Text(
            text = stringResource(id = textResourceId),
            style = zedMoviesTheme.typography.medium.h5,
            color = zedMoviesTheme.colors.accent
        )
    }
}

@Composable
private fun EpisodePicker(
    seasons: List<DownloadSeason>,
    selectedSeason: Int?,
    onSeasonClick: (Int) -> Unit,
    onEpisodeClick: (Int) -> Unit
) {
    val selected = seasons.firstOrNull { it.number == selectedSeason } ?: return
    val seasonsState = rememberLazyListState(
        initialFirstVisibleItemIndex = seasons.indexOf(selected)
    )
    Column {
        LazyRow(
            state = seasonsState,
            contentPadding = PaddingValues(
                horizontal = zedMoviesTheme.spacing.extraMedium
            ),
            horizontalArrangement = Arrangement.spacedBy(zedMoviesTheme.spacing.small)
        ) {
            items(seasons, key = { it.number }) { season ->
                FilterChip(
                    selected = season.number == selected.number,
                    onClick = { onSeasonClick(season.number) },
                    label = {
                        Text(
                            text = stringResource(id = R.string.download_season, season.number),
                            style = zedMoviesTheme.typography.medium.h6
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        labelColor = zedMoviesTheme.colors.textPrimary,
                        selectedContainerColor = zedMoviesTheme.colors.accent,
                        selectedLabelColor = zedMoviesTheme.colors.primary
                    )
                )
            }
        }
        Text(
            modifier = Modifier.padding(
                horizontal = zedMoviesTheme.spacing.extraMedium,
                vertical = zedMoviesTheme.spacing.extraSmall
            ),
            text = stringResource(id = R.string.download_choose_episode),
            style = zedMoviesTheme.typography.regular.h6,
            color = zedMoviesTheme.colors.textSecondary
        )
        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = EpisodeCellSize),
            contentPadding = PaddingValues(
                horizontal = zedMoviesTheme.spacing.extraMedium,
                vertical = zedMoviesTheme.spacing.small
            ),
            horizontalArrangement = Arrangement.spacedBy(zedMoviesTheme.spacing.small)
        ) {
            items((1..selected.episodeCount).toList()) { episode ->
                TextButton(onClick = { onEpisodeClick(episode) }) {
                    Text(
                        text = episode.toString(),
                        style = zedMoviesTheme.typography.semiBold.h5,
                        color = zedMoviesTheme.colors.textPrimary
                    )
                }
            }
        }
    }
}

@Composable
private fun Options(
    options: List<DownloadOption>,
    startingUrl: String?,
    onClick: (DownloadOption) -> Unit
) {
    LazyColumn {
        items(options, key = { it.url }) { option ->
            HorizontalDivider(color = zedMoviesTheme.colors.primaryVariant)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(enabled = startingUrl == null) { onClick(option) }
                    .padding(
                        horizontal = zedMoviesTheme.spacing.extraMedium,
                        vertical = zedMoviesTheme.spacing.small
                    ),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(zedMoviesTheme.spacing.small)
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    val quality = if (option.quality > 0) {
                        "${option.quality}p"
                    } else {
                        stringResource(id = R.string.download_unknown_quality)
                    }
                    Text(
                        text = listOf(quality, option.size)
                            .filter { it.isNotEmpty() }
                            .joinToString(" · "),
                        style = zedMoviesTheme.typography.semiBold.h5
                    )
                    if (option.tags.isNotEmpty()) {
                        Text(
                            text = option.tags.joinToString(" · "),
                            style = zedMoviesTheme.typography.regular.h6,
                            color = zedMoviesTheme.colors.textSecondary
                        )
                    }
                }
                // Checking a link again can take several seconds: show which one.
                if (option.url == startingUrl) {
                    zedMoviesCircularProgressIndicator(modifier = Modifier.size(OptionIconSize))
                } else {
                    zedMoviesIcon(
                        modifier = Modifier.size(OptionIconSize),
                        iconResourceId = R.drawable.ic_download,
                        contentDescription = null
                    )
                }
            }
        }
    }
}

@Composable
private fun BetaBadge() {
    Text(
        text = stringResource(id = R.string.download_beta),
        style = zedMoviesTheme.typography.semiBold.h6,
        color = zedMoviesTheme.colors.accent,
        modifier = Modifier
            .border(1.dp, zedMoviesTheme.colors.accent, RoundedCornerShape(50))
            .padding(horizontal = 8.dp, vertical = 2.dp)
    )
}

private val ProgressSize = 32.dp
private val EpisodeCellSize = 56.dp
private val OptionIconSize = 20.dp
