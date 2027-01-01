package com.melanoxy.noteelus.core.crypto

import com.melanoxy.noteelus.core.crypto.lock.LOCK_ITERATIONS
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlin.io.encoding.Base64

// A container's key file, the one file both devices and Drive keep: a small JSON text, written here
// by hand so that its bytes are exactly known, the binary parts in Base64:
//
//   {"noteelus":"container-key","v":1,"container":"<uuid>",
//    "kdf":{"name":"pbkdf2-sha256","iterations":600000,"salt":"…"},
//    "password":"…","recovery":"…","changed":<millis>,"mac":"…","check":"…"}      (on one line)
//
// password and recovery are the container key sealed as a piece (format byte, nonce, ciphertext and
// tag), under PBKDF2 of the password and under HKDF of the recovery key. check is the SHA-256 of the
// file's text from its « { » to the comma before "check", in UTF-8: a rule that never changes with
// v, so that any version tells a damaged file from a wrong password before it reads anything else.
//
// check is a sum against damage (a disk, a transfer, an editor), not a proof of who wrote the file:
// it has no key, so whoever can write the file can change any field and make the sum again. mac is
// that proof: HMAC-SHA-256 of the text from « { » to the comma before "mac", under a key derived
// from the container key (HKDF, no salt, info noteelus/1/<uuid>/key-file). Only someone who held
// the container key can make it, so once a wrap has opened, the whole file is known to be as such
// a person wrote it: the other wrap, the date and the count too. A wrap that opens under a mac
// that does not hold is damage, like a wrong check: the other copy of the file is the one to try.
//
// What stays out of reach: before a password is typed nothing is proved, so keyFileFacts only
// reports claims; and a file whose salt, count or wrap was changed on purpose opens with nothing
// and reads as a wrong password, which nothing without the password can tell from one

// What opening a key file gives
sealed interface KeyFileOpening {
    class Opened(val key: ContainerKey) : KeyFileOpening {
        override fun toString() = "Opened"
    }

    // The file is whole and the password, or the recovery key, does not open it
    data object Wrong : KeyFileOpening

    // The check is wrong, or the file is not this container's: Drive's copy is the one to try
    data object Damaged : KeyFileOpening

    // Written by a later Noteelus: never rewritten nor deleted
    data object NewerFormat : KeyFileOpening
}

// What a change of password gives: the new key file and the key it wraps, which is the old one
sealed interface KeyFileChange {
    class Changed(val keyFile: String, val key: ContainerKey) : KeyFileChange {
        override fun toString() = "Changed"
    }

    data object Wrong : KeyFileChange

    data object Damaged : KeyFileChange

    data object NewerFormat : KeyFileChange
}

// What a key file says without a password: enough to choose between two of them by their date
sealed interface KeyFileFacts {
    data class Whole(val containerUuid: String, val changedMillis: Long, val iterations: Int) : KeyFileFacts

    data object Damaged : KeyFileFacts

    data object NewerFormat : KeyFileFacts
}

// A new container key, its key file, and the recovery key to show once
class NewContainerKey internal constructor(val key: ContainerKey, val keyFile: String, val recoveryKey: RecoveryKey) {
    override fun toString() = "NewContainerKey(${key.containerUuid})"
}

private const val KIND = "container-key"
private const val VERSION = 1
private const val KDF_NAME = "pbkdf2-sha256"
private const val CHECK_FIELD = ",\"check\":\""
private const val MAC_FIELD = ",\"mac\":\""
private const val MAC_LABEL = "key-file"
private const val MAC_BYTES = 32
private const val PASSWORD_WRAP = "key-password"
private const val RECOVERY_WRAP = "key-recovery"
private const val SALT_BYTES = 16
private const val WRAPPED_BYTES = PIECE_OVERHEAD + KEY_BYTES

// Above it the unlock would hang for minutes; a count raised this far is a later app's
const val MAX_ITERATIONS = 10_000_000

// A real key file is about 400 characters: a far longer text is not one, and is not even hashed
private const val MAX_KEY_FILE_CHARS = 4096

private val FIELDS = setOf("noteelus", "v", "container", "kdf", "password", "recovery", "changed", "mac", "check")
private val KDF_FIELDS = setOf("name", "iterations", "salt")

// iterations is the count this app writes; leastIterations the least it reads: a file claiming fewer
// is refused before anything is derived, so no wrap made at a weak count is ever taken for good
class KeyFiles(private val suite: CipherSuite, private val iterations: Int = LOCK_ITERATIONS, private val leastIterations: Int = iterations) {

