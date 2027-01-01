package com.zobaer53.zedmovies.ui.webview

import android.media.AudioManager
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.zobaer53.zedmovies.domain.model.settings.StreamServer
import dagger.hilt.android.AndroidEntryPoint
import io.github.edsuns.adfilter.AdFilter


@AndroidEntryPoint
class WebViewActivity : ComponentActivity()  {
        private val viewModel: PlaybackViewModel by viewModels()

        override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val tmdbId = intent.getIntExtra("tmdbId", 0)
        if (tmdbId <= 0) {
            finish()
            return
        }

        // The player's volume buttons and the hardware keys change media volume, even while
        // nothing is playing yet.
        volumeControlStream = AudioManager.STREAM_MUSIC

        // Draw edge to edge (including the camera cutout) with system bars hidden.
        WindowCompat.setDecorFitsSystemWindows(window, false)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            window.attributes.layoutInDisplayCutoutMode =
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        }
        WindowInsetsControllerCompat(window, window.decorView).apply {
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
        val filter = AdFilter.create(this)
        val type = intent.getStringExtra("type") ?: ""
        val requestedServer = intent.getStringExtra(EXTRA_SERVER)
            ?.let { name -> StreamServer.entries.firstOrNull { it.name == name } }
        setContent {
            Surface(
                modifier = Modifier.fillMaxSize(),
                color = MaterialTheme.colorScheme.background
            ) {
                // The requested server, else the saved one. Switching it in the player only
                // lasts for this playback: the setting isn't changed.
                var chosen by rememberSaveable { mutableStateOf(requestedServer) }
                val server by produceState<StreamServer?>(initialValue = null, chosen) {
                    value = availableStreamServer(chosen ?: viewModel.getSavedServer())
                }
                server?.let { playing ->
                    key(playing) {
                        // A TV show the user has watched opens at its last watched episode.
                        val streamUrl by produceState<String?>(initialValue = null) {
                            val resume = if (type.trim().lowercase() == "tv") {
                                viewModel.getLastWatchedEpisode(tmdbId)
                            } else {
                                null
                            }
                            value = playing.buildUrl(tmdbId, type, resume)
                        }
                        streamUrl?.let { url ->
                            VideoWebView(
                                url = url,
                                tmdbId = tmdbId,
                                lifecycleOwner = this,
                                server = playing,
                                onSwitchServer = if (isAltStreamConfigured) {
                                    { chosen = playing.other }
                                } else {
                                    null
                                },
                                onEpisodeOpened = viewModel::onEpisodeOpened,
                                onWatchProgress = viewModel::onSiteWatchProgress
                            )
                        }
                    }
                }
            }
        }
    }
}


/** Optional extra: the [StreamServer] name to play from, overriding the saved setting. */
private const val EXTRA_SERVER = "server"
