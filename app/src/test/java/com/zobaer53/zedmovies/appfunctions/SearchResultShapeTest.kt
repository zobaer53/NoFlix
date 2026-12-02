package com.zobaer53.zedmovies.appfunctions

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchResultShapeTest {
    @Test
    fun `rating is rounded to one decimal and null without votes`() {
        assertEquals(8.3, rating(8.2567, 1200)!!, 0.0)
        assertEquals(7.0, rating(6.96, 3)!!, 0.0)
        assertNull(rating(0.0, 0))
        assertNull(rating(9.5, 0))
    }

    @Test
    fun `a short overview is kept and a blank one is null`() {
        assertEquals("A chemistry teacher turns to crime.", shortOverview("  A chemistry teacher turns to crime. "))
        assertNull(shortOverview(""))
        assertNull(shortOverview("   "))
    }

    @Test
    fun `a long overview is cut at a word and marked`() {
        val long = "Walter White, a New Mexico chemistry teacher, is diagnosed with Stage III cancer and " +
            "given a prognosis of only two years left to live. He becomes filled with a sense of " +
            "fearlessness and an unrelenting desire to secure his family's financial future at any cost."
        val short = shortOverview(long)!!
        assertTrue(short.length <= MAX_OVERVIEW + 1)
        assertTrue(short.endsWith("…"))
        assertTrue(long.startsWith(short.removeSuffix("…")))
        assertTrue(short.removeSuffix("…").last().isLetter())
    }
}
