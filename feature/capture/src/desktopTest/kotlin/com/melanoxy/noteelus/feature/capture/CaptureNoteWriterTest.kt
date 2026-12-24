package com.melanoxy.noteelus.feature.capture

import com.melanoxy.noteelus.feature.capture.data.CaptureDestination
import com.melanoxy.noteelus.feature.capture.data.CaptureNoteWriter
import com.melanoxy.noteelus.feature.capture.data.CaptureWriteResult
import com.melanoxy.noteelus.testing.core.inMemoryNoteeDatabase
import com.melanoxy.noteelus.core.database.entities.folder.FolderEntity
import com.melanoxy.noteelus.data.notes.repository.noteRepository.NoteRepositoryImp
import com.melanoxy.noteelus.core.platform.FileStorageManager
import com.melanoxy.noteelus.data.notes.services.NoteFiles
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class CaptureNoteWriterTest {

    private val database = inMemoryNoteeDatabase()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val tempStorageDir = Files.createTempDirectory("noteelus-capwriter-").toFile()
    private val storage = object : FileStorageManager {
        override fun getStoragePath(): String = tempStorageDir.absolutePath
        override suspend fun saveFile(fileName: String, data: ByteArray): String {
            val out = java.io.File(tempStorageDir, "${System.nanoTime()}-$fileName")
            out.writeBytes(data)
            return out.absolutePath
        }
        override suspend fun saveFileNamed(fileName: String, data: ByteArray): String {
            val out = java.io.File(tempStorageDir, fileName)
            out.writeBytes(data)
            return out.absolutePath
        }
        override suspend fun readFile(filePath: String): ByteArray? =
            java.io.File(filePath).takeIf { it.isFile }?.readBytes()
        override suspend fun deleteFile(filePath: String): Boolean =
            java.io.File(filePath).delete()
        override suspend fun fileExists(filePath: String): Boolean =
            java.io.File(filePath).exists()
        override fun appendToCrashLog(entry: String) = Unit
    }
    private val repository = NoteRepositoryImp(
        database.folderDao(),
        database.noteDao(),
        database.explorerOrderDao(),
        database.trashDao(),
        database.containerDao(),
        scope,
        fileStorageManager = storage,
    )
    private val noteFiles = NoteFiles(storage, database)
    private val writer = CaptureNoteWriter(repository, noteFiles, vault = null, appLock = null)

    @AfterTest
    fun tearDown() {
        scope.cancel()
        database.close()
        tempStorageDir.deleteRecursively()
    }

    @Test
    fun createsInboxAndAppendsPrependsLinkedClipboardEntries() = runTest {
        repository.createFolder(FolderEntity(name = "Notes"))
        val first = writer.writeTextCapture(
            destination = CaptureDestination.Inbox,
            text = "First captured thought",
            title = "Idea",
        )
        assertTrue(first is CaptureWriteResult.Saved)
        assertEquals("Captures", first.noteTitle)

        val second = writer.appendClipboardJournalEntry(
            noteId = first.noteId,
            text = "Copied line one",
            sourceApp = "Safari",
            imageBytes = null,
            imageFileName = null,
            newestFirst = true,
            includeSourceApp = true,
            includeImages = false,
        )
        assertTrue(second is CaptureWriteResult.Saved)

        val third = writer.appendClipboardJournalEntry(
            noteId = first.noteId,
            text = "Copied line two",
            sourceApp = "Arc",
            imageBytes = null,
            imageFileName = null,
            newestFirst = false,
            includeSourceApp = true,
            includeImages = false,
        )
        assertTrue(third is CaptureWriteResult.Saved)

        val note = repository.getNoteById(first.noteId).first()!!
        val idxOne = note.content.indexOf("Copied line one")
        val idxIdea = note.content.indexOf("First captured thought")
        val idxTwo = note.content.indexOf("Copied line two")
        assertTrue(idxOne in 0 until idxIdea, "Newest-first should prepend before existing content")
        assertTrue(idxIdea < idxTwo, "Bottom-append should come after existing content")
    }
}
