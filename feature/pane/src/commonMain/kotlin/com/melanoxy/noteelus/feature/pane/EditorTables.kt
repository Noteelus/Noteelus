package com.melanoxy.noteelus.feature.pane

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
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.ResolvedTextDirection
import com.melanoxy.noteelus.core.common.getPlatform
import com.melanoxy.noteelus.core.common.isApple
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import com.melanoxy.noteelus.core.notee.NoteeEditorResults
import com.melanoxy.noteelus.core.notee.NoteeEditorShown
import com.melanoxy.noteelus.core.notee.NoteeEditorTableVisual
import com.melanoxy.noteelus.core.notee.NoteeFold
import com.melanoxy.noteelus.core.notee.NoteeFoldWords
import com.melanoxy.noteelus.core.notee.NoteeUnfold
import com.melanoxy.noteelus.core.notee.noteeCompactTableIdentifierFolds
import com.melanoxy.noteelus.core.notee.noteeFoldsOf
import com.melanoxy.noteelus.core.notee.noteeTableDecorFoldsOf
import com.melanoxy.noteelus.core.notee.without
import com.melanoxy.noteelus.core.notee.noteeGuardedEdit
import com.melanoxy.noteelus.core.notee.NoteeResultWay
import com.melanoxy.noteelus.core.notee.NoteeShownResult
import com.melanoxy.noteelus.core.notee.NoteeShownText
import com.melanoxy.noteelus.core.notee.NoteeTableAligner
import com.melanoxy.noteelus.core.notee.NoteeWideTable
import com.melanoxy.noteelus.core.notee.noteeScrollToShow

// The raw editor shows its note's tables with their columns lined up: spaces and dashes on the
// screen that the note does not hold. The caret, the colours and all that is placed by the note's
// offsets go through the way between the note and the text shown

// How the editor shows what the formulas give: after each formula (the owner's choice, 14 November),
// or not at all
enum class EditorResultsWay { After, None }

// The formulas' results as the editor shows them, for the text it holds: after each formula, with an
// arrow.
// The identifiers folded join them: shown in place of the identifier whatever the caret does, before
// the caret at their end
class EditorShownResults(
    private val results: NoteeEditorResults?,
    private val way: EditorResultsWay,
    private val folds: EditorFolds? = null,
) {
    private var lastText: String? = null
    private var lastResults: List<NoteeShownResult> = emptyList()

    // The same list for the same text, which the aligner keeps its work for
    fun resultsFor(text: String): List<NoteeShownResult> {
        if (text === lastText) return lastResults
        val folded = folds?.of(text).orEmpty().map { fold -> NoteeShownResult(fold.start, fold.end, fold.shown, isError = false, isBefore = true, way = NoteeResultWay.Fold) }
        val computed = if (results == null || way == EditorResultsWay.None) emptyList() else results.resultsFor(text).map { result ->
            NoteeShownResult(result.start, result.end, "$RESULT_ARROW${result.text}", result.isError, isBefore = !result.isOpenAtEnd, way = NoteeResultWay.After)
        }
        val found = when {
            folded.isEmpty() -> computed
            computed.isEmpty() -> folded
            else -> (computed + folded).sortedBy { it.start }
        }
        lastText = text
        lastResults = found
        return found
    }
}

