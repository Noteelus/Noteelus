package com.melanoxy.noteelus.data.cipher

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
        // What GCM gives under the key, the nonce, and the associated data of section 2 written out
        val expected = ByteArray(text.size + 16)
        val associatedData = "noteelus/1/$CONTAINER/note-head/$NOTE".encodeToByteArray()
        platform.aesGcm.seal(key.bytes(), nonce, associatedData, text, 0, text.size, expected, 0)
        assertContentEquals(expected, sealed.copyOfRange(13, sealed.size))
    }

    @Test
    fun everyWriteHasAFreshNonce() {
        val nonces = (1..200).map { cipher.seal(key, PieceKind.NoteBody, NOTE, text).copyOfRange(1, 13).toHex() }.toSet()
        assertEquals(200, nonces.size)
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
        val sameBytes = ContainerKey(OTHER_CONTAINER, key.bytes().copyOf())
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
