package com.melanoxy.noteelus.ui.screens.composition

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.buildAnnotatedString
import com.melanoxy.noteelus.core.common.mapOffsetAcrossDiff
import com.melanoxy.noteelus.data.notes.repository.noteRepository.EditKind
import com.melanoxy.noteelus.data.notes.repository.noteRepository.NoteEditorSession
import com.melanoxy.noteelus.core.notee.NoteeEdit
import com.melanoxy.noteelus.core.notee.NoteeShownValue
import com.melanoxy.noteelus.core.notee.isNoteeEmptyLineAt
import com.melanoxy.noteelus.core.notee.isNoteeOfANewerVersion
import com.melanoxy.noteelus.core.notee.noteeKeepsItsBlocks
import com.melanoxy.noteelus.core.notee.noteeLineEndOf
import com.melanoxy.noteelus.core.notee.noteeParagraphAtTheEndOf
import com.melanoxy.noteelus.core.notee.noteeParagraphOnAnEmptyLine
import com.melanoxy.noteelus.core.notee.noteeSourceEditOf
import com.melanoxy.noteelus.core.notee.parseNoteeInline
import com.melanoxy.noteelus.core.notee.parseNoteeInlineWithMap
import com.melanoxy.noteelus.core.designsystem.theme.NoteeColors
import com.melanoxy.noteelus.feature.pane.NOTEE_ATOMIC_TAG
import com.melanoxy.noteelus.feature.pane.NoteePaneBlock
import com.melanoxy.noteelus.feature.pane.NoteeShownWritten
import com.melanoxy.noteelus.feature.pane.noteeStyledTextOf
import com.melanoxy.noteelus.feature.pane.replaceKeepingSelection
import com.melanoxy.noteelus.feature.pane.resolveRemoteEditedBlock
import com.melanoxy.noteelus.feature.pane.typed
import com.melanoxy.noteelus.feature.pane.writeIntoResolvedBlockOfNoteWithVersion

// A text of the pane that can be typed in, with its styles, and tagged where the caret steps over a
// value as one character
internal fun noteeEditableText(source: String, valueOf: ((String) -> NoteeShownValue)?, colors: NoteeColors): AnnotatedString {
    val (inline, map) = parseNoteeInlineWithMap(source, valueOf)
    val styled = noteeStyledTextOf(inline, colors)
    if ((0 until map.size).none { map.isAtomic(it) }) return styled
    return buildAnnotatedString {
        append(styled)
        var index = 0
        while (index < map.size) {
            if (!map.isAtomic(index)) { index++; continue }
            val start = index
            while (index < map.size && map.isAtomic(index) && map.sourceStart(index) == map.sourceStart(start)) index++
            addStringAnnotation(NOTEE_ATOMIC_TAG, "", start, index)
        }
    }
}

// What the paragraphs of the pane write into the note: what is typed in one, or a new one at the end
// of the note. Called on the main thread, where the keys are
internal class NoteeParagraphWriter(private val session: NoteEditorSession) {

    // The notes last read for the kind check: the note written by a key is the one the next key reads
    private val blocksCache = PaneBlocksCache()

    // Whether the note reads the same but for paragraphs once the region from start that holds oldLength
    // characters holds region instead
    private fun keepsItsBlocks(note: String, start: Int, oldLength: Int, region: String): Boolean {
        val changed = note.substring(0, start) + region + note.substring(start + oldLength)
        return noteeKeepsItsBlocks(blocksCache.blocksOf(note), blocksCache.blocksOf(changed), start, start + oldLength, start + region.length)
    }

