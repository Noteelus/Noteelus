package com.melanoxy.noteelus.data.repository.noteRepository

import androidx.compose.ui.text.input.TextFieldValue
import com.melanoxy.noteelus.data.cipher.ContainerCipher
import com.melanoxy.noteelus.data.cipher.platformCipherSuite
import com.melanoxy.noteelus.data.local.database.inMemoryNoteeDatabase
import com.melanoxy.noteelus.data.local.domain.entities.container.ContainerEntity
import com.melanoxy.noteelus.data.local.domain.entities.folder.FolderEntity
import com.melanoxy.noteelus.data.local.domain.entities.note.NoteEntity
import com.melanoxy.noteelus.data.local.domain.model.AccentColor
import com.melanoxy.noteelus.data.local.domain.model.ContainerColor
import com.melanoxy.noteelus.data.local.domain.model.MoveDirection
import com.melanoxy.noteelus.data.local.domain.model.NotePlace
import com.melanoxy.noteelus.data.repository.userPreferencesRepository.InMemoryDeviceSettings
import com.melanoxy.noteelus.data.services.SPACES_MANIFEST_FILE
import com.melanoxy.noteelus.data.services.ZipArchive
import com.melanoxy.noteelus.data.services.ZipEntry
import com.melanoxy.noteelus.data.services.exportFileBaseName
import com.melanoxy.noteelus.data.services.noteTextOf
import com.melanoxy.noteelus.data.services.noteTitleFor
import com.melanoxy.noteelus.data.services.zipOf
import com.melanoxy.noteelus.data.vault.ContainerVault
import com.melanoxy.noteelus.data.vault.SealedFiles
import com.melanoxy.noteelus.data.vault.SealedImportOutcome
import com.melanoxy.noteelus.data.vault.VaultAnswer
import com.melanoxy.noteelus.data.vault.contents
import kotlinx.coroutines.flow.first
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.runTest
import java.util.TimeZone
import java.util.zip.ZipFile
import kotlin.io.path.createTempDirectory
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Instant

// Tout exporter: one zip of every folder, each a folder of « <titre>.md », named as Télécharger
// dossier names them
class ExportAllTest {

    private val database = inMemoryNoteeDatabase()
    private val folderDao = database.folderDao()
    private val noteDao = database.noteDao()
    private val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    // A save waits for the export's own flush, never for the autosave
    private val repository = NoteRepositoryImp(
        folderDao, noteDao, database.explorerOrderDao(), database.trashDao(), database.containerDao(), applicationScope,
        autosaveDebounceMillis = 60_000,
    )
    private val directory = createTempDirectory().toFile()

    @AfterTest
    fun closeDatabase() {
        applicationScope.cancel()
        database.close()
        directory.deleteRecursively()
    }

    private fun instant(millis: Long) = Instant.fromEpochMilliseconds(millis)

    private suspend fun folder(name: String, updatedAt: Long = 1000): Long {
        return folderDao.insertLast(FolderEntity(name = name, updatedInstant = instant(updatedAt)))
    }

    private suspend fun note(folderId: Long, title: String, content: String = "", updatedAt: Long = 1000): Long {
        return noteDao.insertLast(NoteEntity(folderId = folderId, title = title, content = content, updatedInstant = instant(updatedAt)))
    }

    private suspend fun export(): List<ZipEntry> = repository.exportAllEntries(untitled = "Sans titre")

    private suspend fun exportedPaths(): List<String> = export().map { it.path }

    private data class Exported(val path: String, val text: String, val modifiedAt: Instant)

    private fun List<ZipEntry>.files() = map { Exported(it.path, it.bytes.decodeToString(), it.modifiedAt) }

    @Test
    fun everyFolderIsAFolderOfTheZipWithOneMdFilePerNote() = runTest {
        val work = folder("Work")
        val home = folder("Home")
        note(work, "Plan", "# Plan\n- [ ] start", updatedAt = 2000)
        note(home, "Groceries", "Milk", updatedAt = 3000)
        note(work, "Ideas", "Idées d'été 🚀", updatedAt = 4000)

        assertEquals(
            listOf(
                Exported("Work/Plan.md", "# Plan\n- [ ] start", instant(2000)),
                Exported("Work/Ideas.md", "Idées d'été 🚀", instant(4000)),
                Exported("Home/Groceries.md", "Milk", instant(3000)),
            ),
            export().files(),
        )
    }

    @Test
    fun theDeletedNotesAndFoldersAreLeftOut() = runTest {
        val work = folder("Work")
        note(work, "Kept")
        noteDao.softDelete(note(work, "Deleted"), deletedInstant = 2000)
        val gone = folder("Gone")
        note(gone, "In gone")
        folderDao.softDelete(gone, deletedInstant = 3000)

        assertEquals(listOf("Work/Kept.md"), exportedPaths())
    }