    init {
        require(leastIterations >= 1 && iterations in leastIterations..MAX_ITERATIONS)
    }

    fun make(containerUuid: String, password: CharArray, nowMillis: Long): NewContainerKey {
        requireAPassword(password)
        val container = canonicalUuid(containerUuid)
        val key = suite.random.nextBytes(KEY_BYTES)
        check(key.size == KEY_BYTES) { "the random source gave a key of another size" }
        val recovery = RecoveryKey.random(suite.random)
        val recoveryWrapKey = recoveryWrapKey(recovery, container)
        val recoveryWrap = try {
            sealPiece(suite, recoveryWrapKey, wrapAssociatedData(container, RECOVERY_WRAP), key)
        } catch (failure: Throwable) {
            key.fill(0)
            recovery.wipe()
            throw failure
        } finally {
            recoveryWrapKey.fill(0)
        }
        val text = try {
            writeWithPassword(container, key, password, Base64.encode(recoveryWrap), nowMillis)
        } catch (failure: Throwable) {
            key.fill(0)
            recovery.wipe()
            throw failure
        }
        return NewContainerKey(ContainerKey(container, key), text, recovery)
    }

    suspend fun makeSuspend(containerUuid: String, password: CharArray, nowMillis: Long): NewContainerKey {
        requireAPassword(password)
        val container = canonicalUuid(containerUuid)
        val key = suite.random.nextBytes(KEY_BYTES)
        check(key.size == KEY_BYTES) { "the random source gave a key of another size" }
        val recovery = RecoveryKey.random(suite.random)
        val recoveryWrapKey = recoveryWrapKey(recovery, container)
        val recoveryWrap = try {
            sealPiece(suite, recoveryWrapKey, wrapAssociatedData(container, RECOVERY_WRAP), key)
        } catch (failure: Throwable) {
            key.fill(0)
            recovery.wipe()
            throw failure
        } finally {
            recoveryWrapKey.fill(0)
        }
        val text = try {
            writeWithPasswordSuspend(container, key, password, Base64.encode(recoveryWrap), nowMillis)
        } catch (failure: Throwable) {
            key.fill(0)
            recovery.wipe()
            throw failure
        }
        return NewContainerKey(ContainerKey(container, key), text, recovery)
    }

    fun open(keyFile: String, containerUuid: String, password: CharArray): KeyFileOpening {
        val file = when (val read = read(keyFile, containerUuid)) {
            is Read.Whole -> read.file
            Read.Damaged -> return KeyFileOpening.Damaged
            Read.NewerFormat -> return KeyFileOpening.NewerFormat
        }
        val wrapKey = passwordWrapKey(password, file.salt, file.iterations)
        try {
            return opening(file, openPiece(suite, wrapKey, wrapAssociatedData(file.container, PASSWORD_WRAP), file.passwordWrap))
        } finally {
            wrapKey.fill(0)
        }
    }

    suspend fun openSuspend(keyFile: String, containerUuid: String, password: CharArray): KeyFileOpening {
        val file = when (val read = read(keyFile, containerUuid)) {
            is Read.Whole -> read.file
            Read.Damaged -> return KeyFileOpening.Damaged
            Read.NewerFormat -> return KeyFileOpening.NewerFormat
        }
        val wrapKey = passwordWrapKeySuspend(password, file.salt, file.iterations)
        try {
            return opening(file, openPiece(suite, wrapKey, wrapAssociatedData(file.container, PASSWORD_WRAP), file.passwordWrap))
        } finally {
            wrapKey.fill(0)
        }
    }

    fun open(keyFile: String, containerUuid: String, recoveryKey: RecoveryKey): KeyFileOpening {
        val file = when (val read = read(keyFile, containerUuid)) {
            is Read.Whole -> read.file
            Read.Damaged -> return KeyFileOpening.Damaged
            Read.NewerFormat -> return KeyFileOpening.NewerFormat
        }
        val wrapKey = recoveryWrapKey(recoveryKey, file.container)
        try {
            return opening(file, openPiece(suite, wrapKey, wrapAssociatedData(file.container, RECOVERY_WRAP), file.recoveryWrap))
        } finally {
            wrapKey.fill(0)
        }
    }

    fun verifyKey(keyFile: String, key: ContainerKey): KeyFileOpening {
        val file = when (val read = read(keyFile, key.containerUuid)) {
            is Read.Whole -> read.file
            Read.Damaged -> return KeyFileOpening.Damaged
            Read.NewerFormat -> return KeyFileOpening.NewerFormat
        }
        return key.withBytes { bytes ->
            val mac = macOf(file.container, bytes, file.body)
            if (sameBytes(mac, file.mac)) KeyFileOpening.Opened(ContainerKey(file.container, bytes.copyOf()))
            else KeyFileOpening.Wrong
        }
    }

