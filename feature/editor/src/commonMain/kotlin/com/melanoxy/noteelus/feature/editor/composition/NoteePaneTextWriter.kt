package com.melanoxy.noteelus.feature.editor.composition

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextRange
import com.melanoxy.noteelus.core.common.mapOffsetAcrossDiff
import com.melanoxy.noteelus.data.notes.repository.noteRepository.EditKind
import com.melanoxy.noteelus.data.notes.repository.noteRepository.NoteEditorSession
import com.melanoxy.noteelus.core.notee.NoteeBlock
import com.melanoxy.noteelus.core.notee.NoteeEdit
import com.melanoxy.noteelus.core.notee.NoteePaneText
import com.melanoxy.noteelus.core.notee.NoteeShownValue
import com.melanoxy.noteelus.core.notee.format.TextAndSelection
import com.melanoxy.noteelus.core.notee.noteeChangeOf
import com.melanoxy.noteelus.core.notee.noteePaneFormatEditOf
import com.melanoxy.noteelus.core.notee.noteePaneRawPasteEditOf
import com.melanoxy.noteelus.core.notee.noteePaneTextEditOf
import com.melanoxy.noteelus.core.notee.parseNoteeBlocks
import com.melanoxy.noteelus.core.notee.parseNoteeInline
import com.melanoxy.noteelus.feature.pane.NoteePaneBlock
import com.melanoxy.noteelus.feature.pane.NoteeShownKey
import com.melanoxy.noteelus.feature.pane.NoteeShownWritten
import com.melanoxy.noteelus.feature.pane.replaceKeepingSelection
import com.melanoxy.noteelus.feature.pane.resolveRemoteEditedBlock
import com.melanoxy.noteelus.feature.pane.typed
import com.melanoxy.noteelus.feature.pane.writeIntoResolvedBlockOfNoteWithVersion

// The notes last read for the kind check: a burst reads the same note before each key
internal class PaneBlocksCache(private val maxEntries: Int = 3) {
    private val parsed = ArrayDeque<Pair<String, List<NoteeBlock>>>()

    fun blocksOf(note: String): List<NoteeBlock> {
        parsed.firstOrNull { it.first == note }?.let { return it.second }
        val blocks = parseNoteeBlocks(note)
        parsed.addFirst(note to blocks)
        while (parsed.size > maxEntries) parsed.removeLast()
        return blocks
    }
}

// What the titles, items, quotes, callouts, section titles and code bodies of the pane write into
// the note, each in its own kind of block (lot 6f). Called on the main thread, where the keys are
class NoteePaneTextWriter(private val session: NoteEditorSession) {

    private val blocksCache = PaneBlocksCache()

    // Writes into the block what replaces from until to of baseShown, the text that base, the block
    // when the burst began, showed, if the note still holds expected there. Each key of a burst is
    // written again against base, in the note as it was then, as one change
    fun write(
        bufferId: Long,
        kind: NoteePaneText,
        expected: NoteePaneBlock?,
        base: String,
        baseShown: String,
        from: Int,
        to: Int,
        typed: String,
        burst: Any,
        valueOf: (String) -> NoteeShownValue,
        styled: (String) -> AnnotatedString,
    ): NoteeShownWritten {
        if (expected == null) return NoteeShownWritten.Stale
        val text = kind.linesOf(base)?.textOf(base) ?: return NoteeShownWritten.Stale
        // A burst begun on another reading of the values: what it saw is not what the note shows
        if ((if (kind.isPlain) text else parseNoteeInline(text, valueOf).text) != baseShown) return NoteeShownWritten.Stale
        var result: NoteeShownWritten = NoteeShownWritten.Stale
        val written = session.writeIntoResolvedBlockOfNoteWithVersion(bufferId, expected, kind = EditKind.FieldKeys, burst = burst) { note, resolved, current ->
            val baseNote = note.substring(0, resolved.start) + base + note.substring(resolved.start + current.length)
            val edit = noteePaneTextEditOf(baseNote, resolved.start, base, kind, from, to, typed, valueOf, blocksCache::blocksOf)
            if (edit == null) {
                result = NoteeShownWritten.Refused
                return@writeIntoResolvedBlockOfNoteWithVersion null
            }
            val (block, newText) = edit
            result = NoteeShownWritten.Written(NoteePaneBlock(resolved.start, block, session.currentRemoteRevision()), styled(newText))
            listOf(noteeChangeOf(current, block).let { NoteeEdit(it.start, it.end, it.text) })
        }
        return when (val r = result) {
            is NoteeShownWritten.Written -> if (written == null) NoteeShownWritten.Stale else NoteeShownWritten.Written(
                r.block.withTextVersion(written.second),
                r.shown,
                r.caret,
            )
            NoteeShownWritten.Stale -> {
                if (written == null && expected.text == base && session.currentRemoteRevision() > expected.revision) {
                    writeRebasedOnRemote(bufferId, kind, expected, baseShown, from, to, typed, burst, valueOf, styled)
                } else {
                    NoteeShownWritten.Stale
                }
            }
            else -> r
        }
    }

