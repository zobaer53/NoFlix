package com.zobaer53.zedmovies.domain.model.settings

/** Which theme the app uses: the system's, or always light/dark. */
enum class ThemeMode { SYSTEM, LIGHT, DARK }

/**
 * The user's appearance choices. [lightBackground] and [darkBackground] are indexes into the
 * bundled backgrounds of each mode (0 until [BACKGROUND_COUNT]). Defaults: "Aurora" (light 1)
 * and "Projector" (dark 2).
 */
data class AppearanceSettings(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val lightBackground: Int = 0,
    val darkBackground: Int = 1
) {
    companion object {
        const val BACKGROUND_COUNT = 3
    }
}
