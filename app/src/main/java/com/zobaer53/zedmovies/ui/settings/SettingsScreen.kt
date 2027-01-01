package com.zobaer53.zedmovies.ui.settings

import android.content.Intent
import android.content.res.Resources
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.os.ConfigurationCompat
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.zobaer53.zedmovies.BuildConfig
import com.zobaer53.zedmovies.R
import com.zobaer53.zedmovies.domain.model.settings.AppearanceSettings
import com.zobaer53.zedmovies.domain.model.settings.BackupResult
import com.zobaer53.zedmovies.domain.model.settings.BackupStatus
import com.zobaer53.zedmovies.domain.model.settings.StreamServer
import com.zobaer53.zedmovies.domain.model.settings.ThemeMode
import com.zobaer53.zedmovies.domain.model.update.AppUpdateState
import com.zobaer53.zedmovies.ui.designsystem.theme.AppBackgrounds
import com.zobaer53.zedmovies.ui.designsystem.theme.zedMoviesTheme
import com.zobaer53.zedmovies.ui.settings.component.AppUpdateItem
import com.zobaer53.zedmovies.ui.settings.component.BackgroundPicker
import com.zobaer53.zedmovies.ui.settings.component.SettingsChevron
import com.zobaer53.zedmovies.ui.settings.component.SettingsDivider
import com.zobaer53.zedmovies.ui.settings.component.SettingsIcon
import com.zobaer53.zedmovies.ui.settings.component.SettingsItem
import com.zobaer53.zedmovies.ui.settings.component.SettingsProgress
import com.zobaer53.zedmovies.ui.settings.component.SettingsRadioItem
import com.zobaer53.zedmovies.ui.settings.component.SettingsSection
import com.zobaer53.zedmovies.ui.settings.component.SettingsSegmentedControl
import com.zobaer53.zedmovies.ui.settings.component.SettingsSwitch
import com.zobaer53.zedmovies.ui.settings.component.SettingsTexts
import com.zobaer53.zedmovies.ui.update.ReleasePageActivity
import com.zobaer53.zedmovies.ui.webview.isAltStreamConfigured
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import com.zobaer53.zedmovies.crash.CrashRecorder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.runtime.rememberCoroutineScope

@Composable
internal fun SettingsRoute(
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: SettingsViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    // The app language can also change in the system's app settings (Android 13+).
    val locales = ConfigurationCompat.getLocales(LocalConfiguration.current).toLanguageTags()
    LaunchedEffect(locales) { viewModel.onEvent(SettingsEvent.RefreshLanguage) }

    SettingsScreen(
        modifier = modifier,
        uiState = uiState,
        onEvent = viewModel::onEvent,
        onShowMessage = onShowMessage
    )
}

@Composable
private fun SettingsScreen(
    uiState: SettingsUiState,
    onEvent: (SettingsEvent) -> Unit,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    uiState.message?.let { message ->
        val text = message.asString()
        LaunchedEffect(message) {
            onShowMessage(text)
            onEvent(SettingsEvent.ClearMessage)
        }
    }

    val context = LocalContext.current
    val openReleasePage = { context.startActivity(Intent(context, ReleasePageActivity::class.java)) }
    if (uiState.openReleasePage) {
        LaunchedEffect(Unit) {
            openReleasePage()
            onEvent(SettingsEvent.ReleasePageOpened)
        }
    }

    val darkTheme = zedMoviesTheme.isDark

    // No opaque surface: the app-wide background shows around the section cards.
    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .windowInsetsPadding(
                WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Top)
            ),
        contentPadding = PaddingValues(
            start = zedMoviesTheme.spacing.medium,
            end = zedMoviesTheme.spacing.medium,
            top = zedMoviesTheme.spacing.medium,
            bottom = zedMoviesTheme.spacing.extraMedium
        ),
        verticalArrangement = Arrangement.spacedBy(zedMoviesTheme.spacing.extraMedium)
    ) {
        item(key = "title") {
            Text(
                modifier = Modifier.padding(horizontal = zedMoviesTheme.spacing.extraSmall),
                text = stringResource(id = R.string.settings_title),
                style = zedMoviesTheme.typography.semiBold.h2,
                color = zedMoviesTheme.colors.textPrimary
            )
        }
        item(key = "appearance") {
            AppearanceSection(
                appearance = uiState.appearance,
                darkTheme = darkTheme,
                onSelectThemeMode = { onEvent(SettingsEvent.SelectThemeMode(it)) },
                onSelectBackground = { onEvent(SettingsEvent.SelectBackground(it, darkTheme)) }
            )
        }
        if (isAltStreamConfigured) {
            item(key = "playback") {
                PlaybackSection(
                    server = uiState.server,
                    onSelectServer = { onEvent(SettingsEvent.SelectServer(it)) }
                )
            }
        }
        item(key = "language") {
            LanguageSection(
                selected = uiState.language,
                onSelect = { onEvent(SettingsEvent.SelectLanguage(it)) }
            )
        }
        item(key = "data") {
            DataSection(
                backup = uiState.backup,
                isExporting = uiState.isExporting,
                isImporting = uiState.isImporting,
                onFolderPicked = { onEvent(SettingsEvent.SetExportFolder(it)) },
                onExportNow = { onEvent(SettingsEvent.ExportNow) },
                onAutoExportChange = { onEvent(SettingsEvent.SetAutoExport(it)) },
                onImportPicked = { onEvent(SettingsEvent.Import(it)) }
            )
        }
        item(key = "support") {
            SupportSection(onShowMessage = onShowMessage)
        }
        item(key = "about") {
            AboutSection(
                update = uiState.update,
                onCheckForUpdates = { onEvent(SettingsEvent.CheckForUpdate) },
                onDownload = { onEvent(SettingsEvent.DownloadUpdate) },
                onCancelDownload = { onEvent(SettingsEvent.CancelDownload) },
                onRevalidate = { onEvent(SettingsEvent.RevalidateUpdate) },
                onOpenReleasePage = openReleasePage,
                onShowMessage = onShowMessage
            )
        }
    }
}

