package com.melanoxy.noteelus.ui.components.items

import androidx.compose.ui.input.key.Key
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

// ---- WORDS ----

// Alt+arrows on a Mac, Ctrl+arrows elsewhere, and the keys that delete a word: the field's own way
// reads a place of the text shown against the note's length, and moves to the end of the note or
// stays put near the pads. While tables are padded the editor moves the caret itself, the field's
// way kept: the same words, read on the text shown, and back on the note's offsets. True when the
// key was one of them
internal fun editorWordKey(
    event: KeyEvent,
    value: TextFieldValue,
    layoutOf: () -> TextLayoutResult?,
    shown: NoteeShownText,
    onValueChange: (TextFieldValue) -> Unit,
): Boolean {
    if (event.type != KeyEventType.KeyDown || value.composition != null) return false
    val command = wordCommandOf(event) ?: return false
    // The text not laid out yet, for a frame at most: the key is dropped rather than read on another
    // text, where the field's own way could delete to the end of the note
    val layout = layoutOf() ?: return true
    val selection = value.selection
    val isLtr = layout.getParagraphDirection(shown.toShown(selection.end).coerceIn(0, layout.layoutInput.text.length)) == ResolvedTextDirection.Ltr
    fun previous() = previousWordOffset(layout, shown, selection.end)
    fun next() = nextWordOffset(layout, shown, selection.end)
    val changed = when (command) {
        WordCommand.Left -> value.copy(selection = TextRange(if (isLtr) previous() else next()))
        WordCommand.Right -> value.copy(selection = TextRange(if (isLtr) next() else previous()))
        WordCommand.SelectLeft -> value.copy(selection = TextRange(selection.start, if (isLtr) previous() else next()))
        WordCommand.SelectRight -> value.copy(selection = TextRange(selection.start, if (isLtr) next() else previous()))
        WordCommand.DeletePrevious -> if (!selection.collapsed) value.without(selection.min, selection.max) else value.without(previous(), selection.end)
        WordCommand.DeleteNext -> if (!selection.collapsed) value.without(selection.min, selection.max) else value.without(selection.end, next())
    }
    if (changed != value) onValueChange(changed)
    return true
}

private enum class WordCommand { Left, Right, SelectLeft, SelectRight, DeletePrevious, DeleteNext }

private val isApple by lazy { getPlatform().platformOs.let { it == PlatformOs.MAC || it == PlatformOs.IOS } }

// The keys the field's own key mapping gives to words
private fun wordCommandOf(event: KeyEvent): WordCommand? {
    val shift = event.isShiftPressed
    if (isApple) {
        if (event.isMetaPressed) return null
        if (event.isCtrlPressed && event.isAltPressed) return when (event.key) {
            Key.F -> if (shift) WordCommand.SelectRight else WordCommand.Right
            Key.B -> if (shift) WordCommand.SelectLeft else WordCommand.Left
            else -> null
        }
        if (event.isCtrlPressed || !event.isAltPressed) return null
        return when (event.key) {
            Key.DirectionLeft -> if (shift) WordCommand.SelectLeft else WordCommand.Left
            Key.DirectionRight -> if (shift) WordCommand.SelectRight else WordCommand.Right
            Key.Backspace -> WordCommand.DeletePrevious
            Key.Delete -> WordCommand.DeleteNext
            else -> null
        }
    }
    if (!event.isCtrlPressed || event.isMetaPressed) return null
    return when (event.key) {
        Key.DirectionLeft -> if (shift) WordCommand.SelectLeft else WordCommand.Left
        Key.DirectionRight -> if (shift) WordCommand.SelectRight else WordCommand.Right
        Key.Backspace -> if (shift) null else WordCommand.DeletePrevious
        Key.Delete -> if (shift) null else WordCommand.DeleteNext
        else -> null
    }
}

// The end of the next word after this offset of the note, as the field finds it, on the text shown:
// a word end that goes back to the same offset, the end of a pad, is passed by
internal fun nextWordOffset(layout: TextLayoutResult, shown: NoteeShownText, from: Int): Int {
    val length = layout.layoutInput.text.length
    var at = shown.toShown(from)
    while (at < length) {
        val word = layout.getWordBoundary(at)
        if (word.end <= at) {
            at++
            continue
        }
        val to = shown.toNote(word.end)
        if (to > from) return to
        at = word.end
    }
    return shown.noteLength
}

// The start of the word before this offset of the note, the same way
internal fun previousWordOffset(layout: TextLayoutResult, shown: NoteeShownText, from: Int): Int {
    val length = layout.layoutInput.text.length
    var at = shown.toShown(from)
    while (at > 0) {
        val word = layout.getWordBoundary(minOf(at, length - 1))
        if (word.start >= at) {
            at--
            continue
        }
        val to = shown.toNote(word.start)
        if (to < from) return to
        at = word.start
    }
    return 0
}

// The text from start to end taken out, the caret where it was
private fun TextFieldValue.without(start: Int, end: Int): TextFieldValue {
    if (start >= end) return copy(selection = TextRange(start))
    return TextFieldValue(text = text.removeRange(start, end), selection = TextRange(start))
}
