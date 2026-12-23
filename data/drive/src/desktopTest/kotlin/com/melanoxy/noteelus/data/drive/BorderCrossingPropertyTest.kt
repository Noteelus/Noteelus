package com.melanoxy.noteelus.data.drive

import com.melanoxy.noteelus.core.drive.DRIVE_KIND
import com.melanoxy.noteelus.core.drive.DRIVE_KIND_NOTE
import com.melanoxy.noteelus.core.drive.DRIVE_KIND_SEALED_NOTE
import com.melanoxy.noteelus.core.drive.DRIVE_UUID
import com.melanoxy.noteelus.core.drive.kind
import com.melanoxy.noteelus.testing.core.FakeDrive
import com.melanoxy.noteelus.testing.data.CONTAINER_PASSWORD
import com.melanoxy.noteelus.testing.data.SyncDevice
import com.melanoxy.noteelus.testing.data.encrypt
import com.melanoxy.noteelus.testing.data.holding
import com.melanoxy.noteelus.testing.data.holds
import com.melanoxy.noteelus.testing.data.lock
import com.melanoxy.noteelus.testing.data.passesOut
import com.melanoxy.noteelus.core.database.model.NotePlace
import com.melanoxy.noteelus.testing.data.rowsBreakingTheRule
import com.melanoxy.noteelus.testing.data.sealedDuplicates
import com.melanoxy.noteelus.testing.data.texts
import com.melanoxy.noteelus.testing.data.type
import com.melanoxy.noteelus.testing.data.unlock
import com.melanoxy.noteelus.testing.data.vaultHere
import kotlinx.coroutines.runBlocking
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

// The crossing on Drive under random steps (docs/design/encrypted-containers.md, « Decided while
// building the crossing on Drive »): one plain container and two encrypted ones on two devices,
// notes and folders moved across the border on either device, edits in clear and sealed, locks and
// unlocks, syncs whole or cut before or after a Drive call, answers lost. At the end, both devices
// open and synced, every conflict chosen: every note is there once, equal on both, on Drive once on
// its side, nothing readable of a sealed one, nothing left to delete
class BorderCrossingPropertyTest {

    private class World(seed: Int) : AutoCloseable {
        val random = Random(seed)
        val drive = FakeDrive()
        val a = SyncDevice(drive)
        val b = SyncDevice(drive)
        val devices = listOf(a, b)
        val marker = "QXZ-p$seed"
        val tokens = mutableMapOf<String, String>() // uuid to the token every text of it holds
        var edits = 0
        // When a device refuses for a while to type the password for a move out made on the other
        // (the owner's decision of 14 November), drawn apart so that the steps stay the seed's
        val refusals = Random(seed + 1_000)
        override fun close() {
            a.close()
            b.close()
        }
    }

    private val names = listOf("Travail", "Coffre", "Second")

    private suspend fun World.made() {
        val travail = a.container("Travail")
        val coffre = a.container("Coffre")
        val second = a.container("Second")
        a.synced()
        b.synced()
        a.encrypt(coffre)
        a.encrypt(second)
        val folder = a.folder("Dossier $marker", travail)
        for (i in 0 until 6) {
            val token = "$marker-n$i"
            val id = if (i < 2) a.note(folder, "Note $token", "texte $token") else a.noteIn(travail, "Note $token", "texte $token")
            tokens[checkNotNull(a.database.sealedDao().note(id)).uuid] = token
        }
        a.synced()
        b.synced()
    }

    private suspend fun SyncDevice.containerOf(noteId: Long): Long? {
        val note = database.sealedDao().note(noteId) ?: return null
        return note.containerId ?: note.folderId?.let { database.sealedDao().folder(it)?.containerId }
    }

    private suspend fun SyncDevice.ensureOpen(containerId: Long?) {
        val container = containerId?.let { database.sealedDao().container(it) } ?: return
        if (container.isEncrypted && !vaultHere().isOpen(container.uuid)) unlock(container.id)
    }

    private suspend fun World.step(i: Int) {
        if (refusals.nextInt(8) == 0) {
            val owner = devices[refusals.nextInt(2)]
            owner.exits = if (owner.exits == SyncDevice.Exits.SaysYes) SyncDevice.Exits.Refuses else SyncDevice.Exits.SaysYes
        }
        val d = devices[random.nextInt(2)]
        val containers = d.containers().filter { it.name in names }
        val notes = d.database.sealedDao().let { dao -> containers.flatMap { dao.notesOfContainer(it.id) } }.filter { !it.waitsForSeal && it.deletedAt == null }
        when (random.nextInt(10)) {
            0, 1 -> {
                val note = notes.randomOrNull(random) ?: return
                val to = containers.random(random)
                d.ensureOpen(d.containerOf(note.id))
                d.ensureOpen(to.id)
                d.repository.pasteNote(note.id, NotePlace.Container(to.id), isCut = true, copySuffix = "(copie)", exits = d.vaultHere().passesOut(CONTAINER_PASSWORD))
            }
            2 -> {
                val folder = d.folders().filter { !it.waitsForSeal && it.deletedAt == null }.randomOrNull(random) ?: return
                val to = containers.random(random)
                d.ensureOpen(folder.containerId)
                d.ensureOpen(to.id)
                d.repository.pasteFolder(folder.id, isCut = true, copySuffix = "(copie)", containerId = to.id, exits = d.vaultHere().passesOut(CONTAINER_PASSWORD))
            }
            3, 4 -> {
                val note = notes.randomOrNull(random) ?: return
                val token = tokens[note.uuid] ?: return
                val text = "texte $token édité ${++edits} sur ${if (d === a) "A" else "B"}"
                if (note.sealedHead == null) d.edit(note.id, text) else {
                    d.ensureOpen(d.containerOf(note.id))
                    d.type(note.id, text)
                }
            }
            5 -> containers.filter { it.isEncrypted && d.vaultHere().isOpen(it.uuid) }.randomOrNull(random)?.let { d.lock(it.id) }
            6 -> containers.filter { it.isEncrypted }.randomOrNull(random)?.let { d.ensureOpen(it.id) }
            7 -> {
                drive.requestsBeforeCut = random.nextInt(14)
                drive.loseAnswers = random.nextBoolean()
                d.syncNow()
                drive.offline = false
                drive.requestsBeforeCut = null
                drive.loseAnswers = false
            }
            else -> d.syncNow()
        }
        // A move out that waits on the device that refuses: what this part of the test is for
        if (d.exits == SyncDevice.Exits.Refuses && d.sync.takenOutEverywhere.isNotEmpty()) waitedWhileRefusing++
    }

