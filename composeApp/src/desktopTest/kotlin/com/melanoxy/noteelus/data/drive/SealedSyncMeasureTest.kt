package com.melanoxy.noteelus.data.drive

import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.measureTime

// What a sealed pass of 200 notes costs against the fake Drive (lot K5): the encryption going up,
// the second device taking it, and a pass with nothing to do, which must be the listings alone: no
// download, no write. The times are printed for the report; the fake Drive answers in memory, so
// they measure this code, not the network
class SealedSyncMeasureTest {

    @Test
    fun aSealedPassOf200Notes() = runBlocking<Unit> {
        val drive = FakeDrive()
        SyncDevice(drive).use { a ->
            SyncDevice(drive).use { b ->
                val box = a.container("Coffre")
                val folders = (1..10).map { a.folder("Dossier $it", box) }
                repeat(200) { a.note(folders[it % folders.size], "Note $it", "Texte de la note $it. ".repeat(40)) }
                a.synced()
                b.synced()
                a.encrypt(box)

                var before = drive.requests.size
                val up = measureTime { a.synced() }
                val upRequests = drive.requests.size - before
                before = drive.requests.size
                val handOff = measureTime { b.synced() }
                val handOffRequests = drive.requests.size - before

                before = drive.requests.size
                val idle = measureTime { a.synced() }
                val idleRequests = drive.requests.drop(before)
                // findRoot and the one listing: never a file read or written
                assertEquals(listOf("GET /drive/v3/files", "GET /drive/v3/files"), idleRequests)
                before = drive.requests.size
                a.lock(box)
                val idleLocked = measureTime { a.synced() }
                assertEquals(2, drive.requests.size - before)

                val onB = b.containerNamed("Coffre").id
                a.unlock(box)
                b.unlock(onB)
                assertEquals(a.texts(box), b.texts(onB))
                assertEquals(200, drive.sealedNotes().size)
                assertTrue(up.inWholeSeconds < 60)
                println("K5 measure, 200 notes: encryption up ${up.inWholeMilliseconds} ms, $upRequests requests; " +
                    "second device ${handOff.inWholeMilliseconds} ms, $handOffRequests requests; " +
                    "pass with nothing to do ${idle.inWholeMilliseconds} ms open, ${idleLocked.inWholeMilliseconds} ms locked, 2 requests")
            }
        }
    }
}
