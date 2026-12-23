package com.melanoxy.noteelus.data.vault

import com.melanoxy.noteelus.core.database.model.NotePlace
import com.melanoxy.noteelus.core.platform.storageFileName
import com.melanoxy.noteelus.data.notes.vault.Encryption
import com.melanoxy.noteelus.data.notes.vault.Preparation
import com.melanoxy.noteelus.data.notes.vault.PreparedEncryption
import com.melanoxy.noteelus.data.notes.vault.VaultState
import com.melanoxy.noteelus.data.notes.vault.bytes
import com.melanoxy.noteelus.data.notes.vault.contents
import com.melanoxy.noteelus.testing.data.PASSWORD
import com.melanoxy.noteelus.testing.data.VaultFixture
import com.melanoxy.noteelus.ui.components.items.vault.ContainerDialog
import com.melanoxy.noteelus.ui.components.items.vault.ContainerDialogs
import com.melanoxy.noteelus.ui.components.items.vault.EncryptStep
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import okio.FileSystem
import okio.ForwardingFileSystem
import okio.ForwardingSink
import okio.IOException
import okio.Path
import okio.Sink
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

// The disk as the files' job sees it: how many times each sealed file was written, how many
// writers one file had at once, a write held until the test lets it go, a disk that refuses
private class WatchedDisk : ForwardingFileSystem(FileSystem.SYSTEM) {
    class Gate(val at: Int) {
        val reached = CountDownLatch(1)
        val open = CountDownLatch(1)
    }

    val written = ConcurrentHashMap<String, AtomicInteger>()
    private val writers = ConcurrentHashMap<String, AtomicInteger>()
    val mostWritersOfOneFile = AtomicInteger(0)
    private val count = AtomicInteger(0)
    @Volatile var gate: Gate? = null
    @Volatile var isFull = false

    override fun sink(file: Path, mustCreate: Boolean): Sink {
        if (!file.name.endsWith(".nfile.part")) return super.sink(file, mustCreate)
        if (isFull) throw IOException("no space left on the disk")
        val nth = count.incrementAndGet()
        written.getOrPut(file.name) { AtomicInteger() }.incrementAndGet()
        val now = writers.getOrPut(file.name) { AtomicInteger() }
        mostWritersOfOneFile.accumulateAndGet(now.incrementAndGet(), ::maxOf)
        gate?.takeIf { it.at == nth }?.let {
            it.reached.countDown()
            it.open.await(20, TimeUnit.SECONDS)
        }
        return object : ForwardingSink(super.sink(file, mustCreate)) {
            override fun close() {
                try {
                    super.close()
                } finally {
                    now.decrementAndGet()
                }
            }
        }
    }
}

// What lot K3 changed inside the vault (docs/design/encrypted-containers.md, « Decided while
// building K3 »): the key made before anything is sealed, handed over once or wiped; the files'
// job stopped and started again; and what the dialogs' state does with the key and the clipboard
class EncryptionStepsTest {

    private val disk = WatchedDisk()
    private val app = VaultFixture(fileSystem = disk)

    @AfterTest
    fun theRuleHoldsAndTheFolderGoes() = runBlocking<Unit> {
        try {
            assertEquals(emptyList(), app.rowsBreakingTheRule())
        } finally {
            app.close()
        }
    }

    private suspend fun container(id: Long) = checkNotNull(app.database.sealedDao().container(id))

    private suspend fun prepared(containerId: Long): PreparedEncryption =
        assertIs<Preparation.Prepared>(app.vault.prepareEncryption(containerId, PASSWORD.toCharArray())).encryption

    private fun attachment(name: String, bytes: ByteArray): String {
        val stored = storageFileName(name)
        File(app.folder, stored).writeBytes(bytes)
        return stored
    }

    private suspend fun waitUntil(what: String, condition: suspend () -> Boolean) {
        try {
            withTimeout(10_000) { while (!condition()) delay(10) }
        } catch (e: kotlinx.coroutines.TimeoutCancellationException) {
            throw AssertionError("never: $what")
        }
    }

