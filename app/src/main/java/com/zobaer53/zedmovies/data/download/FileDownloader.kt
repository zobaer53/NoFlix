package com.zobaer53.zedmovies.data.download

import android.app.DownloadManager
import android.content.Context
import android.os.Environment
import android.util.Log
import android.webkit.MimeTypeMap
import androidx.core.net.toUri
import com.zobaer53.zedmovies.data.network.api.DownloadUserAgent
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject

/** Saves a file into `Downloads/NoFlix/` with the system's DownloadManager. */
class FileDownloader @Inject constructor(
    @ApplicationContext private val context: Context
) {
    fun enqueue(url: String, fileName: String): Boolean = try {
        val request = DownloadManager.Request(url.toUri())
            .setTitle(fileName)
            // The same identity the link was probed with.
            .addRequestHeader("User-Agent", DownloadUserAgent)
            .setAllowedOverRoaming(false)
            .setNotificationVisibility(
                DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED
            )
            .setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, "$Folder/$fileName")
        MimeTypeMap.getSingleton()
            .getMimeTypeFromExtension(fileName.substringAfterLast('.'))
            ?.let(request::setMimeType)
        context.getSystemService(DownloadManager::class.java).enqueue(request)
        true
    } catch (error: RuntimeException) {
        // DownloadManager disabled on the device, or storage unavailable.
        Log.w("FileDownloader", "Couldn't start the download: ${error.javaClass.simpleName}")
        false
    }
}

private const val Folder = "NoFlix"
