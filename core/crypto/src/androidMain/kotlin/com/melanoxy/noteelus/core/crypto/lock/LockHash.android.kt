package com.melanoxy.noteelus.core.crypto.lock

import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

actual fun pbkdf2HmacSha256(password: String, salt: ByteArray, iterations: Int, keyBytes: Int): ByteArray {
    val chars = password.toCharArray()
    val spec = PBEKeySpec(chars, salt, iterations, keyBytes * 8)
    try {
        return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
    } finally {
        // The copies of the password made here do not stay in memory
        spec.clearPassword()
        chars.fill('\u0000')
    }
}

private val random = SecureRandom()

actual fun secureRandomBytes(count: Int): ByteArray = ByteArray(count).also(random::nextBytes)
