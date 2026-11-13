package com.melanoxy.noteelus.ui

import com.melanoxy.noteelus.data.local.domain.entities.folder.FolderEntity
import com.melanoxy.noteelus.data.local.domain.model.NotePlace
import com.melanoxy.noteelus.data.vault.Encryption
import com.melanoxy.noteelus.ui.components.fileTree.NoteElement
import com.melanoxy.noteelus.ui.components.fileTree.folderKey
import com.melanoxy.noteelus.ui.components.items.actionBar.ActionBarAction
import com.melanoxy.noteelus.ui.screens.editor.EditorTestApp
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.uuid.Uuid

// The lock of an encrypted container through the real ViewModels (docs/design/encrypted-
// containers.md, §4): its open note, its tabs, the explorer's selection of its rows and what
// Copier remembered of them are gone, so that nothing of it answers a key or a click
class ExplorerContainerLockTest {

    private val app = EditorTestApp(withVault = true)
    private val viewModel = app.sharedComponentViewModel

    @AfterTest
    fun close() = app.close()

    @Test
    fun theOpenNoteItsTabsTheSelectionAndCopierAreGoneAtTheLock() = runBlocking<Unit> {
        val vault = checkNotNull(app.vault)
        val containerId = app.noteRepository.createContainer("Coffre")
        val folderId = app.noteRepository.createFolder(FolderEntity(name = "Dossier", containerId = containerId))
        val noteId = app.noteRepository.createNote(NotePlace.Folder(folderId), "Une", "texte un", Uuid.random().toString())
        app.noteRepository.createNote(NotePlace.Folder(folderId), "Deux", "texte deux", Uuid.random().toString())
        assertIs<Encryption.Encrypted>(vault.encrypt(containerId, "mot de passe".toCharArray()))

        app.noteRepository.noteEditorSession.openNote(noteId)
        app.waitUntil("the tabs show the folder's two notes") { app.tabs.tabListStateFlow.value.size == 2 }
        val branch = app.noteRepository.getNotesTreeFlow().first().containers.single().folders.single()
        val note = branch.notes.first { it.id == noteId }
        assertEquals("Une", note.title)
        app.ui { viewModel.onActionClick(ActionBarAction.ExplorerHighlightChanged(NoteElement(note.id, note.title, branch.folder, note))) }
        app.ui { viewModel.onActionClick(ActionBarAction.CopyExplorerSelectedItem) }
        app.ui { viewModel.onActionClick(ActionBarAction.SetExplorerSelection(setOf("n$noteId", folderKey(folderId)))) }
        app.waitUntil("Copier remembers the note") { viewModel.explorerClipboardStateFlow.value != null }

        assertTrue(vault.lock(containerId))
        assertNull(app.openNoteId)
        assertNull(viewModel.explorerClipboardStateFlow.value)
        assertEquals(emptySet(), viewModel.explorerSelectionStateFlow.value)
        app.waitUntil("no tab is left") { app.tabs.tabListStateFlow.value.isEmpty() }
        assertEquals(emptyList(), app.noteRepository.getNotesTreeFlow().first().containers.single().folders)
    }
}
