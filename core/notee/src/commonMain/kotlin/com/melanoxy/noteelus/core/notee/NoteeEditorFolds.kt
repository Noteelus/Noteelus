package com.melanoxy.noteelus.core.notee

import com.melanoxy.noteelus.core.notee.format.PENDING_IMPORT_PREFIX

// The raw editor folds the identifiers the app writes into a note: the uuid of a ::note line and the
// stored name of a file. The note keeps them byte for byte (they keep a link through a rename, a
// move, a copy, another device, Drive and encryption); the editor shows the link's name alone and the
// file's own name in their place. A fold takes the characters around the identifier with it, the =
// and the } of a link, the ( and the ) of a file, and shows them again, so that the two places the
// caret can be at, before and after it, are both outside the identifier: what is typed there never
// goes into it

// An identifier folded: the text from start to end is hidden, shown is drawn in its place, before the
// caret at end. The identifier itself runs from idStart to idEnd. A click from areaStart to end shows
// it again (the owner's « 1-a », 14 November): a link's {suivi}, its name the note's own text, or a
// file's (concert.mp4)
enum class NoteeFoldKind { Identifier, TableBg, TableUrl }

data class NoteeFold(
    val start: Int,
    val end: Int,
    val shown: String,
    val idStart: Int,
    val idEnd: Int,
    val areaStart: Int = start,
    val kind: NoteeFoldKind = NoteeFoldKind.Identifier,
    val tooltip: String? = null,
)

// An identifier shown again by a click, from the start of what the click covers to the end of its
// fold: the guard stands aside for it alone, and the editor shows it as the note holds it
data class NoteeUnfold(val start: Int, val end: Int) {
    // The same place once the note's text from `from` to `to` is written as `length` characters: moved
    // by an edit before it, longer or shorter by one inside it, null for an edit across one of its ends
    fun after(from: Int, to: Int, length: Int): NoteeUnfold? {
        val delta = length - (to - from)
        return when {
            to <= start -> NoteeUnfold(start + delta, end + delta)
            from >= end -> this
            from >= start && to <= end -> NoteeUnfold(start, end + delta).takeIf { it.end > it.start }
            else -> null
        }
    }

    // The same place in another text, read from what differs between the two: for a text that came
    // from elsewhere, or that the screen has not caught up with yet
    fun across(from: String, to: String): NoteeUnfold? {
        if (from == to) return this
        val most = minOf(from.length, to.length)
        var prefix = 0
        while (prefix < most && from[prefix] == to[prefix]) prefix++
        var suffix = 0
        while (suffix < most - prefix && from[from.length - 1 - suffix] == to[to.length - 1 - suffix]) suffix++
        return after(prefix, from.length - suffix, to.length - suffix - prefix)
    }

    fun overlaps(fold: NoteeFold) = fold.start < end && fold.end > start

    // Whether a place is in it, between its ends
    fun holds(offset: Int) = offset > start && offset < end
}

// The folds but the one shown again
fun List<NoteeFold>.without(unfold: NoteeUnfold?): List<NoteeFold> = if (unfold == null || none { unfold.overlaps(it) }) this else filterNot { unfold.overlaps(it) }

// Where the caret goes in an identifier a click shows again, from the place of the click in what its
// fold shows (0 before its first character, shown.length after its last): at the same column, so
// that nothing jumps under the pointer. A file's name's first character is its identifier's first,
// and so on; a link's } stands where its = is. Always inside what the click shows again, so that the
// caret is in it
fun noteeUnfoldedCaret(fold: NoteeFold, place: Int): Int = (fold.start + place.coerceAtLeast(0)).coerceIn(fold.areaStart + 1, fold.end - 1)

// How a fold shows a file whose name is not known on this device, by its kind: image.png, vidéo.mp4
class NoteeFoldWords(
    val image: String,
    val video: String,
    val sound: String,
    val file: String,
    val importing: String = "importing…",
)