// What the editor shows besides the note's text, for one frame: the width its tables are lined up
// for, in columns of its font (0: as typed), the formulas' results, the column each table cut to the
// width is scrolled to, and the styles of the results
class EditorView(
    val columns: Int,
    val results: EditorShownResults,
    private val scrolls: Map<Int, Int>,
    val resultStyle: SpanStyle,
    val errorStyle: SpanStyle,
    val tablePipeStyle: SpanStyle? = null,
    val tableHeaderStyle: SpanStyle? = null,
    val tableVisuals: List<NoteeEditorTableVisual> = emptyList(),
) {
    fun scrollOf(rank: Int): Int = scrolls[rank] ?: 0

    fun resultsFor(text: String): List<NoteeShownResult> = results.resultsFor(text)

    // Whether this view shows a text as the other does
    fun showsAs(other: EditorView): Boolean =
        columns == other.columns && results === other.results && scrolls == other.scrolls &&
            resultStyle == other.resultStyle && errorStyle == other.errorStyle &&
            tablePipeStyle == other.tablePipeStyle && tableHeaderStyle == other.tableHeaderStyle &&
            tableVisuals == other.tableVisuals

    // Whether everything except per-table horizontal scroll offsets matches
    fun sameNonScrollAs(other: EditorView): Boolean =
        columns == other.columns && results === other.results &&
            resultStyle == other.resultStyle && errorStyle == other.errorStyle &&
            tablePipeStyle == other.tablePipeStyle && tableHeaderStyle == other.tableHeaderStyle &&
            tableVisuals == other.tableVisuals
}

// The column each table cut to the editor's width is scrolled to, by its rank among the note's tables.
// The caret moved by a key, a click or what is typed brings its table to it; a wheel or a finger
// scrolls the table under it, and the caret then stays where it is until it moves
class EditorTableScrolls {
    private val columns = HashMap<Int, Int>()

    // Changed by a wheel or a finger, for the editor to be composed again
    var version by mutableIntStateOf(0)
        private set

    private var followedText: String? = null
    private var followedSelection: TextRange? = null
    private var followedView: Any? = null
    private var fraction = 0f
    private var fractionRank = -1

    fun snapshot(): Map<Int, Int> = HashMap(columns)

    // After the text or the selection changed, or what moves the caret's column (the results, which
    // come a moment after a key, or the editor's width): the caret's table scrolled so that the caret
    // shows, a few columns from the edge. columnOf gives the caret's table and its column there
    fun follow(text: String, selection: TextRange, view: Any?, wide: () -> List<NoteeWideTable>, columnOf: (Int) -> Pair<Int, Int>?): Boolean {
        if (selection == followedSelection && view == followedView && text == followedText) return false
        followedText = text
        followedSelection = selection
        followedView = view
        val caret = selection.end
        val table = wide().firstOrNull { caret >= it.start && caret <= it.end } ?: return false
        val (rank, column) = columnOf(caret) ?: return false
        val next = noteeScrollToShow(table.scroll, column, table.columns, table.width)
        if (next == table.scroll) return false
        columns[rank] = next
        return true
    }

    // The table scrolled by a number of columns, the parts of one kept for the next move.
    // Accumulates against the latest stored column so rapid events before recomposition never
    // overwrite each other using a stale table.scroll snapshot.
    fun scrollBy(table: NoteeWideTable, by: Float) {
        if (fractionRank != table.rank) {
            fractionRank = table.rank
            fraction = 0f
        }
        val total = fraction + by
        val whole = total.toInt()
        fraction = total - whole
        if (whole == 0) return
        val current = (columns[table.rank] ?: table.scroll).coerceIn(0, table.maxScroll)
        val next = (current + whole).coerceIn(0, table.maxScroll)
        if (next == current) {
            fraction = 0f
            return
        }
        columns[table.rank] = next
        version++
    }
}

// What stands between a formula and its result, after it
internal const val RESULT_ARROW = " → "

// The identifier a click showed again (the owner's « 1-a », 14 November): its place in the text it
// was shown for, from the start of what the click covers to the end of its fold. It stays shown while
// both ends of the selection are inside it; anything else folds it again, if it is still one
class EditorUnfolded(val text: String, val unfold: NoteeUnfold) {
    // Its place in another text: the one the screen shows a frame behind, or one from elsewhere
    fun unfoldIn(other: String): NoteeUnfold? = if (other === text || other == text) unfold else unfold.across(text, other)

    fun holds(value: TextFieldValue): Boolean = unfoldIn(value.text)?.let { it.holds(value.selection.start) && it.holds(value.selection.end) } == true
}

