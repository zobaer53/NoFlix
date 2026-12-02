package com.zobaer53.zedmovies.data.repository

import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.preferencesOf
import com.zobaer53.zedmovies.domain.model.settings.AppearanceSettings
import com.zobaer53.zedmovies.domain.model.settings.ThemeMode
import org.junit.Assert.assertEquals
import org.junit.Test

class AppearanceSettingsTest {
    @Test
    fun `nothing stored gives the defaults`() {
        assertEquals(AppearanceSettings(), emptyPreferences().toAppearanceSettings())
    }

    @Test
    fun `stored values are read`() {
        val preferences = preferencesOf(
            ThemeModeKey to ThemeMode.DARK.name,
            LightBackgroundKey to 2,
            DarkBackgroundKey to 1
        )
        assertEquals(
            AppearanceSettings(themeMode = ThemeMode.DARK, lightBackground = 2, darkBackground = 1),
            preferences.toAppearanceSettings()
        )
    }

    @Test
    fun `unknown mode and out of range backgrounds fall back to the defaults`() {
        val preferences = preferencesOf(
            ThemeModeKey to "SEPIA",
            LightBackgroundKey to AppearanceSettings.BACKGROUND_COUNT,
            DarkBackgroundKey to -1
        )
        assertEquals(AppearanceSettings(), preferences.toAppearanceSettings())
    }
}
