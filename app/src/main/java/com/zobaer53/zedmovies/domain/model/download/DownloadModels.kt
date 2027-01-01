package com.zobaer53.zedmovies.domain.model.download

/** What to download: a movie, or one episode of a TV show, by TMDB id. */
sealed interface DownloadTarget {
    val tmdbId: Int

    data class Movie(override val tmdbId: Int) : DownloadTarget

    data class Episode(override val tmdbId: Int, val season: Int, val episode: Int) : DownloadTarget
}

/**
 * A file that answered the probe. Nothing here is free text from the download API: [quality] is a
 * number (2160, 1080…; 0 when unknown), [size] a validated "6.2 GB" (or "") and [tags] come from a
 * fixed list.
 */
data class DownloadOption(
    val url: String,
    val quality: Int,
    val size: String,
    val sizeBytes: Long?,
    val tags: List<String>,
    /** "mkv", "mp4", …, without the dot. */
    val extension: String
)

data class DownloadSeason(val number: Int, val episodeCount: Int)