@Composable
private fun AppearanceSection(
    appearance: AppearanceSettings,
    darkTheme: Boolean,
    onSelectThemeMode: (ThemeMode) -> Unit,
    onSelectBackground: (Int) -> Unit
) {
    SettingsSection(title = stringResource(id = R.string.settings_section_appearance)) {
        Column(modifier = Modifier.padding(SettingsBlockPadding)) {
            SettingsHeading(
                iconResourceId = R.drawable.ic_settings_palette,
                title = stringResource(id = R.string.settings_theme),
                summary = stringResource(id = R.string.settings_theme_summary)
            )
            Spacer(modifier = Modifier.height(zedMoviesTheme.spacing.smallMedium))
            SettingsSegmentedControl(
                options = ThemeMode.entries,
                selected = appearance.themeMode,
                label = { stringResource(id = it.labelResourceId) },
                onSelect = onSelectThemeMode
            )
        }
        SettingsDivider()
        Column(modifier = Modifier.padding(SettingsBlockPadding)) {
            SettingsHeading(
                iconResourceId = R.drawable.ic_settings_wallpaper,
                title = stringResource(id = R.string.settings_background),
                summary = stringResource(
                    id = if (darkTheme) {
                        R.string.settings_background_summary_dark
                    } else {
                        R.string.settings_background_summary_light
                    }
                )
            )
            Spacer(modifier = Modifier.height(zedMoviesTheme.spacing.smallMedium))
            BackgroundPicker(
                backgrounds = List(AppearanceSettings.BACKGROUND_COUNT) {
                    AppBackgrounds.resource(darkTheme, it)
                },
                selectedIndex = if (darkTheme) appearance.darkBackground else appearance.lightBackground,
                contentDescription = {
                    stringResource(id = R.string.settings_background_option, it + 1)
                },
                onSelect = onSelectBackground
            )
        }
    }
}

@Composable
private fun PlaybackSection(server: StreamServer, onSelectServer: (StreamServer) -> Unit) {
    SettingsSection(title = stringResource(id = R.string.settings_section_playback)) {
        Column(modifier = Modifier.padding(SettingsBlockPadding)) {
            SettingsHeading(
                iconResourceId = R.drawable.ic_settings_sync,
                title = stringResource(id = R.string.settings_server),
                summary = stringResource(id = R.string.settings_server_summary)
            )
            Spacer(modifier = Modifier.height(zedMoviesTheme.spacing.smallMedium))
            SettingsSegmentedControl(
                options = StreamServer.entries,
                selected = server,
                label = {
                    stringResource(
                        id = when (it) {
                            StreamServer.Primary -> R.string.settings_server_1
                            StreamServer.Alt -> R.string.settings_server_2
                        }
                    )
                },
                onSelect = onSelectServer
            )
        }
    }
}

