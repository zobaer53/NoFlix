package com.zobaer53.zedmovies.ui.designsystem.theme

import androidx.annotation.DrawableRes
import com.zobaer53.zedmovies.R
import com.zobaer53.zedmovies.domain.model.settings.AppearanceSettings

/** The bundled full-screen backgrounds, AppearanceSettings.BACKGROUND_COUNT per mode. */
object AppBackgrounds {
    private val light = listOf(R.drawable.bg_light_1, R.drawable.bg_light_2, R.drawable.bg_light_3)
    private val dark = listOf(R.drawable.bg_dark_1, R.drawable.bg_dark_2, R.drawable.bg_dark_3)

    init {
        check(light.size == AppearanceSettings.BACKGROUND_COUNT && dark.size == light.size)
    }

    @DrawableRes
    fun resource(darkTheme: Boolean, index: Int): Int =
        (if (darkTheme) dark else light).let { it[index.coerceIn(it.indices)] }
}
