

package com.zobaer53.zedmovies.ui.details.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsBottomHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.zobaer53.zedmovies.ui.designsystem.component.ZedMoviesCardNetworkImage
import com.zobaer53.zedmovies.ui.designsystem.component.zedMoviesImagePlaceholder
import com.zobaer53.zedmovies.ui.designsystem.component.ZedMoviesNetworkImage
import com.zobaer53.zedmovies.ui.designsystem.component.zedMoviesOverlay
import com.zobaer53.zedmovies.ui.designsystem.component.zedMoviesPlaceholder
import com.zobaer53.zedmovies.ui.designsystem.theme.zedMoviesTheme
import com.zobaer53.zedmovies.data.model.Credits
import com.zobaer53.zedmovies.data.model.ReleaseDate
import com.zobaer53.zedmovies.ui.details.download.DownloadItem
import com.zobaer53.zedmovies.ui.details.download.DownloadTitle
import com.zobaer53.zedmovies.ui.details.download.isDownloadConfigured
import com.zobaer53.zedmovies.ui.smallcomponent.RatingItem
import com.zobaer53.zedmovies.R

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Suppress("LongParameterList")
@Composable
internal fun DetailsItem(
    id: Int,
    type:String,
    title: String,
    overview: String,
    posterPath: String?,
    releaseDate: ReleaseDate,
    runtime: String,
    genres: List<String>,
    voteAverage: Double,
    credits: Credits,
    trailerKey: String?,
    isWishlisted: Boolean,
    onBackButtonClick: () -> Unit,
    onWishlistButtonClick: () -> Unit,
    modifier: Modifier = Modifier,
    playLabel: String? = null,
    playCaption: String? = null,
    downloadSeason: Int? = null,
    windowInsets: WindowInsets = WindowInsets.safeDrawing.only(
        WindowInsetsSides.Horizontal + WindowInsetsSides.Top
    ),
    isPlaceholder: Boolean = false
) {
    Box(modifier = modifier) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(BackdropHeight)
                .fadeOutBottom()
        ) {
            if (isPlaceholder) {
                Box(
                    modifier = Modifier
                        .background(color = zedMoviesTheme.colors.primaryVariant)
                        .fillMaxSize()
                )
            } else {
                ZedMoviesNetworkImage(
                    modifier = Modifier.fillMaxSize(),
                    model = posterPath,
                    contentDescription = title
                )
            }
            val scrim = zedMoviesTheme.colors.primary
            zedMoviesOverlay(
                color = scrim,
                alpha = BackdropAlpha,
                // Stronger under the status bar and top bar, so their icons and the title (in the
                // theme's colors) read on any poster; solid towards the bottom for the text there.
                brush = Brush.verticalGradient(
                    0f to scrim.copy(alpha = BackdropTopScrimAlpha),
                    BackdropTopScrimEnd to scrim.copy(alpha = BackdropAlpha),
                    1f to scrim
                )
            )
        }

        Scaffold(
            topBar = {
                if (isPlaceholder) {
                    TopAppBarPlaceholder(
                        isWishlisted = isWishlisted,
                        onBackButtonClick = onBackButtonClick,
                        onWishlistButtonClick = onWishlistButtonClick
                    )
                } else {
                    TopAppBar(
                        title = title,
                        isWishlisted = isWishlisted,
                        onBackButtonClick = onBackButtonClick,
                        onWishlistButtonClick = onWishlistButtonClick,
                        windowInsets = windowInsets
                    )
                }
            },
            containerColor = Color.Transparent,
            contentWindowInsets = windowInsets
        ) { innerPadding ->
            LazyColumn(
                modifier = Modifier
                    .padding(innerPadding)
                    .consumeWindowInsets(innerPadding)
                    .fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(zedMoviesTheme.spacing.extraMedium)
            ) {
                item {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(zedMoviesTheme.spacing.extraMedium)
                    ) {
                        if (isPlaceholder) {
                            zedMoviesImagePlaceholder(
                                modifier = Modifier
                                    .size(width = PosterWidth, height = PosterHeight)
                                    .clip(zedMoviesTheme.shapes.smallMedium)
                            )
                        } else {
                            ZedMoviesCardNetworkImage(
                                modifier = Modifier.size(
                                    width = PosterWidth,
                                    height = PosterHeight
                                ),
                                model = posterPath,
                                contentDescription = title,
                                shape = zedMoviesTheme.shapes.smallMedium
                            )
                        }
                        Column(
                            modifier = Modifier.padding(horizontal = zedMoviesTheme.spacing.largest),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            if (isPlaceholder) {
                                IconAndTextPlaceholder(iconResourceId = R.drawable.ic_calendar)
                                IconAndTextPlaceholder(iconResourceId = R.drawable.ic_clock)
                                IconAndTextPlaceholder(iconResourceId = R.drawable.ic_film)
                            } else {
                                IconAndText(
                                    iconResourceId = R.drawable.ic_calendar,
                                    text = releaseDate.year.ifEmpty { stringResource(id = R.string.no_release_date) }
                                )
                                IconAndText(iconResourceId = R.drawable.ic_clock, text = runtime)
                                IconAndText(
                                    iconResourceId = R.drawable.ic_film,
                                    text = genres.joinToString(separator = stringResource(id = R.string.list_separator))
                                        .ifEmpty { stringResource(id = R.string.no_genre) }
                                )
                            }
                        }
                        if (isPlaceholder) {
                            RatingItem("",
                                title,
                                releaseDate.year,
                                modifier = Modifier.zedMoviesPlaceholder(
                                    color = zedMoviesTheme.colors.secondaryVariant
                                ),
                                rating = PlaceholderRating
                            )
                        } else {
                            // Wraps on narrow screens, where three chips don't fit in a row.
                            FlowRow(
                                modifier = Modifier.padding(horizontal = zedMoviesTheme.spacing.small),
                                horizontalArrangement = Arrangement.spacedBy(
                                    zedMoviesTheme.spacing.small,
                                    Alignment.CenterHorizontally
                                ),
                                verticalArrangement = Arrangement.spacedBy(zedMoviesTheme.spacing.small)
                            ) {
                                RatingItem(
                                    type,
                                    title,
                                    releaseDate.year,
                                    rating = voteAverage,
                                    tmdbId = id,
                                    playLabel = playLabel
                                )
                                if (trailerKey != null) TrailerItem(trailerKey = trailerKey)
                                if (isDownloadConfigured && id > 0) {
                                    DownloadItem(
                                        title = DownloadTitle(
                                            tmdbId = id,
                                            isTvShow = type == "tv",
                                            title = title,
                                            year = releaseDate.year
                                        ),
                                        initialSeason = downloadSeason
                                    )
                                }
                            }
                            if (playCaption != null) {
                                Text(
                                    text = playCaption,
                                    style = zedMoviesTheme.typography.medium.h6,
                                    color = zedMoviesTheme.colors.textSecondary
                                )
                            }
                        }
                    }
                }
                item {
                    if (isPlaceholder) OverviewPlaceholder() else Overview(overview = overview)
                }
                item {
                    if (isPlaceholder) CastAndCrewPlaceholder() else CastAndCrew(credits = credits)
                }
                item {
                    Spacer(modifier = Modifier.windowInsetsBottomHeight(WindowInsets.safeDrawing))
                }
            }
        }
    }
}

