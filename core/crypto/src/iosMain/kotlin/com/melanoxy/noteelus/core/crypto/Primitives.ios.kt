@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class, kotlinx.cinterop.BetaInteropApi::class)

package com.melanoxy.noteelus.core.crypto

import com.melanoxy.noteelus.core.crypto.lock.secureRandomBytes
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.autoreleasepool
import kotlinx.cinterop.convert
import kotlinx.cinterop.reinterpret
import kotlinx.cinterop.sizeOf
import kotlinx.cinterop.usePinned
import platform.CoreCrypto.CCHmacContext
import platform.CoreCrypto.CCHmacFinal
import platform.CoreCrypto.CCHmacInit
import platform.CoreCrypto.CCHmacUpdate
import platform.CoreCrypto.CCKeyDerivationPBKDF
import platform.CoreCrypto.CC_SHA256
import platform.CoreCrypto.CC_SHA256_DIGEST_LENGTH
import platform.CoreCrypto.kCCHmacAlgSHA256
import platform.CoreCrypto.kCCPBKDF2
import platform.CoreCrypto.kCCPRFHmacAlgSHA256
import platform.CoreCrypto.kCCSuccess
import platform.Foundation.NSData
import platform.Foundation.NSString
import platform.Foundation.create
import platform.Foundation.dataWithBytesNoCopy
import platform.Foundation.precomposedStringWithCanonicalMapping
import platform.posix.memcpy

// iOS primitives: CryptoKit AES-256-GCM and raw-byte CommonCrypto PBKDF2 through IosNativeCryptoBridge
// (with PortableAesGcm / CommonCrypto or pure-Kotlin PBKDF2 fallback when running unit tests without a
// Swift host), CommonCrypto SHA-256/HMAC-SHA-256, SecRandomCopyBytes, and NSString NFC normalization.
actual fun platformCipherSuite(): CipherSuite? = IosCipherSuite.suite

private object IosCipherSuite {
    val suite = CipherSuite(
        random = RandomSource { count -> secureRandomBytes(count) },
        aesGcm = IosAesGcm,
        sha256 = IosSha256,
        normalizer = PasswordNormalizer { password ->
            if (password.all { it.code < 0x80 }) password.copyOf()
            else NSString.create(string = password.concatToString()).precomposedStringWithCanonicalMapping.toCharArray()
        },
        pbkdf2 = ::iosPbkdf2HmacSha256,
    )
}

private inline fun <T> withSliceNSData(bytes: ByteArray, offset: Int, length: Int, block: (NSData) -> T): T {
    if (length == 0) return block(NSData())
    return bytes.usePinned { pinned ->
        block(NSData.dataWithBytesNoCopy(pinned.addressOf(offset), length.toULong(), freeWhenDone = false))
    }
}

private object IosAesGcm : AesGcm {
    override fun seal(
        key: ByteArray,
        nonce: ByteArray,
        associatedData: ByteArray,
        input: ByteArray,
        inputOffset: Int,
        inputLength: Int,
        output: ByteArray,
        outputOffset: Int,
    ) {
        require(key.size == KEY_BYTES && nonce.size == NONCE_BYTES)
        require(inputOffset >= 0 && inputLength >= 0 && inputOffset + inputLength <= input.size)
        require(outputOffset >= 0 && outputOffset + inputLength + TAG_BYTES <= output.size)
        val bridge = IosNativeCryptoRegistry.bridge
        if (bridge == null) {
            PortableAesGcm.seal(key, nonce, associatedData, input, inputOffset, inputLength, output, outputOffset)
            return
        }
        val expectedLength = inputLength + TAG_BYTES
        withSliceNSData(key, 0, key.size) { keyData ->
            withSliceNSData(nonce, 0, nonce.size) { nonceData ->
                withSliceNSData(associatedData, 0, associatedData.size) { aadData ->
                    withSliceNSData(input, inputOffset, inputLength) { plainData ->
                        autoreleasepool {
                            val sealed = bridge.sealAesGcm(keyData, nonceData, aadData, plainData)
                            check(sealed != null && sealed.length.toInt() == expectedLength && sealed.bytes != null) {
                                "AES-GCM seal failed"
                            }
                            output.usePinned { outPin ->
                                memcpy(outPin.addressOf(outputOffset), sealed.bytes, sealed.length)
                            }
                        }
                    }
                }
            }
        }
    }

