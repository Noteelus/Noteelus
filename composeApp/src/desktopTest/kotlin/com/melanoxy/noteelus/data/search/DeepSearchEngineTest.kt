package com.melanoxy.noteelus.data.search

import com.melanoxy.noteelus.data.drive.SharedFolderNode
import com.melanoxy.noteelus.data.drive.SharedLinkEntry
import com.melanoxy.noteelus.data.drive.SharedWithMeTree
import com.melanoxy.noteelus.data.local.domain.entities.container.ContainerEntity
import com.melanoxy.noteelus.data.local.domain.entities.drive.SHARED_KIND_FOLDER
import com.melanoxy.noteelus.data.local.domain.entities.drive.SharedLinkEntity
import com.melanoxy.noteelus.data.local.domain.entities.folder.FolderEntity
import com.melanoxy.noteelus.data.local.domain.entities.note.HEAD_ONLY
import com.melanoxy.noteelus.data.local.domain.entities.note.NoteEntity
import com.melanoxy.noteelus.data.local.domain.entities.space.SpaceEntity
import com.melanoxy.noteelus.data.local.domain.model.AccentColor
import com.melanoxy.noteelus.data.local.domain.model.spacesTreeOf
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class DeepSearchEngineTest {

    private fun sampleSpacesFixture(): Pair<com.melanoxy.noteelus.data.local.domain.model.SpacesTree, SharedWithMeTree> {
        val work = SpaceEntity(id = 1, name = "Travail", accentColor = AccentColor.Blue, position = 0)
        val perso = SpaceEntity(id = 2, name = "Personnel", accentColor = AccentColor.Coral, position = 1)

        val workContainer = ContainerEntity(id = 10, name = "Produit", spaceId = 1, position = 0)
        val lockedVault = ContainerEntity(id = 11, name = "Coffre Secret", spaceId = 1, position = 1, isEncrypted = true)
        val unlockedVault = ContainerEntity(id = 12, name = "Coffre Ouvert", spaceId = 2, position = 0, isEncrypted = true)
        val keychain = ContainerEntity(id = 13, name = "Trousseau", spaceId = 2, position = 1, isEncrypted = true, isKeychain = true)

        val workFolder = FolderEntity(id = 100, name = "Trimestres", containerId = 10, spaceId = 1)
        val persoFolder = FolderEntity(id = 101, name = "Voyages", containerId = null, spaceId = 2)
        val unlockedFolder = FolderEntity(id = 102, name = "Finances", containerId = 12, spaceId = 2)
        val keychainFolder = FolderEntity(id = 103, name = "Comptes", containerId = 13, spaceId = 2)

        val storedAttachment = "12345678-1234-1234-1234-1234567890ab.pdf"
        val noteWork = NoteEntity(
            id = 1000,
            folderId = 100,
            title = "Planification Q3",
            content = "# Planification Q3\nLigne deux\nValidation du budget Q3 vendredi.\nSuite\n![Rapport]($storedAttachment)",
        )
        val notePerso = NoteEntity(
            id = 1001,
            folderId = 101,
            title = "Été au Café",
            content = "Déguster un café glacé cet été.\nPrévoir un budget transport.",
        )
        val noteUnlockedVault = NoteEntity(
            id = 1002,
            folderId = 102,
            title = "Budget Maison",
            content = "",
            sealedHead = null,
            sealedBody = HEAD_ONLY,
        )
        val noteLockedVault = NoteEntity(
            id = 1003,
            folderId = null,
            containerId = 11,
            title = "Budget Caché",
            content = "budget secret verrouillé",
        )
        val noteKeychain = NoteEntity(
            id = 1004,
            folderId = 103,
            title = "Mot de passe budget",
            content = "secret keychain budget",
        )

        val spacesTree = spacesTreeOf(
            spaces = listOf(work, perso),
            containers = listOf(workContainer, lockedVault, unlockedVault, keychain),
            folders = listOf(workFolder, persoFolder, unlockedFolder, keychainFolder),
            notes = listOf(noteWork, notePerso, noteUnlockedVault, noteLockedVault, noteKeychain),
            openContainers = setOf(unlockedVault.uuid, keychain.uuid),
            activeSpaceId = perso.id, // Personnel is active, so it must appear first!
        )

        val sharedFolder = FolderEntity(id = 200, name = "Partage Été", spaceId = null)
        val sharedNote = NoteEntity(
            id = 2000,
            folderId = 200,
            title = "Week-end Annecy",
            content = "Budget commun de 180 euros.",
        )
        val sharedTree = SharedWithMeTree(
            entries = listOf(
                SharedLinkEntry(
                    link = SharedLinkEntity(id = 1, manifestFileId = "m1", kind = SHARED_KIND_FOLDER, title = "Claire"),
                    folders = listOf(SharedFolderNode(sharedFolder, listOf(sharedNote))),
                )
            )
        )
        return spacesTree to sharedTree
    }

    @Test
    fun activeSpaceIsOrderedFirstThenOtherSpacesThenSharedWithMe() {
        val (spacesTree, sharedTree) = sampleSpacesFixture()
        val corpus = buildDeepSearchCorpus(
            spacesTree = spacesTree,
            sharedWithMeTree = sharedTree,
            sharedWithMeLabel = "Partagés avec moi",
            fileNamesByStoredName = mapOf("12345678-1234-1234-1234-1234567890ab.pdf" to "budget-2026.pdf"),
            unlockedEncryptedBodies = mapOf(1002L to "Répartition budget épargne 25%."),
        )

        val results = DeepSearchEngine.search(corpus, "budget", DeepSearchScope.ALL_SPACES)

        assertEquals(listOf("Personnel", "Travail", "Partagés avec moi"), results.groups.map { it.spaceName })
        assertTrue(results.groups.first().isActiveSpace)
        assertTrue(results.groups.last().isSharedWithMe)
        // Active Space locked count is 0, All Spaces locked count is 1 (lockedVault only; keychain is never counted)
        assertEquals(1, results.lockedContainerCount)
        assertFalse(results.matchingNoteIds.contains(1003L))
        assertFalse(results.matchingNoteIds.contains(1004L))
        assertTrue(results.matchingNoteIds.contains(1002L))
    }

    @Test
    fun accentAndCaseInsensitiveMatchMapsExactOriginalOffsetAndPreviewLines() {
        val (spacesTree, sharedTree) = sampleSpacesFixture()
        val corpus = buildDeepSearchCorpus(spacesTree = spacesTree, sharedWithMeTree = sharedTree)

        val results = DeepSearchEngine.search(corpus, "CAFE", DeepSearchScope.ACTIVE_SPACE)
        assertEquals(1, results.groups.size)
        val occs = results.groups.single().occurrences
        val contentOcc = occs.firstOrNull { it.lineNumber == 1 }
        assertNotNull(contentOcc)
        val offset = assertNotNull(contentOcc.matchOffsetInNote)
        val length = assertNotNull(contentOcc.matchLengthInNote)
        val noteContent = "Déguster un café glacé cet été.\nPrévoir un budget transport."
        assertEquals("café", noteContent.substring(offset, offset + length))
        assertTrue(contentOcc.previewLines.any { it.lineNumber == 1 && it.isMatchLine })
    }

    @Test
    fun multiWordQueryMatchesExactPhraseOrSplitTermsAcrossLines() {
        val (spacesTree, sharedTree) = sampleSpacesFixture()
        val corpus = buildDeepSearchCorpus(spacesTree = spacesTree, sharedWithMeTree = sharedTree)

        val results = DeepSearchEngine.search(corpus, "deguster transport", DeepSearchScope.ACTIVE_SPACE)
        assertTrue(results.matchingNoteIds.contains(1001L))
        assertTrue(results.groups.single().occurrences.isNotEmpty())
    }

    @Test
    fun attachedFileNamesMatchWhileStoredUuidsAreIgnored() {
        val (spacesTree, sharedTree) = sampleSpacesFixture()
        val corpus = buildDeepSearchCorpus(
            spacesTree = spacesTree,
            sharedWithMeTree = sharedTree,
            fileNamesByStoredName = mapOf("12345678-1234-1234-1234-1234567890ab.pdf" to "devis-client-final.pdf"),
        )

        val fileHit = DeepSearchEngine.search(corpus, "devis client", DeepSearchScope.ALL_SPACES)
        val occ = fileHit.groups.flatMap { it.occurrences }.single { it.kind == DeepSearchResultKind.FILE }
        assertEquals("devis-client-final.pdf", occ.fileDisplayName)
        assertEquals(1000L, occ.noteId)
        assertEquals(1, fileHit.totalFiles)

        val uuidNoise = DeepSearchEngine.search(corpus, "12345678", DeepSearchScope.ALL_SPACES)
        assertEquals(0, uuidNoise.totalOccurrences)
    }

    @Test
    fun activeEditorUnsavedTextOverridesDatabaseText() {
        val (spacesTree, sharedTree) = sampleSpacesFixture()
        val corpus = buildDeepSearchCorpus(
            spacesTree = spacesTree,
            sharedWithMeTree = sharedTree,
            activeEditorNoteId = 1001L,
            activeEditorText = "Nouveau brouillon avec motclé_live dedans.",
        )

        val results = DeepSearchEngine.search(corpus, "motcle_live", DeepSearchScope.ACTIVE_SPACE)
        assertEquals(setOf(1001L), results.matchingNoteIds)
    }

    @Test
    fun activeSpaceScopeExcludesOtherSpacesAndSharedNotes() {
        val (spacesTree, sharedTree) = sampleSpacesFixture()
        val corpus = buildDeepSearchCorpus(spacesTree = spacesTree, sharedWithMeTree = sharedTree)

        val results = DeepSearchEngine.search(corpus, "budget", DeepSearchScope.ACTIVE_SPACE)
        assertEquals(listOf("Personnel"), results.groups.map { it.spaceName })
        assertEquals(0, results.lockedContainerCount)
    }
}
