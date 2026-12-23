package com.melanoxy.noteelus.data.cipher

// None on iOS: CommonCrypto has no public AES-GCM (its CommonCryptor.h has CTR, not GCM) and
// CryptoKit is Swift only. ContainerCipher.onThisSystem() then says NotOnThisSystem, so no primitive
// is ever asked for. Two ways in later, not chosen: a CryptoKit bridge written in Swift in iosApp, or
// AES-CTR with HMAC-SHA-256, which would be a second format
internal actual fun platformCipherSuite(): CipherSuite? = null
