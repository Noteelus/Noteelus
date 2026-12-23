package com.melanoxy.noteelus.data.cipher

import com.melanoxy.noteelus.core.crypto.AesGcm
import com.melanoxy.noteelus.core.crypto.CipherSuite
import com.melanoxy.noteelus.core.crypto.ContainerCipher
import com.melanoxy.noteelus.core.crypto.ContainerKey
import com.melanoxy.noteelus.core.crypto.FILE_LABEL
import com.melanoxy.noteelus.core.crypto.Hmac
import com.melanoxy.noteelus.core.crypto.KeyFileOpening
import com.melanoxy.noteelus.core.crypto.PieceKind
import com.melanoxy.noteelus.core.crypto.PieceOpening
import com.melanoxy.noteelus.core.crypto.Sha256
import com.melanoxy.noteelus.core.crypto.hkdfSha256
import com.melanoxy.noteelus.core.crypto.sameBytes
import com.melanoxy.noteelus.testing.fixtures.RepoPaths
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertTrue

// A sealed head or body opens only where it was sealed, whole, in the format this app knows
class SealedPieceTest {

    private val key = containerKey()
    private val text = "Titre : été comme hiver".encodeToByteArray()

    private fun opened(result: PieceOpening): ByteArray = assertIs<PieceOpening.Opened>(result).bytes

    @Test
    fun aPieceOpensWhereItWasSealed() {
        for (kind in PieceKind.entries) {
            val sealed = cipher.seal(key, kind, NOTE, text)
            assertContentEquals(text, opened(cipher.open(key, kind, NOTE, sealed)))
        }
        assertContentEquals(ByteArray(0), opened(cipher.open(key, PieceKind.NoteBody, NOTE, cipher.seal(key, PieceKind.NoteBody, NOTE, ByteArray(0)))))
    }

    @Test
    fun theBytesAreTheFormatByteTheNonceAndWhatGcmGives() {
        val nonce = hex("cafebabefacedbaddecaf888")
        val pinned = ContainerCipher(pinnedSuite(nonce))
        val sealed = pinned.seal(key, PieceKind.NoteHead, NOTE, text)
        assertEquals(1, sealed[0].toInt())
        assertContentEquals(nonce, sealed.copyOfRange(1, 13))
        assertEquals(1 + 12 + text.size + 16, sealed.size)
        // What GCM gives under the piece's own key, the nonce, and the associated data of section 2
        // written out; the piece's key is HKDF of the container key, no salt, that data as info
        val expected = ByteArray(text.size + 16)
        val associatedData = "noteelus/1/$CONTAINER/note-head/$NOTE".encodeToByteArray()
        val pieceKey = hkdfSha256(platform.sha256, key.bytes(), ByteArray(0), associatedData, 32)
        platform.aesGcm.seal(pieceKey, nonce, associatedData, text, 0, text.size, expected, 0)
        assertContentEquals(expected, sealed.copyOfRange(13, sealed.size))
    }

    // The container key is only ever HKDF's input: it never reaches AES, and every key that does is
    // wiped once used
    @Test
    fun theContainerKeyIsNeverAnAesKeyAndDerivedKeysAreWiped() {
        val spy = SpySuite()
        val spied = ContainerCipher(spy.suite, TEST_ITERATIONS)
        val sealed = spied.seal(key, PieceKind.NoteHead, NOTE, text)
        assertIs<PieceOpening.Opened>(spied.open(key, PieceKind.NoteHead, NOTE, sealed))
        assertEquals(PieceOpening.Damaged, spied.open(key, PieceKind.NoteBody, NOTE, sealed))
        val file = java.io.ByteArrayOutputStream().also { spied.sealFile(key, NOTE, java.io.ByteArrayInputStream(ByteArray(70_000))::read, it::write) }.toByteArray()
        assertIs<PieceOpening.Opened>(spied.openFileInMemory(key, NOTE, java.io.ByteArrayInputStream(file)::read))
        assertEquals(PieceOpening.Damaged, spied.openFileInMemory(key, NOTE, java.io.ByteArrayInputStream(file.copyOf(file.size - 1))::read))
        assertEquals(3 + 2 + 2 + 2, spy.aesKeys.size)
        val containerKey = key.bytes()
        for ((used, held) in spy.aesKeys) {
            assertTrue(!held.contentEquals(containerKey), "the container key itself was given to AES")
            assertContentEquals(ByteArray(32), used, "a derived key was left in memory")
        }
        // A head's key, a body's, a file's: all different
        assertEquals(3, spy.aesKeys.map { it.second.toHex() }.toSet().size)
        // HKDF's pseudorandom key, the only HMAC key that is a secret here, is wiped as well
        for ((used, held) in spy.hmacKeys) {
            if (!held.contentEquals(ByteArray(32)) && held.size == 32) assertContentEquals(ByteArray(32), used, "HKDF's key was left in memory")
        }
    }

