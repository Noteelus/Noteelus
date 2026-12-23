package com.melanoxy.noteelus.core.crypto

import com.melanoxy.noteelus.core.crypto.CipherSuite
import com.melanoxy.noteelus.core.crypto.ContainerCipher
import com.melanoxy.noteelus.core.crypto.ContainerKey
import com.melanoxy.noteelus.core.crypto.KeyFileChange
import com.melanoxy.noteelus.core.crypto.KeyFileFacts
import com.melanoxy.noteelus.core.crypto.KeyFileOpening
import com.melanoxy.noteelus.core.crypto.KeyFiles
import com.melanoxy.noteelus.core.crypto.MAX_ITERATIONS
import com.melanoxy.noteelus.core.crypto.NewContainerKey
import com.melanoxy.noteelus.core.crypto.PieceKind
import com.melanoxy.noteelus.core.crypto.PieceOpening
import com.melanoxy.noteelus.core.crypto.RecoveryKey
import com.melanoxy.noteelus.core.crypto.RecoveryKeyReading
import com.melanoxy.noteelus.core.crypto.hkdfSha256
import com.melanoxy.noteelus.core.crypto.pbkdf2HmacSha256
import com.melanoxy.noteelus.testing.fixtures.RepoPaths
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import kotlin.io.encoding.Base64
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

// The key file: made, opened by the password or by the recovery key, a wrong password told apart
// from a damaged file, the password changed by a new wrap only, and a later format left alone
class ContainerKeyFileTest {

    private val password = "mot de passe".toCharArray()
    private val made = cipher.newKey(CONTAINER, password, 1_700_000_000_000)

    private fun openedKey(result: KeyFileOpening): ContainerKey = assertIs<KeyFileOpening.Opened>(result).key

    // A key file whose fields are what the test says, its check made again as the app makes it
    private fun withCheck(body: String) = "$body,\"check\":\"${Base64.encode(platform.sha256.digest(body.encodeToByteArray()))}\"}"

    private fun bodyOf(keyFile: String) = keyFile.substring(0, keyFile.lastIndexOf(",\"check\":\""))

    @Test
    fun theFileIsTheJsonOfTheDesign() {
        val json = Json.parseToJsonElement(made.keyFile) as JsonObject
        assertEquals(listOf("noteelus", "v", "container", "kdf", "password", "recovery", "changed", "mac", "check"), json.keys.toList())
        assertEquals("container-key", json["noteelus"]!!.jsonPrimitive.content)
        assertEquals("1", json["v"]!!.jsonPrimitive.content)
        assertEquals(CONTAINER, json["container"]!!.jsonPrimitive.content)
        assertEquals("1700000000000", json["changed"]!!.jsonPrimitive.content)
        val kdf = json["kdf"] as JsonObject
        assertEquals("{\"name\":\"pbkdf2-sha256\",\"iterations\":$TEST_ITERATIONS,\"salt\":${kdf["salt"]}}", kdf.toString())
        assertEquals(16, Base64.decode(kdf["salt"]!!.jsonPrimitive.content).size)
        // The container key sealed as a piece: format, nonce, 32 bytes, tag
        for (wrap in listOf("password", "recovery")) assertEquals(61, Base64.decode(json[wrap]!!.jsonPrimitive.content).size)
        // mac: HMAC-SHA-256 of the text before it, its key HKDF of the container key with no salt
        // and the info noteelus/1/<uuid>/key-file
        val covered = made.keyFile.substring(0, made.keyFile.lastIndexOf(",\"mac\":\""))
        val macKey = hkdfSha256(platform.sha256, made.key.bytes(), ByteArray(0), "noteelus/1/$CONTAINER/key-file".encodeToByteArray(), 32)
        val mac = ByteArray(32)
        platform.sha256.hmac(macKey).run {
            update(covered.encodeToByteArray())
            finish(mac)
        }
        assertEquals(Base64.encode(mac), json["mac"]!!.jsonPrimitive.content)
        assertTrue(covered.endsWith("\"changed\":1700000000000"))
        // check: the SHA-256 of the text before it, the mac included
        assertEquals(withCheck(bodyOf(made.keyFile)), made.keyFile)
        assertTrue(bodyOf(made.keyFile).endsWith("\"mac\":\"${Base64.encode(mac)}\""))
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
        val other = cipher.newKey(CONTAINER, password, 0)
        assertFalse(other.key.bytes().contentEquals(made.key.bytes()))
    }

