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

internal val cipher = ContainerCipher(platform)

internal const val CONTAINER = "0b7c9e2a-5d41-4f3e-9a6b-1c2d3e4f5a6b"
internal const val OTHER_CONTAINER = "5e4d3c2b-1a09-4f8e-8d7c-6b5a49382716"
internal const val NOTE = "a7e2c3d4-1111-4222-8333-944455566677"
internal const val OTHER_NOTE = "a7e2c3d4-1111-4222-8333-944455566678"

// Small, so that the tests do not each wait half a second; the timing test measures the real one
internal const val TEST_ITERATIONS = 1_000

internal fun containerKey(container: String = CONTAINER): ContainerKey =
    cipher.newKey(container, "mot de passe".toCharArray(), 0L, TEST_ITERATIONS).key
