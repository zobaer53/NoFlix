package com.zobaer53.zedmovies.crash

/**
 * Removes web addresses from crash logs before they are saved, so none of them (above all the
 * player's own servers) ends up in an e-mail. [origins] are the app's servers: their hosts and
 * subdomains are removed even without a scheme. [siteNames] are the first labels of the streaming
 * sites' hosts: they are also removed under any other TLD (mirrors) and on their own.
 *
 * It runs in the uncaught exception handler, so every pattern has to stay linear in the length of
 * the text: no unbounded scan that can restart inside the same token, and no repeated groups
 * (they recurse).
 */
internal class CrashRedactor(origins: List<String>, siteNames: List<String>) {
    private val hosts = origins
        .map { it.substringAfter("://").substringBefore('/').substringBefore(':') }
        .filter { it.isNotBlank() }

    private val names = siteNames.filter { it.isNotBlank() }

    private val patterns: List<Regex> = listOf(
        Regex("""\b[a-z][a-z0-9+.-]{0,30}://[^\s"'<>)\]\u0000-\u001f]+""", RegexOption.IGNORE_CASE),
        // Host names Java and OkHttp put in network errors.
        Regex(
            """(?<=unable to resolve host |failed to connect to |hostname )"?[a-z0-9_.\-/:\[\]]*[a-z0-9\]]"?""",
            RegexOption.IGNORE_CASE
        ),
        // IPv4 with a port, or as InetAddress prints it ("/1.2.3.4"). A bare a.b.c.d is left
        // alone: library versions look the same.
        Regex("""(?<![\w.])(?:\d{1,3}\.){3}\d{1,3}:\d{1,5}\b"""),
        Regex("""(?<=/)(?:\d{1,3}\.){3}\d{1,3}\b"""),
        Regex("""\[[0-9a-f]*:[0-9a-f:.%]+\](?::\d{1,5})?""", RegexOption.IGNORE_CASE),
        // host.tld:port, but not the "(File.kt:12)" of a stack frame.
        Regex(
            """(?<![\w.(\-$/])[a-z0-9-][a-z0-9.\-]*\.(?!(?:kt|java|cpp|cc|c|h|so):)[a-z]{2,}:\d{2,5}\b""",
            RegexOption.IGNORE_CASE
        )
    )

    fun redact(text: String): String {
        val redacted = patterns.fold(text) { result, pattern -> pattern.replace(result, Placeholder) }
        // Whole tokens only, so a name inside an identifier is left alone.
        return Token.replace(redacted) { match ->
            val token = match.value.trimEnd('.')
            val call = redacted.getOrNull(match.range.last + 1) == '('
            if (isHost(token) || (!call && isSiteName(token))) {
                Placeholder + match.value.substring(token.length)
            } else {
                match.value
            }
        }
    }

    private fun isHost(token: String) = hosts.any {
        token.equals(it, ignoreCase = true) || token.endsWith(".$it", ignoreCase = true)
    }

    /** The name on its own, or as a host: `[subdomains.]name.tld`. */
    private fun isSiteName(token: String): Boolean {
        if (names.isEmpty() || '_' in token || '$' in token) return false
        val labels = token.split('.')
        if (labels.size == 1) return isName(labels[0])
        // Class and member names are mixed case and longer; source files aren't hosts.
        val tld = labels.last()
        if (!Tld.matches(tld) || tld.lowercase() in SourceExtensions) return false
        val beforeTld = labels[labels.size - 2]
        return isName(beforeTld) ||
            (beforeTld.lowercase() in SecondLevelDomains && labels.size > 2 &&
                isName(labels[labels.size - 3]))
    }

    private fun isName(label: String) = names.any { label.equals(it, ignoreCase = true) }

    private companion object {
        const val Placeholder = "<url>"
        val Token = Regex("""[A-Za-z0-9_$.\-]+""")
        val Tld = Regex("""[a-z]{2,24}|[A-Z]{2,24}""")
        val SourceExtensions = setOf("kt", "java")
        val SecondLevelDomains = setOf("co", "com", "net", "org")
    }
}
