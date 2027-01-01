package com.zobaer53.zedmovies.crash

/**
 * Removes web addresses from crash logs before they are saved, so none of them (above all the
 * player's own servers) ends up in an e-mail. [origins] are the app's servers: their hosts are
 * removed even without a scheme, as in "Unable to resolve host".
 */
internal class CrashRedactor(origins: List<String>) {
    private val hosts = origins.mapNotNull { it.substringAfter("://").substringBefore('/').ifBlank { null } }

    // The distinctive labels of each host, to catch its mirrors and subdomains too.
    private val names = hosts
        .flatMap { it.substringBefore(':').split('.').dropLast(1) }
        .filter { it.length >= MinNameLength && it.lowercase() !in GenericLabels }
        .distinct()

    private val patterns: List<Regex> = buildList {
        add(Regex("""\b[a-z][a-z0-9+.-]*://[^\s"'<>)\]\u0000-\u001f]+""", RegexOption.IGNORE_CASE))
        // Host names Java and OkHttp put in network errors.
        add(
            Regex(
                """(?<=unable to resolve host |failed to connect to |hostname )"?[a-z0-9_.\-/:\[\]]*[a-z0-9\]]"?""",
                RegexOption.IGNORE_CASE
            )
        )
        // IPv4 with a port, or as InetAddress prints it ("/1.2.3.4"). A bare a.b.c.d is left
        // alone: library versions look the same.
        add(Regex("""(?<![\w.])(?:\d{1,3}\.){3}\d{1,3}:\d{1,5}\b"""))
        add(Regex("""(?<=/)(?:\d{1,3}\.){3}\d{1,3}\b"""))
        add(Regex("""\[[0-9a-f]*:[0-9a-f:.%]+\](?::\d{1,5})?""", RegexOption.IGNORE_CASE))
        // host.tld:port, but not the "(File.kt:12)" of a stack frame.
        add(
            Regex(
                """(?<![\w.(\-$/])(?:[a-z0-9-]+\.)+(?!(?:kt|java|cpp|cc|c|h|so):)[a-z]{2,}:\d{2,5}\b""",
                RegexOption.IGNORE_CASE
            )
        )
        (hosts + names).forEach { word ->
            add(Regex("""[a-z0-9.\-]*${Regex.escape(word)}[a-z0-9.\-]*""", RegexOption.IGNORE_CASE))
        }
    }

    fun redact(text: String): String =
        patterns.fold(text) { result, pattern -> pattern.replace(result, Placeholder) }

    /**
     * The same for binary data (a native tombstone): each match is overwritten in place, so the
     * length prefixes of its protobuf stay valid.
     */
    fun redact(bytes: ByteArray): ByteArray = patterns
        .fold(String(bytes, Charsets.ISO_8859_1)) { result, pattern ->
            pattern.replace(result) { "x".repeat(it.value.length) }
        }
        .toByteArray(Charsets.ISO_8859_1)

    private companion object {
        const val Placeholder = "<url>"
        const val MinNameLength = 4
        val GenericLabels = setOf("download", "downloads", "stream", "video", "player", "media")
    }
}