    // The current password opens the key, a new salt and the new password wrap it again; the
    // recovery wrap is kept byte for byte. Only the key file changes, no note is sealed again
    fun changePassword(keyFile: String, containerUuid: String, current: CharArray, newPassword: CharArray, nowMillis: Long): KeyFileChange {
        requireAPassword(newPassword)
        return rewrapped(keyFile, open(keyFile, containerUuid, current), newPassword, nowMillis)
    }

    suspend fun changePasswordSuspend(keyFile: String, containerUuid: String, current: CharArray, newPassword: CharArray, nowMillis: Long): KeyFileChange {
        requireAPassword(newPassword)
        return rewrappedSuspend(keyFile, openSuspend(keyFile, containerUuid, current), newPassword, nowMillis)
    }

    // The recovery key opens it, and a new password is chosen; the recovery key stays the same
    fun resetPassword(keyFile: String, containerUuid: String, recoveryKey: RecoveryKey, newPassword: CharArray, nowMillis: Long): KeyFileChange {
        requireAPassword(newPassword)
        return rewrapped(keyFile, open(keyFile, containerUuid, recoveryKey), newPassword, nowMillis)
    }

    suspend fun resetPasswordSuspend(keyFile: String, containerUuid: String, recoveryKey: RecoveryKey, newPassword: CharArray, nowMillis: Long): KeyFileChange {
        requireAPassword(newPassword)
        return rewrappedSuspend(keyFile, open(keyFile, containerUuid, recoveryKey), newPassword, nowMillis)
    }

    // A container under an empty password would be sealed under nothing. How long a password must
    // be is the dialog's rule; this one only keeps a slip of the code from writing such a file
    private fun requireAPassword(password: CharArray) = require(password.isNotEmpty()) { "an empty password" }

    // Whether two whole key files wrap one container key, read without a password: a change of
    // password keeps the recovery wrap byte for byte, and two encryptions never make the same one (a
    // random key under a random recovery key, with a random nonce). null when one is not whole
    fun wrapTheSameKey(one: String, other: String): Boolean? {
        val first = (read(one, expectedContainer = null) as? Read.Whole)?.file ?: return null
        val second = (read(other, expectedContainer = null) as? Read.Whole)?.file ?: return null
        return first.container == second.container && first.recoveryWrap.contentEquals(second.recoveryWrap)
    }

    fun facts(keyFile: String): KeyFileFacts = when (val read = read(keyFile, expectedContainer = null)) {
        is Read.Whole -> KeyFileFacts.Whole(read.file.container, read.file.changed, read.file.iterations)
        Read.Damaged -> KeyFileFacts.Damaged
        Read.NewerFormat -> KeyFileFacts.NewerFormat
    }

    private fun rewrapped(keyFile: String, opening: KeyFileOpening, newPassword: CharArray, nowMillis: Long): KeyFileChange {
        val key = when (opening) {
            is KeyFileOpening.Opened -> opening.key
            KeyFileOpening.Wrong -> return KeyFileChange.Wrong
            KeyFileOpening.Damaged -> return KeyFileChange.Damaged
            KeyFileOpening.NewerFormat -> return KeyFileChange.NewerFormat
        }
        // Read again only for its recovery wrap: the file opened a moment ago, so it is whole
        val file = (read(keyFile, key.containerUuid) as Read.Whole).file
        val text = key.withBytes { writeWithPassword(key.containerUuid, it, newPassword, Base64.encode(file.recoveryWrap), nowMillis) }
        return KeyFileChange.Changed(text, key)
    }

    private suspend fun rewrappedSuspend(keyFile: String, opening: KeyFileOpening, newPassword: CharArray, nowMillis: Long): KeyFileChange {
        val key = when (opening) {
            is KeyFileOpening.Opened -> opening.key
            KeyFileOpening.Wrong -> return KeyFileChange.Wrong
            KeyFileOpening.Damaged -> return KeyFileChange.Damaged
            KeyFileOpening.NewerFormat -> return KeyFileChange.NewerFormat
        }
        val file = (read(keyFile, key.containerUuid) as Read.Whole).file
        val text = key.withBytesSuspend { writeWithPasswordSuspend(key.containerUuid, it, newPassword, Base64.encode(file.recoveryWrap), nowMillis) }
        return KeyFileChange.Changed(text, key)
    }

