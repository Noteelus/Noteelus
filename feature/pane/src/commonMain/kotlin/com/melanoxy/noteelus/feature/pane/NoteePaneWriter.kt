package com.melanoxy.noteelus.feature.pane

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import com.melanoxy.noteelus.data.notes.repository.noteRepository.EditKind
import com.melanoxy.noteelus.data.notes.repository.noteRepository.NoteEditorSession
import com.melanoxy.noteelus.core.notee.NoteeBlock
import com.melanoxy.noteelus.core.notee.NoteeEdit
import com.melanoxy.noteelus.core.notee.NoteePaneText
import com.melanoxy.noteelus.core.notee.areApartWithin
import com.melanoxy.noteelus.core.notee.isNoteeLineEnd
import com.melanoxy.noteelus.core.notee.isNoteeLineStart
import com.melanoxy.noteelus.core.notee.isNoteeOfANewerVersion
import com.melanoxy.noteelus.core.notee.noteeListOf
import com.melanoxy.noteelus.core.notee.readNoteeCallout

// The whole lines of the note that one item of the pane writes into: where they start, and their
// text as the parse saw them
class NoteePaneBlock(val start: Int, val text: String, val revision: Long = 0L, val textVersion: Long = 0L) {
    fun withTextVersion(version: Long): NoteePaneBlock =
        if (textVersion == version) this else NoteePaneBlock(start, text, revision, version)
}

// The block of the note from start to the end of the line that holds end
fun noteePaneBlockOf(note: String, start: Int, end: Int, revision: Long = 0L, textVersion: Long = 0L): NoteePaneBlock {
    var lineEnd = end
    while (!isNoteeLineEnd(note, lineEnd)) lineEnd++
    return NoteePaneBlock(start, note.substring(start, lineEnd), revision, textVersion)
}

fun NoteEditorSession.resolveBlock(
    bufferId: Long,
    note: String,
    block: NoteePaneBlock,
    owned: IntRange?,
): Pair<NoteePaneBlock, String>? {
    currentBlockOf(note, block, owned)?.let { return block to it }
    val shifted = mapOffsetSince(bufferId, block.revision, block.start, biasRight = true)
    if (shifted != block.start) {
        val moved = NoteePaneBlock(shifted, block.text, currentRemoteRevision(), block.textVersion)
        currentBlockOf(note, moved, owned)?.let { return moved to it }
    }
    return null
}

