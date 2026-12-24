package com.melanoxy.noteelus.core.notee

import androidx.compose.ui.text.TextRange
import com.melanoxy.noteelus.core.notee.format.TextAndSelection
import com.melanoxy.noteelus.core.notee.format.insertNoteLink
import com.melanoxy.noteelus.core.common.FileType

// What the raw editor offers to type at its caret, while a formula or a construct of Notee 1 is
// typed. Only the caret's line is read on each key: the lines above are read only when that line
// already looks like a trigger, so typing prose costs nothing more

// What the caret completes
enum class NoteeSuggestionPlace {
    Formula, // after = in a cell, or inside ${…}
    Value, // after $ in a text
    GraphAxis, // after x: or y: in a graph
    Directive, // after :: at the start of a line
    Container, // after ::: at the start of a line
    Fence, // after the ``` of an opener
    Colour, // after : in a text
    Callout, // after > [!
    Keys, // inside the {…} of a construct
    NoteLink, // in the label of a ::note[ being typed at the start of a line: the notes it can link
    MapPlace, // after "- " inside a ```map block: offline city/country search
    MapKey, // at the start of an indented line inside a ```map block: date:, mode:, coords:, pays:
    MapTransport, // after "mode: " inside a ```map block: flight, land, boat, walk, auto
}

// The construct whose {…} the caret is in
enum class NoteeConstruct { Picture, Video, Field, Section, Map, Board }

// Where the caret is in a trigger: what a choice replaces, from `from` to the caret, and what was
// typed of it. start is where the trigger itself is, the = or the line: Esc closes the list there
// until the caret leaves it
class NoteeSuggestionTrigger internal constructor(
    val place: NoteeSuggestionPlace,
    val start: Int,
    val from: Int,
    val caret: Int,
    val typed: String,
    internal val path: String? = null, // courses in courses.to: what the name typed is one level down of
    val construct: NoteeConstruct? = null,
    internal val rowColumns: List<String> = emptyList(), // in a cell: the columns of its table
    internal val keysWritten: Set<String> = emptySet(), // in {…}: the keys already there
    internal val hasAField: Boolean = false, // in the {…} of a ::var: its name=value is written
    internal val takesCoords: Boolean = false, // on the name of a stop of a map: its coordinates can go under it
) {
    // Whether the choices are names of the note, which take a read of the whole note
    val needsNames: Boolean
        get() = place == NoteeSuggestionPlace.Formula || place == NoteeSuggestionPlace.Value || place == NoteeSuggestionPlace.GraphAxis
}

// What a choice is, for its icon and its hint
enum class NoteeSuggestionKind {
    Function, Column, Field, Table, Api, ApiKey, Link, LinkedName,
    Directive, NoteLink, Section, Graph, Map, Board, ApiFence, Language,
    Colour, Highlight, Underline, Callout, Key,
    MapPlace, MapKey, MapTransport,
    LinkedNote, // a note of this device, for the ::note[ being typed
}

// A note a ::note line typed by hand can link to: its title, its uuid, and where it is, « Conteneur
// / Dossier », to tell two notes of one title apart
data class NoteeLinkedNote(
    val title: String,
    val uuid: String,
    val where: String,
    val icon: String? = null,
)

// One choice: what the list shows, what it writes in place of what was typed, and where the caret
// goes in what it writes. A note to link writes its whole line instead
data class NoteeSuggestion(
    val label: String,
    val insert: String,
    val caretInInsert: Int = insert.length,
    val kind: NoteeSuggestionKind,
    val function: NoteeFunction? = null,
    val note: NoteeLinkedNote? = null,
)

class NoteeSuggestions(val trigger: NoteeSuggestionTrigger, val choices: List<NoteeSuggestion>) {

    // The text once this choice is taken, and its caret. Null when the text is no longer the one the
    // list was made for: a choice never writes over what it did not see
    fun taken(choice: NoteeSuggestion, text: String, selectionStart: Int, selectionEnd: Int): Pair<String, Int>? {
        val (from, caret) = trigger.from to trigger.caret
        if (selectionStart != caret || selectionEnd != caret || caret > text.length) return null
        if (!text.regionMatches(from, trigger.typed, 0, trigger.typed.length) || from + trigger.typed.length != caret) return null
        choice.note?.let { note -> return noteLinkTaken(note, text) }
        return text.substring(0, from) + choice.insert + text.substring(caret) to from + choice.caretInInsert
    }

