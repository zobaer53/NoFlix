package com.zobaer53.zedmovies.data.network.api

import com.sun.net.httpserver.HttpServer
import com.zobaer53.zedmovies.domain.model.update.AppVersion
import com.zobaer53.zedmovies.domain.model.update.ReleaseLinks
import java.net.InetSocketAddress
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** The version check reads GitHub's redirect to the latest release, served here locally. */
class GitHubApiTest {

    private lateinit var server: HttpServer
    private lateinit var api: GitHubApi
    private var status = 302
    private var location: String? = null

    @Before
    fun setUp() {
        server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
            createContext("/") { exchange ->
                location?.let { exchange.responseHeaders.add("Location", it) }
                exchange.sendResponseHeaders(status, -1)
                exchange.close()
            }
            start()
        }
        api = GitHubApi("http://127.0.0.1:${server.address.port}/releases/latest")
    }

    @After
    fun tearDown() = server.stop(0)

    @Test
    fun `the tag in the redirect is the latest release`() = runBlocking {
        location = "https://github.com/zobaer53/NoFlix/releases/tag/3.1.1"

        val release = api.latestRelease()

        assertEquals(AppVersion(3, 1, 1), release?.version)
        assertEquals("https://github.com/zobaer53/NoFlix/releases/download/3.1.1/NoFlix.apk", release?.assetUrl)
    }

    @Test
    fun `the download address never comes from the redirect`() = runBlocking {
        location = "http://example.com/releases/tag/9.0.0"

        assertEquals(
            "https://github.com/zobaer53/NoFlix/releases/download/9.0.0/NoFlix.apk",
            api.latestRelease()?.assetUrl
        )
    }

    @Test
    fun `a tag that is not a version is no release`() = runBlocking {
        location = "/zobaer53/NoFlix/releases/tag/nightly"

        assertNull(api.latestRelease())
    }

    @Test
    fun `no releases, a rate limit and a plain page are reported by status code`() {
        location = "/zobaer53/NoFlix/releases"
        assertEquals(404, failureCode())
        location = null
        status = 429
        assertEquals(429, failureCode())
        status = 200
        assertEquals(200, failureCode())
    }

    @Test
    fun `only NoFlix's release pages and APK are recognised`() {
        assertTrue(ReleaseLinks.isReleasePage(ReleaseLinks.LATEST))
        assertTrue(ReleaseLinks.isReleasePage("https://github.com/zobaer53/NoFlix/releases"))
        assertTrue(ReleaseLinks.isReleasePage("https://github.com/zobaer53/NoFlix/releases/tag/3.1.1"))
        assertFalse(ReleaseLinks.isReleasePage("https://github.com/zobaer53/NoFlix/issues"))
        assertFalse(ReleaseLinks.isReleasePage("https://github.com/login"))

        val apk = "https://github.com/zobaer53/NoFlix/releases/download/3.1.1/NoFlix.apk"
        assertEquals(AppVersion(3, 1, 1), ReleaseLinks.releaseForApkUrl(apk)?.version)
        assertNull(ReleaseLinks.releaseForApkUrl(apk.replace("zobaer53", "someone")))
        assertNull(ReleaseLinks.releaseForApkUrl(apk.replace("github.com", "github.com.example.com")))
        assertNull(ReleaseLinks.releaseForApkUrl(apk.replace("https", "http")))
        assertNull(ReleaseLinks.releaseForApkUrl(apk.replace("NoFlix.apk", "NoFlix-mapping.txt")))
    }

    private fun failureCode(): Int =
        assertThrows(GitHubStatusException::class.java) { runBlocking { api.latestRelease() } }.code
}