    private fun writeRebasedOnRemote(
        bufferId: Long,
        kind: NoteePaneText,
        expected: NoteePaneBlock,
        baseShown: String,
        from: Int,
        to: Int,
        typed: String,
        burst: Any,
        valueOf: (String) -> NoteeShownValue,
        styled: (String) -> AnnotatedString,
    ): NoteeShownWritten {
        var result: NoteeShownWritten = NoteeShownWritten.Stale
        var editedOffset: Int? = null
        val committedVersion = session.editAndGetTextVersion(bufferId, EditKind.FieldKeys, burst) { value ->
            result = NoteeShownWritten.Stale
            editedOffset = null
            val note = value.text
            val resolved = session.resolveRemoteEditedBlock(bufferId, note, expected, kind = kind, blocksOf = blocksCache::blocksOf)
                ?: return@editAndGetTextVersion value
            val (remoteBlock, current, effectiveKind) = resolved
            val targetKind = effectiveKind ?: return@editAndGetTextVersion value
            val remoteText = targetKind.linesOf(current)?.textOf(current) ?: return@editAndGetTextVersion value
            val remoteShown = if (targetKind.isPlain) remoteText else parseNoteeInline(remoteText, valueOf).text
            val mappedFrom = mapOffsetAcrossDiff(baseShown, remoteShown, from)
            val mappedTo = mapOffsetAcrossDiff(baseShown, remoteShown, to)
            val rebasedFrom = minOf(mappedFrom, mappedTo)
            val rebasedTo = maxOf(mappedFrom, mappedTo)
            val edit = noteePaneTextEditOf(note, remoteBlock.start, current, targetKind, rebasedFrom, rebasedTo, typed, valueOf, blocksCache::blocksOf)
            if (edit == null) {
                result = NoteeShownWritten.Refused
                return@editAndGetTextVersion value
            }
            val (newBlock, newText) = edit
            val styledNew = styled(newText)
            val caret = (styledNew.length - (remoteShown.length - rebasedTo)).coerceIn(0, styledNew.length)
            val change = noteeChangeOf(current, newBlock)
            val resultValue = value.replaceKeepingSelection(remoteBlock.start + change.start, remoteBlock.start + change.end, change.text)
            editedOffset = (remoteBlock.start + change.start + change.text.length).coerceIn(0, resultValue.text.length)
            result = NoteeShownWritten.Written(
                NoteePaneBlock(remoteBlock.start, newBlock, session.currentRemoteRevision()),
                styledNew,
                caret = caret,
            )
            resultValue
        }
        if (result is NoteeShownWritten.Written && editedOffset != null) {
            session.recordPaneEdit(bufferId, editedOffset!!)
        }
        return when (val r = result) {
            is NoteeShownWritten.Written -> if (committedVersion == null) NoteeShownWritten.Stale else NoteeShownWritten.Written(
                r.block.withTextVersion(committedVersion),
                r.shown,
                r.caret,
            )
            else -> r
        }
    }

