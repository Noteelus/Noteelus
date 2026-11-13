package com.melanoxy.noteelus.ui.screens.editor

import androidx.compose.material.DrawerState
import androidx.compose.material.DrawerValue
import androidx.compose.material.ModalDrawer
import androidx.compose.material.Text
import androidx.compose.material.rememberDrawerState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.input.key.Key
import com.melanoxy.noteelus.ui.components.items.twoPaneLayout.CloseDrawerOnBack
import com.melanoxy.noteelus.ui.components.utils.BackAtTheRootLeaves
import com.melanoxy.noteelus.ui.components.utils.BackGoesToThePreviousNote
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import java.util.concurrent.atomic.AtomicInteger
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals

// A phone's Back, the notes opened before the open one: it goes back through them after the app's
// own Back handlers and before it leaves the app. On a desktop Esc is Back, and never changes the
// note. The session is the app's own
class BackToThePreviousNoteTest {

    private val app = EditorTestApp()
    private val session = app.noteRepository.noteEditorSession
    private lateinit var drawerState: DrawerState
    private val wentHome = AtomicInteger()
    private var isAPhone by mutableStateOf(true)

    private val screen = TestScene {
        // As App and NoteeMainScreen compose them: the root first, then the notes, then the drawer
        BackAtTheRootLeaves { wentHome.incrementAndGet() }
        BackGoesToThePreviousNote(isAPhone = isAPhone, session.historyStateFlow) { runBlocking { session.navigateBack() } }
        drawerState = rememberDrawerState(DrawerValue.Closed)
        ModalDrawer(drawerState = drawerState, drawerContent = { Text("Explorer") }) { Text("Notes") }
        CloseDrawerOnBack(drawerState)
    }

    @AfterTest
    fun close() {
        screen.close()
        app.close()
    }

    private suspend fun threeNotesOpenedInTurn(): List<Long> {
        val (_, notes) = app.folder("Dossier", "Un" to "un", "Deux" to "deux", "Trois" to "trois")
        notes.forEach { session.openNote(it.id) }
        app.settle()
        return notes.map { it.id }
    }

    private suspend fun back() {
        delay(200)
        screen.back()
        delay(200)
    }

    @Test
    fun backGoesThroughTheNotesOpenedThenLeavesTheApp() = runBlocking {
        val (first, second, _) = threeNotesOpenedInTurn()

        back()
        app.waitUntil("Back opened the second note") { app.openNoteId == second }
        back()
        app.waitUntil("Back opened the first note") { app.openNoteId == first }
        assertEquals(0, wentHome.get(), "the app was left with notes still to go back to")

        back()
        assertEquals(1, wentHome.get(), "with no note before, Back leaves the app as it did")
        assertEquals(first, app.openNoteId)
    }

    @Test
    fun theOpenDrawerTakesBackBeforeTheNotes() = runBlocking {
        val (_, _, third) = threeNotesOpenedInTurn()
        app.ui { runBlocking { drawerState.snapTo(DrawerValue.Open) } }

        back()
        screen.clockMillis = 1_000
        app.waitUntil("the drawer is closed") { drawerState.isClosed }
        assertEquals(third, app.openNoteId, "Back changed the note under the open drawer")
    }

    // Esc of a desktop, which is its Back: the note stays, whatever was opened before it
    @Test
    fun escOnADesktopNeverChangesTheNote() = runBlocking {
        isAPhone = false
        val (_, _, third) = threeNotesOpenedInTurn()

        delay(200)
        screen.pressKey(Key.Escape)
        delay(300)

        assertEquals(third, app.openNoteId)
        assertEquals(1, wentHome.get(), "Esc went to what was there before the history")
    }
}
