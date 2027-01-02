package com.melanoxy.noteelus.feature.pane

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.input.TextFieldValue
import com.melanoxy.noteelus.core.common.isStaleRemoteSelectionEvent
import com.melanoxy.noteelus.core.common.mapCompositionAcrossDiff
import com.melanoxy.noteelus.core.common.mapRangeAcrossDiff
import com.melanoxy.noteelus.data.notes.repository.noteRepository.NoteePaneFocus
import com.melanoxy.noteelus.data.notes.repository.noteRepository.PaneInsertionTarget
import com.melanoxy.noteelus.core.notee.NoteeRawSlices
import com.melanoxy.noteelus.core.notee.format.LinkEdit
import com.melanoxy.noteelus.core.notee.format.TextAndSelection
import com.melanoxy.noteelus.core.notee.format.linkEdit
import com.melanoxy.noteelus.core.notee.format.withLinkField
import com.melanoxy.noteelus.core.notee.format.withoutLink

// The tag over each group of a shown text the caret steps over as one character: a value, a chip,
// the → of ->, the label of a directive Notee 1 does not know
const val NOTEE_ATOMIC_TAG = "notee-atomic"

// What a text of the pane that is typed in can write into the note: a paragraph in lot 6e, a title,
// an item of a list or a quote in 6f. The shown text and the block come from the same parse
data class NoteeShownEditing(
    // Its lines as the parse saw them, null for a paragraph that is not written yet
    val block: NoteePaneBlock?,
    // Writes what replaces from until to of baseShown, the shown text of base, the block's text when
    // the burst began. expected is what the block holds now, as the last write left it, null for a
    // paragraph not written yet. burst is the token of the burst: its writes are one step of Annuler
    val write: (expected: NoteePaneBlock?, base: String, baseShown: String, from: Int, to: Int, typed: String, burst: Any) -> NoteeShownWritten,
    // Whether the note holds this block now, where it was: a write of the pane that the parse has not
    // read yet, rather than a change made underneath by Annuler, the editor or Drive
    val isInNote: (NoteePaneBlock) -> Boolean,
    val onUndo: () -> Unit,
    val onRedo: () -> Unit,
    // The text has the focus, or has lost it: the item keeps its key while it has it
    val onFocusChange: (hasFocus: Boolean, block: NoteePaneBlock?) -> Unit,
    // A key this kind of text has a rule of its own for, as Enter in a list: given the block as the
    // note holds it now, where the caret is and the text shown. True when it took the key, and the
    // field then writes nothing for it. A rule that rewrote the block and leaves the focus here, as
    // Tab in a list, gives it to wrote. Null for a paragraph, whose keys are all text
    val onKey: ((key: NoteeShownKey, block: NoteePaneBlock?, caret: Int, shown: String, wrote: (NoteePaneBlock) -> Unit) -> Boolean)? = null,
    // What Tab types, as the 4 spaces of a code block. Null leaves Tab to onKey
    val tabText: String? = null,
    // Down on the last line, or Up on the first, of a paragraph beside a picture: a line of its own
    // opened past the picture. True when it took the key. Null where nothing is past the text
    val onArrowOut: ((down: Boolean) -> Boolean)? = null,
    // The focus this text is asked to take once, as the item Enter opened
    val focus: NoteeFocusRequest? = null,
    // The focus a key of this text sent to another text that has not taken it yet, or null: what is
    // typed here meanwhile is held for that text, so that a fast key after Enter lands in the new item
    val focusSentElsewhere: () -> NoteeFocusRequest? = { null },
    // What the toolbar's buttons and Cmd+B, Cmd+I and Cmd+U do in this text while it has the focus
    val toolbar: NoteeShownToolbar? = null,
    // Its lines where the newest reading of the note has them: the pane keeps an item that did not
    // change from one reading to the next, and its lines may have moved
    val blockNow: () -> NoteePaneBlock? = { block },
) {
    // The same lines are the same text to type in, wherever they are in the note: blockNow says
    // where. Everything else counts, so that a reading that changes anything of it is a new one
    override fun equals(other: Any?): Boolean = this === other || other is NoteeShownEditing &&
        block?.text == other.block?.text && write == other.write && isInNote == other.isInNote && onUndo == other.onUndo && onRedo == other.onRedo &&
        onFocusChange == other.onFocusChange && onKey == other.onKey && tabText == other.tabText && onArrowOut == other.onArrowOut &&
        focus == other.focus && focusSentElsewhere == other.focusSentElsewhere && toolbar == other.toolbar && blockNow == other.blockNow

    override fun hashCode(): Int = listOf(block?.text, write, isInNote, onUndo, onRedo, onFocusChange, onKey, tabText, onArrowOut, focus, focusSentElsewhere, toolbar, blockNow).hashCode()
}

