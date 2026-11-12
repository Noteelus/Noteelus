package com.melanoxy.noteelus.data.cipher

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import kotlin.io.encoding.Base64
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

// The key file: made, opened by the password or by the recovery key, a wrong password told apart
// from a damaged file, the password changed by a new wrap only, and a later format left alone
class ContainerKeyFileTest {

    private val password = "mot de passe".toCharArray()
    private val made = cipher.newKey(CONTAINER, password, 1_700_000_000_000, TEST_ITERATIONS)

    private fun openedKey(result: KeyFileOpening): ContainerKey = assertIs<KeyFileOpening.Opened>(result).key

    // A key file whose fields are what the test says, its check made again as the app makes it
    private fun withCheck(body: String) = "$body,\"check\":\"${Base64.encode(platform.sha256.digest(body.encodeToByteArray()))}\"}"

    private fun bodyOf(keyFile: String) = keyFile.substring(0, keyFile.lastIndexOf(",\"check\":\""))

    @Test
    fun theFileIsTheJsonOfTheDesign() {
        val json = Json.parseToJsonElement(made.keyFile) as JsonObject
        assertEquals(listOf("noteelus", "v", "container", "kdf", "password", "recovery", "changed", "check"), json.keys.toList())
        assertEquals("container-key", json["noteelus"]!!.jsonPrimitive.content)
        assertEquals("1", json["v"]!!.jsonPrimitive.content)
        assertEquals(CONTAINER, json["container"]!!.jsonPrimitive.content)
        assertEquals("1700000000000", json["changed"]!!.jsonPrimitive.content)
        val kdf = json["kdf"] as JsonObject
        assertEquals("{\"name\":\"pbkdf2-sha256\",\"iterations\":$TEST_ITERATIONS,\"salt\":${kdf["salt"]}}", kdf.toString())
        assertEquals(16, Base64.decode(kdf["salt"]!!.jsonPrimitive.content).size)
        // The container key sealed as a piece: format, nonce, 32 bytes, tag
        for (wrap in listOf("password", "recovery")) assertEquals(61, Base64.decode(json[wrap]!!.jsonPrimitive.content).size)
        // check: the SHA-256 of the text before it
        assertEquals(withCheck(bodyOf(made.keyFile)), made.keyFile)
        assertEquals(KeyFileFacts.Whole(CONTAINER, 1_700_000_000_000, TEST_ITERATIONS), cipher.keyFileFacts(made.keyFile))
    }

    @Test
    fun theFileHoldsNoSecret() {
        val text = made.keyFile
        assertFalse("mot de passe" in text)
        assertFalse(Base64.encode(made.key.bytes()) in text)
        assertFalse(String(made.recoveryKey.formatted()) in text)
        assertFalse(Base64.encode(made.recoveryKey.bytes()) in text)
        assertEquals("NewContainerKey($CONTAINER)", made.toString())
        assertEquals("RecoveryKey", made.recoveryKey.toString())
    }

    @Test
    fun thePasswordAndTheRecoveryKeyOpenIt() {
        assertContentEquals(made.key.bytes(), openedKey(cipher.openKeyFile(made.keyFile, CONTAINER, password)).bytes())
        assertContentEquals(made.key.bytes(), openedKey(cipher.openKeyFile(made.keyFile, CONTAINER, made.recoveryKey)).bytes())
        // The recovery key as a person types it back from the paper
        val typed = assertIs<RecoveryKeyReading.Read>(RecoveryKey.read(String(made.recoveryKey.formatted()).lowercase().replace('-', ' ').toCharArray()))
        assertContentEquals(made.key.bytes(), openedKey(cipher.openKeyFile(made.keyFile, CONTAINER, typed.key)).bytes())
        // Two files made with the same password hold two different keys
        val other = cipher.newKey(CONTAINER, password, 0, TEST_ITERATIONS)
        assertFalse(other.key.bytes().contentEquals(made.key.bytes()))
    }

