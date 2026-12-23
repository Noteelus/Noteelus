package com.melanoxy.noteelus.core.crypto

import com.melanoxy.noteelus.core.crypto.lock.pbkdf2HmacSha256 as lockPbkdf2
import java.text.Normalizer
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

// Published known-answer vectors for every primitive of the cipher, as this machine's Java runs them
class CipherPrimitivesTest {

    private fun sha256Hex(data: ByteArray) = platform.sha256.digest(data).toHex()

    private fun hmacHex(key: ByteArray, data: ByteArray): String {
        val out = ByteArray(32)
        platform.sha256.hmac(key).run {
            update(data)
            finish(out)
        }
        return out.toHex()
    }

    // ---- SHA-256: FIPS 180-2, Appendix B (the examples NIST publishes with it) ----

    @Test
    fun sha256OfTheFipsExamples() {
        assertEquals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad", sha256Hex("abc".encodeToByteArray()))
        assertEquals(
            "248d6a61d20638b8e5c026930c3e6039a33ce45964ff2167f6ecedd419db06c1",
            sha256Hex("abcdbcdecdefdefgefghfghighijhijkijkljklmklmnlmnomnopnopq".encodeToByteArray()),
        )
        assertEquals("cdc76e5c9914fb9281a1c7e284d73e67f1809a48a497200e046d39ccc7112cd0", sha256Hex(ByteArray(1_000_000) { 'a'.code.toByte() }))
    }

    // ---- HMAC-SHA-256: RFC 4231, section 4 ----

    @Test
    fun hmacOfRfc4231() {
        assertEquals("b0344c61d8db38535ca8afceaf0bf12b881dc200c9833da726e9376c2e32cff7", hmacHex(hex("0b".repeat(20)), "Hi There".encodeToByteArray()))
        assertEquals("5bdcc146bf60754e6a042426089575c75a003f089d2739839dec58b964ec3843", hmacHex("Jefe".encodeToByteArray(), "what do ya want for nothing?".encodeToByteArray()))
        // Test case 6: a key longer than the block
        assertEquals(
            "60e431591ee0b67f0d8a26aacbf5b77f8e0bc6213728c5140546040f0ee37f54",
            hmacHex(hex("aa".repeat(131)), "Test Using Larger Than Block-Size Key - Hash Key First".encodeToByteArray()),
        )
    }

    // An empty key is the key of one zero byte (RFC 2104 pads with zeros). Python's hmac module,
    // which takes an empty key, gives the same
    @Test
    fun hmacOfAnEmptyKey() {
        assertEquals("3ee9ed355bdeacd3951abc0bc38efa1ff41f74bb5b52fb9968249bbe61210291", hmacHex(ByteArray(0), "Noteelus".encodeToByteArray()))
    }

    // The same object fed message after message gives each its own HMAC
    @Test
    fun anHmacStartsAgainAfterEachFinish() {
        val mac = platform.sha256.hmac("Jefe".encodeToByteArray())
        val out = ByteArray(32)
        repeat(3) {
            mac.update("what do ya want ".encodeToByteArray())
            mac.update("for nothing?".encodeToByteArray())
            mac.finish(out)
            assertEquals("5bdcc146bf60754e6a042426089575c75a003f089d2739839dec58b964ec3843", out.toHex())
        }
    }

    // ---- HKDF-SHA-256: RFC 5869, Appendix A.1 to A.3 ----

    @Test
    fun hkdfOfRfc5869() {
        assertEquals(
            "3cb25f25faacd57a90434f64d0362f2a2d2d0a90cf1a5a4c5db02d56ecc4c5bf34007208d5b887185865",
            hkdfSha256(platform.sha256, hex("0b".repeat(22)), hex("000102030405060708090a0b0c"), hex("f0f1f2f3f4f5f6f7f8f9"), 42).toHex(),
        )
        assertEquals(
            "b11e398dc80327a1c8e7f78c596a49344f012eda2d4efad8a050cc4c19afa97c59045a99cac7827271cb41c65e590e09da3275600c2f09b8367793a9aca3db71cc30c58179ec3e87c14c01d5c1f3434f1d87",
            hkdfSha256(
                platform.sha256,
                ByteArray(80) { it.toByte() },
                ByteArray(80) { (0x60 + it).toByte() },
                ByteArray(80) { (0xb0 + it).toByte() },
                82,
            ).toHex(),
        )
        // Test case 3: no salt and no info
        assertEquals(
            "8da4e775a563c18f715f802a063c5a31b8a11f5c5ee1879ec3454e5f3c738d2d9d201395faa4b61a96c8",
            hkdfSha256(platform.sha256, hex("0b".repeat(22)), ByteArray(0), ByteArray(0), 42).toHex(),
        )
    }

