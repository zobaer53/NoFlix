package com.zobaer53.zedmovies.data.repository

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.zobaer53.zedmovies.data.datastore.util.Constants.CONTENT_LANGUAGE_KEY
import com.zobaer53.zedmovies.domain.repository.ContentLanguageRepository
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ContentLanguageRepositoryImpl @Inject constructor(
    private val dataStore: DataStore<Preferences>
) : ContentLanguageRepository {
    override suspend fun syncWithAppLanguage(appLanguageTags: String, contentLanguage: String) {
        dataStore.edit { preferences ->
            // Missing = never synced: the app followed the system language until now, and the
            // content language already defaults from it, so the system default is no change.
            val lastTags = preferences[APP_LANGUAGE_KEY] ?: SYSTEM_DEFAULT_TAGS
            if (lastTags != appLanguageTags) {
                preferences[CONTENT_LANGUAGE_KEY] = contentLanguage
                preferences[APP_LANGUAGE_KEY] = appLanguageTags
            }
        }
    }

    private companion object {
        val APP_LANGUAGE_KEY = stringPreferencesKey("app_language")
        const val SYSTEM_DEFAULT_TAGS = ""
    }
}
