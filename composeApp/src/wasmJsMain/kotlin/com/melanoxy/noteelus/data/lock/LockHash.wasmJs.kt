package com.melanoxy.noteelus.data.lock

import kotlin.js.ExperimentalWasmJsInterop
import kotlin.js.JsAny
import kotlin.js.js
import kotlin.math.min

@OptIn(ExperimentalWasmJsInterop::class)
private fun jsRandomBytes(count: Int): JsAny = js(
    "(function() { var a = new Uint8Array(count); crypto.getRandomValues(a); return a; })()"
)

@OptIn(ExperimentalWasmJsInterop::class)
private fun jsGetByte(arr: JsAny, index: Int): Int = js("arr[index] | 0")

@OptIn(ExperimentalWasmJsInterop::class)
internal actual fun secureRandomBytes(count: Int): ByteArray {
    val arr = jsRandomBytes(count)
    return ByteArray(count) { i -> jsGetByte(arr, i).toByte() }
}

// Pure-Kotlin RFC 8018 PBKDF2-HMAC-SHA-256 fallback for synchronous AppLock hashing on Web.
internal actual fun pbkdf2HmacSha256(
    password: String,
    salt: ByteArray,
    iterations: Int,
    keyBytes: Int,
): ByteArray {
    val pwd = password.encodeToByteArray()
    val out = ByteArray(keyBytes)
    val u = ByteArray(32)
    val t = ByteArray(32)
    val index = ByteArray(4)
    try {
        var produced = 0
        var block = 1
        while (produced < keyBytes) {
            index[0] = (block ushr 24).toByte()
            index[1] = (block ushr 16).toByte()
            index[2] = (block ushr 8).toByte()
            index[3] = block.toByte()
            hmacSha256(pwd, salt + index, u)
            u.copyInto(t)
            for (r in 1 until iterations) {
                hmacSha256(pwd, u, u)
                for (i in 0 until 32) t[i] = (t[i].toInt() xor u[i].toInt()).toByte()
            }
            val take = min(32, keyBytes - produced)
            t.copyInto(out, produced, 0, take)
            produced += take
            block++
        }
        return out
    } finally {
        pwd.fill(0)
        u.fill(0)
        t.fill(0)
    }
}

private val SHA256_K = intArrayOf(
    0x428a2f98, 0x71374491, 0xb5c0fbcf.toInt(), 0xe9b5dba5.toInt(), 0x3956c25b, 0x59f111f1, 0x923f82a4.toInt(), 0xab1c5ed5.toInt(),
    0xd807aa98.toInt(), 0x12835b01, 0x243185be, 0x550c7dc3, 0x72be5d74, 0x80deb1fe.toInt(), 0x9bdc06a7.toInt(), 0xc19bf174.toInt(),
    0xe49b69c1.toInt(), 0xefbe4786.toInt(), 0x0fc19dc6, 0x240ca1cc, 0x2de92c6f, 0x4a7484aa, 0x5cb0a9dc, 0x76f988da,
    0x983e5152.toInt(), 0xa831c66d.toInt(), 0xb00327c8.toInt(), 0xbf597fc7.toInt(), 0xc6e00bf3.toInt(), 0xd5a79147.toInt(), 0x06ca6351, 0x14292967,
    0x27b70a85, 0x2e1b2138, 0x4d2c6dfc, 0x53380d13, 0x650a7354, 0x766a0abb, 0x81c2c92e.toInt(), 0x92722c85.toInt(),
    0xa2bfe8a1.toInt(), 0xa81a664b.toInt(), 0xc24b8b70.toInt(), 0xc76c51a3.toInt(), 0xd192e819.toInt(), 0xd6990624.toInt(), 0xf40e3585.toInt(), 0x106aa070,
    0x19a4c116, 0x1e376c08, 0x2748774c, 0x34b0bcb5, 0x391c0cb3, 0x4ed8aa4a, 0x5b9cca4f, 0x682e6ff3,
    0x748f82ee, 0x78a5636f, 0x84c87814.toInt(), 0x8cc70208.toInt(), 0x90befffa.toInt(), 0xa4506ceb.toInt(), 0xbef9a3f7.toInt(), 0xc67178f2.toInt(),
)

