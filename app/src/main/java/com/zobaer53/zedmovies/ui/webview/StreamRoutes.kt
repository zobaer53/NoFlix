package com.zobaer53.zedmovies.ui.webview

import com.zobaer53.zedmovies.BuildConfig

/** The streaming site's origin, from `STREAM_BASE_URL` in local.properties (see app/build.gradle). */
const val STREAM_BASE_URL = BuildConfig.STREAM_BASE_URL

/**
 * The site's name: the first label of its host, without `www.`. Its mirrors share it under other
 * TLDs, and it prefixes the keys and events the site uses in the page.
 */
val STREAM_SITE_NAME: String = streamSiteName(STREAM_BASE_URL)

internal fun streamSiteName(baseUrl: String): String =
    baseUrl.substringAfter("://").substringBefore('/').substringBefore(':')
        .removePrefix("www.").substringBefore('.').lowercase()

/** A TV episode on the stream site, at `/embed/<tmdbId>/<season>/<episode>` or `/watch/<tmdbId>/<season>/<episode>`. */
data class StreamEpisode(
    val tvShowId: Int,
    val season: Int,
    val episode: Int,
    val positionSeconds: Int? = null
)

// The streaming site is a client-rendered SPA, so its pages can't be scraped with Jsoup.
// Its routes are keyed by TMDB id, so the watch URL is built directly instead. A TV show opens
// at [resume] when there is one, otherwise on its show page. `/embed/<id>` alone is always a
// movie: the site reads a TV id there as a movie id.
fun buildStreamUrl(tmdbId: Int, type: String, resume: StreamEpisode? = null): String = when {
    type.trim().lowercase() != "tv" -> "$STREAM_BASE_URL/embed/$tmdbId"
    resume != null -> buildStreamEpisodeUrl(resume)
    else -> buildStreamShowUrl(tmdbId)
}

fun buildStreamEpisodeUrl(episode: StreamEpisode): String {
    val base = "$STREAM_BASE_URL/embed/${episode.tvShowId}/${episode.season}/${episode.episode}"
    return if (episode.positionSeconds != null && episode.positionSeconds > 15) {
        "$base?t=${episode.positionSeconds}"
    } else {
        base
    }
}

/** The show page, with [season]'s episode list selected when given. */
fun buildStreamShowUrl(tvShowId: Int, season: Int? = null): String =
    "$STREAM_BASE_URL/tv/$tvShowId" + if (season != null) "?season=$season" else ""

/** The episode a player URL of either server plays, or null for any other page. */
fun parseStreamEpisode(url: String?): StreamEpisode? {
    val path = streamSitePath(url) ?: return parseAltStreamEpisode(url)
    val (id, season, episode) = EpisodePath.matchEntire(path)?.destructured ?: return null
    return StreamEpisode(
        tvShowId = id.toIntOrNull()?.takeIf { it > 0 } ?: return null,
        season = season.toIntOrNull() ?: return null,
        episode = episode.toIntOrNull()?.takeIf { it > 0 } ?: return null
    )
}

/** What the player does with a stream-site page it is about to show. */
sealed interface StreamPageAccess {
    data object Allowed : StreamPageAccess

    /** The site's own watch page: open the same title in the bare player at [url] instead. */
    data class Redirect(val url: String) : StreamPageAccess

    /** Any other page of the site (home, browse tabs, search, other titles): never shown. */
    data object Blocked : StreamPageAccess
}

/**
 * The player only shows the title it was opened for ([tmdbId]): its bare player (`/embed/…`)
 * and, for a TV show, its show page to pick an episode. The site's watch page (`/watch/…`)
 * wraps the same player in its own layout: its page-enter animation leaves a transform on a
 * parent, so the full-screen (fixed) player frame sizes to the whole page instead of the screen
 * and the video and controls end up below it, black or shifted down (#5; hidden when the system
 * animations are off). So it is swapped for the bare player. Everything else on the site stays
 * out of reach.
 */