private val IMAGE_EXTENSIONS = setOf("png", "jpg", "jpeg", "gif", "webp", "heic", "heif", "bmp", "svg", "tif", "tiff", "avif")
private val VIDEO_EXTENSIONS = setOf("mp4", "mov", "m4v", "webm", "mkv", "avi", "3gp")
private val SOUND_EXTENSIONS = setOf("mp3", "m4a", "wav", "aac", "ogg", "oga", "flac", "opus", "amr")

// The folds of a text, in its order. nameOf gives the name a file was added with, from its stored
// name (<uuid>.<ext>), null when this device does not know it. Only the shapes the app writes are
// folded, outside fenced code:
// a ::note line's first name=<uuid>, and a target (<uuid>) or (<uuid>.<ext>) just after a ]
fun noteeFoldsOf(text: String, nameOf: (String) -> String?, words: NoteeFoldWords): List<NoteeFold> {
    if (text.indexOf("::note") < 0 && text.indexOf("](") < 0 && text.indexOf("```board", ignoreCase = true) < 0) return emptyList()
    val lines = EditorLines(text)
    val folds = ArrayList<NoteeFold>()
    var line = 0
    while (line < lines.count) {
        val fence = lines.fenceLength(line)
        if (fence > 0) {
            // Code: a fence closed below holds it up to its closer. Inside ```map blocks, photo
            // embeds still fold their stored UUIDs into readable filenames just like prose embeds.
            // Inside ```board blocks, fold header file=/note= UUIDs and body image/@note UUIDs.
            if (lines.longestCloserBelow(line) >= fence) {
                var closing = line + 1
                while (lines.closerLength(closing) < fence) closing++
                val header = text.substring(lines.start(line) + fence, lines.end(line)).trimStart { it == ' ' || it == '\t' }
                val lang = header.takeWhile { it != ' ' && it != '\t' && it != '\r' }
                when {
                    noteeMapKindOf(lang) != null -> {
                        for (bodyLine in line + 1 until closing) {
                            fileFolds(text, lines.start(bodyLine), lines.end(bodyLine), nameOf, words, folds)
                        }
                    }
                    noteeBoardKindOf(lang) != null -> {
                        boardHeaderFold(text, lines.start(line), lines.end(line), folds)
                        for (bodyLine in line + 1 until closing) {
                            fileFolds(text, lines.start(bodyLine), lines.end(bodyLine), nameOf, words, folds)
                        }
                    }
                }
                line = closing + 1
            } else line++
            continue
        }
        val start = lines.start(line)
        val end = lines.end(line)
        noteLinkFold(text, start, end)?.let { folds += it }
        fileFolds(text, start, end, nameOf, words, folds)
        line++
    }
    return folds
}

private fun boardHeaderFold(text: String, start: Int, end: Int, folds: MutableList<NoteeFold>) {
    val line = text.substring(start, end)
    val brace = line.lastIndexOf('{')
    if (brace < 0) return
    val closeBrace = line.indexOf('}', brace)
    if (closeBrace < 0) return
    val attrs = readNoteeAttributes(line, brace, closeBrace + 1) ?: return
    for (attr in attrs) {
        val value = attr.value ?: continue
        val key = attr.name.lowercase()
        if (key == "file" && value.text.endsWith(".noteeboard", ignoreCase = true) && value.text.length == 47 && isNoteeUuid(value.text.substring(0, 36))) {
            val eqAt = start + attr.start + attr.name.length
            if (eqAt < start + value.start) {
                folds += NoteeFold(
                    start = start + value.start,
                    end = start + value.end,
                    shown = "board",
                    idStart = start + value.start,
                    idEnd = start + value.end,
                    areaStart = start + attr.start,
                )
            }
        } else if (key == "note" && isNoteeUuid(value.text)) {
            folds += NoteeFold(
                start = start + value.start,
                end = start + value.end,
                shown = "linked",
                idStart = start + value.start,
                idEnd = start + value.end,
                areaStart = start + attr.start,
            )
        }
    }
}

