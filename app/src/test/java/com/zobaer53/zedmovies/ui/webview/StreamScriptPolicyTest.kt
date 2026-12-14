package com.zobaer53.zedmovies.ui.webview

import org.junit.Assert.assertEquals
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
}