    // The whole line being typed, ::note[ and what follows it, replaced by the line « Lier une note »
    // writes for that note: its name made unique in the note, a blank line around it (principle 8)
    private fun noteLinkTaken(note: NoteeLinkedNote, text: String): Pair<String, Int> {
        val lineStart = trigger.start
        var lineEnd = text.indexOf('\n', trigger.caret).let { if (it < 0) text.length else it }
        if (lineEnd > lineStart && text[lineEnd - 1] == '\r') lineEnd--
        val without = text.removeRange(lineStart, lineEnd)
        val values = noteeValuesOf(parseNoteeBlocks(without))
        val written = TextAndSelection(without, TextRange(lineStart)).insertNoteLink(note.title, note.uuid, values::defines)
        return written.text to written.selection.start
    }
}

// The notes a ::note[ being typed can link to, as given (those whose title holds what is typed, in
// the explorer's order), the first lit. An empty list says that none matches
fun noteeNoteLinkSuggestionsOf(trigger: NoteeSuggestionTrigger, notes: List<NoteeLinkedNote>, untitled: String): NoteeSuggestions =
    NoteeSuggestions(trigger, notes.map { NoteeSuggestion(it.title.ifEmpty { untitled }, insert = "", kind = NoteeSuggestionKind.LinkedNote, note = it) })

// ---- THE TRIGGER AT THE CARET ----

private fun Char.isNameChar() = isLetterOrDigit() || this == '_'

// The trigger the caret is in, or null in prose or anywhere nothing is to be chosen
fun noteeSuggestionTriggerAt(text: String, caret: Int): NoteeSuggestionTrigger? {
    if (caret <= 0 || caret > text.length) return null
    // In the middle of a word, a choice would leave half of it behind
    if (caret < text.length && text[caret].isNameChar()) return null
    val lineStart = text.lastIndexOf('\n', caret - 1) + 1
    val line = text.substring(lineStart, caret)
    if (line.isEmpty()) return null
    val fence = Fences(text, lineStart)

    noteLinkTrigger(text, line, lineStart, caret, fence)?.let { return it }
    lineStartTrigger(line, lineStart, caret, fence)?.let { return it }

    // ${…} computes in a text and in an api's request, never in the code of another language
    val formulaStart = line.lastIndexOf("\${")
    if (formulaStart >= 0 && line.indexOf('}', formulaStart) < 0 && !isEscaped(line, formulaStart)) {
        val kind = fence.kind
        if (kind != null && kind != "api") return null
        return formulaTrigger(NoteeSuggestionPlace.Formula, line.substring(formulaStart + 2), lineStart + formulaStart + 2, lineStart + formulaStart, caret)
    }

    val trimmed = line.trimStart()
    if (trimmed.startsWith('|')) cellTrigger(text, line, lineStart, caret, fence)?.let { return it }

    // x: and y: of a graph hold formulas
    if (trimmed.length >= 2 && trimmed[0] in "xXyY") {
        val colon = trimmed.indexOfFirst { !it.isNoteeSpace() && it !in "xXyY" }
        if (colon > 0 && trimmed[colon] == ':' && fence.openKind?.startsWith("graph") == true) {
            val formulaAt = line.length - trimmed.length + colon + 1
            return formulaTrigger(NoteeSuggestionPlace.GraphAxis, line.substring(formulaAt), lineStart + formulaAt, lineStart, caret)
        }
    }

    // Inside a ```map / ```map-3d / ```map-2d block: places after "- ", keys on indented lines, modes after "mode: "
    mapBodyTrigger(text, line, lineStart, caret, fence)?.let { return it }

    return keysTrigger(line, lineStart, caret, fence) ?: valueTrigger(line, lineStart, caret, fence) ?: colourTrigger(line, lineStart, caret, fence)
}

