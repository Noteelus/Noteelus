package com.melanoxy.noteelus.data.cipher

import com.melanoxy.noteelus.data.lock.secureRandomBytes
import java.nio.CharBuffer
import java.security.MessageDigest
import java.text.Normalizer
import javax.crypto.BadPaddingException
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

// The Mac's and Windows's primitives: javax.crypto and java.security, all in java.base, so the
// trimmed Java runtime needs no module more, and none is loaded by a name ProGuard would miss.
// Android has the same file. Java copies a key into its SecretKeySpec and its cipher's state, which
// nothing can wipe: they go with the garbage collector
internal actual fun platformCipherSuite(): CipherSuite? = JvmCipherSuite.suite

private object JvmCipherSuite {
    val suite = CipherSuite(
        random = { count -> secureRandomBytes(count) },
        aesGcm = JvmAesGcm,
        sha256 = JvmSha256,
        normalizer = { password ->
            val text = CharBuffer.wrap(password)
            if (Normalizer.isNormalized(text, Normalizer.Form.NFC)) password.copyOf()
            // Only a password typed in decomposed form comes here: Java gives it back as a String,
            // which cannot be wiped
            else Normalizer.normalize(text, Normalizer.Form.NFC).toCharArray()
        },
    )
}

private const val GCM = "AES/GCM/NoPadding"
private const val HMAC = "HmacSHA256"

private object JvmAesGcm : AesGcm {
    override fun seal(key: ByteArray, nonce: ByteArray, associatedData: ByteArray, input: ByteArray, inputOffset: Int, inputLength: Int, output: ByteArray, outputOffset: Int) {
        val cipher = cipher(Cipher.ENCRYPT_MODE, key, nonce)
        cipher.updateAAD(associatedData)
        cipher.doFinal(input, inputOffset, inputLength, output, outputOffset)
    }

    override fun open(key: ByteArray, nonce: ByteArray, associatedData: ByteArray, input: ByteArray, inputOffset: Int, inputLength: Int, output: ByteArray, outputOffset: Int): Boolean {
        val cipher = cipher(Cipher.DECRYPT_MODE, key, nonce)
        cipher.updateAAD(associatedData)
        return try {
            cipher.doFinal(input, inputOffset, inputLength, output, outputOffset)
            true
        } catch (_: BadPaddingException) {
            // A refused tag: AEADBadTagException, or its parent from a provider that only has that one.
            // With no padding, nothing else throws it
            false
        }
    }

    // AES-256 only: a key of 16 bytes would silently make it AES-128
    private fun cipher(mode: Int, key: ByteArray, nonce: ByteArray): Cipher {
        require(key.size == KEY_BYTES && nonce.size == NONCE_BYTES)
        return Cipher.getInstance(GCM).apply { init(mode, SecretKeySpec(key, "AES"), GCMParameterSpec(TAG_BYTES * 8, nonce)) }
    }
}

private object JvmSha256 : Sha256 {
    override fun digest(data: ByteArray): ByteArray = MessageDigest.getInstance("SHA-256").digest(data)

    override fun hmac(key: ByteArray): Hmac {
        val mac = Mac.getInstance(HMAC)
        // HMAC pads a short key with zeros, so an empty key is the key of one zero byte; Java refuses
        // an empty one
        mac.init(SecretKeySpec(if (key.isEmpty()) ByteArray(1) else key, HMAC))
        return object : Hmac {
            override fun update(data: ByteArray, offset: Int, length: Int) = mac.update(data, offset, length)

            override fun finish(output: ByteArray, offset: Int) {
                mac.doFinal(output, offset)
            }
        }
    }
}