// The identifiers folded for each text, the last one kept: the field's display, its guard and the
// search read the same folds. The one shown again by a click is left out of what shows
class EditorFolds(
    private val nameOf: (String) -> String?,
    private val words: NoteeFoldWords,
    val unfolded: EditorUnfolded? = null,
    private val foldIdentifiers: Boolean = true,
    private val foldTableDecor: Boolean = false,
) {
    private var lastText: String? = null
    private var lastFolds: List<NoteeFold> = emptyList()

    // Every fold of the text, the one shown again too
    fun all(text: String): List<NoteeFold> {
        if (text === lastText) return lastFolds
        val rawIdFolds = if (foldIdentifiers) noteeFoldsOf(text, nameOf, words) else emptyList()
        val idFolds = if (foldTableDecor && rawIdFolds.isNotEmpty()) noteeCompactTableIdentifierFolds(text, rawIdFolds) else rawIdFolds
        val decorFolds = if (foldTableDecor) noteeTableDecorFoldsOf(text) else emptyList()
        val merged = when {
            decorFolds.isEmpty() -> idFolds
            idFolds.isEmpty() -> decorFolds
            else -> (idFolds + decorFolds.filter { decor ->
                idFolds.none { id -> decor.start < id.end && decor.end > id.start }
            }).sortedBy { it.start }
        }
        lastFolds = merged
        lastText = text
        return lastFolds
    }

    // The folds that show
    fun of(text: String): List<NoteeFold> = all(text).let { folds -> if (unfolded == null) folds else folds.without(unfolded.unfoldIn(text)) }

    fun guarded(old: TextFieldValue, new: TextFieldValue): TextFieldValue = guardedWithUnfold(old, new).first

    // An edit of the field, no identifier cut by it, and its selection out of them, but for the one
    // shown again: an edit in it is as typed. It stays shown while the selection is in it, and the
    // place it is at then comes back; once the selection leaves it, null, and the selection is kept
    // out of every fold the text now has, that one too if it is still an identifier. While a keyboard
    // composes a word its selection is its own, and so is its text unless it cuts an identifier: the
    // keyboard then starts again from the text kept whole
    fun guardedWithUnfold(old: TextFieldValue, new: TextFieldValue): Pair<TextFieldValue, EditorUnfolded?> {
        val unfold = unfolded?.unfoldIn(old.text)
        val guarded = noteeGuardedEdit(old.text, old.selection.start to old.selection.end, new.text, new.selection.start to new.selection.end, ::all, unfold)
        val text = guarded.text
        var start = guarded.selectionStart
        var end = guarded.selectionEnd
        val stays = guarded.unfold?.takeIf { it.holds(start) && it.holds(end) }?.let { EditorUnfolded(text, it) }
        if (unfold != null && stays == null) {
            // Folded again: the selection out of it as out of any other
            val (_, outStart, outEnd) = noteeGuardedEdit(text, start to end, text, start to end, ::all)
            start = outStart
            end = outEnd
        }
        // The same as before when only the caret moved in it, so that nothing shows anew
        val kept = if (stays != null && unfolded != null && stays.text == unfolded.text && stays.unfold == unfolded.unfold) unfolded else stays
        if (new.composition != null && text == new.text) return new to kept
        if (text == new.text && start == new.selection.start && end == new.selection.end) return new to kept
        return TextFieldValue(new.annotatedString.takeIf { text == new.text } ?: AnnotatedString(text), TextRange(start, end)) to kept
    }
}

// The note as the editor shows it for a view. It keeps its last result, so that the field and what
// is placed around it share one shown text
class EditorTablesTransformation(private val aligner: NoteeTableAligner, view: EditorView) : VisualTransformation {
    var view = view
        private set
    private var lastSource: AnnotatedString? = null
    private var lastResult: TransformedText? = null
    private var lastShownText: String? = null
    private var lastEditorShown: NoteeEditorShown? = null

    val maxColumns: Int get() = view.columns

