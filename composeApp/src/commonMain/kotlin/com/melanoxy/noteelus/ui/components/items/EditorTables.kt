package com.melanoxy.noteelus.ui.components.items

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.utf16CodePoint
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.ResolvedTextDirection
import com.melanoxy.noteelus.PlatformOs
import com.melanoxy.noteelus.getPlatform
import com.melanoxy.noteelus.notee.NoteeShownText
import com.melanoxy.noteelus.notee.NoteeTableAligner

// The raw editor shows its note's tables with their columns lined up: spaces and dashes on the
// screen that the note does not hold. The caret, the colours and all that is placed by the note's
// offsets go through the way between the note and the text shown

// The tables lined up for a width of the editor, in columns of its font, none for 0. It keeps its
// last result, so that the field and what is placed around it share one shown text
internal class EditorTablesTransformation(private val aligner: NoteeTableAligner, maxColumns: Int) : VisualTransformation {
    var maxColumns = maxColumns
        private set
    private var lastSource: AnnotatedString? = null
    private var lastResult: TransformedText? = null

    // The note as the editor shows it, null when nothing is padded
    fun shownOf(text: String, columns: Int = maxColumns): NoteeShownText? = if (columns <= 0) null else aligner.shownOf(text, columns)

    // This transformation for another width, or another one when the text would show otherwise. The
    // field keeps one as long as it can: given another, it starts some of its work again, and a click
    // that came at that moment, as the editor appears and learns its width, was lost
    fun forColumns(columns: Int, text: String): EditorTablesTransformation {
        if (columns == maxColumns) return this
        if (shownOf(text)?.text != shownOf(text, columns)?.text) return EditorTablesTransformation(aligner, columns)
        maxColumns = columns
        return this
    }

    override fun filter(text: AnnotatedString): TransformedText {
        val last = lastResult
        if (last != null && text === lastSource) return last
        val shown = shownOf(text.text)
        val result = if (shown == null) TransformedText(text, OffsetMapping.Identity) else TransformedText(shownAnnotated(text, shown), EditorShownMapping(shown))
        lastSource = text
        lastResult = result
        return result
    }
}

// The transformation the field holds, kept from one composition to the next
internal class EditorTablesRef(var current: EditorTablesTransformation)

private class EditorShownMapping(val shown: NoteeShownText) : OffsetMapping {
    override fun originalToTransformed(offset: Int): Int = shown.toShown(offset)
    override fun transformedToOriginal(offset: Int): Int = shown.toNote(offset)
}

// The note's colours, marks and bands on the text shown: a pad at either end of one stays out of
// it, so that a search's background or a cell's colour covers its own text, and a pad inside one
// takes it, as the dashes of a |---| line its muted colour
internal fun shownAnnotated(source: AnnotatedString, shown: NoteeShownText): AnnotatedString {
    val builder = AnnotatedString.Builder(shown.shownLength)
    builder.append(shown.text)
    fun startOf(start: Int, end: Int) = if (start < end) shown.startToShown(start) else shown.toShown(start)
    fun endOf(start: Int, end: Int) = if (start < end) shown.endToShown(end) else shown.toShown(start)
    for (span in source.spanStyles) builder.addStyle(span.item, startOf(span.start, span.end), endOf(span.start, span.end))
    for (paragraph in source.paragraphStyles) builder.addStyle(paragraph.item, startOf(paragraph.start, paragraph.end), endOf(paragraph.start, paragraph.end))
    for (mark in source.getStringAnnotations(0, source.length)) {
        builder.addStringAnnotation(mark.tag, mark.item, startOf(mark.start, mark.end), endOf(mark.start, mark.end))
    }
    return builder.toAnnotatedString()
}

// The editor's layout, the shown text's, and the way to it from the note's offsets: what the scroll
// sync, the drop line and the menus read the note's places from
class EditorLayout internal constructor(val layout: TextLayoutResult, private val shown: NoteeShownText?) {
    // The length of the note this layout shows
    val noteLength: Int = shown?.noteLength ?: layout.layoutInput.text.length

    fun toShown(offset: Int): Int = (shown?.toShown(offset) ?: offset).coerceIn(0, layout.layoutInput.text.length)
    fun toNote(offset: Int): Int = shown?.toNote(offset) ?: offset

