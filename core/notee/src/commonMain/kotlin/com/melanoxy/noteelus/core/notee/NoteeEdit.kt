package com.melanoxy.noteelus.core.notee

// One change the rendered pane writes into a block of the note: its text from start until end
// replaced by text, in the offsets of the block's own text
data class NoteeEdit(val start: Int, val end: Int, val text: String)

// Whether these edits, sorted by their start, each stay inside a text of this length without
// overlapping, so that they can be written one after the other
fun List<NoteeEdit>.areApartWithin(length: Int): Boolean {
    var after = 0
    forEach { edit ->
        if (edit.start < after || edit.end < edit.start || edit.end > length) return false
        after = edit.end
    }
    return true
}

// The text with these edits written, the last one first so that the offsets of the others hold
fun String.withNoteeEdits(edits: List<NoteeEdit>): String =
    edits.sortedBy { it.start }.asReversed().fold(this) { text, edit -> text.replaceRange(edit.start, edit.end, edit.text) }