// ::note[label]{name=<uuid> …} or ::note{name=<uuid>}: its first value, when it is a uuid
private fun noteLinkFold(text: String, start: Int, end: Int): NoteeFold? {
    if (!text.startsWith("::note", start)) return null
    var at = start + 6
    if (at < end && text[at] == '[') {
        // The label, its brackets paired, a \ making the next character literal
        var depth = 0
        while (at < end) {
            when (text[at]) {
                '\\' -> at++
                '[' -> depth++
                ']' -> if (--depth == 0) break
            }
            at++
        }
        if (at >= end) return null
        at++
    }
    if (at >= end || text[at] != '{') return null
    val brace = at
    at++
    while (at < end && text[at] == ' ') at++
    // The name, then = and the uuid, then } or a space
    val nameStart = at
    while (at < end && (text[at].isLetterOrDigit() || text[at] == '_' || text[at] == '-')) at++
    if (at == nameStart || at >= end || text[at] != '=') return null
    val equals = at
    val idStart = equals + 1
    val idEnd = idStart + 36
    if (idEnd >= end || !isNoteeUuid(text.substring(idStart, idEnd))) return null
    val after = text[idEnd]
    if (after != '}' && after != ' ') return null
    return NoteeFold(equals, idEnd + 1, after.toString(), idStart, idEnd, areaStart = brace)
}

private fun indexOfBracketParenBounded(text: String, from: Int, end: Int): Int {
    val limit = end - 1
    for (i in from until limit) {
        if (text[i] == ']' && text[i + 1] == '(') return i
    }
    return -1
}

// Each ](<uuid>), ](<uuid>.<ext>), or ](~pending-import-<id>[.<ext>]) of the line: the target of a file the app wrote
private fun fileFolds(text: String, start: Int, end: Int, nameOf: (String) -> String?, words: NoteeFoldWords, folds: MutableList<NoteeFold>) {
    var at = indexOfBracketParenBounded(text, start, end)
    while (at >= 0) {
        val open = at + 1
        val idStart = open + 1
        if (text.startsWith(PENDING_IMPORT_PREFIX, idStart)) {
            var digitEnd = idStart + PENDING_IMPORT_PREFIX.length
            while (digitEnd < end && text[digitEnd] in '0'..'9') digitEnd++
            if (digitEnd > idStart + PENDING_IMPORT_PREFIX.length) {
                var close = digitEnd
                var extension = ""
                if (close < end && text[close] == '.') {
                    var index = close + 1
                    while (index < end && index - close <= 16 && (text[index] in 'a'..'z' || text[index] in 'A'..'Z' || text[index] in '0'..'9')) index++
                    extension = text.substring(close + 1, index)
                    close = index
                }
                if (close < end && text[close] == ')' && (extension.isNotEmpty() || close == digitEnd)) {
                    folds += NoteeFold(open, close + 1, "(${words.importing})", idStart, close)
                    at = indexOfBracketParenBounded(text, close + 1, end)
                    continue
                }
            }
        }
        val idEnd = idStart + 36
        if (idEnd < end && isNoteeUuid(text.substring(idStart, idEnd))) {
            var close = idEnd
            var extension = ""
            if (text[close] == '.') {
                var index = close + 1
                while (index < end && index - close <= 10 && text[index].isLetterOrDigit()) index++
                extension = text.substring(close + 1, index)
                close = index
            }
            if (close < end && text[close] == ')' && (extension.isNotEmpty() || close == idEnd)) {
                val stored = text.substring(idStart, close)
                val name = nameOf(stored)?.let(::oneLine)?.takeIf { it.isNotBlank() } ?: standIn(extension, words)
                folds += NoteeFold(open, close + 1, "($name)", idStart, close)
                at = indexOfBracketParenBounded(text, close + 1, end)
                continue
            }
        }
        at = indexOfBracketParenBounded(text, at + 2, end)
    }
}