    @Test
    fun aWrongPasswordOrRecoveryKeyIsWrongNotDamaged() {
        assertEquals(KeyFileOpening.Wrong, cipher.openKeyFile(made.keyFile, CONTAINER, "mot de passf".toCharArray()))
        assertEquals(KeyFileOpening.Wrong, cipher.openKeyFile(made.keyFile, CONTAINER, CharArray(0)))
        val otherRecovery = cipher.newKey(CONTAINER, password, 0, TEST_ITERATIONS).recoveryKey
        assertEquals(KeyFileOpening.Wrong, cipher.openKeyFile(made.keyFile, CONTAINER, otherRecovery))
    }

    // Every character of the file changed in turn: always damaged, never a wrong password nor a newer
    // format, which would send the owner hunting for a password he has
    @Test
    fun aDamagedFileIsNeverAWrongPassword() {
        val text = made.keyFile
        for (i in text.indices) {
            for (replacement in listOf(if (text[i] == 'A') 'B' else 'A', if (text[i] == '9') '2' else '9')) {
                val damaged = text.substring(0, i) + replacement + text.substring(i + 1)
                assertEquals(KeyFileOpening.Damaged, cipher.openKeyFile(damaged, CONTAINER, password), "character $i as $replacement")
                assertEquals(KeyFileFacts.Damaged, cipher.keyFileFacts(damaged), "character $i as $replacement")
            }
        }
        for (size in listOf(0, 1, text.length / 2, text.length - 2, text.length - 1)) {
            assertEquals(KeyFileOpening.Damaged, cipher.openKeyFile(text.substring(0, size), CONTAINER, password), "cut to $size")
        }
        assertEquals(KeyFileOpening.Damaged, cipher.openKeyFile("$text,", CONTAINER, password))
        assertEquals(KeyFileOpening.Damaged, cipher.openKeyFile("not json at all", CONTAINER, password))
    }

    @Test
    fun aLineEndAddedIsNotDamage() {
        assertIs<KeyFileOpening.Opened>(cipher.openKeyFile(made.keyFile + "\n", CONTAINER, password))
        assertIs<KeyFileOpening.Opened>(cipher.openKeyFile(made.keyFile + "\r\n", CONTAINER, password))
    }

    @Test
    fun anotherContainersFileIsDamagedForThisOne() {
        assertEquals(KeyFileOpening.Damaged, cipher.openKeyFile(made.keyFile, OTHER_CONTAINER, password))
        assertEquals(KeyFileOpening.Damaged, cipher.openKeyFile(made.keyFile, OTHER_CONTAINER, made.recoveryKey))
        // The same file given another container's uuid, its check made again: its wraps are bound
        // to the uuid they were made under, so it opens with nothing
        val moved = withCheck(bodyOf(made.keyFile).replace(CONTAINER, OTHER_CONTAINER))
        assertEquals(KeyFileOpening.Wrong, cipher.openKeyFile(moved, OTHER_CONTAINER, password))
        assertEquals(KeyFileOpening.Wrong, cipher.openKeyFile(moved, OTHER_CONTAINER, made.recoveryKey))
    }

    // A file a later Noteelus wrote, with a check that holds: told apart, and never written over
    @Test
    fun aNewerFormatIsRefusedWithoutAWrite() {
        val body = bodyOf(made.keyFile)
        val newer = listOf(
            withCheck(body.replace("\"v\":1,", "\"v\":2,")),
            withCheck(body.replace("\"v\":1,", "\"v\":2,").replace("\"changed\":", "\"argon\":{\"m\":65536},\"changed\":")),
            withCheck(body.replace("pbkdf2-sha256", "argon2id")),
            withCheck(body.replace("\"iterations\":$TEST_ITERATIONS", "\"iterations\":20000000")),
        )
        for (file in newer) {
            assertEquals(KeyFileOpening.NewerFormat, cipher.openKeyFile(file, CONTAINER, password), file)
            assertEquals(KeyFileOpening.NewerFormat, cipher.openKeyFile(file, CONTAINER, made.recoveryKey), file)
            assertEquals(KeyFileFacts.NewerFormat, cipher.keyFileFacts(file), file)
            // Nothing to write: no new file is given
            assertEquals(KeyFileChange.NewerFormat, cipher.changePassword(file, CONTAINER, password, "nouveau".toCharArray(), 1, TEST_ITERATIONS))
            assertEquals(KeyFileChange.NewerFormat, cipher.resetPassword(file, CONTAINER, made.recoveryKey, "nouveau".toCharArray(), 1, TEST_ITERATIONS))
        }
        // A version below this one, or a field this version does not write, is damage
        assertEquals(KeyFileOpening.Damaged, cipher.openKeyFile(withCheck(body.replace("\"v\":1,", "\"v\":0,")), CONTAINER, password))
        assertEquals(KeyFileOpening.Damaged, cipher.openKeyFile(withCheck(body.replace("\"changed\":", "\"extra\":1,\"changed\":")), CONTAINER, password))
        assertEquals(KeyFileOpening.Damaged, cipher.openKeyFile(withCheck(body.replace("\"v\":1,", "\"v\":\"1\",")), CONTAINER, password))
        assertEquals(KeyFileOpening.Damaged, cipher.openKeyFile(withCheck(body.replace("\"iterations\":$TEST_ITERATIONS", "\"iterations\":0")), CONTAINER, password))
    }

