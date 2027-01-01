package com.zobaer53.zedmovies.ui.webview

import com.zobaer53.zedmovies.domain.model.settings.StreamServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test

// Server 2 is optional (CI has no address for it), so these only run when it is configured.
class AltStreamRoutesTest {

    @Before
    fun requireServer2() = assumeTrue(isAltStreamConfigured)

    @Test
    fun `movies and episodes open the watch page`() {
        assertEquals("$ALT_STREAM_BASE_URL/watch/movie/550", buildAltStreamUrl(550, "movie"))
        assertEquals(
            "$ALT_STREAM_BASE_URL/watch/movie/550",
            buildAltStreamUrl(550, "", StreamEpisode(550, 2, 2))
        )
        assertEquals("$ALT_STREAM_BASE_URL/watch/tv/1396/1/1", buildAltStreamUrl(1396, " TV "))
        assertEquals(
            "$ALT_STREAM_BASE_URL/watch/tv/1396/2/3",
            buildAltStreamUrl(1396, "tv", StreamEpisode(1396, 2, 3, positionSeconds = 450))
        )
    }

    @Test
    fun `episode pages are parsed, also by the shared parser`() {
        val urls = listOf(
            "$ALT_STREAM_BASE_URL/watch/tv/1396/2/3",
            "$ALT_STREAM_BASE_URL/watch/tv/1396/2/3/?x=1#y",
            "https://www.$ALT_STREAM_SITE_NAME${altHostSuffix()}/watch/tv/1396/2/3"
        )
        for (url in urls) {
            assertEquals(url, StreamEpisode(1396, 2, 3), parseAltStreamEpisode(url))
            assertEquals(url, StreamEpisode(1396, 2, 3), parseStreamEpisode(url))
        }
    }

    @Test
    fun `other pages are not episodes`() {
        val urls = listOf(
            null,
            "",
            "about:blank",
            "$ALT_STREAM_BASE_URL/watch/movie/550",
            "$ALT_STREAM_BASE_URL/watch/tv/1396",
            "$ALT_STREAM_BASE_URL/watch/tv/1396/2/0",
            "$ALT_STREAM_BASE_URL/watch/tv/0/2/3",
            "$ALT_STREAM_BASE_URL/watch/tv/99999999999/2/3",
            "https://example.com/watch/tv/1396/2/3",
            "https://not$ALT_STREAM_SITE_NAME${altHostSuffix()}/watch/tv/1396/2/3",
            "https://sub.$ALT_STREAM_SITE_NAME${altHostSuffix()}/watch/tv/1396/2/3"
        )
        for (url in urls) assertNull(url, parseAltStreamEpisode(url))
    }

    @Test
    fun `the player shows only the title it was opened for`() {
        val allowed = listOf(
            "$ALT_STREAM_BASE_URL/watch/movie/1396",
            "$ALT_STREAM_BASE_URL/watch/movie/1396/",
            "$ALT_STREAM_BASE_URL/watch/tv/1396/1/1",
            "$ALT_STREAM_BASE_URL/watch/tv/1396/5/16?x=1"
        )
        for (url in allowed) assertEquals(url, StreamPageAccess.Allowed, altStreamPageAccess(url, 1396))
    }

    @Test
    fun `the title page, other pages and other titles are blocked`() {
        val blocked = listOf(
            null,
            "",
            "about:blank",
            ALT_STREAM_BASE_URL,
            "$ALT_STREAM_BASE_URL/",
            "$ALT_STREAM_BASE_URL/movie/1396-a-title",
            "$ALT_STREAM_BASE_URL/series/1396-a-title",
            "$ALT_STREAM_BASE_URL/person/1",
            "$ALT_STREAM_BASE_URL/movies",
            "$ALT_STREAM_BASE_URL/watch/movie/550",
            "$ALT_STREAM_BASE_URL/watch/tv/550/1/1",
            "$ALT_STREAM_BASE_URL/watch/tv/1396",
            "$ALT_STREAM_BASE_URL/watch/movie/1396/extra",
            "https://example.com/watch/movie/1396",
            "https://example.com@${ALT_STREAM_BASE_URL.removePrefix("https://")}/watch/movie/1396"
        )
        for (url in blocked) assertEquals(url, StreamPageAccess.Blocked, altStreamPageAccess(url, 1396))
    }

    @Test
    fun `only this title's page counts as the player's Back button`() {
        val titlePages = listOf(
            "$ALT_STREAM_BASE_URL/movie/1396-a-title",
            "$ALT_STREAM_BASE_URL/movie/1396",
            "$ALT_STREAM_BASE_URL/series/1396-a-title/",
            "$ALT_STREAM_BASE_URL/series/1396-a-title?x=1"
        )
        for (url in titlePages) assertTrue(url, isAltStreamTitlePage(url, 1396))

        val others = listOf(
            null,
            "about:blank",
            "$ALT_STREAM_BASE_URL/",
            "$ALT_STREAM_BASE_URL/404",
            "$ALT_STREAM_BASE_URL/movies",
            "$ALT_STREAM_BASE_URL/series",
            "$ALT_STREAM_BASE_URL/movie/550-another",
            "$ALT_STREAM_BASE_URL/movie/13960-another",
            "$ALT_STREAM_BASE_URL/person/1396",
            "$ALT_STREAM_BASE_URL/watch/movie/1396",
            "https://example.com/movie/1396-a-title"
        )
        for (url in others) assertFalse(url, isAltStreamTitlePage(url, 1396))
    }

    @Test
    fun `each server only accepts its own pages`() {
        val alt = "$ALT_STREAM_BASE_URL/watch/movie/550"
        val primary = "$STREAM_BASE_URL/embed/550"

        assertTrue(StreamServer.Alt.isSiteUrl(alt))
        assertTrue(StreamServer.Alt.isWatchUrl(alt))
        assertFalse(StreamServer.Alt.isSiteUrl(primary))
        assertFalse(StreamServer.Primary.isSiteUrl(alt))
        assertFalse(StreamServer.Alt.isWatchUrl("$ALT_STREAM_BASE_URL/movie/550-a-title"))
        assertEquals(StreamPageAccess.Blocked, StreamServer.Primary.pageAccess(alt, 550))
        assertEquals(StreamPageAccess.Blocked, StreamServer.Alt.pageAccess(primary, 550))
    }

    @Test
    fun `server 2 is only offered when configured`() {
        assertEquals(StreamServer.Alt, availableStreamServer(StreamServer.Alt, altConfigured = true))
        assertEquals(StreamServer.Primary, availableStreamServer(StreamServer.Alt, altConfigured = false))
    }

    /** The host after its first label, e.g. `.cc`. */
    private fun altHostSuffix(): String =
        ALT_STREAM_BASE_URL.removePrefix("https://").removePrefix("www.")
            .removePrefix(ALT_STREAM_SITE_NAME)
}
