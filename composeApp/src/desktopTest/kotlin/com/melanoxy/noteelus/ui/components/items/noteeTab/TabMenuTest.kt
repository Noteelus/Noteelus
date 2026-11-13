package com.melanoxy.noteelus.ui.components.items.noteeTab

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import com.melanoxy.noteelus.ui.screens.noteeMainScreen.ExplorerContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import com.melanoxy.noteelus.data.local.domain.entities.note.NoteEntity
import com.melanoxy.noteelus.data.local.domain.model.DarkBackground
import com.melanoxy.noteelus.data.local.domain.model.ThemeMode
import com.melanoxy.noteelus.ui.components.fileTree.folderKey
import com.melanoxy.noteelus.ui.screens.editor.EditorTestApp
import com.melanoxy.noteelus.ui.screens.editor.TestScene
import com.melanoxy.noteelus.ui.theme.NoteeColors
import com.melanoxy.noteelus.ui.theme.NoteeTheme
import com.melanoxy.noteelus.ui.theme.darkNoteeColors
import com.melanoxy.noteelus.ui.theme.lightNoteeColors
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.explorer_copy_suffix
import noteelus.composeapp.generated.resources.explorer_menu_duplicate
import noteelus.composeapp.generated.resources.explorer_tool_delete
import noteelus.composeapp.generated.resources.explorer_tool_rename
import noteelus.composeapp.generated.resources.tab_menu_add_favourite
import noteelus.composeapp.generated.resources.tab_menu_remove_favourite
import noteelus.composeapp.generated.resources.tab_menu_reveal
import org.jetbrains.compose.resources.getString
import kotlin.math.abs
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

// A tab's menu, on a right click or a long press: it acts on the note of that tab, the open one or
// not, through the explorer's own actions, and it never changes the tab that is open
class TabMenuTest {

    private val app = EditorTestApp()

    @AfterTest
    fun closeApp() = app.close()

    private val rename = runBlocking { getString(Res.string.explorer_tool_rename) }
    private val addFavourite = runBlocking { getString(Res.string.tab_menu_add_favourite) }
    private val removeFavourite = runBlocking { getString(Res.string.tab_menu_remove_favourite) }
    private val reveal = runBlocking { getString(Res.string.tab_menu_reveal) }
    private val duplicate = runBlocking { getString(Res.string.explorer_menu_duplicate) }
    private val delete = runBlocking { getString(Res.string.explorer_tool_delete) }

    // Three notes in a folder, the third one open
    private lateinit var notes: List<NoteEntity>
    private var folderId = 0L

    private suspend fun threeNotes() {
        val (folder, made) = app.folder("Dossier", "Un" to "texte un", "Deux" to "texte deux", "Trois" to "texte trois")
        notes = made
        folderId = folder.id
        app.noteRepository.noteEditorSession.openNote(made.first { it.title == "Trois" }.id)
        app.settle()
    }

    private fun note(title: String) = notes.first { it.title == title }
    private val openNoteId get() = app.noteRepository.noteEditorSession.editorStateFlow.value.noteId

    private fun scene(themeMode: ThemeMode = ThemeMode.Light) = TestScene {
        NoteeTheme(themeMode = themeMode, darkBackground = DarkBackground.Graphite) {
            NoteeTabContent(
                noteeTabUiState = app.tabs,
                withDriveWarning = false,
                onTabMenuAction = { noteId, action -> app.sharedComponentViewModel.onActionClick(action.forNote(noteId)) },
            )
        }
    }