    // As its own Télécharger dossier: « (2) » for a twin title, in the order of creation whatever
    // the order of the explorer
    @Test
    fun eachFolderIsNamedAsItsOwnDownloadNamesIt() = runTest {
        val folderId = folder("Projets: été / 2026")
        note(folderId, "Note")
        val second = note(folderId, "note")
        note(folderId, "")
        repository.moveNote(second, MoveDirection.Up)

        assertEquals(
            listOf("Projets- été - 2026/Note.md", "Projets- été - 2026/note (2).md", "Projets- été - 2026/Sans titre.md"),
            exportedPaths(),
        )
    }

    // Finder and Windows would write the two into one folder, the notes of both mixed
    @Test
    fun twoFoldersOfOneNameGetTwoFolders() = runTest {
        note(folder("Work"), "Note", "first")
        val second = folder("work")
        note(second, "Note", "second")
        note(folder(""), "Note", "third")
        repository.moveFolder(second, MoveDirection.Up)

        assertEquals(
            listOf("Work/Note.md" to "first", "work (2)/Note.md" to "second", "Sans titre/Note.md" to "third"),
            export().map { it.path to it.bytes.decodeToString() },
        )
    }

    // An entry of its own, a name ending in « / »: a zip holds a folder only through its files
    @Test
    fun aFolderWithNoNoteIsAnEmptyFolderOfTheZip() = runTest {
        folder("Empty", updatedAt = 5000)
        val cleared = folder("Cleared", updatedAt = 6000)
        noteDao.softDelete(note(cleared, "Deleted"), deletedInstant = 7000)
        note(folder("Full"), "Note")

        assertEquals(
            listOf(Exported("Empty/", "", instant(5000)), Exported("Cleared/", "", instant(6000)), Exported("Full/Note.md", "", instant(1000))),
            export().files(),
        )
        val zip = java.io.File(directory, "export.zip").apply { writeBytes(zipOf(export())) }
        ZipFile(zip).use { zipFile ->
            assertEquals(listOf("Empty/", "Cleared/", "Full/Note.md"), zipFile.entries().toList().map { it.name })
            assertEquals(true, zipFile.getEntry("Empty/").isDirectory)
        }
    }

    @Test
    fun theOpenNotesLastKeysAreInTheExport() = runTest {
        val noteId = note(folder("Work"), "Open", "Saved")
        val session = repository.noteEditorSession
        session.openNote(noteId)
        session.edit(session.editorStateFlow.value.bufferId) { TextFieldValue("Saved, then typed") }

        assertEquals(listOf("Work/Open.md" to "Saved, then typed"), export().map { it.path to it.bytes.decodeToString() })
    }

    @Test
    fun withNoFolderTheExportIsEmpty() = runTest {
        assertEquals(emptyList(), exportedPaths())
    }

    // The day where the user is: in Paris, an hour ahead of UTC in winter
    @Test
    fun theZipIsNamedAfterTheDayOfTheExport() {
        val realTimeZone = TimeZone.getDefault()
        TimeZone.setDefault(TimeZone.getTimeZone("Europe/Paris"))
        try {
            assertEquals("Noteelus-2026-11-04", exportFileBaseName(Instant.parse("2026-11-04T22:59:59Z")))
            assertEquals("Noteelus-2026-11-05", exportFileBaseName(Instant.parse("2026-11-04T23:00:00Z")))
            assertEquals("Noteelus-2026-01-09", exportFileBaseName(Instant.parse("2026-01-09T12:00:00Z")))
        } finally {
            TimeZone.setDefault(realTimeZone)
        }
    }

