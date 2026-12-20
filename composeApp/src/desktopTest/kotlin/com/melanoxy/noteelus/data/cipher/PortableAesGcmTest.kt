package com.melanoxy.noteelus.data.cipher

import kotlinx.coroutines.test.runTest
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

class PortableAesGcmTest {

    private fun hex(s: String): ByteArray {
        val clean = s.replace(" ", "")
        return ByteArray(clean.length / 2) { i ->
            clean.substring(i * 2, i * 2 + 2).toInt(16).toByte()
        }
    }

    @Test
    fun nistSp80038dAes256GcmTestVectors() {
        // Test Case 13: K=0^256, IV=0^96, PT="", AAD=""
        val k13 = hex("0000000000000000000000000000000000000000000000000000000000000000")
        val iv13 = hex("000000000000000000000000")
        val tag13 = hex("530f8afbc74536b9a963b4f1c4cb738b")
        val out13 = ByteArray(16)
        PortableAesGcm.seal(k13, iv13, ByteArray(0), ByteArray(0), 0, 0, out13, 0)
        assertContentEquals(tag13, out13)
        assertTrue(PortableAesGcm.open(k13, iv13, ByteArray(0), out13, 0, out13.size, ByteArray(0), 0))

        // Test Case 14: K=0^256, IV=0^96, PT=0^128, AAD=""
        val pt14 = ByteArray(16)
        val ct14 = hex("cea7403d4d606b6e074ec5d3baf39d18")
        val tag14 = hex("d0d1c8a799996bf0265b98b5d48ab919")
        val out14 = ByteArray(32)
        PortableAesGcm.seal(k13, iv13, ByteArray(0), pt14, 0, pt14.size, out14, 0)
        assertContentEquals(ct14 + tag14, out14)
        val dec14 = ByteArray(16)
        assertTrue(PortableAesGcm.open(k13, iv13, ByteArray(0), out14, 0, out14.size, dec14, 0))
        assertContentEquals(pt14, dec14)

        // Test Case 15: K=feffe992..., IV=cafebabefacedbaddecaf888, 64-byte PT, empty AAD
        val k15 = hex("feffe9928665731c6d6a8f9467308308feffe9928665731c6d6a8f9467308308")
        val iv15 = hex("cafebabefacedbaddecaf888")
        val pt15 = hex(
            "d9313225f88406e5a55909c5aff5269a" +
                "86a7a9531534f7da2e4c303d8a318a72" +
                "1c3c0c95956809532fcf0e2449a6b525" +
                "b16aedf5aa0de657ba637b391aafd255"
        )
        val ct15 = hex(
            "522dc1f099567d07f47f37a32a84427d" +
                "643a8cdcbfe5c0c97598a2bd2555d1aa" +
                "8cb08e48590dbb3da7b08b1056828838" +
                "c5f61e6393ba7a0abcc9f662898015ad"
        )
        val tag15 = hex("b094dac5d93471bdec1a502270e3cc6c")
        val out15 = ByteArray(pt15.size + 16)
        PortableAesGcm.seal(k15, iv15, ByteArray(0), pt15, 0, pt15.size, out15, 0)
        assertContentEquals(ct15 + tag15, out15)
        val dec15 = ByteArray(pt15.size)
        assertTrue(PortableAesGcm.open(k15, iv15, ByteArray(0), out15, 0, out15.size, dec15, 0))
        assertContentEquals(pt15, dec15)

        // Test Case 16: same key/IV, 60-byte PT (non-multiple of 16), 20-byte AAD (non-multiple of 16)
        val pt16 = hex(
            "d9313225f88406e5a55909c5aff5269a" +
                "86a7a9531534f7da2e4c303d8a318a72" +
                "1c3c0c95956809532fcf0e2449a6b525" +
                "b16aedf5aa0de657ba637b39"
        )
        val aad16 = hex("feedfacedeadbeeffeedfacedeadbeefabaddad2")
        val ct16 = hex(
            "522dc1f099567d07f47f37a32a84427d" +
                "643a8cdcbfe5c0c97598a2bd2555d1aa" +
                "8cb08e48590dbb3da7b08b1056828838" +
                "c5f61e6393ba7a0abcc9f662"
        )
        val tag16 = hex("76fc6ece0f4e1768cddf8853bb2d551b")
        val out16 = ByteArray(pt16.size + 16)
        PortableAesGcm.seal(k15, iv15, aad16, pt16, 0, pt16.size, out16, 0)
        assertContentEquals(ct16 + tag16, out16)
        val dec16 = ByteArray(pt16.size)
        assertTrue(PortableAesGcm.open(k15, iv15, aad16, out16, 0, out16.size, dec16, 0))
        assertContentEquals(pt16, dec16)

        // Tamper detection (flip 1 bit in tag, ciphertext, or AAD)
        val badTag = out16.copyOf().also { it[it.lastIndex] = (it[it.lastIndex].toInt() xor 1).toByte() }
        assertFalse(PortableAesGcm.open(k15, iv15, aad16, badTag, 0, badTag.size, dec16, 0))
        val badAad = aad16.copyOf().also { it[0] = (it[0].toInt() xor 1).toByte() }
        assertFalse(PortableAesGcm.open(k15, iv15, badAad, out16, 0, out16.size, dec16, 0))
    }

