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
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals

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
            ModalDrawer(drawerState = drawerState, drawerContent = {}) {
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

        // The clock of the scene stands still, so the drawer jumps open rather than slides
        app.ui { drawerScope.launch { drawerState.snapTo(DrawerValue.Open) } }
        app.waitUntil("the drawer is open") { drawerState.isOpen }
        app.waitUntil("the field has lost the focus") { screen.focusedFieldSelection == null }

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