    // ---- THE KEY MADE BEFORE ANYTHING IS SEALED ----

    // A prepared key seals nothing and writes no key file. Discarded (Annuler), both keys are
    // wiped and the encryption it was made for is refused
    @Test
    fun aPreparedKeySealsNothingAndIsWipedWhenDiscarded() = runBlocking<Unit> {
        val containerId = app.container()
        val noteId = app.note(NotePlace.Container(containerId), "Titre", "texte")
        val made = prepared(containerId)
        assertFalse(container(containerId).isEncrypted)
        assertEquals("Titre", app.row(noteId)?.title, "a row was sealed before the key was put away")
        assertNull(app.database.sealedDao().keyFile(container(containerId).uuid), "the key file is written by the encryption only")
        assertFalse(made.made.key.isWiped)

        made.discard()
        assertTrue(made.made.key.isWiped, "Annuler left the container's key whole")
        assertFailsWith<IllegalStateException>("Annuler left the recovery key whole") { made.recoveryKey.formatted() }
        assertIs<Encryption.Refused>(app.vault.encrypt(made))
        assertFalse(container(containerId).isEncrypted)
        assertEquals("Titre", app.row(noteId)?.title)
    }

    // Handed over once: the same key a second time is refused, and a discard that comes after
    // (the dialog closed while the rows are sealed) never wipes the key the vault now works with
    @Test
    fun aPreparedKeyIsGivenOnceAndIsTheVaultsFromThen() = runBlocking<Unit> {
        val containerId = app.container()
        val noteId = app.note(NotePlace.Container(containerId), "Titre", "texte")
        val made = prepared(containerId)
        val shown = made.recoveryKey.formatted().concatToString()

        val done = assertIs<Encryption.Encrypted>(app.vault.encrypt(made))
        assertEquals(shown, done.recoveryKey.formatted().concatToString(), "the key shown at step 2 is the one that opens it")
        assertIs<Encryption.Refused>(app.vault.encrypt(made), "a second Continuer sealed again")
        made.discard()
        assertFalse(made.made.key.isWiped, "a late discard wiped the key of an open container")
        assertEquals("Titre", app.repository.getNoteById(noteId).first()?.title)
        app.vault.lock(containerId)
        assertEquals("", app.row(noteId)?.title)
        app.unlock(containerId)
        assertEquals("texte", app.repository.getNoteById(noteId).first()?.content)
    }

    // Two keys made for one container: the second is refused once the first has sealed it, and
    // wiped. A key made for a container never seals another one
    @Test
    fun aKeyForAContainerEncryptedMeanwhileOrForAnotherOneIsRefusedAndWiped() = runBlocking<Unit> {
        val containerId = app.container()
        val noteId = app.note(NotePlace.Container(containerId), "Titre", "texte")
        val first = prepared(containerId)
        val second = prepared(containerId)
        assertIs<Encryption.Encrypted>(app.vault.encrypt(first))
        assertIs<Encryption.Refused>(app.vault.encrypt(second))
        assertTrue(second.made.key.isWiped)
        app.vault.lock(containerId)
        app.unlock(containerId)
        assertEquals("Titre", app.repository.getNoteById(noteId).first()?.title, "the first key's file was replaced")

        val otherId = app.container("Autre")
        val otherNote = app.note(NotePlace.Container(otherId), "Une autre", "son texte")
        val thirdId = app.container("Troisième")
        val forOther = prepared(otherId)
        val crossed = PreparedEncryption(thirdId, forOther.made)
        assertIs<Encryption.Refused>(app.vault.encrypt(crossed))
        assertTrue(forOther.made.key.isWiped)
        assertFalse(container(thirdId).isEncrypted)
        assertFalse(container(otherId).isEncrypted)
        assertEquals("Une autre", app.row(otherNote)?.title)
    }

    // ---- THE FILES' JOB, STOPPED AND STARTED AGAIN ----

