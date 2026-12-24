package com.melanoxy.noteelus.data.services

import com.melanoxy.noteelus.data.notes.services.AutoBackup
import com.melanoxy.noteelus.data.notes.services.BACKUP_FILE_NAME
import com.melanoxy.noteelus.data.notes.services.DesktopBackupFolder
import com.melanoxy.noteelus.data.notes.services.backupFileName
import com.melanoxy.noteelus.data.notes.services.exportFileBaseName
import com.melanoxy.noteelus.testing.core.inMemoryNoteeDatabase
import com.melanoxy.noteelus.core.database.entities.container.ContainerEntity
import com.melanoxy.noteelus.core.database.entities.folder.FolderEntity
import java.util.zip.ZipInputStream
import com.melanoxy.noteelus.core.database.entities.note.NoteEntity
import com.melanoxy.noteelus.data.notes.repository.noteRepository.NoteRepositoryImp
import com.melanoxy.noteelus.data.notes.repository.userPreferencesRepository.UserPreferencesRepositoryImp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import com.melanoxy.noteelus.ui.screens.editor.InMemoryBackupFolder
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import java.io.File
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.hours
import kotlin.time.Instant

// Réglages' auto backup: a zip a day at most, the last 7 kept, and nothing else in the folder touched
class AutoBackupTest {

    // A database of its own, with no app around it: the app's hourly loop would back up too, on the
    // real clock, and only this test's calls must count
    private val database = inMemoryNoteeDatabase()
    private val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val preferences = UserPreferencesRepositoryImp(database.userPreferencesDao())
    private val notes = NoteRepositoryImp(database.folderDao(), database.noteDao(), database.explorerOrderDao(), database.trashDao(), database.containerDao(), applicationScope)
    private val noon = Instant.parse("2026-11-05T12:00:00Z")

    @AfterTest
    fun closeDatabase() {
        applicationScope.cancel()
        database.close()
    }

    private suspend fun aNote() {
        val folderId = database.folderDao().insertLast(FolderEntity(name = "Dossier"))
        database.noteDao().insertLast(NoteEntity(folderId = folderId, title = "Note", content = "texte"))
    }

    private suspend fun backup(folder: InMemoryBackupFolder, now: Instant) =
        AutoBackup(preferences, notes, folder) { "Untitled" }.runIfDue(now)

    @Test
    fun offOrWithoutAChosenFolderNothingIsWritten() = runBlocking {
        val folder = InMemoryBackupFolder()
        aNote()
        assertFalse(backup(folder, noon), "off")
        preferences.setAutoBackup(true, null)
        assertFalse(backup(folder, noon), "on, but the Mac has no folder yet")
        assertTrue(folder.attempts.isEmpty(), "not even asked")
    }

    @Test
    fun onABackupIsWrittenThenNotAgainWithinADay() = runBlocking {
        val folder = InMemoryBackupFolder()
        aNote()
        preferences.setAutoBackup(true, "/backups")

        assertTrue(backup(folder, noon))
        val name = folder.writes.single()
        assertTrue(BACKUP_FILE_NAME.matches(name) && name.startsWith("Noteelus-auto-"), name)
        assertEquals(noon.toEpochMilliseconds(), preferences.userPreferencesFlow.first().lastAutoBackupMillis)
        // A real zip: its local header comes first
        assertEquals(listOf<Byte>(0x50, 0x4b, 0x03, 0x04), folder.files.getValue(name).take(4))

        assertFalse(backup(folder, noon + 23.hours), "within a day")
        assertTrue(backup(folder, noon + 24.hours), "a day later")
        assertEquals(2, folder.writes.size)
    }