    // Only the key file changes: every piece and file sealed before still opens, under the same key
    @Test
    fun aNewPasswordIsANewWrapOnly() {
        val key = made.key
        val head = cipher.seal(key, PieceKind.NoteHead, NOTE, "{\"title\":\"Coffre\"}".encodeToByteArray())
        val file = ByteArrayOutputStream().also { cipher.sealFile(key, NOTE, ByteArrayInputStream(ByteArray(70_000) { it.toByte() })::read, it::write) }.toByteArray()

        val newPassword = "un autre, plus long".toCharArray()
        val changed = assertIs<KeyFileChange.Changed>(cipher.changePassword(made.keyFile, CONTAINER, password, newPassword, 1_800_000_000_000, TEST_ITERATIONS))
        assertContentEquals(key.bytes(), changed.key.bytes())
        assertEquals(KeyFileOpening.Wrong, cipher.openKeyFile(changed.keyFile, CONTAINER, password), "the old password")
        val reopened = openedKey(cipher.openKeyFile(changed.keyFile, CONTAINER, newPassword))
        assertContentEquals(key.bytes(), openedKey(cipher.openKeyFile(changed.keyFile, CONTAINER, made.recoveryKey)).bytes(), "the recovery key")
        assertEquals(KeyFileFacts.Whole(CONTAINER, 1_800_000_000_000, TEST_ITERATIONS), cipher.keyFileFacts(changed.keyFile))

        assertIs<PieceOpening.Opened>(cipher.open(reopened, PieceKind.NoteHead, NOTE, head))
        val opened = ByteArrayOutputStream()
        assertEquals(70_000L, assertIs<FileOpening.Opened>(cipher.openFile(reopened, NOTE, ByteArrayInputStream(file)::read, opened::write)).size)

        // A new salt, a new password wrap, the same recovery wrap byte for byte
        val before = Json.parseToJsonElement(made.keyFile) as JsonObject
        val after = Json.parseToJsonElement(changed.keyFile) as JsonObject
        assertEquals(before["recovery"], after["recovery"])
        assertTrue(before["password"] != after["password"] && (before["kdf"] as JsonObject)["salt"] != (after["kdf"] as JsonObject)["salt"])
        // The old file still opens with the old password: the key itself never changes (section 1)
        assertIs<KeyFileOpening.Opened>(cipher.openKeyFile(made.keyFile, CONTAINER, password))
    }

    @Test
    fun aChangeOfPasswordNeedsTheCurrentOne() {
        assertEquals(KeyFileChange.Wrong, cipher.changePassword(made.keyFile, CONTAINER, "pas celui-là".toCharArray(), "nouveau".toCharArray(), 1, TEST_ITERATIONS))
        val damaged = made.keyFile.replace("\"v\":1", "\"v\":3")
        assertEquals(KeyFileChange.Damaged, cipher.changePassword(damaged, CONTAINER, password, "nouveau".toCharArray(), 1, TEST_ITERATIONS))
    }

