
package com.zobaer53.zedmovies.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.zobaer53.zedmovies.ui.designsystem.component.zedMoviesAppBackground
import com.zobaer53.zedmovies.ui.designsystem.theme.AppBackgrounds
import com.zobaer53.zedmovies.ui.designsystem.component.zedMoviesSnackbarHost
import com.zobaer53.zedmovies.ui.designsystem.component.LocalSnackbarHostState
import com.zobaer53.zedmovies.ui.designsystem.theme.zedMoviesTheme
import com.zobaer53.zedmovies.navigation.ZedMoviesNavHost
import com.zobaer53.zedmovies.domain.model.update.needsAttention
import com.zobaer53.zedmovies.ui.component.zedMoviesBottomBar
import com.zobaer53.zedmovies.ui.crash.CrashPrompt

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Suppress("ModifierMissing")
@Composable
fun zedMoviesApp(
    appState: zedMoviesAppState = rememberzedMoviesAppState(),
    appearanceViewModel: AppearanceViewModel = hiltViewModel(),
    appUpdateViewModel: AppUpdateViewModel = hiltViewModel()
) {
    // Waits the few milliseconds it takes to read the stored settings, so a forced light or dark
    // theme doesn't first flash the system's.
    val appearance by appearanceViewModel.settings.collectAsStateWithLifecycle()
    val settings = appearance ?: return
    val darkTheme = settings.themeMode.isDarkTheme()
    // The checker runs from this ViewModel's init; the tab badge follows its state.
    val updateState by appUpdateViewModel.state.collectAsStateWithLifecycle()

    zedMoviesTheme(darkTheme = darkTheme) {
        // The bars are transparent over the app background and its primary-colored veil (and,
        // on the details screen, over its backdrop's primary-colored top scrim), so their icons
        // follow the theme's primary color.
        val systemBarsColor = zedMoviesTheme.colors.primary
        LaunchedEffect(systemBarsColor) { appState.setSystemBarsColor(systemBarsColor) }

        CrashPrompt()

        CompositionLocalProvider(
            LocalSnackbarHostState provides appState.snackbarHostState
        ) {
            // Edge to edge behind every screen and the system bars; screens keep their own
            // backgrounds transparent so it shows through.
            Box(modifier = Modifier.fillMaxSize()) {
                zedMoviesAppBackground(
                    resource = AppBackgrounds.resource(darkTheme, settings.backgroundIndex(darkTheme))
                )
                Scaffold(
                    containerColor = Color.Transparent,
                    contentColor = zedMoviesTheme.colors.textPrimary,
                    bottomBar = {
                        AnimatedVisibility(
                            visible = appState.shouldShowBottomBar,
                            enter = BottomBarEnterTransition,
                            exit = BottomBarExitTransition
                        ) {
                            zedMoviesBottomBar(
                                destinations = appState.topLevelDestinations,
                                currentDestination = appState.currentTopLevelDestination,
                                onNavigateToDestination = appState::navigate,
                                showUpdateBadge = updateState.needsAttention
                            )
                        }
                    },
                    snackbarHost = {
                        zedMoviesSnackbarHost(
                            modifier = Modifier.windowInsetsPadding(
                                if (appState.shouldShowBottomBar) {
                                    WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)
                                } else {
                                    WindowInsets.safeDrawing
                                }
                            ),
                            snackbarHostState = appState.snackbarHostState
                        )
                    },
                    contentWindowInsets = WindowInsets(
                        left = 0.dp,
                        top = 0.dp,
                        right = 0.dp,
                        bottom = 0.dp
                    )
                ) { innerPadding ->
                    ZedMoviesNavHost(
                        modifier = Modifier
                            .padding(paddingValues = innerPadding)
                            .consumeWindowInsets(paddingValues = innerPadding),
                        navController = appState.navController,
                        startDestination = appState.startDestination,
                        onNavigateToDestination = appState::navigate,
                        onBackClick = appState::onBackClick,
                        onShowMessage = { message -> appState.showMessage(message) },
                        // The details backdrop has a primary-colored scrim under the status bar and
                        // the app background below it, so the theme's icons suit it too.
                        onSetSystemBarsColorTransparent = { appState.setSystemBarsColor(systemBarsColor) },
                        onResetSystemBarsColor = { appState.setSystemBarsColor(systemBarsColor) }
                    )
                }
            }
        }
    }
}

private val BottomBarEnterTransition = fadeIn() + expandVertically(expandFrom = Alignment.Top)
private val BottomBarExitTransition = shrinkVertically(shrinkTowards = Alignment.Top) + fadeOut()