    // A file is not a piece: nothing sealed as a piece can ever share a file's label, and with it
    // the info of a file key's derivation
    @Test
    fun noPieceKindIsAFile() {
        assertEquals(listOf("note-head", "note-body", "folder-head", "file-poster", "semantic-index"), PieceKind.entries.map { it.label })
        assertEquals("file", FILE_LABEL)
        assertTrue(PieceKind.entries.none { it.label == FILE_LABEL })
    }

    @Test
    fun twoSealsOfTheSameTextDiffer() {
        val first = cipher.seal(key, PieceKind.NoteBody, NOTE, text)
        val second = cipher.seal(key, PieceKind.NoteBody, NOTE, text)
        assertTrue(!first.contentEquals(second))
        assertTrue(!first.copyOfRange(1, 13).contentEquals(second.copyOfRange(1, 13)), "the same nonce twice")
        // Not only the nonce: no run of 8 bytes of the first ciphertext is in the second
        val secondHex = second.copyOfRange(13, second.size).toHex()
        for (start in 13..first.size - 8) assertTrue(first.copyOfRange(start, start + 8).toHex() !in secondHex, "bytes $start repeat")
        assertContentEquals(opened(cipher.open(key, PieceKind.NoteBody, NOTE, first)), opened(cipher.open(key, PieceKind.NoteBody, NOTE, second)))
    }

    @Test
    fun everyWriteHasAFreshNonce() {
        val nonces = (1..10_000).map { cipher.seal(key, PieceKind.NoteBody, NOTE, text).copyOfRange(1, 13).toHex() }.toSet()
        assertEquals(10_000, nonces.size)
        // And none is a counter or a clock: the bits of 10 000 nonces are half ones, each of the 96
        // set between 45 % and 55 % of the time
        val ones = IntArray(96)
        for (nonce in nonces) hex(nonce).forEachIndexed { i, byte -> for (bit in 0 until 8) if ((byte.toInt() shr bit) and 1 == 1) ones[i * 8 + bit]++ }
        assertTrue(ones.all { it in 4_500..5_500 }, "nonce bits set ${ones.min()} to ${ones.max()} times of 10 000")
    }

    // The source of every nonce, salt and key is the system's SecureRandom, not a seeded generator
    @Test
    fun theRandomSourceIsTheSystemsSecureOne() {
        val first = platform.random.nextBytes(32)
        val second = platform.random.nextBytes(32)
        assertEquals(32, first.size)
        assertTrue(!first.contentEquals(second) && !first.contentEquals(ByteArray(32)))
        val source = RepoPaths.source("LockHash.desktop.kt").readText()
        assertTrue("private val random = SecureRandom()" in source && "ByteArray(count).also(random::nextBytes)" in source)
        val android = RepoPaths.source("LockHash.android.kt").readText()
        assertTrue("private val random = SecureRandom()" in android && "ByteArray(count).also(random::nextBytes)" in android)
        // And the Android file of the primitives is the desktop's, comments apart: what is proved here
        // is what runs there
        fun code(path: String) = java.io.File(path).readLines().filterNot { it.trimStart().startsWith("//") }
        assertEquals(
            code("src/desktopMain/kotlin/com/melanoxy/noteelus/data/cipher/Primitives.desktop.kt"),
            code("src/androidMain/kotlin/com/melanoxy/noteelus/data/cipher/Primitives.android.kt"),
        )
    }

    @Test
    fun aPieceMovedToAnotherItemKindOrContainerIsRefused() {
        val sealed = cipher.seal(key, PieceKind.NoteHead, NOTE, text)
        assertEquals(PieceOpening.Damaged, cipher.open(key, PieceKind.NoteHead, OTHER_NOTE, sealed), "another note")
        assertEquals(PieceOpening.Damaged, cipher.open(key, PieceKind.NoteBody, NOTE, sealed), "a head in a body's place")
        assertEquals(PieceOpening.Damaged, cipher.open(key, PieceKind.FolderHead, NOTE, sealed), "a note's head as a folder's")
        // Another container: another key, and another container uuid in the associated data
        assertEquals(PieceOpening.Damaged, cipher.open(containerKey(OTHER_CONTAINER), PieceKind.NoteHead, NOTE, sealed), "another container")
        // The same key bytes under another container's uuid: the associated data alone refuses it
        val sameBytes = ContainerKey(OTHER_CONTAINER, key.bytes())
        assertEquals(PieceOpening.Damaged, cipher.open(sameBytes, PieceKind.NoteHead, NOTE, sealed), "another container, the same key")
    }

