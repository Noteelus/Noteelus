package com.melanoxy.noteelus.core.crypto

import kotlinx.coroutines.test.runTest
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class IosCipherPrimitivesTest {

    private fun hex(s: String): ByteArray {
        val clean = s.replace(" ", "")
        return ByteArray(clean.length / 2) { i ->
            clean.substring(i * 2, i * 2 + 2).toInt(16).toByte()
        }
    }

    private fun ByteArray.toHex(): String =
        joinToString("") { (it.toInt() and 0xFF).toString(16).padStart(2, '0') }

    private fun suite(): CipherSuite = assertNotNull(platformCipherSuite())

    @Test
    fun cipherIsAvailableOnIos() {
        assertIs<CipherAvailability.Available>(ContainerCipher.onThisSystem())
        assertNotNull(platformCipherSuite())
    }

    @Test
    fun sha256MatchesFips180Vectors() {
        val sha = suite().sha256
        assertEquals("e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855", sha.digest(ByteArray(0)).toHex())
        assertEquals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad", sha.digest("abc".encodeToByteArray()).toHex())
        assertEquals(
            "248d6a61d20638b8e5c026930c3e6039a33ce45964ff2167f6ecedd419db06c1",
            sha.digest("abcdbcdecdefdefgefghfghighijhijkijkljklmklmnlmnomnopnopq".encodeToByteArray()).toHex(),
        )
        assertEquals(
            "cdc76e5c9914fb9281a1c7e284d73e67f1809a48a497200e046d39ccc7112cd0",
            sha.digest(ByteArray(1_000_000) { 'a'.code.toByte() }).toHex(),
        )
    }

    @Test
    fun hmacMatchesRfc4231AndRestartsAfterFinish() {
        val sha = suite().sha256
        fun hmacHex(key: ByteArray, data: ByteArray): String {
            val out = ByteArray(32)
            sha.hmac(key).run {
                update(data)
                finish(out)
            }
            return out.toHex()
        }
        assertEquals("b0344c61d8db38535ca8afceaf0bf12b881dc200c9833da726e9376c2e32cff7", hmacHex(hex("0b".repeat(20)), "Hi There".encodeToByteArray()))
        assertEquals("5bdcc146bf60754e6a042426089575c75a003f089d2739839dec58b964ec3843", hmacHex("Jefe".encodeToByteArray(), "what do ya want for nothing?".encodeToByteArray()))
        assertEquals(
            "60e431591ee0b67f0d8a26aacbf5b77f8e0bc6213728c5140546040f0ee37f54",
            hmacHex(hex("aa".repeat(131)), "Test Using Larger Than Block-Size Key - Hash Key First".encodeToByteArray()),
        )
        assertEquals("3ee9ed355bdeacd3951abc0bc38efa1ff41f74bb5b52fb9968249bbe61210291", hmacHex(ByteArray(0), "Noteelus".encodeToByteArray()))

        val mac = sha.hmac("Jefe".encodeToByteArray())
        val out = ByteArray(32)
        repeat(3) {
            mac.update("what do ya want ".encodeToByteArray())
            mac.update("for nothing?".encodeToByteArray())
            mac.finish(out)
            assertEquals("5bdcc146bf60754e6a042426089575c75a003f089d2739839dec58b964ec3843", out.toHex())
        }
    }

    @Test
    fun hkdfMatchesRfc5869Vectors() {
        val sha = suite().sha256
        assertEquals(
            "3cb25f25faacd57a90434f64d0362f2a2d2d0a90cf1a5a4c5db02d56ecc4c5bf34007208d5b887185865",
            hkdfSha256(sha, hex("0b".repeat(22)), hex("000102030405060708090a0b0c"), hex("f0f1f2f3f4f5f6f7f8f9"), 42).toHex(),
        )
        assertEquals(
            "b11e398dc80327a1c8e7f78c596a49344f012eda2d4efad8a050cc4c19afa97c59045a99cac7827271cb41c65e590e09da3275600c2f09b8367793a9aca3db71cc30c58179ec3e87c14c01d5c1f3434f1d87",
            hkdfSha256(
                sha,
                ByteArray(80) { it.toByte() },
                ByteArray(80) { (0x60 + it).toByte() },
                ByteArray(80) { (0xb0 + it).toByte() },
                82,
            ).toHex(),
        )
        assertEquals(
            "8da4e775a563c18f715f802a063c5a31b8a11f5c5ee1879ec3454e5f3c738d2d9d201395faa4b61a96c8",
            hkdfSha256(sha, hex("0b".repeat(22)), ByteArray(0), ByteArray(0), 42).toHex(),
        )
    }

    @Test
    fun pbkdf2AndNfcMatchRfc7914AndOddPasswords() {
        val s = suite()
        val fastPbkdf2 = assertNotNull(s.pbkdf2)

        fun assertBoth(expectedHex: String, password: ByteArray, salt: ByteArray, iterations: Int, length: Int, label: String) {
            assertEquals(expectedHex, fastPbkdf2(password, salt, iterations, length).toHex(), "fast $label")
            assertEquals(expectedHex, pbkdf2HmacSha256(s.sha256, password, salt, iterations, length).toHex(), "pure $label")
        }

        assertBoth(
            "55ac046e56e3089fec1691c22544b605f94185216dde0465e68b9d57c20dacbc49ca9cccf179b645991664b39d77ef317c71b845b1e30bd509112041d3a19783",
            "passwd".encodeToByteArray(), "salt".encodeToByteArray(), 1, 64, "RFC7914-1",
        )
        assertBoth(
            "4ddcd8f60b98be21830cee5ef22701f9641a4418d04c0414aeff08876b34ab56a1d425a1225833549adb841b51c9b3176a272bdebba1d078478f62b397f33c8d",
            "Password".encodeToByteArray(), "NaCl".encodeToByteArray(), 80_000, 64, "RFC7914-80k",
        )

        val salt = "noteelus-salt-16".encodeToByteArray()
        assertEquals("c3a974c3a9", passwordBytes(s.normalizer, "e\u0301te\u0301".toCharArray()).toHex())
        for (pwd in listOf("été".toCharArray(), "e\u0301te\u0301".toCharArray())) {
            assertBoth("3b00e3ba1042cc07dd8af84cb43d63675505092d835c3bae3c63ac36e002b817", passwordBytes(s.normalizer, pwd), salt, 1_000, 32, "nfc")
        }
        assertBoth("7e3f9e81a2be5a75a5f25df30befe19d1d59aefc17e29bdf64f030b2760cd020", passwordBytes(s.normalizer, "clé🔑".toCharArray()), salt, 1_000, 32, "emoji")
        assertBoth("61bd56e11bc59e8b9171c4745207e216fa7908fbb4c7a4608a2b4b1e3ce666e0", passwordBytes(s.normalizer, CharArray(0)), salt, 1_000, 32, "empty")
        assertBoth("5071d2378e424f7d2c47279743662d3a610104d407b7c7389432700184892db1", passwordBytes(s.normalizer, charArrayOf('a', '\u0000', 'b')), salt, 1_000, 32, "nul-inside")
        assertBoth("b65d542e3765a10bacc799ac184006d14893e885ef7dd5ef68e8162c5f301300", passwordBytes(s.normalizer, charArrayOf('a', '\ud83d', 'b')), salt, 1_000, 32, "lone-high")
        assertBoth("b65d542e3765a10bacc799ac184006d14893e885ef7dd5ef68e8162c5f301300", passwordBytes(s.normalizer, charArrayOf('a', '\udd11', 'b')), salt, 1_000, 32, "lone-low")
        assertBoth("1b51f60ccd0d0e472cea7b64e3d2aefe34510ac7b9cb56b4451ee9e9ab5b466d", passwordBytes(s.normalizer, "é".repeat(100).toCharArray()), salt, 1_000, 32, "200-bytes")
    }

    @Test
    fun aesGcmMatchesNistSp80038dVectorsAndRejectsTampering() {
        val gcm = suite().aesGcm
        fun seal(key: ByteArray, nonce: ByteArray, aad: ByteArray, plain: ByteArray): ByteArray {
            val out = ByteArray(plain.size + TAG_BYTES)
            gcm.seal(key, nonce, aad, plain, 0, plain.size, out, 0)
            return out
        }
        fun open(key: ByteArray, nonce: ByteArray, aad: ByteArray, sealed: ByteArray): ByteArray? {
            val out = ByteArray(sealed.size - TAG_BYTES)
            return if (gcm.open(key, nonce, aad, sealed, 0, sealed.size, out, 0)) out else null
        }

        val zeroKey = ByteArray(32)
        val zeroNonce = ByteArray(12)
        val ct13 = seal(zeroKey, zeroNonce, ByteArray(0), ByteArray(0))
        assertEquals("530f8afbc74536b9a963b4f1c4cb738b", ct13.toHex())
        assertContentEquals(ByteArray(0), open(zeroKey, zeroNonce, ByteArray(0), ct13))

        val ct14 = seal(zeroKey, zeroNonce, ByteArray(0), ByteArray(16))
        assertEquals("cea7403d4d606b6e074ec5d3baf39d18d0d1c8a799996bf0265b98b5d48ab919", ct14.toHex())
        assertContentEquals(ByteArray(16), open(zeroKey, zeroNonce, ByteArray(0), ct14))

        val key15 = hex("feffe9928665731c6d6a8f9467308308feffe9928665731c6d6a8f9467308308")
        val nonce15 = hex("cafebabefacedbaddecaf888")
        val pt15 = hex(
            "d9313225f88406e5a55909c5aff5269a" +
                "86a7a9531534f7da2e4c303d8a318a72" +
                "1c3c0c95956809532fcf0e2449a6b525" +
                "b16aedf5aa0de657ba637b391aafd255",
        )
        val expected15 = hex(
            "522dc1f099567d07f47f37a32a84427d" +
                "643a8cdcbfe5c0c97598a2bd2555d1aa" +
                "8cb08e48590dbb3da7b08b1056828838" +
                "c5f61e6393ba7a0abcc9f662898015ad" +
                "b094dac5d93471bdec1a502270e3cc6c",
        )
        assertContentEquals(expected15, seal(key15, nonce15, ByteArray(0), pt15))
        assertContentEquals(pt15, open(key15, nonce15, ByteArray(0), expected15))

        val pt16 = hex(
            "d9313225f88406e5a55909c5aff5269a" +
                "86a7a9531534f7da2e4c303d8a318a72" +
                "1c3c0c95956809532fcf0e2449a6b525" +
                "b16aedf5aa0de657ba637b39",
        )
        val aad16 = hex("feedfacedeadbeeffeedfacedeadbeefabaddad2")
        val expected16 = hex(
            "522dc1f099567d07f47f37a32a84427d" +
                "643a8cdcbfe5c0c97598a2bd2555d1aa" +
                "8cb08e48590dbb3da7b08b1056828838" +
                "c5f61e6393ba7a0abcc9f662" +
                "76fc6ece0f4e1768cddf8853bb2d551b",
        )
        assertContentEquals(expected16, seal(key15, nonce15, aad16, pt16))
        assertContentEquals(pt16, open(key15, nonce15, aad16, expected16))

        for (i in expected16.indices) {
            val tampered = expected16.copyOf().also { it[i] = (it[i].toInt() xor 1).toByte() }
            assertNull(open(key15, nonce15, aad16, tampered), "byte $i")
        }
        assertNull(open(key15, nonce15, aad16.copyOf(aad16.size - 1), expected16), "aad cut")
        assertNull(open(key15, nonce15.copyOf().also { it[11] = 0 }, aad16, expected16), "wrong nonce")
        assertNull(open(key15.copyOf().also { it[31] = 0 }, nonce15, aad16, expected16), "wrong key")
        assertFalse(gcm.open(key15, nonce15, aad16, ByteArray(15), 0, 15, ByteArray(0), 0))
    }

    @Test
    fun opensFrozenDesktopPythonVectorsAndRunsFullRoundTrip() = runTest {
        val s = suite()
        val testCipher = ContainerCipher(s, iterations = 1_000, leastIterations = 1_000)

        val container = "0b7c9e2a-5d41-4f3e-9a6b-1c2d3e4f5a6b"
        val note = "a7e2c3d4-1111-4222-8333-944455566677"
        val expectedKey = ContainerKey(container, ByteArray(32) { (it + 1).toByte() })
        val password = "mot de passe à l’été 🔑".toCharArray()
        val decomposed = "mot de passe a\u0300 l’e\u0301te\u0301 🔑".toCharArray()
        val keyFile = "{\"noteelus\":\"container-key\",\"v\":1,\"container\":\"$container\"," +
            "\"kdf\":{\"name\":\"pbkdf2-sha256\",\"iterations\":1000,\"salt\":\"CQkJCQkJCQkJCQkJCQkJCQ==\"}," +
            "\"password\":\"AQMDAwMDAwMDAwMDA5zpaIAnMTJBLU2UCkduys3+a3WAA1Pjzf8VwOCXTBfmJ8jNiSquAt/ATnV471AWXg==\"," +
            "\"recovery\":\"AQcHBwcHBwcHBwcHB51+Xaj1CgLDQe2TM/Bwn/0ualITUtxOA8HvNTdZ6TWTiy5h5rlGLIMlyvPt290irw==\"," +
            "\"changed\":1700000000000,\"mac\":\"TwaZjKa0+ZXnkYkemfxIRm/3EqrnMuZ3XTokQXrUwts=\",\"check\":\"clNxJC1DhKM2mMdCRScko6b5pgXmgBboH7Yq8QBXxAE=\"}"
        val recoveryShown = "810MD-4GT4S-8N342-EJ29S-995MQ-RKAEV-9X85A-2MJKW"

        assertTrue(assertIs<KeyFileOpening.Opened>(testCipher.openKeyFile(keyFile, container, password)).key.isSameKeyAs(expectedKey))
        assertTrue(assertIs<KeyFileOpening.Opened>(testCipher.openKeyFileSuspend(keyFile, container, decomposed)).key.isSameKeyAs(expectedKey))
        val recovery = assertIs<RecoveryKeyReading.Read>(RecoveryKey.read(recoveryShown.toCharArray())).key
        assertTrue(assertIs<KeyFileOpening.Opened>(testCipher.openKeyFile(keyFile, container, recovery)).key.isSameKeyAs(expectedKey))
        assertEquals(KeyFileOpening.Wrong, testCipher.openKeyFile(keyFile, container, "mot de passe à l'été 🔑".toCharArray()))

        val sealedHead = hex("01cafebabefacedbaddecaf8881ffb0f6685b16c86beb2cab834ed6ec21508a76b2c02a5cab4071cafd25f2e1e4f24e02695afb830705d71d91f")
        assertEquals("{\"title\":\"Été comme hiver\"}", assertIs<PieceOpening.Opened>(testCipher.open(expectedKey, PieceKind.NoteHead, note, sealedHead)).bytes.decodeToString())
        val sealedEmptyBody = hex("01000102030405060708090a0bd50d18618867d6d49564b1ed368c4a1a")
        assertContentEquals(ByteArray(0), assertIs<PieceOpening.Opened>(testCipher.open(expectedKey, PieceKind.NoteBody, note, sealedEmptyBody)).bytes)
        val sealedFolder = hex("010b0a090807060504030201000c2bc0bcb7bf37e51af6eab431bb239bd6520364a78f91")
        assertEquals("Dossier", assertIs<PieceOpening.Opened>(testCipher.open(expectedKey, PieceKind.FolderHead, note, sealedFolder)).bytes.decodeToString())

        val made = testCipher.newKey(container, "secret-ios".toCharArray(), 1_700_000_000_000L)
        val madeSuspend = testCipher.newKeySuspend(container, "secret-ios-2".toCharArray(), 1_700_000_001_000L)
        assertTrue(assertIs<KeyFileOpening.Opened>(testCipher.openKeyFileSuspend(made.keyFile, container, "secret-ios".toCharArray())).key.isSameKeyAs(made.key))
        assertTrue(assertIs<KeyFileOpening.Opened>(testCipher.openKeyFile(madeSuspend.keyFile, container, "secret-ios-2".toCharArray())).key.isSameKeyAs(madeSuspend.key))
        assertTrue(assertIs<KeyFileOpening.Opened>(testCipher.openKeyFile(made.keyFile, container, made.recoveryKey)).key.isSameKeyAs(made.key))

        val payload = "Bonjour iOS chiffré 🔒".encodeToByteArray()
        val sealedPiece = testCipher.seal(made.key, PieceKind.NoteBody, note, payload)
        assertContentEquals(payload, assertIs<PieceOpening.Opened>(testCipher.open(made.key, PieceKind.NoteBody, note, sealedPiece)).bytes)

        val rawFile = Random(123).nextBytes(2 * CHUNK_BYTES + 321)
        val sealedSink = MemorySink()
        var pos = 0
        testCipher.sealFile(made.key, note, { buf, off, len ->
            if (pos >= rawFile.size) -1
            else minOf(len, rawFile.size - pos).also { rawFile.copyInto(buf, off, pos, pos + it); pos += it }
        }, sealedSink)
        val sealedBytes = sealedSink.take()

        val openedSink = MemorySink()
        var sPos = 0
        assertIs<FileOpening.Opened>(testCipher.openFile(made.key, note, { buf, off, len ->
            if (sPos >= sealedBytes.size) -1
            else minOf(len, sealedBytes.size - sPos).also { sealedBytes.copyInto(buf, off, sPos, sPos + it); sPos += it }
        }, openedSink))
        assertContentEquals(rawFile, openedSink.take())

        var mPos = 0
        assertContentEquals(rawFile, assertIs<PieceOpening.Opened>(testCipher.openFileInMemory(made.key, note) { buf, off, len ->
            if (mPos >= sealedBytes.size) -1
            else minOf(len, sealedBytes.size - mPos).also { sealedBytes.copyInto(buf, off, mPos, mPos + it); mPos += it }
        }).bytes)

        val readerSource = ByteArrayRandomAccessSource(sealedBytes)
        val reader = assertIs<FileReaderOpening.Opened>(testCipher.openFileReader(made.key, note, readerSource)).reader
        try {
            val slice = ByteArray(1000)
            val got = reader.readAt(CHUNK_BYTES.toLong() - 100L, slice, 0, slice.size)
            assertEquals(slice.size, got)
            assertContentEquals(rawFile.copyOfRange(CHUNK_BYTES - 100, CHUNK_BYTES + 900), slice)
        } finally {
            reader.close()
        }

        val resealedSink = MemorySink()
        var rePos = 0
        assertIs<FileOpening.Opened>(testCipher.resealFile(made.key, madeSuspend.key, note, { buf, off, len ->
            if (rePos >= sealedBytes.size) -1
            else minOf(len, sealedBytes.size - rePos).also { sealedBytes.copyInto(buf, off, rePos, rePos + it); rePos += it }
        }, resealedSink))
        val resealedBytes = resealedSink.take()
        var fPos = 0
        assertContentEquals(rawFile, assertIs<PieceOpening.Opened>(testCipher.openFileInMemory(madeSuspend.key, note) { buf, off, len ->
            if (fPos >= resealedBytes.size) -1
            else minOf(len, resealedBytes.size - fPos).also { resealedBytes.copyInto(buf, off, fPos, fPos + it); fPos += it }
        }).bytes)
    }
}
