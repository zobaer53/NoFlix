package com.zobaer53.zedmovies.data.repository

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.zobaer53.zedmovies.domain.model.settings.AppearanceSettings
import com.zobaer53.zedmovies.domain.model.settings.ThemeMode
import com.zobaer53.zedmovies.domain.repository.AppearanceRepository
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/** Keeps the appearance settings in the app's preferences DataStore. */
@Singleton
class AppearanceRepositoryImpl @Inject constructor(
    private val dataStore: DataStore<Preferences>
) : AppearanceRepository {

    override val settings: Flow<AppearanceSettings> = dataStore.data
        // An unreadable file must not keep the UI from starting: fall back to the defaults.
        .catch { error -> if (error is IOException) emit(emptyPreferences()) else throw error }
        .map { it.toAppearanceSettings() }
        .distinctUntilChanged()

    override suspend fun setThemeMode(mode: ThemeMode) {
        dataStore.edit { it[ThemeModeKey] = mode.name }
    }

    override suspend fun setLightBackground(index: Int) {
        dataStore.edit { it[LightBackgroundKey] = index.coerceToBackgroundIndex() }
    }

    override suspend fun setDarkBackground(index: Int) {
        dataStore.edit { it[DarkBackgroundKey] = index.coerceToBackgroundIndex() }
    }
}

/** Reads the settings, replacing unknown or out-of-range stored values with the defaults. */
internal fun Preferences.toAppearanceSettings(): AppearanceSettings {
    val defaults = AppearanceSettings()
    return AppearanceSettings(
        themeMode = this[ThemeModeKey]
            ?.let { name -> ThemeMode.entries.firstOrNull { it.name == name } }
            ?: defaults.themeMode,
        lightBackground = this[LightBackgroundKey]?.takeIf { it.isBackgroundIndex() }
            ?: defaults.lightBackground,
        darkBackground = this[DarkBackgroundKey]?.takeIf { it.isBackgroundIndex() }
            ?: defaults.darkBackground
    )
}

private fun Int.isBackgroundIndex() = this in 0 until AppearanceSettings.BACKGROUND_COUNT

private fun Int.coerceToBackgroundIndex() =
    coerceIn(0, AppearanceSettings.BACKGROUND_COUNT - 1)

internal val ThemeModeKey = stringPreferencesKey("theme_mode")
internal val LightBackgroundKey = intPreferencesKey("light_background")
internal val DarkBackgroundKey = intPreferencesKey("dark_background")