private fun oneLine(name: String) = buildString(name.length) { for (char in name) append(if (char == '\n' || char == '\r' || char == '\t') ' ' else char) }

// A file whose name is not known, named by its kind and its extension
private fun standIn(extension: String, words: NoteeFoldWords): String {
    val kind = when (extension.lowercase()) {
        in IMAGE_EXTENSIONS -> words.image
        in VIDEO_EXTENSIONS -> words.video
        in SOUND_EXTENSIONS -> words.sound
        else -> words.file
    }
    return if (extension.isEmpty()) kind else "$kind.$extension"
}

// ---- THE GUARD ----

// What an edit of the editor gives once no identifier is cut: a change that takes part of a fold
// takes all of it (⌫ just after a link's } takes =<uuid>} with it), a letter typed inside one goes at
// its end, and a selection's ends inside one go to its edges, a caret the way it was going. The
// folds are those of the text before the edit, and of the text after it for the selection
fun noteeGuardedEdit(
    oldText: String,
    oldSelection: Pair<Int, Int>,
    newText: String,
    newSelection: Pair<Int, Int>,
    foldsOf: (String) -> List<NoteeFold>,
): Triple<String, Int, Int> {
    val guarded = noteeGuardedEdit(oldText, oldSelection, newText, newSelection, foldsOf, unfold = null)
    return Triple(guarded.text, guarded.selectionStart, guarded.selectionEnd)
}

// What the guard gives: the text and its selection, and where the identifier shown again is in that
// text, null once an edit went across one of its ends
class NoteeGuardedEdit(val text: String, val selectionStart: Int, val selectionEnd: Int, val unfold: NoteeUnfold?)