    private fun opening(file: File, opened: PieceOpening): KeyFileOpening = when (opened) {
        is PieceOpening.Opened -> {
            // The key is the right one, the wrap's tag says so. Was the rest of the file written by
            // someone who held it?
            val mac = macOf(file.container, opened.bytes, file.body)
            if (sameBytes(mac, file.mac)) {
                KeyFileOpening.Opened(ContainerKey(file.container, opened.bytes))
            } else {
                opened.bytes.fill(0)
                KeyFileOpening.Damaged
            }
        }
        // The check held, so the wrap is as written: only the password or the key can be wrong
        PieceOpening.Damaged -> KeyFileOpening.Wrong
        PieceOpening.NewerFormat -> KeyFileOpening.NewerFormat
    }

    // The file's seal under the container key, over its text before the mac
    private fun macOf(container: String, key: ByteArray, body: String): ByteArray {
        val macKey = derivedKey(suite, key, NO_SALT, wrapAssociatedData(container, MAC_LABEL))
        try {
            val mac = ByteArray(MAC_BYTES)
            suite.sha256.hmac(macKey).run {
                update(body.encodeToByteArray())
                finish(mac)
            }
            return mac
        } finally {
            macKey.fill(0)
        }
    }

    private fun writeWithPassword(container: String, key: ByteArray, password: CharArray, recoveryWrap: String, nowMillis: Long): String {
        val salt = suite.random.nextBytes(SALT_BYTES)
        check(salt.size == SALT_BYTES) { "the random source gave a salt of another size" }
        val wrapKey = passwordWrapKey(password, salt, iterations)
        return finalizeKeyFileText(container, key, salt, wrapKey, recoveryWrap, nowMillis)
    }

    private suspend fun writeWithPasswordSuspend(container: String, key: ByteArray, password: CharArray, recoveryWrap: String, nowMillis: Long): String {
        val salt = suite.random.nextBytes(SALT_BYTES)
        check(salt.size == SALT_BYTES) { "the random source gave a salt of another size" }
        val wrapKey = passwordWrapKeySuspend(password, salt, iterations)
        return finalizeKeyFileText(container, key, salt, wrapKey, recoveryWrap, nowMillis)
    }

    private fun finalizeKeyFileText(
        container: String,
        key: ByteArray,
        salt: ByteArray,
        wrapKey: ByteArray,
        recoveryWrap: String,
        nowMillis: Long,
    ): String {
        val passwordWrap = try {
            sealPiece(suite, wrapKey, wrapAssociatedData(container, PASSWORD_WRAP), key)
        } finally {
            wrapKey.fill(0)
        }
        val body = "{\"noteelus\":\"$KIND\",\"v\":$VERSION,\"container\":\"$container\"," +
            "\"kdf\":{\"name\":\"$KDF_NAME\",\"iterations\":$iterations,\"salt\":\"${Base64.encode(salt)}\"}," +
            "\"password\":\"${Base64.encode(passwordWrap)}\",\"recovery\":\"$recoveryWrap\",\"changed\":$nowMillis"
        val sealed = "$body$MAC_FIELD${Base64.encode(macOf(container, key, body))}\""
        return "$sealed$CHECK_FIELD${checkOf(sealed)}\"}"
    }

    private fun checkOf(body: String): String = Base64.encode(suite.sha256.digest(body.encodeToByteArray()))

    private fun passwordWrapKey(password: CharArray, salt: ByteArray, iterations: Int): ByteArray {
        val bytes = passwordBytes(suite.normalizer, password)
        try {
            return suite.pbkdf2?.invoke(bytes, salt, iterations, KEY_BYTES)
                ?: pbkdf2HmacSha256(suite.sha256, bytes, salt, iterations, KEY_BYTES)
        } finally {
            bytes.fill(0)
        }
    }

    private suspend fun passwordWrapKeySuspend(password: CharArray, salt: ByteArray, iterations: Int): ByteArray {
        val bytes = passwordBytes(suite.normalizer, password)
        try {
            val asyncKdf = suite.suspendPbkdf2
            return when {
                asyncKdf != null -> asyncKdf(bytes, salt, iterations, KEY_BYTES)
                suite.pbkdf2 != null -> suite.pbkdf2.invoke(bytes, salt, iterations, KEY_BYTES)
                else -> pbkdf2HmacSha256(suite.sha256, bytes, salt, iterations, KEY_BYTES)
            }
        } finally {
            bytes.fill(0)
        }
    }