// The label of a ::note[ typed by hand at the start of a line, no ] typed in it yet: the notes it can
// link to. Only with nothing after the caret on the line, or the ]{} the choice « note » of :: writes:
// in the label of a link already whole, a choice would write over it. Never in code, nor in a note
// of a newer Notee, which the app does not write in. A ::note is a line of its own (4.18): a link in
// the middle of a paragraph does not exist, and nothing is offered there
private const val NOTE_LINK_OPENER = "::note["

private fun noteLinkTrigger(text: String, line: String, lineStart: Int, caret: Int, fence: Fences): NoteeSuggestionTrigger? {
    if (!line.startsWith(NOTE_LINK_OPENER)) return null
    val typed = line.substring(NOTE_LINK_OPENER.length)
    if (']' in typed || '\r' in typed) return null
    var lineEnd = text.indexOf('\n', caret).let { if (it < 0) text.length else it }
    if (lineEnd > caret && text[lineEnd - 1] == '\r') lineEnd--
    val rest = text.substring(caret, lineEnd)
    if (rest.isNotEmpty() && rest != "]{}") return null
    if (fence.kind != null || isNoteeOfANewerVersion(text)) return null
    return NoteeSuggestionTrigger(NoteeSuggestionPlace.NoteLink, lineStart, lineStart + NOTE_LINK_OPENER.length, caret, typed)
}

// The triggers a line starts with: ``` of an opener, ::, ::: and > [!
private fun lineStartTrigger(line: String, lineStart: Int, caret: Int, fence: Fences): NoteeSuggestionTrigger? {
    if (line.startsWith("```")) {
        val ticks = line.indexOfFirst { it != '`' }.let { if (it < 0) line.length else it }
        val word = line.substring(ticks)
        if (!word.all { it.isLetterOrDigit() || it in "-_+#." }) return null
        // A ``` inside a block closes it, and a closer has no kind to choose
        if (fence.kind != null) return null
        return NoteeSuggestionTrigger(NoteeSuggestionPlace.Fence, lineStart, lineStart + ticks, caret, word)
    }
    if (line.startsWith("::")) {
        val colons = if (line.startsWith(":::")) 3 else 2
        val word = line.substring(colons)
        if (word.startsWith(':') || !word.all { it.isAsciiLetter() || it == '-' }) return null
        if (fence.kind != null) return null
        val place = if (colons == 3) NoteeSuggestionPlace.Container else NoteeSuggestionPlace.Directive
        return NoteeSuggestionTrigger(place, lineStart, lineStart + colons, caret, word)
    }
    if (line.startsWith('>')) {
        var at = 0
        while (at < line.length && (line[at] == '>' || line[at].isNoteeSpace())) at++
        if (!line.startsWith("[!", at)) return null
        val word = line.substring(at + 2)
        if (!word.all { it.isAsciiLetter() } || fence.kind != null) return null
        return NoteeSuggestionTrigger(NoteeSuggestionPlace.Callout, lineStart, lineStart + at + 2, caret, word)
    }
    return null
}

private fun isEscaped(line: String, at: Int): Boolean {
    var backslashes = 0
    while (at - backslashes - 1 >= 0 && line[at - backslashes - 1] == '\\') backslashes++
    return backslashes % 2 == 1
}

// The name being typed at the end of a formula. formula is its text up to the caret, which starts
// at formulaStart in the note
private fun formulaTrigger(
    place: NoteeSuggestionPlace, formula: String, formulaStart: Int, start: Int, caret: Int, rowColumns: List<String> = emptyList(),
): NoteeSuggestionTrigger? {
    // Inside a "text", nothing is a name
    if (formula.count { it == '"' } % 2 == 1) return null
    var at = formula.length
    while (at > 0 && (formula[at - 1].isNameChar() || formula[at - 1] == '.')) at--
    val token = formula.substring(at)
    if (token.startsWith('.') || token.firstOrNull()?.isDigit() == true || ".." in token) return null
    if (token.isEmpty()) {
        // Nothing typed yet: only right after the trigger, a ( or a comma, never after each space
        val before = formula.trimEnd()
        if (before.isNotEmpty() && !before.endsWith('(') && !before.endsWith(',')) return null
    }
    // A graph's choices are whole paths, courses.total: the point is part of what is typed
    if (place == NoteeSuggestionPlace.GraphAxis || '.' !in token) {
        return NoteeSuggestionTrigger(place, start, formulaStart + at, caret, token, rowColumns = rowColumns)
    }
    val path = token.substringBeforeLast('.')
    // One level down only: meteo.current, not meteo.current.temperature
    if ('.' in path) return null
    val typed = token.substringAfterLast('.')
    return NoteeSuggestionTrigger(place, start, caret - typed.length, caret, typed, path = path, rowColumns = rowColumns)
}