    // Writes what a toolbar function makes of the selection of shown, the text the block expected
    // shows, if the note still holds that block: one step of Annuler (lot 6k). kind is null for a
    // paragraph, which gives writing its lines before the note is written, as it does for a key
    fun format(
        bufferId: Long,
        kind: NoteePaneText?,
        expected: NoteePaneBlock,
        shown: String,
        selection: TextRange,
        function: (TextAndSelection) -> TextAndSelection,
        valueOf: (String) -> NoteeShownValue,
        styled: (String) -> AnnotatedString,
        writing: (NoteePaneBlock) -> Unit = {},
        writesText: Boolean = false,
    ): NoteeShownWritten {
        // Code is typed as it is: a mark there would be text
        if (kind?.isPlain == true) return NoteeShownWritten.Refused
        var result: NoteeShownWritten = NoteeShownWritten.Stale
        val written = session.writeIntoResolvedBlockOfNoteWithVersion(bufferId, expected, kind = EditKind.Step) { note, resolved, current ->
            val text = if (kind == null) current else kind.linesOf(current)?.textOf(current)
            // What the field shows is not what the note shows: it takes the note's text again
            if (text == null || parseNoteeInline(text, valueOf).text != shown) return@writeIntoResolvedBlockOfNoteWithVersion null
            val edit = noteePaneFormatEditOf(note, resolved.start, current, kind, selection, function, valueOf, blocksCache::blocksOf, writesText)
            if (edit == null) {
                result = NoteeShownWritten.Refused
                return@writeIntoResolvedBlockOfNoteWithVersion null
            }
            val (block, newText, caret) = edit
            result = NoteeShownWritten.Written(NoteePaneBlock(resolved.start, block, session.currentRemoteRevision()).also(writing), styled(newText), caret)
            listOf(noteeChangeOf(current, block).let { NoteeEdit(it.start, it.end, it.text) })
        }
        return when (val r = result) {
            is NoteeShownWritten.Written -> if (written == null) NoteeShownWritten.Stale else NoteeShownWritten.Written(
                r.block.withTextVersion(written.second),
                r.shown,
                r.caret,
            )
            else -> r
        }
    }

    // Pastes raw inline Notee source copied from the rendered view into this block, preserving
    // inline formatting and making the paste one Undo step. Returns Refused when multi-block or incompatible.
    fun pasteRaw(
        bufferId: Long,
        kind: NoteePaneText?,
        expected: NoteePaneBlock,
        shown: String,
        selection: TextRange,
        rawSource: String,
        valueOf: (String) -> NoteeShownValue,
        styled: (String) -> AnnotatedString,
        writing: (NoteePaneBlock) -> Unit = {},
    ): NoteeShownWritten {
        if (kind?.isPlain == true || rawSource.isEmpty()) return NoteeShownWritten.Refused
        var result: NoteeShownWritten = NoteeShownWritten.Stale
        val written = session.writeIntoResolvedBlockOfNoteWithVersion(bufferId, expected, kind = EditKind.Step) { note, resolved, current ->
            val text = if (kind == null) current else kind.linesOf(current)?.textOf(current)
            if (text == null || parseNoteeInline(text, valueOf).text != shown) return@writeIntoResolvedBlockOfNoteWithVersion null
            val edit = noteePaneRawPasteEditOf(note, resolved.start, current, kind, selection.min, selection.max, rawSource, valueOf, blocksCache::blocksOf)
            if (edit == null) {
                result = NoteeShownWritten.Refused
                return@writeIntoResolvedBlockOfNoteWithVersion null
            }
            val (block, newText, caret) = edit
            result = NoteeShownWritten.Written(NoteePaneBlock(resolved.start, block, session.currentRemoteRevision()).also(writing), styled(newText), caret)
            listOf(noteeChangeOf(current, block).let { NoteeEdit(it.start, it.end, it.text) })
        }
        return when (val r = result) {
            is NoteeShownWritten.Written -> if (written == null) NoteeShownWritten.Stale else NoteeShownWritten.Written(
                r.block.withTextVersion(written.second),
                r.shown,
                r.caret,
            )
            else -> r
        }
    }
}

// The text a block of this kind shows in the pane, with its styles and its values, tagged where the
// caret steps over a value, or null when the block holds no such text
internal fun noteePaneTextOf(kind: NoteePaneText, block: String, styled: (String) -> AnnotatedString): AnnotatedString? =
    kind.linesOf(block)?.textOf(block)?.let(styled)

// The rule of a kind of text for one of its keys: given the key, the block as the note holds it now,
// where the caret is and the text shown. True when it took the key
internal typealias NoteeShownKeys = (key: NoteeShownKey, block: NoteePaneBlock?, caret: Int, shown: String, wrote: (NoteePaneBlock) -> Unit) -> Boolean
