package com.zobaer53.zedmovies.ui.settings

import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Locale

class AppLanguageTest {
    @Test
    fun `empty tags are the system default`() {
        assertEquals(AppLanguage.System, AppLanguage.fromLanguageTags(""))
    }

    @Test
    fun `tags map to the matching language, region or not`() {
        assertEquals(AppLanguage.English, AppLanguage.fromLanguageTags("en"))
        assertEquals(AppLanguage.English, AppLanguage.fromLanguageTags("en-GB"))
        assertEquals(AppLanguage.ChineseSimplified, AppLanguage.fromLanguageTags("zh-CN"))
        assertEquals(AppLanguage.Hindi, AppLanguage.fromLanguageTags("hi"))
        assertEquals(AppLanguage.Spanish, AppLanguage.fromLanguageTags("es,fr"))
        assertEquals(AppLanguage.French, AppLanguage.fromLanguageTags("fr-CA"))
    }

    @Test
    fun `Indonesian matches both its new and old language code`() {
        listOf("id", "in", "id-ID", "in-ID").forEach { tag ->
            assertEquals(AppLanguage.Indonesian, AppLanguage.fromLanguageTags(tag))
        }
    }

    @Test
    fun `unsupported languages are the system default`() {
        assertEquals(AppLanguage.System, AppLanguage.fromLanguageTags("de"))
    }

    @Test
    fun `every app language round-trips through its tag`() {
        AppLanguage.entries.filter { it.tag != null }.forEach { language ->
            assertEquals(language, AppLanguage.fromLanguageTags(language.tag!!))
        }
    }

    @Test
    fun `content language is the TMDB code of the app language`() {
        val system = Locale.forLanguageTag("bn-BD")
        assertEquals("en-US", tmdbContentLanguage("en", system))
        assertEquals("zh-CN", tmdbContentLanguage("zh-CN", system))
        assertEquals("hi-IN", tmdbContentLanguage("hi", system))
        assertEquals("es-ES", tmdbContentLanguage("es", system))
        assertEquals("fr-FR", tmdbContentLanguage("fr", system))
        assertEquals("id-ID", tmdbContentLanguage("id", system))
    }

    @Test
    fun `system default keeps the system's bare language code`() {
        assertEquals("bn", tmdbContentLanguage("", Locale.forLanguageTag("bn-BD")))
        assertEquals("en-US", tmdbContentLanguage("", Locale.ROOT))
        @Suppress("DEPRECATION")
        assertEquals("id", tmdbContentLanguage("", Locale("in", "ID")))
    }
}
