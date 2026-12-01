package com.melanoxy.noteelus.ui.screens.noteeMainScreen

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.App
import com.melanoxy.noteelus.LocalAppConfiguration
import com.melanoxy.noteelus.data.local.dao.FolderDao
import com.melanoxy.noteelus.data.local.dao.NoteDao
import com.melanoxy.noteelus.data.local.domain.entities.folder.FolderEntity
import com.melanoxy.noteelus.data.local.domain.entities.note.NoteEntity
import com.melanoxy.noteelus.data.local.domain.model.AppConfiguration
import com.melanoxy.noteelus.data.local.domain.model.DarkBackground
import com.melanoxy.noteelus.data.local.domain.model.ThemeMode
import com.melanoxy.noteelus.ui.components.fileTree.ExplorerElement
import com.melanoxy.noteelus.ui.components.fileTree.FolderElement
import com.melanoxy.noteelus.ui.components.fileTree.NoteElement
import com.melanoxy.noteelus.ui.components.items.actionBar.ActionBarAction
import com.melanoxy.noteelus.ui.components.items.noteeDialogBox.NoteeDialogBox
import com.melanoxy.noteelus.ui.components.items.noteeDialogBox.NoteeDialogBoxStateItem
import com.melanoxy.noteelus.ui.screens.editor.EditorTestApp
import com.melanoxy.noteelus.ui.screens.editor.TestScene
import com.melanoxy.noteelus.ui.theme.NoteeTheme
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.a11y_icon_menu
import org.jetbrains.compose.resources.getString
import java.util.concurrent.atomic.AtomicInteger
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

// The rename of the explorer, from the pencil to the database. It must write the name alone: a
// row read first and written back whole undoes what was saved or deleted in between
class ExplorerRenameTest {

    // What a read of the row gets once set: the row as it was before the last write, as if the
    // read had come just before that write
    @Volatile
    private var noteReadEarlier: NoteEntity? = null

    @Volatile
    private var folderReadEarlier: FolderEntity? = null

    // A rename that changes nothing is done too, once it has written
    private val folderWrites = AtomicInteger()

    private val app = EditorTestApp(
        autosaveDebounceMillis = 60_000, // only the save the test asks for writes the text
        repositoryNoteDao = { noteDao ->
            object : NoteDao by noteDao {
                override fun getNoteById(id: Long): Flow<NoteEntity?> {
                    return noteReadEarlier?.let { flowOf(it) } ?: noteDao.getNoteById(id)
                }
            }
        },
        repositoryFolderDao = { folderDao ->
            object : FolderDao by folderDao {
                override fun getFolderById(id: Long): Flow<FolderEntity?> {
                    return folderReadEarlier?.let { flowOf(it) } ?: folderDao.getFolderById(id)
                }

                override suspend fun upsert(folderEntity: FolderEntity): Long {
                    return folderDao.upsert(folderEntity).also { folderWrites.incrementAndGet() }
                }

                override suspend fun rename(folderId: Long, name: String, updatedInstant: Long) {
                    folderDao.rename(folderId, name, updatedInstant)
                    folderWrites.incrementAndGet()
                }
            }
        },
    )

    @AfterTest
    fun closeApp() {
        app.close()
    }

    // The dialog's field starts with the name of the highlighted element, so a highlight that
    // carries the new name stands for typing it
    private fun rename(element: ExplorerElement) {
        app.ui {
            app.sharedComponentViewModel.onActionClick(ActionBarAction.ExplorerHighlightChanged(element))
            app.sharedComponentViewModel.onActionClick(ActionBarAction.EditExplorerSelectedItem)
            app.confirmDialog()
        }
    }

    @Test
    fun aRenameKeepsTheTextSavedAfterTheNoteWasRead() = runBlocking {
        val (folder, notes) = app.folder("Folder", "Old name" to "saved text")
        val note = notes.single()
        app.ui { app.clickNote(folder, note) }
        app.waitForEditorText("saved text")
        app.type("typed text")
        app.noteRepository.noteEditorSession.flush()
        app.waitForDatabaseText(note.id, "typed text")
        noteReadEarlier = note

        rename(NoteElement(note.id, "New name", folder, note))

        app.waitUntil("the note is renamed") { app.liveNotes().single().title == "New name" }
        app.noteRepository.noteEditorSession.flush() // the editor holds nothing it has not saved
        assertEquals("typed text", app.databaseText(note.id))
    }

    @Test
    fun aRenameDoesNotBringBackAFolderDeletedAfterItWasRead() = runBlocking {
        val (folder, _) = app.folder("Folder", "Note" to "text")
        app.noteRepository.deleteFolder(folder.id)
        folderReadEarlier = folder

        rename(FolderElement(folder.id, "New name", emptyList(), folder))

        app.waitUntil("the rename has written") { folderWrites.get() > 0 }
        assertEquals(emptyList(), app.liveFolders())
    }