    // ---- PBKDF2-HMAC-SHA-256: RFC 7914 (scrypt), section 11 ----

    @Test
    fun pbkdf2OfRfc7914() {
        assertEquals(
            "55ac046e56e3089fec1691c22544b605f94185216dde0465e68b9d57c20dacbc49ca9cccf179b645991664b39d77ef317c71b845b1e30bd509112041d3a19783",
            pbkdf2HmacSha256(platform.sha256, "passwd".encodeToByteArray(), "salt".encodeToByteArray(), 1, 64).toHex(),
        )
        assertEquals(
            "4ddcd8f60b98be21830cee5ef22701f9641a4418d04c0414aeff08876b34ab56a1d425a1225833549adb841b51c9b3176a272bdebba1d078478f62b397f33c8d",
            pbkdf2HmacSha256(platform.sha256, "Password".encodeToByteArray(), "NaCl".encodeToByteArray(), 80_000, 64).toHex(),
        )
    }

    // A password is UTF-8 of its NFC form on every device. The expected bytes are Python's:
    // hashlib.pbkdf2_hmac('sha256', unicodedata.normalize('NFC', p).encode('utf-8'), b'noteelus-salt-16', 1000, 32)
    @Test
    fun aPasswordWithAccentsGivesTheSameKeyComposedOrNot() {
        val expected = "3b00e3ba1042cc07dd8af84cb43d63675505092d835c3bae3c63ac36e002b817"
        val salt = "noteelus-salt-16".encodeToByteArray()
        val composed = "été".toCharArray()
        val decomposed = "été".toCharArray()
        assertEquals("c3a974c3a9", passwordBytes(platform.normalizer, decomposed).toHex())
        for (password in listOf(composed, decomposed)) {
            assertEquals(expected, pbkdf2HmacSha256(platform.sha256, passwordBytes(platform.normalizer, password), salt, 1_000, 32).toHex())
        }
        // Beyond the first plane, through a surrogate pair: Python's value for 'clé🔑'
        assertEquals(
            "7e3f9e81a2be5a75a5f25df30befe19d1d59aefc17e29bdf64f030b2760cd020",
            pbkdf2HmacSha256(platform.sha256, passwordBytes(platform.normalizer, "clé🔑".toCharArray()), salt, 1_000, 32).toHex(),
        )
    }

    // The loop written here gives what Java's own PBKDF2WithHmacSHA256 gives, the app lock's
    @Test
    fun pbkdf2IsTheLocksOwn() {
        val salt = "sel de seize oct".encodeToByteArray()
        for (password in listOf("passwd", "mot de passe", "été comme hiver", "a")) {
            assertContentEquals(
                lockPbkdf2(password, salt, 2_000, 32),
                pbkdf2HmacSha256(platform.sha256, passwordBytes(platform.normalizer, password.toCharArray()), salt, 2_000, 32),
            )
        }
    }

