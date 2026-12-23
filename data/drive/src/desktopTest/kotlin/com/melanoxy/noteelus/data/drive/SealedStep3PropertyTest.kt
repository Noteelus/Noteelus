package com.melanoxy.noteelus.data.drive

import com.melanoxy.noteelus.core.drive.DRIVE_KIND_SEALED_CONTAINER
import com.melanoxy.noteelus.testing.core.FakeDrive
import com.melanoxy.noteelus.testing.data.SyncDevice
import com.melanoxy.noteelus.testing.data.containerNamed
import com.melanoxy.noteelus.testing.data.encrypt
import com.melanoxy.noteelus.testing.data.holding
import com.melanoxy.noteelus.testing.data.holds
import com.melanoxy.noteelus.testing.data.lock
import com.melanoxy.noteelus.testing.data.ofKind
import com.melanoxy.noteelus.testing.data.plainUnder
import com.melanoxy.noteelus.testing.data.rowsBreakingTheRule
import com.melanoxy.noteelus.testing.data.sealedNotes
import com.melanoxy.noteelus.testing.data.texts
import com.melanoxy.noteelus.testing.data.unlock
import com.melanoxy.noteelus.testing.data.vaultHere
import kotlinx.coroutines.runBlocking
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Clock

// Step 3 of the encryption on Drive deletes plain files for good (the review of K5): random clear
// edits, renames and new notes on B before it learns of the encryption, an app from before K5 that
// keeps editing in clear, A locked and open, syncs cut before and after Drive's calls, answers lost.
// Once both are open and synced until nothing moves, every text sent in clear is in a note of A or
// B, or was one side of a conflict shown to the owner, and nothing is left in clear on Drive. A
// failing seed is named
class SealedStep3PropertyTest {

    private val marker = "QXZ-étape"

    @Test
    fun clearEditsRenamesCutsAndLocksAroundTheEncryptionNeverLoseAClearText() = runBlocking<Unit> {
        // The builder's sixteen seeds were 1 to 16; these are others, and longer
        val only = System.getenv("K5_SEED")?.toIntOrNull()
        for (seed in (only?.let { it..it } ?: 101..119)) {
            try {
                runOnce(seed, withOldApp = seed % 2 == 0)
            } catch (failure: Throwable) {
                throw AssertionError("seed $seed", failure)
            }
        }
    }

    private suspend fun SyncDevice.boxNotes(name: String) = database.sealedDao().notesOfContainer(containerNamed(name).id)

