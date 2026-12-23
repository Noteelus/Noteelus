package com.melanoxy.noteelus.data.lock

import kotlin.io.encoding.Base64

// PBKDF2 with HMAC-SHA-256, done by the platform's own crypto: Java's on the Mac, Windows and
// Android, CommonCrypto on iOS. Slow on purpose, so it runs off the main thread
internal expect fun pbkdf2HmacSha256(password: String, salt: ByteArray, iterations: Int, keyBytes: Int): ByteArray

// Bytes from the system's secure random source
internal expect fun secureRandomBytes(count: Int): ByteArray

// OWASP's count for PBKDF2-HMAC-SHA-256: about half a second on a phone
const val LOCK_ITERATIONS = 600_000

private const val SALT_BYTES = 16
private const val HASH_BYTES = 32
private const val SCHEME = "pbkdf2-sha256"

// What the lock keeps of a password: never the password, only a slow hash of it with a salt drawn
// on this device, so two devices that share a password keep two different hashes
internal class PasswordHash(val iterations: Int, val salt: ByteArray, val hash: ByteArray) {

    fun matches(password: String): Boolean =
        constantTimeEquals(pbkdf2HmacSha256(password, salt, iterations, hash.size), hash)

    // As the key store keeps it: pbkdf2-sha256$600000$salt$hash, both in Base64
    fun encoded(): String = listOf(SCHEME, iterations.toString(), Base64.encode(salt), Base64.encode(hash)).joinToString("$")

    // A message or a log that prints it shows no byte of it
    override fun toString() = "PasswordHash($SCHEME, $iterations)"

    companion object {
        fun of(password: String, iterations: Int = LOCK_ITERATIONS): PasswordHash {
            val salt = secureRandomBytes(SALT_BYTES)
            return PasswordHash(iterations, salt, pbkdf2HmacSha256(password, salt, iterations, HASH_BYTES))
        }

        fun decode(text: String): PasswordHash? {
            val parts = text.split('$')
            if (parts.size != 4 || parts[0] != SCHEME) return null
            val iterations = parts[1].toIntOrNull()?.takeIf { it > 0 } ?: return null
            return try {
                PasswordHash(iterations, Base64.decode(parts[2]), Base64.decode(parts[3]))
            } catch (_: IllegalArgumentException) {
                null
            }
        }
    }
}

// Takes as long whatever byte differs, so the time of a wrong try says nothing of the hash
private fun constantTimeEquals(a: ByteArray, b: ByteArray): Boolean {
    if (a.size != b.size) return false
    var difference = 0
    for (i in a.indices) difference = difference or (a[i].toInt() xor b[i].toInt())
    return difference == 0
}
