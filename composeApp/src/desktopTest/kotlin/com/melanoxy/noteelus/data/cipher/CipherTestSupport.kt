package com.melanoxy.noteelus.data.cipher

// What the cipher's tests share: this machine's primitives, and a random source a test can pin

internal val platform: CipherSuite = checkNotNull(platformCipherSuite()) { "no cipher on this system" }

internal fun hex(text: String): ByteArray {
    val clean = text.filterNot { it.isWhitespace() }
    return ByteArray(clean.length / 2) { i -> clean.substring(2 * i, 2 * i + 2).toInt(16).toByte() }
}

internal fun ByteArray.toHex(): String = joinToString("") { (it.toInt() and 0xFF).toString(16).padStart(2, '0') }

// The platform's primitives, with a random source that gives the bytes asked for, in order
internal fun pinnedSuite(vararg draws: ByteArray): CipherSuite {
    val queue = ArrayDeque(draws.toList())
    return CipherSuite(
        random = { count -> queue.removeFirst().also { check(it.size == count) { "asked $count bytes, pinned ${it.size}" } } },
        aesGcm = platform.aesGcm,
        sha256 = platform.sha256,
        normalizer = platform.normalizer,
    )
}

// Small, so that the tests do not each wait half a second; the timing test measures the real one.
// Only a test has a cipher with another count than the design's
internal const val TEST_ITERATIONS = 1_000

internal val cipher = ContainerCipher(platform, TEST_ITERATIONS)

// The app's own, at 600 000 iterations
internal val realCipher = ContainerCipher(platform)

internal const val CONTAINER = "0b7c9e2a-5d41-4f3e-9a6b-1c2d3e4f5a6b"
internal const val OTHER_CONTAINER = "5e4d3c2b-1a09-4f8e-8d7c-6b5a49382716"
internal const val NOTE = "a7e2c3d4-1111-4222-8333-944455566677"
internal const val OTHER_NOTE = "a7e2c3d4-1111-4222-8333-944455566678"

internal fun containerKey(container: String = CONTAINER): ContainerKey =
    cipher.newKey(container, "mot de passe".toCharArray(), 0L).key

// What opening a key file costs besides PBKDF2: HKDF's two HMACs for the mac's key, and the mac
internal const val MAC_ROUNDS = 3L

// A copy of the key's bytes, which only the tests ever look at
internal fun ContainerKey.bytes(): ByteArray = withBytes { it.copyOf() }

// A sink in memory that counts how often the cipher threw it away
internal class TestSink : OpenedFileSink {
    private val written = java.io.ByteArrayOutputStream()
    var discards = 0
        private set

    override fun write(buffer: ByteArray, offset: Int, length: Int) = written.write(buffer, offset, length)

    override fun discard() {
        discards++
        written.reset()
    }

    fun bytes(): ByteArray = written.toByteArray()
}

// The platform's primitives, remembering every key handed to AES-GCM and to HMAC: the arrays
// themselves, to see whether they were wiped, and what each held when it was used
internal class SpySuite {
    val aesKeys = mutableListOf<Pair<ByteArray, ByteArray>>()
    val hmacKeys = mutableListOf<Pair<ByteArray, ByteArray>>()
    var hmacRounds = 0L
        private set

    val suite = CipherSuite(
        random = platform.random,
        aesGcm = object : AesGcm {
            override fun seal(key: ByteArray, nonce: ByteArray, associatedData: ByteArray, input: ByteArray, inputOffset: Int, inputLength: Int, output: ByteArray, outputOffset: Int) {
                aesKeys += key to key.copyOf()
                platform.aesGcm.seal(key, nonce, associatedData, input, inputOffset, inputLength, output, outputOffset)
            }

            override fun open(key: ByteArray, nonce: ByteArray, associatedData: ByteArray, input: ByteArray, inputOffset: Int, inputLength: Int, output: ByteArray, outputOffset: Int): Boolean {
                aesKeys += key to key.copyOf()
                return platform.aesGcm.open(key, nonce, associatedData, input, inputOffset, inputLength, output, outputOffset)
            }
        },
        sha256 = object : Sha256 {
            override fun digest(data: ByteArray) = platform.sha256.digest(data)

            override fun hmac(key: ByteArray): Hmac {
                hmacKeys += key to key.copyOf()
                val real = platform.sha256.hmac(key)
                return object : Hmac {
                    override fun update(data: ByteArray, offset: Int, length: Int) = real.update(data, offset, length)

                    override fun finish(output: ByteArray, offset: Int) {
                        hmacRounds++
                        real.finish(output, offset)
                    }
                }
            }
        },
        normalizer = platform.normalizer,
    )
}
