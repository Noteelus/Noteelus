package com.melanoxy.noteelus.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import com.melanoxy.noteelus.data.local.domain.entities.folder.FolderEntity
import com.melanoxy.noteelus.data.local.domain.entities.note.NoteEntity
import com.melanoxy.noteelus.ui.components.fileTree.FolderElement
import com.melanoxy.noteelus.ui.components.fileTree.NoteElement
import com.melanoxy.noteelus.ui.components.fileTree.favouriteExplorerFolders
import com.melanoxy.noteelus.ui.screens.editor.EditorTestApp
import com.melanoxy.noteelus.ui.screens.editor.TestScene
import com.melanoxy.noteelus.ui.screens.noteeMainScreen.ExplorerContent
import com.melanoxy.noteelus.ui.theme.NoteeTheme
import kotlinx.coroutines.runBlocking
import java.util.Locale
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals

// The ribbon beside Nom | Date: the explorer shows only the favourite notes, in their folders
class FavouritesFilterTest {

    private val app = EditorTestApp()
    private val realLocale = Locale.getDefault()

    @BeforeTest
    fun setLocale() {
        Locale.setDefault(Locale.US)
    }

    @AfterTest
    fun tearDown() {
        app.close()
        Locale.setDefault(realLocale)
    }

    @Test
    fun onlyTheFavouritesStayAndAFolderWithoutOneGoes() {
        val folderA = FolderEntity(id = 1, name = "A")
        val folderB = FolderEntity(id = 2, name = "B")
        fun note(id: Long, folder: FolderEntity, favourite: Boolean) = NoteElement(
            id = id, name = "N$id", folderEntity = folder,
            noteEntity = NoteEntity(id = id, folderId = folder.id, title = "N$id", content = "", isFavorite = favourite),
        )
        val folders = listOf(
            FolderElement(1, "A", listOf(note(1, folderA, true), note(2, folderA, false)), folderA),
            FolderElement(2, "B", listOf(note(3, folderB, false)), folderB),
        )

        val kept = favouriteExplorerFolders(folders)

        assertEquals(listOf("A"), kept.map { it.name })
        assertEquals(listOf("N1"), kept.single().children.map { it.name })
    }

    @Test
    fun theRibbonShowsOnlyTheFavouritesOpenedThenPutsTheTreeBack() = runBlocking {
        val (_, notes) = app.folder("Folder", "Fav Note" to "1", "Plain Note" to "2")
        app.folder("Other", "Other Note" to "3")
        app.noteRepository.setFavorite(notes.first { it.title == "Fav Note" }.id, true)
        app.settle()

        TestScene {
            NoteeTheme { Column(Modifier.fillMaxSize()) { ExplorerContent(app.sharedComponentViewModel.actionBarUiState) } }
        }.use { screen ->
            fun shown(text: String) = screen.boundsOf { node ->
                node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == text } == true
            } != null
            fun clickRibbon() = screen.clickOn {
                it.config.getOrNull(SemanticsProperties.ContentDescription)?.contains("Favourites only") == true
            }

            app.waitUntil("both folders are listed, closed") { shown("Folder") && shown("Other") && !shown("Fav Note") }

            clickRibbon()
            app.waitUntil("only the favourite shows, its folder opened") {
                shown("Fav Note") && !shown("Plain Note") && !shown("Other")
            }

            clickRibbon()
            app.waitUntil("the whole tree is back, as closed as before") {
                shown("Folder") && shown("Other") && !shown("Fav Note")
            }
        }
    }

    @Test
    fun withNoFavouriteItSaysSo() = runBlocking {
        app.folder("Folder", "Note" to "1")
        app.settle()

        TestScene {
            NoteeTheme { Column(Modifier.fillMaxSize()) { ExplorerContent(app.sharedComponentViewModel.actionBarUiState) } }
        }.use { screen ->
            fun shown(text: String) = screen.boundsOf { node ->
                node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == text } == true
            } != null

            app.waitUntil("the folder is listed") { shown("Folder") }
            screen.clickOn {
                it.config.getOrNull(SemanticsProperties.ContentDescription)?.contains("Favourites only") == true
            }
            app.waitUntil("the explorer says there is no favourite") { shown("No favourite note") && !shown("Folder") }
        }
    }
}
