package com.zobaer53.zedmovies.di

import com.zobaer53.zedmovies.data.repository.AppearanceRepositoryImpl
import com.zobaer53.zedmovies.domain.repository.AppearanceRepository
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@Module
@InstallIn(SingletonComponent::class)
interface AppearanceModule {
    // In the singleton component: the app shell and the Settings screen share one instance.
    @Binds
    fun bindAppearanceRepository(
        appearanceRepositoryImpl: AppearanceRepositoryImpl
    ): AppearanceRepository
}
