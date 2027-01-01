package com.zobaer53.zedmovies.ui.settings

import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.zobaer53.zedmovies.domain.model.settings.BackupResult
import com.zobaer53.zedmovies.domain.model.settings.StreamServer
import com.zobaer53.zedmovies.domain.model.settings.ThemeMode
import com.zobaer53.zedmovies.domain.model.update.AppUpdateError
import com.zobaer53.zedmovies.domain.model.update.AppUpdateState
import com.zobaer53.zedmovies.domain.repository.AppUpdateRepository
import com.zobaer53.zedmovies.domain.repository.AppearanceRepository
import com.zobaer53.zedmovies.domain.repository.BackupRepository
import com.zobaer53.zedmovies.domain.repository.StreamServerRepository
import com.zobaer53.zedmovies.ui.smallcomponent.common.EventHandler
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val appearanceRepository: AppearanceRepository,
    private val backupRepository: BackupRepository,
    private val appUpdateRepository: AppUpdateRepository,
    private val streamServerRepository: StreamServerRepository
) : ViewModel(), EventHandler<SettingsEvent> {
    private val _uiState = MutableStateFlow(
        SettingsUiState(language = AppLanguage.fromLanguageTags(currentLanguageTags()))
    )
    val uiState = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            streamServerRepository.server.collect { server ->
                _uiState.update { it.copy(server = server) }
            }
        }
        viewModelScope.launch {
            appearanceRepository.settings.collect { appearance ->
                _uiState.update { it.copy(appearance = appearance) }
            }
        }
        viewModelScope.launch {
            backupRepository.status.collect { backup ->
                _uiState.update { it.copy(backup = backup) }
            }
        }
        viewModelScope.launch {
            appUpdateRepository.state.collect { update ->
                _uiState.update { it.copy(update = update) }
            }
        }
    }

    override fun onEvent(event: SettingsEvent) = when (event) {
        is SettingsEvent.SelectThemeMode -> onSelectThemeMode(event.mode)
        is SettingsEvent.SelectBackground -> onSelectBackground(event.index, event.darkTheme)
        is SettingsEvent.SelectLanguage -> onSelectLanguage(event.language)
        is SettingsEvent.SelectServer -> onSelectServer(event.server)
        SettingsEvent.RefreshLanguage -> _uiState.update {
            it.copy(language = AppLanguage.fromLanguageTags(currentLanguageTags()))
        }
        is SettingsEvent.SetExportFolder -> onSetExportFolder(event.treeUri)
        is SettingsEvent.SetAutoExport -> onSetAutoExport(event.enabled)
        SettingsEvent.ExportNow -> onExportNow()
        is SettingsEvent.Import -> onImport(event.fileUri)
        SettingsEvent.CheckForUpdate -> onCheckForUpdate()
        SettingsEvent.DownloadUpdate -> appUpdateRepository.downloadUpdate()
        SettingsEvent.CancelDownload -> appUpdateRepository.cancelDownload()
        SettingsEvent.RevalidateUpdate -> appUpdateRepository.revalidate()
        SettingsEvent.ClearMessage -> _uiState.update { it.copy(message = null) }
        SettingsEvent.ReleasePageOpened -> _uiState.update { it.copy(openReleasePage = false) }
    }

    private fun onSelectThemeMode(mode: ThemeMode) {
        viewModelScope.launch { appearanceRepository.setThemeMode(mode) }
    }

    private fun onSelectBackground(index: Int, darkTheme: Boolean) {
        viewModelScope.launch {
            if (darkTheme) {
                appearanceRepository.setDarkBackground(index)
            } else {
                appearanceRepository.setLightBackground(index)
            }
        }
    }

    private fun onSelectServer(server: StreamServer) {
        viewModelScope.launch { streamServerRepository.setServer(server) }
    }

    // AppCompat stores the choice (also below API 33) and recreates the activity in the new
    // language; zedMoviesActivity then switches the TMDB content language to match.
    private fun onSelectLanguage(language: AppLanguage) {
        if (language == _uiState.value.language) return
        _uiState.update { it.copy(language = language) }
        AppCompatDelegate.setApplicationLocales(
            language.tag?.let(LocaleListCompat::forLanguageTags)
                ?: LocaleListCompat.getEmptyLocaleList()
        )
    }

    private fun onCheckForUpdate() {
        viewModelScope.launch {
            appUpdateRepository.checkForUpdate()
            // Only after a check the user asked for: the page must not open by itself later.
            val error = appUpdateRepository.state.value as? AppUpdateState.Error
            if (error?.errorType == AppUpdateError.RATE_LIMITED) {
                _uiState.update { it.copy(openReleasePage = true) }
            }
        }
    }

    private fun onSetExportFolder(treeUri: String) {
        viewModelScope.launch { backupRepository.setFolder(treeUri) }
    }

    private fun onSetAutoExport(enabled: Boolean) {
        viewModelScope.launch { backupRepository.setAutoExport(enabled) }
    }

    private fun onExportNow() {
        if (_uiState.value.isExporting) return
        _uiState.update { it.copy(isExporting = true) }
        viewModelScope.launch {
            val message = when (val result = runBackup { backupRepository.exportNow() }) {
                is BackupResult.Success -> SettingsMessage.Exported(result.fileName, result.items)
                is BackupResult.Failure -> SettingsMessage.BackupFailed(result.reason)
            }
            _uiState.update { it.copy(isExporting = false, message = message) }
        }
    }

    private fun onImport(fileUri: String) {
        if (_uiState.value.isImporting) return
        _uiState.update { it.copy(isImporting = true) }
        viewModelScope.launch {
            val message = when (val result = runBackup { backupRepository.importFrom(fileUri) }) {
                is BackupResult.Success -> SettingsMessage.Imported(result.items)
                is BackupResult.Failure -> SettingsMessage.BackupFailed(result.reason)
            }
            _uiState.update { it.copy(isImporting = false, message = message) }
        }
    }

    /** The repository reports failures as results; anything it throws still ends as one. */
    @Suppress("TooGenericExceptionCaught")
    private suspend fun runBackup(block: suspend () -> BackupResult): BackupResult = try {
        block()
    } catch (cancellation: CancellationException) {
        throw cancellation
    } catch (error: Exception) {
        BackupResult.Failure(BackupResult.Reason.IO_ERROR)
    }

    private fun currentLanguageTags(): String =
        AppCompatDelegate.getApplicationLocales().toLanguageTags()
}