    @Test
    fun aWrongPasswordOrRecoveryKeyIsWrongNotDamaged() {
        assertEquals(KeyFileOpening.Wrong, cipher.openKeyFile(made.keyFile, CONTAINER, "mot de passf".toCharArray()))
        assertEquals(KeyFileOpening.Wrong, cipher.openKeyFile(made.keyFile, CONTAINER, CharArray(0)))
        val otherRecovery = cipher.newKey(CONTAINER, password, 0).recoveryKey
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
            assertEquals(KeyFileChange.NewerFormat, cipher.changePassword(file, CONTAINER, password, "nouveau".toCharArray(), 1))
            assertEquals(KeyFileChange.NewerFormat, cipher.resetPassword(file, CONTAINER, made.recoveryKey, "nouveau".toCharArray(), 1))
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
        val changed = assertIs<KeyFileChange.Changed>(cipher.changePassword(made.keyFile, CONTAINER, password, newPassword, 1_800_000_000_000))
        assertContentEquals(key.bytes(), changed.key.bytes())
        assertEquals(KeyFileOpening.Wrong, cipher.openKeyFile(changed.keyFile, CONTAINER, password), "the old password")
        val reopened = openedKey(cipher.openKeyFile(changed.keyFile, CONTAINER, newPassword))
        assertContentEquals(key.bytes(), openedKey(cipher.openKeyFile(changed.keyFile, CONTAINER, made.recoveryKey)).bytes(), "the recovery key")
        assertEquals(KeyFileFacts.Whole(CONTAINER, 1_800_000_000_000, TEST_ITERATIONS), cipher.keyFileFacts(changed.keyFile))

        assertIs<PieceOpening.Opened>(cipher.open(reopened, PieceKind.NoteHead, NOTE, head))
        assertEquals(70_000, assertIs<PieceOpening.Opened>(cipher.openFileInMemory(reopened, NOTE, ByteArrayInputStream(file)::read)).bytes.size)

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
        assertEquals(KeyFileChange.Wrong, cipher.changePassword(made.keyFile, CONTAINER, "pas celui-là".toCharArray(), "nouveau".toCharArray(), 1))
        val damaged = made.keyFile.replace("\"v\":1", "\"v\":3")
        assertEquals(KeyFileChange.Damaged, cipher.changePassword(damaged, CONTAINER, password, "nouveau".toCharArray(), 1))
    }

    // « Utiliser la clé de secours »: the key opens it, a new password is set, the key stays the same
    @Test
    fun theRecoveryKeySetsANewPassword() {
        val newPassword = "choisi après l'oubli".toCharArray()
        val reset = assertIs<KeyFileChange.Changed>(cipher.resetPassword(made.keyFile, CONTAINER, made.recoveryKey, newPassword, 5), "reset")
        assertContentEquals(made.key.bytes(), reset.key.bytes())
        assertIs<KeyFileOpening.Opened>(cipher.openKeyFile(reset.keyFile, CONTAINER, newPassword))
        assertIs<KeyFileOpening.Opened>(cipher.openKeyFile(reset.keyFile, CONTAINER, made.recoveryKey))
        assertEquals(KeyFileOpening.Wrong, cipher.openKeyFile(reset.keyFile, CONTAINER, password))
        val otherRecovery = cipher.newKey(CONTAINER, password, 0).recoveryKey
        assertEquals(KeyFileChange.Wrong, cipher.resetPassword(made.keyFile, CONTAINER, otherRecovery, newPassword, 5))
    }

