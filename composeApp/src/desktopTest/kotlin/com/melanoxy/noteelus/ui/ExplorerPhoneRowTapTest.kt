package com.melanoxy.noteelus.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import com.melanoxy.noteelus.data.local.domain.entities.folder.FolderEntity
import com.melanoxy.noteelus.data.local.domain.model.NotePlace
import com.melanoxy.noteelus.ui.components.items.twoPaneLayout.TwoPaneEvent
import com.melanoxy.noteelus.ui.screens.composition.LocalPaneIsTouch
import com.melanoxy.noteelus.ui.screens.editor.EditorTestApp
import com.melanoxy.noteelus.ui.screens.editor.TestScene
import com.melanoxy.noteelus.ui.screens.noteeMainScreen.ExplorerContent
import com.melanoxy.noteelus.ui.theme.NoteeTheme
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

// On a phone a tap on a note row closes the drawer over the note chosen (the Pixel lot's review);
// a folder opens in place, and a desktop's click leaves the layout alone
class ExplorerPhoneRowTapTest {

    private val app = EditorTestApp()
    private val repository = app.noteRepository
    private val viewModel = app.sharedComponentViewModel

    @AfterTest
    fun tearDown() = app.close()

    private fun text(value: String): (SemanticsNode) -> Boolean =
        { it.config.getOrNull(SemanticsProperties.Text)?.any { text -> text.text == value } == true }

    // Taps the row and says what the layout was asked within a moment
    private suspend fun tapAndListen(isTouch: Boolean, row: String): TwoPaneEvent? = runBlocking {
        val folderId = repository.createFolder(FolderEntity(name = "Dossier"))
        val noteId = repository.createNewNote(NotePlace.Folder(folderId))
        repository.renameNote(noteId, "Ma note")
        var event: TwoPaneEvent? = null
        TestScene(width = 400) {
            CompositionLocalProvider(LocalPaneIsTouch provides isTouch) {
                NoteeTheme { Column(Modifier.fillMaxSize()) { ExplorerContent(viewModel.actionBarUiState) { } } }
            }
        }.use { scene ->
            val listener = launch(Dispatchers.Default, start = CoroutineStart.UNDISPATCHED) {
                event = viewModel.twoPaneLayoutUiState.twoPaneLayoutEventSharedFlow.first()
            }
            app.settle()
            if (row == "Ma note") {
                scene.clickOn(text("Dossier"))
                app.waitUntil("the folder opens") { scene.boundsOf(text("Ma note")) != null }
            }
            scene.clickOn(text(row))
            withTimeoutOrNull(1_500) { listener.join() }
            listener.cancel()
        }
        event
    }

    @Test
    fun aTapOnANoteRowOnAPhoneClosesTheDrawer() = runBlocking {
        assertEquals(TwoPaneEvent.CloseDrawer, tapAndListen(isTouch = true, row = "Ma note"))
    }

    @Test
    fun aTapOnAFolderLeavesTheDrawerOpen() = runBlocking {
        assertNull(tapAndListen(isTouch = true, row = "Dossier"))
    }

    @Test
    fun aClickOnANoteRowOnTheDesktopLeavesTheLayoutAlone() = runBlocking {
        assertNull(tapAndListen(isTouch = false, row = "Ma note"))
    }
}
