package com.melanoxy.noteelus.core.crypto

import platform.Foundation.NSData

/**
 * Swift-implemented native cryptographic bridge registered at iOS app startup (backed by
 * Apple CryptoKit AES-256-GCM and CommonCrypto PBKDF2-HMAC-SHA-256 over raw byte buffers).
 */
interface IosNativeCryptoBridge {
    fun sealAesGcm(key: NSData, nonce: NSData, associatedData: NSData, plaintext: NSData): NSData?
    fun openAesGcm(key: NSData, nonce: NSData, associatedData: NSData, ciphertextAndTag: NSData): NSData?
    fun pbkdf2HmacSha256(password: NSData, salt: NSData, iterations: Int, length: Int): NSData?
}

object IosNativeCryptoRegistry {
    @kotlin.concurrent.Volatile
    var bridge: IosNativeCryptoBridge? = null
        private set

    fun register(bridge: IosNativeCryptoBridge) {
        this.bridge = bridge
    }
}
