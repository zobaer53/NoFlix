package com.zobaer53.zedmovies.crash

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private val environment = CrashEnvironment("3.1.4", 30104, "Google Pixel", "16", 36)
private val redactor = CrashRedactor(
    origins = listOf("https://fakesite.example", "", "https://dl.othername.test/api"),
    siteNames = listOf("fakesite", "")
)

private fun exit(
    reason: ExitReason,
    time: Long,
    importance: Int = 100,
    description: String? = null,
    trace: ByteArray? = null,
    status: Int = 0
) = ProcessExit(reason, time, importance, status, description, 10, 20) { trace?.inputStream() }

class CrashReportTest {
    @Test
    fun crashReportHasDeviceThreadAndCauseChain() {
        val error = IllegalStateException("outer", RuntimeException("inner"))
        val report = formatCrash(1_000, environment, "main", error.stackTraceToString(), redactor)

        assertEquals(1_000L, crashTimeOf(report))
        assertTrue(report.contains("App: 3.1.4 (30104)"))
        assertTrue(report.contains("Device: Google Pixel"))
        assertTrue(report.contains("Android: 16 (API 36)"))
        assertTrue(report.contains("Thread: main"))
        assertTrue(report.contains("Caused by: java.lang.RuntimeException: inner"))
    }

    @Test
    fun redactsUrlsHostsAndAddresses() {
        val text = listOf(
            "GET https://cdn.thing.net/a/b?c=1 failed",
            "wss://thing.net/socket",
            "Unable to resolve host \"thing.net\": No address",
            "Failed to connect to thing.net/93.184.216.34:443",
            "peer 10.0.0.1:8080 and [2001:db8::1]:443",
            "proxy.thing.net:3128",
            "blocked by fakesite.example",
            "mirror FakeSite.to and www.fakesite.co.uk and WWW.FAKESITE.CO.UK",
            "see dl.othername.test and v2.dl.othername.test."
        ).joinToString("\n")

        val redacted = redactor.redact(text)

        listOf("thing.net", "93.184", "10.0.0.1", "2001:db8", "fakesite", "othername").forEach {
            assertFalse("$it in $redacted", redacted.contains(it, ignoreCase = true))
        }
        assertTrue(redacted.contains("GET <url> failed"))
    }

    @Test
    fun redactionLeavesStackFramesAndVersionsAlone() {
        val frames = "\tat com.zobaer53.zedmovies.Foo\$bar.invoke(Foo.kt:12)\n" +
            "\tat android.os.Looper.loop(Looper.java:288)\n" +
            "WebView 145.0.7632.45 java.io.IOException"

        assertEquals(frames, redactor.redact(frames))
    }

    @Test
    fun siteNamesAreRedactedAsHostsOrWholeWords() {
        // Made-up names that are also parts of ordinary identifiers.
        val sites = CrashRedactor(
            origins = listOf("https://draw.example", "https://lay.example", "https://api.inset.test"),
            siteNames = listOf("draw", "lay")
        )
        val frames = listOf(
            "\tat androidx.compose.foundation.layout.WindowInsets_androidKt.getSafeDrawing(WindowInsets.android.kt:12)",
            "\tat androidx.compose.ui.draw.DrawModifierKt.drawBehind(DrawModifier.kt:3)",
            "\tat androidx.compose.ui.layout.LayoutKt.Layout(Layout.kt:80)",
            "\tat com.zobaer53.zedmovies.ui.home.HomeViewModel\$draw\$1.invokeSuspend(HomeViewModel.kt:40)",
            "\tat kotlinx.coroutines.DispatchedTask.run(DispatchedTask.kt:108)",
            "\tat a.draw.lay(Unknown Source:2)",
            "java.lang.IllegalStateException: Layout draw_pass drawable relay inset api.inset.other"
        ).joinToString("\n")

        assertEquals(frames, sites.redact(frames))

        listOf(
            "https://draw.xyz/a/b",
            "draw.cc",
            "www.draw.to",
            "cdn.lay.net/x",
            "Unable to resolve host \"draw.net\"",
            "blocked by lay.",
            "api.inset.test refused"
        ).forEach {
            val redacted = sites.redact(it)
            assertTrue("$it -> $redacted", redacted.contains("<url>"))
            assertFalse("$it -> $redacted", Regex("draw|lay|inset").containsMatchIn(redacted))
        }
    }

    @Test(timeout = 10_000)
    fun redactionOfLongTokensIsLinear() {
        listOf("a", "a.", "a-", "a.a-", "[:", "1.").forEach { unit ->
            val token = unit.repeat(200_000 / unit.length)

            assertEquals(token, redactor.redact(token))
        }
    }

    @Test
    fun trimsTheMiddleAndTheEmailExcerpt() {
        val trimmed = trimMiddle("a".repeat(100) + "b".repeat(100), 20)
        assertTrue(trimmed.startsWith("a".repeat(10)))
        assertTrue(trimmed.endsWith("b".repeat(10)))
        assertTrue(trimmed.length < 60)

        val excerpt = emailExcerpt((1..200).joinToString("\n") { "line $it" })
        assertEquals(81, excerpt.lines().size)
        assertTrue(excerpt.contains("line 80\n"))
        assertTrue(emailExcerpt("x".repeat(50_000)).length < 8_100)
    }

    @Test
    fun nativeCrashIsReportedWithoutTheTombstone() {
        val report = formatExit(
            exit(ExitReason.NATIVE_CRASH, 5, description = "crash", trace = byteArrayOf(1, 2, 3), status = 11),
            environment,
            redactor
        )

        assertTrue(report.contains("Exit: NATIVE_CRASH\nStatus: 11\n"))
        assertTrue(report.contains("Importance: 100, PSS: 10 KB, RSS: 20 KB"))
        assertTrue(report.endsWith("Description: crash\n"))
    }

    @Test
    fun hugeAnrTracesAreTrimmed() {
        val huge = ByteArray(1_000_000) { 'a'.code.toByte() }

        val anr = formatExit(exit(ExitReason.ANR, 5, trace = huge), environment, redactor)
        assertTrue(anr.contains("[trace trimmed]"))
        assertTrue(anr.length < 200_000)
    }

    @Test
    fun exitDescriptionIsRedacted() {
        val report = formatExit(
            exit(ExitReason.ANR, 5, description = "waiting on https://thing.net/x"),
            environment,
            redactor
        )

        assertTrue(report.contains("Description: waiting on <url>"))
    }

    @Test
    fun selectsNewCrashesOnly() {
        val exits = listOf(
            exit(ExitReason.ANR, 100),
            exit(ExitReason.NATIVE_CRASH, 300),
            exit(ExitReason.OTHER, 400),
            exit(ExitReason.LOW_MEMORY, 500, importance = 400),
            exit(ExitReason.LOW_MEMORY, 600, importance = 100),
            exit(ExitReason.INITIALIZATION_FAILURE, 200)
        )

        assertEquals(listOf(600L, 300L, 200L), selectExits(exits, since = 100, handledAt = null).map { it.time })
    }

    @Test
    fun skipsTheJavaCrashTheHandlerAlreadyWrote() {
        val exits = listOf(exit(ExitReason.CRASH, 1_000_500))

        assertTrue(selectExits(exits, since = 0, handledAt = 1_000_000).isEmpty())
        assertEquals(1, selectExits(exits, since = 0, handledAt = null).size)
        assertEquals(1, selectExits(exits, since = 0, handledAt = 1).size)
    }

    @Test
    fun timeIsOnlyReadFromAReport() {
        assertNull(crashTimeOf("garbage"))
    }
}