    // Writes into the block what replaces from until to of the shown text of base, if the note
    // still holds expected there. The typed line ends become the note's own. writing gets the block
    // as it will be before the note is, so that a parse of the new note already knows it
    fun write(
        bufferId: Long,
        expected: NoteePaneBlock?,
        base: String,
        baseShown: String,
        from: Int,
        to: Int,
        typed: String,
        burst: Any,
        valueOf: (String) -> NoteeShownValue,
        styled: (String) -> AnnotatedString,
        writing: (NoteePaneBlock) -> Unit,
        // Where a paragraph not written yet goes: at the note's end, or as place says, which gives
        // where the edit goes, what it inserts and where the paragraph starts, null when it cannot
        place: (note: String, source: String) -> Triple<Int, String, Int>? = ::noteeParagraphAtTheEndOf,
    ): NoteeShownWritten {
        // A burst begun on another reading of the values: what it saw is not what the note shows
        if (parseNoteeInline(base, valueOf).text != baseShown) return NoteeShownWritten.Stale
        if (expected == null) return create(bufferId, base, from, to, typed, burst, valueOf, styled, writing, place)
        if (expected.text.isEmpty()) return onAnEmptyLine(bufferId, expected.start, base, from, to, typed, burst, valueOf, styled, writing)
        var result: NoteeShownWritten = NoteeShownWritten.Stale
        val written = session.writeIntoResolvedBlockOfNoteWithVersion(bufferId, expected, kind = EditKind.FieldKeys, burst = burst) { note, resolved, current ->
            val edit = noteeSourceEditOf(base, from, to, typed.withLineEnds(noteeLineEndOf(note)), valueOf) { changed ->
                keepsItsBlocks(note, resolved.start, current.length, changed)
            }
            if (edit == null) {
                result = NoteeShownWritten.Refused
                return@writeIntoResolvedBlockOfNoteWithVersion null
            }
            val text = base.replaceRange(edit.start, edit.end, edit.text)
            result = NoteeShownWritten.Written(NoteePaneBlock(resolved.start, text, session.currentRemoteRevision()).also(writing), styled(text))
            listOf(changeOf(current, text))
        }
        return when (val r = result) {
            is NoteeShownWritten.Written -> if (written == null) NoteeShownWritten.Stale else NoteeShownWritten.Written(
                r.block.withTextVersion(written.second),
                r.shown,
                r.caret,
            )
            NoteeShownWritten.Stale -> {
                if (written == null && expected.text == base && session.currentRemoteRevision() > expected.revision) {
                    writeRebasedOnRemote(bufferId, expected, baseShown, from, to, typed, burst, valueOf, styled, writing)
                } else {
                    NoteeShownWritten.Stale
                }
            }
            else -> r
        }
    }

