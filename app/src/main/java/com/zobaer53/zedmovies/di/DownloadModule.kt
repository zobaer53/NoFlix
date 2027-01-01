package com.zobaer53.zedmovies.di

import com.zobaer53.zedmovies.data.repository.DownloadRepositoryImpl
import com.zobaer53.zedmovies.domain.repository.DownloadRepository
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.android.components.ViewModelComponent

@Module
@InstallIn(ViewModelComponent::class)
interface DownloadModule {
    @Binds
    fun bindDownloadRepository(downloadRepositoryImpl: DownloadRepositoryImpl): DownloadRepository
}
