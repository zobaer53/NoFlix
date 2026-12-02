package com.zobaer53.zedmovies.data.repository

import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import com.zobaer53.zedmovies.data.network.api.GitHubApi
import com.zobaer53.zedmovies.data.update.UpdateCache
import com.zobaer53.zedmovies.domain.model.update.AppRelease
import com.zobaer53.zedmovies.domain.model.update.AppUpdateState
import com.zobaer53.zedmovies.domain.model.update.AppVersion
import java.io.IOException
import java.net.InetSocketAddress
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/**
 * The download's lifecycle against a local HTTP server: cancelling really aborts the request and
 * leaves no partial file behind, a download started right after a cancel still works, and a check
 * never disturbs one in progress.
 *
 * The server throttles its first response so a test can cancel mid-download, and one endpoint
 * stalls after its first chunk so a cancel has to close the socket rather than wait out the read
 * timeout; later responses are instant, which is what makes the "download again" test fast.
 */
class AppUpdateRepositoryImplTest {

    @get:Rule
    val temporaryFolder = TemporaryFolder()

    private lateinit var server: HttpServer
    private lateinit var serverExecutor: ExecutorService
    private lateinit var cache: UpdateCache
    private lateinit var repository: AppUpdateRepositoryImpl
    private lateinit var release: AppRelease
    private val dispatcher = Executors.newCachedThreadPool().asCoroutineDispatcher()
    private val slowFirstRequest = AtomicBoolean(true)
    private val stallFirstRequest = AtomicBoolean(true)
    private val apkBytes = ByteArray(ApkSizeBytes) { (it % 251).toByte() }

