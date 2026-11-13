@file:OptIn(InternalComposeUiApi::class)

package com.melanoxy.noteelus.ui.window

import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import com.melanoxy.noteelus.PlatformOs
import com.melanoxy.noteelus.ui.screens.editor.EditorTestApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

// Précédent and Suivant as the desktop's window takes them: its keys before anything of the
// screen, so that they work with the keys nowhere, and a mouse's back and forward buttons
class NoteHistoryKeysTest {

    private val app = EditorTestApp()
    private val session = app.noteRepository.noteEditorSession
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    @AfterTest
    fun close() {
        scope.cancel()
        app.close()
    }

    private fun key(key: Key, cmd: Boolean = false, alt: Boolean = false, type: KeyEventType = KeyEventType.KeyDown) =
        KeyEvent(key, type, isMetaPressed = cmd, isAltPressed = alt)

    private suspend fun twoNotesOpenedInTurn(): Pair<Long, Long> {
        val (_, notes) = app.folder("Dossier", "Un" to "un", "Deux" to "deux")
        notes.forEach { session.openNote(it.id) }
        app.settle()
        return notes[0].id to notes[1].id
    }

    @Test
    fun theMacsKeysGoBackAndForward() = runBlocking {
        val (first, second) = twoNotesOpenedInTurn()

        assertTrue(takeHistoryKeyUnlessLocked(key(Key.LeftBracket, cmd = true), null, session, scope, PlatformOs.MAC))
        app.waitUntil("Cmd+[ opened the first note") { app.openNoteId == first }
        assertTrue(takeHistoryKeyUnlessLocked(key(Key.RightBracket, cmd = true), null, session, scope, PlatformOs.MAC))
        app.waitUntil("Cmd+] opened the second note") { app.openNoteId == second }
    }

    @Test
    fun windowsKeysGoBackAndForward() = runBlocking {
        val (first, second) = twoNotesOpenedInTurn()

        assertTrue(takeHistoryKeyUnlessLocked(key(Key.DirectionLeft, alt = true), null, session, scope, PlatformOs.WINDOWS))
        app.waitUntil("Alt+← opened the first note") { app.openNoteId == first }
        assertTrue(takeHistoryKeyUnlessLocked(key(Key.DirectionRight, alt = true), null, session, scope, PlatformOs.WINDOWS))
        app.waitUntil("Alt+→ opened the second note") { app.openNoteId == second }
    }

    // Every other key goes on to the screen, the keys of the other system too
    @Test
    fun anyOtherKeyIsLeftToTheScreen() = runBlocking {
        val (_, second) = twoNotesOpenedInTurn()
        val others = listOf(
            key(Key.LeftBracket) to PlatformOs.MAC,
            key(Key.LeftBracket, cmd = true, type = KeyEventType.KeyUp) to PlatformOs.MAC,
            key(Key.DirectionLeft, alt = true) to PlatformOs.MAC,
            key(Key.LeftBracket, cmd = true) to PlatformOs.WINDOWS,
            key(Key.DirectionLeft) to PlatformOs.WINDOWS,
            key(Key.Z, cmd = true) to PlatformOs.MAC,
            key(Key.F, cmd = true) to PlatformOs.MAC,
        )
        others.forEach { (event, os) -> assertFalse(takeHistoryKeyUnlessLocked(event, null, session, scope, os), "$event on $os") }
        delay(300)
        assertEquals(second, app.openNoteId)
    }

    @Test
    fun theMousesBackAndForwardButtonsGoBackAndForward() = runBlocking {
        val (first, second) = twoNotesOpenedInTurn()

        // The three buttons every mouse has are no navigation
        (1..3).forEach { assertFalse(takeHistoryMouseButtonUnlessLocked(it, null, session, scope), "button $it") }
        delay(200)
        assertEquals(second, app.openNoteId)

        assertTrue(takeHistoryMouseButtonUnlessLocked(4, null, session, scope))
        app.waitUntil("the back button opened the first note") { app.openNoteId == first }
        assertTrue(takeHistoryMouseButtonUnlessLocked(5, null, session, scope))
        app.waitUntil("the forward button opened the second note") { app.openNoteId == second }
    }
}
