package com.zobaer53.zedmovies.di

import android.content.Context
import com.zobaer53.zedmovies.data.repository.AppUpdateRepositoryImpl
import com.zobaer53.zedmovies.data.update.UpdateCache
import com.zobaer53.zedmovies.domain.repository.AppUpdateRepository
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import java.io.File
import javax.inject.Singleton

/**
 * App-wide: the download continues while the Settings screen is gone, and the bottom bar and
 * the screen read the same state.
 */
@Module
@InstallIn(SingletonComponent::class)
interface UpdateModule {
    @Binds
    fun bindAppUpdateRepository(appUpdateRepositoryImpl: AppUpdateRepositoryImpl): AppUpdateRepository

    companion object {
        /** The downloaded APKs live under the cache directory, which Android may clear. */
        @Provides
        @Singleton
        fun provideUpdateCache(@ApplicationContext context: Context): UpdateCache =
            UpdateCache(File(context.cacheDir, UpdateCache.DIRECTORY_NAME))
    }
}
