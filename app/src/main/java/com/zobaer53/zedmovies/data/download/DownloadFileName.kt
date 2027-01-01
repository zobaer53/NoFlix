package com.zobaer53.zedmovies.data.download

/** `Title (Year).ext`, with anything a file system refuses taken out. */
fun movieFileName(title: String, year: String, extension: String): String {
    val suffix = if (year.isBlank()) "" else " ($year)"
    return sanitizeFileName(title, suffix, extension)
}

/** `Show S01E02.ext`. */
fun episodeFileName(show: String, season: Int, episode: Int, extension: String): String {
    val suffix = " S${season.twoDigits()}E${episode.twoDigits()}"
    return sanitizeFileName(show, suffix, extension)
}

private fun Int.twoDigits() = toString().padStart(2, '0')

private fun sanitizeFileName(title: String, suffix: String, extension: String): String {
    val cleaned = title
        .replace(ForbiddenCharacters, " ")
        .replace(Whitespace, " ")
        // A leading dot would hide the file.
        .trim(' ', '.')
        .ifEmpty { "NoFlix" }
    // Cut by bytes (file systems allow 255), never through a character.
    val shortened = StringBuilder()
    var bytes = 0
    var index = 0
    while (index < cleaned.length) {
        val codePoint = cleaned.codePointAt(index)
        val character = String(Character.toChars(codePoint))
        bytes += character.toByteArray().size
        if (bytes > MaxTitleBytes) break
        shortened.append(character)
        index += Character.charCount(codePoint)
    }
    return "${shortened.toString().trimEnd(' ', '.')}$suffix.$extension"
}

// Control characters and everything FAT or Android's shared storage rejects.
private val ForbiddenCharacters = Regex("""[\\/:*?"<>|\p{Cntrl}]""")
private val Whitespace = Regex("""\s+""")
private const val MaxTitleBytes = 180