// The same with one identifier shown again by a click (unfold, in the old text): the guard stands
// aside for it alone, an edit in it is as typed, and every other fold is kept whole as before
fun noteeGuardedEdit(
    oldText: String,
    oldSelection: Pair<Int, Int>,
    newText: String,
    newSelection: Pair<Int, Int>,
    foldsOf: (String) -> List<NoteeFold>,
    unfold: NoteeUnfold?,
): NoteeGuardedEdit {
    var text = newText
    var selectionStart = newSelection.first
    var selectionEnd = newSelection.second
    var shownAgain = unfold
    if (newText != oldText) {
        val oldFolds = foldsOf(oldText).without(unfold)
        if (oldFolds.isNotEmpty() || unfold != null) {
            // What changed: the old text from `from` to `to`, written as `inserted`. As a field writes
            // it: what was selected, or the characters on one side of the caret, replaced by what now
            // ends at the caret. Read from the two texts alone, a file's line pasted over another's
            // would be the few characters their identifiers differ by, and look like a cut inside one
            val oldMin = minOf(oldSelection.first, oldSelection.second)
            val oldMax = maxOf(oldSelection.first, oldSelection.second)
            val newCaret = newSelection.second
            val fieldFrom = minOf(oldMin, newCaret)
            val fieldTo = oldText.length - (newText.length - newCaret)
            val isAFieldsEdit = newSelection.first == newSelection.second && newCaret in 0..newText.length && fieldTo in fieldFrom..oldText.length &&
                (if (oldMin < oldMax) fieldFrom == oldMin && fieldTo == oldMax else fieldTo == oldMin || fieldFrom == oldMin && newCaret == oldMin) &&
                oldText.regionMatches(0, newText, 0, fieldFrom) && oldText.regionMatches(fieldTo, newText, newCaret, oldText.length - fieldTo)
            var from: Int
            var to: Int
            val inserted: String
            if (isAFieldsEdit) {
                from = fieldFrom
                to = fieldTo
                inserted = newText.substring(fieldFrom, newCaret)
            } else {
                // Any other change, as a screen reader's: the least that differs between the two texts
                val most = minOf(oldText.length, newText.length)
                var prefix = 0
                while (prefix < most && oldText[prefix] == newText[prefix]) prefix++
                var suffix = 0
                while (suffix < most - prefix && oldText[oldText.length - 1 - suffix] == newText[newText.length - 1 - suffix]) suffix++
                // A run of the same characters: the change where the caret says it was
                val caret = minOf(newSelection.first, newSelection.second)
                while (prefix > 0 && prefix > caret - (newText.length - suffix - prefix) && oldText[prefix - 1] == oldText[oldText.length - suffix - 1] &&
                    newText[prefix - 1] == newText[newText.length - suffix - 1]
                ) {
                    prefix--
                    suffix++
                }
                from = prefix
                to = oldText.length - suffix
                inserted = newText.substring(prefix, newText.length - suffix)
            }
            var moved = false
            var insertedWithBgSpace = false
            var cleanedBgFold: NoteeFold? = null
            // Typing at the start of an empty colored cell (e.g. `| {bg=green} |`) keeps a space before `{`
            if (from == to && inserted.isNotEmpty() && !inserted.last().isWhitespace() &&
                oldText.getOrNull(from) == '{' &&
                oldFolds.any { it.kind == NoteeFoldKind.TableBg && it.start == from }
            ) {
                text = oldText.substring(0, from) + inserted + " " + oldText.substring(to)
                selectionStart = from + inserted.length
                selectionEnd = selectionStart
                insertedWithBgSpace = true
            } else if (from < to && inserted.isEmpty() && oldText.getOrNull(to) == ' ') {
                val bgFold = oldFolds.firstOrNull { it.kind == NoteeFoldKind.TableBg && it.start == to }
                if (bgFold != null) {
                    // Emptying a colored cell removes the separating space before `{bg=...}` so `| A {bg=green} |` -> `| {bg=green} |`
                    var check = from - 1
                    var onlySpaces = true
                    while (check >= 0 && oldText[check] != '\n' && oldText[check] != '\r' && oldText[check] != '|') {
                        if (oldText[check] != ' ' && oldText[check] != '\u00A0') {
                            onlySpaces = false
                            break
                        }
                        check--
                    }
                    if (onlySpaces && check >= 0 && oldText[check] == '|') {
                        to += 1
                        moved = true
                        cleanedBgFold = bgFold
                    }
                }
            }
            if (!insertedWithBgSpace) {
                for (fold in oldFolds) {
                    if (fold === cleanedBgFold) continue
                    val takesPart = from < fold.end && to > fold.start && (from > fold.start || to < fold.end)
                    if (takesPart) {
                        from = minOf(from, fold.start)
                        to = maxOf(to, fold.end)
                        moved = true
                    } else if (from == to && from > fold.start && from < fold.end) {
                        // Typed inside it: at its end
                        from = fold.end
                        to = fold.end
                        moved = true
                    }
                }
                if (moved) {
                    text = oldText.substring(0, from) + inserted + oldText.substring(to)
                    selectionStart = from + inserted.length
                    selectionEnd = selectionStart
                }
            }
            shownAgain = unfold?.after(from, to, inserted.length)
        }
    }
    // The selection's ends out of the folds of the text it is in
    val folds = foldsOf(text).without(shownAgain)
    if (folds.isNotEmpty()) {
        fun inside(offset: Int) = folds.firstOrNull { offset > it.start && offset < it.end }
        if (selectionStart == selectionEnd) {
            inside(selectionStart)?.let { fold ->
                val wasBefore = text == oldText && selectionStart < maxOf(oldSelection.first, oldSelection.second)
                selectionStart = if (wasBefore) fold.start else fold.end
                selectionEnd = selectionStart
            }
        } else {
            val isForward = selectionStart < selectionEnd
            inside(selectionStart)?.let { selectionStart = if (isForward) it.start else it.end }
            inside(selectionEnd)?.let { selectionEnd = if (isForward) it.end else it.start }
        }
    }
    return NoteeGuardedEdit(text, selectionStart, selectionEnd, shownAgain)
}