// A cell of a table whose text starts with =. Its row reads the columns of its table by their names
private fun cellTrigger(text: String, line: String, lineStart: Int, caret: Int, fence: Fences): NoteeSuggestionTrigger? {
    var pipe = line.length - 1
    while (pipe >= 0 && (line[pipe] != '|' || isEscaped(line, pipe))) pipe--
    val cell = line.substring(pipe + 1)
    val equals = cell.indexOfFirst { !it.isNoteeSpace() }
    if (equals < 0 || cell[equals] != '=' || fence.kind != null) return null
    val formulaAt = pipe + 1 + equals + 1
    return formulaTrigger(
        NoteeSuggestionPlace.Formula, line.substring(formulaAt), lineStart + formulaAt, lineStart + formulaAt - 1, caret,
        rowColumns = headerColumnsAbove(text, lineStart),
    )
}

// The column names of the table of this line: its first line of pipes is its header
private fun headerColumnsAbove(text: String, lineStart: Int): List<String> {
    var header = lineStart
    while (header > 0) {
        val above = text.lastIndexOf('\n', header - 2) + 1
        if (!text.substring(above, header - 1).trimStart().startsWith('|')) break
        header = above
    }
    val end = text.indexOf('\n', header).let { if (it < 0) text.length else it }
    val row = text.substring(header, end).trim().removePrefix("|").removeSuffix("|")
    val cells = mutableListOf<String>()
    var cellStart = 0
    for (i in row.indices) if (row[i] == '|' && !isEscaped(row, i)) {
        cells += row.substring(cellStart, i).trim()
        cellStart = i + 1
    }
    cells += row.substring(cellStart).trim()
    return noteeColumnNamesOf(cells).filterNotNull()
}

// Inside the {…} of a picture, a ::var or a :::details: the key being typed, never its value
private fun keysTrigger(line: String, lineStart: Int, caret: Int, fence: Fences): NoteeSuggestionTrigger? {
    val brace = line.lastIndexOf('{')
    if (brace < 0 || line.indexOf('}', brace) >= 0) return null
    if (brace > 0 && (line[brace - 1] == '$' || line[brace - 1] == '{') || line.getOrNull(brace + 1) == '{') return null
    val construct = when {
        line.startsWith("::var") -> NoteeConstruct.Field
        line.startsWith(":::details") -> NoteeConstruct.Section
        line.startsWith("```") && noteeMapKindOf(line.dropWhile { it == '`' }.trimStart().takeWhile { !it.isNoteeSpace() }) != null -> NoteeConstruct.Map
        line.startsWith("```") && noteeBoardKindOf(line.dropWhile { it == '`' }.trimStart().takeWhile { !it.isNoteeSpace() }) != null -> NoteeConstruct.Board
        brace > 0 && line[brace - 1] == ')' && line.lastIndexOf("![", brace) >= 0 -> {
            // A video reads only w and align, a sound or a file none: its keys are those of its file
            val file = line.substring(line.lastIndexOf("](", brace).coerceAtLeast(0), brace - 1)
            when (FileType.fromExtension(file.substringAfterLast('.', ""))) {
                FileType.PICTURE -> NoteeConstruct.Picture
                FileType.VIDEO -> NoteeConstruct.Video
                else -> return null
            }
        }
        else -> return null
    }
    val inside = line.substring(brace + 1)
    if (inside.count { it == '"' } % 2 == 1 || fence.kind != null) return null
    val keyAt = inside.indexOfLast { it.isNoteeSpace() } + 1
    val typed = inside.substring(keyAt)
    if (!typed.all { it.isAsciiLetter() }) return null
    val written = inside.substring(0, keyAt).split(' ', '\t').filter { it.isNotEmpty() }
    return NoteeSuggestionTrigger(
        NoteeSuggestionPlace.Keys, lineStart + brace, lineStart + brace + 1 + keyAt, caret, typed,
        construct = construct,
        keysWritten = written.map { it.substringBefore('=').lowercase() }.toSet(),
        hasAField = written.any { '=' in it },
    )
}