    @Test
    fun onlyTheSevenNewestBackupsStayAndTheUsersFilesAreLeft() = runBlocking {
        val folder = InMemoryBackupFolder()
        (1..9).forEach { day -> folder.files["Noteelus-auto-2026-10-%02d.zip".format(day)] = ByteArray(1) }
        // « Tout exporter » names its zip without « auto »: those are the user's, like any other file
        (1..9).forEach { day -> folder.files["Noteelus-2026-09-%02d.zip".format(day)] = ByteArray(1) }
        folder.files["mes notes.txt"] = ByteArray(1)
        folder.files["Noteelus-perso.zip"] = ByteArray(1)
        preferences.setAutoBackup(true, "/backups")

        assertTrue(backup(folder, noon))

        val backups = folder.files.keys.filter { BACKUP_FILE_NAME.matches(it) }.sorted()
        assertEquals(7, backups.size)
        assertEquals("Noteelus-auto-2026-10-04.zip", backups.first(), "the three oldest went")
        assertTrue(folder.files.containsKey("mes notes.txt") && folder.files.containsKey("Noteelus-perso.zip"), "the user's files stay")
        assertEquals(9, folder.files.keys.count { it.startsWith("Noteelus-2026-09-") }, "the exports stay, all nine")
    }

    @Test
    fun aBackupKeepsTheContainersWithTheirFoldersAndOwnNotes() = runBlocking {
        val folder = InMemoryBackupFolder()
        val box = database.containerDao().insertLast(ContainerEntity(name = "Boîte"))
        val plans = database.folderDao().insertLast(FolderEntity(name = "Plans", containerId = box))
        database.noteDao().insertLast(NoteEntity(folderId = plans, title = "Plan", content = "1"))
        database.noteDao().insertLast(NoteEntity(folderId = null, containerId = box, title = "À part", content = "2"))
        aNote()
        preferences.setAutoBackup(true, "/backups")

        assertTrue(backup(folder, noon))

        val zip = folder.files.getValue(folder.writes.single())
        val names = ZipInputStream(zip.inputStream()).use { input -> generateSequence { input.nextEntry?.name }.toList() }
        assertEquals(listOf("Boîte/Plans/Plan.md", "Boîte/À part.md", "Dossier/Note.md"), names)
    }

    @Test
    fun thePhonesWriteWithoutAChosenFolder() = runBlocking {
        val folder = InMemoryBackupFolder(isChosenByTheUser = false)
        preferences.setAutoBackup(true, null)
        assertTrue(backup(folder, noon))
    }

    @Test
    fun theMacFolderWritesListsAndDeletes() = runBlocking {
        val directory = Files.createTempDirectory("noteelus-backup").toFile()
        try {
            val mac = DesktopBackupFolder()
            assertTrue(mac.write("Noteelus-auto-2026-11-05.zip", byteArrayOf(1, 2), directory.path))
            assertTrue(mac.write("Noteelus-auto-2026-11-05.zip", byteArrayOf(3), directory.path), "the same day replaces")
            assertEquals(listOf("Noteelus-auto-2026-11-05.zip"), mac.list(directory.path), "and leaves no part behind")
            assertEquals(listOf<Byte>(3), File(directory, "Noteelus-auto-2026-11-05.zip").readBytes().toList())
            mac.delete("Noteelus-auto-2026-11-05.zip", directory.path)
            assertEquals(emptyList(), mac.list(directory.path))
            assertFalse(mac.write("Noteelus-auto-2026-11-05.zip", byteArrayOf(1), File(directory, "gone").path), "a folder that is gone")
        } finally {
            directory.deleteRecursively()
        }
    }

    @Test
    fun aLastBackupInTheFutureDoesNotHoldTheNextOneUp() = runBlocking {
        val folder = InMemoryBackupFolder()
        preferences.setAutoBackup(true, "/backups")
        preferences.setLastAutoBackupMillis((noon + 72.hours).toEpochMilliseconds()) // the clock was set back
        assertTrue(backup(folder, noon))
    }

    @Test
    fun theNameIsNeverTheExportsOwn() {
        assertEquals("Noteelus-auto-2026-11-05.zip", backupFileName(noon).replace(Regex("""\d{4}-\d{2}-\d{2}"""), "2026-11-05"))
        assertFalse(BACKUP_FILE_NAME.matches(exportFileBaseName(noon) + ".zip"))
    }
}