    fun lineForOffset(offset: Int): Int = layout.getLineForOffset(toShown(offset))
    fun lineStart(line: Int): Int = toNote(layout.getLineStart(line))
}

// ---- THE KEYS THE EDITOR TAKES ----

// The field's own way for some keys reads a place of the text shown as a place of the note: the
// words (Alt+arrows on a Mac, Ctrl+arrows elsewhere, and the keys that delete a word) move to the end
// of the note or stay put near the pads, and ↑ or ↓ onto a shorter line puts the caret as many
// characters further as there are pads before it. While tables are padded the editor takes those
// keys, the field's way kept on the text shown and back on the note's offsets.
//
// A key read the text the field was last composed with, which is a frame behind the keys: a letter
// typed and an Alt+⌫ before the next frame, or an arrow held faster than the frames, met the text
// without the letter, or the caret where it was before the last arrow. These keys read the newest
// value instead, the session's own, laid out again when the field has not laid it out yet. A change
// of the editor's own is not in the text the field holds until the next frame: a letter typed before
// it goes after it, by the editor too, instead of into the field's older text
internal class EditorTableKeys {
    // The x the caret keeps over ↑ and ↓, and the selection it was kept for: any other move forgets it
    private var column: Float? = null
    private var columnFor: TextRange? = null

    // The editor's last change, until the field is composed with it
    private var own: TextFieldValue? = null

    // The field has been composed with the newest value: it holds the editor's changes
    fun composed() {
        own = null
    }

    // True when the key was the editor's. newest is the session's value, shownOf the way it is shown,
    // layoutOf its layout, noteLayoutOf a layout of the note's text alone, for its words
    fun onKey(
        event: KeyEvent,
        newest: TextFieldValue,
        shownOf: (String) -> NoteeShownText?,
        layoutOf: (NoteeShownText, AnnotatedString) -> TextLayoutResult,
        noteLayoutOf: (String) -> TextLayoutResult,
        onValueChange: (TextFieldValue) -> Unit,
    ): Boolean {
        if (newest.composition != null) return false
        val pending = own?.takeIf { it.text == newest.text && it.selection == newest.selection } != null
        if (pending && event.type == KeyEventType.Unknown) {
            val letter = event.typedLetter() ?: return false
            val selection = newest.selection
            apply(TextFieldValue(newest.text.replaceRange(selection.min, selection.max, letter), TextRange(selection.min + letter.length)), newest, onValueChange)
            return true
        }
        if (event.type != KeyEventType.KeyDown) return false
        val command = editorKeyCommandOf(event) ?: return false
        val selection = newest.selection
        val changed = when (command) {
            EditorKeyCommand.Up, EditorKeyCommand.Down, EditorKeyCommand.SelectUp, EditorKeyCommand.SelectDown -> {
                val shown = shownOf(newest.text) ?: NoteeShownText(newest.text, emptyList())
                val layout = layoutOf(shown, newest.annotatedString)
                val lines = if (command == EditorKeyCommand.Up || command == EditorKeyCommand.SelectUp) -1 else 1
                val keptColumn = column?.takeIf { columnFor == selection }
                val (to, x) = lineJumpOffset(layout, shown, selection.end, lines, keptColumn)
                val moved = if (command == EditorKeyCommand.Up || command == EditorKeyCommand.Down) TextRange(to) else TextRange(selection.start, to)
                column = x
                columnFor = moved
                newest.copy(selection = moved)
            }
            else -> {
                val layout = noteLayoutOf(newest.text)
                val isLtr = layout.getParagraphDirection(selection.end.coerceIn(0, layout.layoutInput.text.length)) != ResolvedTextDirection.Rtl
                fun previous() = previousWordOffset(layout, selection.end)
                fun next() = nextWordOffset(layout, selection.end)
                when (command) {
                    EditorKeyCommand.WordLeft -> newest.copy(selection = TextRange(if (isLtr) previous() else next()))
                    EditorKeyCommand.WordRight -> newest.copy(selection = TextRange(if (isLtr) next() else previous()))
                    EditorKeyCommand.SelectWordLeft -> newest.copy(selection = TextRange(selection.start, if (isLtr) previous() else next()))
                    EditorKeyCommand.SelectWordRight -> newest.copy(selection = TextRange(selection.start, if (isLtr) next() else previous()))
                    EditorKeyCommand.DeletePreviousWord -> if (!selection.collapsed) newest.without(selection.min, selection.max) else newest.without(previous(), selection.end)
                    else -> if (!selection.collapsed) newest.without(selection.min, selection.max) else newest.without(selection.end, next())
                }
            }
        }
        apply(changed, newest, onValueChange)
        return true
    }

