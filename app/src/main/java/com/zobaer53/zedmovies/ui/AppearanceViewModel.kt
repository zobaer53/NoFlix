package com.zobaer53.zedmovies.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.zobaer53.zedmovies.domain.model.settings.AppearanceSettings
import com.zobaer53.zedmovies.domain.model.settings.ThemeMode
import com.zobaer53.zedmovies.domain.repository.AppearanceRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn

/** The appearance settings for the app shell ([zedMoviesApp]): theme mode and backgrounds. */
@HiltViewModel
class AppearanceViewModel @Inject constructor(
    repository: AppearanceRepository
) : ViewModel() {
    /** Null until the stored settings have been read (a few milliseconds after start). */
    val settings: StateFlow<AppearanceSettings?> = repository.settings
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)
}

/** Whether this mode means the dark theme right now; SYSTEM follows the device setting. */
@Composable
fun ThemeMode.isDarkTheme(): Boolean = when (this) {
    ThemeMode.SYSTEM -> isSystemInDarkTheme()
    ThemeMode.LIGHT -> false
    ThemeMode.DARK -> true
}

/** The background index the user chose for the given mode. */
fun AppearanceSettings.backgroundIndex(darkTheme: Boolean): Int =
    if (darkTheme) darkBackground else lightBackground
