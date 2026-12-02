package com.zobaer53.zedmovies.ui.settings

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.core.content.FileProvider
import androidx.core.net.toUri
import java.io.File

/**
 * Hands a downloaded APK to Android's own package installer.
 *
 * The app can't install it itself, and shouldn't: Android asks the user to allow this app to
 * install apps first ("install unknown apps"), then shows its installer screen with the APK,
 * the version and the permissions. Nothing here installs anything silently.
 */
internal object AppUpdateInstaller {

    /** Whether the user has already allowed NoFlix to install apps. */
    fun canInstall(context: Context): Boolean = context.packageManager.canRequestPackageInstalls()

    /**
     * Opens this app's "install unknown apps" settings page, where the user turns the permission
     * on. Returns false when no settings app handles the intent.
     */
    fun openPermissionSettings(context: Context): Boolean = context.startActivityOrFalse(
        Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, packageUri(context))
    )

    /**
     * Starts the system installer for [apkFile] (from [androidx.core.content.FileProvider], so it
     * only shares that one file). Returns false when no installer handles APKs.
     */
    fun install(context: Context, apkFile: File): Boolean {
        val apkUri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", apkFile)
        val intent = Intent(Intent.ACTION_VIEW)
            .setDataAndType(apkUri, ApkMimeType)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return context.startActivityOrFalse(intent)
    }

    private fun packageUri(context: Context): Uri = "package:${context.packageName}".toUri()

    /**
     * A context that isn't an Activity (or an activity that has already finished) needs
     * FLAG_ACTIVITY_NEW_TASK to start one.
     */
    private fun Context.startActivityOrFalse(intent: Intent): Boolean {
        val launchIntent = if (this is Activity) intent else {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return try {
            startActivity(launchIntent)
            true
        } catch (notFound: ActivityNotFoundException) {
            false
        }
    }

    private const val ApkMimeType = "application/vnd.android.package-archive"
}
