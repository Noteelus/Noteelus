package com.melanoxy.noteelus.app

import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.App
import com.melanoxy.noteelus.core.filekit.AppConfiguration
import com.melanoxy.noteelus.app.editor.EditorTestApp
import com.melanoxy.noteelus.testing.core.TestScene
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

// The whole app as it opens on the desktop, with what this device kept of its last run
class ReopenLastNoteTest {

    private val app = EditorTestApp()
    private var screen: TestScene? = null
    private val preferences = app.userPreferencesRepository

    @AfterTest
    fun closeApp() {
        screen?.close()
        app.close()
    }

    private fun launch() {
        screen = TestScene { App(AppConfiguration(800.dp, 600.dp)) }
    }

    private suspend fun lastOpenNoteId(): Long? = preferences.userPreferencesFlow.first().lastOpenNoteId

    // The launch is done with the note it kept once it writes it down, here none
    private suspend fun waitForTheLaunchToKeepADraft() {
        app.waitUntil("the launch keeps a draft, it keeps note ${lastOpenNoteId()}") { lastOpenNoteId() == null }
        app.settle()
    }

    @Test
    fun aLaunchReopensTheLastNote() = runBlocking {
        val (_, notes) = app.folder("Folder", "One" to "alpha text", "Two" to "beta text")
        preferences.setLastOpenNoteId(notes[1].id)

        launch()

        app.waitUntil("the last note is open") { app.openNoteId == notes[1].id }
        assertEquals("beta text", app.editorText)
        app.waitForTabs(2)
    }

    @Test
    fun aLaunchWithTheSettingOffStartsOnADraft() = runBlocking {
        val (_, notes) = app.folder("Folder", "One" to "alpha text")
        preferences.setLastOpenNoteId(notes[0].id)
        preferences.setReopenLastNoteAtLaunch(false)

        launch()

        waitForTheLaunchToKeepADraft()
        assertNull(app.openNoteId)
        assertEquals("", app.editorText)
    }

    @Test
    fun aLaunchAfterTheLastNoteWasDeletedStartsOnADraft() = runBlocking {
        val (_, notes) = app.folder("Folder", "One" to "alpha text")
        preferences.setLastOpenNoteId(notes[0].id)
        app.noteRepository.deleteNote(notes[0].id)

        launch()

        waitForTheLaunchToKeepADraft()
        assertNull(app.openNoteId)
        assertEquals("", app.editorText)
    }

    // Each note opened is the one the next launch reopens, and a draft leaves none to reopen
    @Test
    fun theNoteOpenIsKeptForTheNextLaunch() = runBlocking {
        val (folder, notes) = app.folder("Folder", "One" to "alpha text", "Two" to "beta text")
        val (emptyFolder, _) = app.folder("Empty")
        launch()
        waitForTheLaunchToKeepADraft()

        app.ui { app.clickNote(folder, notes[1]) }
        app.waitUntil("the note open is kept") { lastOpenNoteId() == notes[1].id }

        app.ui { app.clickFolder(emptyFolder) }
        app.waitUntil("the draft is kept as no note") { lastOpenNoteId() == null }
    }
}