@Composable
internal fun DetailsItemPlaceholder(
    onBackButtonClick: () -> Unit,
    onWishlistButtonClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    DetailsItem(
        modifier = modifier,
        id = 0,
        type = "",
        title = PlaceholderText,
        overview = PlaceholderText,
        posterPath = null,
        releaseDate = ReleaseDate(),
        runtime = PlaceholderText,
        genres = emptyList(),
        voteAverage = 0.0,
        credits = Credits(cast = emptyList(), crew = emptyList()),
        trailerKey = null,
        isWishlisted = false,
        onBackButtonClick = onBackButtonClick,
        onWishlistButtonClick = onWishlistButtonClick,
        isPlaceholder = true
    )
}

private val BackdropHeight = 552.dp
private val PosterWidth = 205.dp
private val PosterHeight = 287.dp
private const val BackdropAlpha = 0.2f
private const val BackdropTopScrimAlpha = 0.6f
/** Fraction of the backdrop's height (552 dp) the top scrim covers: status bar and top bar. */
private const val BackdropTopScrimEnd = 0.2f
/** From here down the backdrop fades out into the app background. */
private const val BackdropFadeStart = 0.6f

private const val PlaceholderText = ""
private const val PlaceholderRating = 0.0

/** Fades the content out towards the bottom, so the backdrop blends into the app background. */
private fun Modifier.fadeOutBottom() = this
    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
    .drawWithContent {
        drawContent()
        drawRect(
            brush = Brush.verticalGradient(
                0f to Color.Black,
                BackdropFadeStart to Color.Black,
                1f to Color.Transparent
            ),
            blendMode = BlendMode.DstIn
        )
    }
