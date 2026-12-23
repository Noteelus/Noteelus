package com.melanoxy.noteelus.core.notee

import com.melanoxy.noteelus.core.common.normalizeHexColor
import com.melanoxy.noteelus.core.designsystem.theme.toNoteeColorCode
import kotlin.math.roundToInt

// The settings of a graph, at the end of its fence line, read as the attributes of a directive:
// ```graph-bar Dépenses {height=200 colors=blue,gold}. Its kind is its fence word and its title the
// text between them. The settings panel of the pane rewrites one of these and nothing else: the
// other settings of the braces, those of a newer version included, stay as typed

// How high a graph is drawn, in dp, when its fence says nothing or something that is no number
const val NOTEE_GRAPH_HEIGHT = 300

// A height outside these is drawn at the nearest one: a graph stays readable and fits a phone
val NOTEE_GRAPH_HEIGHTS = 120..600

// The colours a series can be given by name, in the order the series take them when the fence names
// none: the first four are the colours graphs always had
val NOTEE_GRAPH_COLORS = listOf("orange", "blue", "gold", "green", "violet", "pink", "teal", "red")

fun isValidNoteeGraphColor(token: String): Boolean =
    token in NOTEE_GRAPH_COLORS || normalizeHexColor(token) != null

// The kinds of graph, as their fence words write them: graph alone is a line graph
val NOTEE_GRAPH_KINDS = listOf("line", "bar", "pie")

data class NoteeGraphSettings(
    val height: Int = NOTEE_GRAPH_HEIGHT,
    // The colour of each series by its rank, a slice for a pie: a name of NOTEE_GRAPH_COLORS, or null
    // where the fence names none, or a name this app does not know. Shorter than the series when
    // the last ones have the colours of their rank
    val colors: List<String?> = emptyList(),
)

// The settings of a graph from what follows its fence word
fun readNoteeGraphSettings(fenceTitle: String): NoteeGraphSettings {
    val attributes = settingsOf(fenceTitle) ?: return NoteeGraphSettings()
    val height = attributes.valueOf("height")?.text?.toDoubleOrNull()?.takeIf { it.isFinite() }
        ?.roundToInt()?.coerceIn(NOTEE_GRAPH_HEIGHTS) ?: NOTEE_GRAPH_HEIGHT
    val colors = attributes.valueOf("colors")?.let { noteeListItems(it.typed) }.orEmpty()
        .map { name -> name.trimNoteeSpaces().lowercase().takeIf(::isValidNoteeGraphColor) }
    return NoteeGraphSettings(height, colors)
}

// The name of the colour a series of this rank has when the fence names none
fun noteeGraphDefaultColorName(rank: Int): String = NOTEE_GRAPH_COLORS[rank % NOTEE_GRAPH_COLORS.size]

// ---- WHAT THE PANEL WRITES ----
// Each gives the changes of the fence line, the first line of fenceBlock, in its offsets, or null to
// write nothing: a line that is no graph fence, a change that would make it read otherwise, or one
// that changes nothing

// The fence word of this kind: graph-line, graph-bar or graph-pie. graph alone stays as it is for a
// line graph
fun noteeGraphKindWrite(fenceBlock: String, kind: String): List<NoteeEdit>? {
    val fence = fenceLineOf(fenceBlock) ?: return null
    if (kind !in NOTEE_GRAPH_KINDS || noteeGraphKindOf(fence.word.lowercase()) == kind) return null
    return listOf(NoteeEdit(fence.wordStart, fence.wordEnd, "graph-$kind")).checked(fence) { it.kind == kind && it.title == fence.title }
}

// The title, as typed on one line: a line break is a space, and a backtick, which would make the
// line no fence at all (4.2), is refused, as is a title that would read as settings
fun noteeGraphTitleWrite(fenceBlock: String, typed: String): List<NoteeEdit>? {
    val fence = fenceLineOf(fenceBlock) ?: return null
    val title = typed.replace("\r\n", " ").replace('\r', ' ').replace('\n', ' ').trimNoteeSpaces()
    if ('`' in title || title == fence.title) return null
    val edit = NoteeEdit(fence.wordEnd, fence.titleEnd, if (title.isEmpty()) "" else " $title")
    return listOf(edit).checked(fence) { it.title == title && it.kind == fence.kind && it.settings == fence.settings }
}

// The height, a whole number of dp within NOTEE_GRAPH_HEIGHTS
fun noteeGraphHeightWrite(fenceBlock: String, height: Int): List<NoteeEdit>? {
    val fence = fenceLineOf(fenceBlock) ?: return null
    if (height !in NOTEE_GRAPH_HEIGHTS) return null
    return settingWrite(fence, "height", height.toString()) { it.height == height }
}

