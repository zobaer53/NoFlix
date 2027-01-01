package com.zobaer53.zedmovies.ui.webview

import com.zobaer53.zedmovies.domain.model.settings.StreamServer
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StreamScriptPolicyTest {

    // Adding a source here lets whatever it serves run on the player's pages. An ad network
    // must never get in, and neither may a whole CDN or a wildcard host.
    @Test
    fun onlyTheSiteAndItsTwoServicesMayLoadScripts() {
        val scripts = STREAM_SCRIPT_POLICY.substringBefore(';').split(' ')

        assertEquals("script-src", scripts.first())
        assertEquals(
            setOf("'self'", "'unsafe-inline'", "'unsafe-eval'", "blob:") +
                STREAM_ALLOWED_ORIGIN_RULES +
                setOf("https://challenges.cloudflare.com", "https://www.gstatic.com"),
            scripts.drop(1).toSet()
        )
    }

    @Test
    fun embeddedPlayersMayOnlyLoadTheirOwnScriptsAndTheTwoServices() {
        val scripts = PLAYER_FRAME_SCRIPT_POLICY.substringBefore(';').split(' ')

        assertEquals(
            listOf(
                "script-src", "'self'", "'unsafe-inline'", "'unsafe-eval'", "blob:",
                "https://challenges.cloudflare.com", "https://www.gstatic.com"
            ),
            scripts
        )
    }

    @Test
    fun server2MayOnlyLoadItsOwnScriptsAndTheTwoServices() {
        val scripts = ALT_STREAM_SCRIPT_POLICY.substringBefore(';').split(' ')
        val own = if (isAltStreamConfigured) {
            val host = ALT_STREAM_BASE_URL.removePrefix("https://").removePrefix("www.")
            listOf("https://$host", "https://www.$host")
        } else {
            emptyList()
        }

        assertEquals("script-src", scripts.first())
        assertEquals(
            setOf("'self'", "'unsafe-inline'", "'unsafe-eval'", "blob:") + own +
                setOf("https://challenges.cloudflare.com", "https://www.gstatic.com"),
            scripts.drop(1).toSet()
        )
        assertFalse(ALT_STREAM_SCRIPT_POLICY.contains('*'))
    }

    @Test
    fun framesOfOtherSitesAreLockedWhicheverServerPlays() {
        val policy = Json.encodeToString(PLAYER_FRAME_SCRIPT_POLICY)
        for (server in StreamServer.entries) {
            assertTrue(server.frameDocumentStartScript.contains(policy))
        }
    }
}
