package com.zobaer53.zedmovies.ui.settings

import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import com.zobaer53.zedmovies.domain.model.settings.ThemeMode

/**
 * Whether the app is currently drawn dark for [themeMode]. Settings uses it to show the
 * backgrounds of the current mode.
 *
 * Swap for the app-wide resolved-dark CompositionLocal once the theme provides one.
 */
@Composable
fun isAppInDarkTheme(themeMode: ThemeMode): Boolean = when (themeMode) {
    ThemeMode.SYSTEM -> isSystemInDarkTheme()
    ThemeMode.LIGHT -> false
    ThemeMode.DARK -> true
}

/** The platform night mode for [ThemeMode], so dialogs, splash and system UI agree with Compose. */
@AppCompatDelegate.NightMode
fun ThemeMode.asNightMode(): Int = when (this) {
    ThemeMode.SYSTEM -> AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM
    ThemeMode.LIGHT -> AppCompatDelegate.MODE_NIGHT_NO
    ThemeMode.DARK -> AppCompatDelegate.MODE_NIGHT_YES
}
