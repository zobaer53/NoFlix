package com.zobaer53.zedmovies.data.backup

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.FileNotFoundException
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

/** The export folder is gone, or the app no longer holds its permission. */
class FolderUnavailableException(message: String, cause: Throwable? = null) :
    IOException(message, cause)

/** Storage Access Framework access to the export folder and to picked backup files. */
@Singleton
class BackupDocumentStore @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val contentResolver get() = context.contentResolver

    /** Takes the folder's persistable read+write permission. Throws [SecurityException] if refused. */
    fun takePermission(treeUri: String) {
        contentResolver.takePersistableUriPermission(Uri.parse(treeUri), FOLDER_FLAGS)
    }

    fun releasePermission(treeUri: String) {
        runCatching { contentResolver.releasePersistableUriPermission(Uri.parse(treeUri), FOLDER_FLAGS) }
    }

    fun folderName(treeUri: String): String? =
        runCatching { DocumentFile.fromTreeUri(context, Uri.parse(treeUri))?.name }.getOrNull()

    fun displayName(fileUri: String): String? =
        runCatching { DocumentFile.fromSingleUri(context, Uri.parse(fileUri))?.name }.getOrNull()

    /**
     * Replaces [fileName] in the folder with [content]. The data goes to a temporary file first,
     * which then takes the old file's place, so a failed write leaves the previous backup intact.
     * Providers that can't rename get the file truncated and rewritten in place.
     */
    fun write(treeUri: String, fileName: String, content: ByteArray) {
        val folder = openFolder(treeUri)
        try {
            val tempName = "$fileName$TEMP_SUFFIX"
            folder.findFile(tempName)?.delete()
            val temp = folder.createFile(TEMP_MIME_TYPE, tempName)
                ?: throw IOException("Can't create $tempName")
            try {
                writeTo(temp.uri, "w", content)
            } catch (e: IOException) {
                temp.delete()
                throw e
            }

            val existing = folder.findFile(fileName)
            if (existing != null && !existing.delete()) {
                // Can't swap files: overwrite in place instead.
                writeTo(existing.uri, "wt", content)
                temp.delete()
                return
            }
            if (temp.renameTo(fileName) && temp.name == fileName) return

            // Rename unsupported (or the provider picked another name): write the target directly.
            val target = folder.findFile(fileName)
                ?: folder.createFile(MIME_TYPE, fileName)
                ?: throw IOException("Can't create $fileName")
            writeTo(target.uri, "wt", content)
            if (target.uri != temp.uri) temp.delete()
        } catch (e: SecurityException) {
            throw FolderUnavailableException("Permission lost", e)
        } catch (e: FileNotFoundException) {
            throw if (folderExists(treeUri)) e else FolderUnavailableException("Folder gone", e)
        }
    }

    /** Reads a picked document, refusing anything larger than a backup could be. */
    fun read(fileUri: String): String {
        val uri = Uri.parse(fileUri)
        val stream = contentResolver.openInputStream(uri) ?: throw IOException("Can't open $uri")
        val bytes = stream.use { input ->
            val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
            val output = java.io.ByteArrayOutputStream()
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                output.write(buffer, 0, read)
                if (output.size() > MAX_BACKUP_BYTES) throw InvalidBackupException("File too large")
            }
            output.toByteArray()
        }
        return bytes.toString(Charsets.UTF_8)
    }

    private fun openFolder(treeUri: String): DocumentFile {
        val uri = Uri.parse(treeUri)
        val hasPermission = contentResolver.persistedUriPermissions.any {
            it.uri == uri && it.isReadPermission && it.isWritePermission
        }
        if (!hasPermission) throw FolderUnavailableException("No permission for $uri")
        val folder = try {
            DocumentFile.fromTreeUri(context, uri)
        } catch (e: SecurityException) {
            throw FolderUnavailableException("Permission lost", e)
        }
        if (folder == null || !folder.isDirectory || !folder.canWrite()) {
            throw FolderUnavailableException("Folder unavailable: $uri")
        }
        return folder
    }

    private fun folderExists(treeUri: String): Boolean = runCatching {
        DocumentFile.fromTreeUri(context, Uri.parse(treeUri))?.isDirectory == true
    }.getOrDefault(false)

    private fun writeTo(uri: Uri, mode: String, content: ByteArray) {
        val stream = contentResolver.openOutputStream(uri, mode) ?: throw IOException("Can't open $uri")
        stream.use { it.write(content) }
    }

    companion object {
        const val MIME_TYPE = "application/json"

        // No extension is added for this type, so the temp file keeps its exact name.
        private const val TEMP_MIME_TYPE = "application/octet-stream"
        private const val TEMP_SUFFIX = ".tmp"
        private const val MAX_BACKUP_BYTES = 16 * 1024 * 1024

        private const val FOLDER_FLAGS =
            Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
    }
}
