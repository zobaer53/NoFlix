package com.zobaer53.zedmovies.data.backup

import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.byteArrayPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import com.zobaer53.zedmovies.data.backup.model.LastWatchedEpisodeBackup
import com.zobaer53.zedmovies.data.backup.model.PreferenceBackup
import com.zobaer53.zedmovies.data.backup.model.PreferenceBackup.Companion.TYPE_BOOLEAN
import com.zobaer53.zedmovies.data.backup.model.PreferenceBackup.Companion.TYPE_BYTES
import com.zobaer53.zedmovies.data.backup.model.PreferenceBackup.Companion.TYPE_DOUBLE
import com.zobaer53.zedmovies.data.backup.model.PreferenceBackup.Companion.TYPE_FLOAT
import com.zobaer53.zedmovies.data.backup.model.PreferenceBackup.Companion.TYPE_INT
import com.zobaer53.zedmovies.data.backup.model.PreferenceBackup.Companion.TYPE_LONG
import com.zobaer53.zedmovies.data.backup.model.PreferenceBackup.Companion.TYPE_STRING
import com.zobaer53.zedmovies.data.backup.model.PreferenceBackup.Companion.TYPE_STRING_SET
import com.zobaer53.zedmovies.data.backup.model.WishlistBackup
import com.zobaer53.zedmovies.data.database.model.common.MediaType
import com.zobaer53.zedmovies.data.database.model.watch.LastWatchedEpisodeEntity
import com.zobaer53.zedmovies.data.database.model.wishlist.WishlistEntity
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.double
import kotlinx.serialization.json.float
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import java.util.Base64

// Wish list

internal fun WishlistEntity.asBackup() = WishlistBackup(
    mediaType = when (mediaType) {
        MediaType.Wishlist.Movie -> WishlistBackup.MEDIA_TYPE_MOVIE
        MediaType.Wishlist.TvShow -> WishlistBackup.MEDIA_TYPE_TV
    },
    tmdbId = networkId
)

/** Null for entries this version can't restore (unknown media type, invalid id). */
internal fun WishlistBackup.asEntityOrNull(): WishlistEntity? {
    val type = when (mediaType) {
        WishlistBackup.MEDIA_TYPE_MOVIE -> MediaType.Wishlist.Movie
        WishlistBackup.MEDIA_TYPE_TV -> MediaType.Wishlist.TvShow
        else -> return null
    }
    if (tmdbId <= 0) return null
    return WishlistEntity(networkId = tmdbId, mediaType = type)
}

// Last watched episodes

internal fun LastWatchedEpisodeEntity.asBackup() = LastWatchedEpisodeBackup(
    tvShowId = tvShowId,
    season = season,
    episode = episode,
    positionSeconds = positionSeconds,
    durationSeconds = durationSeconds,
    completed = completed,
    updatedAt = updatedAt
)

internal fun LastWatchedEpisodeBackup.asEntityOrNull(): LastWatchedEpisodeEntity? {
    if (tvShowId <= 0 || season < 0 || episode < 0) return null
    return LastWatchedEpisodeEntity(
        tvShowId = tvShowId,
        season = season,
        episode = episode,
        positionSeconds = positionSeconds,
        durationSeconds = durationSeconds,
        completed = completed,
        updatedAt = updatedAt
    )
}

/** Restoring keeps whichever record of a show was updated last; a tie keeps the current one. */
internal fun mergeLastWatchedEpisode(
    current: LastWatchedEpisodeEntity?,
    restored: LastWatchedEpisodeEntity
): LastWatchedEpisodeEntity =
    if (current == null || restored.updatedAt > current.updatedAt) restored else current

// Preferences

/** Every preference except the [excluded] key names, in a stable (sorted) order. */
internal fun Preferences.asBackup(
    excluded: Set<String> = BackupPreferenceKeys.EXCLUDED_NAMES
): Map<String, PreferenceBackup> = asMap()
    .mapNotNull { (key, value) ->
        if (key.name in excluded) null else value.asPreferenceBackup()?.let { key.name to it }
    }
    .sortedBy { it.first }
    .toMap()

private fun Any.asPreferenceBackup(): PreferenceBackup? = when (this) {
    is String -> PreferenceBackup(TYPE_STRING, JsonPrimitive(this))
    is Int -> PreferenceBackup(TYPE_INT, JsonPrimitive(this))
    is Long -> PreferenceBackup(TYPE_LONG, JsonPrimitive(this))
    is Boolean -> PreferenceBackup(TYPE_BOOLEAN, JsonPrimitive(this))
    is Float -> PreferenceBackup(TYPE_FLOAT, JsonPrimitive(this))
    is Double -> PreferenceBackup(TYPE_DOUBLE, JsonPrimitive(this))
    is Set<*> -> PreferenceBackup(
        TYPE_STRING_SET,
        JsonArray(filterIsInstance<String>().sorted().map(::JsonPrimitive))
    )
    is ByteArray -> PreferenceBackup(TYPE_BYTES, JsonPrimitive(Base64.getEncoder().encodeToString(this)))
    else -> null
}

/**
 * Writes the restored preferences, skipping the [excluded] key names and any entry of an
 * unknown type or with a value that doesn't match its type. Returns how many were restored.
 */
internal fun MutablePreferences.restore(
    backup: Map<String, PreferenceBackup>,
    excluded: Set<String> = BackupPreferenceKeys.EXCLUDED_NAMES
): Int {
    var restored = 0
    for ((name, preference) in backup) {
        if (name in excluded) continue
        val applied = runCatching { applyPreference(name, preference) }.getOrDefault(false)
        if (applied) restored++
    }
    return restored
}

private fun MutablePreferences.applyPreference(name: String, preference: PreferenceBackup): Boolean {
    val value = preference.value
    when (preference.type) {
        TYPE_STRING -> {
            val primitive = value.jsonPrimitive
            if (!primitive.isString) return false
            this[stringPreferencesKey(name)] = primitive.content
        }
        TYPE_INT -> this[intPreferencesKey(name)] = value.jsonPrimitive.int
        TYPE_LONG -> this[longPreferencesKey(name)] = value.jsonPrimitive.long
        TYPE_BOOLEAN -> this[booleanPreferencesKey(name)] = value.jsonPrimitive.boolean
        TYPE_FLOAT -> this[floatPreferencesKey(name)] = value.jsonPrimitive.float
        TYPE_DOUBLE -> this[doublePreferencesKey(name)] = value.jsonPrimitive.double
        TYPE_STRING_SET -> {
            val items = (value as? JsonArray ?: return false).map {
                val primitive = it.jsonPrimitive
                if (!primitive.isString) return false
                primitive.content
            }
            this[stringSetPreferencesKey(name)] = items.toSet()
        }
        TYPE_BYTES -> {
            val primitive = value.jsonPrimitive
            if (!primitive.isString) return false
            this[byteArrayPreferencesKey(name)] = Base64.getDecoder().decode(primitive.content)
        }
        else -> return false
    }
    return true
}
