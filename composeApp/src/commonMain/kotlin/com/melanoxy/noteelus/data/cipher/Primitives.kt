package com.melanoxy.noteelus.data.cipher

import kotlin.math.min

// The primitives of the cipher of encrypted containers (docs/design/encrypted-containers.md, §2).
// Each is a small interface, so that a test can pin one, the random source above all, to replay a
// published vector, and keep the others real. The platform gives them: Java's javax.crypto on the
// Mac, Windows and Android; nothing on iOS, which has no public AES-GCM. HKDF and PBKDF2 are written
// here, once, over the platform's HMAC, so that every device turns a password into the same bytes.
// All of it is internal: the app calls ContainerCipher, which never takes a key's bytes or a nonce.

// Bytes from the system's secure random source
internal fun interface RandomSource {
    fun nextBytes(count: Int): ByteArray
}

// AES-256-GCM with a 12-byte nonce and a 16-byte tag, the associated data bound to what it seals.
// A new cipher object for every call: Java refuses to encrypt twice with one key and nonce on the
// same object, and must never be given the chance
internal interface AesGcm {
    // Writes the sealed bytes, inputLength + 16 of them, at output[outputOffset]
    fun seal(
        key: ByteArray, nonce: ByteArray, associatedData: ByteArray,
        input: ByteArray, inputOffset: Int, inputLength: Int, output: ByteArray, outputOffset: Int,
    )

    // Writes the opened bytes, inputLength - 16 of them, at output[outputOffset]. False when the tag
    // is refused: then what the output holds must not be read
    fun open(
        key: ByteArray, nonce: ByteArray, associatedData: ByteArray,
        input: ByteArray, inputOffset: Int, inputLength: Int, output: ByteArray, outputOffset: Int,
    ): Boolean
}

// SHA-256 (FIPS 180-4) and HMAC-SHA-256 (RFC 2104)
internal interface Sha256 {
    fun digest(data: ByteArray): ByteArray

    // An HMAC under one key, fed message after message: each finish starts the next
    fun hmac(key: ByteArray): Hmac
}

internal interface Hmac {
    fun update(data: ByteArray, offset: Int = 0, length: Int = data.size)

    // Writes the 32 bytes of the message fed since the last finish at output[offset]
    fun finish(output: ByteArray, offset: Int = 0)
}

// The password's characters in Unicode's composed form (NFC), so that « é » typed as one character
// or as « e » and its accent gives the same key on every device. Gives a new array the caller wipes
internal fun interface PasswordNormalizer {
    fun nfc(password: CharArray): CharArray
}

internal class CipherSuite(
    val random: RandomSource,
    val aesGcm: AesGcm,
    val sha256: Sha256,
    val normalizer: PasswordNormalizer,
    val suspendPbkdf2: (suspend (password: ByteArray, salt: ByteArray, iterations: Int, length: Int) -> ByteArray)? = null,
)

// This system's primitives, or null where it has none: iOS, whose CommonCrypto has no public GCM
internal expect fun platformCipherSuite(): CipherSuite?

internal const val KEY_BYTES = 32
internal const val NONCE_BYTES = 12
internal const val TAG_BYTES = 16
private const val HASH_BYTES = 32

// HKDF-SHA-256, RFC 5869: extract, then expand to length bytes
internal fun hkdfSha256(sha256: Sha256, ikm: ByteArray, salt: ByteArray, info: ByteArray, length: Int): ByteArray {
    require(length in 1..255 * HASH_BYTES)
    // An absent salt is HashLen zeros (RFC 5869, 2.2)
    val prk = ByteArray(HASH_BYTES)
    sha256.hmac(if (salt.isEmpty()) ByteArray(HASH_BYTES) else salt).run {
        update(ikm)
        finish(prk)
    }
    val okm = ByteArray(length)
    val block = ByteArray(HASH_BYTES)
    try {
        val expand = sha256.hmac(prk)
        var produced = 0
        var counter = 1
        while (produced < length) {
            if (counter > 1) expand.update(block)
            expand.update(info)
            expand.update(byteArrayOf(counter.toByte()))
            expand.finish(block)
            val take = min(HASH_BYTES, length - produced)
            block.copyInto(okm, produced, 0, take)
            produced += take
            counter++
        }
        return okm
    } finally {
        prk.fill(0)
        block.fill(0)
    }
}

