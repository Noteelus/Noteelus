package com.melanoxy.noteelus.data.repository.noteRepository

import androidx.compose.ui.text.input.TextFieldValue
import com.melanoxy.noteelus.data.local.database.inMemoryNoteeDatabase
import com.melanoxy.noteelus.data.local.domain.entities.folder.FolderEntity
import com.melanoxy.noteelus.data.local.domain.entities.note.NoteEntity
import com.melanoxy.noteelus.data.local.domain.model.MoveDirection
import com.melanoxy.noteelus.data.services.ZipEntry
import com.melanoxy.noteelus.data.services.exportFileBaseName
import com.melanoxy.noteelus.data.services.zipOf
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
}
