package com.zobaer53.zedmovies.ui.settings.component

import android.content.Context
import android.text.format.Formatter
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.zobaer53.zedmovies.R
import com.zobaer53.zedmovies.domain.model.update.AppRelease
import com.zobaer53.zedmovies.domain.model.update.AppUpdateError
import com.zobaer53.zedmovies.domain.model.update.AppUpdateState
import com.zobaer53.zedmovies.domain.model.update.needsAttention
import com.zobaer53.zedmovies.ui.designsystem.theme.zedMoviesTheme
import com.zobaer53.zedmovies.ui.settings.AppUpdateInstaller
import java.io.File
import kotlin.math.roundToInt

/**
 * The "App updates" row under About: the current state of the update checker and the one action
 * that makes sense in it (check, download, cancel, install, retry).
 *
 * Downloading and installing are Android's own: the APK goes to the system installer, which
 * first asks the user to allow this app to install apps.
 */
@Composable
internal fun AppUpdateItem(
    state: AppUpdateState,
    onCheckForUpdates: () -> Unit,
    onDownload: () -> Unit,
    onCancelDownload: () -> Unit,
    onRevalidate: () -> Unit,
    onOpenReleasePage: () -> Unit,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val permissionMessage = stringResource(id = R.string.update_install_permission)
    val settingsUnavailableMessage =
        stringResource(id = R.string.update_install_settings_unavailable)
    val noInstallerMessage = stringResource(id = R.string.update_no_installer)
    val downloadMissingMessage = stringResource(id = R.string.update_download_missing)
    // Set while Android's "install unknown apps" page is open, so coming back can install the
    // APK the user already asked for. Saved as a path: a process recreation (or a theme change)
    // must not lose the pending install.
    var pendingApkPath by rememberSaveable { mutableStateOf<String?>(null) }

    fun launchInstaller(apkFile: File) {
        if (!AppUpdateInstaller.install(context, apkFile)) onShowMessage(noInstallerMessage)
    }

    // Back from Android's "install unknown apps" page: if the user allowed it, go on to the
    // installer without another tap; if not, say what is missing.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        // Android may have emptied the cache while the app was away: say "Download" again.
        onRevalidate()
        val apkPath = pendingApkPath ?: return@LifecycleEventEffect
        // Cleared before the permission check, so this can never come back here for the same tap.
        pendingApkPath = null
        when {
            !File(apkPath).isFile -> onShowMessage(downloadMissingMessage)
            AppUpdateInstaller.canInstall(context) -> launchInstaller(File(apkPath))
            else -> onShowMessage(permissionMessage)
        }
    }

    val requestInstall: (AppUpdateState.ReadyToInstall) -> Unit = { ready ->
        if (!ready.hasInstallableApk()) {
            onRevalidate()
            onShowMessage(downloadMissingMessage)
        } else if (AppUpdateInstaller.canInstall(context)) {
            launchInstaller(ready.apkFile)
        } else {
            pendingApkPath = ready.apkFile.absolutePath
            if (!AppUpdateInstaller.openPermissionSettings(context)) {
                pendingApkPath = null
                onShowMessage(settingsUnavailableMessage)
            }
        }
    }

    val highlighted = state.needsAttention
    val checkLabel = stringResource(id = R.string.update_check_for_updates)
    val shape = zedMoviesTheme.shapes.smallMedium
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(
                horizontal = zedMoviesTheme.spacing.small,
                vertical = zedMoviesTheme.spacing.extraSmall
            )
            .clip(shape)
            .background(
                if (highlighted) {
                    zedMoviesTheme.colors.accentContainer.copy(alpha = HighlightContainerAlpha)
                } else {
                    Color.Transparent
                }
            )
            .then(
                if (state is AppUpdateState.Idle || state is AppUpdateState.UpToDate) {
                    Modifier.clickable(
                        onClickLabel = checkLabel,
                        role = Role.Button,
                        onClick = onCheckForUpdates
                    )
                } else {
                    Modifier
                }
            )
            .padding(
                horizontal = zedMoviesTheme.spacing.small,
                vertical = zedMoviesTheme.spacing.smallMedium
            )
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            SettingsIcon(iconResourceId = R.drawable.ic_settings_update)
            Spacer(modifier = Modifier.width(zedMoviesTheme.spacing.medium))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(id = R.string.update_app_updates),
                    style = zedMoviesTheme.typography.medium.h4,
                    color = zedMoviesTheme.colors.textPrimary
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = state.summary(context),
                    style = zedMoviesTheme.typography.regular.h5,
                    color = if (state is AppUpdateState.Error) {
                        zedMoviesTheme.colors.error
                    } else {
                        zedMoviesTheme.colors.textSecondary
                    }
                )
            }
            if (state is AppUpdateState.Checking) {
                Spacer(modifier = Modifier.width(zedMoviesTheme.spacing.small))
                SettingsProgress()
            }
        }

        when (state) {
            is AppUpdateState.Available -> UpdateActions(highlighted = true) {
                UpdateButton(
                    text = stringResource(id = R.string.update_download),
                    onClick = onDownload
                )
            }
            is AppUpdateState.Downloading -> {
                Spacer(modifier = Modifier.height(zedMoviesTheme.spacing.smallMedium))
                if (state.totalBytes > 0) {
                    LinearProgressIndicator(
                        progress = { state.progressFraction },
                        modifier = Modifier.fillMaxWidth(),
                        color = zedMoviesTheme.colors.accent,
                        trackColor = zedMoviesTheme.colors.accent.copy(alpha = ProgressTrackAlpha)
                    )
                } else {
                    LinearProgressIndicator(
                        modifier = Modifier.fillMaxWidth(),
                        color = zedMoviesTheme.colors.accent,
                        trackColor = zedMoviesTheme.colors.accent.copy(alpha = ProgressTrackAlpha)
                    )
                }
                UpdateActions {
                    UpdateTextButton(
                        text = stringResource(id = R.string.update_cancel),
                        onClick = onCancelDownload
                    )
                }
            }
            is AppUpdateState.ReadyToInstall -> UpdateActions(highlighted = true) {
                UpdateButton(
                    text = stringResource(id = R.string.update_install),
                    onClick = { requestInstall(state) }
                )
            }
            is AppUpdateState.Error -> UpdateActions {
                if (state.errorType == AppUpdateError.RATE_LIMITED) {
                    UpdateTextButton(
                        text = stringResource(id = R.string.update_open_release_page),
                        onClick = onOpenReleasePage
                    )
                }
                UpdateTextButton(
                    text = stringResource(id = R.string.retry),
                    onClick = if (state.release != null) onDownload else onCheckForUpdates
                )
            }
            AppUpdateState.Checking,
            AppUpdateState.Idle,
            AppUpdateState.UpToDate -> Unit
        }
    }
}

