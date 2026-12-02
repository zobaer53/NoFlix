package com.zobaer53.zedmovies.data.backup.model

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement

/**
 * The backup file (`NoFlix-backup.json`). Its own types, not the Room entities, so a schema
 * change doesn't silently change the file format. Bump [BackupFile.CURRENT_VERSION] on any
 * change older apps can't read; older apps then reject the file instead of misreading it.
 */
@Serializable
data class BackupFile(
    val format: String = FORMAT,
    val version: Int = CURRENT_VERSION,
    /** ISO-8601 instant, for people reading the file. */
    val exportedAt: String,
    val exportedAtEpochMillis: Long,
    val appVersionName: String,
    val wishlist: List<WishlistBackup> = emptyList(),
    val lastWatchedEpisodes: List<LastWatchedEpisodeBackup> = emptyList(),
    /** DataStore preferences by key name. */
    val preferences: Map<String, PreferenceBackup> = emptyMap()
) {
    val itemCount: Int get() = wishlist.size + lastWatchedEpisodes.size + preferences.size

    companion object {
        const val FORMAT = "noflix-backup"
        const val CURRENT_VERSION = 1
    }
}

@Serializable
data class WishlistBackup(
    /** [MEDIA_TYPE_MOVIE] or [MEDIA_TYPE_TV]. */
    val mediaType: String,
    val tmdbId: Int
) {
    companion object {
        const val MEDIA_TYPE_MOVIE = "movie"
        const val MEDIA_TYPE_TV = "tv"
    }
}

@Serializable
data class LastWatchedEpisodeBackup(
    val tvShowId: Int,
    val season: Int,
    val episode: Int,
    val positionSeconds: Double? = null,
    val durationSeconds: Double? = null,
    val completed: Boolean = false,
    val updatedAt: Long
)

/**
 * One preference: [type] is one of the `TYPE_*` names, [value] a JSON string, number, boolean
 * or (string sets) array of strings. Byte arrays are Base64 strings.
 */
@Serializable
data class PreferenceBackup(
    val type: String,
    val value: JsonElement
) {
    companion object {
        const val TYPE_STRING = "string"
        const val TYPE_INT = "int"
        const val TYPE_LONG = "long"
        const val TYPE_BOOLEAN = "boolean"
        const val TYPE_FLOAT = "float"
        const val TYPE_DOUBLE = "double"
        const val TYPE_STRING_SET = "string_set"
        const val TYPE_BYTES = "bytes"
    }
}