    @Test
    fun multiSpaceExportWritesManifestAndRoundTripsIntoFreshDatabase() = kotlinx.coroutines.runBlocking<Unit> {
        val srcDb = inMemoryNoteeDatabase()
        val srcScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val srcDir = createTempDirectory(directory.toPath(), "src").toFile()
        val dstDb = inMemoryNoteeDatabase()
        val dstScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val dstDir = createTempDirectory(directory.toPath(), "dst").toFile()
        try {
            val cipher = ContainerCipher(checkNotNull(platformCipherSuite()), 1_000)
            val srcVault = ContainerVault(cipher, srcDb, srcScope, SealedFiles(srcDir.path), InMemoryDeviceSettings())
            val srcRepo = NoteRepositoryImp(
                srcDb.folderDao(), srcDb.noteDao(), srcDb.explorerOrderDao(), srcDb.trashDao(), srcDb.containerDao(),
                srcScope, autosaveDebounceMillis = 60_000, vault = srcVault, spaceDao = srcDb.spaceDao(),
            )

            // Space 1 (Personnel): root folder + empty plain container
            val s1 = srcRepo.ensureDefaultSpace("Personnel").id
            val f1 = srcRepo.createFolder(FolderEntity(name = "Perso", spaceId = s1))
            srcRepo.createNote(NotePlace.Folder(f1), "Journal", "Ma journée", "u-journal")
            srcRepo.createContainer("Vide", ContainerColor.Green)

            // Space 2 (Travail, Blue): plain container with direct note + subfolder, plus encrypted container
            val s2 = srcRepo.createSpace("Travail", AccentColor.Blue)
            srcRepo.selectSpace(s2, reopenLastNote = false)
            val cWork = srcRepo.createContainer("Projets", ContainerColor.Blue)
            val fSpecs = srcRepo.createFolder(FolderEntity(name = "Specs", containerId = cWork))
            srcRepo.createNote(NotePlace.Folder(fSpecs), "API", "GET /v2", "u-api")
            srcRepo.createNote(NotePlace.Container(cWork), "Directe", "Dans le conteneur", "u-directe")

            val cVaultId = srcRepo.createContainer("Secrets", ContainerColor.Violet)
            val fVault = srcRepo.createFolder(FolderEntity(name = "Clés", containerId = cVaultId))
            srcRepo.createNote(NotePlace.Folder(fVault), "Token", "abc-secret-123", kotlin.uuid.Uuid.random().toString())
            srcVault.encrypt(cVaultId, "mot-de-passe".toCharArray())

            val entries = srcRepo.exportAllEntries(untitled = "Sans titre")
            assertTrue(entries.any { it.path == SPACES_MANIFEST_FILE })
            assertTrue(entries.any { it.path == "Personnel/Perso/Journal.md" })
            assertTrue(entries.any { it.path == "Travail/Projets/Specs/API.md" })
            assertTrue(entries.any { it.path == "Travail/Projets/Directe.md" })
            assertTrue(entries.any { it.path.startsWith("Travail/Secrets (chiffré)/") || it.path.startsWith("Travail/Secrets (encrypted)/") })

            val zipBytes = zipOf(entries)
            val contents = ZipArchive.of(zipBytes).contents()
            val manifest = assertNotNull(contents.spacesManifest)
            assertEquals(listOf("Personnel", "Travail"), manifest.spaces.map { it.name })

            // Round-trip into a brand-new database.
            val dstVault = ContainerVault(cipher, dstDb, dstScope, SealedFiles(dstDir.path), InMemoryDeviceSettings())
            val dstRepo = NoteRepositoryImp(
                dstDb.folderDao(), dstDb.noteDao(), dstDb.explorerOrderDao(), dstDb.trashDao(), dstDb.containerDao(),
                dstScope, autosaveDebounceMillis = 60_000, vault = dstVault, spaceDao = dstDb.spaceDao(),
            )
            val notesWithPaths = contents.notes.map { entry ->
                Triple(entry.path, noteTitleFor(entry.path.substringAfterLast('/'), "Sans titre"), noteTextOf(entry.bytes()))
            }
            val result = dstRepo.importMultiSpaceZip(manifest, notesWithPaths, contents.folders)
            assertEquals(2, result.spacesCount)
            assertEquals(3, result.notesCount)
            assertEquals(1, result.sealedOutcomes.count { it is SealedImportOutcome.Imported })

            val restoredTree = dstRepo.getSpacesTreeFlow().first()
            assertEquals(listOf("Personnel", "Travail"), restoredTree.spaces.map { it.space.name })
            assertEquals(AccentColor.Blue, restoredTree.spaces[1].space.accentColor)

            val personnelTree = restoredTree.spaces[0].tree
            assertEquals(listOf("Journal"), personnelTree.folders.single { it.folder.name == "Perso" }.notes.map { it.title })
            assertEquals(ContainerColor.Green, personnelTree.containers.single { it.container.name == "Vide" }.container.color)

            val travailTree = restoredTree.spaces[1].tree
            val restoredProjets = travailTree.containers.single { it.container.name == "Projets" }
            assertEquals(ContainerColor.Blue, restoredProjets.container.color)
            assertEquals(listOf("Directe"), restoredProjets.notes.map { it.title })
            assertEquals(listOf("API"), restoredProjets.folders.single { it.folder.name == "Specs" }.notes.map { it.title })

            val restoredSecrets = travailTree.containers.single { it.container.name == "Secrets" }
            assertTrue(restoredSecrets.container.isEncrypted)
            assertEquals(VaultAnswer.Done, dstVault.unlock(restoredSecrets.container.id, "mot-de-passe".toCharArray()))
            val unlockedNote = dstDb.noteDao().getNotesAssociatedWithAFolderFlow(
                dstDb.folderDao().getAllFoldersFlow().first().single { it.containerId == restoredSecrets.container.id }.id
            ).first().let { dstRepo.withTheirTexts(it) }.single()
            assertEquals("Token", unlockedNote.title)
            assertEquals("abc-secret-123", unlockedNote.content)
        } finally {
            srcScope.cancel()
            dstScope.cancel()
            srcDb.close()
            dstDb.close()
        }
    }
}
