package com.zobaer53.zedmovies.ui.webview

import android.webkit.WebViewClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PlayerLoadErrorTest {
    @Test
    fun `a failed load while offline is no internet`() {
        assertEquals(PlayerLoadError.NoInternet, playerLoadError(WebViewClient.ERROR_HOST_LOOKUP, online = false))
        assertEquals(PlayerLoadError.NoInternet, playerLoadError(WebViewClient.ERROR_CONNECT, online = false))
    }

    @Test
    fun `a failed load while online is an unreachable server`() {
        assertEquals(PlayerLoadError.Unreachable, playerLoadError(WebViewClient.ERROR_CONNECT, online = true))
        assertEquals(PlayerLoadError.Unreachable, playerLoadError(WebViewClient.ERROR_TIMEOUT, online = true))
    }

    @Test
    fun `a cancelled navigation is not an error`() {
        assertNull(playerLoadError(WebViewClient.ERROR_UNKNOWN, online = true))
        assertNull(playerLoadError(WebViewClient.ERROR_UNKNOWN, online = false))
    }

    @Test
    fun `only server errors replace the page`() {
        assertNull(playerHttpError(200, online = true))
        assertNull(playerHttpError(404, online = true))
        assertEquals(PlayerLoadError.Unreachable, playerHttpError(503, online = true))
        assertEquals(PlayerLoadError.NoInternet, playerHttpError(502, online = false))
    }
}