    // The same, for 200 passwords drawn at random: ASCII, accents, other alphabets, emoji beyond the
    // first plane, from one character to 400, past HMAC's 64-byte block where the key is hashed
    // first. Each is also typed decomposed, which must give the same key. A failure names the round,
    // never the password
    @Test
    fun pbkdf2IsJavasForTwoHundredRandomPasswords() {
        val random = Random(600_000)
        val ascii = (0x20..0x7E).toList()
        val accents = "àâäçéèêëîïôöùûüÿœæÀÉÈÊÔÙŒñßøåÅ".map { it.code }
        val alphabets = (0x0391..0x03A9) + (0x0410..0x044F) + (0x4E00..0x4E80) + (0x05D0..0x05EA) + (0xAC00..0xAC40)
        val emoji = (0x1F600..0x1F64F) + listOf(0x1F511, 0x1F512, 0x2764, 0x1F9D1, 0x1F3FD, 0x200D)
        val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        var beyondOneBlock = 0
        var beyondTheFirstPlane = 0
        var decomposable = 0
        repeat(200) { round ->
            val length = when (round % 4) { 0 -> random.nextInt(1, 9); 1 -> random.nextInt(8, 33); 2 -> random.nextInt(33, 130); else -> random.nextInt(130, 401) }
            val pool = when (round % 5) { 0 -> ascii; 1 -> ascii + accents; 2 -> alphabets; 3 -> emoji; else -> ascii + accents + alphabets + emoji }
            val composed = Normalizer.normalize(buildString { repeat(length) { appendCodePoint(pool.random(random)) } }, Normalizer.Form.NFC)
            val decomposed = Normalizer.normalize(composed, Normalizer.Form.NFD)
            val salt = random.nextBytes(16)
            val iterations = random.nextInt(1, 40)
            val size = listOf(32, 32, 20, 33, 64).random(random)
            val spec = PBEKeySpec(composed.toCharArray(), salt, iterations, size * 8)
            val javas = factory.generateSecret(spec).encoded
            spec.clearPassword()
            assertContentEquals(javas, pbkdf2HmacSha256(platform.sha256, passwordBytes(platform.normalizer, composed.toCharArray()), salt, iterations, size), "round $round")
            assertContentEquals(javas, pbkdf2HmacSha256(platform.sha256, passwordBytes(platform.normalizer, decomposed.toCharArray()), salt, iterations, size), "round $round, decomposed")
            assertContentEquals(composed.encodeToByteArray(), passwordBytes(platform.normalizer, decomposed.toCharArray()), "round $round, the bytes")
            if (composed.encodeToByteArray().size > 64) beyondOneBlock++
            if (composed.any { it.isSurrogate() }) beyondTheFirstPlane++
            if (composed != decomposed) decomposable++
        }
        assertTrue(beyondOneBlock >= 80 && beyondTheFirstPlane >= 60 && decomposable >= 60, "$beyondOneBlock long, $beyondTheFirstPlane with emoji, $decomposable with accents")
    }

    // The passwords no keyboard types, so that nothing about them is a surprise. The expected bytes
    // are Python's hashlib.pbkdf2_hmac('sha256', …, b'noteelus-salt-16', 1000, 32), printed by
    // tools/cipher/second-implementation.py
    @Test
    fun pbkdf2OfTheOddPasswords() {
        val salt = "noteelus-salt-16".encodeToByteArray()
        fun derived(password: CharArray) = pbkdf2HmacSha256(platform.sha256, passwordBytes(platform.normalizer, password), salt, 1_000, 32).toHex()
        // The empty password: HMAC's key of no byte. The cipher refuses to write a key file under it
        assertEquals("61bd56e11bc59e8b9171c4745207e216fa7908fbb4c7a4608a2b4b1e3ce666e0", derived(CharArray(0)))
        // A NUL inside is a byte like another, not the end of the password
        assertEquals("5071d2378e424f7d2c47279743662d3a610104d407b7c7389432700184892db1", derived(charArrayOf('a', '\u0000', 'b')))
        // HMAC pads a short key with zeros, so in PBKDF2-HMAC, here as in every implementation, NULs
        // at the end of a password change nothing. No keyboard types one
        val abc = "528cb6001dda918d157f651d9997cd855e499b0a30357e3c7867646b89bb36ae"
        assertEquals(abc, derived("abc".toCharArray()))
        assertEquals(abc, derived(charArrayOf('a', 'b', 'c', '\u0000')))
        // Half of an emoji, as a text field cut at a length could leave: U+FFFD on every device, where
        // Java's own PBKDF2 would take « ? »
        assertEquals("b65d542e3765a10bacc799ac184006d14893e885ef7dd5ef68e8162c5f301300", derived(charArrayOf('a', '\ud83d', 'b')))
        assertEquals("b65d542e3765a10bacc799ac184006d14893e885ef7dd5ef68e8162c5f301300", derived(charArrayOf('a', '\udd11', 'b')))
        // 200 bytes: beyond the block, HMAC hashes the key first
        assertEquals("1b51f60ccd0d0e472cea7b64e3d2aefe34510ac7b9cb56b4451ee9e9ab5b466d", derived("é".repeat(100).toCharArray()))
        // Java's own agrees wherever it takes the password as it is
        val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        for (password in listOf("a\u0000b", "abc", "é".repeat(100), "x".repeat(63), "x".repeat(64), "x".repeat(65))) {
            assertEquals(factory.generateSecret(PBEKeySpec(password.toCharArray(), salt, 1_000, 256)).encoded.toHex(), derived(password.toCharArray()), "${password.length} characters")
        }
    }

