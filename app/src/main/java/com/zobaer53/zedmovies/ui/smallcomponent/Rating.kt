

package com.zobaer53.zedmovies.ui.smallcomponent

import android.content.Intent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.zobaer53.zedmovies.ui.designsystem.component.zedMoviesIcon
import com.zobaer53.zedmovies.ui.designsystem.theme.zedMoviesTheme
import com.zobaer53.zedmovies.ui.webview.WebViewActivity
import com.zobaer53.zedmovies.R

@Composable
fun RatingItem(
    type:String,
    title: String,
    releaseDate: String,
    rating: Double,
    modifier: Modifier = Modifier,
    tmdbId: Int = 0,
    playLabel: String? = null
) {
    val context = LocalContext.current
    // Rating 0 turns this into the Play button: the details screen's main action. Feed cards of
    // unrated titles look the same but have no id to play.
    val shape = zedMoviesTheme.shapes.small
    // Not Card(onClick): that enforces a 48dp touch target and would sit taller than the chips
    // next to it.
    val playModifier = if (rating == 0.0 && tmdbId > 0) {
        Modifier
            .clip(shape)
            .clickable(role = Role.Button) {
                val intent = Intent(context, WebViewActivity::class.java).apply {
                    putExtra("movieName", title)
                    putExtra("movieYear", releaseDate)
                    putExtra("type", type)
                    putExtra("tmdbId", tmdbId)
                }
                context.startActivity(intent)
            }
    } else {
        Modifier
    }
    Card(
        modifier = modifier.then(playModifier),
        shape = shape,
        colors = if (rating == 0.0) {
            CardDefaults.cardColors(
                containerColor = zedMoviesTheme.colors.accent,
                contentColor = zedMoviesTheme.colors.primary
            )
        } else {
            CardDefaults.cardColors(
                containerColor = zedMoviesTheme.colors.mediaScrim,
                contentColor = zedMoviesTheme.colors.secondaryVariant
            )
        }
    ) {
        Row(
            modifier = Modifier.padding(
                horizontal = zedMoviesTheme.spacing.small,
                vertical = zedMoviesTheme.spacing.extraSmall
            )
        ) {
            if(rating == 0.0){
                zedMoviesIcon(
                    modifier = Modifier.size(RatingIconSize),
                    iconResourceId = R.drawable.ic_play,
                    // The label next to it names the button.
                    contentDescription = null
                )
                Spacer(modifier = Modifier.width(zedMoviesTheme.spacing.extraSmall))
                Text(
                    text = playLabel ?: stringResource(id = R.string.play),
                    style = zedMoviesTheme.typography.semiBold.h6
                )

            }else{
                zedMoviesIcon(
                    modifier = Modifier.size(RatingIconSize),
                    iconResourceId = R.drawable.ic_star,
                    contentDescription = stringResource(id = R.string.rating)
                )
                Spacer(modifier = Modifier.width(zedMoviesTheme.spacing.extraSmall))
                Text(
                    text = if (rating == RatingNotRatedValue) {
                        stringResource(id = R.string.not_rated)
                    } else {
                        rating.toString()
                    },
                    style = zedMoviesTheme.typography.semiBold.h6
                )
            }

        }
    }
}

private val RatingIconSize = 16.dp
private const val RatingNotRatedValue = 0.0