internal fun pureSha256(data: ByteArray, out: ByteArray = ByteArray(32)): ByteArray {
    var h0 = 0x6a09e667
    var h1 = 0xbb67ae85.toInt()
    var h2 = 0x3c6ef372
    var h3 = 0xa54ff53a.toInt()
    var h4 = 0x510e527f
    var h5 = 0x9b05688c.toInt()
    var h6 = 0x1f83d9ab
    var h7 = 0x5be0cd19

    val bitLen = data.size.toLong() * 8L
    val padLen = ((56 - ((data.size + 1) % 64)) + 64) % 64
    val totalLen = data.size + 1 + padLen + 8
    val msg = ByteArray(totalLen)
    data.copyInto(msg)
    msg[data.size] = 0x80.toByte()
    for (i in 0 until 8) {
        msg[totalLen - 1 - i] = ((bitLen ushr (i * 8)) and 0xFFL).toByte()
    }
    val w = IntArray(64)
    var off = 0
    while (off < totalLen) {
        for (i in 0 until 16) {
            val idx = off + i * 4
            w[i] = ((msg[idx].toInt() and 0xFF) shl 24) or
                ((msg[idx + 1].toInt() and 0xFF) shl 16) or
                ((msg[idx + 2].toInt() and 0xFF) shl 8) or
                (msg[idx + 3].toInt() and 0xFF)
        }
        for (i in 16 until 64) {
            val s0 = w[i - 15].rotateRight(7) xor w[i - 15].rotateRight(18) xor (w[i - 15] ushr 3)
            val s1 = w[i - 2].rotateRight(17) xor w[i - 2].rotateRight(19) xor (w[i - 2] ushr 10)
            w[i] = w[i - 16] + s0 + w[i - 7] + s1
        }
        var a = h0; var b = h1; var c = h2; var d = h3
        var e = h4; var f = h5; var g = h6; var h = h7
        for (i in 0 until 64) {
            val s1 = e.rotateRight(6) xor e.rotateRight(11) xor e.rotateRight(25)
            val ch = (e and f) xor (e.inv() and g)
            val t1 = h + s1 + ch + SHA256_K[i] + w[i]
            val s0 = a.rotateRight(2) xor a.rotateRight(13) xor a.rotateRight(22)
            val maj = (a and b) xor (a and c) xor (b and c)
            val t2 = s0 + maj
            h = g; g = f; f = e; e = d + t1
            d = c; c = b; b = a; a = t1 + t2
        }
        h0 += a; h1 += b; h2 += c; h3 += d
        h4 += e; h5 += f; h6 += g; h7 += h
        off += 64
    }
    val hs = intArrayOf(h0, h1, h2, h3, h4, h5, h6, h7)
    for (i in 0 until 8) {
        val v = hs[i]
        out[i * 4] = (v ushr 24).toByte()
        out[i * 4 + 1] = (v ushr 16).toByte()
        out[i * 4 + 2] = (v ushr 8).toByte()
        out[i * 4 + 3] = v.toByte()
    }
    return out
}

private fun hmacSha256(key: ByteArray, message: ByteArray, out: ByteArray) {
    val blockKey = ByteArray(64)
    if (key.size > 64) {
        pureSha256(key).copyInto(blockKey)
    } else {
        key.copyInto(blockKey)
    }
    val inner = ByteArray(64 + message.size)
    val outer = ByteArray(64 + 32)
    for (i in 0 until 64) {
        inner[i] = (blockKey[i].toInt() xor 0x36).toByte()
        outer[i] = (blockKey[i].toInt() xor 0x5c).toByte()
    }
    message.copyInto(inner, 64)
    pureSha256(inner).copyInto(outer, 64)
    pureSha256(outer, out)
}
