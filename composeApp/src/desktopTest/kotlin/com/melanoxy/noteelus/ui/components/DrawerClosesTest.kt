package com.melanoxy.noteelus.ui.components

import com.melanoxy.noteelus.data.local.domain.model.NotePlace
import com.melanoxy.noteelus.ui.components.items.actionBar.ActionBarAction
import com.melanoxy.noteelus.ui.components.items.twoPaneLayout.TwoPaneEvent
import com.melanoxy.noteelus.ui.screens.editor.EditorTestApp
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals

// On a phone the drawer must close over the note it opened, over « Nouvelle » and when Réglages
// open, so that closing them lands on the note and not on the drawer
class DrawerClosesTest {

    private val app = EditorTestApp()

    @AfterTest
    fun close() = app.close()

    // What the layout is told while the action runs
    private fun eventsOf(action: () -> Unit): TwoPaneEvent? = runBlocking {
        val heard = async(Dispatchers.Default, start = CoroutineStart.UNDISPATCHED) {
            withTimeoutOrNull(1_500) { app.sharedComponentViewModel.twoPaneLayoutUiState.twoPaneLayoutEventSharedFlow.first() }
        }
        app.settle()
        app.ui { action() }
        heard.await()
    }

    @Test
    fun aNoteChosenInTheDrawerClosesIt() {
        assertEquals(TwoPaneEvent.CloseDrawer, eventsOf { app.sharedComponentViewModel.onActionClick(ActionBarAction.CloseDrawer) })
    }

    @Test
    fun nouvelleClosesTheDrawerOverTheNewNote() {
        val (folder, notes) = runBlocking { app.folder("Folder", "Note" to "texte") }
        app.ui { app.clickNote(folder, notes[0]) }
        runBlocking { app.waitForEditorText("texte") }
        assertEquals(TwoPaneEvent.CloseDrawer, eventsOf { app.sharedComponentViewModel.onActionClick(ActionBarAction.CreateNewNote) })
    }

    @Test
    fun nouvelleInAPlaceClosesTheDrawerToo() {
        val (folder, _) = runBlocking { app.folder("Folder", "Note" to "texte") }
        assertEquals(
            TwoPaneEvent.CloseDrawer,
            eventsOf { app.sharedComponentViewModel.onActionClick(ActionBarAction.CreateNewNoteIn(NotePlace.Folder(folder.id))) },
        )
    }

    @Test
    fun settingsOpeningClosesTheDrawerUnderThem() {
        assertEquals(TwoPaneEvent.CloseDrawer, eventsOf { app.sharedComponentViewModel.onActionClick(ActionBarAction.OpenNoteeSettings) })
    }
}
