package com.zobaer53.zedmovies.ui.settings.navigation

import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.zobaer53.zedmovies.navigation.zedMoviesNavigationDestination
import com.zobaer53.zedmovies.ui.settings.SettingsRoute

object SettingsDestination : zedMoviesNavigationDestination {
    override val route = "settings_route"
    override val destination = "settings_destination"
}

fun NavGraphBuilder.settingsGraph(
    onShowMessage: (String) -> Unit
) = composable(route = SettingsDestination.route) {
    SettingsRoute(onShowMessage = onShowMessage)
}