    // The note as the editor shows it, and its tables cut to its width
    fun viewOf(text: String, of: EditorView = view): NoteeEditorShown {
        if (of === view && text === lastShownText) lastEditorShown?.let { return it }
        val computed = aligner.viewOf(text, of.columns, of.resultsFor(text), of::scrollOf)
        if (of === view) {
            lastShownText = text
            lastEditorShown = computed
        }
        return computed
    }

    // The note as the editor shows it, null when it shows it as typed
    fun shownOf(text: String): NoteeShownText? = viewOf(text).shown

    private fun withCachedView(next: EditorView, text: String, shown: NoteeEditorShown): EditorTablesTransformation =
        EditorTablesTransformation(aligner, next).also {
            it.lastShownText = text
            it.lastEditorShown = shown
        }

    // This transformation for another view, or another one when the text would show otherwise. The
    // field keeps one as long as it can: given another, it starts some of its work again, and a click
    // that came at that moment, as the editor appears and learns its width, was lost
    fun forView(next: EditorView, text: String): EditorTablesTransformation {
        if (next.showsAs(view)) return this
        val cached = if (text === lastShownText) lastEditorShown else null
        if (cached != null && view.sameNonScrollAs(next)) {
            val scrollChanged = cached.wideTables.any { t ->
                next.scrollOf(t.rank).coerceIn(0, t.maxScroll) != t.scroll
            }
            if (!scrollChanged) {
                view = next
                return this
            }
            val nextShown = aligner.viewOf(text, next.columns, next.resultsFor(text), next::scrollOf)
            return withCachedView(next, text, nextShown)
        }
        val now = (cached ?: viewOf(text)).shown
        val nextEditorShown = aligner.viewOf(text, next.columns, next.resultsFor(text), next::scrollOf)
        val then = nextEditorShown.shown
        if (now?.text != then?.text || now?.resultsSignature() != then?.resultsSignature()) {
            return withCachedView(next, text, nextEditorShown)
        }
        view = next
        lastShownText = text
        lastEditorShown = nextEditorShown
        return this
    }

    override fun filter(text: AnnotatedString): TransformedText {
        val last = lastResult
        if (last != null && text === lastSource) return last
        val shown = shownOf(text.text)
        val result = if (shown == null) TransformedText(text, OffsetMapping.Identity)
        else TransformedText(
            shownAnnotated(
                source = text,
                shown = shown,
                resultStyle = view.resultStyle,
                errorStyle = view.errorStyle,
                tablePipeStyle = view.tablePipeStyle,
                tableHeaderStyle = view.tableHeaderStyle,
                tableVisuals = view.tableVisuals,
            ),
            EditorShownMapping(shown),
        )
        lastSource = text
        lastResult = result
        return result
    }
}

// Where the results are in a shown text and which are errors, to tell two shown texts apart
private fun NoteeShownText.resultsSignature(): List<Int> = buildList { forEachResult { start, end, isError -> add(start); add(end); add(if (isError) 1 else 0) } }

// The transformation the field holds, kept from one composition to the next
class EditorTablesRef(var current: EditorTablesTransformation)

private class EditorShownMapping(val shown: NoteeShownText) : OffsetMapping {
    override fun originalToTransformed(offset: Int): Int = shown.toShown(offset)
    override fun transformedToOriginal(offset: Int): Int = shown.toNote(offset)
}