/** The row's second line: what the checker is doing or what the user can do about it. */
@Composable
private fun AppUpdateState.summary(context: Context): String = when (this) {
    AppUpdateState.Idle -> stringResource(id = R.string.update_check_for_updates)
    AppUpdateState.Checking -> stringResource(id = R.string.update_checking)
    AppUpdateState.UpToDate -> stringResource(id = R.string.update_up_to_date)
    is AppUpdateState.Available -> release.availableSummary(context)
    is AppUpdateState.Downloading -> if (totalBytes > 0) {
        stringResource(id = R.string.update_downloading, (progressFraction * 100).roundToInt())
    } else {
        // No known size: the bar is indeterminate, so a percentage would be a made-up "0%".
        stringResource(id = R.string.update_downloading_unknown)
    }
    is AppUpdateState.ReadyToInstall ->
        stringResource(id = R.string.update_ready_to_install, release.version.toString())
    is AppUpdateState.Error -> stringResource(id = errorType.messageResourceId)
}

@Composable
private fun AppRelease.availableSummary(context: Context): String = if (assetSize > 0) {
    stringResource(
        id = R.string.update_available_with_size,
        version.toString(),
        Formatter.formatShortFileSize(context, assetSize)
    )
} else {
    stringResource(id = R.string.update_available, version.toString())
}

/** The actions sit under the text, right-aligned, on the highlighted card. */
@Composable
private fun UpdateActions(highlighted: Boolean = false, content: @Composable () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = if (highlighted) zedMoviesTheme.spacing.small else 0.dp),
        horizontalArrangement = Arrangement.End,
        verticalAlignment = Alignment.CenterVertically
    ) {
        content()
    }
}

@Composable
private fun UpdateButton(text: String, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        shape = zedMoviesTheme.shapes.smallMedium,
        colors = ButtonDefaults.buttonColors(
            containerColor = zedMoviesTheme.colors.accent,
            contentColor = zedMoviesTheme.colors.primary
        ),
        contentPadding = PaddingValues(
            horizontal = zedMoviesTheme.spacing.medium,
            vertical = zedMoviesTheme.spacing.extraSmall
        )
    ) {
        Text(text = text, style = zedMoviesTheme.typography.semiBold.h5)
    }
}

@Composable
private fun UpdateTextButton(text: String, onClick: () -> Unit) {
    TextButton(
        onClick = onClick,
        colors = ButtonDefaults.textButtonColors(contentColor = zedMoviesTheme.colors.accent)
    ) {
        Text(text = text, style = zedMoviesTheme.typography.semiBold.h5)
    }
}

private val AppUpdateError.messageResourceId: Int
    get() = when (this) {
        AppUpdateError.OFFLINE -> R.string.update_error_offline
        AppUpdateError.RATE_LIMITED -> R.string.update_error_rate_limited
        AppUpdateError.NOT_FOUND -> R.string.update_error_not_found
        AppUpdateError.SERVER -> R.string.update_error_server
        AppUpdateError.INVALID_RELEASE -> R.string.update_error_invalid_release
        AppUpdateError.DOWNLOAD_FAILED -> R.string.update_error_download
        AppUpdateError.STORAGE -> R.string.update_error_storage
    }

/**
 * Whether the cached APK is still there and whole: Android may empty the app's cache directory
 * while the app is in the background, which must not end in the installer's parse error.
 */
private fun AppUpdateState.ReadyToInstall.hasInstallableApk(): Boolean =
    apkFile.isFile &&
        apkFile.length() > 0 &&
        (release.assetSize <= 0 || apkFile.length() == release.assetSize)

private const val HighlightContainerAlpha = 0.7f
private const val ProgressTrackAlpha = 0.25f
