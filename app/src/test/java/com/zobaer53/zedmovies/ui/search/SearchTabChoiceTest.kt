package com.zobaer53.zedmovies.ui.search

import com.zobaer53.zedmovies.ui.smallcomponent.common.MediaTab
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SearchTabChoiceTest {
    @Test
    fun `moves to Tv Shows when the show matches and the movie does not`() {
        // "vampire diaries": the Movies tab opens on an unrelated film.
        assertEquals(
            MediaTab.TvShows,
            suggestedSearchTab(
                query = "vampire diaries",
                topMovie = "The Vampire Sex Diaries",
                topTvShow = "The Vampire Diaries",
                current = MediaTab.Movies
            )
        )
    }

    @Test
    fun `moves to the tab that has results when the other is empty`() {
        assertEquals(MediaTab.TvShows, suggestedSearchTab("smallville", null, "Smallville", MediaTab.Movies))
        assertEquals(MediaTab.Movies, suggestedSearchTab("inception", "Inception", null, MediaTab.TvShows))
    }

    @Test
    fun `stays on a tab whose top result matches as well or better`() {
        assertNull(suggestedSearchTab("batman", "Batman", "Batman: The Animated Series", MediaTab.Movies))
        assertNull(suggestedSearchTab("friends", "Friends", "Friends", MediaTab.Movies))
        assertNull(suggestedSearchTab("friends", "Friends", "Friends", MediaTab.TvShows))
    }

    @Test
    fun `stays when neither tab matches or nothing was found`() {
        assertNull(suggestedSearchTab("zzzz", "Alpha", "Beta", MediaTab.Movies))
        assertNull(suggestedSearchTab("zzzz", null, null, MediaTab.TvShows))
    }

    @Test
    fun `punctuation case and a leading The do not matter`() {
        assertNull(suggestedSearchTab("the mentalist", "Mentalist!", "The MENTALIST", MediaTab.TvShows))
    }
}
