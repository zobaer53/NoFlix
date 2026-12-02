package com.zobaer53.zedmovies.domain.model.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AppVersionTest {

    @Test
    fun `plain versions are parsed`() {
        assertEquals(AppVersion(3, 0, 7), AppVersion.parse("3.0.7"))
        assertEquals(AppVersion(10, 2, 13), AppVersion.parse("10.2.13"))
        assertEquals(AppVersion(0, 0, 0), AppVersion.parse("0.0.0"))
    }

    @Test
    fun `a leading v or V is ignored`() {
        assertEquals(AppVersion(3, 0, 8), AppVersion.parse("v3.0.8"))
        assertEquals(AppVersion(3, 0, 8), AppVersion.parse("V3.0.8"))
    }

    @Test
    fun `surrounding whitespace is ignored`() {
        assertEquals(AppVersion(3, 0, 8), AppVersion.parse("  3.0.8\n"))
    }

    @Test
    fun `malformed versions are rejected`() {
        assertNull(AppVersion.parse(null))
        assertNull(AppVersion.parse(""))
        assertNull(AppVersion.parse("   "))
        assertNull(AppVersion.parse("3"))
        assertNull(AppVersion.parse("3.0"))
        assertNull(AppVersion.parse("3.0.7.1"))
        assertNull(AppVersion.parse("3.0.x"))
        assertNull(AppVersion.parse("3..7"))
        assertNull(AppVersion.parse("v"))
        assertNull(AppVersion.parse("nightly"))
        assertNull(AppVersion.parse("release-3.0.7"))
    }

    @Test
    fun `pre-release suffixes are not treated as a release version`() {
        // GitHub's "latest" is a stable release, and 3.0.8-rc1 must not outrank 3.0.8.
        assertNull(AppVersion.parse("3.0.8-rc1"))
        assertNull(AppVersion.parse("3.0.8+2"))
    }

    @Test
    fun `patch, minor and major bumps compare upward`() {
        assertTrue(AppVersion.parse("3.0.8")!! > AppVersion.parse("3.0.7")!!)
        assertTrue(AppVersion.parse("3.1.0")!! > AppVersion.parse("3.0.9")!!)
        assertTrue(AppVersion.parse("4.0.0")!! > AppVersion.parse("3.99.99")!!)
        assertTrue(AppVersion.parse("3.0.7")!! < AppVersion.parse("3.0.8")!!)
        assertTrue(AppVersion.parse("3.0.0")!! < AppVersion.parse("3.0.1")!!)
    }

    @Test
    fun `equal versions compare equal`() {
        assertEquals(AppVersion.parse("3.0.7"), AppVersion.parse("v3.0.7"))
        assertEquals(0, AppVersion.parse("3.0.7")!!.compareTo(AppVersion.parse("3.0.7")!!))
    }

    @Test
    fun `versions are written back as major dot minor dot patch`() {
        assertEquals("3.0.8", AppVersion(3, 0, 8).toString())
        assertEquals("v3.0.8 tag has version 3.0.8", "3.0.8", AppVersion.parse("v3.0.8")!!.toString())
    }

    @Test
    fun `sorting a list of versions puts the newest last`() {
        val tagged = listOf("3.0.10", "3.0.9", "3.1.0", "2.9.9")
            .map { AppVersion.parse(it)!! }
        assertEquals("3.1.0", tagged.max().toString())
        assertEquals(listOf("2.9.9", "3.0.9", "3.0.10", "3.1.0"), tagged.sorted().map { it.toString() })
    }
}
