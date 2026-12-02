package com.zobaer53.zedmovies

import android.content.Context
import android.content.res.Resources
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.content.edit
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.lifecycleScope
import com.zobaer53.zedmovies.domain.repository.AppearanceRepository
import com.zobaer53.zedmovies.ui.AppearanceViewModel
import com.zobaer53.zedmovies.domain.repository.ContentLanguageRepository
import com.zobaer53.zedmovies.ui.settings.asNightMode
import com.zobaer53.zedmovies.ui.settings.tmdbContentLanguage
import com.zobaer53.zedmovies.ui.zedMoviesApp
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import javax.inject.Inject

// AppCompatActivity (not ComponentActivity) for the per-app language and night mode that
// AppCompatDelegate applies below API 33.
@AndroidEntryPoint
class zedMoviesActivity : AppCompatActivity() {
    @Inject
    lateinit var appearanceRepository: AppearanceRepository

    @Inject
    lateinit var contentLanguageRepository: ContentLanguageRepository

    // Same instance as zedMoviesApp's hiltViewModel(): keeps the splash up until the theme and
    // background are known, so a forced light/dark choice never flashes the other one first.
    private val appearanceViewModel: AppearanceViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen().setKeepOnScreenCondition { appearanceViewModel.settings.value == null }
        // Before super.onCreate, so a light/dark choice applies without recreating the activity.
        // AppCompat doesn't persist it and the repository isn't injected yet: use the last value.
        AppCompatDelegate.setDefaultNightMode(
            nightModePreferences.getInt(NIGHT_MODE_KEY, AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM)
        )
        super.onCreate(savedInstanceState)

        // No scrim behind 3-button navigation (API < 35): the app's background shows through,
        // as before edge-to-edge. Icon colors are set by SystemBarsAppearance.
        enableEdgeToEdge(
            navigationBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT)
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            window.isNavigationBarContrastEnforced = false
        }

        followThemeMode()
        syncContentLanguage()

        setContent {
            zedMoviesApp()
        }
    }

    /** Applies the chosen theme at the platform level (dialogs, splash, system UI). */
    private fun followThemeMode() = lifecycleScope.launch {
        appearanceRepository.settings
            .map { it.themeMode.asNightMode() }
            .distinctUntilChanged()
            .collect { nightMode ->
                nightModePreferences.edit { putInt(NIGHT_MODE_KEY, nightMode) }
                // No-op when unchanged; otherwise AppCompat recreates the activity.
                AppCompatDelegate.setDefaultNightMode(nightMode)
            }
    }

    /**
     * Requests TMDB titles and overviews in the app language after it changes, from Settings
     * (which recreates the activity) or from the system's per-app language settings.
     */
    private fun syncContentLanguage() = lifecycleScope.launch {
        val languageTags = AppCompatDelegate.getApplicationLocales().toLanguageTags()
        val systemLocale = Resources.getSystem().configuration.locales[0]
        contentLanguageRepository.syncWithAppLanguage(
            appLanguageTags = languageTags,
            contentLanguage = tmdbContentLanguage(languageTags, systemLocale)
        )
    }

    private val nightModePreferences
        get() = getSharedPreferences(NIGHT_MODE_PREFERENCES, Context.MODE_PRIVATE)

    private companion object {
        const val NIGHT_MODE_PREFERENCES = "night_mode"
        const val NIGHT_MODE_KEY = "night_mode"
    }
}
