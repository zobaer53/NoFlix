package com.zobaer53.zedmovies.data.repository

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import com.zobaer53.zedmovies.domain.model.settings.StreamServer
import com.zobaer53.zedmovies.domain.repository.StreamServerRepository
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/** Keeps the chosen streaming server in the app's preferences DataStore. */
@Singleton
class StreamServerRepositoryImpl @Inject constructor(
    private val dataStore: DataStore<Preferences>
) : StreamServerRepository {

    override val server: Flow<StreamServer> = dataStore.data
        .catch { error -> if (error is IOException) emit(emptyPreferences()) else throw error }
        .map { preferences ->
            StreamServer.entries.firstOrNull { it.name == preferences[StreamServerKey] }
                ?: StreamServer.Primary
        }
        .distinctUntilChanged()

    override suspend fun setServer(server: StreamServer) {
        dataStore.edit { it[StreamServerKey] = server.name }
    }
}

private val StreamServerKey = stringPreferencesKey("stream_server")