    // A later version raises the count: it opens the old file at the count the file says, and
    // wraps the same password again at its own. This version opens that file at the count it says
    @Test
    fun theCountCanBeRaised() {
        val later = ContainerCipher(platform, iterations = TEST_ITERATIONS * 3, leastIterations = TEST_ITERATIONS)
        val raised = assertIs<KeyFileChange.Changed>(later.changePassword(made.keyFile, CONTAINER, password, password, 9))
        assertEquals(KeyFileFacts.Whole(CONTAINER, 9, TEST_ITERATIONS * 3), cipher.keyFileFacts(raised.keyFile))
        assertTrue(assertIs<KeyFileOpening.Opened>(cipher.openKeyFile(raised.keyFile, CONTAINER, password)).key.isSameKeyAs(made.key))
        assertTrue(assertIs<KeyFileOpening.Opened>(later.openKeyFile(raised.keyFile, CONTAINER, password)).key.isSameKeyAs(made.key))
        // The count is the file's, not the reader's: each file is derived at what it says
        val spy = SpySuite()
        val spied = ContainerCipher(spy.suite, iterations = TEST_ITERATIONS * 3, leastIterations = TEST_ITERATIONS)
        assertIs<KeyFileOpening.Opened>(spied.openKeyFile(made.keyFile, CONTAINER, password))
        assertEquals(TEST_ITERATIONS + MAC_ROUNDS, spy.hmacRounds)
        assertIs<KeyFileOpening.Opened>(spied.openKeyFile(raised.keyFile, CONTAINER, password))
        assertEquals(TEST_ITERATIONS * 4L + 2 * MAC_ROUNDS, spy.hmacRounds)
    }

    // The app's cipher takes no count from its caller: it writes the design's 600 000 and refuses a
    // file that claims fewer, as damage, before it derives anything
    @Test
    fun theAppsCipherWritesTheDesignsCountAndRefusesAWeakerFile() {
        val real = realCipher.newKey(CONTAINER, password, 3)
        assertEquals(KeyFileFacts.Whole(CONTAINER, 3, 600_000), realCipher.keyFileFacts(real.keyFile))
        assertTrue(assertIs<KeyFileOpening.Opened>(realCipher.openKeyFile(real.keyFile, CONTAINER, password)).key.isSameKeyAs(real.key))

        val spy = SpySuite()
        val spied = ContainerCipher(spy.suite)
        // made is a real key file at 1 000 iterations, its check right, its password known
        assertEquals(KeyFileOpening.Damaged, spied.openKeyFile(made.keyFile, CONTAINER, password))
        assertEquals(KeyFileOpening.Damaged, spied.openKeyFile(made.keyFile, CONTAINER, made.recoveryKey))
        assertEquals(KeyFileFacts.Damaged, spied.keyFileFacts(made.keyFile))
        assertEquals(KeyFileChange.Damaged, spied.changePassword(made.keyFile, CONTAINER, password, "nouveau".toCharArray(), 1))
        assertEquals(KeyFileChange.Damaged, spied.resetPassword(made.keyFile, CONTAINER, made.recoveryKey, "nouveau".toCharArray(), 1))
        assertEquals(0, spy.hmacKeys.size, "something was derived from a refused file")
        assertFailsWith<IllegalArgumentException> { ContainerCipher(platform, iterations = 0) }
        assertFailsWith<IllegalArgumentException> { ContainerCipher(platform, iterations = 1_000, leastIterations = 2_000) }
        assertFailsWith<IllegalArgumentException> { ContainerCipher(platform, iterations = MAX_ITERATIONS + 1) }
    }