// $name in a text, from its first letter: a $ alone is prose as often, as in 5 $. $5 stays text,
// and so does a $ right after a letter or a \
private fun valueTrigger(line: String, lineStart: Int, caret: Int, fence: Fences): NoteeSuggestionTrigger? {
    val dollar = line.lastIndexOf('$')
    if (dollar < 0 || isEscaped(line, dollar) || line.getOrNull(dollar - 1)?.isLetterOrDigit() == true) return null
    val token = line.substring(dollar + 1)
    if (token.isEmpty() || !token.all { it.isNameChar() || it == '.' } || !token[0].isLetter() && token[0] != '_') return null
    if (isInCode(line, dollar) || fence.kind != null) return null
    return formulaTrigger(NoteeSuggestionPlace.Value, token, lineStart + dollar + 1, lineStart + dollar, caret)
}

// :red[…] in a text: only a letter right after a colon that stands alone, never 10:30 or https:
private fun colourTrigger(line: String, lineStart: Int, caret: Int, fence: Fences): NoteeSuggestionTrigger? {
    val colon = line.lastIndexOf(':')
    if (colon < 0) return null
    val word = line.substring(colon + 1)
    if (word.isEmpty() || !word.all { it.isAsciiLetter() }) return null
    val before = line.getOrNull(colon - 1)
    if (before != null && !before.isNoteeSpace() && before !in "([*~") return null
    if (isEscaped(line, colon) || isInCode(line, colon) || fence.kind != null) return null
    return NoteeSuggestionTrigger(NoteeSuggestionPlace.Colour, lineStart + colon, lineStart + colon + 1, caret, word)
}

// Triggers inside an open ```map / ```map-3d / ```map-2d block
private fun mapBodyTrigger(text: String, line: String, lineStart: Int, caret: Int, fence: Fences): NoteeSuggestionTrigger? {
    val openKind = fence.openKind ?: return null
    if (noteeMapKindOf(openKind) == null) return null
    if (line.trimStart().startsWith("```")) return null

    if (isMapIndentedLine(line)) {
        val indentLen = line.indexOfFirst { it != ' ' && it != '\t' }.let { if (it < 0) line.length else it }
        val rest = line.substring(indentLen)
        val colon = rest.indexOf(':')
        if (colon > 0) {
            val key = rest.substring(0, colon).trim().lowercase()
            if (key == "mode" || key == "transport") {
                val afterColon = rest.substring(colon + 1)
                val valStart = afterColon.indexOfFirst { it != ' ' && it != '\t' }.let { if (it < 0) afterColon.length else it }
                val typed = afterColon.substring(valStart)
                if (!typed.all { it.isAsciiLetter() }) return null
                val from = lineStart + indentLen + colon + 1 + valStart
                return NoteeSuggestionTrigger(NoteeSuggestionPlace.MapTransport, lineStart + indentLen, from, caret, typed)
            }
            return null
        }
        // Typing a property key at start of an indented line (1+ letters, no spaces yet)
        if (rest.isNotEmpty() && rest.all { it.isAsciiLetter() }) {
            return NoteeSuggestionTrigger(NoteeSuggestionPlace.MapKey, lineStart + indentLen, lineStart + indentLen, caret, rest)
        }
        return null
    }

    // Step header line "- <city>" -> offline place autocomplete after 2+ typed characters
    if ((line.startsWith("- ") || line.startsWith("* ")) && '|' !in line) {
        val typed = line.substring(2)
        if (typed.length >= 2 && !typed.startsWith(" ")) {
            return NoteeSuggestionTrigger(
                NoteeSuggestionPlace.MapPlace, lineStart, lineStart + 2, caret, typed,
                takesCoords = mapStopTakesCoords(text, caret),
            )
        }
    }
    return null
}

// Nothing after the name on its line, and no coordinates under it yet
private fun mapStopTakesCoords(text: String, caret: Int): Boolean {
    val lines = text.substring(caret).lineSequence().iterator()
    if (lines.next().isNotBlank()) return false
    for (line in lines) {
        if (!isMapIndentedLine(line)) return true
        if (line.trim().substringBefore(':').lowercase() in setOf("coords", "coord", "gps", "latlon", "pays", "country", "iso")) return false
    }
    return true
}