@Composable
private fun LanguageSection(selected: AppLanguage, onSelect: (AppLanguage) -> Unit) {
    SettingsSection(title = stringResource(id = R.string.settings_section_language)) {
        Column(
            modifier = Modifier.padding(
                start = zedMoviesTheme.spacing.medium,
                end = zedMoviesTheme.spacing.medium,
                top = zedMoviesTheme.spacing.smallMedium,
                bottom = zedMoviesTheme.spacing.extraSmall
            )
        ) {
            SettingsHeading(
                iconResourceId = R.drawable.ic_settings_language,
                title = stringResource(id = R.string.settings_app_language),
                summary = stringResource(id = R.string.settings_app_language_summary)
            )
        }
        val systemLanguage = remember { systemLanguageName() }
        AppLanguage.entries.forEach { language ->
            SettingsRadioItem(
                title = stringResource(id = language.nameResourceId),
                summary = if (language == AppLanguage.System) systemLanguage else null,
                selected = language == selected,
                onClick = { onSelect(language) }
            )
        }
    }
}

@Composable
private fun DataSection(
    backup: BackupStatus,
    isExporting: Boolean,
    isImporting: Boolean,
    onFolderPicked: (String) -> Unit,
    onExportNow: () -> Unit,
    onAutoExportChange: (Boolean) -> Unit,
    onImportPicked: (String) -> Unit
) {
    val folderPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocumentTree()
    ) { uri -> uri?.let { onFolderPicked(it.toString()) } }
    val backupPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri -> uri?.let { onImportPicked(it.toString()) } }
    val hasFolder = backup.folderUri != null

    SettingsSection(title = stringResource(id = R.string.settings_section_data)) {
        SettingsItem(
            iconResourceId = R.drawable.ic_settings_folder,
            title = stringResource(id = R.string.settings_export_folder),
            summary = when {
                !hasFolder -> stringResource(id = R.string.settings_export_folder_not_set)
                else -> backup.folderName ?: stringResource(id = R.string.settings_export_folder_set)
            },
            onClick = { folderPicker.launch(null) },
            trailing = { SettingsChevron() }
        )
        SettingsDivider()
        SettingsItem(
            iconResourceId = R.drawable.ic_settings_export,
            title = stringResource(id = R.string.settings_export_now),
            summary = stringResource(id = R.string.settings_export_now_summary),
            enabled = !isExporting,
            onClick = onExportNow,
            trailing = if (isExporting) {
                { SettingsProgress() }
            } else {
                null
            }
        )
        SettingsDivider()
        SettingsItem(
            iconResourceId = R.drawable.ic_settings_sync,
            title = stringResource(id = R.string.settings_auto_export),
            summary = stringResource(
                id = if (hasFolder) {
                    R.string.settings_auto_export_summary
                } else {
                    R.string.settings_auto_export_needs_folder
                }
            ),
            enabled = hasFolder,
            onClick = { onAutoExportChange(!backup.autoExport) },
            trailing = {
                SettingsSwitch(
                    checked = backup.autoExport && hasFolder,
                    onCheckedChange = null,
                    enabled = hasFolder
                )
            }
        )
        SettingsDivider()
        SettingsItem(
            iconResourceId = R.drawable.ic_clock,
            title = stringResource(id = R.string.settings_last_exported),
            summary = backup.lastExportEpochMillis?.let { formatDateTime(it) }
                ?: stringResource(id = R.string.settings_last_exported_never)
        )
        SettingsDivider()
        SettingsItem(
            iconResourceId = R.drawable.ic_settings_import,
            title = stringResource(id = R.string.settings_import),
            summary = stringResource(id = R.string.settings_import_summary),
            enabled = !isImporting,
            onClick = { backupPicker.launch(BackupMimeTypes) },
            trailing = if (isImporting) {
                { SettingsProgress() }
            } else {
                { SettingsChevron() }
            }
        )
    }
}

@Composable
private fun SupportSection(onShowMessage: (String) -> Unit) {
    val context = LocalContext.current
    val noEmailAppMessage = stringResource(id = R.string.settings_no_email_app, BUG_REPORT_EMAIL)
    val noBrowserMessage = stringResource(id = R.string.settings_no_browser)
    val scope = rememberCoroutineScope()
    SettingsSection(title = stringResource(id = R.string.settings_section_support)) {
        SettingsItem(
            iconResourceId = R.drawable.ic_settings_bug,
            title = stringResource(id = R.string.settings_report_bug),
            summary = stringResource(id = R.string.settings_report_bug_summary),
            onClick = {
                scope.launch {
                    val crash = withContext(Dispatchers.IO) { CrashRecorder.recent(context) }
                    if (!context.sendBugReport(crash)) {
                        onShowMessage(noEmailAppMessage)
                    }
                }
            },
            trailing = { SettingsChevron() }
        )
        SettingsDivider()
        SettingsItem(
            iconResourceId = R.drawable.ic_settings_coffee,
            title = stringResource(id = R.string.settings_buy_coffee),
            summary = stringResource(id = R.string.settings_buy_coffee_summary),
            onClick = {
                if (!context.openBuyMeACoffee()) {
                    onShowMessage(noBrowserMessage)
                }
            },
            trailing = { SettingsChevron() }
        )
    }
}