    // Only the cipher's own package and the tests build a cipher, a key file reader or a set of
    // primitives: everything else asks ContainerCipher.onThisSystem(), whose count is the design's
    // and whose random source is the system's. Kotlin's « internal » is the whole app, so this test
    // is what keeps the lots after K1 from a cipher with a count or a random source of their own
    @Test
    fun onlyTheCipherBuildsACipher() {
        val builds = Regex("""\b(ContainerCipher|KeyFiles|CipherSuite|ContainerKey|RecoveryKey)\s*\(""")
        // The cipher's own files are told by their package, in whichever module they are
        val cipher = RepoPaths.source("ContainerCipher.kt")
        val cipherPackage = cipher.readLines().first { it.startsWith("package ") }
        val offenders = RepoPaths.mainKotlinFiles()
            .map { it to it.readLines() }
            .filter { (_, lines) -> lines.none { it == cipherPackage || it.startsWith("$cipherPackage.") } }
            .filter { (_, lines) -> lines.any { line -> !line.trimStart().startsWith("//") && builds.containsMatchIn(line) } }
            .map { (file, _) -> file.relativeTo(RepoPaths.root).path }
        assertEquals(emptyList(), offenders)
        // The scan sees what it looks for: the cipher's own files do build them
        assertTrue(builds.containsMatchIn(cipher.readText()))
    }

    // A count no app of this version wrote: refused before a single round, a password typed or not.
    // One iteration, none, a negative one: damage. Ten million and one, ten billion: a later app's
    @Test
    fun anAbsurdCountIsRefusedBeforeAnyWork() {
        val spy = SpySuite()
        val spied = ContainerCipher(spy.suite, TEST_ITERATIONS)
        val body = bodyOf(made.keyFile)
        fun with(count: String) = withCheck(body.replace("\"iterations\":$TEST_ITERATIONS", "\"iterations\":$count"))
        val refusals = listOf(
            "1" to KeyFileOpening.Damaged, "0" to KeyFileOpening.Damaged, "-600000" to KeyFileOpening.Damaged, "${TEST_ITERATIONS - 1}" to KeyFileOpening.Damaged,
            "600000.5" to KeyFileOpening.Damaged, "6e5" to KeyFileOpening.Damaged, "\"600000\"" to KeyFileOpening.Damaged, "null" to KeyFileOpening.Damaged,
            "99999999999999999999" to KeyFileOpening.Damaged,
            "${MAX_ITERATIONS + 1}" to KeyFileOpening.NewerFormat, "2147483648" to KeyFileOpening.NewerFormat, "10000000000" to KeyFileOpening.NewerFormat,
        )
        for ((count, refusal) in refusals) {
            val file = with(count)
            assertEquals(refusal, spied.openKeyFile(file, CONTAINER, password), "iterations $count")
            assertEquals(refusal, spied.openKeyFile(file, CONTAINER, made.recoveryKey), "iterations $count, the recovery key")
            assertTrue(spied.keyFileFacts(file) !is KeyFileFacts.Whole, "iterations $count")
            assertTrue(spied.changePassword(file, CONTAINER, password, "nouveau".toCharArray(), 1) !is KeyFileChange.Changed, "iterations $count")
        }
        assertEquals(0, spy.hmacKeys.size, "something was derived from a refused file")
        assertEquals(0L, spy.hmacRounds)
        // The bounds themselves are taken: the least count, and the most
        assertIs<KeyFileOpening.Opened>(spied.openKeyFile(with("$TEST_ITERATIONS"), CONTAINER, password))
        assertEquals(TEST_ITERATIONS + MAC_ROUNDS, spy.hmacRounds)
        assertEquals(KeyFileFacts.Whole(CONTAINER, 1_700_000_000_000, MAX_ITERATIONS), spied.keyFileFacts(with("$MAX_ITERATIONS")))
        // A text far too long to be a key file is not even hashed
        assertEquals(KeyFileOpening.Damaged, spied.openKeyFile(made.keyFile + " ".repeat(5_000), CONTAINER, password))
    }

