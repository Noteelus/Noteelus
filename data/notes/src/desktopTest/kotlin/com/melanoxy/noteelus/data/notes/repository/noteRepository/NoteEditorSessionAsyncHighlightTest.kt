@file:OptIn(ExperimentalCoroutinesApi::class)

package com.melanoxy.noteelus.data.notes.repository.noteRepository

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.ParagraphStyle
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import com.melanoxy.noteelus.core.database.entities.folder.FolderEntity
import com.melanoxy.noteelus.core.database.entities.note.NoteEntity
import com.melanoxy.noteelus.core.notee.code.utils.EditorBandTag
import com.melanoxy.noteelus.core.notee.code.utils.highlightNotee
import com.melanoxy.noteelus.core.notee.code.utils.patchHighlightedSpans
import com.melanoxy.noteelus.core.notee.code.theme.codeThemeOf
import com.melanoxy.noteelus.core.designsystem.theme.lightNoteeColors
import com.melanoxy.noteelus.testing.core.FakeFolderDao
import com.melanoxy.noteelus.testing.core.FakeNoteDao
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.testTimeSource
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class NoteEditorSessionAsyncHighlightTest {

    private val noteDao = FakeNoteDao()
    private val folderDao = FakeFolderDao(noteDao)

    private fun hugeNoteText(chars: Int = 105_000): String = buildString(chars + 256) {
        appendLine("# Huge Note")
        appendLine("```kotlin")
        appendLine("val x = 1")
        appendLine("```")
        val line = "Paragraph line with **bold** and :red[color] and https://example.com/item.\n"
        while (length < chars) append(line)
    }

    @Test
    fun setSearchHighlightIsNotOverwrittenByPendingAsyncHighlightOnHugeNote() = runTest {
        val colors = lightNoteeColors()
        val theme = codeThemeOf(colors)
        var highlightCalls = 0
        val session = NoteEditorSession(
            noteDao = noteDao,
            folderDao = folderDao,
            scope = backgroundScope,
            debounceMillis = 500L,
            timeSource = testTimeSource,
        ) { text ->
            highlightCalls++
            highlightNotee(text, colors, theme)
        }
        runCurrent()

        val folderId = folderDao.upsert(FolderEntity(name = "Folder"))
        val initial = hugeNoteText(102_000)
        val noteId = noteDao.upsert(NoteEntity(folderId = folderId, title = "Huge", content = initial))
        session.openNote(noteId)
        val bufferId = session.editorStateFlow.value.bufferId
        val initialCalls = highlightCalls

        // Edit above 100_000 chars: schedules async highlight, immediately patches spans
        val base = session.editorStateFlow.value.textFieldValue.text
        val edited = "X$base"
        session.editFromEditorField(bufferId, base, TextFieldValue(edited, TextRange(1)))

        val patched = session.editorStateFlow.value.textFieldValue.annotatedString
        assertEquals(edited, patched.text)
        assertEquals(initialCalls, highlightCalls, "Async highlight must not run synchronously on edit")

        // Before async highlight runs, apply a search highlight with a distinct span marker
        val searchBg = Color(0xFFFFEE00)
        val searchAnnotated = buildAnnotatedString {
            append(edited)
            addStyle(SpanStyle(background = searchBg), 0, 5)
        }
        session.setSearchHighlight(bufferId, searchAnnotated, TextRange(0, 5))

        // Flush scheduled coroutines: cancelled/stale async highlight must NOT overwrite search highlight
        runCurrent()
        val after = session.editorStateFlow.value.textFieldValue
        assertEquals(edited, after.text)
        assertEquals(edited, after.annotatedString.text)
        assertEquals(TextRange(0, 5), after.selection)
        assertTrue(after.annotatedString.spanStyles.any { it.item.background == searchBg && it.start == 0 && it.end == 5 })
    }

    @Test
    fun rapidEditsAndUndoRedoAndRestylePreserveTextInvariantOnHugeNote() = runTest {
        val colors = lightNoteeColors()
        val theme = codeThemeOf(colors)
        var highlightCalls = 0
        val session = NoteEditorSession(
            noteDao = noteDao,
            folderDao = folderDao,
            scope = backgroundScope,
            debounceMillis = 500L,
            timeSource = testTimeSource,
        ) { text ->
            highlightCalls++
            highlightNotee(text, colors, theme)
        }
        runCurrent()

        val folderId = folderDao.upsert(FolderEntity(name = "Folder"))
        val initial = hugeNoteText(101_000)
        val noteId = noteDao.upsert(NoteEntity(folderId = folderId, title = "Huge", content = initial))
        session.openNote(noteId)
        val bufferId = session.editorStateFlow.value.bufferId

        // Rapid sequence of edits (inserts + deletes) before letting async highlight settle
        var current = initial
        for (i in 0 until 5) {
            val next = if (i % 2 == 0) {
                current.substring(0, 15) + "ABC$i" + current.substring(15)
            } else {
                current.removeRange(15, 17)
            }
            session.editAndGetTextVersion(bufferId, EditKind.Step) {
                TextFieldValue(next, TextRange(15))
            }
            val tfv = session.editorStateFlow.value.textFieldValue
            assertEquals(tfv.text, tfv.annotatedString.text, "annotatedString.text != text at step $i")
            current = next
        }

        // Let only the latest async highlight finish
        val beforeFlushCalls = highlightCalls
        runCurrent()
        assertEquals(beforeFlushCalls + 1, highlightCalls, "Prior pending highlight jobs must be cancelled")
        assertEquals(current, session.editorStateFlow.value.textFieldValue.annotatedString.text)

        // Restyle on >= 100k chars defers highlight and applies once coroutines run
        val callsBeforeRestyle = highlightCalls
        session.restyle()
        assertEquals(callsBeforeRestyle, highlightCalls)
        runCurrent()
        assertEquals(callsBeforeRestyle + 1, highlightCalls)
        assertEquals(current, session.editorStateFlow.value.textFieldValue.annotatedString.text)

        // Undo & Redo preserve text == annotatedString.text and valid highlighting
        session.undo(bufferId)
        val undone = session.editorStateFlow.value.textFieldValue
        assertEquals(undone.text, undone.annotatedString.text)
        assertTrue(undone.text != current)

        session.redo(bufferId)
        val redone = session.editorStateFlow.value.textFieldValue
        assertEquals(current, redone.text)
        assertEquals(current, redone.annotatedString.text)

        // Interleave setSearchHighlight with restyle() before async highlight runs
        val markerColor = Color(0xFF00FFAA)
        session.restyle()
        session.setSearchHighlight(
            bufferId,
            buildAnnotatedString {
                append(current)
                addStyle(SpanStyle(background = markerColor), 2, 8)
            },
            TextRange(2, 8),
        )
        advanceTimeBy(100)
        runCurrent()
        val finalTfv = session.editorStateFlow.value.textFieldValue
        assertEquals(current, finalTfv.annotatedString.text)
        assertTrue(finalTfv.annotatedString.spanStyles.any { it.item.background == markerColor && it.start == 2 && it.end == 8 })
    }

    @Test
    fun patchHighlightedSpansHandlesSpansBandsParagraphsAndFullClearBoundaries() {
        val baseText = "0123456789abcdefghij"
        val styled = buildAnnotatedString {
            append(baseText)
            addStyle(SpanStyle(color = Color.Black), 0, baseText.length) // whole-text span
            addStyle(SpanStyle(fontWeight = FontWeight.Bold), 2, 8)
            addStyle(ParagraphStyle(textAlign = TextAlign.Center), 5, 15)
            addStringAnnotation(EditorBandTag, "code", 4, 12)
        }

        // 1. Pure insert at start
        val insStart = patchHighlightedSpans(styled, "XYZ$baseText")
        assertEquals("XYZ$baseText", insStart.text)
        assertTrue(insStart.spanStyles.any { it.start == 0 && it.end == insStart.text.length && it.item.color == Color.Black })
        assertTrue(insStart.spanStyles.any { it.start == 5 && it.end == 11 && it.item.fontWeight == FontWeight.Bold })
        assertTrue(insStart.getStringAnnotations(EditorBandTag, 0, insStart.text.length).any { it.start == 7 && it.end == 15 })

        // 2. Pure insert inside bold & band
        val insMid = patchHighlightedSpans(styled, baseText.substring(0, 5) + "!!" + baseText.substring(5))
        assertEquals("01234!!56789abcdefghij", insMid.text)
        assertTrue(insMid.spanStyles.any { it.start == 2 && it.end == 10 && it.item.fontWeight == FontWeight.Bold })
        assertTrue(insMid.getStringAnnotations(EditorBandTag, 0, insMid.text.length).any { it.start == 4 && it.end == 14 })

        // 3. Replacement overlapping span end and annotation start
        val rep = patchHighlightedSpans(styled, "012345___abcdefghij", editStart = 6, oldLen = 4, newLen = 3)
        assertEquals("012345___abcdefghij", rep.text)
        assertEquals(listOf(AnnotatedString.Range(SpanStyle(fontWeight = FontWeight.Bold), 2, 6)), rep.spanStyles.filter { it.item.fontWeight == FontWeight.Bold })
        assertTrue(rep.getStringAnnotations(EditorBandTag, 0, rep.text.length).any { it.start == 4 && it.end == 11 })

        // 4. Full deletion to empty string
        val cleared = patchHighlightedSpans(styled, "", editStart = 0, oldLen = baseText.length, newLen = 0)
        assertEquals("", cleared.text)
        assertTrue(cleared.spanStyles.isEmpty())
        assertTrue(cleared.paragraphStyles.isEmpty())
        assertTrue(cleared.getStringAnnotations(0, 0).isEmpty())
    }

    @Test
    fun undoRedoAndRemoteMergeHighlightAHugeNoteInTheBackground() = runTest {
        val colors = lightNoteeColors()
        val theme = codeThemeOf(colors)
        var highlightCalls = 0
        val session = NoteEditorSession(
            noteDao = noteDao,
            folderDao = folderDao,
            scope = backgroundScope,
            debounceMillis = 500L,
            timeSource = testTimeSource,
        ) { text ->
            highlightCalls++
            highlightNotee(text, colors, theme)
        }
        runCurrent()

        val folderId = folderDao.upsert(FolderEntity(name = "Folder"))
        val initial = hugeNoteText(101_000)
        val noteId = noteDao.upsert(NoteEntity(folderId = folderId, title = "Huge", content = initial))
        session.openNote(noteId)
        val bufferId = session.editorStateFlow.value.bufferId
        val edited = "**new** $initial"
        session.edit(bufferId) { TextFieldValue(edited, TextRange(0)) }
        runCurrent()

        fun staysInTheBackground(expected: String, change: () -> Unit) {
            val calls = highlightCalls
            change()
            val patched = session.editorStateFlow.value.textFieldValue
            assertEquals(expected, patched.text)
            assertEquals(expected, patched.annotatedString.text)
            assertEquals(calls, highlightCalls, "highlighted while the caller waits")
            runCurrent()
            assertEquals(calls + 1, highlightCalls)
            assertEquals(highlightNotee(expected, colors, theme), session.editorStateFlow.value.textFieldValue.annotatedString)
        }
        staysInTheBackground(initial) { session.undo(bufferId) }
        staysInTheBackground(edited) { session.redo(bufferId) }
        val merged = "$edited\nfrom **the other** device"
        staysInTheBackground(merged) { session.applyLiveRemoteMerge(noteId) { merged } }
    }
}
