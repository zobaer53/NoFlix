package com.zobaer53.zedmovies.ui.webview

import com.zobaer53.zedmovies.BuildConfig

/** Server 2's origin, from `ALT_STREAM_BASE_URL` in local.properties; empty when not configured. */
const val ALT_STREAM_BASE_URL = BuildConfig.ALT_STREAM_BASE_URL

/** The first label of Server 2's host, without `www.`; empty when not configured. */
val ALT_STREAM_SITE_NAME: String = streamSiteName(ALT_STREAM_BASE_URL)

/** Server 2 is hidden everywhere when it isn't configured. */
val isAltStreamConfigured: Boolean = ALT_STREAM_BASE_URL.isNotEmpty()

/** Server 2's host (with and without `www.`). Unlike Server 1 it has no mirrors. */
internal val ALT_STREAM_HOSTS: Set<String> = ALT_STREAM_BASE_URL
    .substringAfter("://").substringBefore('/').substringBefore(':')
    .removePrefix("www.").lowercase()
    .let { if (it.isEmpty()) emptySet() else setOf(it, "www.$it") }

/**
 * Server 2's player for a title. It has no show page, so a TV show with nothing to [resume]
 * starts at S1 E1; the player's own Episodes menu picks the others.
 */
fun buildAltStreamUrl(tmdbId: Int, type: String, resume: StreamEpisode? = null): String = when {
    type.trim().lowercase() != "tv" -> "$ALT_STREAM_BASE_URL/watch/movie/$tmdbId"
    else -> "$ALT_STREAM_BASE_URL/watch/tv/$tmdbId/${resume?.season ?: 1}/${resume?.episode ?: 1}"
}

private fun altStreamPath(url: String?): String? {
    val (host, path) = url?.let(AltUrlParts::matchEntire)?.destructured ?: return null
    return if (host.lowercase() in ALT_STREAM_HOSTS) path.ifEmpty { "/" } else null
}

fun isAltStreamSiteUrl(url: String?): Boolean = altStreamPath(url) != null

/** Whether [url] is one of Server 2's player pages. */
fun isAltStreamWatchUrl(url: String?): Boolean =
    altStreamPath(url)?.startsWith("/watch/") == true

/** The episode a Server 2 URL plays, or null for any other page. */
fun parseAltStreamEpisode(url: String?): StreamEpisode? {
    val path = altStreamPath(url) ?: return null
    val (id, season, episode) = AltEpisodePath.matchEntire(path)?.destructured ?: return null
    return StreamEpisode(
        tvShowId = id.toIntOrNull()?.takeIf { it > 0 } ?: return null,
        season = season.toIntOrNull() ?: return null,
        episode = episode.toIntOrNull()?.takeIf { it > 0 } ?: return null
    )
}

/**
 * Whether [url] is Server 2's title page for [tmdbId] (`/movie/<id>-name` or `/series/<id>-name`,
 * the name being optional), which is where its player's Back button leads.
 */
fun isAltStreamTitlePage(url: String?, tmdbId: Int): Boolean {
    val path = altStreamPath(url) ?: return false
    return AltTitlePath.matchEntire(path)?.groupValues?.get(1)?.toIntOrNull() == tmdbId
}

/**
 * The Server 2 player only shows the title it was opened for ([tmdbId]): its watch page. The
 * title page its Back button leads to, and everything else, is [StreamPageAccess.Blocked].
 */
fun altStreamPageAccess(url: String?, tmdbId: Int): StreamPageAccess {
    val path = altStreamPath(url)?.trimEnd('/') ?: return StreamPageAccess.Blocked
    val match = AltMoviePath.matchEntire(path) ?: AltEpisodePath.matchEntire(path)
    return if (match?.groupValues?.get(1)?.toIntOrNull() == tmdbId) {
        StreamPageAccess.Allowed
    } else {
        StreamPageAccess.Blocked
    }
}

// Stricter than Server 1's: https only and no user info or port, as the app builds every URL.
private val AltUrlParts = Regex("""https://([^/?#:@]+)([^?#]*)(?:[?#].*)?""")
private val AltTitlePath = Regex("""/(?:movie|series)/(\d+)(?:-[^/]*)?/?""")
private val AltMoviePath = Regex("""/watch/movie/(\d+)""")
private val AltEpisodePath = Regex("""/watch/tv/(\d+)/(\d+)/(\d+)/?""")
