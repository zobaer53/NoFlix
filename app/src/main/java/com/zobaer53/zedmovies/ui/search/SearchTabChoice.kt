package com.zobaer53.zedmovies.ui.search

import com.zobaer53.zedmovies.ui.smallcomponent.common.MediaTab

/**
 * The tab to move a finished search to, or null to stay on [current]. Results open on Movies, so a
 * show would look missing when the Movies tab only has unrelated titles. The tab whose top result
 * matches the [query] better wins; a tie, or a query with no match on either side, stays put, so a
 * tab the user chose is only left when the other one clearly has what they typed.
 * [topMovie] and [topTvShow] are the first result's title on each tab, or null when it is empty.
 */
internal fun suggestedSearchTab(
    query: String,
    topMovie: String?,
    topTvShow: String?,
    current: MediaTab
): MediaTab? {
    val movieScore = matchScore(query, topMovie)
    val tvShowScore = matchScore(query, topTvShow)
    return when {
        current == MediaTab.Movies && tvShowScore > movieScore -> MediaTab.TvShows
        current == MediaTab.TvShows && movieScore > tvShowScore -> MediaTab.Movies
        else -> null
    }
}

private const val NO_RESULTS = -1
private const val NO_MATCH = 0
private const val CONTAINS = 1
private const val STARTS_WITH = 2
private const val EXACT = 3

private fun matchScore(query: String, title: String?): Int {
    if (title == null) return NO_RESULTS
    val wanted = normalizeTitle(query)
    val found = normalizeTitle(title)
    return when {
        wanted.isEmpty() -> NO_MATCH
        found == wanted -> EXACT
        found.startsWith(wanted) -> STARTS_WITH
        found.contains(wanted) -> CONTAINS
        else -> NO_MATCH
    }
}

/** Lower case words only, without punctuation or a leading "the". */
private fun normalizeTitle(text: String): String =
    text.lowercase()
        .replace(Regex("[^\\p{L}\\p{N}]+"), " ")
        .trim()
        .removePrefix("the ")
