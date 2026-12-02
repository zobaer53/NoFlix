package com.zobaer53.zedmovies.domain.repository

import com.zobaer53.zedmovies.domain.model.settings.AppearanceSettings
import com.zobaer53.zedmovies.domain.model.settings.ThemeMode
import kotlinx.coroutines.flow.Flow

interface AppearanceRepository {
    val settings: Flow<AppearanceSettings>

    suspend fun setThemeMode(mode: ThemeMode)

    /** [index] in 0 until AppearanceSettings.BACKGROUND_COUNT. */
    suspend fun setLightBackground(index: Int)

    suspend fun setDarkBackground(index: Int)
}
