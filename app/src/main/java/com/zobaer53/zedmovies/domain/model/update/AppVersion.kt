package com.zobaer53.zedmovies.domain.model.update

/**
 * A release version, `major.minor.patch`. Releases are tagged `3.0.8` on GitHub (sometimes with
 * a leading `v`); [parse] accepts both and rejects anything else, so a malformed tag can never
 * be mistaken for a newer release.
 */
data class AppVersion(
    val major: Int,
    val minor: Int,
    val patch: Int
) : Comparable<AppVersion> {

    override fun compareTo(other: AppVersion): Int = when {
        major != other.major -> major.compareTo(other.major)
        minor != other.minor -> minor.compareTo(other.minor)
        else -> patch.compareTo(other.patch)
    }

    override fun toString(): String = "$major.$minor.$patch"

    companion object {
        // The app's own versionName and the release tags are plain X.Y.Z; anything else (a
        // branch name, "nightly", a pre-release suffix) isn't a comparable app version.
        private val VersionPattern = Regex("""^[vV]?(\d{1,6})\.(\d{1,6})\.(\d{1,6})$""")

        fun parse(version: String?): AppVersion? {
            val match = VersionPattern.matchEntire(version?.trim() ?: return null) ?: return null
            val (major, minor, patch) = match.destructured
            return AppVersion(major.toInt(), minor.toInt(), patch.toInt())
        }
    }
}
