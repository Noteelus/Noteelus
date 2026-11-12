package com.melanoxy.noteelus.data.cipher

import com.melanoxy.noteelus.data.lock.LOCK_ITERATIONS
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
//    "password":"…","recovery":"…","changed":<millis>,"check":"…"}      (on one line)
//
// password and recovery are the container key sealed as a piece (format byte, nonce, ciphertext and
// tag), under PBKDF2 of the password and under HKDF of the recovery key. check is the SHA-256 of the
// file's text from its « { » to the comma before "check", in UTF-8: a rule that never changes with
// v, so that any version tells a damaged file from a wrong password before it reads anything else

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
private const val PASSWORD_WRAP = "key-password"
private const val RECOVERY_WRAP = "key-recovery"
private const val SALT_BYTES = 16
private const val WRAPPED_BYTES = PIECE_OVERHEAD + KEY_BYTES

// Above it the unlock would hang for minutes; a count raised this far is a later app's
internal const val MAX_ITERATIONS = 10_000_000

private val FIELDS = setOf("noteelus", "v", "container", "kdf", "password", "recovery", "changed", "check")
private val KDF_FIELDS = setOf("name", "iterations", "salt")

internal class KeyFiles(private val suite: CipherSuite) {

    fun make(containerUuid: String, password: CharArray, nowMillis: Long, iterations: Int = LOCK_ITERATIONS): NewContainerKey {
        require(iterations in 1..MAX_ITERATIONS)
        val container = canonicalUuid(containerUuid)
        val key = suite.random.nextBytes(KEY_BYTES)
        check(key.size == KEY_BYTES) { "the random source gave a key of another size" }
        val recovery = RecoveryKey.random(suite.random)
        val recoveryWrapKey = recoveryWrapKey(recovery, container)
        val recoveryWrap = try {
            sealPiece(suite, recoveryWrapKey, wrapAssociatedData(container, RECOVERY_WRAP), key)
        } finally {
            recoveryWrapKey.fill(0)
        }
        val text = writeWithPassword(container, key, password, Base64.encode(recoveryWrap), nowMillis, iterations)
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
            return opening(file.container, openPiece(suite, wrapKey, wrapAssociatedData(file.container, PASSWORD_WRAP), file.passwordWrap))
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
            return opening(file.container, openPiece(suite, wrapKey, wrapAssociatedData(file.container, RECOVERY_WRAP), file.recoveryWrap))
        } finally {
            wrapKey.fill(0)
        }
    }

    // The current password opens the key, a new salt and the new password wrap it again; the
    // recovery wrap is kept byte for byte. Only the key file changes, no note is sealed again
    fun changePassword(keyFile: String, containerUuid: String, current: CharArray, newPassword: CharArray, nowMillis: Long, iterations: Int = LOCK_ITERATIONS): KeyFileChange =
        rewrapped(keyFile, open(keyFile, containerUuid, current), newPassword, nowMillis, iterations)

    // The recovery key opens it, and a new password is chosen; the recovery key stays the same
    fun resetPassword(keyFile: String, containerUuid: String, recoveryKey: RecoveryKey, newPassword: CharArray, nowMillis: Long, iterations: Int = LOCK_ITERATIONS): KeyFileChange =
        rewrapped(keyFile, open(keyFile, containerUuid, recoveryKey), newPassword, nowMillis, iterations)

    fun facts(keyFile: String): KeyFileFacts = when (val read = read(keyFile, expectedContainer = null)) {
        is Read.Whole -> KeyFileFacts.Whole(read.file.container, read.file.changed, read.file.iterations)
        Read.Damaged -> KeyFileFacts.Damaged
        Read.NewerFormat -> KeyFileFacts.NewerFormat
    }

    private fun rewrapped(keyFile: String, opening: KeyFileOpening, newPassword: CharArray, nowMillis: Long, iterations: Int): KeyFileChange {
        require(iterations in 1..MAX_ITERATIONS)
        val key = when (opening) {
            is KeyFileOpening.Opened -> opening.key
            KeyFileOpening.Wrong -> return KeyFileChange.Wrong
            KeyFileOpening.Damaged -> return KeyFileChange.Damaged
            KeyFileOpening.NewerFormat -> return KeyFileChange.NewerFormat
        }
        // Read again only for its recovery wrap: the file opened a moment ago, so it is whole
        val file = (read(keyFile, key.containerUuid) as Read.Whole).file
        val text = key.withBytes { writeWithPassword(key.containerUuid, it, newPassword, Base64.encode(file.recoveryWrap), nowMillis, iterations) }
        return KeyFileChange.Changed(text, key)
    }

    private fun opening(container: String, opened: PieceOpening): KeyFileOpening = when (opened) {
        is PieceOpening.Opened -> KeyFileOpening.Opened(ContainerKey(container, opened.bytes))
        // The check held, so the wrap is as written: only the password or the key can be wrong
        PieceOpening.Damaged -> KeyFileOpening.Wrong
        PieceOpening.NewerFormat -> KeyFileOpening.NewerFormat
    }

    private fun writeWithPassword(container: String, key: ByteArray, password: CharArray, recoveryWrap: String, nowMillis: Long, iterations: Int): String {
        val salt = suite.random.nextBytes(SALT_BYTES)
        check(salt.size == SALT_BYTES) { "the random source gave a salt of another size" }
        val wrapKey = passwordWrapKey(password, salt, iterations)
        val passwordWrap = try {
            sealPiece(suite, wrapKey, wrapAssociatedData(container, PASSWORD_WRAP), key)
        } finally {
            wrapKey.fill(0)
        }
        val body = "{\"noteelus\":\"$KIND\",\"v\":$VERSION,\"container\":\"$container\"," +
            "\"kdf\":{\"name\":\"$KDF_NAME\",\"iterations\":$iterations,\"salt\":\"${Base64.encode(salt)}\"}," +
            "\"password\":\"${Base64.encode(passwordWrap)}\",\"recovery\":\"$recoveryWrap\",\"changed\":$nowMillis"
        return "$body$CHECK_FIELD${checkOf(body)}\"}"
    }

    private fun checkOf(body: String): String = Base64.encode(suite.sha256.digest(body.encodeToByteArray()))

    private fun passwordWrapKey(password: CharArray, salt: ByteArray, iterations: Int): ByteArray {
        val bytes = passwordBytes(suite.normalizer, password)
        try {
            return pbkdf2HmacSha256(suite.sha256, bytes, salt, iterations, KEY_BYTES)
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
    )

    private sealed interface Read {
        class Whole(val file: File) : Read
        data object Damaged : Read
        data object NewerFormat : Read
    }

    // The check first, then the version, then every field as version 1 writes it
    private fun read(text: String, expectedContainer: String?): Read {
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
        val iterations = kdf.number("iterations")?.toIntOrNull()?.takeIf { it >= 1 } ?: return Read.Damaged
        if (iterations > MAX_ITERATIONS) return Read.NewerFormat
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
        return Read.Whole(File(container, iterations, salt, passwordWrap, recoveryWrap, changed))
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