    // check is a sum, not a signature: anyone can change a field and make the sum again. Such a file
    // never opens: changed in what derives or wraps the key, it reads as a wrong password; changed
    // anywhere else, the wrap opens and the mac, which only a holder of the container key can make,
    // says the file is not as written: damage
    @Test
    fun aFileChangedOnPurposeNeverOpens() {
        val body = bodyOf(made.keyFile)
        val json = Json.parseToJsonElement(made.keyFile) as JsonObject
        val salt = (json["kdf"] as JsonObject)["salt"]!!.jsonPrimitive.content
        val passwordWrap = json["password"]!!.jsonPrimitive.content
        val recoveryWrap = json["recovery"]!!.jsonPrimitive.content
        fun flipped(base64: String, at: Int) = Base64.encode(Base64.decode(base64).also { it[at] = (it[at].toInt() xor 1).toByte() })

        // Another count: the password then derives another key
        assertEquals(KeyFileOpening.Wrong, cipher.openKeyFile(withCheck(body.replace("\"iterations\":$TEST_ITERATIONS", "\"iterations\":${TEST_ITERATIONS + 1}")), CONTAINER, password))
        assertEquals(KeyFileOpening.Wrong, cipher.openKeyFile(withCheck(body.replace(salt, flipped(salt, 0))), CONTAINER, password), "the salt")
        for (at in listOf(1, 12, 13, 44, 45, 60)) {
            assertEquals(KeyFileOpening.Wrong, cipher.openKeyFile(withCheck(body.replace(passwordWrap, flipped(passwordWrap, at))), CONTAINER, password), "the password wrap, byte $at")
            assertEquals(KeyFileOpening.Wrong, cipher.openKeyFile(withCheck(body.replace(recoveryWrap, flipped(recoveryWrap, at))), CONTAINER, made.recoveryKey), "the recovery wrap, byte $at")
        }
        // The two wraps in each other's place: each is bound to its own name and its own key
        val swapped = withCheck(body.replace(passwordWrap, "\u0000").replace(recoveryWrap, passwordWrap).replace("\u0000", recoveryWrap))
        assertEquals(KeyFileOpening.Wrong, cipher.openKeyFile(swapped, CONTAINER, password))
        assertEquals(KeyFileOpening.Wrong, cipher.openKeyFile(swapped, CONTAINER, made.recoveryKey))
        // The date changed: keyFileFacts, which has no password, reports the claim; with the password
        // or the recovery key the wrap opens and the mac refuses the file
        val redated = withCheck(body.replace("\"changed\":1700000000000", "\"changed\":4102444800000"))
        assertEquals(KeyFileFacts.Whole(CONTAINER, 4_102_444_800_000, TEST_ITERATIONS), cipher.keyFileFacts(redated))
        assertEquals(KeyFileOpening.Damaged, cipher.openKeyFile(redated, CONTAINER, password))
        assertEquals(KeyFileOpening.Damaged, cipher.openKeyFile(redated, CONTAINER, made.recoveryKey))
        assertEquals(KeyFileChange.Damaged, cipher.changePassword(redated, CONTAINER, password, "nouveau".toCharArray(), 1))
        // The recovery wrap spoiled, so that the day the password is forgotten nothing opens: the
        // next unlock by password sees it. And the other way round
        for (at in listOf(1, 13, 60)) {
            assertEquals(KeyFileOpening.Damaged, cipher.openKeyFile(withCheck(body.replace(recoveryWrap, flipped(recoveryWrap, at))), CONTAINER, password), "the recovery wrap, byte $at, by password")
            assertEquals(KeyFileOpening.Damaged, cipher.openKeyFile(withCheck(body.replace(passwordWrap, flipped(passwordWrap, at))), CONTAINER, made.recoveryKey), "the password wrap, byte $at, by recovery key")
        }
        // Another file's recovery wrap, a whole and well-made one, in this file's place
        val other = Json.parseToJsonElement(cipher.newKey(CONTAINER, password, 0).keyFile) as JsonObject
        assertEquals(KeyFileOpening.Damaged, cipher.openKeyFile(withCheck(body.replace(recoveryWrap, other["recovery"]!!.jsonPrimitive.content)), CONTAINER, password))
        // The mac itself changed, cut, or taken from another file of the same container
        val mac = json["mac"]!!.jsonPrimitive.content
        assertEquals(KeyFileOpening.Damaged, cipher.openKeyFile(withCheck(body.replace(mac, flipped(mac, 0))), CONTAINER, password))
        assertEquals(KeyFileOpening.Damaged, cipher.openKeyFile(withCheck(body.replace(mac, flipped(mac, 31))), CONTAINER, made.recoveryKey))
        assertEquals(KeyFileOpening.Damaged, cipher.openKeyFile(withCheck(body.replace(mac, Base64.encode(ByteArray(31)))), CONTAINER, password))
        assertEquals(KeyFileOpening.Damaged, cipher.openKeyFile(withCheck(body.replace(mac, other["mac"]!!.jsonPrimitive.content)), CONTAINER, password))
        assertEquals(KeyFileOpening.Damaged, cipher.openKeyFile(withCheck(body.replace(",\"mac\":\"$mac\"", "")), CONTAINER, password), "no mac")
        // A field slipped in after the mac, where the mac would not cover it
        assertEquals(KeyFileOpening.Damaged, cipher.openKeyFile(withCheck("$body,\"changed\":4102444800000"), CONTAINER, password))
        assertEquals(KeyFileFacts.Damaged, cipher.keyFileFacts(withCheck("$body,\"changed\":4102444800000")))
        // The mac moved before the date it should cover
        val moved = withCheck(body.replace(",\"mac\":\"$mac\"", "").replace(",\"changed\":", ",\"mac\":\"$mac\",\"changed\":"))
        assertEquals(KeyFileOpening.Damaged, cipher.openKeyFile(moved, CONTAINER, password))
        // A wrap of the wrong size, or a salt too short, is damage even with its sum right
        assertEquals(KeyFileOpening.Damaged, cipher.openKeyFile(withCheck(body.replace(passwordWrap, Base64.encode(ByteArray(60).also { it[0] = 1 }))), CONTAINER, password))
        assertEquals(KeyFileOpening.Damaged, cipher.openKeyFile(withCheck(body.replace(recoveryWrap, Base64.encode(ByteArray(62).also { it[0] = 1 }))), CONTAINER, password))
        assertEquals(KeyFileOpening.Damaged, cipher.openKeyFile(withCheck(body.replace(salt, Base64.encode(ByteArray(15)))), CONTAINER, password))
        assertEquals(KeyFileOpening.Damaged, cipher.openKeyFile(withCheck(body.replace(passwordWrap, "pas du base64 !")), CONTAINER, password))
        assertEquals(KeyFileOpening.Damaged, cipher.openKeyFile(withCheck(body.replace(CONTAINER, CONTAINER.uppercase())), CONTAINER, password), "a uuid not as written")
        assertEquals(KeyFileOpening.Damaged, cipher.openKeyFile(withCheck(body.replace("\"changed\":1700000000000", "\"changed\":\"hier\"")), CONTAINER, password))
        assertEquals(KeyFileOpening.Damaged, cipher.openKeyFile(withCheck(body.replace("container-key", "container-cle")), CONTAINER, password))
        assertEquals(KeyFileOpening.NewerFormat, cipher.openKeyFile(withCheck(body.replace(passwordWrap, Base64.encode(Base64.decode(passwordWrap).also { it[0] = 2 }))), CONTAINER, password))
    }