// The note's colours, marks and bands on the text shown: a pad at either end of one stays out of
// it, so that a search's background or a cell's colour covers its own text, and a pad inside one
// takes it, as the dashes of a |---| line its muted colour. A result takes its own style over them,
// faint, an error's in the error's colour
fun shownAnnotated(
    source: AnnotatedString,
    shown: NoteeShownText,
    resultStyle: SpanStyle = SpanStyle(),
    errorStyle: SpanStyle = SpanStyle(),
    tablePipeStyle: SpanStyle? = null,
    tableHeaderStyle: SpanStyle? = null,
    tableVisuals: List<NoteeEditorTableVisual> = emptyList(),
): AnnotatedString {
    val builder = AnnotatedString.Builder(shown.shownLength)
    builder.append(shown.text)
    val mapper = shown.rangeMapper()
    fun startOf(start: Int, end: Int) = if (start < end) mapper.startToShown(start) else mapper.toShown(start)
    fun endOf(start: Int, end: Int) = if (start < end) mapper.endToShown(end) else mapper.toShown(start)

    val pipe = tablePipeStyle.takeIf { tableVisuals.isNotEmpty() }
    val sourceText = source.text
    var tableIdx = 0
    var rowIdx = 0
    var lastPipeCheck = -1
    fun isInNonDelimiterTableRow(offset: Int): Boolean {
        if (offset < lastPipeCheck) {
            tableIdx = 0
            rowIdx = 0
        }
        lastPipeCheck = offset
        while (tableIdx < tableVisuals.size && tableVisuals[tableIdx].end < offset) {
            tableIdx++
            rowIdx = 0
        }
        if (tableIdx >= tableVisuals.size) return false
        val table = tableVisuals[tableIdx]
        if (offset < table.start) return false
        val rows = table.rows
        while (rowIdx < rows.size && rows[rowIdx].lineEnd < offset) rowIdx++
        if (rowIdx >= rows.size) return false
        val row = rows[rowIdx]
        return !row.isDelimiter && offset in row.lineStart..row.lineEnd
    }

    for (span in source.spanStyles) {
        val s = startOf(span.start, span.end)
        val e = endOf(span.start, span.end)
        if (span.start < span.end && s >= e) continue
        val item = if (
            pipe != null &&
            span.end == span.start + 1 &&
            span.start < sourceText.length &&
            sourceText[span.start] == '|' &&
            isInNonDelimiterTableRow(span.start)
        ) {
            pipe
        } else {
            span.item
        }
        builder.addStyle(item, s, e)
    }
    for (paragraph in source.paragraphStyles) {
        val s = startOf(paragraph.start, paragraph.end)
        val e = endOf(paragraph.start, paragraph.end)
        if (paragraph.start < paragraph.end && s >= e) continue
        builder.addStyle(paragraph.item, s, e)
    }
    for (mark in source.getStringAnnotations(0, source.length)) {
        builder.addStringAnnotation(mark.tag, mark.item, startOf(mark.start, mark.end), endOf(mark.start, mark.end))
    }
    if (tableHeaderStyle != null && tableVisuals.isNotEmpty()) {
        for (table in tableVisuals) {
            val headerRow = table.rows.firstOrNull { it.isHeader } ?: continue
            val s = mapper.startToShown(headerRow.lineStart)
            val e = mapper.endToShown(headerRow.lineEnd)
            if (e > s) builder.addStyle(tableHeaderStyle, s, e)
        }
    }
    shown.forEachResult { start, end, isError -> builder.addStyle(if (isError) errorStyle else resultStyle, start, end) }
    return builder.toAnnotatedString()
}

// The editor's layout, the shown text's, and the way to it from the note's offsets: what the scroll
// sync, the drop line and the menus read the note's places from
class EditorLayout(val layout: TextLayoutResult, private val shown: NoteeShownText?) {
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
class EditorTableKeys {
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
        // Whether the offset is in a line of a table shown cut to the editor's width
        isCutAt: (text: String, offset: Int) -> Boolean = { _, _ -> false },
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
            // In a line cut to the editor's width, the start and the end of the line, not of what shows
            // of it: the table then scrolls to them
            EditorKeyCommand.LineStart, EditorKeyCommand.LineEnd, EditorKeyCommand.SelectLineStart, EditorKeyCommand.SelectLineEnd -> {
                if (!isCutAt(newest.text, selection.end)) return false
                val text = newest.text
                val to = if (command == EditorKeyCommand.LineStart || command == EditorKeyCommand.SelectLineStart) {
                    var start = selection.end
                    while (start > 0 && text[start - 1] != '\n' && text[start - 1] != '\r') start--
                    start
                } else {
                    var end = selection.end
                    while (end < text.length && text[end] != '\n' && text[end] != '\r') end++
                    end
                }
                val isSelecting = command == EditorKeyCommand.SelectLineStart || command == EditorKeyCommand.SelectLineEnd
                newest.copy(selection = if (isSelecting) TextRange(selection.start, to) else TextRange(to))
            }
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