    @Test
    fun aUuidIsReadInItsOneWritten() {
        val sealed = cipher.seal(key, PieceKind.NoteHead, NOTE.uppercase(), text)
        assertContentEquals(text, opened(cipher.open(key, PieceKind.NoteHead, NOTE, sealed)))
        // A text that is not a uuid, a « / » in it above all, never reaches the associated data
        val refused = assertFailsWith<IllegalArgumentException> { cipher.seal(key, PieceKind.NoteHead, "$NOTE/x", text) }
        assertEquals("not a uuid", refused.message)
    }

    @Test
    fun aChangedOrCutPieceIsRefused() {
        val sealed = cipher.seal(key, PieceKind.NoteBody, NOTE, text)
        for (size in sealed.indices) assertEquals(PieceOpening.Damaged, cipher.open(key, PieceKind.NoteBody, NOTE, sealed.copyOf(size)), "cut to $size bytes")
        assertEquals(PieceOpening.Damaged, cipher.open(key, PieceKind.NoteBody, NOTE, sealed + byteArrayOf(0)), "one byte added")
        for (i in sealed.indices.drop(1)) {
            val changed = sealed.copyOf().also { it[i] = (it[i] + 1).toByte() }
            assertEquals(PieceOpening.Damaged, cipher.open(key, PieceKind.NoteBody, NOTE, changed), "byte $i changed")
        }
    }

    @Test
    fun aPieceOfAnotherFormatIsNeverReadAsThisOne() {
        val sealed = cipher.seal(key, PieceKind.NoteBody, NOTE, text)
        for (format in listOf(2, 7, 0x80, 0xFF)) {
            assertEquals(PieceOpening.NewerFormat, cipher.open(key, PieceKind.NoteBody, NOTE, sealed.copyOf().also { it[0] = format.toByte() }), "format $format")
        }
        assertEquals(PieceOpening.Damaged, cipher.open(key, PieceKind.NoteBody, NOTE, sealed.copyOf().also { it[0] = 0 }), "format 0")
        // A short piece of a newer format is still newer, not damaged
        assertEquals(PieceOpening.NewerFormat, cipher.open(key, PieceKind.NoteBody, NOTE, byteArrayOf(2)))
    }

    // Random pieces, each with one bit flipped at a random place: every one is refused
    @Test
    fun oneFlippedBitAnywhereIsRefused() {
        val random = Random(20261112)
        repeat(3_000) { round ->
            val plain = random.nextBytes(random.nextInt(0, 2_000))
            val kind = PieceKind.entries.random(random)
            val sealed = cipher.seal(key, kind, NOTE, plain)
            val bit = random.nextInt(sealed.size * 8)
            sealed[bit / 8] = (sealed[bit / 8].toInt() xor (1 shl (bit % 8))).toByte()
            val result = cipher.open(key, kind, NOTE, sealed)
            assertTrue(result == PieceOpening.Damaged || result == PieceOpening.NewerFormat, "round $round, bit $bit: $result")
        }
    }

    // And every bit of one small piece
    @Test
    fun everyFlippedBitOfAPieceIsRefused() {
        val sealed = cipher.seal(key, PieceKind.FolderHead, NOTE, "Dossier".encodeToByteArray())
        for (bit in 0 until sealed.size * 8) {
            val changed = sealed.copyOf().also { it[bit / 8] = (it[bit / 8].toInt() xor (1 shl (bit % 8))).toByte() }
            val result = cipher.open(key, PieceKind.FolderHead, NOTE, changed)
            assertTrue(result == PieceOpening.Damaged || result == PieceOpening.NewerFormat, "bit $bit: $result")
        }
    }