    private fun isText(words: String) = { node: SemanticsNode -> node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == words } == true }

    private suspend fun TestScene.tab(title: String) = run {
        app.waitUntil("the tab $title") { boundsOf(isText(title)) != null }
        boundsOf(isText(title))!!
    }

    private suspend fun TestScene.openMenuOf(title: String) {
        val tab = tab(title)
        rightClickAt(tab.center.x, tab.center.y)
        app.waitUntil("the menu of $title is open") { popupTexts.isNotEmpty() }
        // The fade starts at the first frame that meets the popup: let it, then move past its end
        repeat(3) { renderFrame(); clockMillis += 2_000 }
        renderFrame()
    }

    private suspend fun TestScene.choose(entry: String) {
        app.waitUntil("$entry in the menu") { popupTexts.any { it.first == entry } }
        clickOn(isText(entry))
        app.waitUntil("the menu is closed") { renderFrame(); clockMillis += 1_000; popupTexts.isEmpty() }
    }

    @Test
    fun aRightClickOnATabThatIsNotOpenShowsItsMenuAndLeavesTheOpenTab() = runBlocking {
        threeNotes()
        scene().use { scene ->
            scene.openMenuOf("Un")
            assertEquals(listOf(rename, addFavourite, reveal, duplicate, delete), scene.popupTexts.map { it.first })
            assertEquals(note("Trois").id, openNoteId, "the open note stays the open one")
            scene.pressKey(Key.Escape)
            app.waitUntil("the menu is closed") { scene.renderFrame(); scene.clockMillis += 1_000; scene.popupTexts.isEmpty() }
            assertEquals(note("Trois").id, openNoteId)
        }
    }

    @Test
    fun duplicateDuplicatesTheTabsNoteAndOpensTheCopy() = runBlocking {
        threeNotes()
        val copySuffix = getString(Res.string.explorer_copy_suffix)
        val copyTitle = "Deux $copySuffix"
        scene().use { scene ->
            scene.openMenuOf("Deux")
            scene.choose(duplicate)
            app.waitUntil("$copyTitle exists in the database") {
                app.noteDao.getNotesAssociatedWithAFolderFlow(folderId).first().any { it.title == copyTitle }
            }
            val copy = app.noteDao.getNotesAssociatedWithAFolderFlow(folderId).first().first { it.title == copyTitle }
            app.waitUntil("the copy is open") { openNoteId == copy.id }
            assertEquals("texte deux", copy.content, "the content was copied")
        }
    }

    @Test
    fun theFavouriteIsThatOfTheTabsNote() = runBlocking {
        threeNotes()
        scene().use { scene ->
            scene.openMenuOf("Un")
            scene.choose(addFavourite)
            app.waitUntil("Un is a favourite") { app.noteDao.getNoteById(note("Un").id).first()?.isFavorite == true }
            assertEquals(false, app.noteDao.getNoteById(note("Trois").id).first()?.isFavorite, "the open note is not")
            assertEquals(note("Trois").id, openNoteId)

            // Its menu now offers to take it back
            app.waitUntil("the tab knows") { app.tabs.tabListStateFlow.value.first { it.title == "Un" }.isFavorite }
            scene.openMenuOf("Un")
            scene.choose(removeFavourite)
            app.waitUntil("Un is no longer a favourite") { app.noteDao.getNoteById(note("Un").id).first()?.isFavorite == false }
        }
    }

    @Test
    fun renameIsTheExplorersOnTheTabsNote() = runBlocking {
        threeNotes()
        scene().use { scene ->
            scene.openMenuOf("Deux")
            scene.choose(rename)
            app.waitUntil("the explorer's rename dialog") { app.noteeManager.dialogs.isNotEmpty() }
            // The dialog's field holds the tab's title
            TestScene { NoteeTheme { app.noteeManager.dialogs.last().additionalContent!!() } }.use { dialog ->
                app.waitUntil("the field shows Deux") { dialog.textFields.any { it.first == "Deux" } }
                val field = dialog.textFields.first().second
                // A click in the field's middle leaves the caret after the title
                dialog.clickAt(field.x, field.y)
                app.settle()
                dialog.typeText("ième")
                app.waitUntil("the field shows the new name") { dialog.textFields.any { it.first == "Deuxième" } }
            }
            app.confirmDialog()
            app.waitUntil("Deux is renamed") { app.noteDao.getNoteById(note("Deux").id).first()?.title == "Deuxième" }
            assertEquals("Trois", app.noteDao.getNoteById(note("Trois").id).first()?.title)
            assertEquals(note("Trois").id, openNoteId)
        }
    }

    @Test
    fun deleteSendsTheTabsNoteToTheTrashAndTheOpenTabStays() = runBlocking {
        threeNotes()
        scene().use { scene ->
            scene.openMenuOf("Un")
            scene.choose(delete)
            app.waitUntil("the explorer's confirmation") { app.noteeManager.dialogs.isNotEmpty() }
            app.confirmDialog()
            app.waitUntil("Un is in the Corbeille") { app.noteRepository.getTrashFlow().first().any { it.noteId == note("Un").id } }
            app.waitUntil("two tabs left") { app.tabs.tabListStateFlow.value.map { it.title } == listOf("Deux", "Trois") }
            assertEquals(note("Trois").id, openNoteId, "the open note is still open")
            assertEquals("texte trois", app.noteDao.getNoteById(note("Trois").id).first()?.content)
        }
    }

    @Test
    fun showInTheExplorerAsksForTheRowsDownToTheTabsNote() = runBlocking {
        threeNotes()
        scene().use { scene ->
            scene.openMenuOf("Deux")
            scene.choose(reveal)
            val asked = app.sharedComponentViewModel.actionBarUiState.noteToRevealStateFlow
            app.waitUntil("the explorer is asked to show Deux") { asked.value != null }
            assertEquals(listOf(folderKey(folderId), "n${note("Deux").id}"), asked.value)
            assertEquals(note("Trois").id, openNoteId)
        }
    }

    // The explorer opens its folder down to the note and highlights it
    @Test
    fun theExplorerShowsTheTabsNote() = runBlocking {
        threeNotes()
        TestScene {
            NoteeTheme {
                Column(Modifier.fillMaxSize()) { ExplorerContent(app.sharedComponentViewModel.actionBarUiState) }
            }
        }.use { explorer ->
            app.waitUntil("the folder is shown") { explorer.boundsOf(isText("Dossier")) != null }
            app.sharedComponentViewModel.onActionClick(NoteTabMenuAction.Reveal.forNote(note("Deux").id))
            app.waitUntil("the folder opens down to Deux") { explorer.renderFrame(); explorer.boundsOf(isText("Deux")) != null }
            val asked = app.sharedComponentViewModel.actionBarUiState.noteToRevealStateFlow
            app.waitUntil("the request is done") { asked.value == null }
        }
    }

    // A finger held on a tab opens its menu, and its lift does not open the tab
    @Test
    fun aLongPressOpensTheMenuWithoutOpeningTheTab() = runBlocking {
        threeNotes()
        scene().use { scene ->
            val tab = scene.tab("Un")
            scene.touch(listOf(Offset(tab.center.x, tab.center.y)), isLongPress = true)
            app.waitUntil("the menu is open") { scene.renderFrame(); scene.popupTexts.any { it.first == rename } }
            app.settle()
            assertEquals(note("Trois").id, openNoteId)
        }
    }

    private fun near(a: Color, b: Color) = abs(a.red - b.red) < 0.02f && abs(a.green - b.green) < 0.02f && abs(a.blue - b.blue) < 0.02f

    // The app's menu in both themes: its card beside the first entry
    private fun checkTheLook(themeMode: ThemeMode, colors: NoteeColors) = runBlocking {
        threeNotes()
        scene(themeMode).use { scene ->
            scene.openMenuOf("Un")
            val first = scene.boundsOf(isText(rename))!!
            assertTrue(near(scene.colorAt(first.left.toInt() - 2, first.center.y.toInt()), colors.menuBg), "the menu's card")
        }
    }

    @Test
    fun theMenuInTheLightTheme() = checkTheLook(ThemeMode.Light, lightNoteeColors())

    @Test
    fun theMenuInTheDarkTheme() = checkTheLook(ThemeMode.Dark, darkNoteeColors(DarkBackground.Graphite))
}