fun streamPageAccess(url: String?, tmdbId: Int, animeId: Int? = null): StreamPageAccess {
    val path = streamSitePath(url)?.trimEnd('/') ?: return StreamPageAccess.Blocked
    // The site keeps anime under its own id; see streamAnimeId.
    if (animeId != null && streamAnimeId(url) == animeId) {
        // Its watch page (/watch/anime/<id>[?episode=N]) has the same layout problem as the other
        // watch pages and collapses the player to no height in landscape, so it is swapped for the
        // bare anime player with the same episode.
        val watchPrefix = "/watch/anime/$animeId"
        if (path.startsWith(watchPrefix)) {
            val query = url.orEmpty().substringAfter('?', "").substringBefore('#')
            val embed = "$STREAM_BASE_URL/embed/anime/$animeId${path.removePrefix(watchPrefix)}"
            return StreamPageAccess.Redirect(if (query.isEmpty()) embed else "$embed?$query")
        }
        return StreamPageAccess.Allowed
    }
    EmbedPath.matchEntire(path)?.let { match ->
        val id = match.groupValues[1].toIntOrNull()
        return if (id == tmdbId) StreamPageAccess.Allowed else StreamPageAccess.Blocked
    }
    WatchPath.matchEntire(path)?.let { match ->
        val id = match.groupValues[1].toIntOrNull()
        if (id != tmdbId) return StreamPageAccess.Blocked
        val query = url.orEmpty().substringAfter('?', "").substringBefore('#')
        val embed = "$STREAM_BASE_URL/embed/$id${match.groupValues[2]}"
        return StreamPageAccess.Redirect(if (query.isEmpty()) embed else "$embed?$query")
    }
    return if (path == "/tv/$tmdbId") StreamPageAccess.Allowed else StreamPageAccess.Blocked
}

/**
 * The site's own anime id in one of its anime routes (`/anime/<id>`, `/embed/anime/<id>/…`,
 * `/watch/anime/<id>/…`), or null for any other URL. The site moves anime show pages
 * (One Piece, …) from `/tv/<tmdbId>` to these routes, keyed by an id of its own, so the player
 * only accepts the one the title's show page was sent to (see VideoWebView).
 */
fun streamAnimeId(url: String?): Int? {
    val path = streamSitePath(url)?.trimEnd('/') ?: return null
    return AnimePath.matchEntire(path)?.groupValues?.get(1)?.toIntOrNull()?.takeIf { it > 0 }
}

/** Whether [url] is the show page of [tvShowId]. */
fun isStreamShowUrl(url: String?, tvShowId: Int): Boolean =
    streamSitePath(url)?.trimEnd('/') == "/tv/$tvShowId"

fun isStreamSiteUrl(url: String?): Boolean = streamSitePath(url) != null

fun isStreamWatchUrl(url: String?): Boolean {
    val path = streamSitePath(url) ?: return false
    return path.startsWith("/watch/") || path.startsWith("/embed/") || path == "/embed"
}

// Matches the site's domains under any TLD and subdomain (<name>.cc, www.<name>.xyz, …).
private val StreamHostRegex = Regex(
    """^(?:[a-zA-Z0-9-]+\.)*${Regex.escape(STREAM_SITE_NAME)}(?:\.[a-zA-Z0-9-]+)?$""",
    RegexOption.IGNORE_CASE
)

fun isStreamHost(host: String?): Boolean =
    host != null && StreamHostRegex.matches(host)

// Plain string parsing rather than android.net.Uri, so this runs in JVM unit tests.
internal fun streamSitePath(url: String?): String? {
    val (host, path) = url?.let(UrlParts::matchEntire)?.destructured ?: return null
    return if (isStreamHost(host)) path.ifEmpty { "/" } else null
}

private val UrlParts = Regex("""https?://([^/?#:]+)(?::\d+)?([^?#]*)(?:[?#].*)?""")
// The bare player's routes: /embed/<id>, /embed/<id>/<s>/<e>, /embed/{movie,tv,series}/<id>[/<s>/<e>].
private val EmbedPath = Regex("""/embed/(?:(?:movie|tv|series)/)?(\d+)(?:/\d+/\d+)?""")
private val WatchPath = Regex("""/watch/(\d+)(/\d+/\d+)?""")
private val AnimePath = Regex("""/(?:anime|embed/anime|watch/anime)/(\d+)(?:/\d+){0,2}""")
private val EpisodePath =Regex("""/(?:watch|embed(?:/tv)?)/(\d+)/(\d+)/(\d+)/?""")