    @Test
    fun aWipedKeyNeitherSealsNorOpens() {
        val wiped = containerKey()
        val sealed = cipher.seal(wiped, PieceKind.NoteBody, NOTE, text)
        wiped.wipe()
        assertTrue(wiped.isWiped)
        assertEquals("the container key was wiped", assertFailsWith<IllegalStateException> { cipher.seal(wiped, PieceKind.NoteBody, NOTE, text) }.message)
        assertFailsWith<IllegalStateException> { cipher.open(wiped, PieceKind.NoteBody, NOTE, sealed) }
        assertFailsWith<IllegalStateException> { wiped.isSameKeyAs(key) }
        // The bytes themselves are gone, not only refused
        val bytes = ByteArray(32) { (it + 1).toByte() }
        ContainerKey(CONTAINER, bytes).wipe()
        assertContentEquals(ByteArray(32), bytes)
    }

    @Test
    fun twoOpeningsOfOneKeyFileAreTheSameKey() {
        val made = cipher.newKey(CONTAINER, "mot de passe".toCharArray(), 0)
        val again = assertIs<KeyFileOpening.Opened>(cipher.openKeyFile(made.keyFile, CONTAINER, "mot de passe".toCharArray())).key
        assertTrue(made.key.isSameKeyAs(again) && again.isSameKeyAs(made.key))
        assertTrue(!made.key.isSameKeyAs(key), "another key of the same container")
        for (bit in listOf(0, 7, 100, 255)) {
            val other = ContainerKey(CONTAINER, made.key.bytes().also { it[bit / 8] = (it[bit / 8].toInt() xor (1 shl (bit % 8))).toByte() })
            assertTrue(!made.key.isSameKeyAs(other), "bit $bit")
        }
        assertTrue(!made.key.isSameKeyAs(ContainerKey(OTHER_CONTAINER, made.key.bytes())), "the same bytes for another container")
        assertFailsWith<IllegalArgumentException> { ContainerKey(CONTAINER, ByteArray(16)) }
    }

    // The lock wiping a key while a seal runs on another thread, played in order: the key is zeroed
    // in the middle of the primitive. Nothing comes out sealed under zeros, and an open throws rather
    // than calling a whole piece damaged
    @Test
    fun aKeyWipedWhileInUseGivesNothing() {
        fun wipingCipher(victim: ContainerKey) = ContainerCipher(
            CipherSuite(
                random = platform.random,
                aesGcm = object : AesGcm {
                    override fun seal(key: ByteArray, nonce: ByteArray, associatedData: ByteArray, input: ByteArray, inputOffset: Int, inputLength: Int, output: ByteArray, outputOffset: Int) {
                        victim.wipe()
                        platform.aesGcm.seal(key, nonce, associatedData, input, inputOffset, inputLength, output, outputOffset)
                    }

                    override fun open(key: ByteArray, nonce: ByteArray, associatedData: ByteArray, input: ByteArray, inputOffset: Int, inputLength: Int, output: ByteArray, outputOffset: Int): Boolean {
                        victim.wipe()
                        return platform.aesGcm.open(key, nonce, associatedData, input, inputOffset, inputLength, output, outputOffset)
                    }
                },
                sha256 = object : Sha256 {
                    override fun digest(data: ByteArray) = platform.sha256.digest(data)

                    override fun hmac(key: ByteArray): Hmac {
                        victim.wipe()
                        return platform.sha256.hmac(key)
                    }
                },
                normalizer = platform.normalizer,
            ),
        )

        val sealing = containerKey()
        assertFailsWith<IllegalStateException> { wipingCipher(sealing).seal(sealing, PieceKind.NoteBody, NOTE, text) }

        val opening = containerKey()
        val sealed = cipher.seal(opening, PieceKind.NoteBody, NOTE, text)
        assertFailsWith<IllegalStateException> { wipingCipher(opening).open(opening, PieceKind.NoteBody, NOTE, sealed) }

        // A file's key is derived before any byte is written: none is
        val filing = containerKey()
        val written = java.io.ByteArrayOutputStream()
        assertFailsWith<IllegalStateException> { wipingCipher(filing).sealFile(filing, NOTE, java.io.ByteArrayInputStream(text)::read, written::write) }
        assertEquals(0, written.size())
    }

    @Test
    fun nothingPrintsAKeyOrAText() {
        val opened = cipher.open(key, PieceKind.NoteBody, NOTE, cipher.seal(key, PieceKind.NoteBody, NOTE, text))
        assertEquals("Opened(${text.size} bytes)", opened.toString())
        assertEquals("ContainerKey($CONTAINER)", key.toString())
        assertEquals("ContainerCipher", cipher.toString())
    }
}
