package com.zobaer53.zedmovies.ui.settings

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.res.Resources
import android.net.Uri
import android.os.Build
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.content.FileProvider
import androidx.core.content.getSystemService
import com.zobaer53.zedmovies.BuildConfig
import com.zobaer53.zedmovies.R
import com.zobaer53.zedmovies.crash.CrashRecorder
import com.zobaer53.zedmovies.crash.StoredCrash
import com.zobaer53.zedmovies.crash.emailExcerpt

internal const val BUG_REPORT_EMAIL = "hossain.zobaer11858@gmail.com"
internal const val BUY_ME_A_COFFEE_URL = "https://buymeacoffee.com/zobaer53"

/**
 * Opens the user's email app with a bug report to the developer, pre-filled with a short template
 * and the device details; with a [crash], also the start of its log, the whole of it attached.
 * Without an email app, copies the address and returns false.
 */
internal fun Context.sendBugReport(crash: StoredCrash? = null): Boolean {
    val subject = getString(R.string.bug_report_subject, BuildConfig.VERSION_NAME)
    val report = getString(R.string.bug_report_template) + "\n\n" + getString(
        R.string.bug_report_device_info,
        Build.MANUFACTURER,
        Build.MODEL,
        Build.VERSION.RELEASE,
        Build.VERSION.SDK_INT,
        BuildConfig.VERSION_NAME,
        BuildConfig.VERSION_CODE,
        appLanguageForReport()
    )
    val body = if (crash == null) report else "$report\n\n--- Last crash ---\n${emailExcerpt(crash.text)}"
    if (crash != null && sendWithLog(subject, body)) return true
    // Subject and body both in the mailto: URI and as extras: email apps read one or the other.
    val uri = Uri.parse("mailto:$BUG_REPORT_EMAIL?subject=${Uri.encode(subject)}&body=${Uri.encode(body)}")
    val intent = Intent(Intent.ACTION_SENDTO, uri)
        .putExtra(Intent.EXTRA_EMAIL, arrayOf(BUG_REPORT_EMAIL))
        .putExtra(Intent.EXTRA_SUBJECT, subject)
        .putExtra(Intent.EXTRA_TEXT, body)
    return startOrCopy(intent, BUG_REPORT_EMAIL)
}

/** An e-mail with the crash log attached, offered by e-mail apps only. False without one. */
private fun Context.sendWithLog(subject: String, body: String): Boolean = try {
    val log = FileProvider.getUriForFile(this, "$packageName.fileprovider", CrashRecorder.reportFile(this))
    val intent = Intent(Intent.ACTION_SEND)
        .setType("text/plain")
        .putExtra(Intent.EXTRA_EMAIL, arrayOf(BUG_REPORT_EMAIL))
        .putExtra(Intent.EXTRA_SUBJECT, subject)
        .putExtra(Intent.EXTRA_TEXT, body)
        .putExtra(Intent.EXTRA_STREAM, log)
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    intent.clipData = ClipData.newRawUri(null, log)
    intent.selector = Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:"))
    startActivity(intent)
    true
} catch (_: ActivityNotFoundException) {
    false
} catch (_: IllegalArgumentException) {
    // The log is gone, so there is nothing to share.
    false
}

/** Opens the Buy Me a Coffee page. Without a browser, copies the link and returns false. */
internal fun Context.openBuyMeACoffee(): Boolean =
    startOrCopy(Intent(Intent.ACTION_VIEW, Uri.parse(BUY_ME_A_COFFEE_URL)), BUY_ME_A_COFFEE_URL)

private fun Context.startOrCopy(intent: Intent, fallbackText: String): Boolean = try {
    startActivity(intent)
    true
} catch (_: ActivityNotFoundException) {
    getSystemService<ClipboardManager>()?.setPrimaryClip(
        ClipData.newPlainText(getString(R.string.app_name), fallbackText)
    )
    false
}

private fun appLanguageForReport(): String {
    val tags = AppCompatDelegate.getApplicationLocales().toLanguageTags()
    val systemLocale = Resources.getSystem().configuration.locales[0]
    return tags.ifEmpty { "system (${systemLocale.toLanguageTag()})" }
}
