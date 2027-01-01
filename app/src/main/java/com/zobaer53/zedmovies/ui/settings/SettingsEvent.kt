package com.zobaer53.zedmovies.ui.settings

import com.zobaer53.zedmovies.domain.model.settings.StreamServer
import com.zobaer53.zedmovies.domain.model.settings.ThemeMode

sealed interface SettingsEvent {
    data class SelectThemeMode(val mode: ThemeMode) : SettingsEvent

    /** [darkTheme]: whether the app is drawn dark now, so the background of that mode changes. */
    data class SelectBackground(val index: Int, val darkTheme: Boolean) : SettingsEvent

    data class SelectLanguage(val language: AppLanguage) : SettingsEvent

    data class SelectServer(val server: StreamServer) : SettingsEvent

    /** Re-reads the app language, which can also change in the system's app settings. */
    data object RefreshLanguage : SettingsEvent

    data class SetExportFolder(val treeUri: String) : SettingsEvent

    data class SetAutoExport(val enabled: Boolean) : SettingsEvent

    data object ExportNow : SettingsEvent

    data class Import(val fileUri: String) : SettingsEvent

    /** The user asked, so a failure shows as an error (the startup check stays quiet). */
    data object CheckForUpdate : SettingsEvent

    data object DownloadUpdate : SettingsEvent

    data object CancelDownload : SettingsEvent

    /** Checks that a downloaded APK is still cached (Android may empty the cache directory). */
    data object RevalidateUpdate : SettingsEvent

    data object ClearMessage : SettingsEvent

    data object ReleasePageOpened : SettingsEvent
}