    // « Arrêter » while the second of three files is being written, then « Reprendre » at once: the
    // count left is kept for the menu, the job that follows waits for the write in hand instead of
    // writing the same file beside it, and each file is sealed once, whole, its plain copy gone
    @Test
    fun arreterKeepsTheCountAndReprendreSealsEachFileOnce() = runBlocking<Unit> {
        val containerId = app.container()
        val contents = listOf("a", "b", "c").associateWith { name -> ByteArray(300_000) { (it + name[0].code).toByte() } }
        val stored = contents.map { (name, bytes) -> attachment("$name.png", bytes) }
        app.note(NotePlace.Container(containerId), "Photos", stored.joinToString("\n") { "![photo]($it)" } + "\n")
        val gate = WatchedDisk.Gate(at = 2)
        disk.gate = gate
        app.encrypt(containerId)
        val uuid = container(containerId).uuid
        assertTrue(gate.reached.await(10, TimeUnit.SECONDS), "the job never reached its second file")
        waitUntil("the first file is counted") { app.vault.state.value.filesLeft[uuid] == 2 }

        app.vault.stopFiles(uuid)
        assertEquals(2, app.vault.state.value.filesPaused[uuid], "the menu's « Reprendre le chiffrement (2 fichiers) »")
        assertNull(app.vault.state.value.filesLeft[uuid])
        app.vault.resumeFiles(containerId)
        assertNull(app.vault.state.value.filesPaused[uuid], "Reprendre is offered while the job runs")
        // Long enough for a second job to open the file the first one is still writing
        delay(400)
        gate.open.countDown()
        app.vault.filesDone(uuid)

        assertEquals(1, disk.mostWritersOfOneFile.get(), "two jobs wrote the same sealed file at once")
        assertEquals(listOf(1, 1, 1), disk.written.values.map { it.get() }, "a file was sealed twice: ${disk.written}")
        for ((index, name) in stored.withIndex()) {
            assertFalse(File(app.folder, name).exists(), "the plain copy of $name stayed")
            val opened = app.vault.openPicture(app.files.shownPath(uuid, name))
            assertContentEquals(contents.values.elementAt(index), opened, "$name does not open whole")
        }
        assertTrue(app.folder.walkTopDown().none { it.name.endsWith(".part") })
        assertEquals(VaultState(open = setOf(uuid)), app.vault.state.value)
    }

    // A disk that refuses a sealed file: the job ends, the plain copies still serve, and the count
    // goes to « Reprendre », which seals them once the disk takes them
    @Test
    fun aFilesJobThatFailsLeavesItsCountForReprendre() = runBlocking<Unit> {
        val containerId = app.container()
        val bytes = ByteArray(50_000) { it.toByte() }
        val stored = listOf(attachment("a.png", bytes), attachment("b.png", bytes))
        app.note(NotePlace.Container(containerId), "Photos", stored.joinToString("\n") { "![photo]($it)" } + "\n")
        disk.isFull = true
        app.encrypt(containerId)
        val uuid = container(containerId).uuid
        app.vault.filesDone(uuid)
        assertEquals(2, app.vault.state.value.filesPaused[uuid])
        assertNull(app.vault.state.value.filesLeft[uuid], "a progress would stay at 0 / 2 for good")
        assertTrue(stored.all { File(app.folder, it).exists() })

        disk.isFull = false
        app.vault.resumeFiles(containerId)
        app.vault.filesDone(uuid)
        assertTrue(stored.none { File(app.folder, it).exists() })
        assertContentEquals(bytes, app.vault.openPicture(app.files.shownPath(uuid, stored[1])))
        assertEquals(VaultState(open = setOf(uuid)), app.vault.state.value)
    }

    // ---- THE DIALOGS' STATE ----

    @Suppress("UNCHECKED_CAST")
    private fun keyKeptBy(dialogs: ContainerDialogs): PreparedEncryption? =
        (ContainerDialogs::class.java.getDeclaredField("prepared").apply { isAccessible = true }.get(dialogs) as MutableStateFlow<PreparedEncryption?>).value

    private fun stepOf(dialogs: ContainerDialogs): EncryptStep? = (dialogs.dialog.value as? ContainerDialog.Encrypt)?.step

