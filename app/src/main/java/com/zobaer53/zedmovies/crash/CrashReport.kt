package com.zobaer53.zedmovies.crash

import java.io.InputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.math.abs

/** A saved crash log. [time] is when the app crashed, in epoch milliseconds. */
internal data class StoredCrash(val time: Long, val text: String)

/** The app and device a crash happened on. */
internal data class CrashEnvironment(
    val versionName: String,
    val versionCode: Int,
    val device: String,
    val androidRelease: String,
    val sdk: Int
)

/** Why Android ended an earlier process (ApplicationExitInfo), for the reasons worth reporting. */
internal enum class ExitReason { CRASH, NATIVE_CRASH, ANR, LOW_MEMORY, INITIALIZATION_FAILURE, OTHER }

internal class ProcessExit(
    val reason: ExitReason,
    val time: Long,
    /** RunningAppProcessInfo's IMPORTANCE_*: the lower, the more the user was looking at it. */
    val importance: Int,
    val description: String?,
    val pssKb: Long,
    val rssKb: Long,
    /** The ANR trace (text) or native tombstone (protobuf), where Android kept one. */
    val openTrace: () -> InputStream?
)

private const val ImportanceVisible = 200
private const val MaxExits = 3
private const val MaxStackChars = 100_000
private const val MaxAnrBytes = 150_000
private const val MaxTombstoneBytes = 256 * 1024
internal const val MaxReportChars = 600_000
private const val TombstoneMarker = "--- Native tombstone (protobuf, base64) ---"
private const val TimePrefix = "Crashed-At: "

/** Same crash seen by the exception handler and by Android's exit record. */
private val SameCrashWindowMillis = TimeUnit.MINUTES.toMillis(1)

/**
 * The exits after [since] that the user would call a crash, newest first. Android also kills apps
 * in the background to free memory, which is routine, so a low-memory kill only counts while the
 * app was on screen. A Java crash [handledAt] already wrote down is left out.
 */
internal fun selectExits(exits: List<ProcessExit>, since: Long, handledAt: Long?): List<ProcessExit> =
    exits
        .filter { it.time > since && it.reason != ExitReason.OTHER }
        .filterNot { it.reason == ExitReason.LOW_MEMORY && it.importance > ImportanceVisible }
        .filterNot {
            it.reason == ExitReason.CRASH && handledAt != null &&
                abs(it.time - handledAt) < SameCrashWindowMillis
        }
        .sortedByDescending { it.time }
        .take(MaxExits)

private fun formatTime(time: Long): String =
    SimpleDateFormat("yyyy-MM-dd HH:mm:ss Z", Locale.US).format(Date(time))

private fun header(time: Long, environment: CrashEnvironment) = buildString {
    appendLine("$TimePrefix$time (${formatTime(time)})")
    appendLine("App: ${environment.versionName} (${environment.versionCode})")
    appendLine("Device: ${environment.device}")
    appendLine("Android: ${environment.androidRelease} (API ${environment.sdk})")
}

/** The report of an uncaught exception. [stackTrace] includes the cause chain. */
internal fun formatCrash(
    time: Long,
    environment: CrashEnvironment,
    threadName: String,
    stackTrace: String,
    redactor: CrashRedactor
): String = header(time, environment) + "Thread: $threadName\n\n" +
    trimMiddle(redactor.redact(stackTrace), MaxStackChars)

/** The report of one of Android's exit records. */
internal fun formatExit(
    exit: ProcessExit,
    environment: CrashEnvironment,
    redactor: CrashRedactor
): String = buildString {
    append(header(exit.time, environment))
    appendLine("Exit: ${exit.reason}")
    appendLine("Importance: ${exit.importance}, PSS: ${exit.pssKb} KB, RSS: ${exit.rssKb} KB")
    exit.description?.let { appendLine("Description: ${redactor.redact(it)}") }
    when (exit.reason) {
        ExitReason.ANR -> readTrace(exit, MaxAnrBytes)?.let { (bytes, complete) ->
            appendLine()
            appendLine(redactor.redact(String(bytes, Charsets.UTF_8)))
            if (!complete) appendLine("[trace trimmed]")
        }

        ExitReason.NATIVE_CRASH -> readTrace(exit, MaxTombstoneBytes)?.let { (bytes, complete) ->
            appendLine()
            if (complete) {
                appendLine(TombstoneMarker)
                appendLine(java.util.Base64.getMimeEncoder().encodeToString(redactor.redact(bytes)))
            } else {
                appendLine("[tombstone over ${MaxTombstoneBytes / 1024} KB, left out]")
            }
        }

        else -> Unit
    }
}

/** Up to [limit] bytes of the trace and whether that was all of it; null without a trace. */
private fun readTrace(exit: ProcessExit, limit: Int): Pair<ByteArray, Boolean>? = try {
    exit.openTrace()?.use { input ->
        val buffer = ByteArray(limit + 1)
        var size = 0
        while (size < buffer.size) {
            val read = input.read(buffer, size, buffer.size - size)
            if (read < 0) break
            size += read
        }
        if (size == 0) null else buffer.copyOf(minOf(size, limit)) to (size <= limit)
    }
} catch (_: Exception) {
    null
}

/** Keeps the start and the end: the top frames and the last "Caused by". */
internal fun trimMiddle(text: String, maxChars: Int): String {
    if (text.length <= maxChars) return text
    val half = maxChars / 2
    return text.take(half) + "\n[…trimmed…]\n" + text.takeLast(half)
}

/** The part of a report that goes in the e-mail's body; the attached file has all of it. */
internal fun emailExcerpt(report: String, maxLines: Int = 80, maxChars: Int = 8_000): String {
    val lines = report.substringBefore(TombstoneMarker).trimEnd().lines()
    val excerpt = lines.take(maxLines).joinToString("\n")
    return when {
        excerpt.length > maxChars -> excerpt.take(maxChars) + "\n[…]"
        lines.size > maxLines -> "$excerpt\n[…]"
        else -> excerpt
    }
}

/** When the crash in a saved report happened, from its first line. */
internal fun crashTimeOf(report: String): Long? = report
    .takeIf { it.startsWith(TimePrefix) }
    ?.substring(TimePrefix.length)
    ?.takeWhile { it.isDigit() }
    ?.toLongOrNull()
