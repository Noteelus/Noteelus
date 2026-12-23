package com.melanoxy.noteelus.data.notes.vault

import com.melanoxy.noteelus.core.crypto.AesGcm
import com.melanoxy.noteelus.core.crypto.CipherSuite
import com.melanoxy.noteelus.core.crypto.ContainerCipher
import com.melanoxy.noteelus.core.crypto.platformCipherSuite
import com.melanoxy.noteelus.core.database.model.NotePlace
import com.melanoxy.noteelus.testing.data.PASSWORD
import com.melanoxy.noteelus.testing.data.VAULT_TEST_ITERATIONS
import com.melanoxy.noteelus.testing.data.VaultFixture
import kotlinx.coroutines.runBlocking
import java.util.concurrent.atomic.AtomicInteger
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

// The texts the vault keeps opened for the search: only a changed note is opened again, and nothing
// is served once the container is locked
class SearchBodiesCacheTest {

    private val app = VaultFixture()
    private val opens = AtomicInteger()
    private val suite = checkNotNull(platformCipherSuite())
    private val counting = object : AesGcm by suite.aesGcm {
        override fun open(
            key: ByteArray, nonce: ByteArray, associatedData: ByteArray,
            input: ByteArray, inputOffset: Int, inputLength: Int, output: ByteArray, outputOffset: Int,
        ): Boolean {
            opens.incrementAndGet()
            return suite.aesGcm.open(key, nonce, associatedData, input, inputOffset, inputLength, output, outputOffset)
        }
    }
    private val vault = ContainerVault(
        ContainerCipher(CipherSuite(suite.random, counting, suite.sha256, suite.normalizer, suite.suspendPbkdf2), VAULT_TEST_ITERATIONS),
        app.database, app.scope, app.files,
    )

    @AfterTest
    fun close() = app.close()

    private suspend fun opensOf(read: suspend () -> Unit): Int {
        val before = opens.get()
        read()
        return opens.get() - before
    }

    @Test
    fun onlyAChangedNoteIsOpenedAgainAndNothingOutlivesTheLock() = runBlocking<Unit> {
        val containerId = app.container()
        val notes = (1..5).map { app.note(NotePlace.Container(containerId), "Note $it", "texte $it") }
        assertTrue(vault.encrypt(containerId, PASSWORD.toCharArray()) is Encryption.Encrypted)
        val uuid = vault.encryptedContainers().single().uuid
        vault.filesDone(uuid) // its files' job opens the notes too
        val texts = notes.mapIndexed { index, id -> id to "texte ${index + 1}" }.toMap()

        assertEquals(10, opensOf { assertEquals(texts, vault.openNonKeychainBodiesForSearch()) }, "a head and a body each")
        assertEquals(0, opensOf { assertEquals(texts, vault.openNonKeychainBodiesForSearch()) })

        vault.writeText(notes[2], "changé", nowMillis = 5)
        val changed = texts + (notes[2] to "changé")
        assertEquals(2, opensOf { assertEquals(changed, vault.openNonKeychainBodiesForSearch()) })

        // A row whose bytes no longer open is left out, not served from before
        val damaged = checkNotNull(app.row(notes[0]))
        val good = checkNotNull(damaged.sealedBody)
        app.database.sealedDao().writeSealedText(notes[0], checkNotNull(damaged.sealedHead), good.copyOf().also { it[it.size - 1] = (it.last() + 1).toByte() })
        assertEquals(changed - notes[0], vault.openNonKeychainBodiesForSearch())
        app.database.sealedDao().writeSealedText(notes[0], checkNotNull(damaged.sealedHead), good)
        assertEquals(changed, vault.openNonKeychainBodiesForSearch())

        assertTrue(vault.lock(containerId))
        assertEquals(emptyMap(), vault.openNonKeychainBodiesForSearch())

        assertEquals(VaultAnswer.Done, vault.unlock(containerId, PASSWORD.toCharArray()))
        vault.filesDone(uuid)
        assertEquals(10, opensOf { assertEquals(changed, vault.openNonKeychainBodiesForSearch()) }, "all opened anew after a lock")
    }
}
