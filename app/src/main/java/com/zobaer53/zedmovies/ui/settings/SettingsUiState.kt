package com.zobaer53.zedmovies.ui.settings

import com.zobaer53.zedmovies.domain.model.settings.AppearanceSettings
import com.zobaer53.zedmovies.domain.model.settings.BackupResult
import com.zobaer53.zedmovies.domain.model.settings.BackupStatus
import com.zobaer53.zedmovies.domain.model.settings.StreamServer
import com.zobaer53.zedmovies.domain.model.update.AppUpdateState

data class SettingsUiState(
    val appearance: AppearanceSettings = AppearanceSettings(),
    val language: AppLanguage = AppLanguage.System,
    val server: StreamServer = StreamServer.Primary,
    val backup: BackupStatus = BackupStatus(),
    val isExporting: Boolean = false,
    val isImporting: Boolean = false,
    val update: AppUpdateState = AppUpdateState.Idle,
    val message: SettingsMessage? = null,
    /** A check the user asked for was rate limited: show the release page once. */
    val openReleasePage: Boolean = false
)

/** One-off snackbar messages; resolved to text by the screen. */
sealed interface SettingsMessage {
    data class Exported(val fileName: String, val items: Int) : SettingsMessage
    data class Imported(val items: Int) : SettingsMessage
    data class BackupFailed(val reason: BackupResult.Reason) : SettingsMessage
}
