package com.melanoxy.noteelus.core.crypto

import com.melanoxy.noteelus.core.crypto.lock.LOCK_ITERATIONS
import com.melanoxy.noteelus.core.crypto.lock.pbkdf2HmacSha256 as lockPbkdf2
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlin.time.measureTime

// The time of the design's count, 600 000 iterations of PBKDF2-HMAC-SHA-256, on this machine: what
// an unlock waits for. Printed for the report; the bound only catches a loop gone very wrong
class PasswordTimingTest {

    @Test
    fun theDesignsCountOnThisMachine() {
        val password = "un mot de passe ordinaire".toCharArray()
        val salt = ByteArray(16) { it.toByte() }
        val bytes = passwordBytes(platform.normalizer, password)
        // Warmed up first, as an app that has run a while is
        repeat(3) { pbkdf2HmacSha256(platform.sha256, bytes, salt, 50_000, 32) }
        var oursBytes = ByteArray(0)
        var javasBytes = ByteArray(0)
        val ours = (1..3).map { measureTime { oursBytes = pbkdf2HmacSha256(platform.sha256, bytes, salt, LOCK_ITERATIONS, 32) }.inWholeMilliseconds }
        val javas = (1..3).map { measureTime { javasBytes = lockPbkdf2(String(password), salt, LOCK_ITERATIONS, 32) }.inWholeMilliseconds }
        // At the design's own count too, the loop written here is Java's
        assertContentEquals(javasBytes, oursBytes)

        val file = realCipher.newKey(CONTAINER, password, 0)
        val unlock = measureTime { assertIs<KeyFileOpening.Opened>(realCipher.openKeyFile(file.keyFile, CONTAINER, password)) }.inWholeMilliseconds
        println(
            "PBKDF2-HMAC-SHA-256, $LOCK_ITERATIONS iterations, ${System.getProperty("os.arch")} Java ${System.getProperty("java.version")}: " +
                "the cipher's loop $ours ms, Java's PBKDF2WithHmacSHA256 (the lock's) $javas ms, a whole unlock of a key file $unlock ms",
        )
        assertTrue(ours.min() < 5_000, "the derivation takes ${ours.min()} ms")
    }
}
