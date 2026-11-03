@file:OptIn(ExperimentalMaterialApi::class)

package com.melanoxy.noteelus.ui.screens.editor

import androidx.compose.material.DrawerState
import androidx.compose.material.DrawerValue
import androidx.compose.material.ExperimentalMaterialApi
import androidx.compose.material.ModalDrawer
import androidx.compose.material.rememberDrawerState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.LocalAppConfiguration
import com.melanoxy.noteelus.data.local.domain.model.AppConfiguration
import com.melanoxy.noteelus.ui.components.items.twoPaneLayout.ClearFocusWhenDrawerOpens
import com.melanoxy.noteelus.ui.components.utils.LocalIsSoftKeyboardOpen
import com.melanoxy.noteelus.ui.screens.noteeMainScreen.ExplorerContent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

// The explorer drawer of a phone over the real editor screen, with the keyboard open
class DrawerFocusTest {

    private val app = EditorTestApp()

    // The texts the field sent, to know that a key did reach it
    private val sentByTheField = CopyOnWriteArrayList<String>()

    private lateinit var drawerState: DrawerState
    private lateinit var drawerScope: CoroutineScope

    private val screen = TestScene {
        drawerState = rememberDrawerState(DrawerValue.Closed)
        drawerScope = rememberCoroutineScope()
        CompositionLocalProvider(
            LocalAppConfiguration provides AppConfiguration(800.dp, 600.dp),
            LocalIsSoftKeyboardOpen provides true
        ) {
            ModalDrawer(
                drawerState = drawerState,
                drawerContent = { ExplorerContent(app.sharedComponentViewModel.actionBarUiState) }
            ) {
                EditorScreen(
                    editorUiState = app.editorViewModel.editorUiState,
                    onEditorTextFieldValueChange = { bufferId, textFieldValue ->
                        sentByTheField += textFieldValue.text
                        app.editorViewModel.onEditorTextFieldValueChange(bufferId, textFieldValue)
                    },
                    onKeyShortcutPressed = app.editorViewModel::onKeyShortcutPressed
                )
            }
            ClearFocusWhenDrawerOpens(drawerState)
        }
    }

    @AfterTest
    fun closeApp() {
        screen.close()
        app.close()
    }

    // The closed drawer is there with the screen, search bar of its explorer included. Taking the
    // focus would open the keyboard of a phone on its own, with no field in sight
    @Test
    fun theClosedDrawerLeavesTheFocusAlone() = runBlocking {
        app.settle()

        assertFalse(drawerState.isOpen)
        assertEquals(null, screen.focusedFieldSelection)
    }

    // Otherwise the keyboard stays over the drawer, and a key typed there lands in the note behind it
    @Test
    fun openingTheDrawerTakesTheFocusFromTheEditor() = runBlocking {
        val (folder, notes) = app.folder("Folder", "One" to "alpha text")
        app.ui { app.clickNote(folder, notes[0]) }
        app.waitForEditorText("alpha text")
        app.settle()
        screen.clickAt(EDITOR_FIRST_LINE_X, EDITOR_FIRST_LINE_Y)
        app.waitUntil("the field has the focus") {
            screen.focusedFieldSelection == TextRange("alpha text".length)
        }

        // The menu button slides the drawer open in 256 ms. Its animation starts on a frame at
        // the time 0, and the clock held at 100 ms keeps it on the way
        val closedOffset = drawerState.offset
        app.ui { drawerScope.launch { drawerState.open() } }
        app.settle()
        screen.clockMillis = 100
        app.waitUntil("the drawer is on its way") { drawerState.offset > closedOffset }
        app.waitUntil("the field has lost the focus") { screen.focusedFieldSelection == null }
        sentByTheField.clear()
        screen.typeText("k")
        app.settle()
        assertFalse(drawerState.isOpen)
        assertEquals(emptyList(), sentByTheField)

        screen.clockMillis = 1_000
        app.waitUntil("the drawer is open") { drawerState.isOpen }

        // The new note button of the drawer
        app.ui { app.clickNewNote() }
        app.waitUntil("a new note is open") { app.openNoteId.let { it != null && it != notes[0].id } }
        val newNoteId = app.openNoteId!!
        app.settle()
        assertEquals(null, screen.focusedFieldSelection)
        sentByTheField.clear()
        screen.typeText("h")
        app.settle()

        assertEquals(emptyList(), sentByTheField)
        app.noteRepository.noteEditorSession.flush()
        assertEquals("", app.databaseText(newNoteId))
        assertEquals("alpha text", app.databaseText(notes[0].id))
    }
}
