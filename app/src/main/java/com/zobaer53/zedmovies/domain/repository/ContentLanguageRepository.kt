package com.zobaer53.zedmovies.domain.repository

/** The language TMDB titles and overviews are requested in, kept in step with the app language. */
interface ContentLanguageRepository {
    /**
     * Called with the app's current language ([appLanguageTags] as BCP 47 tags, "" for the
     * system default). When it differs from the last call, the TMDB content language becomes
     * [contentLanguage]; otherwise nothing changes.
     */
    suspend fun syncWithAppLanguage(appLanguageTags: String, contentLanguage: String)
}
