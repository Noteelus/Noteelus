@file:OptIn(ExperimentalMaterialApi::class)

package com.melanoxy.noteelus.ui.screens.editor

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.material.DrawerState
import androidx.compose.material.DrawerValue
import androidx.compose.material.ExperimentalMaterialApi
import androidx.compose.material.ModalDrawer
import androidx.compose.material.rememberDrawerState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusManager
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.LocalAppConfiguration
import com.melanoxy.noteelus.data.local.domain.model.AppConfiguration
import com.melanoxy.noteelus.ui.components.items.twoPaneLayout.ClearFocusWhenDrawerOpens
import com.melanoxy.noteelus.ui.components.items.twoPaneLayout.keepDrawerOnResize
import com.melanoxy.noteelus.ui.components.items.twoPaneLayout.noFocusWhileDrawerClosed
import com.melanoxy.noteelus.ui.components.utils.LocalIsSoftKeyboardOpen
import com.melanoxy.noteelus.ui.screens.noteeMainScreen.ExplorerContent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.searchbar_search_hint
import org.jetbrains.compose.resources.getString
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

// The explorer drawer of a phone over the real editor screen, with the keyboard open
class DrawerFocusTest {

    private val app = EditorTestApp()

    // The texts the field sent, to know that a key did reach it
    private val sentByTheField = CopyOnWriteArrayList<String>()

    private lateinit var drawerState: DrawerState
    private lateinit var drawerScope: CoroutineScope
    private lateinit var focusManager: FocusManager
    private var screenWidth by mutableStateOf(800.dp)
    private var screenHeight by mutableStateOf(600.dp)

    private val screen = TestScene {
        drawerState = rememberDrawerState(DrawerValue.Closed)
        drawerScope = rememberCoroutineScope()
        focusManager = LocalFocusManager.current
        CompositionLocalProvider(
            LocalAppConfiguration provides AppConfiguration(screenWidth, screenHeight),
            LocalIsSoftKeyboardOpen provides true
        ) {
            Box(Modifier.size(screenWidth, screenHeight)) {
                ModalDrawer(
                    modifier = Modifier.keepDrawerOnResize(drawerState),
                    drawerState = drawerState,
                    drawerContent = {
                        Column(Modifier.noFocusWhileDrawerClosed(drawerState)) {
                            ExplorerContent(app.sharedComponentViewModel.actionBarUiState)
                        }
                    }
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

    // A hardware keyboard moves the focus with Tab and the arrows, and old Android hands it on by
    // itself after a clear, searching down from the top. The closed drawer waits left of the
    // screen: a field there would get the keyboard of a phone with nothing in sight to type in
    @Test
    fun aFocusMovedAroundNeverGoesIntoTheClosedDrawer() = runBlocking {
        val (folder, notes) = app.folder("Folder", "One" to "alpha text")
        app.ui { app.clickNote(folder, notes[0]) }
        app.waitForEditorText("alpha text")
        app.settle()

        listOf(FocusDirection.Down, FocusDirection.Previous, FocusDirection.Next, FocusDirection.Left).forEach { direction ->
            app.ui { focusManager.clearFocus() }
            val reached = List(30) {
                app.ui { focusManager.moveFocus(direction) }
                screen.focusedBounds
            }
            assertTrue(
                reached.none { it != null && it.right <= 0 },
                "$direction took the focus into the closed drawer: $reached"
            )
            // It goes around the screen itself instead
            assertTrue(reached.any { it != null }, "$direction never moved the focus")
        }
    }

    // The open drawer's search bar takes the focus on a tap, and gives it up as soon as the drawer
    // starts to close: closed, it would keep the keyboard up over the note
    @Test
    fun theSearchBarOfTheDrawerLetsTheFocusGoWhenTheDrawerCloses() = runBlocking {
        app.settle()
        app.ui { drawerScope.launch { drawerState.open() } }
        app.settle()
        screen.clockMillis = 1_000
        // The drawer is open at its anchor a moment before its slide ends. Until a frame has
        // composed that end, a press on it catches the moving drawer instead of reaching the field
        app.waitUntil("the drawer is open and still") { drawerState.isOpen && !drawerState.isAnimationRunning }
        screen.renderFrame()

        val hint = getString(Res.string.searchbar_search_hint)
        screen.clickOn { it.config.getOrNull(SemanticsProperties.Text)?.any { text -> text.text == hint } == true }
        app.waitUntil("the search bar of the drawer has the focus") {
            screen.focusedFieldSelection == TextRange(0)
        }

        // The drawer slides closed in 256 ms from a frame at the time 1 000. The clock held at
        // 1 100 keeps it on the way
        val openOffset = drawerState.offset
        app.ui { drawerScope.launch { drawerState.close() } }
        app.settle()
        screen.clockMillis = 1_100
        app.waitUntil("the drawer is on its way") { drawerState.offset < openOffset }
        app.waitUntil("the search bar has lost the focus") { screen.focusedBounds == null }
        assertTrue(drawerState.isOpen)

        screen.clockMillis = 2_000
        app.waitUntil("the drawer is closed") { drawerState.isClosed }
        app.settle()
        assertEquals(null, screen.focusedBounds)
    }

    // A phone's width more than doubles when turned from portrait (360 dp) to landscape (800 dp).
    // The closed drawer must stay closed at the new width (-800 px), and the editor keeps its focus
    @Test
    fun turningThePhoneFromPortraitToLandscapeKeepsTheDrawerClosedAndTheEditorFocused() = runBlocking {
        app.ui {
            screenWidth = 360.dp
            screenHeight = 600.dp
        }
        val (folder, notes) = app.folder("Folder", "One" to "alpha text")
        app.ui { app.clickNote(folder, notes[0]) }
        app.waitForEditorText("alpha text")
        app.settle()
        screen.clickAt(EDITOR_FIRST_LINE_X, EDITOR_FIRST_LINE_Y)
        app.waitUntil("the field has the focus in portrait") {
            screen.focusedFieldSelection == TextRange("alpha text".length)
        }
        assertTrue(drawerState.isClosed)
        assertEquals(DrawerValue.Closed, drawerState.targetValue)
        assertEquals(-360f, drawerState.offset)

        // Portrait (360 dp) -> landscape (800 dp, more than twice 360 dp)
        app.ui {
            screenWidth = 800.dp
            screenHeight = 360.dp
        }
        app.settle()
        assertTrue(drawerState.isClosed, "turning to landscape opened the drawer")
        assertEquals(DrawerValue.Closed, drawerState.targetValue)
        assertEquals(-800f, drawerState.offset)
        assertEquals(TextRange("alpha text".length), screen.focusedFieldSelection)

        sentByTheField.clear()
        screen.typeText("!")
        app.waitUntil("the editor receives the key in landscape") { sentByTheField.contains("alpha text!") }

        // Open in portrait -> still open in landscape
        app.ui {
            screenWidth = 360.dp
            screenHeight = 600.dp
        }
        screen.renderFrame()
        app.ui { drawerScope.launch { drawerState.open() } }
        screen.renderFrame()
        screen.clockMillis = 1_000
        screen.renderFrame()
        app.waitUntil("the drawer is open in portrait") { drawerState.isOpen && !drawerState.isAnimationRunning }
        assertEquals(0f, drawerState.offset)

        app.ui {
            screenWidth = 800.dp
            screenHeight = 360.dp
        }
        screen.renderFrame()
        assertTrue(drawerState.isOpen)
        assertEquals(DrawerValue.Open, drawerState.targetValue)
        assertEquals(0f, drawerState.offset)
    }
}