// Locates the same block in `note` after a remote peer edited inside it (or inside another item of
// the same list), returning the live block, its raw text, and the effective kind (with updated list
// item index if peers inserted/removed earlier items). Returns null for local edits or deleted blocks.
fun NoteEditorSession.resolveRemoteEditedBlock(
    bufferId: Long,
    note: String,
    block: NoteePaneBlock,
    kind: NoteePaneText?,
    blocksOf: (String) -> List<NoteeBlock>,
): Triple<NoteePaneBlock, String, NoteePaneText?>? {
    val remoteRev = currentRemoteRevision()
    if (remoteRev <= block.revision || isNoteeOfANewerVersion(note)) return null
    val blocks = blocksOf(note)

    if (kind is NoteePaneText.ListItem) {
        val oldList = noteeListOf(block.text) ?: return null
        val oldItem = oldList.items.getOrNull(kind.index) ?: return null
        val oldFirstRange = kind.linesOf(block.text)?.ranges?.firstOrNull() ?: return null
        val oldItemLineStart = block.start + oldItem.start
        val oldTextStart = block.start + oldFirstRange.start
        val mappedItemLineStart = mapOffsetSince(bufferId, block.revision, oldItemLineStart, biasRight = true).coerceIn(0, note.length)
        val mappedTextStart = mapOffsetSince(bufferId, block.revision, oldTextStart, biasRight = true).coerceIn(0, note.length)
        val found = findRemoteTargetBlock(note, blocks, mappedItemLineStart, kind) as? NoteeBlock.ItemList ?: return null
        val current = note.substring(found.start, found.end)
        val newIdx = found.items.indexOfFirst { item ->
            item.start == mappedItemLineStart ||
                (mappedItemLineStart in item.start..item.end &&
                    (item.start until mappedItemLineStart).all { idx -> note[idx] == ' ' || note[idx] == '\t' })
        }.takeIf { it >= 0 } ?: return null
        val effectiveKind = NoteePaneText.ListItem(newIdx)
        val newFirstRange = effectiveKind.linesOf(current)?.ranges?.firstOrNull() ?: return null
        if (mappedTextStart < found.start + newFirstRange.start) return null
        return Triple(NoteePaneBlock(found.start, current, remoteRev, block.textVersion), current, effectiveKind)
    }

    if (block.text.isNotEmpty()) {
        val startBiasLeft = mapOffsetSince(bufferId, block.revision, block.start, biasRight = false)
        val endBiasLeft = mapOffsetSince(bufferId, block.revision, block.start + block.text.length, biasRight = false)
        if (endBiasLeft <= startBiasLeft) return null
    }
    val shiftedStart = mapOffsetSince(bufferId, block.revision, block.start, biasRight = true).coerceIn(0, note.length)
    val found = findRemoteTargetBlock(note, blocks, shiftedStart, kind) ?: return null
    val matchesKind = when (kind) {
        null -> found is NoteeBlock.Paragraph
        NoteePaneText.Title -> found is NoteeBlock.Title
        NoteePaneText.Quote -> found is NoteeBlock.Quote && readNoteeCallout(found.text) == null
        NoteePaneText.CalloutTitle, NoteePaneText.CalloutBody -> found is NoteeBlock.Quote && readNoteeCallout(found.text) != null
        NoteePaneText.DetailsLabel -> found is NoteeBlock.Container
        NoteePaneText.Code -> found is NoteeBlock.Code
        is NoteePaneText.ListItem -> false
        is NoteePaneText.ParagraphSegment -> found is NoteeBlock.Paragraph
    }
    if (!matchesKind) return null
    val current = if (kind == NoteePaneText.DetailsLabel) {
        noteePaneBlockOf(note, found.start, found.start, remoteRev, block.textVersion).text
    } else {
        note.substring(found.start, found.end)
    }
    if (kind != null && kind.linesOf(current) == null) return null
    return Triple(NoteePaneBlock(found.start, current, remoteRev, block.textVersion), current, kind)
}

private fun findRemoteTargetBlock(
    note: String,
    blocks: List<NoteeBlock>,
    offset: Int,
    kind: NoteePaneText?,
): NoteeBlock? {
    for (block in blocks) {
        if (block is NoteeBlock.Blank) continue
        if (offset < block.start || offset > block.end) continue
        if (block is NoteeBlock.Container) {
            if (kind == NoteePaneText.DetailsLabel) {
                var openerEnd = block.start
                while (!isNoteeLineEnd(note, openerEnd)) openerEnd++
                if (offset in block.start..openerEnd) return block
            }
            findRemoteTargetBlock(note, block.blocks, offset, kind)?.let { return it }
            continue
        }
        return block
    }
    return null
}

// The one writer of the pane. It finds the block again where it was seen, as many whole lines, and
// writes only if they are still what the parse saw and the note is not of a newer version of Notee,
// so that nothing this app does not know is lost. owned is the range of the block the item writes
// on its own, as a cell or the value of a field, in the block's offsets: what it holds may differ,
// as after the item's earlier keys that the pane has not read yet, but it stays on its line. Null
// when the whole block must be as seen. edits reads the block's current text and gives the changes,
// in its offsets, or null to write nothing. They are written in one edit, so one step of Annuler, or
// one burst with EditKind.FieldKeys or one burst token, and the editor's cursor stays where it was.
// Gives the block's text once written, null when nothing could be
fun NoteEditorSession.writeIntoBlock(
    bufferId: Long,
    block: NoteePaneBlock,
    owned: IntRange? = null,
    kind: EditKind = EditKind.Step,
    burst: Any? = null,
    edits: (String) -> List<NoteeEdit>?,
): String? = writeIntoBlockOfNote(bufferId, block, owned, kind, burst) { _, current -> edits(current) }

// The same, edits reading the whole note too: a paragraph checks what the note reads once changed
internal fun NoteEditorSession.writeIntoBlockOfNote(
    bufferId: Long,
    block: NoteePaneBlock,
    owned: IntRange? = null,
    kind: EditKind = EditKind.Step,
    burst: Any? = null,
    edits: (note: String, current: String) -> List<NoteeEdit>?,
): String? = writeIntoResolvedBlockOfNote(bufferId, block, owned, kind, burst) { note, _, current -> edits(note, current) }

