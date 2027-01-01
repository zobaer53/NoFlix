package com.zobaer53.zedmovies.data.download

import com.zobaer53.zedmovies.data.network.model.download.NetworkDownloadLink
import com.zobaer53.zedmovies.domain.model.download.DownloadOption
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

class DownloadLinksTest {

    // Stands in for Server 2's name.
    private val siteName = "examplesite"

    @Test
    fun `parses the links, with the quality as a number or a string`() {
        val links = parseDownloadLinks(
            """{"links":[
                {"source":"x","name":"A","quality":2160,"url":"https://a.test/1","size":"6.2 GB","provider":"p"},
                {"name":"B","quality":"1080","url":"https://a.test/2","size":"1 GB","filename":"b.mp4","extra":1}
            ]}"""
        )
        assertEquals(listOf("2160", "1080"), links.map { it.quality })
        assertEquals("b.mp4", links[1].filename)
    }

    @Test
    fun `builds an option from quality, size and tags only`() {
        val option = NetworkDownloadLink(
            url = "https://a.test/get/My Film [1080p]+x?name=a b",
            name = "4K ExampleSite [BLURAY HDR HEVC DDP2 DTS-HD X265][66.39 GB]",
            quality = "2160",
            size = "66.39 GB"
        ).asDownloadOption(siteName)!!

        assertEquals(2160, option.quality)
        assertEquals("66.39 GB", option.size)
        assertEquals(listOf("HDR", "HEVC", "BluRay", "DTS", "DD+"), option.tags)
        assertEquals("mkv", option.extension)
        assertFalse(option.url.contains(' '))
        assertFalse(option.url.contains('['))
    }

    @Test
    fun `reads tags from dotted file names`() {
        assertEquals(
            listOf("DV", "AVC", "10bit", "REMUX", "WEB-DL", "Atmos", "DD+"),
            parseTags("Film.2020.DoVi.H.264.10bit.REMUX.WEB-DL.DDP5.1.Atmos-GRP")
        )
        assertEquals(emptyList<String>(), parseTags("Adventure DVD Remuxed"))
    }

    @Test
    fun `strips the site name whatever its case`() {
        assertEquals("4K  [ ]", stripSiteName("4K EXAMPLESITE [ExampleSite ]", siteName))
        assertEquals("unchanged", stripSiteName("unchanged", ""))
    }

    @Test
    fun `never shows text the API sent as a size`() {
        val option = NetworkDownloadLink(url = "https://a.test/1", size = "examplesite").asDownloadOption(siteName)!!
        assertEquals("", option.size)
        assertNull(option.sizeBytes)
        assertEquals(0, option.quality)
    }

    @Test
    fun `drops links without a usable url`() {
        assertNull(NetworkDownloadLink(url = null).asDownloadOption(siteName))
        assertNull(NetworkDownloadLink(url = "magnet:?xt=1").asDownloadOption(siteName))
    }

    @Test
    fun `takes the extension from the filename, then the url, then mkv`() {
        assertEquals("mp4", parseExtension("film.MP4", "https://a.test/x.mkv"))
        assertEquals("avi", parseExtension(null, "https://a.test/x.avi?token=a.mp4"))
        assertEquals("mkv", parseExtension("film.exe", "https://a.test/x"))
    }

    @Test
    fun `sorts by quality, then smallest first`() {
        fun option(url: String, quality: Int, bytes: Long?) =
            DownloadOption(url, quality, "", bytes, emptyList(), "mkv")

        val sorted = listOf(
            option("a", 1080, 5),
            option("b", 2160, null),
            option("c", 2160, 9),
            option("d", 720, 1),
            option("e", 1080, 2)
        ).sortedForDisplay()

        assertEquals(listOf("c", "b", "e", "a", "d"), sorted.map { it.url })
    }

    @Test
    fun `names files after the title`() {
        assertEquals("Fight Club (1999).mkv", movieFileName("Fight Club", "1999", "mkv"))
        assertEquals("Fight Club.mp4", movieFileName("Fight Club", "", "mp4"))
        assertEquals("Show S01E02.mkv", episodeFileName("Show", 1, 2, "mkv"))
        assertEquals("Show S12E103.mkv", episodeFileName("Show", 12, 103, "mkv"))
    }

    @Test
    fun `sanitises file names`() {
        assertEquals("AC DC What If (2000).mkv", movieFileName("..AC/DC: What\n\"If\"?", "2000", "mkv"))
        assertEquals("NoFlix.mkv", movieFileName("/..", "", "mkv"))
    }

    @Test
    fun `shortens long titles by bytes without splitting a character`() {
        val name = movieFileName("映".repeat(100), "2000", "mkv")
        assertEquals("映".repeat(60) + " (2000).mkv", name)
    }
}
