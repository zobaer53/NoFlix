package com.zobaer53.zedmovies.di

import com.zobaer53.zedmovies.data.repository.StreamServerRepositoryImpl
import com.zobaer53.zedmovies.domain.repository.StreamServerRepository
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@Module
@InstallIn(SingletonComponent::class)
interface StreamServerModule {
    @Binds
    fun bindStreamServerRepository(
        streamServerRepositoryImpl: StreamServerRepositoryImpl
    ): StreamServerRepository
}
