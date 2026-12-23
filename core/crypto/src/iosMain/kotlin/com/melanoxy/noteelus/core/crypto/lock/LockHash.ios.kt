package com.melanoxy.noteelus.data.lock

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.convert
import kotlinx.cinterop.reinterpret
import kotlinx.cinterop.usePinned
import platform.CoreCrypto.CCKeyDerivationPBKDF
import platform.CoreCrypto.kCCPBKDF2
import platform.CoreCrypto.kCCPRFHmacAlgSHA256
import platform.Security.SecRandomCopyBytes
import platform.Security.kSecRandomDefault

@OptIn(ExperimentalForeignApi::class)
internal actual fun pbkdf2HmacSha256(password: String, salt: ByteArray, iterations: Int, keyBytes: Int): ByteArray {
    val passwordBytes = password.encodeToByteArray()
    val key = ByteArray(keyBytes)
    try {
        salt.usePinned { pinnedSalt ->
            key.usePinned { pinnedKey ->
                val status = CCKeyDerivationPBKDF(
                    kCCPBKDF2,
                    password,
                    passwordBytes.size.convert(),
                    pinnedSalt.addressOf(0).reinterpret(),
                    salt.size.convert(),
                    kCCPRFHmacAlgSHA256,
                    iterations.convert(),
                    pinnedKey.addressOf(0).reinterpret(),
                    keyBytes.convert(),
                )
                check(status == 0) { "CommonCrypto refused the derivation" }
            }
        }
    } finally {
        passwordBytes.fill(0)
    }
    return key
}

@OptIn(ExperimentalForeignApi::class)
internal actual fun secureRandomBytes(count: Int): ByteArray {
    val bytes = ByteArray(count)
    bytes.usePinned { pinned ->
        check(SecRandomCopyBytes(kSecRandomDefault, count.convert(), pinned.addressOf(0)) == 0) { "No random bytes" }
    }
    return bytes
}
