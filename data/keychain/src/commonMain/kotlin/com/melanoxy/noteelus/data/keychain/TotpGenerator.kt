package com.melanoxy.noteelus.data.keychain

import kotlin.experimental.and

enum class TotpAlgorithm {
    SHA1,
    SHA256,
    SHA512,
}

data class TotpConfig(
    val secretBase32: String,
    val algorithm: TotpAlgorithm = TotpAlgorithm.SHA1,
    val digits: Int = 6,
    val periodSeconds: Int = 30,
    val issuer: String? = null,
    val account: String? = null,
)

data class TotpCode(
    val code: String,
    val formatted: String,
    val remainingSeconds: Int,
    val periodSeconds: Int,
    val progress: Float,
)

/**
 * Pure-Kotlin RFC 6238 / RFC 4226 TOTP implementation (SHA-1, SHA-256, SHA-512 + Base32 + otpauth URI).
 * Zero platform or third-party crypto dependencies.
 */
object TotpGenerator {

    fun parseTotpInput(raw: String): TotpConfig? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return null
        if (trimmed.startsWith("otpauth://", ignoreCase = true)) {
            return parseOtpAuthUri(trimmed)
        }
        if (decodeBase32(trimmed) == null) return null
        val cleanSecret = normalizeBase32(trimmed)
        if (cleanSecret.isEmpty()) return null
        return TotpConfig(secretBase32 = cleanSecret)
    }

    fun generateTotp(config: TotpConfig, nowEpochSeconds: Long): TotpCode? {
        val key = decodeBase32(config.secretBase32) ?: return null
        if (key.isEmpty()) return null
        val period = config.periodSeconds.coerceIn(5, 300)
        val digits = config.digits.coerceIn(6, 8)
        val counter = Math.floorDiv(nowEpochSeconds, period.toLong())
        val elapsed = Math.floorMod(nowEpochSeconds, period.toLong()).toInt()
        val remaining = (period - elapsed).coerceIn(1, period)

        val msg = ByteArray(8)
        var v = counter
        for (i in 7 downTo 0) {
            msg[i] = (v and 0xffL).toByte()
            v = v ushr 8
        }

        val hash = hmac(config.algorithm, key, msg)
        val offset = (hash.last() and 0x0f).toInt()
        val binary = ((hash[offset].toInt() and 0x7f) shl 24) or
            ((hash[offset + 1].toInt() and 0xff) shl 16) or
            ((hash[offset + 2].toInt() and 0xff) shl 8) or
            (hash[offset + 3].toInt() and 0xff)

        val mod = pow10(digits)
        val otp = (binary % mod).toString().padStart(digits, '0')
        val formatted = if (otp.length == 6) "${otp.substring(0, 3)} ${otp.substring(3)}" else otp
        val progress = remaining.toFloat() / period.toFloat()
        return TotpCode(
            code = otp,
            formatted = formatted,
            remainingSeconds = remaining,
            periodSeconds = period,
            progress = progress,
        )
    }

    fun normalizeBase32(input: String): String =
        input.uppercase().filter { it in 'A'..'Z' || it in '2'..'7' }

    fun decodeBase32(input: String): ByteArray? {
        val cleaned = input.trim().uppercase().replace(" ", "").replace("-", "").trimEnd('=')
        if (cleaned.isEmpty()) return null
        val out = ByteArray((cleaned.length * 5) / 8)
        var buffer = 0
        var bitsLeft = 0
        var count = 0
        for (c in cleaned) {
            val value = when (c) {
                in 'A'..'Z' -> c - 'A'
                in '2'..'7' -> c - '2' + 26
                else -> return null
            }
            buffer = (buffer shl 5) or value
            bitsLeft += 5
            if (bitsLeft >= 8) {
                if (count < out.size) {
                    out[count++] = ((buffer ushr (bitsLeft - 8)) and 0xff).toByte()
                }
                bitsLeft -= 8
            }
        }
        return if (count == out.size) out else out.copyOf(count)
    }

    private fun parseOtpAuthUri(uri: String): TotpConfig? {
        val withoutScheme = uri.substringAfter("://", "")
        val type = withoutScheme.substringBefore('/', "").lowercase()
        if (type != "totp") return null
        val rest = withoutScheme.substringAfter('/', "")
        val labelRaw = rest.substringBefore('?', "")
        val query = rest.substringAfter('?', "")
        if (query.isEmpty()) return null

        val params = mutableMapOf<String, String>()
        for (pair in query.split('&')) {
            if (pair.isEmpty()) continue
            val eq = pair.indexOf('=')
            if (eq <= 0) continue
            val k = percentDecode(pair.substring(0, eq)).lowercase()
            val v = percentDecode(pair.substring(eq + 1))
            params[k] = v
        }
        val secretRaw = params["secret"] ?: return null
        val cleanSecret = normalizeBase32(secretRaw)
        if (decodeBase32(cleanSecret) == null) return null

        val algo = when (params["algorithm"]?.uppercase()) {
            "SHA256" -> TotpAlgorithm.SHA256
            "SHA512" -> TotpAlgorithm.SHA512
            else -> TotpAlgorithm.SHA1
        }
        val digits = params["digits"]?.toIntOrNull()?.takeIf { it in 6..8 } ?: 6
        val period = params["period"]?.toIntOrNull()?.takeIf { it in 5..300 } ?: 30

        val decodedLabel = percentDecode(labelRaw)
        val labelIssuer = decodedLabel.substringBefore(':', "").takeIf { ':' in decodedLabel && it.isNotBlank() }
        val labelAccount = decodedLabel.substringAfter(':', decodedLabel).trim().takeIf { it.isNotBlank() }
        val issuer = params["issuer"]?.takeIf { it.isNotBlank() } ?: labelIssuer

        return TotpConfig(
            secretBase32 = cleanSecret,
            algorithm = algo,
            digits = digits,
            periodSeconds = period,
            issuer = issuer,
            account = labelAccount,
        )
    }

    private fun percentDecode(input: String): String {
        val bytes = ArrayList<Byte>(input.length)
        var i = 0
        while (i < input.length) {
            val c = input[i]
            if (c == '%' && i + 2 < input.length) {
                val hex = input.substring(i + 1, i + 3).toIntOrNull(16)
                if (hex != null) {
                    bytes.add(hex.toByte())
                    i += 3
                    continue
                }
            } else if (c == '+') {
                bytes.add(' '.code.toByte())
                i++
                continue
            }
            for (b in c.toString().encodeToByteArray()) bytes.add(b)
            i++
        }
        return bytes.toByteArray().decodeToString()
    }

    private fun pow10(n: Int): Int {
        var r = 1
        repeat(n) { r *= 10 }
        return r
    }

    private fun hmac(algorithm: TotpAlgorithm, key: ByteArray, data: ByteArray): ByteArray {
        val blockSize = when (algorithm) {
            TotpAlgorithm.SHA1, TotpAlgorithm.SHA256 -> 64
            TotpAlgorithm.SHA512 -> 128
        }
        val hashFn: (ByteArray) -> ByteArray = when (algorithm) {
            TotpAlgorithm.SHA1 -> ::sha1
            TotpAlgorithm.SHA256 -> ::sha256
            TotpAlgorithm.SHA512 -> ::sha512
        }
        val normalizedKey = if (key.size > blockSize) hashFn(key) else key
        val oPad = ByteArray(blockSize) { idx ->
            val b = if (idx < normalizedKey.size) normalizedKey[idx].toInt() else 0
            (b xor 0x5c).toByte()
        }
        val iPad = ByteArray(blockSize) { idx ->
            val b = if (idx < normalizedKey.size) normalizedKey[idx].toInt() else 0
            (b xor 0x36).toByte()
        }
        return hashFn(oPad + hashFn(iPad + data))
    }

    private fun sha1(input: ByteArray): ByteArray {
        val bitLen = input.size.toLong() * 8L
        val paddedLen = ((input.size + 9 + 63) / 64) * 64
        val msg = ByteArray(paddedLen)
        input.copyInto(msg)
        msg[input.size] = 0x80.toByte()
        for (i in 0 until 8) {
            msg[paddedLen - 1 - i] = ((bitLen ushr (i * 8)) and 0xffL).toByte()
        }

        var h0 = 0x67452301
        var h1 = 0xEFCDAB89.toInt()
        var h2 = 0x98BADCFE.toInt()
        var h3 = 0x10325476
        var h4 = 0xC3D2E1F0.toInt()

        val w = IntArray(80)
        var off = 0
        while (off < msg.size) {
            for (i in 0 until 16) {
                val base = off + i * 4
                w[i] = ((msg[base].toInt() and 0xff) shl 24) or
                    ((msg[base + 1].toInt() and 0xff) shl 16) or
                    ((msg[base + 2].toInt() and 0xff) shl 8) or
                    (msg[base + 3].toInt() and 0xff)
            }
            for (i in 16 until 80) {
                w[i] = (w[i - 3] xor w[i - 8] xor w[i - 14] xor w[i - 16]).rotateLeft(1)
            }
            var a = h0; var b = h1; var c = h2; var d = h3; var e = h4
            for (i in 0 until 80) {
                val (f, k) = when (i) {
                    in 0..19 -> ((b and c) or (b.inv() and d)) to 0x5A827999
                    in 20..39 -> (b xor c xor d) to 0x6ED9EBA1
                    in 40..59 -> ((b and c) or (b and d) or (c and d)) to 0x8F1BBCDC.toInt()
                    else -> (b xor c xor d) to 0xCA62C1D6.toInt()
                }
                val temp = a.rotateLeft(5) + f + e + k + w[i]
                e = d; d = c; c = b.rotateLeft(30); b = a; a = temp
            }
            h0 += a; h1 += b; h2 += c; h3 += d; h4 += e
            off += 64
        }
        return intArrayToBytes(intArrayOf(h0, h1, h2, h3, h4))
    }

    private fun sha256(input: ByteArray): ByteArray {
        val k = intArrayOf(
            0x428a2f98, 0x71374491, 0xb5c0fbcf.toInt(), 0xe9b5dba5.toInt(), 0x3956c25b, 0x59f111f1, 0x923f82a4.toInt(), 0xab1c5ed5.toInt(),
            0xd807aa98.toInt(), 0x12835b01, 0x243185be, 0x550c7dc3, 0x72be5d74, 0x80deb1fe.toInt(), 0x9bdc06a7.toInt(), 0xc19bf174.toInt(),
            0xe49b69c1.toInt(), 0xefbe4786.toInt(), 0x0fc19dc6, 0x240ca1cc, 0x2de92c6f, 0x4a7484aa, 0x5cb0a9dc, 0x76f988da,
            0x983e5152.toInt(), 0xa831c66d.toInt(), 0xb00327c8.toInt(), 0xbf597fc7.toInt(), 0xc6e00bf3.toInt(), 0xd5a79147.toInt(), 0x06ca6351, 0x14292967,
            0x27b70a85, 0x2e1b2138, 0x4d2c6dfc, 0x53380d13, 0x650a7354, 0x766a0abb, 0x81c2c92e.toInt(), 0x92722c85.toInt(),
            0xa2bfe8a1.toInt(), 0xa81a664b.toInt(), 0xc24b8b70.toInt(), 0xc76c51a3.toInt(), 0xd192e819.toInt(), 0xd6990624.toInt(), 0xf40e3585.toInt(), 0x106aa070,
            0x19a4c116, 0x1e376c08, 0x2748774c, 0x34b0bcb5, 0x391c0cb3, 0x4ed8aa4a, 0x5b9cca4f, 0x682e6ff3,
            0x748f82ee, 0x78a5636f, 0x84c87814.toInt(), 0x8cc70208.toInt(), 0x90befffa.toInt(), 0xa4506ceb.toInt(), 0xbef9a3f7.toInt(), 0xc67178f2.toInt(),
        )
        val bitLen = input.size.toLong() * 8L
        val paddedLen = ((input.size + 9 + 63) / 64) * 64
        val msg = ByteArray(paddedLen)
        input.copyInto(msg)
        msg[input.size] = 0x80.toByte()
        for (i in 0 until 8) {
            msg[paddedLen - 1 - i] = ((bitLen ushr (i * 8)) and 0xffL).toByte()
        }
        val h = intArrayOf(
            0x6a09e667, 0xbb67ae85.toInt(), 0x3c6ef372, 0xa54ff53a.toInt(),
            0x510e527f, 0x9b05688c.toInt(), 0x1f83d9ab, 0x5be0cd19,
        )
        val w = IntArray(64)
        var off = 0
        while (off < msg.size) {
            for (i in 0 until 16) {
                val base = off + i * 4
                w[i] = ((msg[base].toInt() and 0xff) shl 24) or
                    ((msg[base + 1].toInt() and 0xff) shl 16) or
                    ((msg[base + 2].toInt() and 0xff) shl 8) or
                    (msg[base + 3].toInt() and 0xff)
            }
            for (i in 16 until 64) {
                val s0 = w[i - 15].rotateRight(7) xor w[i - 15].rotateRight(18) xor (w[i - 15] ushr 3)
                val s1 = w[i - 2].rotateRight(17) xor w[i - 2].rotateRight(19) xor (w[i - 2] ushr 10)
                w[i] = w[i - 16] + s0 + w[i - 7] + s1
            }
            var a = h[0]; var b = h[1]; var c = h[2]; var d = h[3]
            var e = h[4]; var f = h[5]; var g = h[6]; var hh = h[7]
            for (i in 0 until 64) {
                val s1 = e.rotateRight(6) xor e.rotateRight(11) xor e.rotateRight(25)
                val ch = (e and f) xor (e.inv() and g)
                val t1 = hh + s1 + ch + k[i] + w[i]
                val s0 = a.rotateRight(2) xor a.rotateRight(13) xor a.rotateRight(22)
                val maj = (a and b) xor (a and c) xor (b and c)
                val t2 = s0 + maj
                hh = g; g = f; f = e; e = d + t1; d = c; c = b; b = a; a = t1 + t2
            }
            h[0] += a; h[1] += b; h[2] += c; h[3] += d
            h[4] += e; h[5] += f; h[6] += g; h[7] += hh
            off += 64
        }
        return intArrayToBytes(h)
    }

    private fun sha512(input: ByteArray): ByteArray {
        val k = longArrayOf(
            0x428a2f98d728ae22L, 0x7137449123ef65cdL, 0xb5c0fbcfec4d3b2fUL.toLong(), 0xe9b5dba58189dbbcUL.toLong(),
            0x3956c25bf348b538L, 0x59f111f1b605d019L, 0x923f82a4af194f9bUL.toLong(), 0xab1c5ed5da6d8118UL.toLong(),
            0xd807aa98a3030242UL.toLong(), 0x12835b0145706fbeL, 0x243185be4ee4b28cL, 0x550c7dc3d5ffb4e2L,
            0x72be5d74f27b896fL, 0x80deb1fe3b1696b1UL.toLong(), 0x9bdc06a725c71235UL.toLong(), 0xc19bf174cf692694UL.toLong(),
            0xe49b69c19ef14ad2UL.toLong(), 0xefbe4786384f25e3UL.toLong(), 0x0fc19dc68b8cd5b5L, 0x240ca1cc77ac9c65L,
            0x2de92c6f592b0275L, 0x4a7484aa6ea6e483L, 0x5cb0a9dcbd41fbd4L, 0x76f988da831153b5L,
            0x983e5152ee66dfabUL.toLong(), 0xa831c66d2db43210UL.toLong(), 0xb00327c898fb213fUL.toLong(), 0xbf597fc7beef0ee4UL.toLong(),
            0xc6e00bf33da88fc2UL.toLong(), 0xd5a79147930aa725UL.toLong(), 0x06ca6351e003826fL, 0x142929670a0e6e70L,
            0x27b70a8546d22ffcL, 0x2e1b21385c26c926L, 0x4d2c6dfc5ac42aedL, 0x53380d139d95b3dfL,
            0x650a73548baf63deL, 0x766a0abb3c77b2a8L, 0x81c2c92e47edaee6UL.toLong(), 0x92722c851482353bUL.toLong(),
            0xa2bfe8a14cf10364UL.toLong(), 0xa81a664bbc423001UL.toLong(), 0xc24b8b70d0f89791UL.toLong(), 0xc76c51a30654be30UL.toLong(),
            0xd192e819d6ef5218UL.toLong(), 0xd69906245565a910UL.toLong(), 0xf40e35855771202aUL.toLong(), 0x106aa07032bbd1b8L,
            0x19a4c116b8d2d0c8L, 0x1e376c085141ab53L, 0x2748774cdf8eeb99L, 0x34b0bcb5e19b48a8L,
            0x391c0cb3c5c95a63L, 0x4ed8aa4ae3418acbL, 0x5b9cca4f7763e373L, 0x682e6ff3d6b2b8a3L,
            0x748f82ee5defb2fcL, 0x78a5636f43172f60L, 0x84c87814a1f0ab72UL.toLong(), 0x8cc702081a6439ecUL.toLong(),
            0x90befffa23631e28UL.toLong(), 0xa4506cebde82bde9UL.toLong(), 0xbef9a3f7b2c67915UL.toLong(), 0xc67178f2e372532bUL.toLong(),
            0xca273eceea26619cUL.toLong(), 0xd186b8c721c0c207UL.toLong(), 0xeada7dd6cde0eb1eUL.toLong(), 0xf57d4f7fee6ed178UL.toLong(),
            0x06f067aa72176fbaL, 0x0a637dc5a2c898a6L, 0x113f9804bef90daeL, 0x1b710b35131c471bL,
            0x28db77f523047d84L, 0x32caab7b40c72493L, 0x3c9ebe0a15c9bebcL, 0x431d67c49c100d4cL,
            0x4cc5d4becb3e42b6L, 0x597f299cfc657e2aL, 0x5fcb6fab3ad6faecL, 0x6c44198c4a475817L,
        )
        val bitLen = input.size.toLong() * 8L
        val paddedLen = ((input.size + 17 + 127) / 128) * 128
        val msg = ByteArray(paddedLen)
        input.copyInto(msg)
        msg[input.size] = 0x80.toByte()
        for (i in 0 until 8) {
            msg[paddedLen - 1 - i] = ((bitLen ushr (i * 8)) and 0xffL).toByte()
        }
        val h = longArrayOf(
            0x6a09e667f3bcc908L, 0xbb67ae8584caa73bUL.toLong(), 0x3c6ef372fe94f82bL, 0xa54ff53a5f1d36f1UL.toLong(),
            0x510e527fade682d1L, 0x9b05688c2b3e6c1fUL.toLong(), 0x1f83d9abfb41bd6bL, 0x5be0cd19137e2179L,
        )
        val w = LongArray(80)
        var off = 0
        while (off < msg.size) {
            for (i in 0 until 16) {
                val base = off + i * 8
                w[i] = ((msg[base].toLong() and 0xff) shl 56) or
                    ((msg[base + 1].toLong() and 0xff) shl 48) or
                    ((msg[base + 2].toLong() and 0xff) shl 40) or
                    ((msg[base + 3].toLong() and 0xff) shl 32) or
                    ((msg[base + 4].toLong() and 0xff) shl 24) or
                    ((msg[base + 5].toLong() and 0xff) shl 16) or
                    ((msg[base + 6].toLong() and 0xff) shl 8) or
                    (msg[base + 7].toLong() and 0xff)
            }
            for (i in 16 until 80) {
                val s0 = w[i - 15].rotateRight(1) xor w[i - 15].rotateRight(8) xor (w[i - 15] ushr 7)
                val s1 = w[i - 2].rotateRight(19) xor w[i - 2].rotateRight(61) xor (w[i - 2] ushr 6)
                w[i] = w[i - 16] + s0 + w[i - 7] + s1
            }
            var a = h[0]; var b = h[1]; var c = h[2]; var d = h[3]
            var e = h[4]; var f = h[5]; var g = h[6]; var hh = h[7]
            for (i in 0 until 80) {
                val s1 = e.rotateRight(14) xor e.rotateRight(18) xor e.rotateRight(41)
                val ch = (e and f) xor (e.inv() and g)
                val t1 = hh + s1 + ch + k[i] + w[i]
                val s0 = a.rotateRight(28) xor a.rotateRight(34) xor a.rotateRight(39)
                val maj = (a and b) xor (a and c) xor (b and c)
                val t2 = s0 + maj
                hh = g; g = f; f = e; e = d + t1; d = c; c = b; b = a; a = t1 + t2
            }
            h[0] += a; h[1] += b; h[2] += c; h[3] += d
            h[4] += e; h[5] += f; h[6] += g; h[7] += hh
            off += 128
        }
        return ByteArray(64).also { out ->
            for (i in h.indices) {
                val v = h[i]
                val base = i * 8
                for (b in 0 until 8) {
                    out[base + b] = ((v ushr ((7 - b) * 8)) and 0xffL).toByte()
                }
            }
        }
    }

    private fun intArrayToBytes(words: IntArray): ByteArray =
        ByteArray(words.size * 4).also { out ->
            for (i in words.indices) {
                val v = words[i]
                val base = i * 4
                out[base] = ((v ushr 24) and 0xff).toByte()
                out[base + 1] = ((v ushr 16) and 0xff).toByte()
                out[base + 2] = ((v ushr 8) and 0xff).toByte()
                out[base + 3] = (v and 0xff).toByte()
            }
        }

    private object Math {
        fun floorDiv(a: Long, b: Long): Long {
            var q = a / b
            if ((a xor b) < 0 && q * b != a) q--
            return q
        }

        fun floorMod(a: Long, b: Long): Long = a - floorDiv(a, b) * b
    }
}