    // The key made at step 1 lives in the dialogs' state until Continuer. Annuler (and Esc, a click
    // beside the dialog), the app lock taking the dialogs away and another dialog opened each wipe
    // it, and Continuer after that seals nothing
    @Test
    fun annulerTheAppLockAndAnotherDialogWipeTheKeyMadeAtStep1() = runBlocking<Unit> {
        val containerId = app.container()
        app.note(NotePlace.Container(containerId), "Titre", "texte")
        val container = container(containerId)
        val dialogs = ContainerDialogs(app.vault, app.scope)
        val ways = mapOf<String, () -> Unit>(
            "Annuler" to { dialogs.dismiss() },
            "the app lock" to { dialogs.leave() },
            "another dialog" to { dialogs.changePassword(container) },
            "Chiffrer asked again" to { dialogs.encrypt(container) },
        )
        for ((way, leave) in ways) {
            dialogs.encrypt(container)
            waitUntil("step 1") { stepOf(dialogs) == EncryptStep.Password }
            dialogs.prepare(container, PASSWORD.toCharArray(), deleteBackups = false)
            assertIs<EncryptStep.Key>(stepOf(dialogs))
            val made = checkNotNull(keyKeptBy(dialogs))
            assertFalse(made.made.key.isWiped)

            leave()
            assertTrue(made.made.key.isWiped, "$way left the key made at step 1 whole")
            assertNull(keyKeptBy(dialogs), "$way left the key in the dialogs' state")
            assertFalse(stepOf(dialogs) is EncryptStep.Key, "$way left the recovery key on the screen")
            dialogs.confirmEncryption(container)
            delay(50)
            assertFalse(container(containerId).isEncrypted, "sealed after $way")
            dialogs.close()
        }
    }

    // The dialog closed and opened again while its key is being made: the new dialog, at the same
    // step for the same container, has not asked for that key (made with a password it never saw).
    // It stays at its step, and the key is wiped
    @Test
    fun aKeyMadeForADialogClosedAndOpenedAgainMeanwhileIsNotShownThere() = runBlocking<Unit> {
        // A key that takes a while to make, as on a phone
        VaultFixture(iterations = 600_000).use { slow ->
            val containerId = slow.container()
            val container = checkNotNull(slow.database.sealedDao().container(containerId))
            val dialogs = ContainerDialogs(slow.vault, slow.scope)
            dialogs.encrypt(container)
            waitUntil("step 1") { stepOf(dialogs) == EncryptStep.Password }
            val making = async(start = CoroutineStart.UNDISPATCHED) { dialogs.prepare(container, PASSWORD.toCharArray(), deleteBackups = false) }
            assertEquals(EncryptStep.Password, stepOf(dialogs), "the key was made before the test closed the dialog")
            dialogs.dismiss()
            dialogs.show(ContainerDialog.Encrypt(container, EncryptStep.Password))
            making.await()
            assertEquals(EncryptStep.Password, stepOf(dialogs), "the new dialog was taken to a key it did not ask for")
            assertNull(keyKeptBy(dialogs))
        }
    }

    // Copier: two minutes later the clipboard is emptied if it still holds the key, and left alone
    // when something else was copied since
    @Test
    fun theClipboardIsEmptiedOfTheKeyAfterItsTimeAndOfNothingElse() = runBlocking<Unit> {
        val dialogs = ContainerDialogs(app.vault, app.scope, clipboard = app.clipboard, clipboardMillis = 200)
        val key = "AAAAA-BBBBB-CCCCC-DDDDD-EEEEE-FFFFF-GGGGG-HHHHH"
        val expected = "AAAAA-BBBBB-CCCCC-DDDDD\nEEEEE-FFFFF-GGGGG-HHHHH"
        dialogs.copyRecoveryKey(key)
        assertEquals(expected, app.clipboard.copied)
        waitUntil("the clipboard is emptied of the key") { app.clipboard.copied == null }

        dialogs.copyRecoveryKey(key)
        app.clipboard.copied = "autre chose"
        delay(600)
        assertEquals("autre chose", app.clipboard.copied, "what was copied since was taken away")
    }
}
