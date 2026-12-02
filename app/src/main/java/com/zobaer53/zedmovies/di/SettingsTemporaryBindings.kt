package com.zobaer53.zedmovies.di

// TEMPORARY — delete when merging the real implementations (AppearanceRepository with its
// di/AppearanceModule.kt, BackupRepository with its di/BackupModule.kt). In-memory fakes so the
// Settings screen compiles and runs on its own.

import com.zobaer53.zedmovies.domain.model.settings.AppearanceSettings
import com.zobaer53.zedmovies.domain.model.settings.BackupResult
import com.zobaer53.zedmovies.domain.model.settings.BackupStatus
import com.zobaer53.zedmovies.domain.model.settings.ThemeMode
import com.zobaer53.zedmovies.domain.repository.AppearanceRepository
import com.zobaer53.zedmovies.domain.repository.BackupRepository
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class TemporaryAppearanceRepository @Inject constructor() : AppearanceRepository {
    override val settings = MutableStateFlow(AppearanceSettings())

    override suspend fun setThemeMode(mode: ThemeMode) =
        settings.update { it.copy(themeMode = mode) }

    override suspend fun setLightBackground(index: Int) =
        settings.update { it.copy(lightBackground = index) }

    override suspend fun setDarkBackground(index: Int) =
        settings.update { it.copy(darkBackground = index) }
}

@Singleton
class TemporaryBackupRepository @Inject constructor() : BackupRepository {
    override val status = MutableStateFlow(BackupStatus())

    override suspend fun setFolder(treeUri: String) = status.update {
        it.copy(folderUri = treeUri, folderName = treeUri.substringAfterLast("%3A"))
    }

    override suspend fun setAutoExport(enabled: Boolean) =
        status.update { it.copy(autoExport = enabled) }

    override suspend fun exportNow(): BackupResult {
        if (status.value.folderUri == null) {
            return BackupResult.Failure(BackupResult.Reason.NO_FOLDER)
        }
        status.update { it.copy(lastExportEpochMillis = System.currentTimeMillis()) }
        return BackupResult.Success(fileName = "noflix-backup.json", items = 0)
    }

    override suspend fun importFrom(fileUri: String): BackupResult =
        BackupResult.Failure(BackupResult.Reason.INVALID_FILE)
}

@Module
@InstallIn(SingletonComponent::class)
interface SettingsTemporaryBindings {
    @Binds
    fun bindAppearanceRepository(impl: TemporaryAppearanceRepository): AppearanceRepository

    @Binds
    fun bindBackupRepository(impl: TemporaryBackupRepository): BackupRepository
}
