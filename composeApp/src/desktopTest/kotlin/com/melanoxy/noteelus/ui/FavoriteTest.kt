package com.melanoxy.noteelus.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import com.melanoxy.noteelus.ui.components.items.actionBar.ActionBarAction
import com.melanoxy.noteelus.ui.icons.ActionbarIconPack
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Bookmark
import com.melanoxy.noteelus.ui.icons.actionbariconpack.BookmarkFilled
import com.melanoxy.noteelus.ui.screens.editor.EditorTestApp
import com.melanoxy.noteelus.ui.screens.editor.TestScene
import com.melanoxy.noteelus.ui.screens.noteeMainScreen.ExplorerContent
import com.melanoxy.noteelus.ui.theme.NoteeTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import java.util.Locale
import com.melanoxy.noteelus.ui.theme.SteelBlueColor
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class FavoriteTest {

    private val app = EditorTestApp()
    private val realLocale = Locale.getDefault()

    @BeforeTest
    fun setLocale() {
        Locale.setDefault(Locale.US)
    }

    @AfterTest
    fun tearDown() {
        Locale.setDefault(realLocale)
        app.close()
    }

    @Test
    fun theFavoriActionTurnsTheOpenNoteFlagOnThenOffInTheDatabase() = runBlocking {
        val (folder, notes) = app.folder("Folder", "Note" to "content")
        val note = notes.single()
        app.noteRepository.noteEditorSession.openNote(note.id)
        app.settle()

        app.sharedComponentViewModel.onActionClick(ActionBarAction.BookmarkCurrentNote)
        app.settle()
        assertEquals(true, app.noteDao.getNoteById(note.id).first()?.isFavorite)

        app.sharedComponentViewModel.onActionClick(ActionBarAction.BookmarkCurrentNote)
        app.settle()
        assertEquals(false, app.noteDao.getNoteById(note.id).first()?.isFavorite)
    }

    @Test
    fun withNoNoteOpenItShowsTheMessageAndChangesNothing() = runBlocking {
        app.noteeManager.snackbars.clear()

        app.sharedComponentViewModel.onActionClick(ActionBarAction.BookmarkCurrentNote)
        app.settle()

        assertEquals(
            listOf("Open a note to make it a favourite"),
            app.noteeManager.snackbars.map { it.toTextString() }
        )
        assertEquals(emptyList(), app.noteRepository.getFavoriteNotesFlow().first())
    }

    @Test
    fun thePanelIconIsTheFilledBlueVariantWhileTheOpenNoteIsAFavourite() = runBlocking {
        val (folder, notes) = app.folder("Folder", "Note" to "content")
        val note = notes.single()
        app.noteRepository.noteEditorSession.openNote(note.id)
        app.settle()
        fun favouriteItem() = app.sharedComponentViewModel.actionBarUiState.actionStateItems.first()

        // Not a favourite: the outline, in the colour of the other icons
        assertEquals(ActionbarIconPack.Bookmark, favouriteItem().imageVector)
        assertEquals(null, favouriteItem().iconTint)

        app.noteRepository.setFavorite(note.id, true)
        app.settle()

        assertEquals(ActionbarIconPack.BookmarkFilled, favouriteItem().imageVector)
        assertEquals(SteelBlueColor, favouriteItem().iconTint)

        app.noteRepository.setFavorite(note.id, false)
        app.settle()

        assertEquals(ActionbarIconPack.Bookmark, favouriteItem().imageVector)
        assertEquals(null, favouriteItem().iconTint)
    }

    @Test
    fun aFavouriteRowShowsTheMarkAndAPlainNoteRowDoesNot() = runBlocking {
        val (folder, notes) = app.folder("Folder", "Fav Note" to "text 1", "Plain Note" to "text 2")
        app.noteRepository.setFavorite(notes[0].id, true)
        app.settle()

        TestScene {
            NoteeTheme {
                Column(Modifier.fillMaxSize()) {
                    ExplorerContent(app.sharedComponentViewModel.actionBarUiState)
                }
            }
        }.use { screen ->
            app.waitUntil("Folder is displayed") {
                screen.boundsOf { it.config.getOrNull(SemanticsProperties.Text)?.any { text -> text.text == "Folder" } == true } != null
            }
            screen.clickOn { it.config.getOrNull(SemanticsProperties.Text)?.any { text -> text.text == "Folder" } == true }
            app.settle()

            app.waitUntil("both notes are displayed in the tree") {
                screen.boundsOf { it.config.getOrNull(SemanticsProperties.Text)?.any { text -> text.text == "Fav Note" } == true } != null &&
                screen.boundsOf { it.config.getOrNull(SemanticsProperties.Text)?.any { text -> text.text == "Plain Note" } == true } != null
            }

            assertTrue(
                screen.boundsOf {
                    it.config.getOrNull(SemanticsProperties.Text)?.any { text -> text.text == "Fav Note" } == true &&
                    it.config.getOrNull(SemanticsProperties.ContentDescription)?.contains("Favourite note") == true
                } != null,
                "Fav Note's row should show the bookmark mark"
            )

            assertTrue(
                screen.boundsOf {
                    it.config.getOrNull(SemanticsProperties.Text)?.any { text -> text.text == "Plain Note" } == true &&
                    it.config.getOrNull(SemanticsProperties.ContentDescription)?.contains("Favourite note") == true
                } == null,
                "Plain Note's row should not show the bookmark mark"
            )
        }
    }

    @Test
    fun togglingFavoriAddsTheMarkToTheRowAndTogglingAgainRemovesIt() = runBlocking {
        val (folder, notes) = app.folder("Folder", "Toggle Note" to "text")
        val note = notes.single()
        app.noteRepository.noteEditorSession.openNote(note.id)
        app.settle()

        TestScene {
            NoteeTheme {
                Column(Modifier.fillMaxSize()) {
                    ExplorerContent(app.sharedComponentViewModel.actionBarUiState)
                }
            }
        }.use { screen ->
            app.waitUntil("Folder is displayed") {
                screen.boundsOf { it.config.getOrNull(SemanticsProperties.Text)?.any { text -> text.text == "Folder" } == true } != null
            }
            screen.clickOn { it.config.getOrNull(SemanticsProperties.Text)?.any { text -> text.text == "Folder" } == true }
            app.settle()

            app.waitUntil("Toggle Note is displayed in the tree") {
                screen.boundsOf { it.config.getOrNull(SemanticsProperties.Text)?.any { text -> text.text == "Toggle Note" } == true } != null
            }

            assertTrue(
                screen.boundsOf {
                    it.config.getOrNull(SemanticsProperties.Text)?.any { text -> text.text == "Toggle Note" } == true &&
                    it.config.getOrNull(SemanticsProperties.ContentDescription)?.contains("Favourite note") == true
                } == null
            )

            app.sharedComponentViewModel.onActionClick(ActionBarAction.BookmarkCurrentNote)
            app.settle()

            app.waitUntil("the bookmark mark appears on the row") {
                screen.boundsOf {
                    it.config.getOrNull(SemanticsProperties.Text)?.any { text -> text.text == "Toggle Note" } == true &&
                    it.config.getOrNull(SemanticsProperties.ContentDescription)?.contains("Favourite note") == true
                } != null
            }

            app.sharedComponentViewModel.onActionClick(ActionBarAction.BookmarkCurrentNote)
            app.settle()

            app.waitUntil("the bookmark mark is removed from the row") {
                screen.boundsOf {
                    it.config.getOrNull(SemanticsProperties.Text)?.any { text -> text.text == "Toggle Note" } == true &&
                    it.config.getOrNull(SemanticsProperties.ContentDescription)?.contains("Favourite note") == true
                } == null
            }
        }
    }

    @Test
    // The owner wants no mark on the tab: the explorer's row and the Favori icon show it
    fun theTabOfAFavouriteCarriesNoMark() = runBlocking {
        val (folder, notes) = app.folder("Folder", "Note" to "text")
        app.noteRepository.noteEditorSession.openNote(notes[0].id)
        app.settle()

        val tabBefore = app.tabs.tabListStateFlow.value.single { it.noteId == notes[0].id }
        assertEquals(false, tabBefore.isFavorite)

        TestScene {
            NoteeTheme {
                com.melanoxy.noteelus.ui.components.items.noteeTab.NoteeTabContent(noteeTabUiState = app.tabs)
            }
        }.use { screen ->
            assertTrue(
                screen.boundsOf { it.config.getOrNull(SemanticsProperties.ContentDescription)?.contains("Favourite note") == true } == null
            )

            app.noteRepository.setFavorite(notes[0].id, true)
            app.settle()

            val tabAfter = app.tabs.tabListStateFlow.value.single { it.noteId == notes[0].id }
            assertEquals(true, tabAfter.isFavorite)

            app.settle()
            assertTrue(
                screen.boundsOf { it.config.getOrNull(SemanticsProperties.ContentDescription)?.contains("Favourite note") == true } == null
            )
        }
    }
}
