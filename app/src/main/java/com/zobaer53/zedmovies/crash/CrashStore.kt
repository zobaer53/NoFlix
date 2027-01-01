package com.zobaer53.zedmovies.crash

import java.io.File

/** The last crash log in [directory] and what has already been shown of it. */
internal class CrashStore(private val directory: File) {
    val reportFile = File(directory, "last_crash.txt")
    private val seenFile = File(directory, "seen")
    private val exitTimeFile = File(directory, "last_exit_time")

    fun save(report: String) = write(reportFile, report.take(MaxReportChars))

    fun last(): StoredCrash? {
        val text = reportFile.takeIf { it.isFile }?.readText() ?: return null
        return crashTimeOf(text)?.let { StoredCrash(it, text) }
    }

    /** The last crash if the user hasn't answered the prompt for it yet. */
    fun unseen(): StoredCrash? = last()?.takeIf { it.time != readTime(seenFile) }

    fun markSeen(crash: StoredCrash) = write(seenFile, crash.time.toString())

    /** The last crash if it happened within [maxAgeMillis] before [now]. */
    fun recent(now: Long, maxAgeMillis: Long): StoredCrash? =
        last()?.takeIf { now - it.time <= maxAgeMillis }

    /**
     * Adds what Android recorded about earlier processes, each exit once. [since] is used the
     * first time, when nothing has been reported yet. A crash the user hasn't seen is kept above
     * the newer ones.
     */
    fun addExits(
        exits: List<ProcessExit>,
        since: Long,
        environment: CrashEnvironment,
        redactor: CrashRedactor
    ) {
        val reportedUpTo = readTime(exitTimeFile) ?: since
        val newest = exits.maxOfOrNull { it.time } ?: return
        if (newest <= reportedUpTo) return
        val selected = selectExits(exits, reportedUpTo, handledAt = last()?.time)
        if (selected.isNotEmpty()) {
            val added = selected.joinToString("\n") { formatExit(it, environment, redactor) }
            val unseen = unseen()
            // The first line dates the whole report, so the newest crash goes on top.
            save(if (unseen == null) added else "$added\n=== Earlier ===\n${unseen.text}")
        }
        write(exitTimeFile, newest.toString())
    }

    private fun readTime(file: File): Long? =
        file.takeIf { it.isFile }?.readText()?.trim()?.toLongOrNull()

    /** Through a temporary file, so a process dying halfway never leaves half a file. */
    private fun write(file: File, text: String) {
        directory.mkdirs()
        val temporary = File(directory, "${file.name}.tmp")
        temporary.writeText(text)
        if (!temporary.renameTo(file)) temporary.delete()
    }
}
