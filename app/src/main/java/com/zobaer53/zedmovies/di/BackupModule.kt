package com.zobaer53.zedmovies.di

import com.zobaer53.zedmovies.data.backup.BackupRepositoryImpl
import com.zobaer53.zedmovies.domain.repository.BackupRepository
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

/** App-wide, because the export worker and the auto exporter share it with the Settings screen. */
@Module
@InstallIn(SingletonComponent::class)
interface BackupModule {
    @Binds
    fun bindBackupRepository(backupRepositoryImpl: BackupRepositoryImpl): BackupRepository
}
