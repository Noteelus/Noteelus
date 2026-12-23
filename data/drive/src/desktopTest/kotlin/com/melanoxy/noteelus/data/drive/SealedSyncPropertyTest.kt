package com.melanoxy.noteelus.data.drive

import com.melanoxy.noteelus.testing.core.FakeDrive
import com.melanoxy.noteelus.testing.data.SyncDevice
import com.melanoxy.noteelus.testing.data.containerNamed
import com.melanoxy.noteelus.testing.data.encrypt
import com.melanoxy.noteelus.testing.data.holding
import com.melanoxy.noteelus.testing.data.liveUuids
import com.melanoxy.noteelus.testing.data.lock
import com.melanoxy.noteelus.testing.data.newSealedNote
import com.melanoxy.noteelus.testing.data.noteIdOf
import com.melanoxy.noteelus.testing.data.rowsBreakingTheRule
import com.melanoxy.noteelus.testing.data.sealedDuplicates
import com.melanoxy.noteelus.testing.data.sealedNotes
import com.melanoxy.noteelus.testing.data.texts
import com.melanoxy.noteelus.testing.data.type
import com.melanoxy.noteelus.testing.data.unlock
import com.melanoxy.noteelus.testing.data.vaultHere
import kotlinx.coroutines.runBlocking
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

// Random sequences of edits, new notes, notes to the Corbeille, locks, unlocks and syncs on two
// devices sharing an encrypted container (lot K5): once both are unlocked, their conflicts chosen
// and synced until nothing moves, both hold the same sealed bytes as Drive and the same texts. A
// failing seed is named
class SealedSyncPropertyTest {

    private val marker = "QXZ-hasard"

    @Test
    fun randomEditsLocksUnlocksAndSyncsOnTwoDevicesEndWithTheSameBytesAndTexts() = runBlocking<Unit> {
        for (seed in 1..16) {
            try {
                runOnce(seed)
            } catch (failure: Throwable) {
                throw AssertionError("seed $seed", failure)
            }
        }
    }

    private class Side(val device: SyncDevice, val box: Long) {
        val isOpen get() = device.vaultHere().state.value.open.isNotEmpty()
    }

    private suspend fun runOnce(seed: Int) {
        val drive = FakeDrive()
        SyncDevice(drive).use { a ->
            SyncDevice(drive).use { b ->
                val box = a.container("Coffre")
                repeat(3) { a.noteIn(box, "Note $it $marker", "texte $it $marker") }
                a.synced()
                b.synced()
                a.encrypt(box)
                a.synced()
                b.synced()
                val sides = listOf(Side(a, box), Side(b, b.containerNamed("Coffre").id))
                val random = Random(seed)
                repeat(40) { step ->
                    val side = sides[random.nextInt(sides.size)]
                    val device = side.device
                    when (random.nextInt(8)) {
                        0, 1 -> device.syncNow()
                        2, 3 -> if (side.isOpen) {
                            val notes = device.liveUuids(side.box)
                            device.type(device.noteIdOf(notes[random.nextInt(notes.size)]), "pas $step $marker ${random.nextInt(3)}")
                        }
                        4 -> if (side.isOpen) device.newSealedNote(side.box, "Neuve $step $marker", "neuve $step")
                        5 -> if (side.isOpen) device.lock(side.box) else device.unlock(side.box)
                        6 -> if (side.isOpen) {
                            val live = device.database.sealedDao().notesOfContainer(side.box).filter { it.deletedAt == null && !it.waitsForSeal }
                            if (live.size > 1) device.repository.deleteNote(live[random.nextInt(live.size)].id)
                        }
                        7 -> if (!side.isOpen) device.unlock(side.box)
                    }
                }
                // Both open, every conflict chosen, synced until nothing moves
                for (side in sides) if (!side.isOpen) side.device.unlock(side.box)
                repeat(4) {
                    for (side in sides) {
                        side.device.synced()
                        side.device.conflicts().forEach { side.device.sync.resolve(it, ConflictChoice.ThisDevice) }
                        side.device.synced()
                    }
                }
                assertEquals(drive.sealedNotes(), a.sealedNotes(box), "A and Drive")
                assertEquals(drive.sealedNotes(), b.sealedNotes(sides[1].box), "B and Drive")
                assertEquals(a.texts(box), b.texts(sides[1].box))
                assertEquals(emptyList(), drive.sealedDuplicates())
                assertEquals(emptyList(), drive.holding(marker))
                assertEquals(emptyList(), a.rowsBreakingTheRule())
                assertEquals(emptyList(), b.rowsBreakingTheRule())
            }
        }
    }
}
