package com.zobaer53.zedmovies.data.network.api

import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import com.zobaer53.zedmovies.domain.model.download.DownloadTarget
import java.io.IOException
import java.net.InetSocketAddress
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** The link list and the probe against a local HTTP server. */
class DownloadApiTest {

    private lateinit var server: HttpServer
    private lateinit var executor: ExecutorService
    private lateinit var api: DownloadApi
    private lateinit var base: String
    private var range: String? = null
    private val alternatingHits = AtomicInteger()
    private val quotaHits = AtomicInteger()

    @Before
    fun setUp() {
        executor = Executors.newCachedThreadPool()
        server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
            this.executor = this@DownloadApiTest.executor
            createContext("/video") {
                range = it.requestHeaders.getFirst("Range")
                it.reply(200, "video/x-matroska", "x")
            }
            createContext("/range-only") {
                if (it.requestHeaders.containsKey("Range")) {
                    it.reply(206, "video/mp4", "x")
                } else {
                    it.reply(403, "video/mp4", "x")
                }
            }
            createContext("/alternating") {
                val refused = alternatingHits.getAndIncrement() % 2 == 0
                it.reply(if (refused) 403 else 200, "video/mp4", "x")
            }
            createContext("/huge") {
                // A file that would take far longer than the probe's timeout to read.
                it.responseHeaders.add("Content-Type", "video/mp4")
                it.sendResponseHeaders(200, 40L * 1024 * 1024 * 1024)
                it.responseBody.write(1)
                it.responseBody.flush()
                Thread.sleep(5_000)
            }
            createContext("/quota") {
                quotaHits.incrementAndGet()
                it.reply(403, "application/json", """{"error":"download quota exceeded"}""")
            }
            createContext("/error-200") { it.reply(200, "application/json; charset=utf-8", "{}") }
            createContext("/redirect") {
                it.responseHeaders.add("Location", "/challenge")
                it.reply(307, "text/plain", "")
            }
            createContext("/challenge") { it.reply(200, "text/html; charset=UTF-8", "<html>") }
            createContext("/slow") {
                Thread.sleep(5_000)
                it.reply(206, "video/mp4", "x")
            }
            createContext("/movie/550") {
                it.reply(200, "application/json", """{"links":[{"url":"https://a.test/1","quality":1080}]}""")
            }
            createContext("/tv/1399/1/2") { it.reply(200, "application/json", """{"links":[]}""") }
            createContext("/movie/1") { it.reply(500, "text/plain", "no") }
            start()
        }
        base = "http://127.0.0.1:${server.address.port}"
        api = DownloadApi(base, probeTimeoutMillis = 1_000, retryDelayMillis = 10)
    }

    @After
    fun tearDown() {
        server.stop(0)
        executor.shutdownNow()
    }

    @Test
    fun `accepts a video answered to a plain GET, without reading it`() = runBlocking {
        assertTrue(api.isDownloadable("$base/video"))
        assertNull(range)
        assertTrue(api.isDownloadable("$base/huge"))
    }

    @Test
    fun `refuses a server that only answers range requests`() = runBlocking {
        assertFalse(api.isDownloadable("$base/range-only"))
        assertFalse(api.isStillDownloadable("$base/range-only"))
    }

    @Test
    fun `tries again before a download`() = runBlocking {
        assertTrue(api.isStillDownloadable("$base/alternating"))
        assertEquals(2, alternatingHits.get())
    }

    @Test
    fun `gives up on a dead link after three attempts`() = runBlocking {
        assertFalse(api.isStillDownloadable("$base/quota"))
        assertEquals(3, quotaHits.get())
    }

    @Test
    fun `refuses an exceeded quota, JSON and a browser check behind a redirect`() = runBlocking {
        assertFalse(api.isDownloadable("$base/quota"))
        assertFalse(api.isDownloadable("$base/error-200"))
        assertFalse(api.isDownloadable("$base/redirect"))
    }

    @Test
    fun `gives up on a slow server`() = runBlocking {
        assertFalse(api.isDownloadable("$base/slow"))
    }

    @Test
    fun `classifies responses`() {
        assertTrue(isFileResponse(200, "application/octet-stream"))
        assertTrue(isFileResponse(206, null))
        assertFalse(isFileResponse(429, "text/plain"))
        assertFalse(isFileResponse(206, "TEXT/HTML"))
        assertFalse(isFileResponse(200, "application/problem+json"))
    }

    @Test
    fun `asks for a movie or an episode`() = runBlocking {
        assertEquals("1080", api.getLinks(DownloadTarget.Movie(550)).single().quality)
        assertTrue(api.getLinks(DownloadTarget.Episode(1399, 1, 2)).isEmpty())
    }

    @Test
    fun `fails when the API does`() {
        assertThrows(IOException::class.java) {
            runBlocking { api.getLinks(DownloadTarget.Movie(1)) }
        }
    }

    private fun HttpExchange.reply(code: Int, type: String, body: String) {
        val bytes = body.toByteArray()
        responseHeaders.add("Content-Type", type)
        sendResponseHeaders(code, if (bytes.isEmpty()) -1L else bytes.size.toLong())
        responseBody.use { it.write(bytes) }
    }
}
