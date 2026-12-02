package com.zobaer53.zedmovies.data.mapper

import com.zobaer53.zedmovies.data.network.model.update.NetworkGitHubRelease
import com.zobaer53.zedmovies.domain.model.update.AppVersion
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class GitHubReleaseMapperTest {

    // The app's own JSON settings must stay reflection-free and tolerant of new GitHub fields.
    private val json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
    }

    @Test
    fun `the release's NoFlix apk is preferred over other assets`() {
        val release = json.decodeFromString<NetworkGitHubRelease>(releaseJson(withMappingFileFirst = true))
            .asAppRelease()

        assertEquals(AppVersion(3, 0, 8), release?.version)
        assertEquals("3.0.8", release?.tagName)
        assertEquals("NoFlix 3.0.8", release?.name)
        assertEquals("- Fixes", release?.body)
        assertEquals("https://github.com/zobaer53/NoFlix/releases/tag/3.0.8", release?.htmlUrl)
        assertEquals("https://github.com/zobaer53/NoFlix/releases/download/3.0.8/NoFlix.apk", release?.assetUrl)
        assertEquals(1234L, release?.assetSize)
    }

    @Test
    fun `a leading v in the tag is accepted`() {
        val release = json.decodeFromString<NetworkGitHubRelease>(releaseJson(tag = "v3.0.8"))
            .asAppRelease()
        assertEquals(AppVersion(3, 0, 8), release?.version)
    }

    @Test
    fun `the first apk is used when the release names it differently`() {
        val release = json.decodeFromString<NetworkGitHubRelease>(
            """
            {
              "tag_name": "3.0.9",
              "assets": [
                {"name": "NoFlix-mapping.txt", "browser_download_url": "https://example.com/mapping.txt"},
                {"name": "NoFlix-3.0.9.apk", "browser_download_url": "https://example.com/a.apk", "size": 11},
                {"name": "other.apk", "browser_download_url": "https://example.com/b.apk", "size": 22}
              ]
            }
            """.trimIndent()
        ).asAppRelease()

        assertEquals(AppVersion(3, 0, 9), release?.version)
        assertEquals("https://example.com/a.apk", release?.assetUrl)
        assertEquals(11L, release?.assetSize)
    }

    @Test
    fun `the apk name is matched case-insensitively`() {
        val release = json.decodeFromString<NetworkGitHubRelease>(
            """
            {
              "tag_name": "3.0.8",
              "assets": [
                {"name": "noflix.APK", "browser_download_url": "https://example.com/NoFlix.apk"}
              ]
            }
            """.trimIndent()
        ).asAppRelease()
        assertEquals("https://example.com/NoFlix.apk", release?.assetUrl)
    }

    @Test
    fun `only https download urls are accepted`() {
        val release = json.decodeFromString<NetworkGitHubRelease>(
            """
            {
              "tag_name": "3.0.8",
              "assets": [
                {"name": "NoFlix.apk", "browser_download_url": "http://example.com/NoFlix.apk"},
                {"name": "other.apk", "browser_download_url": "https://example.com/other.apk"}
              ]
            }
            """.trimIndent()
        ).asAppRelease()

        // The preferred name is skipped, and the fallback is the https one that remains.
        assertEquals("https://example.com/other.apk", release?.assetUrl)
    }

    @Test
    fun `a release without an installable apk is rejected`() {
        assertNull(
            json.decodeFromString<NetworkGitHubRelease>(
                """
                {
                  "tag_name": "3.0.8",
                  "assets": [{"name": "NoFlix-mapping.txt", "browser_download_url": "http://example.com/m.txt"}]
                }
                """.trimIndent()
            ).asAppRelease()
        )
        assertNull(
            json.decodeFromString<NetworkGitHubRelease>("""{"tag_name": "3.0.8"}""").asAppRelease()
        )
        assertNull(json.decodeFromString<NetworkGitHubRelease>("{}").asAppRelease())
    }

    @Test
    fun `a release with a malformed tag is rejected`() {
        assertNull(
            json.decodeFromString<NetworkGitHubRelease>(
                """
                {
                  "tag_name": "nightly",
                  "assets": [{"name": "NoFlix.apk", "browser_download_url": "https://example.com/NoFlix.apk"}]
                }
                """.trimIndent()
            ).asAppRelease()
        )
        assertNull(
            json.decodeFromString<NetworkGitHubRelease>(
                """
                {
                  "assets": [{"name": "NoFlix.apk", "browser_download_url": "https://example.com/NoFlix.apk"}]
                }
                """.trimIndent()
            ).asAppRelease()
        )
    }

    @Test
    fun `unknown fields and null bodies do not break decoding`() {
        val release = json.decodeFromString<NetworkGitHubRelease>(
            """
            {
              "tag_name": "3.0.8",
              "body": null,
              "draft": false,
              "prerelease": false,
              "author": {"login": "zobaer53"},
              "assets": [
                {"name": "NoFlix.apk", "browser_download_url": "https://example.com/NoFlix.apk", "size": 5, "download_count": 3}
              ]
            }
            """.trimIndent()
        ).asAppRelease()

        assertEquals(AppVersion(3, 0, 8), release?.version)
        assertEquals("", release?.body)
        assertEquals(5L, release?.assetSize)
    }

    @Test
    fun `a missing size is kept as zero so a download isn't rejected`() {
        val release = json.decodeFromString<NetworkGitHubRelease>(
            """
            {
              "tag_name": "3.0.8",
              "assets": [{"name": "NoFlix.apk", "browser_download_url": "https://example.com/NoFlix.apk"}]
            }
            """.trimIndent()
        ).asAppRelease()

        assertEquals(0L, release?.assetSize)
    }

    private fun releaseJson(tag: String = "3.0.8", withMappingFileFirst: Boolean = false): String {
        val mappingFile =
            """{"name": "NoFlix-mapping.txt", "browser_download_url": "https://github.com/zobaer53/NoFlix/releases/download/3.0.8/NoFlix-mapping.txt", "size": 99}"""
        val apk =
            """{"name": "NoFlix.apk", "browser_download_url": "https://github.com/zobaer53/NoFlix/releases/download/3.0.8/NoFlix.apk", "size": 1234}"""
        val assets = if (withMappingFileFirst) "$mappingFile, $apk" else apk
        return """
            {
              "tag_name": "$tag",
              "html_url": "https://github.com/zobaer53/NoFlix/releases/tag/3.0.8",
              "name": "NoFlix 3.0.8",
              "body": "- Fixes",
              "assets": [$assets]
            }
        """.trimIndent()
    }
}