    private fun apply(changed: TextFieldValue, newest: TextFieldValue, onValueChange: (TextFieldValue) -> Unit) {
        if (changed.text == newest.text && changed.selection == newest.selection) return
        own = changed
        onValueChange(changed)
    }
}

private enum class EditorKeyCommand { WordLeft, WordRight, SelectWordLeft, SelectWordRight, DeletePreviousWord, DeleteNextWord, Up, Down, SelectUp, SelectDown }

private val isApple by lazy { getPlatform().platformOs.let { it == PlatformOs.MAC || it == PlatformOs.IOS } }

// A letter a window's key typed event brings, as the field types it: none for a control character,
// nor with Cmd or Ctrl, which make a shortcut
private fun KeyEvent.typedLetter(): String? {
    val code = utf16CodePoint
    if (code < 0x20 || code == 0x7F || isMetaPressed || isCtrlPressed) return null
    return code.toChar().toString()
}

// The keys the field's own key mapping gives to words and to lines, those of the number pad too
private fun editorKeyCommandOf(event: KeyEvent): EditorKeyCommand? {
    val shift = event.isShiftPressed
    val key = when (event.key) {
        Key.NumPadDirectionUp -> Key.DirectionUp
        Key.NumPadDirectionDown -> Key.DirectionDown
        Key.NumPadDirectionLeft -> Key.DirectionLeft
        Key.NumPadDirectionRight -> Key.DirectionRight
        Key.NumPadDelete -> Key.Delete
        else -> event.key
    }
    // ↑ and ↓ alone or with ⇧; on a Mac, Ctrl+P and Ctrl+N too
    if (!event.isMetaPressed && !event.isAltPressed && !event.isCtrlPressed) when (key) {
        Key.DirectionUp -> return if (shift) EditorKeyCommand.SelectUp else EditorKeyCommand.Up
        Key.DirectionDown -> return if (shift) EditorKeyCommand.SelectDown else EditorKeyCommand.Down
        else -> {}
    }
    if (isApple) {
        if (event.isMetaPressed) return null
        if (event.isCtrlPressed && !event.isAltPressed) return when (key) {
            Key.P -> if (shift) EditorKeyCommand.SelectUp else EditorKeyCommand.Up
            Key.N -> if (shift) EditorKeyCommand.SelectDown else EditorKeyCommand.Down
            else -> null
        }
        if (event.isCtrlPressed && event.isAltPressed) return when (key) {
            Key.F -> if (shift) EditorKeyCommand.SelectWordRight else EditorKeyCommand.WordRight
            Key.B -> if (shift) EditorKeyCommand.SelectWordLeft else EditorKeyCommand.WordLeft
            else -> null
        }
        if (!event.isAltPressed) return null
        return when (key) {
            Key.DirectionLeft -> if (shift) EditorKeyCommand.SelectWordLeft else EditorKeyCommand.WordLeft
            Key.DirectionRight -> if (shift) EditorKeyCommand.SelectWordRight else EditorKeyCommand.WordRight
            Key.Backspace -> EditorKeyCommand.DeletePreviousWord
            Key.Delete -> EditorKeyCommand.DeleteNextWord
            else -> null
        }
    }
    if (!event.isCtrlPressed || event.isMetaPressed) return null
    return when (key) {
        Key.DirectionLeft -> if (shift) EditorKeyCommand.SelectWordLeft else EditorKeyCommand.WordLeft
        Key.DirectionRight -> if (shift) EditorKeyCommand.SelectWordRight else EditorKeyCommand.WordRight
        Key.Backspace -> if (shift) null else EditorKeyCommand.DeletePreviousWord
        Key.Delete -> if (shift) null else EditorKeyCommand.DeleteNextWord
        else -> null
    }
}

