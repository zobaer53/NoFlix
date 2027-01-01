package com.zobaer53.zedmovies.ui.webview

import com.zobaer53.zedmovies.domain.model.settings.StreamServer

// Every site rule of the player goes through these, so each server only ever accepts its own
// pages and scripts.

/** The saved or requested server, or [StreamServer.Primary] when Server 2 isn't configured. */
fun availableStreamServer(
    server: StreamServer,
    altConfigured: Boolean = isAltStreamConfigured
): StreamServer = if (altConfigured) server else StreamServer.Primary

fun StreamServer.buildUrl(tmdbId: Int, type: String, resume: StreamEpisode? = null): String =
    when (this) {
        StreamServer.Primary -> buildStreamUrl(tmdbId, type, resume)
        StreamServer.Alt -> buildAltStreamUrl(tmdbId, type, resume)
    }

/** [animeId] only exists on Server 1 (see streamAnimeId). */
fun StreamServer.pageAccess(url: String?, tmdbId: Int, animeId: Int? = null): StreamPageAccess =
    when (this) {
        StreamServer.Primary -> streamPageAccess(url, tmdbId, animeId)
        StreamServer.Alt -> altStreamPageAccess(url, tmdbId)
    }

fun StreamServer.isSiteUrl(url: String?): Boolean = when (this) {
    StreamServer.Primary -> isStreamSiteUrl(url)
    StreamServer.Alt -> isAltStreamSiteUrl(url)
}

fun StreamServer.isWatchUrl(url: String?): Boolean = when (this) {
    StreamServer.Primary -> isStreamWatchUrl(url)
    StreamServer.Alt -> isAltStreamWatchUrl(url)
}

/** The origins that get this server's document-start script and the app bridge. */
val StreamServer.originRules: Set<String>
    get() = when (this) {
        StreamServer.Primary -> STREAM_ALLOWED_ORIGIN_RULES
        StreamServer.Alt -> ALT_STREAM_ALLOWED_ORIGIN_RULES
    }

val StreamServer.documentStartScript: String
    get() = when (this) {
        StreamServer.Primary -> STREAM_DOCUMENT_START_SCRIPT
        StreamServer.Alt -> ALT_STREAM_DOCUMENT_START_SCRIPT
    }

val StreamServer.frameDocumentStartScript: String
    get() = when (this) {
        StreamServer.Primary -> PLAYER_FRAME_DOCUMENT_START_SCRIPT
        StreamServer.Alt -> ALT_PLAYER_FRAME_DOCUMENT_START_SCRIPT
    }

val StreamServer.pageScript: String
    get() = when (this) {
        StreamServer.Primary -> STREAM_PAGE_SCRIPT
        StreamServer.Alt -> ALT_STREAM_PAGE_SCRIPT
    }