    // « Utiliser la clé de secours »: the key opens it, a new password is set, the key stays the same
    @Test
    fun theRecoveryKeySetsANewPassword() {
        val newPassword = "choisi après l'oubli".toCharArray()
        val reset = assertIs<KeyFileChange.Changed>(cipher.resetPassword(made.keyFile, CONTAINER, made.recoveryKey, newPassword, 5, TEST_ITERATIONS), "reset")
        assertContentEquals(made.key.bytes(), reset.key.bytes())
        assertIs<KeyFileOpening.Opened>(cipher.openKeyFile(reset.keyFile, CONTAINER, newPassword))
        assertIs<KeyFileOpening.Opened>(cipher.openKeyFile(reset.keyFile, CONTAINER, made.recoveryKey))
        assertEquals(KeyFileOpening.Wrong, cipher.openKeyFile(reset.keyFile, CONTAINER, password))
        val otherRecovery = cipher.newKey(CONTAINER, password, 0, TEST_ITERATIONS).recoveryKey
        assertEquals(KeyFileChange.Wrong, cipher.resetPassword(made.keyFile, CONTAINER, otherRecovery, newPassword, 5, TEST_ITERATIONS))
    }

    // A later version raises the count with the same password, and the file says so
    @Test
    fun theCountCanBeRaised() {
        val raised = assertIs<KeyFileChange.Changed>(cipher.changePassword(made.keyFile, CONTAINER, password, password, 9, TEST_ITERATIONS * 3))
        assertEquals(KeyFileFacts.Whole(CONTAINER, 9, TEST_ITERATIONS * 3), cipher.keyFileFacts(raised.keyFile))
        assertIs<KeyFileOpening.Opened>(cipher.openKeyFile(raised.keyFile, CONTAINER, password))
    }

    // The derivation runs over the password's UTF-8 in NFC: typed composed on one device and
    // decomposed on another, it opens the same file
    @Test
    fun anAccentTypedEitherWayOpensTheSameFile() {
        val file = cipher.newKey(CONTAINER, "Mot de passe à l'été".toCharArray(), 0, TEST_ITERATIONS).keyFile
        assertIs<KeyFileOpening.Opened>(cipher.openKeyFile(file, CONTAINER, "Mot de passe à l'été".toCharArray()))
    }

    // The file key and the recovery wrap of a pinned run, written out from section 2: HKDF of the
    // recovery key's 20 bytes, salt the container's uuid, info noteelus/1/recovery
    @Test
    fun theRecoveryWrapIsTheDesigns() {
        val containerKey = ByteArray(32) { (it + 1).toByte() }
        val recovery = ByteArray(20) { (0x40 + it).toByte() }
        val recoveryNonce = ByteArray(12) { 7 }
        val salt = ByteArray(16) { 9 }
        val passwordNonce = ByteArray(12) { 3 }
        val pinned = ContainerCipher(pinnedSuite(containerKey, recovery, recoveryNonce, salt, passwordNonce))
        val file = pinned.newKey(CONTAINER, password, 0, TEST_ITERATIONS)
        val json = Json.parseToJsonElement(file.keyFile) as JsonObject

        val wrapKey = hkdfSha256(platform.sha256, recovery, CONTAINER.encodeToByteArray(), "noteelus/1/recovery".encodeToByteArray(), 32)
        val expected = ByteArray(48)
        platform.aesGcm.seal(wrapKey, recoveryNonce, "noteelus/1/$CONTAINER/key-recovery".encodeToByteArray(), containerKey, 0, 32, expected, 0)
        assertContentEquals(byteArrayOf(1) + recoveryNonce + expected, Base64.decode(json["recovery"]!!.jsonPrimitive.content))

        val passwordKey = pbkdf2HmacSha256(platform.sha256, "mot de passe".encodeToByteArray(), salt, TEST_ITERATIONS, 32)
        platform.aesGcm.seal(passwordKey, passwordNonce, "noteelus/1/$CONTAINER/key-password".encodeToByteArray(), containerKey, 0, 32, expected, 0)
        assertContentEquals(byteArrayOf(1) + passwordNonce + expected, Base64.decode(json["password"]!!.jsonPrimitive.content))
    }
}