    @Test
    fun bytesAreComparedWhole() {
        val bytes = ByteArray(32) { it.toByte() }
        assertTrue(sameBytes(bytes, bytes.copyOf()))
        for (i in bytes.indices) assertFalse(sameBytes(bytes, bytes.copyOf().also { it[i] = (it[i] + 1).toByte() }), "byte $i")
        assertFalse(sameBytes(bytes, bytes.copyOf(31)))
        assertFalse(sameBytes(ByteArray(0), ByteArray(1)))
        assertTrue(sameBytes(ByteArray(0), ByteArray(0)))
    }

    @Test
    fun utf8IsJavasForEveryKindOfCharacter() {
        val text = "a é € 日本 🔑 \u0000 \u007f \u0080 ߿ ࠀ ￿"
        assertContentEquals(text.encodeToByteArray(), utf8Of(text.toCharArray()))
        // A lone surrogate, which no keyboard types, is U+FFFD
        assertEquals("61efbfbd62", utf8Of(charArrayOf('a', '\ud83d', 'b')).toHex())
        assertEquals("efbfbd", utf8Of(charArrayOf('\udc00')).toHex())
    }

    // ---- AES-256-GCM: McGrew and Viega, « The Galois/Counter Mode of Operation (GCM) », as submitted
    // to NIST, Appendix B, test cases 13, 14 and 16 (the 256-bit keys) ----

    private fun seal(key: ByteArray, nonce: ByteArray, aad: ByteArray, plain: ByteArray): ByteArray {
        val out = ByteArray(plain.size + 16)
        platform.aesGcm.seal(key, nonce, aad, plain, 0, plain.size, out, 0)
        return out
    }

    private fun open(key: ByteArray, nonce: ByteArray, aad: ByteArray, sealed: ByteArray): ByteArray? {
        val out = ByteArray(sealed.size - 16)
        return if (platform.aesGcm.open(key, nonce, aad, sealed, 0, sealed.size, out, 0)) out else null
    }

    @Test
    fun gcmTestCases13And14() {
        val key = ByteArray(32)
        val nonce = ByteArray(12)
        assertEquals("530f8afbc74536b9a963b4f1c4cb738b", seal(key, nonce, ByteArray(0), ByteArray(0)).toHex())
        assertEquals("cea7403d4d606b6e074ec5d3baf39d18" + "d0d1c8a799996bf0265b98b5d48ab919", seal(key, nonce, ByteArray(0), ByteArray(16)).toHex())
    }

    private val key16 = hex("feffe9928665731c6d6a8f9467308308feffe9928665731c6d6a8f9467308308")
    private val plain16 = hex(
        "d9313225f88406e5a55909c5aff5269a86a7a9531534f7da2e4c303d8a318a72" +
            "1c3c0c95956809532fcf0e2449a6b525b16aedf5aa0de657ba637b39",
    )
    private val aad16 = hex("feedfacedeadbeeffeedfacedeadbeefabaddad2")
    private val nonce16 = hex("cafebabefacedbaddecaf888")
    private val sealed16 = hex(
        "522dc1f099567d07f47f37a32a84427d643a8cdcbfe5c0c97598a2bd2555d1aa" +
            "8cb08e48590dbb3da7b08b1056828838c5f61e6393ba7a0abcc9f662" +
            "76fc6ece0f4e1768cddf8853bb2d551b",
    )

    @Test
    fun gcmTestCase16WithAssociatedData() {
        assertContentEquals(sealed16, seal(key16, nonce16, aad16, plain16))
        assertContentEquals(plain16, open(key16, nonce16, aad16, sealed16))
    }

    @Test
    fun gcmRefusesAnyChangeToTheVector() {
        for (i in sealed16.indices) {
            val changed = sealed16.copyOf().also { it[i] = (it[i].toInt() xor 0x01).toByte() }
            assertEquals(null, open(key16, nonce16, aad16, changed), "byte $i changed")
        }
        assertEquals(null, open(key16, nonce16, aad16.copyOf(aad16.size - 1), sealed16), "associated data cut")
        assertEquals(null, open(key16, nonce16.copyOf().also { it[11] = 0 }, aad16, sealed16), "another nonce")
        assertEquals(null, open(key16.copyOf().also { it[31] = 0 }, nonce16, aad16, sealed16), "another key")
    }

    @Test
    fun gcmTakesOnlyAes256Keys() {
        val refused = runCatching { seal(ByteArray(16), ByteArray(12), ByteArray(0), ByteArray(1)) }
        assertTrue(refused.exceptionOrNull() is IllegalArgumentException)
        assertFalse(refused.isSuccess)
    }
}
