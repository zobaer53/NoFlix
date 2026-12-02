package com.zobaer53.zedmovies.ui.smallcomponent.mapper

import androidx.appcompat.app.AppCompatDelegate
import com.zobaer53.zedmovies.data.model.ReleaseDate
import kotlinx.datetime.LocalDate
import kotlinx.datetime.toJavaLocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

internal fun LocalDate.asReleaseDate() = ReleaseDate(
    fullDate = toJavaLocalDate().format(fullDateFormatter(appLocale())),
    year = year.toString()
)

/** The language picked in Settings, or the phone's language for the system default. */
private fun appLocale(): Locale {
    val appLocales = AppCompatDelegate.getApplicationLocales()
    return if (appLocales.isEmpty) Locale.getDefault() else appLocales[0] ?: Locale.getDefault()
}

/** English keeps its "5 December, 2026"; other languages get their own long date ("5 décembre 2026", "2026年12月5日"). */
private fun fullDateFormatter(locale: Locale): DateTimeFormatter =
    if (locale.language == Locale.ENGLISH.language) {
        DateTimeFormatter.ofPattern(FullDatePattern, locale)
    } else {
        DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG).withLocale(locale)
    }

private const val FullDatePattern = "d MMMM, yyyy"