// Whether a place of a line is inside `code`
private fun isInCode(line: String, at: Int): Boolean = line.substring(0, at).count { it == '`' } % 2 == 1

// The ``` block a line is in, read only when a trigger asks: its kind in small letters, "" for a
// block that names none, null outside one. An opener with no closer below opens nothing, as the
// editor colours it. openKind is the block being written, closer or not: a graph's x: line is
// typed before its closing ```
private class Fences(private val text: String, private val lineStart: Int) {
    private var openTicks = 0
    val openKind: String? by lazy { openKindAbove() }
    val kind: String? by lazy { openKind?.takeIf { hasACloserBelow() } }

    private fun openKindAbove(): String? {
        var kind: String? = null
        var at = 0
        while (at < lineStart) {
            val end = text.indexOf('\n', at).let { if (it < 0) text.length else it }
            val ticks = ticksAt(at, end)
            if (openTicks == 0 && ticks >= 3) {
                openTicks = ticks
                kind = text.substring(at + ticks, end).trim().substringBefore(' ').lowercase()
            } else if (openTicks > 0 && ticks >= openTicks && text.substring(at + ticks, end).isBlank()) {
                openTicks = 0
                kind = null
            }
            at = end + 1
        }
        return kind
    }

    private fun hasACloserBelow(): Boolean {
        var at = lineStart
        while (at <= text.length) {
            val end = text.indexOf('\n', at).let { if (it < 0) text.length else it }
            val ticks = ticksAt(at, end)
            if (ticks >= openTicks && text.substring(at + ticks, end).isBlank()) return true
            if (end >= text.length) break
            at = end + 1
        }
        return false
    }

    private fun ticksAt(from: Int, to: Int): Int {
        var at = from
        while (at < to && text[at] == '`') at++
        return at - from
    }
}

// ---- THE CHOICES ----

// The choices of a trigger that start with what was typed, in any case, or null when there is
// nothing to choose: no choice, or only the one already typed. names are the note's, languages
// the code languages the app colours
fun noteeSuggestionsOf(
    trigger: NoteeSuggestionTrigger,
    names: List<NoteeDefinedName>,
    languages: List<String>,
): NoteeSuggestions? {
    val rawChoices = allChoicesOf(trigger, names, languages)
    val choices = if (trigger.place == NoteeSuggestionPlace.MapPlace) {
        rawChoices.distinctBy { it.insert }
    } else {
        rawChoices
            .filter { it.label.startsWith(trigger.typed, ignoreCase = true) }
            .distinctBy { it.insert }
    }
    if (choices.isEmpty()) return null
    if (choices.size == 1 && (choices[0].label.equals(trigger.typed, ignoreCase = true) || choices[0].insert.equals(trigger.typed, ignoreCase = true))) return null
    return NoteeSuggestions(trigger, choices)
}

