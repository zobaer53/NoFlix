package com.zobaer53.zedmovies.di

import com.zobaer53.zedmovies.data.repository.AppUpdateRepositoryImpl
import com.zobaer53.zedmovies.domain.repository.AppUpdateRepository
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

/**
 * App-wide: the download continues while the Settings screen is gone, and the bottom bar and
 * the screen read the same state.
 */
@Module
@InstallIn(SingletonComponent::class)
interface UpdateModule {
    @Binds
    fun bindAppUpdateRepository(appUpdateRepositoryImpl: AppUpdateRepositoryImpl): AppUpdateRepository
}
