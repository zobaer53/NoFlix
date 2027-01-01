package com.zobaer53.zedmovies.ui.settings

import androidx.annotation.StringRes
import com.zobaer53.zedmovies.R
import java.util.Locale

/**
 * The languages the app can be switched to (Settings > Language), each with the TMDB language
 * its titles and overviews are then requested in. [tag] is null for the system default.
 * Keep in step with the res/values-<locale> folders (they make the generated locale config).
 */
enum class AppLanguage(
    val tag: String?,
    @StringRes val nameResourceId: Int,
    val tmdbLanguage: String?
) {
    System(tag = null, nameResourceId = R.string.settings_language_system, tmdbLanguage = null),
    English(tag = "en", nameResourceId = R.string.language_native_english, tmdbLanguage = "en-US"),
    ChineseSimplified(
        tag = "zh-CN",
        nameResourceId = R.string.language_native_chinese_simplified,
        tmdbLanguage = "zh-CN"
    ),
    Hindi(tag = "hi", nameResourceId = R.string.language_native_hindi, tmdbLanguage = "hi-IN"),
    Spanish(tag = "es", nameResourceId = R.string.language_native_spanish, tmdbLanguage = "es-ES"),
    French(tag = "fr", nameResourceId = R.string.language_native_french, tmdbLanguage = "fr-FR"),
    Indonesian(
        tag = "id",
        nameResourceId = R.string.language_native_indonesian,
        tmdbLanguage = "id-ID"
    );

    companion object {
        /** [languageTags]: AppCompatDelegate.getApplicationLocales().toLanguageTags(). */
        fun fromLanguageTags(languageTags: String): AppLanguage {
            val first = languageTags.substringBefore(',').trim()
            if (first.isEmpty()) return System
            val language = Locale.forLanguageTag(first).language
            return entries.firstOrNull { option ->
                option.tag != null && Locale.forLanguageTag(option.tag).language == language
            } ?: System
        }
    }
}

/**
 * The TMDB content language for the app language [languageTags] ("" = system default). With the
 * system default it's [systemLocale]'s bare language code, which is what the app has always
 * defaulted to.
 */
fun tmdbContentLanguage(languageTags: String, systemLocale: Locale): String =
    AppLanguage.fromLanguageTags(languageTags).tmdbLanguage
        ?: systemLocale.tmdbLanguageCode().ifEmpty { AppLanguage.English.tmdbLanguage!! }

/** [Locale.getLanguage] can report Indonesian by its old code "in", which TMDB doesn't know. */
fun Locale.tmdbLanguageCode(): String = if (language == "in") "id" else language