    @Before
    fun setUp() {
        cache = UpdateCache(temporaryFolder.newFolder(UpdateCache.DIRECTORY_NAME))
        serverExecutor = Executors.newCachedThreadPool()
        server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
            executor = serverExecutor
            createContext("/$ApkName", ::serveApk)
            createContext("/$StalledApkName", ::serveStalledApk)
            start()
        }
        release = AppRelease(
            version = AppVersion.parse("99.0.0")!!,
            tagName = "99.0.0",
            name = "NoFlix 99.0.0",
            body = "",
            htmlUrl = "",
            assetUrl = "http://127.0.0.1:${server.address.port}/$ApkName",
            assetSize = ApkSizeBytes.toLong()
        )
        repository = AppUpdateRepositoryImpl(cache, GitHubApi(), dispatcher)
    }

    @After
    fun tearDown() {
        repository.cancelDownload()
        // The cancelled job deletes its partial file on its own thread: let it finish first.
        runCatching { awaitState { it !is AppUpdateState.Downloading } }
        server.stop(0)
        serverExecutor.shutdownNow()
        dispatcher.close()
    }

    @Test
    fun `cancel stops the download and returns to available`() {
        val tempFile = cache.tempFile(release)
        repository.startDownload(release)
        awaitState { it is AppUpdateState.Downloading && it.downloadedBytes > 0 }
        assertTrue("the download never created its partial file", tempFile.isFile)

        val cancelledAt = System.currentTimeMillis()
        repository.cancelDownload()

        // Both the state and the partial file: the UI flips at once, the file goes as the job ends.
        val state = awaitState(CancelTimeoutMillis) { it is AppUpdateState.Available && !tempFile.exists() }
        val elapsedMillis = System.currentTimeMillis() - cancelledAt

        assertEquals(AppUpdateState.Available(release), state)
        assertTrue("cancelling took $elapsedMillis ms", elapsedMillis < CancelTimeoutMillis)
        assertFalse("the partial file must be deleted", tempFile.exists())
        assertNull(cache.cachedApk(release))
    }

    @Test
    fun `a download started right after a cancel finishes cleanly`() {
        repository.startDownload(release)
        awaitState { it is AppUpdateState.Downloading && it.downloadedBytes > 0 }
        repository.cancelDownload()
        awaitState(CancelTimeoutMillis) { !cache.tempFile(release).exists() }
        assertEquals(AppUpdateState.Available(release), repository.state.value)

        // The same release again, from the state the cancel left behind: the previous job may
        // still be cleaning up, and the two must never write to the same .tmp file.
        repository.downloadUpdate()

        val ready = awaitState { it is AppUpdateState.ReadyToInstall } as AppUpdateState.ReadyToInstall
        assertEquals(release, ready.release)
        assertTrue("the finished APK is missing", ready.apkFile.isFile)
        assertEquals(ApkSizeBytes.toLong(), ready.apkFile.length())
        assertArrayEquals(apkBytes, ready.apkFile.readBytes())
        assertFalse("the partial file was not moved into place", cache.tempFile(release).exists())
        assertEquals(ready, repository.state.value)
    }

    @Test
    fun `cancelling a stalled download aborts it and the next one takes the lock`() {
        val stalled = release.copy(assetUrl = "http://127.0.0.1:${server.address.port}/$StalledApkName")
        val tempFile = cache.tempFile(stalled)
        repository.startDownload(stalled)
        // The server sent its first chunk and then went silent, so the read in flight is blocked
        // in the socket: where a cancelled job alone would sit until the read timeout expired.
        awaitState { it is AppUpdateState.Downloading && it.downloadedBytes > 0 }
        assertTrue("the stalled download never wrote its partial file", tempFile.isFile)

        val cancelledAt = System.currentTimeMillis()
        repository.cancelDownload()
        // The UI flips synchronously, before the socket has even closed.
        assertEquals(AppUpdateState.Available(stalled), repository.state.value)

        // Straight into the next download, without waiting for the .tmp file to go: it has to
        // take the lock from the cancelled download, which only lets go once its socket closes.
        repository.downloadUpdate()

        val ready = awaitState(CancelTimeoutMillis) { it is AppUpdateState.ReadyToInstall }
            as AppUpdateState.ReadyToInstall
        val elapsedMillis = System.currentTimeMillis() - cancelledAt

        assertEquals(stalled, ready.release)
        assertTrue(
            "the cancelled download held the lock for $elapsedMillis ms",
            elapsedMillis < CancelTimeoutMillis
        )
        assertEquals(ApkSizeBytes.toLong(), ready.apkFile.length())
        assertArrayEquals(apkBytes, ready.apkFile.readBytes())
        assertFalse("the partial file was not moved into place", cache.tempFile(stalled).exists())
        assertEquals(ready, repository.state.value)
    }

    @Test
    fun `a check does not disturb a download in progress`() = runBlocking {
        val tempFile = cache.tempFile(release)
        repository.startDownload(release)
        val downloading = awaitState { it is AppUpdateState.Downloading && it.downloadedBytes > 0 }
            as AppUpdateState.Downloading

        repository.checkForUpdate(quiet = false)

        val afterCheck = repository.state.value
        assertTrue(
            "the check replaced the download's state with $afterCheck",
            afterCheck is AppUpdateState.Downloading
        )
        afterCheck as AppUpdateState.Downloading
        assertEquals(release, afterCheck.release)
        assertTrue(
            "the check reset the download's progress",
            afterCheck.downloadedBytes >= downloading.downloadedBytes
        )
        assertTrue("the check deleted the partial file", tempFile.isFile)
        assertTrue(tempFile.length() > 0)

        repository.cancelDownload()
        awaitState(CancelTimeoutMillis) { !tempFile.exists() }
        assertEquals(AppUpdateState.Available(release), repository.state.value)
    }

    @Test
    fun `an evicted apk goes back to available`() {
        slowFirstRequest.set(false)
        repository.startDownload(release)
        val ready = awaitState { it is AppUpdateState.ReadyToInstall } as AppUpdateState.ReadyToInstall

        repository.revalidate()
        assertEquals(ready, repository.state.value)

        // Android may empty the app's cache directory while the app is in the background.
        assertTrue(ready.apkFile.delete())
        repository.revalidate()

        assertEquals(AppUpdateState.Available(release), repository.state.value)
    }

    /** Streams [apkBytes], slowly for the first request so a test can cancel in the middle. */
    private fun serveApk(exchange: HttpExchange) {
        serveFully(exchange, slow = slowFirstRequest.getAndSet(false))
    }

    private fun serveFully(exchange: HttpExchange, slow: Boolean) {
        try {
            exchange.sendResponseHeaders(HttpOk, ApkSizeBytes.toLong())
            exchange.responseBody.use { output ->
                var sent = 0
                while (sent < ApkSizeBytes) {
                    val length = minOf(ChunkSizeBytes, ApkSizeBytes - sent)
                    output.write(apkBytes, sent, length)
                    output.flush()
                    sent += length
                    if (slow) Thread.sleep(SlowChunkMillis)
                }
            }
        } catch (cancelled: IOException) {
            // The app cancelled the download and closed the connection: nothing left to send.
        }
    }

    /**
     * Sends one chunk and then goes silent until the client hangs up (or the test tears the
     * server down): the app's next read blocks in the socket, not on a timer.
     */
    private fun serveStalledApk(exchange: HttpExchange) {
        if (!stallFirstRequest.getAndSet(false)) {
            serveFully(exchange, slow = false)
            return
        }
        try {
            exchange.sendResponseHeaders(HttpOk, ApkSizeBytes.toLong())
            val output = exchange.responseBody
            output.write(apkBytes, 0, StalledChunkBytes)
            output.flush()
            while (true) Thread.sleep(StallPollMillis)
        } catch (closed: IOException) {
            // The client hung up, which is exactly what the test asserts.
        } catch (interrupted: InterruptedException) {
            Thread.currentThread().interrupt()
        }
    }

    /** Waits for the repository to settle in a state [predicate] accepts. */
    private fun awaitState(
        timeoutMillis: Long = DefaultTimeoutMillis,
        predicate: (AppUpdateState) -> Boolean
    ): AppUpdateState {
        val deadline = System.currentTimeMillis() + timeoutMillis
        while (System.currentTimeMillis() < deadline) {
            val state = repository.state.value
            if (predicate(state)) return state
            Thread.sleep(PollMillis)
        }
        throw AssertionError("State was ${repository.state.value} after $timeoutMillis ms")
    }

    private companion object {
        /** Big enough to see progress, small enough to serve quickly. */
        const val ApkSizeBytes = 512 * 1024
        const val ChunkSizeBytes = 8 * 1024
        const val SlowChunkMillis = 100L

        /** Enough to report progress before the server stalls, far short of the whole APK. */
        const val StalledChunkBytes = 256 * 1024
        const val StallPollMillis = 50L
        const val PollMillis = 10L
        const val DefaultTimeoutMillis = 10_000L
        const val CancelTimeoutMillis = 2_000L
        const val HttpOk = 200
        const val ApkName = "NoFlix.apk"
        const val StalledApkName = "stalled.apk"
    }
}