    // How many steps, over every seed, ended with a move out waiting on a device that refused
    private var waitedWhileRefusing = 0

    // Both open, synced, every conflict chosen on the device that shows it, until nothing moves
    private suspend fun World.settled() {
        // Whoever refused says yes at last
        for (d in devices) d.exits = SyncDevice.Exits.SaysYes
        for (d in devices) for (c in d.containers().filter { it.isEncrypted }) d.ensureOpen(c.id)
        var quiet = 0
        var rounds = 0
        while (quiet < 2) {
            assertTrue(++rounds < 14, "the devices never settle")
            val before = drive.requests.size
            for (d in devices) {
                d.synced()
                for (conflict in d.conflicts()) d.sync.resolve(conflict, ConflictChoice.ThisDevice)
                for (c in d.containers().filter { it.isEncrypted }) d.ensureOpen(c.id)
            }
            val wrote = drive.requests.drop(before).any { !it.startsWith("GET") }
            val waits = devices.any { it.database.sealedDao().deleteForGoodRows().isNotEmpty() || it.conflicts().isNotEmpty() }
            quiet = if (wrote || waits) 0 else quiet + 1
        }
    }

    // uuid to its container's name, title and text, opened
    private suspend fun SyncDevice.everyNote(): Map<String, Triple<String, String, String>> {
        val seen = mutableMapOf<String, Triple<String, String, String>>()
        for (container in containers()) {
            val notes = database.sealedDao().notesOfContainer(container.id)
            // A note in the Corbeille says so: none is put there by these steps
            fun place(note: com.melanoxy.noteelus.core.database.entities.note.NoteEntity) = container.name + if (note.deletedAt != null) " (corbeille)" else ""
            if (container.isEncrypted) {
                val opened = texts(container.id)
                for (note in notes) seen[note.uuid] = opened[note.uuid]?.let { Triple(place(note), it.first, it.second) } ?: Triple(place(note), "?", "?")
            } else {
                for (note in notes) seen[note.uuid] = Triple(place(note), note.title, note.content)
            }
        }
        return seen
    }

    private val failures = mutableListOf<String>()

    private fun run(seed: Int) = runBlocking<Unit> {
        World(seed).use { w ->
            try {
                w.made()
                repeat(45) { w.step(it) }
                w.settled()
                val onA = w.a.everyNote()
                val onB = w.b.everyNote()
                assertEquals(w.tokens.keys, onA.keys, "A lost or doubled a note")
                assertEquals(onA, onB)
                for ((uuid, note) in onA) {
                    assertTrue(w.tokens.getValue(uuid) in note.third, "a note holds another's text")
                    val files = w.drive.files.values.filter { it.appProperties[DRIVE_UUID] == uuid }
                    assertEquals(1, files.size, "Drive holds ${files.map { "${it.name} ${it.appProperties} in ${w.drive.files[it.parents.single()]?.name}" }} for $note")
                    val kind = files.single().appProperties[DRIVE_KIND]
                    assertTrue(note.first in names, "a note went to the Corbeille: $note")
                    val sealed = note.first != "Travail"
                    assertEquals(if (sealed) DRIVE_KIND_SEALED_NOTE else DRIVE_KIND_NOTE, kind)
                    if (sealed) assertEquals(emptyList(), w.drive.holding(w.tokens.getValue(uuid)), "a sealed note is readable on Drive")
                }
                assertEquals(emptyList(), w.drive.sealedDuplicates())
                for (d in w.devices) {
                    assertEquals(emptyList(), d.rowsBreakingTheRule())
                    assertEquals(emptyList(), d.database.sealedDao().deleteForGoodRows())
                }
            } catch (failure: Throwable) {
                failures += "seed $seed: ${failure.message?.take(700)}"
            }
        }
    }

    // Seeds 1 to 200, each device refusing for a while to follow a move out made on the other (the
    // owner's decision of 14 November). Of 1 to 100, three did not end well as the lot was built (48, 74 and 83): the
    // review explained and fixed them (docs/design/encrypted-containers.md, « What the review of the
    // crossing on Drive changed »; BorderCrossingReviewTest holds each cause as a small test)
    @Test
    fun randomCrossingsOnTwoDevicesEndWithEveryNoteOnceAndEqual() {
        for (seed in 1..200) run(seed)
        assertEquals(emptyList(), failures)
        assertTrue(waitedWhileRefusing > 50, "the refusals never held a move out back: $waitedWhileRefusing")
        println("steps with a move out waiting on a device that refused: $waitedWhileRefusing")
    }
}
