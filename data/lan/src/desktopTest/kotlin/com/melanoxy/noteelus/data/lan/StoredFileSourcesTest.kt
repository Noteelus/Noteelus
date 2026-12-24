package com.melanoxy.noteelus.data.lan

import com.melanoxy.noteelus.core.crypto.RandomAccessByteSource
import com.melanoxy.noteelus.core.database.model.NotePlace
import com.melanoxy.noteelus.testing.core.FolderFileStorageManager
import com.melanoxy.noteelus.testing.data.VaultFixture
import kotlinx.coroutines.runBlocking
import java.io.File
import kotlin.random.Random
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFails
import kotlin.test.assertNotNull
import kotlin.test.assertNull

// What a share reads from: a plain file as it is on the disk, a sealed one through its open
// container only, and nothing once it is locked
class StoredFileSourcesTest {

    private val app = VaultFixture()
    private val storage = FolderFileStorageManager(app.folder)
    private val sources = StoredFileSources(storage, app.vault)

    @AfterTest
    fun close() = app.close()

    private fun RandomAccessByteSource.whole(): ByteArray = use { source ->
        val bytes = ByteArray(source.size.toInt())
        var at = 0
        while (at < bytes.size) {
            val read = source.readAt(at.toLong(), bytes, at, minOf(10_000, bytes.size - at))
            check(read > 0) { "ended at $at of ${bytes.size}" }
            at += read
        }
        bytes
    }

    @Test
    fun aPlainFileIsReadFromTheDisk() = runBlocking {
        val bytes = Random(3).nextBytes(150_000)
        storage.saveFileNamed("clip.mp4", bytes)
        assertContentEquals(bytes, assertNotNull(sources.open("clip.mp4", noteId = null)).whole())
        val shared = assertNotNull(lanSharedFileOf("Vacances.mp4") { sources.open("clip.mp4", noteId = null) })
        assertEquals(150_000, shared.sizeBytes)
        assertNull(lanSharedFileOf("Rien.mp4") { sources.open("absent.mp4", noteId = null) })
    }

    @Test
    fun aSealedFileIsReadWhileItsContainerIsOpenAndNoLonger() = runBlocking<Unit> {
        val containerId = app.container()
        val noteId = app.note(NotePlace.Container(containerId), "Titre", "texte")
        app.encrypt(containerId)
        val bytes = Random(5).nextBytes(150_000)
        val name = checkNotNull(app.vault.sealNewFile(noteId, "clip.mp4", bytes))
        assertContentEquals(bytes, assertNotNull(sources.open(name, noteId)).whole())

        val halfRead = assertNotNull(sources.open(name, noteId))
        app.vault.lock(containerId)
        assertFails("a download went on after the lock") { halfRead.readAt(100_000, ByteArray(1_000), 0, 1_000) }
        halfRead.close()
        assertNull(sources.open(name, noteId))
        assertEquals(emptyList(), app.folder.walk().filter(File::isFile).filter { it.length() >= bytes.size && it.readBytes().take(64) == bytes.take(64) }.toList())
    }
}
