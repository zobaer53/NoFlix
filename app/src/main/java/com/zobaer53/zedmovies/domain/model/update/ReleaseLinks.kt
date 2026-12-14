package com.zobaer53.zedmovies.domain.model.update

/**
 * NoFlix's releases on github.com. The update checker reads them without GitHub's API, whose
 * unauthenticated limit (60 requests per hour) is shared by everyone behind one IP address. It
 * relies on what the release workflow publishes: the tag is the version, the APK is [APK_NAME].
 */
object ReleaseLinks {
    private const val REPOSITORY_PATH = "zobaer53/NoFlix"
    private const val RELEASES = "https://github.com/$REPOSITORY_PATH/releases"
    const val APK_NAME = "NoFlix.apk"

    /** Redirects to the newest release's page, `…/releases/tag/<tag>`. */
    const val LATEST = "$RELEASES/latest"

    private val ReleasePage = Regex(
        """https://github\.com/$REPOSITORY_PATH/releases(/latest|/tag/[^/?#]+)?/?([?#].*)?""",
        RegexOption.IGNORE_CASE
    )
    private val ApkDownload = Regex(
        """https://github\.com/$REPOSITORY_PATH/releases/download/([^/?#]+)/NoFlix\.apk""",
        RegexOption.IGNORE_CASE
    )

    /** The release tagged [tag], or null when the tag isn't a version this app can compare. */
    fun release(tag: String): AppRelease? {
        val version = AppVersion.parse(tag) ?: return null
        return AppRelease(version, tag, "$RELEASES/download/$tag/$APK_NAME", assetSize = 0)
    }

    /** Whether [url] is one of NoFlix's release pages, the only pages the app shows of GitHub. */
    fun isReleasePage(url: String): Boolean = ReleasePage.matches(url)

    /** The release whose APK [url] downloads, or null for any other URL. */
    fun releaseForApkUrl(url: String): AppRelease? =
        ApkDownload.matchEntire(url)?.let { release(it.groupValues[1]) }
}
