package com.melanoxy.noteelus.notee

// One ![légende](nom.ext) of a line: the alt text without its escapes, the destination as typed, and
// the {attributes} that follow it as typed, null when none do. v1 keeps them and ignores them
data class NoteeEmbed(
    val alt: String,
    val dest: String,
    val attributes: String?,
)

// The embeds of a line made only of embeds and spaces, in order, or null when the line holds anything
// else. A {…} after an embed that does not read as attributes is text, so it makes the line text.
// Plain loops: a line of any length is read in a time that grows with its length
fun readNoteeEmbeds(line: String): List<NoteeEmbed>? {
    val embeds = mutableListOf<NoteeEmbed>()
    var at = 0
    while (true) {
        while (at < line.length && line[at].isNoteeSpace()) at++
        if (at == line.length) break
        val (embed, end) = readNoteeEmbed(line, at) ?: return null
        embeds += embed
        at = end
    }
    return embeds.takeIf { it.isNotEmpty() }
}

// The embed that starts at start and where it ends, or null when none starts there
private fun readNoteeEmbed(line: String, start: Int): Pair<NoteeEmbed, Int>? {
    if (!line.startsWith("![", start)) return null

    // The alt text, up to the first ] that no \ escapes
    val alt = StringBuilder()
    var at = start + 2
    while (at < line.length && line[at] != ']') {
        if (line[at] == '\\' && at + 1 < line.length && line[at + 1] in ASCII_PUNCTUATION) at++
        alt.append(line[at])
        at++
    }
    if (line.getOrNull(at + 1) != '(' || at >= line.length) return null

    // The destination: no space, and its parentheses balance
    val destStart = at + 2
    var depth = 0
    at = destStart
    while (at < line.length && !(line[at] == ')' && depth == 0)) {
        if (line[at].isNoteeSpace()) return null
        if (line[at] == '(') depth++
        if (line[at] == ')') depth--
        at++
    }
    if (at >= line.length || at == destStart) return null
    val dest = line.substring(destStart, at)
    at++

    if (line.getOrNull(at) != '{') return NoteeEmbed(alt.toString(), dest, null) to at
    val close = attributesCloser(line, at) ?: return null
    return NoteeEmbed(alt.toString(), dest, line.substring(at, close + 1)) to close + 1
}

// Where the } that closes the attributes opened at open is, a } inside a string closing nothing. null
// when they never close or do not read as attributes
private fun attributesCloser(line: String, open: Int): Int? {
    var at = open + 1
    while (at < line.length && line[at] != '}') {
        at = if (line[at] in NOTEE_OPENING_QUOTES) readNoteeString(line, at)?.second ?: return null else at + 1
    }
    return at.takeIf { it < line.length && isNoteeAttributes(line, open, it + 1) }
}
