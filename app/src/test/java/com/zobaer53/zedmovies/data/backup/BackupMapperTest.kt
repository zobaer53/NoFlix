package com.zobaer53.zedmovies.data.backup

import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.byteArrayPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.mutablePreferencesOf
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import com.zobaer53.zedmovies.data.backup.model.BackupFile
import com.zobaer53.zedmovies.data.backup.model.PreferenceBackup
import com.zobaer53.zedmovies.data.backup.model.WishlistBackup
import com.zobaer53.zedmovies.data.database.model.common.MediaType
import com.zobaer53.zedmovies.data.database.model.watch.LastWatchedEpisodeEntity
import com.zobaer53.zedmovies.data.database.model.wishlist.WishlistEntity
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupMapperTest {
    private fun episode(season: Int, episode: Int, updatedAt: Long) = LastWatchedEpisodeEntity(
        tvShowId = 1396,
        season = season,
        episode = episode,
        positionSeconds = 100.0,
        durationSeconds = 2800.0,
        completed = false,
        updatedAt = updatedAt
    )

    @Test
    fun `restored episode wins when it is newer`() {
        val current = episode(1, 1, updatedAt = 10)
        val restored = episode(2, 5, updatedAt = 20)
        assertSame(restored, mergeLastWatchedEpisode(current, restored))
    }

    @Test
    fun `current episode stays when it is newer or as new`() {
        val current = episode(3, 1, updatedAt = 30)
        assertSame(current, mergeLastWatchedEpisode(current, episode(2, 5, updatedAt = 20)))
        assertSame(current, mergeLastWatchedEpisode(current, episode(2, 5, updatedAt = 30)))
    }

    @Test
    fun `restored episode fills a missing show`() {
        val restored = episode(2, 5, updatedAt = 20)
        assertSame(restored, mergeLastWatchedEpisode(null, restored))
    }

    @Test
    fun `episode round trips through the backup type`() {
        val entity = episode(2, 5, updatedAt = 20)
        assertEquals(entity, entity.asBackup().asEntityOrNull())
    }

    @Test
    fun `wish list round trips and skips what it can't restore`() {
        val movie = WishlistEntity(id = 7, networkId = 603, mediaType = MediaType.Wishlist.Movie)
        val show = WishlistEntity(id = 8, networkId = 1396, mediaType = MediaType.Wishlist.TvShow)
        assertEquals(WishlistBackup("movie", 603), movie.asBackup())
        assertEquals(WishlistBackup("tv", 1396), show.asBackup())
        // Row ids are local: restored entries get new ones.
        assertEquals(movie.copy(id = 0), movie.asBackup().asEntityOrNull())
        assertNull(WishlistBackup("person", 1).asEntityOrNull())
        assertNull(WishlistBackup("movie", 0).asEntityOrNull())
    }

    @Test
    fun `export leaves out the backup's own keys`() {
        val preferences = mutablePreferencesOf(
            stringPreferencesKey("content_language") to "de",
            BackupPreferenceKeys.FOLDER_URI to "content://tree/1",
            BackupPreferenceKeys.FOLDER_NAME to "Backups",
            BackupPreferenceKeys.AUTO_EXPORT to true,
            BackupPreferenceKeys.LAST_EXPORT_EPOCH_MILLIS to 123L
        )
        assertEquals(setOf("content_language"), preferences.asBackup().keys)
    }

    @Test
    fun `restore ignores the backup's own keys`() {
        val target = mutablePreferencesOf(BackupPreferenceKeys.FOLDER_URI to "content://tree/current")
        val restored = target.restore(
            mapOf(
                "backup_folder_uri" to PreferenceBackup("string", JsonPrimitive("content://tree/old")),
                "backup_auto_export" to PreferenceBackup("boolean", JsonPrimitive(true)),
                "content_language" to PreferenceBackup("string", JsonPrimitive("fr"))
            )
        )
        assertEquals(1, restored)
        assertEquals("content://tree/current", target[BackupPreferenceKeys.FOLDER_URI])
        assertNull(target[BackupPreferenceKeys.AUTO_EXPORT])
        assertEquals("fr", target[stringPreferencesKey("content_language")])
    }

    @Test
    fun `every preference type survives export, JSON and restore`() {
        val bytes = byteArrayOf(1, 2, 3, -1)
        val source = mutablePreferencesOf(
            stringPreferencesKey("s") to "text",
            intPreferencesKey("i") to 42,
            longPreferencesKey("l") to 9_000_000_000L,
            booleanPreferencesKey("b") to true,
            floatPreferencesKey("f") to 0.1f,
            doublePreferencesKey("d") to 0.1,
            stringSetPreferencesKey("set") to setOf("x", "y"),
            byteArrayPreferencesKey("bytes") to bytes
        )
        val file = BackupFile(
            exportedAt = "x",
            exportedAtEpochMillis = 0,
            appVersionName = "3",
            preferences = source.asBackup()
        )
        val decoded = BackupSerializer.decode(BackupSerializer.encode(file))

        val target = emptyPreferences().toMutablePreferences()
        assertEquals(8, target.restore(decoded.preferences))
        assertEquals("text", target[stringPreferencesKey("s")])
        assertEquals(42, target[intPreferencesKey("i")])
        assertEquals(9_000_000_000L, target[longPreferencesKey("l")])
        assertEquals(true, target[booleanPreferencesKey("b")])
        assertEquals(0.1f, target[floatPreferencesKey("f")])
        assertEquals(0.1, target[doublePreferencesKey("d")])
        assertEquals(setOf("x", "y"), target[stringSetPreferencesKey("set")])
        assertArrayEquals(bytes, target[byteArrayPreferencesKey("bytes")])
    }

    @Test
    fun `restore skips unknown types and mismatched values`() {
        val target = emptyPreferences().toMutablePreferences()
        val restored = target.restore(
            mapOf(
                "future" to PreferenceBackup("color", JsonPrimitive("#fff")),
                "count" to PreferenceBackup("int", JsonPrimitive("not a number")),
                "name" to PreferenceBackup("string", JsonPrimitive(5)),
                "ok" to PreferenceBackup("boolean", JsonPrimitive(false))
            )
        )
        assertEquals(1, restored)
        assertTrue(target.asMap().keys.map { it.name } == listOf("ok"))
    }
}