// Where ↑ or ↓ puts the caret from this offset of the note, as the field finds it on the text shown,
// and the x it keeps: the line above or below at that x, its end when it is shorter, the start of the
// note above the first line and its end below the last. The field's own way gave a line's end in the
// text shown as an offset of the note
internal fun lineJumpOffset(layout: TextLayoutResult, shown: NoteeShownText, from: Int, lines: Int, column: Float?): Pair<Int, Float> {
    val at = shown.toShown(from).coerceIn(0, layout.layoutInput.text.length)
    val x = column ?: layout.getCursorRect(at).left
    val target = layout.getLineForOffset(at) + lines
    if (target < 0) return 0 to x
    if (target >= layout.lineCount) return shown.noteLength to x
    val isLtr = layout.getParagraphDirection(at) != ResolvedTextDirection.Rtl
    if ((isLtr && x >= layout.getLineRight(target)) || (!isLtr && x <= layout.getLineLeft(target))) {
        return shown.toNote(layout.getLineEnd(target, visibleEnd = true)) to x
    }
    return shown.toNote(layout.getOffsetForPosition(Offset(x, layout.getLineBottom(target) - 1))) to x
}

// The end of the next word after this offset, as the field finds it, on a layout of the note itself:
// the words are the note's, whatever the pads around them. Read on the text shown, the spaces of a pad
// made words of their own, and the caret stopped in an empty cell where it does not on the note
internal fun nextWordOffset(noteLayout: TextLayoutResult, from: Int): Int {
    val length = noteLayout.layoutInput.text.length
    var at = from
    while (at < length) {
        val word = noteLayout.getWordBoundary(at)
        if (word.end > at) return word.end
        at++
    }
    return length
}

// The start of the word before this offset, the same way
internal fun previousWordOffset(noteLayout: TextLayoutResult, from: Int): Int {
    val length = noteLayout.layoutInput.text.length
    var at = from
    while (at > 0) {
        val word = noteLayout.getWordBoundary(at.coerceAtMost(length))
        if (word.start < at) return word.start
        at--
    }
    return 0
}

// The text from start to end taken out, the caret where it was
private fun TextFieldValue.without(start: Int, end: Int): TextFieldValue {
    if (start >= end) return copy(selection = TextRange(start))
    return TextFieldValue(text = text.removeRange(start, end), selection = TextRange(start))
}

// ---- WHAT A SCREEN READER WRITES ----

// The field tells a screen reader the text shown, its pads in, and a reader that types or deletes
// hands the whole text shown back with its change: the change alone goes into the note, at the note's
// offsets, and a pad it took out was never in the note. Spaces taken out of a run of spaces, a pad and
// the cell's own, are taken from the pad first
internal fun editorValueAfterShownEdit(value: TextFieldValue, shown: NoteeShownText, newShown: String): TextFieldValue {
    val old = shown.text
    var prefix = 0
    val most = minOf(old.length, newShown.length)
    while (prefix < most && old[prefix] == newShown[prefix]) prefix++
    var suffix = 0
    while (suffix < most - prefix && old[old.length - 1 - suffix] == newShown[newShown.length - 1 - suffix]) suffix++
    var from = prefix
    var to = old.length - suffix
    val inserted = newShown.substring(prefix, newShown.length - suffix)
    if (inserted.isEmpty()) {
        // The same characters taken out further left, while they repeat: the place that takes the
        // fewest of the note's own
        fun noteCharacters(start: Int, end: Int) = shown.toNote(end) - shown.toNote(start)
        val end = old.length - suffix
        var shift = 1
        while (shift <= prefix && old[prefix - shift] == old[end - shift]) {
            if (noteCharacters(prefix - shift, end - shift) < noteCharacters(from, to)) {
                from = prefix - shift
                to = end - shift
            }
            shift++
        }
    }
    val start = shown.toNote(from)
    val end = maxOf(start, shown.toNote(to))
    return TextFieldValue(value.text.replaceRange(start, end, inserted), TextRange(start + inserted.length))
}