@Composable
private fun AboutSection(
    update: AppUpdateState,
    onCheckForUpdates: () -> Unit,
    onDownload: () -> Unit,
    onCancelDownload: () -> Unit,
    onRevalidate: () -> Unit,
    onOpenReleasePage: () -> Unit,
    onShowMessage: (String) -> Unit
) {
    SettingsSection(title = stringResource(id = R.string.settings_section_about)) {
        SettingsItem(
            iconResourceId = R.drawable.ic_settings_info,
            title = stringResource(id = R.string.settings_version),
            summary = stringResource(id = R.string.settings_tmdb_notice),
            trailing = {
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = BuildConfig.VERSION_NAME,
                        style = zedMoviesTheme.typography.semiBold.h4,
                        color = zedMoviesTheme.colors.textPrimary
                    )
                    Text(
                        text = stringResource(id = R.string.settings_build, BuildConfig.VERSION_CODE),
                        style = zedMoviesTheme.typography.regular.h6,
                        color = zedMoviesTheme.colors.textSecondary,
                        textAlign = TextAlign.End
                    )
                }
            }
        )
        SettingsDivider()
        AppUpdateItem(
            state = update,
            onCheckForUpdates = onCheckForUpdates,
            onDownload = onDownload,
            onCancelDownload = onCancelDownload,
            onRevalidate = onRevalidate,
            onOpenReleasePage = onOpenReleasePage,
            onShowMessage = onShowMessage
        )
    }
}

/** An icon with a title and summary, heading a control below it (not clickable itself). */
@Composable
private fun SettingsHeading(iconResourceId: Int, title: String, summary: String) {
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        SettingsIcon(iconResourceId = iconResourceId)
        Spacer(modifier = Modifier.width(zedMoviesTheme.spacing.medium))
        SettingsTexts(modifier = Modifier.weight(1f), title = title, summary = summary)
    }
}

@Composable
private fun SettingsMessage.asString(): String = when (this) {
    is SettingsMessage.Exported ->
        pluralStringResource(id = R.plurals.settings_export_success, count = items, items, fileName)
    is SettingsMessage.Imported ->
        pluralStringResource(id = R.plurals.settings_import_success, count = items, items)
    is SettingsMessage.BackupFailed -> stringResource(id = reason.messageResourceId)
}

private val BackupResult.Reason.messageResourceId: Int
    get() = when (this) {
        BackupResult.Reason.NO_FOLDER -> R.string.settings_backup_error_no_folder
        BackupResult.Reason.FOLDER_UNAVAILABLE -> R.string.settings_backup_error_folder_unavailable
        BackupResult.Reason.INVALID_FILE -> R.string.settings_backup_error_invalid_file
        BackupResult.Reason.IO_ERROR -> R.string.settings_backup_error_io
    }

private val ThemeMode.labelResourceId: Int
    get() = when (this) {
        ThemeMode.SYSTEM -> R.string.settings_theme_system
        ThemeMode.LIGHT -> R.string.settings_theme_light
        ThemeMode.DARK -> R.string.settings_theme_dark
    }

@Composable
private fun formatDateTime(epochMillis: Long): String {
    val locale = LocalConfiguration.current.locales[0]
    return remember(epochMillis, locale) {
        DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT)
            .withLocale(locale)
            .format(Instant.ofEpochMilli(epochMillis).atZone(ZoneId.systemDefault()))
    }
}

/** The phone's language in its own words, e.g. "English (United States)". */
private fun systemLanguageName(): String {
    val locale = Resources.getSystem().configuration.locales[0]
    return locale.getDisplayName(locale).replaceFirstChar { it.titlecase(locale) }
}

/** Matches SettingsItem's padding (spacing.medium, spacing.smallMedium). */
private val SettingsBlockPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp)

private val BackupMimeTypes = arrayOf("application/json", "*/*")