    private fun openRenameDialogScene(dialog: NoteeDialogBoxStateItem): TestScene {
        return TestScene(600, 400) {
            val scope = rememberCoroutineScope()
            CompositionLocalProvider(LocalAppConfiguration provides AppConfiguration(600.dp, 400.dp)) {
                NoteeTheme(themeMode = ThemeMode.Light, darkBackground = DarkBackground.Graphite) {
                    Box(Modifier.fillMaxSize()) {
                        NoteeDialogBox(
                            topCenterImageVector = dialog.topCenterImageVector,
                            dialogTitleResourceId = dialog.dialogTitleResourceId,
                            dialogTitleArgument = dialog.dialogTitleArgument,
                            dialogTextResourceId = dialog.dialogTextResourceId,
                            dialogTextArgument = dialog.dialogTextArgument,
                            dismissTextResourceId = dialog.dismissTextResourceId,
                            onDismissRequest = {},
                            confirmTextResourceId = dialog.confirmTextResourceId,
                            onConfirmation = { scope.launch { dialog.onConfirmation() } },
                            additionalButtonTextResourceId = dialog.additionalButtonTextResourceId,
                            onAdditionalButtonClicked = {},
                            additionalContent = dialog.additionalContent,
                        )
                    }
                }
            }
        }
    }

    @Test
    fun renameNoteDialogPreSelectsOldNameForInstantReplacement() = runBlocking {
        val (_, notes) = app.folder("Folder", "Ancien titre" to "saved text")
        val note = notes.single()
        app.ui { app.sharedComponentViewModel.onActionClick(ActionBarAction.RenameNote(note.id)) }
        app.waitUntil("the rename dialog opens") { app.noteeManager.dialogs.isNotEmpty() }
        val dialog = app.noteeManager.dialogs.last()

        openRenameDialogScene(dialog).use { scene ->
            app.waitUntil("the rename field focuses and pre-selects the old name") {
                scene.renderFrame()
                scene.focusedFieldSelection == TextRange(0, "Ancien titre".length)
            }
            assertEquals("Ancien titre", scene.focusedFieldStyledText?.text)

            scene.typeText("Nouveau titre")
            app.waitUntil("typing replaces the pre-selected old name") {
                scene.renderFrame()
                scene.focusedFieldStyledText?.text == "Nouveau titre"
            }

            scene.pressKey(Key.Enter)
            app.waitUntil("the note is renamed in repository") {
                app.liveNotes().single().title == "Nouveau titre"
            }
        }
    }

    @Test
    fun renameNoteDialogAllowsNormalEditingAfterInitialSelection() = runBlocking {
        val (_, notes) = app.folder("Folder", "Brouillon" to "saved text")
        val note = notes.single()
        app.ui { app.sharedComponentViewModel.onActionClick(ActionBarAction.RenameNote(note.id)) }
        app.waitUntil("the rename dialog opens") { app.noteeManager.dialogs.isNotEmpty() }
        val dialog = app.noteeManager.dialogs.last()

        openRenameDialogScene(dialog).use { scene ->
            app.waitUntil("the rename field focuses and pre-selects the old name") {
                scene.renderFrame()
                scene.focusedFieldSelection == TextRange(0, "Brouillon".length)
            }

            scene.pressKey(Key.DirectionRight)
            scene.renderFrame()
            scene.typeText(" 2")
            app.waitUntil("subsequent edits do not re-select all text") {
                scene.renderFrame()
                scene.focusedFieldStyledText?.text == "Brouillon 2"
            }
        }
    }

    private suspend fun openExplorerInApp(scene: TestScene) {
        val menuDesc = getString(Res.string.a11y_icon_menu)
        val matcher = { node: SemanticsNode ->
            node.config.getOrNull(SemanticsProperties.ContentDescription)?.contains(menuDesc) == true
        }
        app.waitUntil("the menu button is shown") { scene.boundsOf(matcher) != null }
        scene.clickOn(matcher)
        app.waitUntil("the explorer is open") { scene.texts.any { it.first == "Noteelus" } }
        app.settle()
        scene.clockMillis += 5_000
        app.settle()
    }

    private suspend fun rowBoundsInExplorer(scene: TestScene, name: String) = run {
        app.waitUntil("the explorer shows '$name'") { scene.texts.any { it.first == name } }
        scene.texts.filter { it.first == name }.minBy { it.second.left }.second
    }

    private val inlineRenameFieldMatcher: (SemanticsNode) -> Boolean = { node ->
        node.config.getOrNull(SemanticsProperties.TestTag) == "explorer_note_rename_field"
    }