    // A change of the editor's own made elsewhere, by the help of tables (Tab, Enter): the field does
    // not hold it until the next frame either
    fun changedByTheEditor(value: TextFieldValue) {
        own = value
    }

    // A letter typed while the field does not hold the editor's last change yet goes after that change,
    // by the editor: the field would write it into its older text and lose the change (two Enters at
    // the end of a table then a letter lost both Enters, the suite of 15 November)
    fun onLetterBeforeTheField(event: KeyEvent, newest: TextFieldValue, onValueChange: (TextFieldValue) -> Unit): Boolean {
        if (newest.composition != null || event.type != KeyEventType.Unknown) return false
        if (own?.takeIf { it.text == newest.text && it.selection == newest.selection } == null) return false
        val letter = event.typedLetter() ?: return false
        val selection = newest.selection
        apply(TextFieldValue(newest.text.replaceRange(selection.min, selection.max, letter), TextRange(selection.min + letter.length)), newest, onValueChange)
        return true
    }

    private fun apply(changed: TextFieldValue, newest: TextFieldValue, onValueChange: (TextFieldValue) -> Unit) {
        if (changed.text == newest.text && changed.selection == newest.selection) return
        own = changed
        onValueChange(changed)
    }
}

private enum class EditorKeyCommand {
    WordLeft, WordRight, SelectWordLeft, SelectWordRight, DeletePreviousWord, DeleteNextWord, Up, Down, SelectUp, SelectDown,
    LineStart, LineEnd, SelectLineStart, SelectLineEnd,
}

private val platformOs by lazy { getPlatform().platformOs }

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
    // ↑ and ↓ alone or with ⇧; on a Mac, Ctrl+P and Ctrl+N too. Home and End, for the start and the
    // end of the line
    if (!event.isMetaPressed && !event.isAltPressed && !event.isCtrlPressed) when (key) {
        Key.DirectionUp -> return if (shift) EditorKeyCommand.SelectUp else EditorKeyCommand.Up
        Key.DirectionDown -> return if (shift) EditorKeyCommand.SelectDown else EditorKeyCommand.Down
        Key.MoveHome -> return if (shift) EditorKeyCommand.SelectLineStart else EditorKeyCommand.LineStart
        Key.MoveEnd -> return if (shift) EditorKeyCommand.SelectLineEnd else EditorKeyCommand.LineEnd
        else -> {}
    }
    if (platformOs.isApple) {
        // Cmd+← and Cmd+→, the start and the end of the line
        if (event.isMetaPressed && !event.isAltPressed && !event.isCtrlPressed) return when (key) {
            Key.DirectionLeft -> if (shift) EditorKeyCommand.SelectLineStart else EditorKeyCommand.LineStart
            Key.DirectionRight -> if (shift) EditorKeyCommand.SelectLineEnd else EditorKeyCommand.LineEnd
            else -> null
        }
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
// the cell's own, are taken from the pad first.
//
// A reader that read the text a moment before (a result came since, a table was scrolled, the editor
// got wider) hands back a text that differs from the one shown now in several places, and all that
// stands between the first and the last looks written by it: taken so, the pads, the results and the
// names of the files would go into the note, and what a cut table hides would go out of it. So what
// a reader replaces must be characters of the note, each one shown, and what it takes out no more than
// what was shown: any other text is not taken (null), the note stays as it is
fun editorValueAfterShownEdit(value: TextFieldValue, shown: NoteeShownText, newShown: String): TextFieldValue? {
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
    if (end - start > to - from) return null
    if (inserted.isNotEmpty()) for (place in from until to) if (shown.toNote(place + 1) != shown.toNote(place) + 1) return null
    return TextFieldValue(value.text.replaceRange(start, end, inserted), TextRange(start + inserted.length))
}