internal fun NoteEditorSession.writeIntoResolvedBlockOfNote(
    bufferId: Long,
    block: NoteePaneBlock,
    owned: IntRange? = null,
    kind: EditKind = EditKind.Step,
    burst: Any? = null,
    edits: (note: String, resolvedBlock: NoteePaneBlock, current: String) -> List<NoteeEdit>?,
): String? = writeIntoResolvedBlockOfNoteWithVersion(bufferId, block, owned, kind, burst, edits)?.first

fun NoteEditorSession.writeIntoResolvedBlockOfNoteWithVersion(
    bufferId: Long,
    block: NoteePaneBlock,
    owned: IntRange? = null,
    kind: EditKind = EditKind.Step,
    burst: Any? = null,
    edits: (note: String, resolvedBlock: NoteePaneBlock, current: String) -> List<NoteeEdit>?,
): Pair<String, Long>? {
    // Set by the last run of the change, the one the session keeps: it can run again on a race
    var written: String? = null
    var editedOffset: Int? = null
    val committedVersion = editAndGetTextVersion(bufferId, kind, burst) { value ->
        val resolved = resolveBlock(bufferId, value.text, block, owned)
        val resolvedBlock = resolved?.first
        val current = resolved?.second
        val changes = if (resolvedBlock != null && current != null) {
            edits(value.text, resolvedBlock, current)?.sortedBy { it.start }
        } else {
            null
        }
        if (resolvedBlock == null || current == null || changes == null || !changes.areApartWithin(current.length)) {
            written = null
            editedOffset = null
            value
        } else {
            written = current.withEdits(changes)
            val resultValue = changes.asReversed().fold(value) { changed, edit ->
                changed.replaceKeepingSelection(resolvedBlock.start + edit.start, resolvedBlock.start + edit.end, edit.text)
            }
            changes.lastOrNull()?.let { last ->
                editedOffset = (resolvedBlock.start + last.start + last.text.length).coerceIn(0, resultValue.text.length)
            }
            resultValue
        }
    }
    val textWritten = written
    if (textWritten != null && editedOffset != null) {
        recordPaneEdit(bufferId, editedOffset!!)
    }
    return if (textWritten != null && committedVersion != null) textWritten to committedVersion else null
}

// The block's text in this note, or null when it is not there as seen: as many lines from the same
// start, the same apart from what it owns, and a note this app can write into
fun currentBlockOf(note: String, block: NoteePaneBlock, owned: IntRange?): String? {
    val seen = block.text
    if (block.start > note.length || !isNoteeLineStart(note, block.start) || isNoteeOfANewerVersion(note)) return null
    var end = block.start
    repeat(lineEndsIn(seen) + 1) { line ->
        if (line > 0) end += if (note.startsWith("\r\n", end)) 2 else 1
        if (end > note.length) return null
        while (!isNoteeLineEnd(note, end)) end++
    }
    val current = note.substring(block.start, end)
    if (owned == null) return current.takeIf { it == seen }
    val before = seen.substring(0, owned.first)
    val after = seen.substring(owned.last + 1)
    val isTheSame = current.length >= before.length + after.length && current.startsWith(before) && current.endsWith(after)
    return current.takeIf { isTheSame }
}

// How many lines this text ends, \r\n, \r and \n each ending one
private fun lineEndsIn(text: String): Int {
    var count = 0
    text.forEachIndexed { index, char ->
        if (char == '\n' || (char == '\r' && text.getOrNull(index + 1) != '\n')) count++
    }
    return count
}

private fun String.withEdits(edits: List<NoteeEdit>) =
    edits.asReversed().fold(this) { text, edit -> text.replaceRange(edit.start, edit.end, edit.text) }

// The text with start until end replaced. The cursor and the selection of the editor stay where they
// were in the rest of the text, and one that was inside the replaced range stays inside it
fun TextFieldValue.replaceKeepingSelection(start: Int, end: Int, replacement: String): TextFieldValue {
    val newEnd = start + replacement.length
    fun moved(offset: Int) = when {
        offset <= start -> offset
        offset >= end -> offset + newEnd - end
        else -> minOf(offset, newEnd)
    }
    return TextFieldValue(
        text = text.replaceRange(start, end, replacement),
        selection = TextRange(moved(selection.start), moved(selection.end)),
        composition = null // what the keyboard was composing has moved
    )
}
