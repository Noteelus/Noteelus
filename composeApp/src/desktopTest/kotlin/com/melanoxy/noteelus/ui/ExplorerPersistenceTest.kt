package com.melanoxy.noteelus.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import com.melanoxy.noteelus.data.notes.repository.userPreferencesRepository.UserPreferencesRepository
import com.melanoxy.noteelus.ui.screens.editor.EditorTestApp
import com.melanoxy.noteelus.ui.screens.editor.TestScene
import com.melanoxy.noteelus.ui.screens.noteeMainScreen.ExplorerContent
import com.melanoxy.noteelus.ui.components.fileTree.ExplorerElement
import com.melanoxy.noteelus.core.designsystem.tree.tree.Tree
import com.melanoxy.noteelus.core.designsystem.theme.NoteeTheme
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.runBlocking
import java.util.Locale
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

// The preferences as Room gives them, unless a test holds them back: a slow read at launch
private class HeldPreferences(real: UserPreferencesRepository) : UserPreferencesRepository by real {
    val isHeld = MutableStateFlow(false)
    override val userPreferencesFlow = flow {
        isHeld.first { !it }
        emitAll(real.userPreferencesFlow)
    }
}

class ExplorerPersistenceTest {

    private lateinit var preferences: HeldPreferences
    private val app = EditorTestApp(userPreferences = { real -> HeldPreferences(real).also { preferences = it } })
    private val realLocale = Locale.getDefault()

    @BeforeTest
    fun setUp() {
        Locale.setDefault(Locale.US)
    }

    @AfterTest
    fun tearDown() {
        app.close()
        Locale.setDefault(realLocale)
    }

    // The favourites filter writes explorerFavouritesOnly, and starts filtered when stored
    @Test
    fun favouritesFilterWritesPreferenceAndStartsFilteredWhenStored() = runBlocking {
        val (_, notes) = app.folder("Folder", "Fav Note" to "1", "Plain Note" to "2")
        app.noteRepository.setFavorite(notes.first { it.title == "Fav Note" }.id, true)
        app.settle()

        assertEquals(false, app.userPreferencesRepository.userPreferencesFlow.first().explorerFavouritesOnly)

        TestScene {
            NoteeTheme { Column(Modifier.fillMaxSize()) { ExplorerContent(app.sharedComponentViewModel.actionBarUiState) } }
        }.use { screen ->
            fun shown(text: String) = screen.boundsOf { node ->
                node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == text } == true
            } != null
            fun clickRibbon() = screen.clickOn {
                it.config.getOrNull(SemanticsProperties.ContentDescription)?.contains("Favourites only") == true
            }

            app.waitUntil("folder is shown") { shown("Folder") }

            // Toggle ribbon on
            clickRibbon()
            app.waitUntil("preference is written as true") {
                app.userPreferencesRepository.userPreferencesFlow.first().explorerFavouritesOnly
            }
            assertTrue(app.userPreferencesRepository.userPreferencesFlow.first().explorerFavouritesOnly)
        }

        // Start new composition with explorerFavouritesOnly set to true: starts filtered
        app.userPreferencesRepository.setExplorerFavouritesOnly(true)
        app.settle()

        TestScene {
            NoteeTheme { Column(Modifier.fillMaxSize()) { ExplorerContent(app.sharedComponentViewModel.actionBarUiState) } }
        }.use { screen ->
            fun shown(text: String) = screen.boundsOf { node ->
                node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == text } == true
            } != null

