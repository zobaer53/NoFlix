package com.zobaer53.zedmovies.crash

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

private val environment = CrashEnvironment("1.0.0", 10000, "Maker Model", "16", 36)
private val redactor = CrashRedactor(emptyList(), emptyList())

private fun exit(reason: ExitReason, time: Long) = ProcessExit(reason, time, 100, 0, null, 0, 0) { null }

class CrashStoreTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val store by lazy { CrashStore(File(folder.root, "crash")) }

    private fun crash(time: Long) = formatCrash(time, environment, "main", "Boom $time", redactor)

    private fun add(vararg exits: ProcessExit, since: Long = 0) =
        store.addExits(exits.toList(), since, environment, redactor)

    @Test
    fun aCrashIsPendingUntilSeen() {
        assertNull(store.unseen())
        store.save(crash(10))

        val pending = store.unseen()!!
        assertEquals(10L, pending.time)
        store.markSeen(pending)

        assertNull(store.unseen())
        assertEquals(10L, store.last()?.time)
        store.save(crash(20))
        assertEquals(20L, store.unseen()?.time)
    }

    @Test
    fun recentCrashesOnly() {
        store.save(crash(1_000))

        assertEquals(1_000L, store.recent(now = 1_500, maxAgeMillis = 500)?.time)
        assertNull(store.recent(now = 1_501, maxAgeMillis = 500))
    }

    @Test
    fun eachExitIsReportedOnce() {
        add(exit(ExitReason.ANR, 50))
        store.markSeen(store.unseen()!!)

        add(exit(ExitReason.ANR, 50))

        assertNull(store.unseen())
    }

    @Test
    fun exitsBeforeTheInstalledVersionAreIgnored() {
        add(exit(ExitReason.ANR, 50), since = 60)

        assertNull(store.last())
    }

    @Test
    fun anUnseenCrashIsKeptUnderANewerExit() {
        store.save(crash(1_000))

        add(exit(ExitReason.NATIVE_CRASH, 500_000))

        val pending = store.unseen()!!
        assertEquals(500_000L, pending.time)
        assertTrue(pending.text.contains("NATIVE_CRASH"))
        assertTrue(pending.text.contains("Boom 1000"))
    }

    @Test
    fun theExitOfAHandledCrashAddsNothing() {
        store.save(crash(1_000_000))
        store.markSeen(store.unseen()!!)

        add(exit(ExitReason.CRASH, 1_000_200))

        assertNull(store.unseen())
    }
}
