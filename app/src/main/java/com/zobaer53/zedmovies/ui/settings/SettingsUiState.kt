package com.zobaer53.zedmovies.ui.settings

import com.zobaer53.zedmovies.domain.model.settings.AppearanceSettings
import com.zobaer53.zedmovies.domain.model.settings.BackupResult
import com.zobaer53.zedmovies.domain.model.settings.BackupStatus
import com.zobaer53.zedmovies.domain.model.update.AppUpdateState

data class SettingsUiState(
    val appearance: AppearanceSettings = AppearanceSettings(),
    val language: AppLanguage = AppLanguage.System,
    val backup: BackupStatus = BackupStatus(),
    val isExporting: Boolean = false,
    val isImporting: Boolean = false,
    val update: AppUpdateState = AppUpdateState.Idle,
    val message: SettingsMessage? = null
)

/** One-off snackbar messages; resolved to text by the screen. */
sealed interface SettingsMessage {
    data class Exported(val fileName: String, val items: Int) : SettingsMessage
    data class Imported(val items: Int) : SettingsMessage
    data class BackupFailed(val reason: BackupResult.Reason) : SettingsMessage
}
