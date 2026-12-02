package com.zobaer53.zedmovies.data.backup

import com.zobaer53.zedmovies.data.backup.model.BackupFile
import com.zobaer53.zedmovies.data.backup.model.LastWatchedEpisodeBackup
import com.zobaer53.zedmovies.data.backup.model.PreferenceBackup
import com.zobaer53.zedmovies.data.backup.model.WishlistBackup
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupSerializerTest {
    private val backup = BackupFile(
        exportedAt = "2026-12-02T10:00:00Z",
        exportedAtEpochMillis = 1_796_205_600_000,
        appVersionName = "3.1.0",
        wishlist = listOf(
            WishlistBackup(WishlistBackup.MEDIA_TYPE_MOVIE, 603),
            WishlistBackup(WishlistBackup.MEDIA_TYPE_TV, 1396)
        ),
        lastWatchedEpisodes = listOf(
            LastWatchedEpisodeBackup(1396, 2, 3, 512.5, 2800.0, completed = false, updatedAt = 42),
            LastWatchedEpisodeBackup(1399, 1, 1, updatedAt = 7)
        ),
        preferences = mapOf(
            "content_language" to PreferenceBackup(PreferenceBackup.TYPE_STRING, JsonPrimitive("de")),
            "tags" to PreferenceBackup(
                PreferenceBackup.TYPE_STRING_SET,
                JsonArray(listOf(JsonPrimitive("a"), JsonPrimitive("b")))
            )
        )
    )

    @Test
    fun `round trip keeps everything`() {
        val text = BackupSerializer.encode(backup)
        assertEquals(backup, BackupSerializer.decode(text))
    }

    @Test
    fun `format and version are always written`() {
        val text = BackupSerializer.encode(backup)
        assertTrue(text, text.contains("\"format\": \"noflix-backup\""))
        assertTrue(text, text.contains("\"version\": 1"))
    }

    @Test
    fun `unknown keys from the same version are ignored`() {
        val text = """{"format":"noflix-backup","version":1,"exportedAt":"x","exportedAtEpochMillis":1,
            |"appVersionName":"3","extra":true,"wishlist":[{"mediaType":"movie","tmdbId":5,"note":"x"}]}""".trimMargin()
        assertEquals(listOf(WishlistBackup("movie", 5)), BackupSerializer.decode(text).wishlist)
    }

    @Test(expected = InvalidBackupException::class)
    fun `newer version is rejected`() {
        BackupSerializer.decode(
            BackupSerializer.encode(backup).replace("\"version\": 1", "\"version\": 2")
        )
    }

    @Test(expected = InvalidBackupException::class)
    fun `version zero is rejected`() {
        BackupSerializer.decode(
            BackupSerializer.encode(backup).replace("\"version\": 1", "\"version\": 0")
        )
    }

    @Test(expected = InvalidBackupException::class)
    fun `other format is rejected`() {
        BackupSerializer.decode(
            BackupSerializer.encode(backup).replace("noflix-backup", "something-else")
        )
    }

    @Test(expected = InvalidBackupException::class)
    fun `missing format is rejected`() {
        BackupSerializer.decode("""{"version":1}""")
    }

    @Test(expected = InvalidBackupException::class)
    fun `non json is rejected`() {
        BackupSerializer.decode("hello")
    }

    @Test(expected = InvalidBackupException::class)
    fun `json array is rejected`() {
        BackupSerializer.decode("[]")
    }

    @Test(expected = InvalidBackupException::class)
    fun `malformed body is rejected`() {
        BackupSerializer.decode(
            """{"format":"noflix-backup","version":1,"exportedAt":"x","exportedAtEpochMillis":1,
                |"appVersionName":"3","wishlist":"nope"}""".trimMargin()
        )
    }
}
