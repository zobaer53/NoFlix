package com.zobaer53.zedmovies.ui.settings

import androidx.appcompat.app.AppCompatDelegate
import com.zobaer53.zedmovies.domain.model.settings.ThemeMode

/** The platform night mode for [ThemeMode], so dialogs, splash and system UI agree with Compose. */
@AppCompatDelegate.NightMode
fun ThemeMode.asNightMode(): Int = when (this) {
    ThemeMode.SYSTEM -> AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM
    ThemeMode.LIGHT -> AppCompatDelegate.MODE_NIGHT_NO
    ThemeMode.DARK -> AppCompatDelegate.MODE_NIGHT_YES
}
