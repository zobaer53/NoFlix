package com.zobaer53.zedmovies.di

import com.zobaer53.zedmovies.data.repository.MovieRepositoryImpl
import com.zobaer53.zedmovies.data.repository.TvShowRepositoryImpl
import com.zobaer53.zedmovies.domain.repository.MovieRepository
import com.zobaer53.zedmovies.domain.repository.TvShowRepository
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.android.components.ServiceComponent

/** [RepositoryModule] binds into ViewModels only; the AppFunction service needs the search repositories too. */
@Module
@InstallIn(ServiceComponent::class)
interface AppFunctionsModule {
    @Binds
    fun bindMovieRepository(movieRepositoryImpl: MovieRepositoryImpl): MovieRepository

    @Binds
    fun bindTvShowRepository(tvShowRepositoryImpl: TvShowRepositoryImpl): TvShowRepository
}
