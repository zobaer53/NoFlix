package com.zobaer53.zedmovies.data.backup

import com.zobaer53.zedmovies.data.backup.model.BackupFile
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.intOrNull

/** The file isn't a NoFlix backup, is damaged, or comes from a newer app version. */
class InvalidBackupException(message: String, cause: Throwable? = null) : Exception(message, cause)

/** Reads and writes [BackupFile] JSON. */
object BackupSerializer {
    private val json = Json {
        // format and version have defaults but must always be written.
        encodeDefaults = true
        explicitNulls = false
        ignoreUnknownKeys = true
        prettyPrint = true
    }

    fun encode(backup: BackupFile): String = json.encodeToString(BackupFile.serializer(), backup)

    /** Checks the format and version before decoding the rest, so a newer file fails clearly. */
    fun decode(text: String): BackupFile {
        val root = try {
            json.parseToJsonElement(text) as? JsonObject
        } catch (e: SerializationException) {
            throw InvalidBackupException("Not JSON", e)
        } ?: throw InvalidBackupException("Not a JSON object")

        val format = (root["format"] as? JsonPrimitive)?.takeIf { it.isString }?.content
        if (format != BackupFile.FORMAT) throw InvalidBackupException("Unknown format: $format")
        val version = (root["version"] as? JsonPrimitive)?.intOrNull
            ?: throw InvalidBackupException("Missing version")
        if (version !in 1..BackupFile.CURRENT_VERSION) {
            throw InvalidBackupException("Unsupported version $version")
        }

        return try {
            json.decodeFromJsonElement(BackupFile.serializer(), root)
        } catch (e: SerializationException) {
            throw InvalidBackupException("Malformed backup", e)
        } catch (e: IllegalArgumentException) {
            throw InvalidBackupException("Malformed backup", e)
        }
    }
}
