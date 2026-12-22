package com.melanoxy.noteelus.ui.screens.composition

import com.melanoxy.noteelus.data.capture.WebClipRefreshResult
import com.melanoxy.noteelus.data.capture.WebClipRefresher
import com.melanoxy.noteelus.data.repository.userPreferencesRepository.InMemoryDeviceSettings
import com.melanoxy.noteelus.notee.NoteeWebClipMeta
import com.melanoxy.noteelus.notee.updateWebClipBlockInNote
import com.melanoxy.noteelus.ui.screens.editor.EditorTestApp
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class NoteeWebClipAutoResyncTest {

    private class FakeWebClipRefresher(
        private val onRefresh: suspend (noteId: Long?, blockStart: Int, blockEnd: Int, meta: NoteeWebClipMeta, ordinal: Int) -> WebClipRefreshResult,
    ) : WebClipRefresher {
        override val isSupported: Boolean = true
        val calls = CopyOnWriteArrayList<Pair<Long?, String>>()

        override suspend fun refresh(
            noteId: Long?,
            blockStart: Int,
            blockEnd: Int,
            meta: NoteeWebClipMeta,
            blockOrdinal: Int,
        ): WebClipRefreshResult {
            calls += noteId to meta.url
            return onRefresh(noteId, blockStart, blockEnd, meta, blockOrdinal)
        }
    }

    private suspend fun waitUntil(timeoutMs: Long = 3_000, predicate: () -> Boolean) {
        val ok = withTimeoutOrNull(timeoutMs) {
            while (!predicate()) delay(15)
            true
        } ?: false
        assertTrue(ok, "Timed out waiting for condition")
    }

    @Test
    fun emptyWebClipAutoFetchesSnapshotOnceOnOpen() = runBlocking {
        val settings = InMemoryDeviceSettings()
        lateinit var app: EditorTestApp
        val refresher = FakeWebClipRefresher { noteId, start, end, meta, ordinal ->
            val id = noteId ?: return@FakeWebClipRefresher WebClipRefreshResult.Failure("No note")
            val updated = app.noteRepository.transformNoteContent(id) { current ->
                updateWebClipBlockInNote(
                    noteText = current,
                    blockStart = start,
                    blockEnd = end,
                    newImageStoredName = "auto-snap.png",
                    newUpdatedIso = "2026-12-22T02:00:00Z",
                    expectedUrl = meta.url,
                    expectedMode = meta.mode,
                    blockOrdinal = ordinal,
                )
            }
            if (updated) WebClipRefreshResult.Success(id, "auto-snap.png")
            else WebClipRefreshResult.Failure("Not found")
        }

        app = EditorTestApp(webClipRefresher = refresher, deviceSettings = settings)
        try {
            val (folder, notes) = app.folder(
                "Clips",
                "EmptyClip" to """
                    :::webclip[Guide]{url="https://noteelus.github.io/guide/" mode="bookmark" domain="noteelus.github.io"}
                    :::
                """.trimIndent(),
                "Other" to "Just text",
            )
            val clipNote = notes[0]
            val otherNote = notes[1]

            app.ui { app.clickNote(folder, clipNote) }
            waitUntil { refresher.calls.size == 1 }
            waitUntil { app.editorText.contains("auto-snap.png") }
            assertEquals(listOf(clipNote.id to "https://noteelus.github.io/guide/"), refresher.calls.toList())

            // Re-entering a note whose webclip now has a snapshot must NOT auto-refresh while auto-resync is OFF.
            app.ui { app.clickNote(folder, otherNote) }
            waitUntil { app.openNoteId == otherNote.id }
            app.ui { app.clickNote(folder, clipNote) }
            waitUntil { app.openNoteId == clipNote.id }
            delay(150)
            assertEquals(1, refresher.calls.size)
        } finally {
            app.close()
        }
    }

    @Test
    fun perNoteAutoResyncPersistsAndOnlyRefreshesEnabledNote() = runBlocking {
        val settings = InMemoryDeviceSettings()
        lateinit var app: EditorTestApp
        val refresher = FakeWebClipRefresher { noteId, start, end, meta, ordinal ->
            val id = noteId ?: return@FakeWebClipRefresher WebClipRefreshResult.Failure("No note")
            val updated = app.noteRepository.transformNoteContent(id) { current ->
                updateWebClipBlockInNote(
                    noteText = current,
                    blockStart = start,
                    blockEnd = end,
                    newImageStoredName = "snap-${System.nanoTime()}.png",
                    newUpdatedIso = "2026-12-22T02:10:00Z",
                    expectedUrl = meta.url,
                    expectedMode = meta.mode,
                    blockOrdinal = ordinal,
                )
            }
            if (updated) WebClipRefreshResult.Success(id)
            else WebClipRefreshResult.Failure("Not found")
        }

        app = EditorTestApp(webClipRefresher = refresher, deviceSettings = settings)
        try {
            val (folder, notes) = app.folder(
                "Clips",
                "NoteA" to """
                    :::webclip[SiteA]{url="https://a.example" mode="bookmark" updated="2026-12-21T10:00:00Z"}
                    ![SiteA](a.png)
                    :::
                """.trimIndent(),
                "NoteB" to """
                    :::webclip[SiteB]{url="https://b.example" mode="bookmark" updated="2026-12-21T10:00:00Z"}
                    ![SiteB](b.png)
                    :::
                """.trimIndent(),
            )
            val noteA = notes[0]
            val noteB = notes[1]

            // Open NoteA: already has snapshot & updatedIso, auto-resync is OFF -> no refresh.
            app.ui { app.clickNote(folder, noteA) }
            waitUntil { app.renderedItems.any { it is CompositionItem.WebClip } }
            delay(100)
            assertEquals(0, refresher.calls.size)

            val clipA = app.renderedItems.filterIsInstance<CompositionItem.WebClip>().single()
            assertFalse(clipA.uiState.isAutoResyncEnabled)
            val toggle = assertNotNull(clipA.uiState.onToggleAutoResync)

            // Enable auto-resync for NoteA only.
            app.ui { toggle() }
            waitUntil {
                app.renderedItems.filterIsInstance<CompositionItem.WebClip>()
                    .singleOrNull()?.uiState?.isAutoResyncEnabled == true
            }
            assertEquals(noteA.id.toString(), settings.string("webclip_auto_resync_notes"))

            // Switch to NoteB: stays manual, no refresh.
            app.ui { app.clickNote(folder, noteB) }
            waitUntil {
                app.openNoteId == noteB.id &&
                    app.renderedItems.filterIsInstance<CompositionItem.WebClip>().singleOrNull()?.uiState?.meta?.url == "https://b.example"
            }
            delay(150)
            assertEquals(0, refresher.calls.size)
            assertFalse(app.renderedItems.filterIsInstance<CompositionItem.WebClip>().single().uiState.isAutoResyncEnabled)

            // Re-enter NoteA: auto-resync is ON -> refreshes automatically.
            app.ui { app.clickNote(folder, noteA) }
            waitUntil { refresher.calls.size == 1 }
            assertEquals(noteA.id to "https://a.example", refresher.calls.single())
        } finally {
            app.close()
        }
    }
}
