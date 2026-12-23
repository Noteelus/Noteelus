package com.melanoxy.noteelus.core.crypto

import com.melanoxy.noteelus.core.crypto.lock.pureSha256
import com.melanoxy.noteelus.core.crypto.lock.secureRandomBytes
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.js.ExperimentalWasmJsInterop
import kotlin.js.JsAny
import kotlin.js.js

@OptIn(ExperimentalWasmJsInterop::class)
private fun jsNormalizeNfc(text: String): String = js("text.normalize('NFC')")

@OptIn(ExperimentalWasmJsInterop::class)
private fun jsNewUint8Array(size: Int): JsAny = js("new Uint8Array(size)")

@OptIn(ExperimentalWasmJsInterop::class)
private fun jsSetUint8(arr: JsAny, index: Int, value: Int): Unit = js("{ arr[index] = value & 0xff; }")

@OptIn(ExperimentalWasmJsInterop::class)
private fun jsGetUint8(arr: JsAny, index: Int): Int = js("arr[index] | 0")

@OptIn(ExperimentalWasmJsInterop::class)
private fun jsDerivePbkdf2Sha256(
    password: JsAny,
    salt: JsAny,
    iterations: Int,
    keyBytes: Int,
    onSuccess: (JsAny) -> Unit,
    onError: (String) -> Unit,
): Unit = js(
    """
    (function() {
        try {
            if (!crypto || !crypto.subtle) {
                onError('Web Crypto SubtleCrypto is unavailable (requires HTTPS or localhost)');
                return;
            }
            crypto.subtle.importKey('raw', password, 'PBKDF2', false, ['deriveBits'])
                .then(function(baseKey) {
                    return crypto.subtle.deriveBits(
                        { name: 'PBKDF2', hash: 'SHA-256', salt: salt, iterations: iterations },
                        baseKey,
                        keyBytes * 8
                    );
                })
                .then(function(bits) {
                    onSuccess(new Uint8Array(bits));
                })
                .catch(function(err) {
                    onError((err && err.message) ? String(err.message) : String(err));
                });
        } catch (e) {
            onError((e && e.message) ? String(e.message) : String(e));
        }
    })()
    """
)

@OptIn(ExperimentalWasmJsInterop::class)
private suspend fun webCryptoPbkdf2Sha256(
    password: ByteArray,
    salt: ByteArray,
    iterations: Int,
    length: Int,
): ByteArray {
    val pwdArr = jsNewUint8Array(password.size)
    for (i in password.indices) jsSetUint8(pwdArr, i, password[i].toInt() and 0xFF)
    val saltArr = jsNewUint8Array(salt.size)
    for (i in salt.indices) jsSetUint8(saltArr, i, salt[i].toInt() and 0xFF)
    return try {
        val resultArr = suspendCancellableCoroutine<JsAny> { cont ->
            jsDerivePbkdf2Sha256(
                password = pwdArr,
                salt = saltArr,
                iterations = iterations,
                keyBytes = length,
                onSuccess = { out -> if (cont.isActive) cont.resume(out) },
                onError = { msg -> if (cont.isActive) cont.resumeWithException(IllegalStateException(msg)) },
            )
        }
        try {
            ByteArray(length) { i -> jsGetUint8(resultArr, i).toByte() }
        } finally {
            for (i in 0 until length) jsSetUint8(resultArr, i, 0)
        }
    } finally {
        for (i in password.indices) jsSetUint8(pwdArr, i, 0)
    }
}

private object WebSha256 : Sha256 {
    override fun digest(data: ByteArray): ByteArray = pureSha256(data)

    override fun hmac(key: ByteArray): Hmac = WebHmacSha256(key)
}

private class WebHmacSha256(key: ByteArray) : Hmac {
    private val ipad = ByteArray(64)
    private val opad = ByteArray(64)
    private var buf = ByteArray(256)
    private var bufLen = 0

    init {
        val blockKey = ByteArray(64)
        if (key.size > 64) {
            pureSha256(key).copyInto(blockKey)
        } else {
            key.copyInto(blockKey)
        }
        for (i in 0 until 64) {
            ipad[i] = (blockKey[i].toInt() xor 0x36).toByte()
            opad[i] = (blockKey[i].toInt() xor 0x5c).toByte()
        }
        blockKey.fill(0)
    }

    override fun update(data: ByteArray, offset: Int, length: Int) {
        if (length <= 0) return
        val needed = bufLen + length
        if (needed > buf.size) {
            val grown = ByteArray(maxOf(needed, buf.size * 2))
            buf.copyInto(grown, 0, 0, bufLen)
            buf.fill(0)
            buf = grown
        }
        data.copyInto(buf, bufLen, offset, offset + length)
        bufLen += length
    }

    override fun finish(output: ByteArray, offset: Int) {
        val inner = ByteArray(64 + bufLen)
        val outer = ByteArray(64 + 32)
        try {
            ipad.copyInto(inner, 0)
            buf.copyInto(inner, 64, 0, bufLen)
            val innerHash = pureSha256(inner)
            opad.copyInto(outer, 0)
            innerHash.copyInto(outer, 64)
            val finalHash = pureSha256(outer)
            finalHash.copyInto(output, offset, 0, 32)
            innerHash.fill(0)
            finalHash.fill(0)
        } finally {
            inner.fill(0)
            outer.fill(0)
            buf.fill(0, 0, bufLen)
            bufLen = 0
        }
    }
}

private val webCipherSuite: CipherSuite by lazy {
    CipherSuite(
        random = RandomSource { count -> secureRandomBytes(count) },
        aesGcm = PortableAesGcm,
        sha256 = WebSha256,
        normalizer = PasswordNormalizer { chars -> jsNormalizeNfc(chars.concatToString()).toCharArray() },
        suspendPbkdf2 = ::webCryptoPbkdf2Sha256,
    )
}

actual fun platformCipherSuite(): CipherSuite? = webCipherSuite
