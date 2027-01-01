package com.zobaer53.zedmovies.domain.repository

import com.zobaer53.zedmovies.domain.model.settings.StreamServer
import kotlinx.coroutines.flow.Flow

interface StreamServerRepository {
    val server: Flow<StreamServer>

    suspend fun setServer(server: StreamServer)
}
