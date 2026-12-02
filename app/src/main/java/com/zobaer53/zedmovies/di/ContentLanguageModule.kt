package com.zobaer53.zedmovies.di

import com.zobaer53.zedmovies.data.repository.ContentLanguageRepositoryImpl
import com.zobaer53.zedmovies.domain.repository.ContentLanguageRepository
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@Module
@InstallIn(SingletonComponent::class)
interface ContentLanguageModule {
    @Binds
    fun bindContentLanguageRepository(
        contentLanguageRepositoryImpl: ContentLanguageRepositoryImpl
    ): ContentLanguageRepository
}
