package com.zobaer53.zedmovies.data.download

import com.zobaer53.zedmovies.data.network.model.download.NetworkDownloadLink
import com.zobaer53.zedmovies.data.network.model.download.NetworkDownloadLinks
import com.zobaer53.zedmovies.domain.model.download.DownloadOption
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

private val LinksJson = Json {
    ignoreUnknownKeys = true
    // The quality arrives as a number or a string.
    isLenient = true
}

internal fun parseDownloadLinks(body: String): List<NetworkDownloadLink> =
    LinksJson.decodeFromString<NetworkDownloadLinks>(body).links

/**
 * The link as the UI and DownloadManager may see it, or null when it has no usable URL. [siteName]
 * (Server 2's name, "" when not configured) is stripped from the text before anything is read
 * from it.
 */
internal fun NetworkDownloadLink.asDownloadOption(siteName: String): DownloadOption? {
    // Spaces, brackets and the like are percent-encoded, for OkHttp and DownloadManager alike.
    val encodedUrl = url?.trim()?.toHttpUrlOrNull()?.toUri()?.toString() ?: return null
    val text = stripSiteName(listOfNotNull(name, filename).joinToString(" "), siteName)
    val size = SizeRegex.find(stripSiteName(size.orEmpty(), siteName))
    return DownloadOption(
        url = encodedUrl,
        quality = parseQuality(quality),
        size = size?.let { "${it.groupValues[1]} ${it.groupValues[2].uppercase()}" }.orEmpty(),
        sizeBytes = size?.let { sizeInBytes(it.groupValues[1], it.groupValues[2]) },
        tags = parseTags(text),
        extension = parseExtension(filename, encodedUrl)
    )
}

internal fun stripSiteName(text: String, siteName: String): String =
    if (siteName.isEmpty()) text else text.replace(siteName, "", ignoreCase = true)

internal fun parseQuality(quality: String?): Int {
    val value = quality?.trim()?.lowercase() ?: return 0
    if (value == "4k") return 2160
    return value.removeSuffix("p").toIntOrNull()?.takeIf { it > 0 } ?: 0
}

internal fun parseTags(text: String): List<String> =
    Tags.filter { (_, regex) -> regex.containsMatchIn(text) }.map { it.first }

internal fun parseExtension(filename: String?, url: String): String {
    val urlPath = url.substringBefore('?').substringBefore('#')
    return sequenceOf(filename.orEmpty(), urlPath)
        .map { it.substringAfterLast('.', "").lowercase() }
        .firstOrNull { it in VideoExtensions }
        ?: DefaultExtension
}

/** Best quality first, then the smallest file; unknown sizes last. */
internal fun List<DownloadOption>.sortedForDisplay(): List<DownloadOption> =
    sortedWith(
        compareByDescending<DownloadOption> { it.quality }
            .thenBy { it.sizeBytes ?: Long.MAX_VALUE }
    )

private fun sizeInBytes(number: String, unit: String): Long? {
    val value = number.toDoubleOrNull() ?: return null
    val power = "KMGT".indexOf(unit.first().uppercaseChar()) + 1
    return (value * Math.pow(1024.0, power.toDouble())).toLong()
}

private val SizeRegex = Regex("""(\d+(?:\.\d+)?)\s*([KMGT]B)\b""", RegexOption.IGNORE_CASE)

// Not \b: release names separate words with dots and underscores ("DV_HDR", "Blu-ray.x265").
private fun tag(pattern: String) =
    Regex("""(?<![A-Za-z0-9])(?:$pattern)(?![A-Za-z])""", RegexOption.IGNORE_CASE)

private val Tags = listOf(
    "HDR" to tag("HDR(?:10)?\\+?"),
    "DV" to tag("DV|DoVi|Dolby[ ._-]?Vision"),
    "HEVC" to tag("HEVC|[xh][ ._]?265"),
    "AVC" to tag("AVC|[xh][ ._]?264"),
    "10bit" to tag("10[ ._-]?bit"),
    "REMUX" to tag("REMUX"),
    "WEB-DL" to tag("WEB[ ._-]?DL"),
    "BluRay" to tag("Blu[ ._-]?Ray"),
    "Atmos" to tag("Atmos"),
    "DTS" to tag("DTS(?:[ ._-]?(?:HDMA|HD|X))?"),
    "DD+" to tag("DDP(?:[ ._]?\\d)?|DD\\+|E[ ._-]?AC[ ._-]?3")
)

private val VideoExtensions = setOf("mkv", "mp4", "m4v", "avi", "mov", "webm", "ts")
private const val DefaultExtension = "mkv"
