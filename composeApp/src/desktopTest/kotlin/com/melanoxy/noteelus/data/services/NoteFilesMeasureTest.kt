package com.melanoxy.noteelus.data.services

import com.melanoxy.noteelus.data.local.database.inMemoryNoteeDatabase
import com.melanoxy.noteelus.data.local.domain.entities.container.ContainerEntity
import com.melanoxy.noteelus.data.local.domain.entities.note.NoteEntity
import kotlinx.coroutines.runBlocking
import java.io.File
import java.io.RandomAccessFile
import kotlin.io.path.createTempDirectory
import kotlin.random.Random
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue
import kotlin.time.measureTimedValue

// What finding a file again and the launch's clean-up cost, on a disk, with 2,000 files each named
// by a note (docs/design/note-files.md). The numbers are printed (MEASURE) for the design's table;
// the bounds asserted are loose, for a busy machine
class NoteFilesMeasureTest {

    private val folder = createTempDirectory("files").toFile()
    private val database = inMemoryNoteeDatabase()
    private val storage = FolderFileStorageManager(folder)
    private val random = Random(13)

    @AfterTest
    fun close() {
        database.close()
        folder.deleteRecursively()
    }

    // 2,000 pictures of 20 to 60 KB, each named by a note of a plain container
    private var containerId = 0L

    private suspend fun twoThousandNamedFiles(): List<String> {
        containerId = database.containerDao().insert(ContainerEntity(name = "Travail"))
        val names = List(2_000) { i ->
            val name = storageFileName("photo$i.jpg")
            File(folder, name).writeBytes(random.nextBytes(20_000 + random.nextInt(40_000)))
            name
        }
        names.forEachIndexed { i, name ->
            database.noteDao().insertLast(NoteEntity(folderId = null, containerId = containerId, title = "Note $i", content = "Texte $i\n\n![photo]($name)\n"))
        }
        return names
    }

    private fun say(line: String) = println("MEASURE $line")

    @Test
    fun aSmallPictureAmongTwoThousandFilesStaysInstant() = runBlocking {
        val names = twoThousandNamedFiles()
        val files = NoteFiles(storage, database)
        // Warm the JVM and the database once, as a running app is
        files.batch(null, null, null).store("chaud.jpg", "jpg", random.nextBytes(1_234))

        val fresh = random.nextBytes(33_333)
        val (new, newTime) = measureTimedValue { files.batch(null, null, null).store("neuve.jpg", "jpg", fresh) }
        val (saved, saveTime) = measureTimedValue { storage.saveFile("neuve.jpg", fresh) }
        File(saved).delete()
        val existing = File(folder, names[1_000]).readBytes()
        val (again, againTime) = measureTimedValue { files.batch(null, null, null).store("photo.jpg", "jpg", existing) }

        say("small picture, new among 2000 files: ${newTime.inWholeMilliseconds} ms (the save alone ${saveTime.inWholeMilliseconds} ms)")
        say("small picture, already there among 2000 files: ${againTime.inWholeMilliseconds} ms")
        assertNotEquals(names[1_000], new.storedName)
        assertEquals(names[1_000], again.storedName)
        assertTrue(newTime.inWholeMilliseconds < 1_000 && againTime.inWholeMilliseconds < 1_000)
        assertEquals(0, storage.wholeReads.get())
    }

    @Test
    fun aLargeVideoNeverReadsTheOtherFiles() = runBlocking {
        val names = twoThousandNamedFiles()
        val files = NoteFiles(storage, database)
        files.batch(null, null, null).store("chaud.jpg", "jpg", random.nextBytes(1_234))
        val size = 200 * 1024 * 1024
        val video = ByteArray(size) { (it % 253).toByte() }

        // No file of its size: one listing, nothing read
        val (saved, saveTime) = measureTimedValue { storage.saveFile("film.mp4", video) }
        File(saved).delete()
        val (first, firstTime) = measureTimedValue { files.batch(null, null, null).store("film.mp4", "mp4", video) }
        say("200 MB video, no file of its size among 2000: ${firstTime.inWholeMilliseconds} ms (the save alone ${saveTime.inWholeMilliseconds} ms)")

        // A file of its size, named by a note, that differs in its last byte only: read to its end
        val twin = File(folder, first.storedName)
        RandomAccessFile(twin, "rw").use { it.seek(size - 1L); it.write(255) }
        database.noteDao().insertLast(NoteEntity(folderId = null, containerId = containerId, title = "Film", content = "![film](${first.storedName})"))
        val (second, secondTime) = measureTimedValue { files.batch(null, null, null).store("film.mp4", "mp4", video) }
        say("200 MB video, one of its size differing in its last byte: ${secondTime.inWholeMilliseconds} ms")
        assertNotEquals(first.storedName, second.storedName)

        // The very same: found, nothing written
        val (third, thirdTime) = measureTimedValue { files.batch(null, null, null).store("film.mp4", "mp4", video) }
        say("200 MB video, already there: ${thirdTime.inWholeMilliseconds} ms")
        assertEquals(second.storedName, third.storedName)
        assertEquals(0, storage.wholeReads.get())
        assertTrue(names.all { File(folder, it).exists() })
    }

    @Test
    fun theLaunchsCleanUpOfTwoThousandFilesIsQuick() = runBlocking {
        val names = twoThousandNamedFiles()
        val orphans = List(100) { storageFileName("perdu$it.png").also { name -> File(folder, name).writeBytes(random.nextBytes(5_000)) } }
        val (gone, time) = measureTimedValue { NoteFiles(storage, database).cleanUpAtLaunch() }
        say("launch's clean-up, 2000 named files and 100 orphans: ${time.inWholeMilliseconds} ms")
        assertEquals(orphans.toSet(), gone)
        assertTrue(names.all { File(folder, it).exists() })
        val (none, again) = measureTimedValue { NoteFiles(storage, database).cleanUpAtLaunch() }
        say("launch's clean-up, 2000 named files and nothing to delete: ${again.inWholeMilliseconds} ms")
        assertEquals(emptySet(), none)
        assertTrue(time.inWholeMilliseconds < 5_000)
    }
}
