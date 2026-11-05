package com.melanoxy.noteelus.data.services

import com.melanoxy.noteelus.ui.screens.editor.EditorTestApp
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

    private val app = EditorTestApp()
    private val noon = Instant.parse("2026-11-05T12:00:00Z")

    @AfterTest
    fun closeApp() = app.close()

    private suspend fun backup(folder: InMemoryBackupFolder, now: Instant) =
        AutoBackup(app.userPreferencesRepository, app.noteRepository, folder) { "Untitled" }.runIfDue(now)

    @Test
    fun offOrWithoutAChosenFolderNothingIsWritten() = runBlocking {
        val folder = InMemoryBackupFolder()
        app.folder("Dossier", "Note" to "texte")
        assertFalse(backup(folder, noon), "off")
        app.userPreferencesRepository.setAutoBackup(true, null)
        assertFalse(backup(folder, noon), "on, but the Mac has no folder yet")
        assertTrue(folder.writes.isEmpty())
    }

    @Test
    fun onABackupIsWrittenThenNotAgainWithinADay() = runBlocking {
        val folder = InMemoryBackupFolder()
        app.folder("Dossier", "Note" to "texte")
        app.userPreferencesRepository.setAutoBackup(true, "/backups")

        assertTrue(backup(folder, noon))
        val name = folder.writes.single()
        assertTrue(BACKUP_FILE_NAME.matches(name), name)
        assertEquals(noon.toEpochMilliseconds(), app.userPreferencesRepository.userPreferencesFlow.first().lastAutoBackupMillis)
        // A real zip: its local header comes first
        assertEquals(listOf<Byte>(0x50, 0x4b, 0x03, 0x04), folder.files.getValue(name).take(4))

        assertFalse(backup(folder, noon + 23.hours), "within a day")
        assertTrue(backup(folder, noon + 24.hours), "a day later")
        assertEquals(2, folder.writes.size)
    }

    @Test
    fun onlyTheSevenNewestBackupsStayAndTheUsersFilesAreLeft() = runBlocking {
        val folder = InMemoryBackupFolder()
        (1..9).forEach { day -> folder.files["Noteelus-2026-10-%02d.zip".format(day)] = ByteArray(1) }
        folder.files["mes notes.txt"] = ByteArray(1)
        folder.files["Noteelus-perso.zip"] = ByteArray(1)
        app.userPreferencesRepository.setAutoBackup(true, "/backups")

        assertTrue(backup(folder, noon))

        val backups = folder.files.keys.filter { BACKUP_FILE_NAME.matches(it) }.sorted()
        assertEquals(7, backups.size)
        assertEquals("Noteelus-2026-10-04.zip", backups.first(), "the three oldest went")
        assertTrue(folder.files.containsKey("mes notes.txt") && folder.files.containsKey("Noteelus-perso.zip"), "the user's files stay")
    }

    @Test
    fun thePhonesWriteWithoutAChosenFolder() = runBlocking {
        val folder = InMemoryBackupFolder(isChosenByTheUser = false)
        app.userPreferencesRepository.setAutoBackup(true, null)
        assertTrue(backup(folder, noon))
    }

    @Test
    fun theMacFolderWritesListsAndDeletes() = runBlocking {
        val directory = Files.createTempDirectory("noteelus-backup").toFile()
        try {
            val mac = DesktopBackupFolder()
            assertTrue(mac.write("Noteelus-2026-11-05.zip", byteArrayOf(1, 2), directory.path))
            assertEquals(listOf("Noteelus-2026-11-05.zip"), mac.list(directory.path))
            mac.delete("Noteelus-2026-11-05.zip", directory.path)
            assertEquals(emptyList(), mac.list(directory.path))
            assertFalse(mac.write("Noteelus-2026-11-05.zip", byteArrayOf(1), File(directory, "gone").path), "a folder that is gone")
        } finally {
            directory.deleteRecursively()
        }
    }
}
