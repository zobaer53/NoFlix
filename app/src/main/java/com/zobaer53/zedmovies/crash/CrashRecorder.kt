package com.zobaer53.zedmovies.crash

import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.content.Context
import android.os.Build
import android.util.Log
import androidx.annotation.RequiresApi
import com.zobaer53.zedmovies.BuildConfig
import com.zobaer53.zedmovies.ui.webview.ALT_STREAM_SITE_NAME
import com.zobaer53.zedmovies.ui.webview.STREAM_SITE_NAME
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * Writes down why the app crashed, in filesDir/crash, for the next launch to offer to e-mail:
 * uncaught exceptions as they happen, and on Android 11+ the native crashes, ANRs and low-memory
 * kills that only Android sees. Web addresses are removed before anything is saved.
 * Everything but [install] reads or writes files: call it off the main thread.
 */
object CrashRecorder {
    private const val Tag = "NoFlixCrash"
    private val RecentMillis = TimeUnit.DAYS.toMillis(7)

    private val redactor by lazy {
        CrashRedactor(
            origins = listOf(
                BuildConfig.STREAM_BASE_URL,
                BuildConfig.ALT_STREAM_BASE_URL,
                BuildConfig.ALT_DOWNLOAD_API_URL
            ),
            // Not the download API's: its labels are ordinary words.
            siteNames = listOf(STREAM_SITE_NAME, ALT_STREAM_SITE_NAME)
        )
    }

    private var installed = false

    /** Records uncaught exceptions, then hands them to the handler that was there before. */
    fun install(context: Context) {
        if (installed) return
        installed = true
        val directory = File(context.filesDir, "crash")
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            try {
                CrashStore(directory).save(
                    formatCrash(
                        time = System.currentTimeMillis(),
                        environment = environment(),
                        threadName = thread.name,
                        stackTrace = error.stackTraceToString(),
                        redactor = redactor
                    )
                )
            } catch (_: Throwable) {
                // Nothing may keep the crash from reaching the system (not even out of memory).
            } finally {
                previous?.uncaughtException(thread, error)
            }
        }
    }

    /** The crash to ask the user about, if any. */
    internal fun pending(context: Context): StoredCrash? = read(context) { unseen() }

    /** The last crash of the past week, for a bug report. */
    internal fun recent(context: Context): StoredCrash? =
        read(context) { recent(System.currentTimeMillis(), RecentMillis) }

    internal fun markSeen(context: Context, crash: StoredCrash) {
        read(context) { markSeen(crash) }
    }

    internal fun reportFile(context: Context): File = store(context).reportFile

    private fun store(context: Context) = CrashStore(File(context.filesDir, "crash"))

    @Synchronized
    private fun <T> read(context: Context, block: CrashStore.() -> T): T? = try {
        val store = store(context)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) addExits(context, store)
        store.block()
    } catch (e: Exception) {
        Log.w(Tag, "Couldn't read the crash log", e)
        null
    }

    @RequiresApi(Build.VERSION_CODES.R)
    private fun addExits(context: Context, store: CrashStore) {
        try {
            val exits = context.getSystemService(ActivityManager::class.java)
                .getHistoricalProcessExitReasons(context.packageName, 0, 16)
                .map { it.toProcessExit() }
            // The first time, only crashes of the installed version.
            val installedAt = context.packageManager
                .getPackageInfo(context.packageName, 0).lastUpdateTime
            store.addExits(exits, since = installedAt, environment(), redactor)
        } catch (e: Exception) {
            Log.w(Tag, "Couldn't read the exit reasons", e)
        }
    }

    @RequiresApi(Build.VERSION_CODES.R)
    private fun ApplicationExitInfo.toProcessExit() = ProcessExit(
        reason = when (reason) {
            ApplicationExitInfo.REASON_CRASH -> ExitReason.CRASH
            ApplicationExitInfo.REASON_CRASH_NATIVE -> ExitReason.NATIVE_CRASH
            ApplicationExitInfo.REASON_ANR -> ExitReason.ANR
            ApplicationExitInfo.REASON_LOW_MEMORY -> ExitReason.LOW_MEMORY
            ApplicationExitInfo.REASON_INITIALIZATION_FAILURE -> ExitReason.INITIALIZATION_FAILURE
            else -> ExitReason.OTHER
        },
        time = timestamp,
        importance = importance,
        status = status,
        description = description,
        pssKb = pss,
        rssKb = rss,
        openTrace = { traceInputStream }
    )

    private fun environment() = CrashEnvironment(
        versionName = BuildConfig.VERSION_NAME,
        versionCode = BuildConfig.VERSION_CODE,
        device = "${Build.MANUFACTURER} ${Build.MODEL}",
        androidRelease = Build.VERSION.RELEASE,
        sdk = Build.VERSION.SDK_INT
    )
}