    // The recovery key is 160 random bits: nothing to slow down. Salt: the container's uuid in UTF-8
    private fun recoveryWrapKey(recoveryKey: RecoveryKey, container: String): ByteArray =
        hkdfSha256(suite.sha256, recoveryKey.bytes(), container.encodeToByteArray(), "noteelus/$PIECE_FORMAT/recovery".encodeToByteArray(), KEY_BYTES)

    private class File(
        val container: String, val iterations: Int, val salt: ByteArray,
        val passwordWrap: ByteArray, val recoveryWrap: ByteArray, val changed: Long,
        // The text the mac covers, and the mac
        val body: String, val mac: ByteArray,
    )

    private sealed interface Read {
        class Whole(val file: File) : Read
        data object Damaged : Read
        data object NewerFormat : Read
    }

    // The check first, then the version, then every field as version 1 writes it
    private fun read(text: String, expectedContainer: String?): Read {
        if (text.length > MAX_KEY_FILE_CHARS) return Read.Damaged
        // A line end added by an editor or a copy is not damage
        val trimmed = text.trimEnd()
        val at = trimmed.lastIndexOf(CHECK_FIELD)
        if (at < 0 || !trimmed.endsWith("\"}")) return Read.Damaged
        val check = trimmed.substring(at + CHECK_FIELD.length, trimmed.length - 2)
        if (checkOf(trimmed.substring(0, at)) != check) return Read.Damaged

        val json = try {
            Json.parseToJsonElement(trimmed) as? JsonObject
        } catch (_: SerializationException) {
            null
        } catch (_: IllegalArgumentException) {
            null
        } ?: return Read.Damaged
        if (json.string("noteelus") != KIND) return Read.Damaged
        val version = json.number("v")?.toIntOrNull() ?: return Read.Damaged
        if (version > VERSION) return Read.NewerFormat
        if (version != VERSION || json.keys != FIELDS) return Read.Damaged

        val kdf = json["kdf"] as? JsonObject ?: return Read.Damaged
        if (kdf.keys != KDF_FIELDS) return Read.Damaged
        // Another function, with a check that holds, is a later app's way to raise the cost
        if ((kdf.string("name") ?: return Read.Damaged) != KDF_NAME) return Read.NewerFormat
        // Read as a long, so that ten billion is a later app's count like any other too large, and
        // bounded both ways before a single round is run: fewer than this app ever writes is damage
        val count = kdf.number("iterations")?.toLongOrNull() ?: return Read.Damaged
        if (count > MAX_ITERATIONS) return Read.NewerFormat
        if (count < leastIterations) return Read.Damaged
        val iterations = count.toInt()
        val salt = kdf.bytes("salt")?.takeIf { it.size in SALT_BYTES..64 } ?: return Read.Damaged

        val container = json.string("container")?.let { uuid -> runCatching { canonicalUuid(uuid) }.getOrNull()?.takeIf { it == uuid } }
            ?: return Read.Damaged
        if (expectedContainer != null && canonicalUuid(expectedContainer) != container) return Read.Damaged
        val changed = json.number("changed")?.toLongOrNull() ?: return Read.Damaged
        val passwordWrap = json.bytes("password") ?: return Read.Damaged
        val recoveryWrap = json.bytes("recovery") ?: return Read.Damaged
        for (wrap in listOf(passwordWrap, recoveryWrap)) {
            if (wrap.isNotEmpty() && (wrap[0].toInt() and 0xFF) > PIECE_FORMAT) return Read.NewerFormat
            if (wrap.size != WRAPPED_BYTES || wrap[0].toInt() != PIECE_FORMAT) return Read.Damaged
        }
        // The mac is the last field before the check, written as this app writes it: what it covers
        // is then everything before it, with no room for a field it does not cover
        val mac = json.bytes("mac")?.takeIf { it.size == MAC_BYTES } ?: return Read.Damaged
        val macAt = trimmed.lastIndexOf(MAC_FIELD, at)
        if (macAt < 0 || trimmed.substring(macAt, at) != "$MAC_FIELD${Base64.encode(mac)}\"") return Read.Damaged
        return Read.Whole(File(container, iterations, salt, passwordWrap, recoveryWrap, changed, trimmed.substring(0, macAt), mac))
    }
}

private fun JsonObject.string(name: String): String? = (this[name] as? JsonPrimitive)?.takeIf { it.isString }?.content

private fun JsonObject.number(name: String): String? = (this[name] as? JsonPrimitive)?.takeIf { !it.isString }?.content

private fun JsonObject.bytes(name: String): ByteArray? = string(name)?.let { text ->
    try {
        Base64.decode(text)
    } catch (_: IllegalArgumentException) {
        null
    }
}