// What the toolbar does in a text of the pane (lot 6k), as the view model writes it into the note
data class NoteeShownToolbar(
    val bufferId: Long,
    // Writes what a toolbar function makes of the selection of shown, the text the field shows of the
    // block expected, as one step of Annuler. A function that writes text, as a link, says so: it
    // gets a caret anywhere, and may change what is shown
    val format: (expected: NoteePaneBlock, shown: String, selection: TextRange, writesText: Boolean, function: (TextAndSelection) -> TextAndSelection) -> NoteeShownWritten,
    // Writes the block a toolbar function writes on an empty line, after the block expected. Null
    // for a new paragraph that is not in the note yet
    val insertAfter: (expected: NoteePaneBlock?, function: (TextAndSelection) -> TextAndSelection) -> Unit,
    // Writes a block after the line-th line of the paragraph expected, with asBlock at the end of
    // that line; false when the note no longer holds it so, or the line is its last. Null for a text
    // that is no paragraph
    val insertAfterLine: ((expected: NoteePaneBlock, line: Int, asBlock: (TextAndSelection, Int) -> TextAndSelection) -> Boolean)? = null,
    // Captures an immutable snapshot of where an inserted block/attachment should land at this
    // block and caret line, so async pickers and dialogs still write at the cursor after focus leaves
    val captureInsertionTarget: ((expected: NoteePaneBlock?, line: Int) -> PaneInsertionTarget?)? = null,
    // The text has taken the focus, or lost it: the toolbar acts on it meanwhile
    val onFocus: (focus: NoteePaneFocus, hasFocus: Boolean) -> Unit,
    // Whether the toolbar's marks can be written in it: not in code, where they would be text
    val takesMarks: Boolean = true,
        // The names of the note's fields, whose values its menu writes at the caret
    val fieldNames: () -> List<String> = { emptyList() },
    // Where an offset of the shown text starts in the note
    val sourceOffsetOf: (expected: NoteePaneBlock, shownOffset: Int) -> Int? = { block, _ -> block.start },
    // Where a selection (or collapsed caret) of the shown text maps in the note's source
    val sourceRangeOf: ((expected: NoteePaneBlock, shownRange: TextRange) -> TextRange?)? = null,
    // Unique identifier of this pane text field, and mapping from a note source range to its shown range
    val textKey: String = "",
    val shownRangeOf: (expected: NoteePaneBlock, minSource: Int, maxSource: Int) -> TextRange? = { _, _, _ -> null },
    val shownCaretOf: (expected: NoteePaneBlock, sourceOffset: Int) -> Int? = { _, _ -> null },
    val onCursorChange: (startSource: Int, endSource: Int) -> Unit = { _, _ -> },
    // Rich HTML & lossless raw Notee slice for copying inside this single block, plus inline raw paste.
    val copyHtml: (expected: NoteePaneBlock, shownFrom: Int, shownTo: Int) -> String? = { _, _, _ -> null },
    val copyRaw: (expected: NoteePaneBlock, shownFrom: Int, shownTo: Int) -> String? = { _, _, _ -> null },
    val copySlices: (expected: NoteePaneBlock, shownFrom: Int, shownTo: Int) -> NoteeRawSlices? = { expected, from, to ->
        copyRaw(expected, from, to)?.let { NoteeRawSlices(inlineRaw = it, blockRaw = null) }
    },
    val pasteRaw: (expected: NoteePaneBlock, shown: String, selection: TextRange, rawSource: String) -> NoteeShownWritten = { _, _, _, _ -> NoteeShownWritten.Refused },
    // Writes raw multi-block/block-prefixed Notee source (e.g. "# Title", "> Quote") into an empty
    // or not-yet-written paragraph at its exact placement (top, middle, or section).
    val pasteRawBlock: ((expected: NoteePaneBlock?, rawSource: String) -> Boolean)? = null,
    // True when this text field edits only a part of a block (a list item, callout title/body, or
    // paragraph text segment split by embeds), so full-field block pastes never overwrite siblings.
    val isSubBlock: Boolean = false,
)

// The link field open on a text of the pane: what it edits, and the selection of the shown text it
// was opened on, which the write acts on again
class NoteeShownLinkField(val edit: LinkEdit, val selection: TextRange)

// The keys a kind of text may give a rule of its own: Enter, Backspace at the very start, Tab and
// Shift+Tab. EnterRefused is an Enter its text took as a line end and could not write there: the
// kind gives a line past the text, so that Enter is never lost
enum class NoteeShownKey { Enter, BackspaceAtStart, Tab, ShiftTab, EnterRefused }

// Asks a text of the pane to take the focus once, its caret at caret, the end for Int.MAX_VALUE; or,
// with fromEnd, that many characters before its end: where a text joined to this one begins.
// Each request is its own object, so that the field takes it once
class NoteeFocusRequest(var caret: Int, val selectsAll: Boolean = false, val fromEnd: Boolean = false) {
    // What was typed in the text the focus left before this one took it, typed here once taken
    val held = StringBuilder()
    var isTaken = false
}

