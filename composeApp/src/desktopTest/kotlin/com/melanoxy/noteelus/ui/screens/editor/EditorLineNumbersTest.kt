package com.melanoxy.noteelus.ui.screens.editor

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.LocalAppConfiguration
import com.melanoxy.noteelus.data.local.domain.model.AppConfiguration
import kotlinx.coroutines.runBlocking
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

// The editor's line numbers count the note's lines, not the screen's (the Pixel pass, finding 8): a
// line soft wrapped over several screen lines has one number, at its first screen line
class EditorLineNumbersTest {

    private val app = EditorTestApp()

    // A phone's width, where a long line wraps
    private val screen = TestScene(width = 400) {
        CompositionLocalProvider(LocalAppConfiguration provides AppConfiguration(400.dp, 600.dp)) {
            EditorScreen(
                editorUiState = app.editorViewModel.editorUiState,
                onEditorTextFieldValueChange = app.editorViewModel::onEditorTextFieldValueChange,
                onKeyShortcutPressed = app.editorViewModel::onKeyShortcutPressed
            )
        }
    }

    @AfterTest
    fun closeApp() {
        screen.close()
        app.close()
    }

    private val long = "Une ligne assez longue pour tenir sur plusieurs lignes de l'écran d'un téléphone, et même plus encore"

    @Test
    fun aWrappedLineHasOneNumberAndTheNextLineTheNextNumber() = runBlocking {
        val note = "# Titres\n$long\nfin"
        val (folder, entities) = app.folder("Folder", "Note" to note)
        app.ui { app.clickNote(folder, entities[0]) }
        app.waitForEditorText(note)
        app.waitUntil("the numbers are drawn") { screen.renderFrame(); screen.texts.any { it.first == " 3" } }
        val numbers = screen.texts.filter { it.first.trim().toIntOrNull() != null }
        assertEquals(listOf(" 1", " 2", " 3"), numbers.map { it.first }, "one number for each line of the note")
        val second = numbers[1].second
        val third = numbers[2].second
        // The long line takes more than one screen line: « fin » is numbered 3, under its last one
        assertTrue(third.top - second.top > second.height * 1.5f, "line 3 stands under the wrapped line 2: $second, $third")
    }
}