    private suspend fun runOnce(seed: Int, withOldApp: Boolean) {
        val drive = FakeDrive()
        SyncDevice(drive).use { a ->
            SyncDevice(drive).use { b ->
                SyncDevice(drive, encrypts = false).use { old ->
                    val box = a.container("Coffre")
                    val folder = a.folder("Dossier $marker", box)
                    repeat(2) { a.noteIn(box, "Note $it $marker", "texte $it $marker") }
                    repeat(2) { a.note(folder, "Rangée $it $marker", "rangé $it $marker") }
                    a.synced()
                    b.synced()
                    if (withOldApp) old.synced()
                    val random = Random(seed)
                    // What was sent in clear, by uuid: B's own (the « Note » ones and those it made)
                    // and the old app's (the « Rangée » ones), each note one writer
                    val sent = mutableMapOf<String, Pair<String, String>>()
                    val typedOnB = mutableMapOf<String, Pair<String, String>>()
                    var encrypted = false
                    val encryptAt = random.nextInt(2, 12)
                    val log = mutableListOf<String>()
                    repeat(36) { step ->
                        if (step == encryptAt) {
                            a.encrypt(box)
                            encrypted = true
                        }
                        val bPlain = !b.containerNamed("Coffre").isEncrypted
                        val action = random.nextInt(10)
                        log += "$step: $action bPlain=$bPlain aOpen=${a.vaultHere().isOpen(a.containerNamed("Coffre").uuid)} plain=${drive.noteFiles().map { it.name + '@' + it.revision + '/' + it.version + ' ' + it.content.take(14) + ' ' + it.parents }}"
                        when (action) {
                            0, 1 -> if (bPlain) {
                                val note = b.boxNotes("Coffre").filter { it.deletedAt == null && !it.title.startsWith("Rangée") }.randomOrNull(random)
                                if (note != null) {
                                    val text = "B $step $marker"
                                    b.edit(note.id, text)
                                    typedOnB[note.uuid] = note.title to text
                                }
                            }
                            2 -> if (bPlain) {
                                val note = b.boxNotes("Coffre").filter { it.deletedAt == null && !it.title.startsWith("Rangée") }.randomOrNull(random)
                                if (note != null) {
                                    val title = "Titre B $step $marker"
                                    b.database.noteDao().rename(note.id, title, Clock.System.now().toEpochMilliseconds())
                                    typedOnB[note.uuid] = title to checkNotNull(b.database.sealedDao().note(note.id)).content
                                }
                            }
                            3 -> if (bPlain && random.nextInt(3) == 0) {
                                val id = b.noteIn(b.containerNamed("Coffre").id, "Neuve B $step $marker", "neuve $step $marker")
                                typedOnB[checkNotNull(b.database.sealedDao().note(id)).uuid] = "Neuve B $step $marker" to "neuve $step $marker"
                            }
                            4 -> if (b.syncNow() is DriveSyncState.Synced && bPlain) sent += typedOnB
                            5 -> a.syncNow()
                            6 -> if (encrypted) {
                                if (a.vaultHere().isOpen(a.containerNamed("Coffre").uuid)) a.lock(box) else a.unlock(box)
                            }
                            7, 8 -> {
                                drive.requestsBeforeCut = random.nextInt(0, 14)
                                drive.loseAnswers = random.nextBoolean()
                                val bWasPlain = bPlain
                                val state = if (random.nextBoolean()) a.syncNow() else b.syncNow()
                                drive.offline = false
                                drive.requestsBeforeCut = null
                                drive.loseAnswers = false
                                // A cut answer may still have sent B's edits: they count as sent
                                if (bWasPlain) sent += typedOnB
                                state.toString()
                            }
                            9 -> if (withOldApp) {
                                val note = old.notes().filter { it.deletedAt == null && it.title.startsWith("Rangée") }.randomOrNull(random)
                                if (note != null) {
                                    val text = "vieille $step $marker"
                                    old.edit(note.id, text)
                                    old.syncNow()
                                    // Its file deleted for good on Drive: the old app asks its owner first,
                                    // who keeps this device's, and it makes the container again in clear
                                    old.conflicts().filter { it.noteUuid == note.uuid }.forEach { old.sync.resolve(it, ConflictChoice.ThisDevice) }
                                    old.syncNow()
                                    // Sent once Drive holds it: an old app may also keep it to itself (its
                                    // container is gone from its listing), which is not this lot's to lose
                                    if (drive.holds(text)) sent[note.uuid] = note.title to text
                                }
                            }
                        }
                    }
                    if (!encrypted) a.encrypt(box)
                    // B's last clear words, synced or not: kept aside if never sent
                    if (!b.containerNamed("Coffre").isEncrypted) {
                        b.synced()
                        sent += typedOnB
                    }
                    // Both open, synced until nothing moves; every conflict's two sides are seen
                    val seen = mutableSetOf<Pair<String, String>>()
                    if (!a.vaultHere().isOpen(a.containerNamed("Coffre").uuid)) a.unlock(box)
                    a.synced()
                    b.synced()
                    val onB = b.containerNamed("Coffre").id
                    if (!b.vaultHere().isOpen(b.containerNamed("Coffre").uuid)) b.unlock(onB)
                    repeat(5) {
                        for ((device, id) in listOf(a to box, b to onB)) {
                            device.synced()
                            for (conflict in device.conflicts()) {
                                seen += conflict.thisDevice.title to conflict.thisDevice.text
                                seen += conflict.drive.title to conflict.drive.text
                                device.sync.resolve(conflict, ConflictChoice.ThisDevice)
                            }
                            device.synced()
                            seen += device.texts(id).values
                        }
                    }
                    for ((uuid, text) in sent) assertTrue(text in seen, "the clear text of $uuid is lost: $text, seen $seen\n" + log.joinToString("\n"))
                    assertEquals(a.texts(box), b.texts(onB))
                    assertEquals(drive.sealedNotes(), a.sealedNotes(box), "A and Drive")
                    val sealedFolder = drive.ofKind(DRIVE_KIND_SEALED_CONTAINER).single()
                    assertEquals(emptyList(), drive.plainUnder(sealedFolder.id).map { it.name })
                    if (!withOldApp) assertEquals(emptyList(), drive.holding(marker), "readable on Drive")
                    assertEquals(emptyList(), a.rowsBreakingTheRule())
                    assertEquals(emptyList(), b.rowsBreakingTheRule())
                }
            }
        }
    }
}
