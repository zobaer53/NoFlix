package com.zobaer53.zedmovies.ui.webview

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StreamRoutesTest {
    @Test
    fun `the site name is the first label of the host`() {
        assertEquals("example", streamSiteName("https://example.cc"))
        assertEquals("example", streamSiteName("https://www.Example.xyz:8443"))
        assertEquals("example", streamSiteName("https://example.to/embed/1"))
    }

    @Test
    fun `episode pages are parsed`() {
        assertEquals(StreamEpisode(1396, 2, 3), parseStreamEpisode("$STREAM_BASE_URL/watch/1396/2/3"))
        assertEquals(StreamEpisode(1396, 2, 3), parseStreamEpisode("$STREAM_BASE_URL/watch/1396/2/3/"))
        assertEquals(StreamEpisode(1396, 2, 3), parseStreamEpisode("$STREAM_BASE_URL/watch/1396/2/3?t=1#x"))
        assertEquals(StreamEpisode(1396, 0, 1), parseStreamEpisode("$STREAM_BASE_URL/watch/1396/0/1"))
        assertEquals(StreamEpisode(1396, 2, 3), parseStreamEpisode("$STREAM_BASE_URL/embed/1396/2/3"))
        assertEquals(StreamEpisode(1396, 2, 3), parseStreamEpisode("$STREAM_BASE_URL/embed/1396/2/3/"))
        assertEquals(StreamEpisode(1396, 2, 3), parseStreamEpisode("$STREAM_BASE_URL/embed/tv/1396/2/3"))
        assertEquals(StreamEpisode(1396, 2, 3), parseStreamEpisode("$STREAM_BASE_URL/embed/1396/2/3?t=120#x"))
        assertEquals(StreamEpisode(1, 1, 1), parseStreamEpisode("https://www.$STREAM_SITE_NAME.xyz/watch/1/1/1"))
        assertEquals(StreamEpisode(1, 1, 1), parseStreamEpisode("https://$STREAM_SITE_NAME.xyz/watch/1/1/1"))
        assertEquals(StreamEpisode(1, 1, 1), parseStreamEpisode("https://$STREAM_SITE_NAME.cc/watch/1/1/1"))
        assertEquals(StreamEpisode(1, 1, 1), parseStreamEpisode("https://www.$STREAM_SITE_NAME.cc/watch/1/1/1"))
        assertEquals(StreamEpisode(1, 1, 1), parseStreamEpisode("https://$STREAM_SITE_NAME.com/watch/1/1/1"))
        assertEquals(StreamEpisode(1, 1, 1), parseStreamEpisode("https://www.$STREAM_SITE_NAME.com/watch/1/1/1"))
        assertEquals(StreamEpisode(1, 1, 1), parseStreamEpisode("https://$STREAM_SITE_NAME.cc/embed/1/1/1"))
        assertEquals(StreamEpisode(1, 1, 1), parseStreamEpisode("https://$STREAM_SITE_NAME.xyz/embed/1/1/1"))
    }

    @Test
    fun `other pages are not episodes`() {
        assertNull(parseStreamEpisode(null))
        assertNull(parseStreamEpisode(""))
        assertNull(parseStreamEpisode("$STREAM_BASE_URL/watch/1396"))
        assertNull(parseStreamEpisode("$STREAM_BASE_URL/embed/1396"))
        assertNull(parseStreamEpisode("$STREAM_BASE_URL/embed/movie/1396"))
        assertNull(parseStreamEpisode("$STREAM_BASE_URL/tv/1396"))
        assertNull(parseStreamEpisode("$STREAM_BASE_URL/watch/1396/2/3/4"))
        assertNull(parseStreamEpisode("$STREAM_BASE_URL/embed/1396/2/3/4"))
        assertNull(parseStreamEpisode("$STREAM_BASE_URL/watch/1396/2/0"))
        assertNull(parseStreamEpisode("$STREAM_BASE_URL/watch/0/2/3"))
        assertNull(parseStreamEpisode("$STREAM_BASE_URL/watch/99999999999/2/3"))
        assertNull(parseStreamEpisode("https://example.com/watch/1396/2/3"))
        assertNull(parseStreamEpisode("https://example.com/embed/1396/2/3"))
        assertNull(parseStreamEpisode("https://not$STREAM_SITE_NAME.xyz/watch/1396/2/3"))
        assertNull(parseStreamEpisode("https://not$STREAM_SITE_NAME.cc/watch/1396/2/3"))
        assertNull(parseStreamEpisode("https://fake-$STREAM_SITE_NAME.cc/watch/1396/2/3"))
        assertNull(parseStreamEpisode("about:blank"))
    }

    @Test
    fun `movies always open the movie player`() {
        assertEquals("$STREAM_BASE_URL/embed/550", buildStreamUrl(550, "movie"))
        assertEquals("$STREAM_BASE_URL/embed/550", buildStreamUrl(550, "", StreamEpisode(550, 1, 1)))
    }

    @Test
    fun `tv shows open the show page or the resumed episode`() {
        assertEquals("$STREAM_BASE_URL/tv/1396", buildStreamUrl(1396, "tv"))
        assertEquals("$STREAM_BASE_URL/tv/1396", buildStreamUrl(1396, " TV "))
        assertEquals(
            "$STREAM_BASE_URL/embed/1396/2/3",
            buildStreamUrl(1396, "tv", StreamEpisode(1396, 2, 3))
        )
        assertEquals(
            "$STREAM_BASE_URL/embed/1396/2/3?t=450",
            buildStreamUrl(1396, "tv", StreamEpisode(1396, 2, 3, positionSeconds = 450))
        )
        assertEquals(
            "$STREAM_BASE_URL/embed/1396/2/3",
            buildStreamUrl(1396, "tv", StreamEpisode(1396, 2, 3, positionSeconds = 15))
        )
        assertEquals("$STREAM_BASE_URL/tv/1396?season=2", buildStreamShowUrl(1396, 2))
    }

    @Test
    fun `the player shows only the title it was opened for`() {
        val allowed = listOf(
            "$STREAM_BASE_URL/embed/1396",
            "$STREAM_BASE_URL/embed/1396/2/3",
            "$STREAM_BASE_URL/embed/1396/2/3/?t=120",
            "$STREAM_BASE_URL/embed/tv/1396/2/3",
            "$STREAM_BASE_URL/embed/series/1396/2/3",
            "$STREAM_BASE_URL/embed/movie/1396",
            "$STREAM_BASE_URL/tv/1396",
            "$STREAM_BASE_URL/tv/1396/?season=2",
            "https://www.$STREAM_SITE_NAME.xyz/embed/1396/1/1"
        )
        for (url in allowed) assertEquals(url, StreamPageAccess.Allowed, streamPageAccess(url, 1396))
    }

    @Test
    fun `the site's own pages and other titles are blocked`() {
        val blocked = listOf(
            null,
            "",
            "about:blank",
            STREAM_BASE_URL,
            "$STREAM_BASE_URL/",
            "$STREAM_BASE_URL/movies",
            "$STREAM_BASE_URL/tv",
            "$STREAM_BASE_URL/anime",
            "$STREAM_BASE_URL/reels",
            "$STREAM_BASE_URL/search?q=x",
            "$STREAM_BASE_URL/my-list",
            "$STREAM_BASE_URL/history",
            "$STREAM_BASE_URL/404",
            "$STREAM_BASE_URL/tv/13960",
            "$STREAM_BASE_URL/tv/1396/extra",
            "$STREAM_BASE_URL/movie/1396",
            "$STREAM_BASE_URL/embed/550",
            "$STREAM_BASE_URL/embed/550/1/1",
            "$STREAM_BASE_URL/embed/anime/1396",
            "$STREAM_BASE_URL/watch/550/1/1",
            "$STREAM_BASE_URL/watch/anime/1396/1",
            "https://example.com/embed/1396"
        )
        for (url in blocked) assertEquals(url, StreamPageAccess.Blocked, streamPageAccess(url, 1396))
    }

    @Test
    fun `an anime's own route is allowed only once it is the title's`() {
        val anime = listOf(
            "$STREAM_BASE_URL/anime/21",
            "$STREAM_BASE_URL/embed/anime/21/1100",
            "$STREAM_BASE_URL/watch/anime/21/1100"
        )
        for (url in anime) {
            assertEquals(url, 21, streamAnimeId(url))
            assertEquals(url, StreamPageAccess.Blocked, streamPageAccess(url, 37854))
            assertEquals(url, StreamPageAccess.Blocked, streamPageAccess(url, 37854, animeId = 22))
        }
        assertEquals(StreamPageAccess.Allowed, streamPageAccess("$STREAM_BASE_URL/anime/21", 37854, animeId = 21))
        assertEquals(
            StreamPageAccess.Allowed,
            streamPageAccess("$STREAM_BASE_URL/embed/anime/21/1100", 37854, animeId = 21)
        )
        assertNull(streamAnimeId("$STREAM_BASE_URL/anime"))
        assertNull(streamAnimeId("$STREAM_BASE_URL/tv/37854"))
        assertNull(streamAnimeId("https://example.com/anime/21"))
    }

    @Test
    fun `an anime's watch page opens in the bare anime player`() {
        assertEquals(
            StreamPageAccess.Redirect("$STREAM_BASE_URL/embed/anime/21"),
            streamPageAccess("$STREAM_BASE_URL/watch/anime/21", 37854, animeId = 21)
        )
        assertEquals(
            StreamPageAccess.Redirect("$STREAM_BASE_URL/embed/anime/21?episode=3"),
            streamPageAccess("$STREAM_BASE_URL/watch/anime/21?episode=3", 37854, animeId = 21)
        )
        assertEquals(
            StreamPageAccess.Redirect("$STREAM_BASE_URL/embed/anime/21/1100"),
            streamPageAccess("$STREAM_BASE_URL/watch/anime/21/1100", 37854, animeId = 21)
        )
        assertEquals(
            StreamPageAccess.Blocked,
            streamPageAccess("$STREAM_BASE_URL/watch/anime/22?episode=3", 37854, animeId = 21)
        )
    }

    @Test
    fun `the site's watch page opens in the bare player`() {
        assertEquals(
            StreamPageAccess.Redirect("$STREAM_BASE_URL/embed/1396/2/3"),
            streamPageAccess("$STREAM_BASE_URL/watch/1396/2/3", 1396)
        )
        assertEquals(
            StreamPageAccess.Redirect("$STREAM_BASE_URL/embed/1396/2/3"),
            streamPageAccess("https://www.$STREAM_SITE_NAME.xyz/watch/1396/2/3/", 1396)
        )
        assertEquals(
            StreamPageAccess.Redirect("$STREAM_BASE_URL/embed/1396/2/3?t=120"),
            streamPageAccess("$STREAM_BASE_URL/watch/1396/2/3?t=120#x", 1396)
        )
        assertEquals(
            StreamPageAccess.Redirect("$STREAM_BASE_URL/embed/550"),
            streamPageAccess("$STREAM_BASE_URL/watch/550", 550)
        )
    }

    @Test
    fun `show page check ignores the selected season`() {
        assertTrue(isStreamShowUrl("$STREAM_BASE_URL/tv/1396", 1396))
        assertTrue(isStreamShowUrl("$STREAM_BASE_URL/tv/1396/?season=2", 1396))
        assertFalse(isStreamShowUrl("$STREAM_BASE_URL/tv/13960", 1396))
        assertFalse(isStreamShowUrl("$STREAM_BASE_URL/watch/1396/2/3", 1396))
        assertFalse(isStreamShowUrl("$STREAM_BASE_URL/embed/1396/2/3", 1396))
        assertFalse(isStreamShowUrl(null, 1396))
    }

    @Test
    fun `watch url check identifies player routes`() {
        assertTrue(isStreamWatchUrl("$STREAM_BASE_URL/embed/550"))
        assertTrue(isStreamWatchUrl("$STREAM_BASE_URL/embed/1396/2/3"))
        assertTrue(isStreamWatchUrl("$STREAM_BASE_URL/embed/tv/1396/2/3"))
        assertTrue(isStreamWatchUrl("$STREAM_BASE_URL/watch/550"))
        assertTrue(isStreamWatchUrl("$STREAM_BASE_URL/watch/1396/2/3"))
        assertFalse(isStreamWatchUrl("$STREAM_BASE_URL/tv/1396"))
        assertFalse(isStreamWatchUrl("$STREAM_BASE_URL/tv/1396?season=2"))
        assertFalse(isStreamWatchUrl("https://example.com/embed/550"))
        assertFalse(isStreamWatchUrl(null))
        assertFalse(isStreamWatchUrl(""))
    }
}
