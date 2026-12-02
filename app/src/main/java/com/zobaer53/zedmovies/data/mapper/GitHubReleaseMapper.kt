package com.zobaer53.zedmovies.data.mapper

import com.zobaer53.zedmovies.data.network.model.update.NetworkGitHubAsset
import com.zobaer53.zedmovies.data.network.model.update.NetworkGitHubRelease
import com.zobaer53.zedmovies.domain.model.update.AppRelease
import com.zobaer53.zedmovies.domain.model.update.AppVersion

/** The APK name the release workflow publishes; preferred over any other `.apk` asset. */
internal const val ApkAssetName = "NoFlix.apk"

/**
 * Maps a GitHub release to [AppRelease], or null when it has no version this app can compare or
 * no installable APK.
 *
 * Only `https://` download URLs are accepted: the app hands the file to Android's installer, so
 * a release asset must never be fetched over an unencrypted connection. The app's own
 * `NoFlix.apk` wins over other APKs (the release also carries the R8 mapping file, which isn't
 * an APK at all).
 */
internal fun NetworkGitHubRelease.asAppRelease(): AppRelease? {
    val parsedVersion = AppVersion.parse(tagName) ?: return null
    val installableAssets = assets.filter { it.isHttpsDownload() }
    val asset = installableAssets.firstOrNull { it.name.equals(ApkAssetName, ignoreCase = true) }
        ?: installableAssets.firstOrNull { it.name?.endsWith(".apk", ignoreCase = true) == true }
        ?: return null
    val downloadUrl = asset.browserDownloadUrl ?: return null

    return AppRelease(
        version = parsedVersion,
        tagName = tagName?.trim().orEmpty(),
        name = name.orEmpty(),
        body = body.orEmpty(),
        htmlUrl = htmlUrl.orEmpty(),
        assetUrl = downloadUrl,
        assetSize = asset.size.coerceAtLeast(0)
    )
}

private fun NetworkGitHubAsset.isHttpsDownload(): Boolean =
    browserDownloadUrl?.startsWith("https://", ignoreCase = true) == true