// The colour of the series of this rank: the series before it that the fence names no colour for
// get the name of the one they have, so that they keep it
fun noteeGraphColorWrite(fenceBlock: String, rank: Int, color: String): List<NoteeEdit>? {
    val fence = fenceLineOf(fenceBlock) ?: return null
    val normalized = if (color in NOTEE_GRAPH_COLORS) color else toNoteeColorCode(color) ?: return null
    if (rank < 0) return null
    // The names as typed, those this app does not know included: only the one of this rank changes
    val typed = fence.attributes?.valueOf("colors")?.let { noteeListItems(it.typed) }.orEmpty().toMutableList()
    while (typed.size <= rank) typed += noteeGraphDefaultColorName(typed.size)
    typed[rank] = normalized
    if (typed.any { name -> name.isEmpty() || name.any { it.isNoteeSpace() || it in "\"“”«»{}`," } }) return null
    return settingWrite(fence, "colors", typed.joinToString(",")) { it.colors.getOrNull(rank) == normalized }
}

// Writes value over the one of the setting of this name, or adds the setting at the end of the
// braces, or adds the braces at the end of the line
private fun settingWrite(fence: FenceLine, name: String, value: String, isRead: (NoteeGraphSettings) -> Boolean): List<NoteeEdit>? {
    val open = fence.settingsOpen
    val current = fence.attributes?.valueOf(name)
    val edit = when {
        current != null -> NoteeEdit(current.start, current.end, value)
        open != null -> {
            val close = fence.contentEnd - 1
            val isRightAfterAnother = fence.line[close - 1] != '{' && !fence.line[close - 1].isNoteeSpace()
            NoteeEdit(close, close, (if (isRightAfterAnother) " " else "") + "$name=$value")
        }
        else -> NoteeEdit(fence.contentEnd, fence.contentEnd, " {$name=$value}")
    }
    if (current?.typed == value) return null
    return listOf(edit).checked(fence) { isRead(it.settings) && it.kind == fence.kind && it.title == fence.title }
}

// The edits, when the line they give reads as wanted
private fun List<NoteeEdit>.checked(fence: FenceLine, isRead: (FenceLine) -> Boolean): List<NoteeEdit>? {
    val line = asReversed().fold(fence.line) { text, edit -> text.replaceRange(edit.start, edit.end, edit.text) }
    return takeIf { fenceLineOf(line)?.let(isRead) == true }
}

// The parts of the fence line of a graph, in its offsets
private class FenceLine(
    val line: String,
    val wordStart: Int,
    val wordEnd: Int,
    // Where the title ends: before the spaces and the braces of its settings, or at wordEnd when it
    // has none
    val titleEnd: Int,
    // Where the line ends but for its spaces
    val contentEnd: Int,
    // The { of the settings, null when the line has none
    val settingsOpen: Int?,
    val attributes: List<NoteeAttribute>?,
) {
    val word get() = line.substring(wordStart, wordEnd)
    val kind get() = noteeGraphKindOf(word.lowercase())
    val title get() = noteeGraphTitleOf(line.substring(wordEnd, contentEnd).trimNoteeSpaces())
    val settings get() = readNoteeGraphSettings(line.substring(wordEnd, contentEnd).trimNoteeSpaces())
}

// The fence line of a graph, the first line of block: three backticks or more, a graph word, its
// title and settings. null for any other line
private fun fenceLineOf(block: String): FenceLine? {
    var lineEnd = 0
    while (!isNoteeLineEnd(block, lineEnd)) lineEnd++
    val line = block.substring(0, lineEnd)
    var wordStart = 0
    while (wordStart < line.length && line[wordStart] == '`') wordStart++
    if (wordStart < 3 || '`' in line.substring(wordStart)) return null
    while (wordStart < line.length && line[wordStart].isNoteeSpace()) wordStart++
    var wordEnd = wordStart
    while (wordEnd < line.length && !line[wordEnd].isNoteeSpace()) wordEnd++
    if (noteeGraphKindOf(line.substring(wordStart, wordEnd).lowercase()) == null) return null
    var contentEnd = line.length
    while (contentEnd > wordEnd && line[contentEnd - 1].isNoteeSpace()) contentEnd--

    // The settings are the last {…} of the line when they read as attributes, as the title is read
    val open = line.lastIndexOf('{', contentEnd - 1).takeIf { it > wordEnd && isNoteeAttributes(line, it, contentEnd) }
    var titleEnd = open ?: contentEnd
    while (titleEnd > wordEnd && line[titleEnd - 1].isNoteeSpace()) titleEnd--
    val attributes = open?.let { readNoteeAttributes(line, it, contentEnd) }
    return FenceLine(line, wordStart, wordEnd, titleEnd, contentEnd, open, attributes)
}

// The settings of the text after a fence word, when it ends with braces that read as attributes
private fun settingsOf(fenceTitle: String): List<NoteeAttribute>? {
    val open = fenceTitle.lastIndexOf('{')
    if (open < 0 || !isNoteeAttributes(fenceTitle, open, fenceTitle.length)) return null
    return readNoteeAttributes(fenceTitle, open, fenceTitle.length)
}

// The value of the first setting of this name that has one, in any case
private fun List<NoteeAttribute>.valueOf(name: String): NoteeValue? =
    firstOrNull { it.value != null && it.name.equals(name, ignoreCase = true) }?.value