    // An empty password would seal a container under nothing: the cipher refuses to write it
    @Test
    fun anEmptyNewPasswordIsRefused() {
        assertEquals("an empty password", assertFailsWith<IllegalArgumentException> { cipher.newKey(CONTAINER, CharArray(0), 0) }.message)
        assertFailsWith<IllegalArgumentException> { cipher.changePassword(made.keyFile, CONTAINER, password, CharArray(0), 1) }
        assertFailsWith<IllegalArgumentException> { cipher.resetPassword(made.keyFile, CONTAINER, made.recoveryKey, CharArray(0), 1) }
    }

    // The password's bytes and every key derived from it or from the recovery key are wiped once
    // used; the caller's char array is left to the caller, untouched
    @Test
    fun thePasswordsBytesAndTheWrapKeysAreWiped() {
        val spy = SpySuite()
        val spied = ContainerCipher(spy.suite, TEST_ITERATIONS)
        val typed = "mot de passe à l'été".toCharArray()
        val file = spied.newKey(CONTAINER, typed, 0)
        assertIs<KeyFileOpening.Opened>(spied.openKeyFile(file.keyFile, CONTAINER, typed))
        assertEquals(KeyFileOpening.Wrong, spied.openKeyFile(file.keyFile, CONTAINER, "autre".toCharArray()))
        assertIs<KeyFileOpening.Opened>(spied.openKeyFile(file.keyFile, CONTAINER, file.recoveryKey))
        assertIs<KeyFileChange.Changed>(spied.changePassword(file.keyFile, CONTAINER, typed, "nouveau".toCharArray(), 1))
        assertEquals("mot de passe à l'été", String(typed))
        assertTrue(spy.aesKeys.size >= 6)
        for ((used, _) in spy.aesKeys) assertContentEquals(ByteArray(32), used, "a wrap key was left in memory")
        // HKDF's pseudorandom keys and the mac's key are the 32-byte HMAC keys that are not zeros
        val secrets = spy.hmacKeys.filter { it.second.size == 32 && !it.second.contentEquals(ByteArray(32)) }
        assertTrue(secrets.size >= 8)
        for ((used, _) in secrets) assertContentEquals(ByteArray(32), used, "a derived HMAC key was left in memory")
        val passwords = listOf("mot de passe à l'été", "autre", "nouveau").map { it.encodeToByteArray().toHex() }
        val asPasswords = spy.hmacKeys.filter { it.second.toHex() in passwords }
        assertEquals(5, asPasswords.size)
        for ((used, held) in asPasswords) assertContentEquals(ByteArray(held.size), used, "a password's bytes were left in memory")
    }

