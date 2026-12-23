package com.melanoxy.noteelus.data.repository.noteRepository

import com.melanoxy.noteelus.core.database.entities.folder.FolderEntity
import com.melanoxy.noteelus.core.database.entities.note.HEAD_ONLY
import com.melanoxy.noteelus.core.database.entities.note.NoteEntity
import com.melanoxy.noteelus.core.database.entities.note.holdsItsText
import com.melanoxy.noteelus.core.database.model.NotePlace
import com.melanoxy.noteelus.core.database.model.SortMode
import com.melanoxy.noteelus.core.database.model.allNotes
import com.melanoxy.noteelus.data.notes.repository.noteRepository.NoteRepositoryImp
import com.melanoxy.noteelus.data.notes.repository.noteRepository.openNoteSiblingMetasFlow
import com.melanoxy.noteelus.testing.data.VaultFixture
import com.melanoxy.noteelus.ui.screens.composition.PaneNoteHeaderController
import com.melanoxy.noteelus.ui.screens.editor.EditorTestApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class MetadataFlowsAndExplorerEquivalenceTest {

    @Test
    fun spacesMetadataTreeOmitsPlainBodyKeepsHeadOnlyForSealedAndTracksLockAndLifecycle() = runBlocking {
        val fixture = VaultFixture()
        val repoWithSpaces = NoteRepositoryImp(
            fixture.database.folderDao(),
            fixture.database.noteDao(),
            fixture.database.explorerOrderDao(),
            fixture.database.trashDao(),
            fixture.database.containerDao(),
            fixture.scope,
            autosaveDebounceMillis = 60_000,
            vault = fixture.vault,
            spaceDao = fixture.database.spaceDao(),
        )
        try {
            repoWithSpaces.ensureDefaultSpace("Personal")
            val containerId = repoWithSpaces.createContainer("Secret")
            val folderId = repoWithSpaces.createFolder(FolderEntity(name = "Inside", containerId = containerId))
            val plainNoteId = repoWithSpaces.createNote(
                NotePlace.Folder(folderId),
                "Secret Note",
                "Sensitive body text",
                kotlin.uuid.Uuid.random().toString(),
                isFavorite = true,
            )
            val directNoteId = repoWithSpaces.createNote(
                NotePlace.Container(containerId),
                "Direct Note",
                "Direct body text",
                kotlin.uuid.Uuid.random().toString(),
            )

            // Before encryption: metadata tree omits plain content, preserves metadata
            val plainMetaTree = repoWithSpaces.getSpacesMetadataTreeFlow().first()
            val plainNotes = plainMetaTree.spaces.flatMap { it.tree.allNotes() }.associateBy { it.id }
            assertEquals("", plainNotes.getValue(plainNoteId).content)
            assertEquals("Secret Note", plainNotes.getValue(plainNoteId).title)
            assertTrue(plainNotes.getValue(plainNoteId).isFavorite)
            assertTrue(plainNotes.getValue(plainNoteId).holdsItsText)

            // Encrypt container -> remains unlocked right after encryption with HEAD_ONLY; then lock -> hidden
            fixture.encrypt(containerId)
            val encryptedUnlockedTree = repoWithSpaces.getSpacesMetadataTreeFlow().first()
            val encryptedUnlockedSecret = encryptedUnlockedTree.spaces.flatMap { it.tree.allNotes() }.single { it.id == plainNoteId }
            assertFalse(encryptedUnlockedSecret.holdsItsText)
            assertTrue(encryptedUnlockedSecret.sealedBody === HEAD_ONLY)
            assertTrue(encryptedUnlockedSecret.sealedHead == null)

            assertTrue(fixture.vault.lock(containerId))
            val lockedTree = repoWithSpaces.getSpacesMetadataTreeFlow().first()
            val lockedBranch = lockedTree.spaces.flatMap { it.tree.containers }.single { it.container.id == containerId }
            assertTrue(lockedBranch.isLocked)
            assertTrue(lockedBranch.notes.isEmpty())
            assertTrue(lockedBranch.folders.isEmpty())

            // Unlock container -> heads opened, sealedBody stays HEAD_ONLY (not null, empty)
            fixture.unlock(containerId)
            val unlockedTree = repoWithSpaces.getSpacesMetadataTreeFlow().first()
            val unlockedNotes = unlockedTree.spaces.flatMap { it.tree.allNotes() }.associateBy { it.id }
            val unlockedSecret = unlockedNotes.getValue(plainNoteId)
            assertEquals("Secret Note", unlockedSecret.title)
            assertEquals("", unlockedSecret.content)
            assertFalse(unlockedSecret.holdsItsText)
            assertTrue(unlockedSecret.sealedBody === HEAD_ONLY)
            assertTrue(unlockedSecret.sealedHead == null)

            // Rename, soft-delete, and restore reflect in metadata tree & sibling meta flow
            repoWithSpaces.renameNote(directNoteId, "Direct Renamed")
            repoWithSpaces.noteEditorSession.openNote(plainNoteId)
            val folderSiblings = repoWithSpaces.openNoteSiblingMetasFlow(kotlinx.coroutines.flow.flowOf(SortMode.Manual)).first()
            assertEquals(listOf(plainNoteId), folderSiblings.map { it.id })

            repoWithSpaces.deleteNote(directNoteId)
            val afterDelete = repoWithSpaces.getSpacesMetadataTreeFlow().first().spaces.flatMap { it.tree.allNotes() }
            assertTrue(afterDelete.none { it.id == directNoteId })

            repoWithSpaces.restoreNote(directNoteId)
            val afterRestore = repoWithSpaces.getSpacesMetadataTreeFlow().first().spaces.flatMap { it.tree.allNotes() }
            assertEquals("Direct Renamed", afterRestore.single { it.id == directNoteId }.title)
        } finally {
            fixture.close()
        }
    }

    @Test
    fun spacesTreeStateFlowSwallowsBodyOnlyAutosaveButPropagatesMetadataAndSealChanges() = runBlocking {
        val app = EditorTestApp(withVault = true)
        try {
            val containerId = app.noteRepository.createContainer("Vaulted")
            val folderId = app.noteRepository.createFolder(FolderEntity(name = "Work", containerId = containerId))
            val n1 = app.noteRepository.createNote(NotePlace.Folder(folderId), "First", "body 1", kotlin.uuid.Uuid.random().toString())
            val n2 = app.noteRepository.createNote(NotePlace.Folder(folderId), "Second", "body 2", kotlin.uuid.Uuid.random().toString())

            val emissions = java.util.concurrent.CopyOnWriteArrayList<com.melanoxy.noteelus.core.database.model.SpacesTree>()
            val collectorJob = kotlinx.coroutines.CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate).launch {
                app.sharedComponentViewModel.actionBarUiState.spacesTreeStateFlow.collect { tree ->
                    emissions += tree
                }
            }
            try {
                app.waitUntil("initial tree collected") {
                    emissions.lastOrNull()?.spaces?.sumOf { it.tree.allNotes().size } == 2
                }
                val baselineEmissions = emissions.size

                // Body-only autosave on n1 should NOT re-emit spacesTreeStateFlow
                app.noteDao.updateContentNote(n1, "body 1 edited multiple times", updatedInstant = 999_999L)
                app.settle()
                assertEquals(baselineEmissions, emissions.size, "Body-only autosave must not re-emit Explorer spacesTreeStateFlow")

                // Metadata changes MUST re-emit spacesTreeStateFlow
                app.noteRepository.renameNote(n2, "Second Renamed")
                app.waitUntil("rename triggers emission") {
                    emissions.lastOrNull()?.spaces?.flatMap { it.tree.allNotes() }?.any { it.id == n2 && it.title == "Second Renamed" } == true
                }
                val afterRename = emissions.size

                app.noteRepository.setNoteIcon(n1, "star", null)
                app.waitUntil("icon change triggers emission") {
                    emissions.size > afterRename &&
                        emissions.lastOrNull()?.spaces?.flatMap { it.tree.allNotes() }?.any { it.id == n1 && it.icon == "star" } == true
                }
                val afterIcon = emissions.size

                app.noteRepository.setFavorite(n1, true)
                app.waitUntil("favorite toggle triggers emission") {
                    emissions.size > afterIcon &&
                        emissions.lastOrNull()?.spaces?.flatMap { it.tree.allNotes() }?.any { it.id == n1 && it.isFavorite } == true
                }
                val afterFav = emissions.size

                // Sealing and then locking container MUST re-emit spacesTreeStateFlow
                val vault = checkNotNull(app.vault)
                vault.encrypt(containerId, "pass123".toCharArray())
                app.waitUntil("container encryption transitions note to sealed in spacesTreeStateFlow") {
                    emissions.size > afterFav &&
                        emissions.lastOrNull()?.spaces?.flatMap { it.tree.allNotes() }?.any { it.id == n1 && !it.holdsItsText } == true
                }
                val afterEncrypt = emissions.size
                assertTrue(vault.lock(containerId))
                app.waitUntil("container lock hides notes in spacesTreeStateFlow") {
                    emissions.size > afterEncrypt &&
                        emissions.lastOrNull()?.spaces?.sumOf { it.tree.allNotes().size } == 0
                }
            } finally {
                collectorJob.cancel()
            }
        } finally {
            app.close()
        }
    }

    @Test
    fun editorTabsAndPaneHeaderReactToSiblingCreateRenameDeleteAndSortMode() = runBlocking {
        val app = EditorTestApp()
        val headerScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        try {
            val (folder, notes) = app.folder("Tabs", "Beta" to "b", "Alpha" to "a")
            val headerController = PaneNoteHeaderController(
                app.noteRepository,
                app.userPreferencesRepository,
                app.noteeManager,
                headerScope,
            )
            val headerJob = headerScope.launch { headerController.notesInCurrentPlaceStateFlow.collect {} }

            app.ui { app.clickNote(folder, notes[0]) }
            app.waitForTabs(2)
            app.waitUntil("header synced") { headerController.notesInCurrentPlaceStateFlow.value.size == 2 }
            assertEquals(listOf("Beta", "Alpha"), app.tabs.tabListStateFlow.value.map { it.title })
            assertEquals(listOf("Beta", "Alpha"), headerController.notesInCurrentPlaceStateFlow.value.map { it.title })

            // Rename sibling
            app.noteRepository.renameNote(notes[1].id, "Zeta")
            app.waitUntil("tabs and header reflect sibling rename") {
                app.tabs.tabListStateFlow.value.map { it.title } == listOf("Beta", "Zeta") &&
                    headerController.notesInCurrentPlaceStateFlow.value.map { it.title } == listOf("Beta", "Zeta")
            }

            // Create sibling
            val thirdId = app.noteRepository.createNote(
                NotePlace.Folder(folder.id),
                "Aardvark",
                "c",
                kotlin.uuid.Uuid.random().toString(),
            )
            app.waitUntil("tabs and header reflect created sibling") {
                app.tabs.tabListStateFlow.value.size == 3 &&
                    headerController.notesInCurrentPlaceStateFlow.value.size == 3
            }

            // Switch sort mode to Name -> order updates across both tabs and header
            app.userPreferencesRepository.setSortMode(SortMode.Name)
            app.waitUntil("tabs and header sort by Name") {
                app.tabs.tabListStateFlow.value.map { it.title } == listOf("Aardvark", "Beta", "Zeta") &&
                    headerController.notesInCurrentPlaceStateFlow.value.map { it.title } == listOf("Aardvark", "Beta", "Zeta")
            }

            // Delete sibling
            app.noteRepository.deleteNote(thirdId)
            app.waitUntil("tabs and header remove deleted sibling") {
                app.tabs.tabListStateFlow.value.map { it.title } == listOf("Beta", "Zeta") &&
                    headerController.notesInCurrentPlaceStateFlow.value.map { it.title } == listOf("Beta", "Zeta")
            }
            headerJob.cancel()
        } finally {
            headerScope.cancel()
            app.close()
        }
    }
}