private fun allChoicesOf(trigger: NoteeSuggestionTrigger, names: List<NoteeDefinedName>, languages: List<String>): List<NoteeSuggestion> =
    when (trigger.place) {
        NoteeSuggestionPlace.Formula -> namesOf(trigger, names) + if (trigger.path == null) functionChoices() else emptyList()
        NoteeSuggestionPlace.Value -> namesOf(trigger, names)
        NoteeSuggestionPlace.GraphAxis -> graphPathsOf(names)
        NoteeSuggestionPlace.Directive -> directiveChoices()
        NoteeSuggestionPlace.Container -> NOTEE_CONTAINER_DIRECTIVES.map { NoteeSuggestion(it, "$it[]", it.length + 1, NoteeSuggestionKind.Section) }
        NoteeSuggestionPlace.Fence -> fenceChoices(languages)
        NoteeSuggestionPlace.Colour -> NOTEE_INLINE_DIRECTIVES.map { name ->
            val kind = when (name) {
                "hl" -> NoteeSuggestionKind.Highlight
                "u" -> NoteeSuggestionKind.Underline
                else -> NoteeSuggestionKind.Colour
            }
            NoteeSuggestion(name, "$name[]", name.length + 1, kind)
        }
        NoteeSuggestionPlace.Callout -> NoteeCalloutType.entries.map { type ->
            val name = type.name.lowercase()
            NoteeSuggestion(name, "$name]", kind = NoteeSuggestionKind.Callout)
        }
        NoteeSuggestionPlace.Keys -> keyChoices(trigger)
        NoteeSuggestionPlace.MapPlace -> mapPlaceChoices(trigger.typed, trigger.takesCoords)
        NoteeSuggestionPlace.MapKey -> listOf("date", "mode", "coords", "pays", "note").map { key ->
            NoteeSuggestion(label = "$key:", insert = "$key: ", kind = NoteeSuggestionKind.MapKey)
        }
        NoteeSuggestionPlace.MapTransport -> listOf(
            NoteeMapTransport.Flight,
            NoteeMapTransport.Land,
            NoteeMapTransport.Boat,
            NoteeMapTransport.Walk,
            NoteeMapTransport.Auto,
        ).map { mode ->
            NoteeSuggestion(label = mode.token, insert = mode.token, kind = NoteeSuggestionKind.MapTransport)
        }
        // The notes of the device, which the editor reads apart (noteeNoteLinkSuggestionsOf)
        NoteeSuggestionPlace.NoteLink -> emptyList()
    }

private fun mapPlaceChoices(typed: String, takesCoords: Boolean): List<NoteeSuggestion> {
    val index = NoteeMapPlaces.cachedOrNull() ?: return emptyList()
    return index.search(typed, limit = 8).map { place ->
        val label = if (place.iso.isNotBlank() && !place.isCountry) "${place.name} (${place.iso})" else place.name
        NoteeSuggestion(
            label = label,
            insert = if (takesCoords) mapPlaceInsert(place, index) else place.name,
            kind = NoteeSuggestionKind.MapPlace,
        )
    }
}

// The name alone when it is enough to find the place again, on any device. Otherwise its coordinates
// too: "Valence" alone is the Spanish city, and a town of the second list may be unknown elsewhere.
private fun mapPlaceInsert(place: MapPlace, index: MapPlaceIndex): String {
    val resolved = index.resolveName(place.name)
    if (resolved === place && !place.isExtended) return place.name
    val country = if (place.iso.isEmpty()) "" else "\n  pays: ${place.iso}"
    return "${place.name}\n  coords: ${formatCoord(place.lat)}, ${formatCoord(place.lon)}$country"
}

// The names a formula or a $ reads: the columns of the row first, then the note's, or one level
// down the name before the point
private fun namesOf(trigger: NoteeSuggestionTrigger, names: List<NoteeDefinedName>): List<NoteeSuggestion> {
    val path = trigger.path
    if (path != null) {
        val named = names.firstOrNull { it.name.equals(path, ignoreCase = true) } ?: return emptyList()
        val kind = when (named.kind) {
            NoteeDefinedKind.Table -> NoteeSuggestionKind.Column
            NoteeDefinedKind.Link -> NoteeSuggestionKind.LinkedName
            NoteeDefinedKind.Field, NoteeDefinedKind.Api -> NoteeSuggestionKind.ApiKey
        }
        return named.keys.filter { it.isAName() }.map { NoteeSuggestion(it, it, kind = kind) }
    }
    return trigger.rowColumns.map { NoteeSuggestion(it, it, kind = NoteeSuggestionKind.Column) } +
        names.map { NoteeSuggestion(it.name, it.name, kind = it.kind.suggestionKind()) }
}

// A key a formula can write after a point: a key of JSON with a space or a dash is read with ["…"]
private fun String.isAName() = isNotEmpty() && (first().isLetter() || first() == '_') && all { it.isNameChar() }

private fun NoteeDefinedKind.suggestionKind() = when (this) {
    NoteeDefinedKind.Field -> NoteeSuggestionKind.Field
    NoteeDefinedKind.Table -> NoteeSuggestionKind.Table
    NoteeDefinedKind.Api -> NoteeSuggestionKind.Api
    NoteeDefinedKind.Link -> NoteeSuggestionKind.Link
}