// PBKDF2 with HMAC-SHA-256, RFC 8018 5.2, over bytes: the same loop as Java's own
// PBKDF2WithHmacSHA256, which only takes characters and leaves their encoding to the provider
internal fun pbkdf2HmacSha256(sha256: Sha256, password: ByteArray, salt: ByteArray, iterations: Int, length: Int): ByteArray {
    require(iterations >= 1 && length >= 1)
    val prf = sha256.hmac(password)
    val out = ByteArray(length)
    val u = ByteArray(HASH_BYTES)
    val t = ByteArray(HASH_BYTES)
    val index = ByteArray(4)
    try {
        var produced = 0
        var block = 1
        while (produced < length) {
            index[0] = (block ushr 24).toByte()
            index[1] = (block ushr 16).toByte()
            index[2] = (block ushr 8).toByte()
            index[3] = block.toByte()
            prf.update(salt)
            prf.update(index)
            prf.finish(u)
            u.copyInto(t)
            for (round in 1 until iterations) {
                prf.update(u)
                prf.finish(u)
                for (i in 0 until HASH_BYTES) t[i] = (t[i].toInt() xor u[i].toInt()).toByte()
            }
            val take = min(HASH_BYTES, length - produced)
            t.copyInto(out, produced, 0, take)
            produced += take
            block++
        }
        return out
    } finally {
        u.fill(0)
        t.fill(0)
    }
}

// Whether two arrays hold the same bytes, compared whole: the time it takes says nothing of where
// they part, which matters when one of them is a key or a MAC someone is trying to guess
internal fun sameBytes(first: ByteArray, second: ByteArray): Boolean {
    if (first.size != second.size) return false
    var difference = 0
    for (i in first.indices) difference = difference or (first[i].toInt() xor second[i].toInt())
    return difference == 0
}

// The bytes PBKDF2 takes for a password: UTF-8 of its NFC form. No String is made on the way, and
// the copies made here are wiped; the caller wipes the password and the bytes returned
internal fun passwordBytes(normalizer: PasswordNormalizer, password: CharArray): ByteArray {
    val composed = normalizer.nfc(password)
    try {
        return utf8Of(composed)
    } finally {
        composed.fill('\u0000')
    }
}

// UTF-8 of characters, written here so that no String holds them. A lone surrogate, which no
// keyboard types, becomes U+FFFD, the same on every device
internal fun utf8Of(chars: CharArray): ByteArray {
    var size = 0
    var i = 0
    while (i < chars.size) {
        val c = chars[i].code
        size += when {
            c < 0x80 -> 1
            c < 0x800 -> 2
            isPair(chars, i) -> { i++; 4 }
            else -> 3
        }
        i++
    }
    val out = ByteArray(size)
    var o = 0
    i = 0
    while (i < chars.size) {
        var c = chars[i].code
        when {
            c < 0x80 -> out[o++] = c.toByte()
            c < 0x800 -> {
                out[o++] = (0xC0 or (c shr 6)).toByte()
                out[o++] = (0x80 or (c and 0x3F)).toByte()
            }
            isPair(chars, i) -> {
                val point = 0x10000 + ((c - 0xD800) shl 10) + (chars[i + 1].code - 0xDC00)
                out[o++] = (0xF0 or (point shr 18)).toByte()
                out[o++] = (0x80 or ((point shr 12) and 0x3F)).toByte()
                out[o++] = (0x80 or ((point shr 6) and 0x3F)).toByte()
                out[o++] = (0x80 or (point and 0x3F)).toByte()
                i++
            }
            else -> {
                if (c in 0xD800..0xDFFF) c = 0xFFFD
                out[o++] = (0xE0 or (c shr 12)).toByte()
                out[o++] = (0x80 or ((c shr 6) and 0x3F)).toByte()
                out[o++] = (0x80 or (c and 0x3F)).toByte()
            }
        }
        i++
    }
    return out
}

private fun isPair(chars: CharArray, i: Int) =
    chars[i].isHighSurrogate() && i + 1 < chars.size && chars[i + 1].isLowSurrogate()
