package com.melanoxy.noteelus.core.crypto

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

// The whole construction against a second implementation, tools/cipher/second-implementation.py:
// Python's hashlib and an AES-GCM written there from the standards, which shares nothing with this
// code nor with Java. With the random draws pinned, the app writes the very bytes it printed; and
// what it printed opens here. This is what freezes format 1: a change that moves one of these bytes
// is a change of format
class SecondImplementationTest {

    private val keyBytes = ByteArray(32) { (it + 1).toByte() }
    private val key = ContainerKey(CONTAINER, keyBytes.copyOf())
    private val recovery = ByteArray(20) { (0x40 + it).toByte() }

    // Typed composed here; the script typed it decomposed
    private val password = "mot de passe à l’été 🔑".toCharArray()

    private val keyFile = "{\"noteelus\":\"container-key\",\"v\":1,\"container\":\"0b7c9e2a-5d41-4f3e-9a6b-1c2d3e4f5a6b\"," +
        "\"kdf\":{\"name\":\"pbkdf2-sha256\",\"iterations\":1000,\"salt\":\"CQkJCQkJCQkJCQkJCQkJCQ==\"}," +
        "\"password\":\"AQMDAwMDAwMDAwMDA5zpaIAnMTJBLU2UCkduys3+a3WAA1Pjzf8VwOCXTBfmJ8jNiSquAt/ATnV471AWXg==\"," +
        "\"recovery\":\"AQcHBwcHBwcHBwcHB51+Xaj1CgLDQe2TM/Bwn/0ualITUtxOA8HvNTdZ6TWTiy5h5rlGLIMlyvPt290irw==\"," +
        "\"changed\":1700000000000,\"mac\":\"TwaZjKa0+ZXnkYkemfxIRm/3EqrnMuZ3XTokQXrUwts=\",\"check\":\"clNxJC1DhKM2mMdCRScko6b5pgXmgBboH7Yq8QBXxAE=\"}"
    private val recoveryShown = "810MD-4GT4S-8N342-EJ29S-995MQ-RKAEV-9X85A-2MJKW"

    @Test
    fun theKeyFileIsTheOneTheSecondImplementationWrites() {
        // The draws in the order the app makes them: the key, the recovery key, its wrap's nonce,
        // the password's salt, its wrap's nonce
        val pinned = ContainerCipher(pinnedSuite(keyBytes.copyOf(), recovery.copyOf(), ByteArray(12) { 7 }, ByteArray(16) { 9 }, ByteArray(12) { 3 }), TEST_ITERATIONS)
        val made = pinned.newKey(CONTAINER, password, 1_700_000_000_000)
        assertEquals(keyFile, made.keyFile)
        assertEquals(recoveryShown, String(made.recoveryKey.formatted()))
        assertTrue(made.key.isSameKeyAs(key))
    }

    @Test
    fun itsKeyFileOpensHere() {
        assertTrue(assertIs<KeyFileOpening.Opened>(cipher.openKeyFile(keyFile, CONTAINER, password)).key.isSameKeyAs(key))
        val typed = assertIs<RecoveryKeyReading.Read>(RecoveryKey.read(recoveryShown.toCharArray())).key
        assertTrue(assertIs<KeyFileOpening.Opened>(cipher.openKeyFile(keyFile, CONTAINER, typed)).key.isSameKeyAs(key))
        assertEquals(KeyFileOpening.Wrong, cipher.openKeyFile(keyFile, CONTAINER, "mot de passe à l'été 🔑".toCharArray()), "another apostrophe")
    }

    private val head = "{\"title\":\"Été comme hiver\"}".encodeToByteArray()
    private val pieces = listOf(
        Triple(PieceKind.NoteHead, "cafebabefacedbaddecaf888", head) to
            "01cafebabefacedbaddecaf8881ffb0f6685b16c86beb2cab834ed6ec21508a76b2c02a5cab4071cafd25f2e1e4f24e02695afb830705d71d91f",
        Triple(PieceKind.NoteBody, "000102030405060708090a0b", ByteArray(0)) to "01000102030405060708090a0bd50d18618867d6d49564b1ed368c4a1a",
        Triple(PieceKind.FolderHead, "0b0a09080706050403020100", "Dossier".encodeToByteArray()) to
            "010b0a090807060504030201000c2bc0bcb7bf37e51af6eab431bb239bd6520364a78f91",
    )

    @Test
    fun thePiecesAreTheOnesTheSecondImplementationSeals() {
        for ((piece, sealed) in pieces) {
            val (kind, nonce, plain) = piece
            assertEquals(sealed, ContainerCipher(pinnedSuite(hex(nonce))).seal(key, kind, NOTE, plain).toHex(), kind.name)
            assertContentEquals(plain, assertIs<PieceOpening.Opened>(cipher.open(key, kind, NOTE, hex(sealed)), kind.name).bytes)
            for (other in PieceKind.entries - kind) assertEquals(PieceOpening.Damaged, cipher.open(key, other, NOTE, hex(sealed)), "${kind.name} as ${other.name}")
        }
    }

    private val salt = ByteArray(16) { it.toByte() }
    private val prefix = ByteArray(7) { (0xA0 + it).toByte() }
    private val plain = ByteArray(2 * CHUNK_BYTES + 100) { (it * 31 + 7).toByte() }

    private fun sealed(plain: ByteArray): ByteArray =
        ByteArrayOutputStream().also { ContainerCipher(pinnedSuite(salt, prefix)).sealFile(key, NOTE, ByteArrayInputStream(plain)::read, it::write) }.toByteArray()

    @Test
    fun theFilesAreTheOnesTheSecondImplementationSeals() {
        val empty = "4e45463101000102030405060708090a0b0c0d0e0fa0a1a2a3a4a5a660679392fd165ea303f80c97897c1d72"
        assertEquals(empty, sealed(ByteArray(0)).toHex())
        assertContentEquals(ByteArray(0), assertIs<PieceOpening.Opened>(cipher.openFileInMemory(key, NOTE, ByteArrayInputStream(hex(empty))::read)).bytes)

        // Three chunks, the last of 100 bytes: its size, its SHA-256, its first and last bytes
        val three = sealed(plain)
        assertEquals(131_248, three.size)
        assertEquals("e6661dab6189887da4bf2c012c31fd890106e24a6fcddcb9faa7211859c079c2", platform.sha256.digest(three).toHex())
        assertEquals("4e45463101000102030405060708090a0b0c0d0e0fa0a1a2a3a4a5a69e86ec1d30c46c1cf2fc7cd1d7014c07", three.copyOf(44).toHex())
        assertEquals("3f7450ddae006d07fa356459759f6ec4c8ad774aa647da2c", three.copyOfRange(three.size - 24, three.size).toHex())
        assertContentEquals(plain, assertIs<PieceOpening.Opened>(cipher.openFileInMemory(key, NOTE, ByteArrayInputStream(three)::read)).bytes)

        // Exactly one whole chunk: it is the last, no empty chunk follows
        val one = sealed(plain.copyOf(CHUNK_BYTES))
        assertEquals(65_580, one.size)
        assertEquals("ed5c27919e3a27f75bf847e991f256fadeec733bcfc82dc1cf460da1cbb5302c", platform.sha256.digest(one).toHex())
    }
}