    @Test
    fun doubleClickNoteInTreeStartsInlineRenameAndEnterSaves() = runBlocking {
        val (_, notes) = app.folder("Folder", "Ancien nom" to "contenu préservé")
        val note = notes.single()
        TestScene { App(AppConfiguration(800.dp, 600.dp)) }.use { scene ->
            openExplorerInApp(scene)
            val folderBounds = rowBoundsInExplorer(scene, "Folder")
            scene.clickAt(folderBounds.center.x, folderBounds.center.y)
            val noteBounds = rowBoundsInExplorer(scene, "Ancien nom")

            scene.doubleClickAt(noteBounds.center.x, noteBounds.center.y)
            app.waitUntil("inline rename field opens with pre-selected title") {
                scene.boundsOf(inlineRenameFieldMatcher) != null &&
                    scene.focusedFieldSelection == TextRange(0, "Ancien nom".length)
            }

            scene.typeText("Nouveau nomX")
            app.waitUntil("inline field receives typed text") {
                scene.focusedFieldStyledText?.text == "Nouveau nomX"
            }
            scene.pressKey(Key.Backspace)
            app.waitUntil("inline field accepts Backspace without opening delete dialog") {
                scene.focusedFieldStyledText?.text == "Nouveau nom"
            }
            assertTrue(app.noteeManager.dialogs.isEmpty(), "Backspace must not trigger delete dialog")

            scene.pressKey(Key.Enter)
            app.waitUntil("inline rename closes and persists new title") {
                scene.boundsOf(inlineRenameFieldMatcher) == null &&
                    app.liveNotes().single().title == "Nouveau nom"
            }
            app.noteRepository.noteEditorSession.flush()
            assertEquals("contenu préservé", app.databaseText(note.id))
        }
    }

    @Test
    fun doubleClickNoteInTreeEscapeCancelsWithoutRenaming() = runBlocking {
        app.folder("Folder", "Original" to "body")
        TestScene { App(AppConfiguration(800.dp, 600.dp)) }.use { scene ->
            openExplorerInApp(scene)
            val folderBounds = rowBoundsInExplorer(scene, "Folder")
            scene.clickAt(folderBounds.center.x, folderBounds.center.y)
            val noteBounds = rowBoundsInExplorer(scene, "Original")

            scene.doubleClickAt(noteBounds.center.x, noteBounds.center.y)
            app.waitUntil("inline rename field opens") {
                scene.boundsOf(inlineRenameFieldMatcher) != null &&
                    scene.focusedFieldSelection == TextRange(0, "Original".length)
            }

            scene.typeText("Modifié")
            app.waitUntil("draft updated") { scene.focusedFieldStyledText?.text == "Modifié" }
            scene.pressKey(Key.Escape)

            app.waitUntil("inline rename field closes") { scene.boundsOf(inlineRenameFieldMatcher) == null }
            app.settle()
            assertEquals("Original", app.liveNotes().single().title)
        }
    }

    @Test
    fun doubleClickNoteInTreeBlurCommitsRename() = runBlocking {
        app.folder("Folder", "À renommer" to "premier", "Autre" to "second")
        TestScene { App(AppConfiguration(800.dp, 600.dp)) }.use { scene ->
            openExplorerInApp(scene)
            val folderBounds = rowBoundsInExplorer(scene, "Folder")
            scene.clickAt(folderBounds.center.x, folderBounds.center.y)
            val noteBounds = rowBoundsInExplorer(scene, "À renommer")

            scene.doubleClickAt(noteBounds.center.x, noteBounds.center.y)
            app.waitUntil("inline rename field opens") {
                scene.boundsOf(inlineRenameFieldMatcher) != null &&
                    scene.focusedFieldSelection == TextRange(0, "À renommer".length)
            }

            scene.typeText("Renommé au clic")
            app.waitUntil("draft updated") { scene.focusedFieldStyledText?.text == "Renommé au clic" }
            val otherBounds = rowBoundsInExplorer(scene, "Autre")
            scene.clickAt(otherBounds.center.x, otherBounds.center.y)

            app.waitUntil("blur commits the new note title") {
                scene.boundsOf(inlineRenameFieldMatcher) == null &&
                    app.liveNotes().any { it.title == "Renommé au clic" }
            }
        }
    }

    @Test
    fun doubleClickFolderInTreeDoesNotStartInlineRename() = runBlocking {
        app.folder("Dossier", "Note" to "texte")
        TestScene { App(AppConfiguration(800.dp, 600.dp)) }.use { scene ->
            openExplorerInApp(scene)
            val folderBounds = rowBoundsInExplorer(scene, "Dossier")

            scene.doubleClickAt(folderBounds.center.x, folderBounds.center.y)
            app.settle()

            assertNull(scene.boundsOf(inlineRenameFieldMatcher))
            assertEquals("Dossier", app.liveFolders().single().name)
        }
    }
}
