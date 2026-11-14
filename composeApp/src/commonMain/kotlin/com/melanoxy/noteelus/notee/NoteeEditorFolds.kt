package com.melanoxy.noteelus.notee

// The raw editor folds the identifiers the app writes into a note: the uuid of a ::note line and the
// stored name of a file. The note keeps them byte for byte (they keep a link through a rename, a
// move, a copy, another device, Drive and encryption); the editor shows the link's name alone and the
// file's own name in their place. A fold takes the characters around the identifier with it, the =
// and the } of a link, the ( and the ) of a file, and shows them again, so that the two places the
// caret can be at, before and after it, are both outside the identifier: what is typed there never
// goes into it

// An identifier folded: the text from start to end is hidden, shown is drawn in its place, before the
// caret at end. The identifier itself runs from idStart to idEnd
data class NoteeFold(val start: Int, val end: Int, val shown: String, val idStart: Int, val idEnd: Int)

// How a fold shows a file whose name is not known on this device, by its kind: image.png, vidéo.mp4
class NoteeFoldWords(val image: String, val video: String, val sound: String, val file: String)

private val IMAGE_EXTENSIONS = setOf("png", "jpg", "jpeg", "gif", "webp", "heic", "heif", "bmp", "svg", "tif", "tiff", "avif")
private val VIDEO_EXTENSIONS = setOf("mp4", "mov", "m4v", "webm", "mkv", "avi", "3gp")
private val SOUND_EXTENSIONS = setOf("mp3", "m4a", "wav", "aac", "ogg", "oga", "flac", "opus", "amr")

// The folds of a text, in its order. nameOf gives the name a file was added with, from its stored
// name (<uuid>.<ext>), null when this device does not know it. isShort: the identifiers shortened,
// e7f2…, in place of the names. Only the shapes the app writes are folded, outside fenced code:
// a ::note line's first name=<uuid>, and a target (<uuid>) or (<uuid>.<ext>) just after a ]
fun noteeFoldsOf(text: String, nameOf: (String) -> String?, words: NoteeFoldWords, isShort: Boolean = false): List<NoteeFold> {
    if (text.indexOf("::note") < 0 && text.indexOf("](") < 0) return emptyList()
    val lines = EditorLines(text)
    val folds = ArrayList<NoteeFold>()
    var line = 0
    while (line < lines.count) {
        val fence = lines.fenceLength(line)
        if (fence > 0) {
            // Code: a fence closed below holds it up to its closer
            if (lines.longestCloserBelow(line) >= fence) {
                var closing = line + 1
                while (lines.closerLength(closing) < fence) closing++
                line = closing + 1
            } else line++
            continue
        }
        val start = lines.start(line)
        val end = lines.end(line)
        noteLinkFold(text, start, end, isShort)?.let { folds += it }
        fileFolds(text, start, end, nameOf, words, isShort, folds)
        line++
    }
    return folds
}

// ::note[label]{name=<uuid> …} or ::note{name=<uuid>}: its first value, when it is a uuid
private fun noteLinkFold(text: String, start: Int, end: Int, isShort: Boolean): NoteeFold? {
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
    val shown = if (isShort) "=${text.substring(idStart, idStart + 4)}…$after" else after.toString()
    return NoteeFold(equals, idEnd + 1, shown, idStart, idEnd)
}

// Each ](<uuid>) or ](<uuid>.<ext>) of the line: the target of a file the app wrote
private fun fileFolds(text: String, start: Int, end: Int, nameOf: (String) -> String?, words: NoteeFoldWords, isShort: Boolean, folds: MutableList<NoteeFold>) {
    var at = text.indexOf("](", start)
    while (at in start until end) {
        val open = at + 1
        val idStart = open + 1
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
                val name = if (isShort) "${text.substring(idStart, idStart + 4)}…${if (extension.isEmpty()) "" else ".$extension"}"
                else nameOf(stored)?.let(::oneLine)?.takeIf { it.isNotBlank() } ?: standIn(extension, words)
                folds += NoteeFold(open, close + 1, "($name)", idStart, close)
                at = text.indexOf("](", close + 1)
                continue
            }
        }
        at = text.indexOf("](", at + 2)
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
    var text = newText
    var selectionStart = newSelection.first
    var selectionEnd = newSelection.second
    if (newText != oldText) {
        val oldFolds = foldsOf(oldText)
        if (oldFolds.isNotEmpty()) {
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
            for (fold in oldFolds) {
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
    }
    // The selection's ends out of the folds of the text it is in
    val folds = foldsOf(text)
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
    return Triple(text, selectionStart, selectionEnd)
}