    @Test
    fun interoperatesBitForBitWithJvmContainerCipherAndSuspendKeyFile() = runTest {
        val jvmSuite = checkNotNull(platformCipherSuite())
        val portableSuite = CipherSuite(
            random = jvmSuite.random,
            aesGcm = PortableAesGcm,
            sha256 = jvmSuite.sha256,
            normalizer = jvmSuite.normalizer,
            suspendPbkdf2 = { pwd, salt, iters, len -> pbkdf2HmacSha256(jvmSuite.sha256, pwd, salt, iters, len) },
        )
        val jvmCipher = ContainerCipher(jvmSuite, iterations = 1_000, leastIterations = 1_000)
        val webCipher = ContainerCipher(portableSuite, iterations = 1_000, leastIterations = 1_000)
        val containerUuid = "11111111-2222-3333-4444-555555555555"
        val noteUuid = "aaaaaaaa-bbbb-cccc-dddd-eeeeeeeeeeee"

        // 1. Created on Desktop JVM, unlocked & decrypted on Web (PortableAesGcm + suspendPbkdf2)
        val desktopNew = jvmCipher.newKey(containerUuid, "mot-de-passe-été".toCharArray(), 1_700_000_000_000L)
        val webOpened = webCipher.openKeyFileSuspend(desktopNew.keyFile, containerUuid, "mot-de-passe-e\u0301te\u0301".toCharArray())
        val webKey = assertIs<KeyFileOpening.Opened>(webOpened).key
        assertTrue(webKey.isSameKeyAs(desktopNew.key))

        val payload = Random(42).nextBytes(150_000)
        val sealedByDesktop = jvmCipher.seal(desktopNew.key, PieceKind.NoteBody, noteUuid, payload)
        val openedByWeb = assertIs<PieceOpening.Opened>(webCipher.open(webKey, PieceKind.NoteBody, noteUuid, sealedByDesktop))
        assertContentEquals(payload, openedByWeb.bytes)

        // 2. Created on Web (suspend), unlocked & decrypted on Desktop JVM
        val webNew = webCipher.newKeySuspend(containerUuid, "secret-web".toCharArray(), 1_700_000_001_000L)
        val desktopOpened = jvmCipher.openKeyFile(webNew.keyFile, containerUuid, "secret-web".toCharArray())
        val desktopKey = assertIs<KeyFileOpening.Opened>(desktopOpened).key
        val sealedByWeb = webCipher.seal(webNew.key, PieceKind.NoteHead, noteUuid, "Bonjour".encodeToByteArray())
        val openedByDesktop = assertIs<PieceOpening.Opened>(jvmCipher.open(desktopKey, PieceKind.NoteHead, noteUuid, sealedByWeb))
        assertEquals("Bonjour", openedByDesktop.bytes.decodeToString())

        // 3. Reseal chunk-by-chunk (no runBlocking)
        val rawFile = Random(99).nextBytes(200_000)
        val sealedStream = MemorySink()
        var readPos = 0
        jvmCipher.sealFile(desktopNew.key, noteUuid, { buf, off, len ->
            if (readPos >= rawFile.size) -1
            else minOf(len, rawFile.size - readPos).also { rawFile.copyInto(buf, off, readPos, readPos + it); readPos += it }
        }, sealedStream)
        val sealedBytes = sealedStream.take()

        val resealedSink = MemorySink()
        var sPos = 0
        val resealRes = webCipher.resealFile(desktopNew.key, webNew.key, noteUuid, { buf, off, len ->
            if (sPos >= sealedBytes.size) -1
            else minOf(len, sealedBytes.size - sPos).also { sealedBytes.copyInto(buf, off, sPos, sPos + it); sPos += it }
        }, resealedSink)
        assertIs<FileOpening.Opened>(resealRes)
        val resealedBytes = resealedSink.take()

        var rPos = 0
        val finalOpened = assertIs<PieceOpening.Opened>(jvmCipher.openFileInMemory(desktopKey, noteUuid) { buf, off, len ->
            if (rPos >= resealedBytes.size) -1
            else minOf(len, resealedBytes.size - rPos).also { resealedBytes.copyInto(buf, off, rPos, rPos + it); rPos += it }
        })
        assertContentEquals(rawFile, finalOpened.bytes)
    }
}
