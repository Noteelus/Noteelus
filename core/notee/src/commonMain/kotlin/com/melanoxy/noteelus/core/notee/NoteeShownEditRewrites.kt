package com.melanoxy.noteelus.core.notee

// Rewrites of the source around the caret when the naive edit would break a construct: a literal
// → for a converted -> that loses its surrounding space, ${name} for a $name that would swallow
// what follows, and a longer backtick fence when a backtick is typed strictly inside inline code.

// Class 2: a surviving converted arrow -> touching the edited range stops converting to → when a
// neighbour space goes or a non-space arrives; rewrite only the touching arrow(s) as literal →
internal fun arrowLiteralCandidateSources(
    source: String,
    shownLength: Int,
    map: NoteeShownMap,
    from: Int,
    to: Int,
): List<String> {
    fun arrowRangeAt(index: Int): Pair<Int, Int>? {
        if (index !in 0 until shownLength || !map.isAtomic(index)) return null
        val start = map.sourceStart(index)
        val end = map.sourceEnd(index)
        return if (end - start == 2 && source.startsWith("->", start)) start to end else null
    }

    val before = arrowRangeAt(from - 1)
    val after = arrowRangeAt(to)
    val subsets = when {
        before != null && after != null -> listOf(listOf(before), listOf(after), listOf(before, after))
        before != null -> listOf(listOf(before))
        after != null -> listOf(listOf(after))
        else -> return emptyList()
    }
    return subsets.map { ranges ->
        var rewritten = source
        for (range in ranges.sortedByDescending { it.first }) {
            rewritten = rewritten.replaceRange(range.first, range.second, "→")
        }
        rewritten
    }
}

// Class 3: a surviving unbraced $name right before the edited range (or separated only by an
// incomplete suffix . or [0..9 that the edit will continue) would swallow what follows; rewrite
// that $name as ${name} after building each candidate, because bracing before can change how later
// marks open
internal fun valueBracedSite(
    source: String,
    deleted: BooleanArray,
    start: Int,
): NoteeValueSite? {
    val sites = findNoteeValues(source)
    if (sites.isEmpty()) return null
    return sites.lastOrNull { site ->
        !site.isBraced &&
            site.end <= start &&
            (site.start until site.end).none { deleted[it] } &&
            (site.end until start).all { deleted[it] || source[it] == '.' || source[it] == '[' || source[it] in '0'..'9' }
    }
}

internal fun String.withBracedValue(original: String, site: NoteeValueSite): String? {
    if (site.end > length || !regionMatches(site.start, original, site.start, site.end - site.start)) return null
    return replaceRange(site.start, site.end, "\${${site.source}}")
}

// Class 4: typing a backtick strictly inside inline code closes the original fence early, so rewrite
// that code span with the shortest fence that no run in the new content equals
internal fun inlineCodeBacktickRewriteEdit(
    source: String,
    shown: String,
    map: NoteeShownMap,
    from: Int,
    to: Int,
    typed: String,
    acceptCandidate: (changed: String, from: Int, to: Int, replacement: String) -> NoteeSourceEdit?,
): NoteeSourceEdit? {
    if ('`' !in typed || typed.any { it == '\n' || it == '\r' }) return null
    for (style in map.styles) {
        val openFrom = style[0]
        val openTo = style[1]
        val closeFrom = style[2]
        val closeTo = style[3]
        if (source.getOrNull(openFrom) != '`' || closeFrom <= openTo) continue
        val shownStart = (0 until shown.length).firstOrNull { !map.isAtomic(it) && map.sourceStart(it) == openTo } ?: continue
        val shownEnd = shownStart + (closeFrom - openTo)
        if (from <= shownStart || to >= shownEnd) continue

        val content = shown.substring(shownStart, from) + typed + shown.substring(to, shownEnd)
        val runs = backtickRunLengths(content)
        val padded = needsCodeFenceSpaces(content)
        var fenceLen = 1
        var attempts = 0
        while (attempts < 8) {
            if (fenceLen !in runs) {
                attempts++
                val fence = "`".repeat(fenceLen)
                val replacement = if (padded) "$fence $content $fence" else "$fence$content$fence"
                val changed = source.substring(0, openFrom) + replacement + source.substring(closeTo)
                acceptCandidate(changed, openFrom, closeTo, replacement)?.let { return it }
            }
            fenceLen++
        }
        return null
    }
    return null
}

private fun backtickRunLengths(text: String): Set<Int> {
    val runs = HashSet<Int>()
    var index = 0
    while (index < text.length) {
        if (text[index] != '`') {
            index++
            continue
        }
        val start = index
        while (index < text.length && text[index] == '`') index++
        runs += index - start
    }
    return runs
}

private fun needsCodeFenceSpaces(content: String): Boolean =
    content.startsWith('`') ||
        content.endsWith('`') ||
        content.length >= 2 && content.startsWith(' ') && content.endsWith(' ') && content.any { it != ' ' }