// The functions of the formulas, from the evaluator's own list: the caret goes between the parentheses
private fun functionChoices(): List<NoteeSuggestion> = NoteeFunction.entries.map { function ->
    val name = function.name.lowercase()
    NoteeSuggestion(name, "$name()", name.length + 1, NoteeSuggestionKind.Function, function)
}

// What an x: or a y: line reads: the columns of the tables, the fields that are lists, the apis and
// what their answers hold
private fun graphPathsOf(names: List<NoteeDefinedName>): List<NoteeSuggestion> = names.flatMap { named ->
    when (named.kind) {
        NoteeDefinedKind.Table -> named.keys.map { NoteeSuggestion("${named.name}.$it", "${named.name}.$it", kind = NoteeSuggestionKind.Column) }
        NoteeDefinedKind.Field -> if (named.isList) listOf(NoteeSuggestion(named.name, named.name, kind = NoteeSuggestionKind.Field)) else emptyList()
        NoteeDefinedKind.Api -> listOf(NoteeSuggestion(named.name, named.name, kind = NoteeSuggestionKind.Api)) +
            named.keys.filter { it.isAName() }.map { NoteeSuggestion("${named.name}.$it", "${named.name}.$it", kind = NoteeSuggestionKind.ApiKey) }
        NoteeDefinedKind.Link -> emptyList()
    }
}

// ::var with each of its modes, each of its types, and each mode with each type, as the toolbar
// writes them, then
// ::note. The caret goes in the label
private fun directiveChoices(): List<NoteeSuggestion> {
    val fields = listOf("var") + NOTEE_FIELD_MODES.map { "var-$it" } + NOTEE_FIELD_TYPES.map { "var-$it" } +
        NOTEE_FIELD_MODES.flatMap { mode -> NOTEE_FIELD_TYPES.map { "var-$mode-$it" } }
    return fields.map { NoteeSuggestion(it, "$it[]{}", it.length + 1, NoteeSuggestionKind.Directive) } +
        NoteeSuggestion("note", "note[]{}", 5, NoteeSuggestionKind.NoteLink)
}

// The fences of Notee, then the code languages. A graph and an api take a title or a name next
private fun fenceChoices(languages: List<String>): List<NoteeSuggestion> =
    NOTEE_GRAPH_FENCES.filter { it != "graph" }.sorted().map { NoteeSuggestion(it, "$it ", kind = NoteeSuggestionKind.Graph) } +
        listOf("map-3d", "map-2d").map { NoteeSuggestion(it, "$it ", kind = NoteeSuggestionKind.Map) } +
        NoteeSuggestion("board", "board ", kind = NoteeSuggestionKind.Board) +
        NoteeSuggestion("api", "api ", kind = NoteeSuggestionKind.ApiFence) +
        languages.map { NoteeSuggestion(it, it, kind = NoteeSuggestionKind.Language) }

// The keys a construct knows, but those already written
private fun keyChoices(trigger: NoteeSuggestionTrigger): List<NoteeSuggestion> {
    val keys = when (trigger.construct) {
        NoteeConstruct.Picture -> listOf(NOTEE_PICTURE_WIDTH, NOTEE_PICTURE_ALIGN, NOTEE_PICTURE_CROP, NOTEE_PICTURE_ROTATION, NOTEE_PICTURE_RATIO).map { it to "$it=" }
        NoteeConstruct.Video -> listOf(NOTEE_PICTURE_WIDTH, NOTEE_PICTURE_ALIGN).map { it to "$it=" }
        // The first name=value of a ::var is its field, the user's own name: a setting comes after
        NoteeConstruct.Field -> if (trigger.hasAField) listOf(NOTEE_FIELD_OPTIONS to "$NOTEE_FIELD_OPTIONS=") else emptyList()
        NoteeConstruct.Section -> listOf(NOTEE_SECTION_OPEN to NOTEE_SECTION_OPEN)
        NoteeConstruct.Map -> listOf("style", "color", "unit", "height", "timeline", "route", "visited", "graticule", "shadow", "view").map { it to "$it=" }
        NoteeConstruct.Board -> listOf("h", "w", "align").map { it to "$it=" }
        null -> emptyList()
    }
    return keys.filter { it.first !in trigger.keysWritten }.map { (key, insert) -> NoteeSuggestion(key, insert, kind = NoteeSuggestionKind.Key) }
}
