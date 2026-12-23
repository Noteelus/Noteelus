package com.melanoxy.noteelus.data.drive

import com.melanoxy.noteelus.core.drive.DRIVE_KIND_CONTAINER_KEY
import com.melanoxy.noteelus.data.notes.vault.VaultAnswer
import com.melanoxy.noteelus.testing.core.FakeDrive
import com.melanoxy.noteelus.testing.data.CONTAINER_PASSWORD
import com.melanoxy.noteelus.testing.data.SyncDevice
import com.melanoxy.noteelus.testing.data.containerNamed
import com.melanoxy.noteelus.testing.data.encrypt
import com.melanoxy.noteelus.testing.data.lock
import com.melanoxy.noteelus.testing.data.ofKind
import com.melanoxy.noteelus.testing.data.unlock
import com.melanoxy.noteelus.testing.data.vaultHere
import kotlinx.coroutines.runBlocking
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull

// The key file on Google Drive (§6, lot K5, and the rule of the review of K1): two passwords changed
// on two devices, the later wins on both, and a key file from Drive replaces this device's only once
// it has opened here; a damaged one on Drive is replaced by this device's whole one
class SealedKeyFileSyncTest {

    private val drive = FakeDrive()
    private val a = SyncDevice(drive)
    private val b = SyncDevice(drive)

    @AfterTest
    fun close() {
        a.close()
        b.close()
    }

    private suspend fun boxOnBoth(): Pair<Long, Long> {
        val box = a.container("Coffre")
        a.noteIn(box, "Note", "texte")
        a.synced()
        b.synced()
        a.encrypt(box)
        a.synced()
        b.synced()
        return box to b.containerNamed("Coffre").id
    }

    @Test
    fun twoPasswordsChangedOnTwoDevicesTheLaterWinsOnBoth() = runBlocking<Unit> {
        val (box, onB) = boxOnBoth()
        val uuid = b.containerNamed("Coffre").uuid
        // A first, B later, neither synced in between
        assertEquals(VaultAnswer.Done, a.vaultHere().changePassword(box, CONTAINER_PASSWORD.toCharArray(), "celui de A".toCharArray()))
        Thread.sleep(5)
        assertEquals(VaultAnswer.Done, b.vaultHere().changePassword(onB, CONTAINER_PASSWORD.toCharArray(), "celui de B".toCharArray()))
        a.synced()
        b.synced()
        a.synced()
        // B's went up; on A it waits beside A's own until it opens there
        assertEquals(b.database.sealedDao().keyFile(uuid), drive.ofKind(DRIVE_KIND_CONTAINER_KEY).single().content)
        assertNotNull(a.database.sealedDao().key(uuid)?.driveKeyFile)
        a.lock(box)
        a.unlock(box, "celui de B")
        assertNull(a.database.sealedDao().key(uuid)?.driveKeyFile)
        assertEquals(b.database.sealedDao().keyFile(uuid), a.database.sealedDao().keyFile(uuid))
        // Nothing to send after that: the same text on both sides (1 delta check)
        val before = drive.requests.size
        a.synced()
        assertEquals(1, drive.requests.size - before)
        a.lock(box)
        assertIs<VaultAnswer.Wrong>(a.vaultHere().unlock(box, "celui de A".toCharArray()))
    }

    @Test
    fun aKeyFileDamagedOnDriveIsReplacedByThisDevicesWholeOne() = runBlocking<Unit> {
        val (box, _) = boxOnBoth()
        val uuid = b.containerNamed("Coffre").uuid
        val onDrive = drive.ofKind(DRIVE_KIND_CONTAINER_KEY).single()
        onDrive.content = onDrive.content.replace("\"v\":1", "\"v\":1 ")
        onDrive.revision++
        a.synced()
        assertEquals(a.database.sealedDao().keyFile(uuid), drive.ofKind(DRIVE_KIND_CONTAINER_KEY).single().content)
        assertNull(a.database.sealedDao().key(uuid)?.driveKeyFile)
        a.lock(box)
        a.unlock(box)
    }
}