    override fun open(
        key: ByteArray,
        nonce: ByteArray,
        associatedData: ByteArray,
        input: ByteArray,
        inputOffset: Int,
        inputLength: Int,
        output: ByteArray,
        outputOffset: Int,
    ): Boolean {
        require(key.size == KEY_BYTES && nonce.size == NONCE_BYTES)
        if (inputLength < TAG_BYTES) return false
        val plainLength = inputLength - TAG_BYTES
        require(inputOffset >= 0 && inputLength >= 0 && inputOffset + inputLength <= input.size)
        require(outputOffset >= 0 && outputOffset + plainLength <= output.size)
        val bridge = IosNativeCryptoRegistry.bridge
            ?: return PortableAesGcm.open(key, nonce, associatedData, input, inputOffset, inputLength, output, outputOffset)
        return withSliceNSData(key, 0, key.size) { keyData ->
            withSliceNSData(nonce, 0, nonce.size) { nonceData ->
                withSliceNSData(associatedData, 0, associatedData.size) { aadData ->
                    withSliceNSData(input, inputOffset, inputLength) { sealedData ->
                        autoreleasepool {
                            val opened = bridge.openAesGcm(keyData, nonceData, aadData, sealedData)
                                ?: return@autoreleasepool false
                            if (opened.length.toInt() != plainLength) return@autoreleasepool false
                            if (plainLength > 0) {
                                val src = opened.bytes ?: return@autoreleasepool false
                                output.usePinned { outPin ->
                                    memcpy(outPin.addressOf(outputOffset), src, opened.length)
                                }
                            }
                            true
                        }
                    }
                }
            }
        }
    }
}

private object IosSha256 : Sha256 {
    override fun digest(data: ByteArray): ByteArray {
        val out = ByteArray(CC_SHA256_DIGEST_LENGTH)
        out.usePinned { outPin ->
            if (data.isEmpty()) {
                CC_SHA256(null, 0u, outPin.addressOf(0).reinterpret())
            } else {
                data.usePinned { dataPin ->
                    CC_SHA256(dataPin.addressOf(0), data.size.convert(), outPin.addressOf(0).reinterpret())
                }
            }
        }
        return out
    }

    override fun hmac(key: ByteArray): Hmac = IosHmacSha256(key)
}

private class IosHmacSha256(key: ByteArray) : Hmac {
    private val keyCopy = if (key.isEmpty()) ByteArray(1) else key.copyOf()
    private val keyLen = key.size
    private val ctxBytes = ByteArray(sizeOf<CCHmacContext>().toInt())
    private var initialized = false

    private fun ensureInit() {
        if (initialized) return
        ctxBytes.usePinned { ctxPin ->
            keyCopy.usePinned { keyPin ->
                CCHmacInit(
                    ctxPin.addressOf(0).reinterpret(),
                    kCCHmacAlgSHA256,
                    keyPin.addressOf(0),
                    keyLen.convert(),
                )
            }
        }
        initialized = true
    }

    override fun update(data: ByteArray, offset: Int, length: Int) {
        require(offset >= 0 && length >= 0 && offset + length <= data.size)
        if (length == 0) return
        ensureInit()
        ctxBytes.usePinned { ctxPin ->
            data.usePinned { dataPin ->
                CCHmacUpdate(
                    ctxPin.addressOf(0).reinterpret(),
                    dataPin.addressOf(offset),
                    length.convert(),
                )
            }
        }
    }

    override fun finish(output: ByteArray, offset: Int) {
        require(offset >= 0 && offset + CC_SHA256_DIGEST_LENGTH <= output.size)
        ensureInit()
        try {
            ctxBytes.usePinned { ctxPin ->
                output.usePinned { outPin ->
                    CCHmacFinal(
                        ctxPin.addressOf(0).reinterpret(),
                        outPin.addressOf(offset),
                    )
                }
            }
        } finally {
            ctxBytes.fill(0)
            initialized = false
        }
    }
}

private fun iosPbkdf2HmacSha256(password: ByteArray, salt: ByteArray, iterations: Int, length: Int): ByteArray {
    require(iterations >= 1 && length >= 1)
    val bridge = IosNativeCryptoRegistry.bridge
    if (bridge != null) {
        return withSliceNSData(password, 0, password.size) { pwdData ->
            withSliceNSData(salt, 0, salt.size) { saltData ->
                autoreleasepool {
                    val derived = bridge.pbkdf2HmacSha256(pwdData, saltData, iterations, length)
                    check(derived != null && derived.length.toInt() == length && derived.bytes != null) {
                        "CommonCrypto refused the derivation"
                    }
                    ByteArray(length).also { out ->
                        out.usePinned { outPin ->
                            memcpy(outPin.addressOf(0), derived.bytes, derived.length)
                        }
                    }
                }
            }
        }
    }
    if (password.isNotEmpty() && salt.isNotEmpty()) {
        val text = password.decodeToString()
        if (text.encodeToByteArray().contentEquals(password)) {
            val out = ByteArray(length)
            val status = salt.usePinned { saltPin ->
                out.usePinned { outPin ->
                    CCKeyDerivationPBKDF(
                        kCCPBKDF2,
                        text,
                        password.size.convert(),
                        saltPin.addressOf(0).reinterpret(),
                        salt.size.convert(),
                        kCCPRFHmacAlgSHA256,
                        iterations.convert(),
                        outPin.addressOf(0).reinterpret(),
                        length.convert(),
                    )
                }
            }
            if (status == kCCSuccess) return out
        }
    }
    return pbkdf2HmacSha256(IosSha256, password, salt, iterations, length)
}