    private fun writeRebasedOnRemote(
        bufferId: Long,
        expected: NoteePaneBlock,
        baseShown: String,
        from: Int,
        to: Int,
        typed: String,
        burst: Any,
        valueOf: (String) -> NoteeShownValue,
        styled: (String) -> AnnotatedString,
        writing: (NoteePaneBlock) -> Unit,
    ): NoteeShownWritten {
        var result: NoteeShownWritten = NoteeShownWritten.Stale
        var editedOffset: Int? = null
        val committedVersion = session.editAndGetTextVersion(bufferId, EditKind.FieldKeys, burst) { value ->
            result = NoteeShownWritten.Stale
            editedOffset = null
            val note = value.text
            val resolved = session.resolveRemoteEditedBlock(bufferId, note, expected, kind = null, blocksOf = blocksCache::blocksOf)
                ?: return@editAndGetTextVersion value
            val (remoteBlock, current, _) = resolved
            val remoteShown = parseNoteeInline(current, valueOf).text
            val mappedFrom = mapOffsetAcrossDiff(baseShown, remoteShown, from)
            val mappedTo = mapOffsetAcrossDiff(baseShown, remoteShown, to)
            val rebasedFrom = minOf(mappedFrom, mappedTo)
            val rebasedTo = maxOf(mappedFrom, mappedTo)
            val edit = noteeSourceEditOf(current, rebasedFrom, rebasedTo, typed.withLineEnds(noteeLineEndOf(note)), valueOf) { changed ->
                keepsItsBlocks(note, remoteBlock.start, current.length, changed)
            }
            if (edit == null) {
                result = NoteeShownWritten.Refused
                return@editAndGetTextVersion value
            }
            val text = current.replaceRange(edit.start, edit.end, edit.text)
            val styledNew = styled(text)
            val caret = (styledNew.length - (remoteShown.length - rebasedTo)).coerceIn(0, styledNew.length)
            val change = changeOf(current, text)
            val resultValue = value.replaceKeepingSelection(remoteBlock.start + change.start, remoteBlock.start + change.end, change.text)
            editedOffset = (remoteBlock.start + change.start + change.text.length).coerceIn(0, resultValue.text.length)
            result = NoteeShownWritten.Written(
                NoteePaneBlock(remoteBlock.start, text, session.currentRemoteRevision()).also(writing),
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

    // The first keys typed on an empty line of the note: the paragraph starts on that very line, and
    // an empty line is written between it and a line right above or under it that holds something,
    // so that it never joins a block there (4.2). Nothing is written once the line holds something
    private fun onAnEmptyLine(
        bufferId: Long, at: Int, base: String, from: Int, to: Int, typed: String, burst: Any,
        valueOf: (String) -> NoteeShownValue, styled: (String) -> AnnotatedString, writing: (NoteePaneBlock) -> Unit,
    ): NoteeShownWritten {
        var result: NoteeShownWritten = NoteeShownWritten.Stale
        var editedOffset: Int? = null
        val committedVersion = session.editAndGetTextVersion(bufferId, EditKind.FieldKeys, burst) { value ->
            val note = value.text
            if (isNoteeOfANewerVersion(note) || !isNoteeEmptyLineAt(note, at)) return@editAndGetTextVersion value
            val edit = noteeSourceEditOf(base, from, to, typed.withLineEnds(noteeLineEndOf(note)), valueOf) { changed ->
                noteeParagraphOnAnEmptyLine(note, at, changed).first.let { keepsItsBlocks(note, it.start, it.end - it.start, it.text) }
            }
            if (edit == null) {
                result = NoteeShownWritten.Refused
                return@editAndGetTextVersion value
            }
            val source = base.replaceRange(edit.start, edit.end, edit.text)
            val (written, start) = noteeParagraphOnAnEmptyLine(note, at, source)
            result = NoteeShownWritten.Written(NoteePaneBlock(start, source, session.currentRemoteRevision()).also(writing), styled(source))
            editedOffset = start + source.length
            value.replaceKeepingSelection(written.start, written.end, written.text)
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

    // The first keys of a paragraph opened below the last block: a blank line and what they type are
    // written at the note's end, or where place puts them, as beside a picture. Nothing is written
    // in a note of a newer version
    private fun create(
        bufferId: Long, base: String, from: Int, to: Int, typed: String, burst: Any,
        valueOf: (String) -> NoteeShownValue, styled: (String) -> AnnotatedString, writing: (NoteePaneBlock) -> Unit,
        place: (note: String, source: String) -> Triple<Int, String, Int>?,
    ): NoteeShownWritten {
        var result: NoteeShownWritten = NoteeShownWritten.Stale
        var editedOffset: Int? = null
        val committedVersion = session.editAndGetTextVersion(bufferId, EditKind.FieldKeys, burst) { value ->
            val note = value.text
            if (isNoteeOfANewerVersion(note)) {
                result = NoteeShownWritten.Stale
                return@editAndGetTextVersion value
            }
            val edit = noteeSourceEditOf(base, from, to, typed.withLineEnds(noteeLineEndOf(note)), valueOf) { changed ->
                val (at, text, _) = place(note, changed) ?: return@noteeSourceEditOf false
                keepsItsBlocks(note, at, 0, text)
            }
            if (edit == null) {
                result = NoteeShownWritten.Refused
                return@editAndGetTextVersion value
            }
            val source = base.replaceRange(edit.start, edit.end, edit.text)
            val (at, text, start) = place(note, source) ?: run {
                result = NoteeShownWritten.Stale
                return@editAndGetTextVersion value
            }
            result = NoteeShownWritten.Written(NoteePaneBlock(start, source, session.currentRemoteRevision()).also(writing), styled(source))
            editedOffset = start + source.length
            value.replaceKeepingSelection(at, at, text)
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
}

// The typed line ends as the note writes its own
private fun String.withLineEnds(lineEnd: String): String =
    if (none { it == '\n' || it == '\r' }) this else replace("\r\n", "\n").replace('\r', '\n').replace("\n", lineEnd)

// The smallest change from current to text: what lies between what they start and end with
private fun changeOf(current: String, text: String): NoteeEdit {
    var start = 0
    while (start < current.length && start < text.length && current[start] == text[start]) start++
    var end = 0
    while (end < current.length - start && end < text.length - start && current[current.length - 1 - end] == text[text.length - 1 - end]) end++
    return NoteeEdit(start, current.length - end, text.substring(start, text.length - end))
}