            app.waitUntil("starts with filter on, fav note shown and plain note not shown") {
                shown("Fav Note") && !shown("Plain Note")
            }
        }
    }

    // Opening a folder by hand stores its id; closing it removes it. While a search or the favourites filter is on, nothing is stored
    @Test
    fun openingFolderByHandStoresIdAndClosingRemovesItAndFilterDoesNotStore() = runBlocking {
        val (folderA, _) = app.folder("FolderA", "NoteA" to "1")
        val (folderB, _) = app.folder("FolderB", "NoteB" to "2")
        app.settle()

        assertEquals("", app.userPreferencesRepository.userPreferencesFlow.first().explorerOpenFolderIds)

        TestScene {
            NoteeTheme { Column(Modifier.fillMaxSize()) { ExplorerContent(app.sharedComponentViewModel.actionBarUiState) } }
        }.use { screen ->
            fun shown(text: String) = screen.boundsOf { node ->
                node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == text } == true
            } != null
            fun click(text: String) = screen.clickOn { node ->
                node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == text } == true
            }
            fun clickRibbon() = screen.clickOn {
                it.config.getOrNull(SemanticsProperties.ContentDescription)?.contains("Favourites only") == true
            }

            app.waitUntil("folders are shown") { shown("FolderA") && shown("FolderB") }

            // Click FolderA to open it by hand
            click("FolderA")
            app.waitUntil("FolderA id is stored") {
                app.userPreferencesRepository.userPreferencesFlow.first().explorerOpenFolderIds == "${folderA.id}"
            }
            assertTrue(shown("NoteA"))

            // Click FolderB to open it by hand
            click("FolderB")
            app.waitUntil("both folder ids are stored") {
                val ids = app.userPreferencesRepository.userPreferencesFlow.first().explorerOpenFolderIds.split(",").toSet()
                ids == setOf("${folderA.id}", "${folderB.id}")
            }
            assertTrue(shown("NoteB"))

            // Click FolderA to close it
            click("FolderA")
            app.waitUntil("FolderA id is removed") {
                app.userPreferencesRepository.userPreferencesFlow.first().explorerOpenFolderIds == "${folderB.id}"
            }

            // Click FolderB to close it
            click("FolderB")
            app.waitUntil("FolderB id is removed") {
                app.userPreferencesRepository.userPreferencesFlow.first().explorerOpenFolderIds == ""
            }

            // Now turn on favourites filter: it opens displayed folders
            clickRibbon()
            app.settle()
            // While filter is on, nothing is stored!
            assertEquals("", app.userPreferencesRepository.userPreferencesFlow.first().explorerOpenFolderIds)
        }
    }

    // With explorerOpenFolderIds set before ExplorerContent is composed, exactly those folders open at first composition, and an id of a deleted folder is ignored
    @Test
    fun explorerOpenFolderIdsRestoresAtFirstCompositionAndIgnoresDeletedId() = runBlocking {
        val (folderA, _) = app.folder("FolderA", "NoteA" to "1")
        val (folderB, _) = app.folder("FolderB", "NoteB" to "2")
        val deletedFolderId = 99999L
        app.userPreferencesRepository.setExplorerOpenFolderIds(setOf(folderA.id, deletedFolderId))
        app.settle()

        TestScene {
            NoteeTheme { Column(Modifier.fillMaxSize()) { ExplorerContent(app.sharedComponentViewModel.actionBarUiState) } }
        }.use { screen ->
            fun shown(text: String) = screen.boundsOf { node ->
                node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == text } == true
            } != null

            app.waitUntil("FolderA and FolderB are shown") { shown("FolderA") && shown("FolderB") }

            // Exactly FolderA should be open (NoteA shown), FolderB closed (NoteB not shown)
            app.waitUntil("FolderA is open and FolderB is closed") {
                shown("NoteA") && !shown("NoteB")
            }
            assertTrue(shown("NoteA"), "FolderA's NoteA should be visible")
            assertFalse(shown("NoteB"), "FolderB's NoteB should not be visible")
        }
    }

    // The rows show before the preferences are read. A folder opened by hand meanwhile stays open
    // once they come, beside the folder they say was open last time
    @Test
    fun aFolderOpenedBeforeThePreferencesAreReadStaysOpenWhenTheyCome() = runBlocking {
        val (kept, _) = app.folder("Kept", "k" to "1")
        app.folder("Opened", "o" to "2")
        app.userPreferencesRepository.setExplorerOpenFolderIds(setOf(kept.id))
        preferences.isHeld.value = true

        lateinit var tree: Tree<ExplorerElement>
        TestScene {
            NoteeTheme { Column(Modifier.fillMaxSize()) { ExplorerContent(app.sharedComponentViewModel.actionBarUiState) { tree = it } } }
        }.use { screen ->
            fun rows(): List<String> {
                var names = emptyList<String>()
                app.ui { names = tree.nodes.map { it.name } }
                return names
            }
            app.waitUntil("the rows show before the preferences, they are ${rows()}") { rows() == listOf("Kept", "Opened") }
            screen.clickOn { node -> node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == "Opened" } == true }
            app.waitUntil("the folder opens, rows are ${rows()}") { rows() == listOf("Kept", "Opened", "o") }

            preferences.isHeld.value = false
            app.waitUntil("the folder of last time opens too, rows are ${rows()}") { rows() == listOf("Kept", "k", "Opened", "o") }
            app.settle()
            assertEquals(listOf("Kept", "k", "Opened", "o"), rows(), "nothing closed it afterwards")
        }
    }
}