// What a write did: Written with the block and the shown text once written, Refused when the note
// would read otherwise than what is seen, Stale when the block is no longer where it was seen
sealed interface NoteeShownWritten {
    // caret is where a function that writes text left it in shown, null for one that keeps the selection
    class Written(val block: NoteePaneBlock, val shown: AnnotatedString, val caret: Int? = null) : NoteeShownWritten
    data object Refused : NoteeShownWritten
    data object Stale : NoteeShownWritten
}

// The keys typed at one caret: the block when they began, its shown text then, and what replaces
// from until to of it. They are written again against that start at each key, as one change, so
// that a $ typed then a letter gets its \ and a burst is one step of Annuler
internal class NoteeShownBurst(
    val base: NoteePaneBlock?,
    val baseShown: String,
    val from: Int,
    val to: Int,
    val typed: String,
    val token: Any,
)

// What a text of the pane holds while it is typed in, apart from Compose: what it shows, what it
// last wrote, the burst being typed and the text being composed by an input method
class NoteeShownTextEditor(
    private var shown: AnnotatedString,
    private var block: NoteePaneBlock?,
    var editing: NoteeShownEditing,
) {
    // What the field shows, composing text in
    var value by mutableStateOf(TextFieldValue(shown, TextRange(shown.length)))
        private set

    // The text as written, without what is being composed
    private var committed = value

    val committedText: String
        get() = committed.text

    // The block the note holds for what committed shows, as the last write or read left it
    private var expected: NoteePaneBlock? = block

    val expectedBlock: NoteePaneBlock?
        get() {
            catchUp()
            return expected
        }

    private var burst: NoteeShownBurst? = null

    private var hasLocalWriteAhead = false

    private val recentRemoteBeforeTexts = ArrayDeque<String>()

    private fun recordRemoteBeforeText(text: String) {
        if (recentRemoteBeforeTexts.lastOrNull() == text) return
        if (recentRemoteBeforeTexts.size >= 8) recentRemoteBeforeTexts.removeFirst()
        recentRemoteBeforeTexts.addLast(text)
    }

    private val isComposing get() = value.composition != null

    // The request of another text this one holds typed text for, until that text takes it
    var holdsFor by mutableStateOf<NoteeFocusRequest?>(null)
        private set

    // The text as the pane shows it once it has no focus: what was last written until the parse
    // has read it, so that nothing flashes back when the focus goes. shown and editing are those of
    // the reading being composed, which the editor may not have been told of yet. Once the pane has read
    // the note again, it shows it as it reads it, two paragraphs typed in one as two items
    fun restText(shown: AnnotatedString, editing: NoteeShownEditing): AnnotatedString {
        val written = expected
        val parseVersion = editing.block?.textVersion ?: 0L
        val parseIsOlder = if (written != null) {
            if (written.textVersion == 0L || parseVersion == 0L) editing === editingAtLastWrite
            else parseVersion < written.textVersion
        } else {
            false
        }
        val isAhead = hasLocalWriteAhead && parseIsOlder && written != null && committed.text != shown.text && editing.isInNote(written)
        return if (isAhead) committed.annotatedString else shown
    }

    // The reading of the note the last write was made on
    private var editingAtLastWrite: NoteeShownEditing? = null

    init {
        editing.focus?.let { startAt(it.caret, it.selectsAll, it.fromEnd) }
    }

    // A click put the caret there, out of any value it falls in
    fun startAt(offset: Int, selectsAll: Boolean = false, fromEnd: Boolean = false) {
        catchUp()
        val caret = (if (fromEnd) committed.text.length - offset else offset).coerceIn(0, committed.text.length)
        committed = committed.copy(selection = if (selectsAll) TextRange(0, committed.text.length) else TextRange(snapped(caret, caret)))
        value = committed
        burst = null
    }

    // A Shift+click or drag selected from start to end inside this text
    fun selectRange(start: Int, end: Int) {
        catchUp()
        val raw = TextRange(start.coerceIn(0, committed.text.length), end.coerceIn(0, committed.text.length))
        committed = committed.copy(selection = snappedSelection(raw, raw))
        value = committed
        burst = null
    }

    // A new parse of the note. While a text is composed, nothing it shows changes, though an
    // unchanged block's shifted start offset is kept up to date.
    fun onRead(shown: AnnotatedString, block: NoteePaneBlock?, editing: NoteeShownEditing) {
        this.shown = shown
        this.block = block
        this.editing = editing
        if (isComposing) {
            val written = expected
            if (block != null && written != null && block.text == written.text) {
                hasLocalWriteAhead = false
                expected = block
            }
        } else {
            followTheNote()
        }
    }

    // A text the pane kept from one reading of the note to the next is not read again, and its lines
    // may have moved: before it writes or acts, it reads where the newest reading has them, as that
    // reading would have told it
    private fun catchUp() {
        val now = editing.blockNow()
        if (now !== block && now?.text == block?.text) onRead(shown, now, editing)
    }

    private fun followTheNote() {
        val written = expected
        val parseVersion = block?.textVersion ?: 0L
        val isLocalAheadOfParse = hasLocalWriteAhead && written != null && (
            block == null || written.textVersion == 0L || parseVersion == 0L || parseVersion < written.textVersion
        )
        when {
            // The note holds what is shown: the item may have moved, and its values may have changed
            block != null && written != null && block!!.text == written.text -> {
                hasLocalWriteAhead = false
                expected = block
                if (shown.text == committed.text) {
                    committed = committed.copy(annotatedString = shown)
                    value = committed
                } else {
                    takeTheNote()
                }
            }
            // The parse is behind the pane's own local writes
            isLocalAheadOfParse && editing.isInNote(written) -> Unit
            // The block changed underneath: Annuler, the editor, Drive, or a LAN peer
            else -> takeTheNote()
        }
    }

    // Shows the note's text again, preserving the caret around remote insertions/deletions
    private fun takeTheNote() {
        expected = block
        hasLocalWriteAhead = false
        burst = null
        val oldText = committed.text
        if (oldText != shown.text) recordRemoteBeforeText(oldText)
        val mapped = mapRangeAcrossDiff(oldText, shown.text, committed.selection)
        val nextSelection = snappedSelection(committed.selection, mapped)
        committed = TextFieldValue(shown, nextSelection)
        value = committed
    }

    fun onUndoOrRedo() {
        burst = null
        recentRemoteBeforeTexts.clear()
    }

    // What the toolbar acts on while this text has the focus: one object, so that a text that lost
    // the focus never clears what another one took
    val toolbarFocus: NoteePaneFocus = object : NoteePaneFocus {
        override val bufferId get() = editing.toolbar?.bufferId ?: -1L
        override fun format(function: (TextAndSelection) -> TextAndSelection) = formatSelection(function)
        override fun insertAfter(function: (TextAndSelection) -> TextAndSelection) {
            catchUp()
            editing.toolbar?.insertAfter?.invoke(expected, function)
        }
        override fun insertAtCaretLine(asBlock: (TextAndSelection, Int) -> TextAndSelection, onAnEmptyLine: (TextAndSelection) -> TextAndSelection) {
            catchUp()
            val block = expected
            // A paragraph shows its lines as the note holds them: the caret's line is the note's
            val shown = committed.text
            val caret = committed.selection.max.coerceIn(0, shown.length)
            val line = (0 until caret).count { shown[it] == '\n' }
            val atLine = editing.toolbar?.insertAfterLine
            if (block == null || atLine == null || !atLine(block, line, asBlock)) insertAfter(onAnEmptyLine)
        }
        override fun link() = openLinkField()
        override fun searchStartOffset(): Int? {
            catchUp()
            val block = expected ?: return null
            return editing.toolbar?.sourceOffsetOf?.invoke(block, committed.selection.min) ?: block.start
        }
        override fun flushAndOffset(): Int? {
            onFocusLost()
            return searchStartOffset()
        }
        override fun flushAndSelectionRange(): TextRange? {
            onFocusLost()
            catchUp()
            val block = expected ?: return null
            val tb = editing.toolbar ?: return TextRange(block.start)
            val sel = committed.selection
            val len = committed.text.length
            val clamped = TextRange(sel.min.coerceIn(0, len), sel.max.coerceIn(0, len))
            tb.sourceRangeOf?.invoke(block, clamped)?.let { return it }
            val startSrc = tb.sourceOffsetOf(block, clamped.min) ?: block.start
            if (clamped.collapsed) return TextRange(startSrc)
            val endSrc = tb.sourceOffsetOf(block, clamped.max) ?: startSrc
            return TextRange(minOf(startSrc, endSrc), maxOf(startSrc, endSrc))
        }
        override fun captureInsertionTarget(): PaneInsertionTarget? {
            onFocusLost()
            catchUp()
            val shown = committed.text
            val caret = committed.selection.max.coerceIn(0, shown.length)
            val line = (0 until caret).count { shown[it] == '\n' }
            return editing.toolbar?.captureInsertionTarget?.invoke(expected, line)
        }
    }

    // ---- THE LINK FIELD ----

    // The link field open on this text, or null: what it edits, and the selection it was opened on
    var linkField by mutableStateOf<NoteeShownLinkField?>(null)
        private set

    // Opens the link field on the selection, or on the link the caret is in, unless no link can be
    // made of it. What it edits is read as the write will read it, from the block's own text: the
    // function writes nothing and only looks
    fun openLinkField(selection: TextRange? = null) {
        if (isComposing) onValueChange(value.copy(composition = null))
        val target = selection ?: committed.selection
        linkField = linkEditAt(target)?.let { NoteeShownLinkField(it, target) }
        burst = null
    }

    // What the link field would edit at this selection of the shown text, or null
    fun linkEditAt(selection: TextRange): LinkEdit? {
        catchUp()
        val toolbar = editing.toolbar ?: return null
        val block = expected ?: return null
        var edit: LinkEdit? = null
        toolbar.format(block, committed.text, selection, true) { text -> edit = text.linkEdit(); text }
        return edit
    }

    // The link's menu, Modifier le lien: the field opens on that link, its text selected
    fun editLinkAt(selection: TextRange) {
        committed = committed.copy(selection = selection)
        value = committed
        openLinkField(selection)
    }

    fun closeLinkField() {
        linkField = null
    }

    // Writes the link of the open field, one step of Annuler, the caret after it. False when it
    // would not read as a link, and the field stays open
    fun writeLink(label: String, address: String): Boolean {
        val field = linkField ?: return false
        val written = writeWithFunction(field.selection, writesText = true) { text ->
            text.linkEdit()?.let { text.withLinkField(it, label, address) } ?: text
        }
        if (written || field.edit.link != null && field.edit.label == label && field.edit.address == address) linkField = null
        return linkField == null
    }

    // Takes the link at this selection of the shown text away, its text kept
    fun removeLink(selection: TextRange) {
        writeWithFunction(selection, writesText = false) { text -> text.linkEdit()?.let { text.withoutLink(it) } ?: text }
    }

    private fun writeWithFunction(selection: TextRange, writesText: Boolean, function: (TextAndSelection) -> TextAndSelection): Boolean {
        catchUp()
        val toolbar = editing.toolbar ?: return false
        val block = expected ?: return false
        return when (val result = toolbar.format(block, committed.text, selection, writesText, function)) {
            is NoteeShownWritten.Written -> {
                expected = result.block
                editingAtLastWrite = editing
                hasLocalWriteAhead = true
                recentRemoteBeforeTexts.clear()
                burst = null
                val caret = result.caret?.coerceIn(0, result.shown.length)
                committed = TextFieldValue(result.shown, if (writesText && caret != null) TextRange(caret) else selection)
                value = committed
                true
            }
            NoteeShownWritten.Refused -> false
            NoteeShownWritten.Stale -> { takeTheNote(); false }
        }
    }

    // ---- THE MENU OF THE TEXT (row R) ----

    // The menu of a right click opens on this text: what it pastes or cuts is a step of Annuler of
    // its own, apart from the letters typed before it
    fun endTheBurst() {
        burst = null
    }

    // The selection a right click opened the menu on: its entries act on it, whatever the press did
    fun formatAt(selection: TextRange, function: (TextAndSelection) -> TextAndSelection) {
        catchUp()
        if (selection.max <= committed.text.length && committed.selection != selection) {
            committed = committed.copy(selection = selection)
            value = committed
        }
        formatSelection(function)
    }

    // Writes a value or a formula at the caret, as one step of Annuler, the caret after it: the
    // first of sources, given the character after the caret, that reads as one value there with the
    // text around it read as before. False when none does, and nothing is written
    fun writeAt(selection: TextRange, sources: (next: Char?) -> List<String>): Boolean =
        writeWithFunction(selection, writesText = true) { text ->
            noteeValueWrittenAt(text, sources(text.text.getOrNull(text.selection.max))) ?: text
        }

    // Whether the caret is in a word, or just after one, where the toolbar's Code wraps it. A value
    // shown is no word: its source would show in the code
    fun isInAWord(selection: TextRange): Boolean {
        val shown = committed.text
        val at = selection.min.coerceIn(0, shown.length)
        val values = atomics()
        fun isLetter(index: Int) = shown.getOrNull(index)?.isLetterOrDigit() == true && values.none { index in it }
        return isLetter(at) || isLetter(at - 1)
    }

    // The card that asks for a formula, open on the selection it writes at, or null
    var formulaField by mutableStateOf<TextRange?>(null)
        private set

    fun openFormulaField(selection: TextRange) {
        if (isComposing) onValueChange(value.copy(composition = null))
        formulaField = selection
        burst = null
    }

    fun closeFormulaField() {
        formulaField = null
    }

    // Enter in the card: ${formula} at its selection, one step of Annuler. A formula that would not
    // read as one, empty or with a } or a line end, writes nothing and the card stays open
    fun writeFormula(formula: String): Boolean {
        val at = formulaField ?: return false
        val trimmed = formula.trim()
        if (trimmed.isEmpty() || trimmed.any { it == '}' || it == '\n' || it == '\r' }) return false
        if (writeAt(at) { listOf("\${$trimmed}") }) formulaField = null
        return formulaField == null
    }

    // A toolbar function on the selection, or on the word at the caret. The text shows the same once
    // written, in its new styles at once, and the selection stays on the same words. The next key
    // starts a new burst, so that it is written on the formatted text
    fun formatSelection(function: (TextAndSelection) -> TextAndSelection) {
        val toolbar = editing.toolbar ?: return
        // A phone's keyboard composes the word under a tapped caret: it is written as it is first
        if (isComposing) onValueChange(value.copy(composition = null))
        catchUp()
        val block = expected ?: return
        when (val result = toolbar.format(block, committed.text, committed.selection, false, function)) {
            is NoteeShownWritten.Written -> {
                expected = result.block
                editingAtLastWrite = editing
                hasLocalWriteAhead = true
                recentRemoteBeforeTexts.clear()
                burst = null
                committed = TextFieldValue(result.shown, committed.selection)
                value = committed
            }
            NoteeShownWritten.Refused -> Unit
            NoteeShownWritten.Stale -> takeTheNote()
        }
    }

    // The focus went: what was being composed is written as it is
    fun onFocusLost() {
        if (isComposing) onValueChange(value.copy(composition = null))
        burst = null
    }

    // Pastes lossless raw inline Notee source at the given selection (when compatible with this block).
    fun pasteRaw(rawSource: String, selection: TextRange = committed.selection): Boolean {
        if (isComposing) onValueChange(value.copy(composition = null))
        catchUp()
        val toolbar = editing.toolbar ?: return false
        val block = expected ?: return false
        return when (val result = toolbar.pasteRaw(block, committed.text, selection, rawSource)) {
            is NoteeShownWritten.Written -> {
                expected = result.block
                editingAtLastWrite = editing
                hasLocalWriteAhead = true
                recentRemoteBeforeTexts.clear()
                burst = null
                val caret = (result.caret ?: committed.selection.max).coerceIn(0, result.shown.length)
                committed = TextFieldValue(result.shown, TextRange(caret))
                value = committed
                true
            }
            NoteeShownWritten.Refused -> false
            NoteeShownWritten.Stale -> { takeTheNote(); false }
        }
    }

    // A key's rule rewrote the block this text is in, its text the same: the next key writes into
    // the block as written, before the pane has read it
    fun onKeyWrote(block: NoteePaneBlock) {
        expected = block
        editingAtLastWrite = editing
        hasLocalWriteAhead = true
        recentRemoteBeforeTexts.clear()
        burst = null
    }

    // Types what was held for request here, once: in the text that took the focus, or in the one
    // that held it when the focus never came
    fun typeHeld(request: NoteeFocusRequest) {
        if (holdsFor === request) holdsFor = null
        if (request.isTaken) return
        request.isTaken = true
        val text = request.held.toString().replace("\r\n", "\n").replace('\r', '\n')
        request.held.clear()
        // Each line end on its own, as the key it was, so that Enter keeps its rule and the letters
        // around it are not refused with it. Those after it are held for the text it opens
        var start = 0
        text.forEachIndexed { index, char ->
            if (char == '\n') {
                if (index > start) typeAtSelection(text.substring(start, index))
                typeAtSelection("\n")
                start = index + 1
            }
        }
        if (start < text.length) typeAtSelection(text.substring(start))
    }

    // The request of the text a tap gave the caret to, which has not taken the focus yet: what is
    // typed here meanwhile is held for it, as for a text a key sent the focus to
    var tappedElsewhere: () -> NoteeFocusRequest? = { null }

    private fun heldElsewhere(): NoteeFocusRequest? =
        (editing.focusSentElsewhere() ?: tappedElsewhere())?.takeIf { !it.isTaken }

    // Enter pressed in this text, as a key: held for the text the focus was sent to and has not
    // reached yet, or given to the rule its kind has for it. True when it is taken so, and the field
    // then types no line end: one it typed would stay in what it holds until it is drawn again, and
    // come back with the next key. False leaves it to the field, which types a line end
    fun enterKey(): Boolean {
        catchUp()
        val elsewhere = heldElsewhere()
        if (elsewhere != null) {
            elsewhere.held.append('\n')
            holdsFor = elsewhere
            burst = null
            return true
        }
        val onKey = editing.onKey ?: return false
        if (!onKey(NoteeShownKey.Enter, expected, committed.selection.max, committed.text, ::onKeyWrote)) return false
        burst = null
        return true
    }

    // Types text over the selection, as a key would
    fun typeAtSelection(text: String) {
        catchUp()
        val selection = committed.selection
        val changed = TextFieldValue(committed.text.replaceRange(selection.min, selection.max, text), TextRange(selection.min + text.length))
        if (changed.text == committed.text) {
            val snapped = snappedSelection(committed.selection, changed.selection)
            if (snapped != committed.selection) burst = null
            committed = committed.copy(selection = snapped)
            value = committed
            if (!isComposing) followTheNote()
            return
        }
        write(changed)
    }

    fun onValueChange(changed: TextFieldValue, baseText: String = committed.text) {
        catchUp()
        val isStaleRemoteSelection = changed.text != committed.text && (
            changed.text == baseText ||
                recentRemoteBeforeTexts.any { isStaleRemoteSelectionEvent(committed, changed, it) }
            )
        if (changed.composition != null) {
            if (isStaleRemoteSelection) {
                val mappedSel = mapRangeAcrossDiff(changed.text, committed.text, changed.selection)
                val selection = snappedSelection(committed.selection, mappedSel)
                val mappedComp = mapCompositionAcrossDiff(changed.text, committed.text, changed.composition)
                if (selection != committed.selection) burst = null
                committed = committed.copy(selection = selection)
                value = committed.copy(composition = mappedComp)
                return
            }
            // Shown in the styles around it, never written until it is committed
            value = changed.copy(annotatedString = restyled(changed.text, changed.selection.min))
            return
        }
        if (changed.text == committed.text || isStaleRemoteSelection) {
            val targetSelection = if (changed.text == committed.text) {
                changed.selection
            } else {
                mapRangeAcrossDiff(changed.text, committed.text, changed.selection)
            }
            val selection = snappedSelection(committed.selection, targetSelection)
            if (selection != committed.selection) burst = null
            committed = committed.copy(selection = selection)
            value = committed
            if (!isComposing) followTheNote()
            return
        }
        write(changed)
    }

    private fun write(changed: TextFieldValue) {
        val old = committed.text
        val (editStart, editEnd, typed) = editOf(old, changed.text, changed.selection.min)
        // A key's rule sent the focus to another text, which the pane has not drawn yet: what is
        // typed until then goes there, and nothing here. A line end alone is not held: the field
        // may hand the Enter its rule took once more, and that one must not reach the new text
        val elsewhere = heldElsewhere()
        val isText = typed.any { it != '\n' && it != '\r' }
        if (elsewhere != null && editStart == editEnd && isText) {
            elsewhere.held.append(typed)
            holdsFor = elsewhere
            burst = null
            value = committed
            return
        }
        // Enter comes as a typed line end, as a phone's keyboard gives it: a kind with a rule for
        // it writes what the rule says, and the field writes nothing. Also handle Gboard IME commits
        // that arrive as "word\n" in a single onValueChange while composing.
        val trailingNl = when {
            typed.endsWith("\r\n") -> "\r\n"
            typed.endsWith("\n") -> "\n"
            typed.endsWith("\r") -> "\r"
            else -> null
        }
        if (trailingNl != null && typed.length > trailingNl.length && editing.onKey != null) {
            val prefix = typed.dropLast(trailingNl.length)
            if (prefix.none { it == '\n' || it == '\r' }) {
                write(TextFieldValue(old.substring(0, editStart) + prefix + old.substring(editEnd), TextRange(editStart + prefix.length)))
                if (editing.onKey?.invoke(NoteeShownKey.Enter, expected, committed.selection.max, committed.text, ::onKeyWrote) == true) {
                    burst = null
                    value = committed
                    return
                }
                typeAtSelection("\n")
                return
            }
        }
        val isEnter = editStart == editEnd && (typed == "\n" || typed == "\r\n" || typed == "\r")
        if (isEnter && editing.onKey?.invoke(NoteeShownKey.Enter, expected, editStart, old, ::onKeyWrote) == true) {
            burst = null
            value = committed
            return
        }
        // A value is deleted whole: a key that cuts into one takes all of it
        var a = editStart
        var b = editEnd
        if (a < b) atomics().forEach { range ->
            if (a > range.first && a <= range.last) a = range.first
            if (b > range.first && b <= range.last) b = range.last + 1
        }
        val current = burst
        val burstEnd = current?.let { it.from + it.typed.length }
        val next = if (current != null && burstEnd != null && a <= burstEnd && b >= current.from) {
            val from = minOf(current.from, a)
            val to = current.to + maxOf(0, b - burstEnd)
            val newText = old.substring(0, a) + typed + old.substring(b)
            val end = maxOf(burstEnd, b) - (b - a) + typed.length
            NoteeShownBurst(current.base, current.baseShown, from, to, newText.substring(from, end), current.token)
        } else {
            NoteeShownBurst(expected, old, a, b, typed, Any())
        }
        var activeBurst = next
        var result = editing.write(expected, activeBurst.base?.text ?: "", activeBurst.baseShown, activeBurst.from, activeBurst.to, activeBurst.typed, activeBurst.token)
        // Mid-burst write interrupted by a peer's remote edit on the same block: retry once as a
        // fresh single-step edit against expected so the writer can rebase cleanly without duplicating
        // earlier characters of the burst.
        if (result == NoteeShownWritten.Stale && expected != null && activeBurst.base?.text != expected?.text) {
            activeBurst = NoteeShownBurst(expected, old, a, b, typed, Any())
            result = editing.write(expected, expected!!.text, old, a, b, typed, activeBurst.token)
        }
        // Single-line blocks (Title, ListItem, CalloutTitle, DetailsLabel) refuse newlines: when
        // pasting text containing line breaks or a trailing newline, collapse line breaks into
        // single spaces instead of silently dropping the paste.
        if (result == NoteeShownWritten.Refused && !isEnter && typed.any { it == '\n' || it == '\r' }) {
            val collapsed = collapseSingleLinePaste(typed)
            if (collapsed.isNotEmpty() || a < b) {
                val fallbackBurst = NoteeShownBurst(expected, old, a, b, collapsed, Any())
                val retry = editing.write(expected, expected?.text ?: "", old, a, b, collapsed, fallbackBurst.token)
                if (retry is NoteeShownWritten.Written) {
                    activeBurst = fallbackBurst
                    result = retry
                }
            }
        }
        when (val written = result) {
            is NoteeShownWritten.Written -> {
                // The caret just after what was typed: what follows it is as it was. A line end
                // typed in a note of \r\n is two characters there; rebased writes supply their own caret.
                val caret = written.caret ?: (written.shown.length - (old.length - b))
                expected = written.block
                editingAtLastWrite = editing
                hasLocalWriteAhead = true
                recentRemoteBeforeTexts.clear()
                burst = if (written.caret != null) {
                    null
                } else {
                    // A writer may give back less than was typed (the space an item cannot start with goes
                    // with the key that would leave it there): never a negative count
                    val shownTyped = (written.shown.length - (activeBurst.baseShown.length - (activeBurst.to - activeBurst.from))).coerceAtLeast(0)
                    NoteeShownBurst(activeBurst.base, activeBurst.baseShown, activeBurst.from, activeBurst.to, written.shown.substring(activeBurst.from, activeBurst.from + shownTyped), activeBurst.token)
                }
                committed = TextFieldValue(written.shown, TextRange(caret.coerceIn(0, written.shown.length)))
                value = committed
            }
            // Nothing is written: the text stays as it was, and the next key starts a new burst. An
            // Enter its text cannot take is given to its kind, which opens a line past it
            NoteeShownWritten.Refused -> {
                burst = null
                value = committed
                if (isEnter) editing.onKey?.invoke(NoteeShownKey.EnterRefused, expected, editStart, old, ::onKeyWrote)
            }
            NoteeShownWritten.Stale -> takeTheNote()
        }
    }

    // The groups the caret steps over, in the text as written
    private fun atomics(): List<IntRange> =
        committed.annotatedString.getStringAnnotations(NOTEE_ATOMIC_TAG, 0, committed.text.length).map { it.start until it.end }

    // A caret out of the value it falls in, on the side it came from, or the nearest one after a click
    private fun snapped(caret: Int, from: Int): Int {
        val range = atomics().firstOrNull { caret > it.first && caret <= it.last } ?: return caret
        val start = range.first
        val end = range.last + 1
        return when {
            from <= start -> end
            from >= end -> start
            caret - start <= end - caret -> start
            else -> end
        }
    }

    private fun snappedSelection(old: TextRange, new: TextRange): TextRange {
        if (new.collapsed) return TextRange(snapped(new.start, old.end))
        // Each end of a selection goes out of a value away from the other end
        fun out(end: Int, other: Int): Int {
            val range = atomics().firstOrNull { end > it.first && end <= it.last } ?: return end
            return if (end > other) range.last + 1 else range.first
        }
        return TextRange(out(new.start, new.end), out(new.end, new.start))
    }

    // Composing text in the styles of the character before it, the rest as written
    private fun restyled(text: String, caret: Int): AnnotatedString {
        val old = committed.annotatedString
        val (a, b, typed) = editOf(old.text, text, caret)
        if (b - a == old.length && typed.length == text.length) return AnnotatedString(text)
        return buildAnnotatedString {
            append(old.subSequence(0, a))
            val start = length
            append(typed)
            if (a > 0) old.spanStyles.filter { it.start < a && it.end >= a }.forEach { addStyle(it.item, start, length) }
            append(old.subSequence(b, old.length))
        }
    }
}

private val MULTI_LINE_BREAK_REGEX = Regex("\n+")

internal fun collapseSingleLinePaste(text: String): String =
    text.replace("\r\n", "\n").replace('\r', '\n').trim('\n').replace(MULTI_LINE_BREAK_REGEX, " ")

// The one change from old to new: from until to of old replaced by the text typed. caret is where the
// field put the caret in new, at the end of what was typed, so that a letter typed among the same
// letters is placed where it was typed
fun editOf(old: String, new: String, caret: Int): Triple<Int, Int, String> {
    val after = new.length - caret
    if (caret in 0..new.length && after <= old.length && old.endsWith(new.substring(caret))) {
        val to = old.length - after
        var from = 0
        while (from < to && from < caret && old[from] == new[from]) from++
        return Triple(from, to, new.substring(from, caret))
    }
    var from = 0
    while (from < old.length && from < new.length && old[from] == new[from]) from++
    var end = 0
    while (end < old.length - from && end < new.length - from && old[old.length - 1 - end] == new[new.length - 1 - end]) end++
    return Triple(from, old.length - end, new.substring(from, new.length - end))
}