    // The derivation runs over the password's UTF-8 in NFC: typed composed on one device and
    // decomposed on another, it opens the same file
    @Test
    fun anAccentTypedEitherWayOpensTheSameFile() {
        val file = cipher.newKey(CONTAINER, "Mot de passe à l'été".toCharArray(), 0).keyFile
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
        val pinned = ContainerCipher(pinnedSuite(containerKey, recovery, recoveryNonce, salt, passwordNonce), TEST_ITERATIONS)
        val file = pinned.newKey(CONTAINER, password, 0)
        val json = Json.parseToJsonElement(file.keyFile) as JsonObject

        val wrapKey = hkdfSha256(platform.sha256, recovery, CONTAINER.encodeToByteArray(), "noteelus/1/recovery".encodeToByteArray(), 32)
        val expected = ByteArray(48)
        platform.aesGcm.seal(wrapKey, recoveryNonce, "noteelus/1/$CONTAINER/key-recovery".encodeToByteArray(), containerKey, 0, 32, expected, 0)
        assertContentEquals(byteArrayOf(1) + recoveryNonce + expected, Base64.decode(json["recovery"]!!.jsonPrimitive.content))

        val passwordKey = pbkdf2HmacSha256(platform.sha256, "mot de passe".encodeToByteArray(), salt, TEST_ITERATIONS, 32)
        platform.aesGcm.seal(passwordKey, passwordNonce, "noteelus/1/$CONTAINER/key-password".encodeToByteArray(), containerKey, 0, 32, expected, 0)
        assertContentEquals(byteArrayOf(1) + passwordNonce + expected, Base64.decode(json["password"]!!.jsonPrimitive.content))
        // The mac draws nothing at random: the same draws give the same file, to the byte
        val again = ContainerCipher(pinnedSuite(containerKey, recovery, recoveryNonce, salt, passwordNonce), TEST_ITERATIONS).newKey(CONTAINER, password, 0)
        assertEquals(file.keyFile, again.keyFile)
    }
}
