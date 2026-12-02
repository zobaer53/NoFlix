package com.zobaer53.zedmovies.data.network.model.update

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * The parts of GitHub's `releases/latest` response the app uses. Every field has a default so a
 * release with missing pieces decodes (and then fails the version/APK checks) instead of
 * breaking the whole release check.
 */
@Serializable
data class NetworkGitHubRelease(
    @SerialName("tag_name")
    val tagName: String? = null,
    @SerialName("html_url")
    val htmlUrl: String? = null,
    val name: String? = null,
    val body: String? = null,
    val assets: List<NetworkGitHubAsset> = emptyList()
)

/** One file attached to a release; [size] is 0 when GitHub doesn't report it. */
@Serializable
data class NetworkGitHubAsset(
    val name: String? = null,
    @SerialName("browser_download_url")
    val browserDownloadUrl: String? = null,
    val size: Long = 0
)
