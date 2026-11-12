package com.melanoxy.noteelus.selftest

import com.melanoxy.noteelus.data.cipher.CipherAvailability
import com.melanoxy.noteelus.data.cipher.ContainerCipher
import com.melanoxy.noteelus.data.cipher.FileOpening
import com.melanoxy.noteelus.data.cipher.KeyFileOpening
import com.melanoxy.noteelus.data.cipher.PieceKind
import com.melanoxy.noteelus.data.cipher.PieceOpening
import com.melanoxy.noteelus.data.cipher.RecoveryKey
import com.melanoxy.noteelus.data.cipher.RecoveryKeyReading
import com.melanoxy.noteelus.data.cipher.platformCipherSuite
import com.melanoxy.noteelus.data.lock.LOCK_ITERATIONS
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.UUID
import kotlin.random.Random
import kotlin.time.measureTime

// The cipher of encrypted containers as the shrunk build and its small Java runtime run it: the
// AES-256-GCM vector of the GCM specification (McGrew and Viega, test case 16), a key file made and
// opened by its password and its recovery key (PBKDF2, HKDF, SHA-256 and the JSON reader), a note's
// head sealed, opened, and refused in a body's place, and a 200 KiB file streamed both ways. Then the
// design's count once, timed: what an unlock waits for on this machine, Windows's report included
internal fun containerCipher(): String {
    val cipher = when (val availability = ContainerCipher.onThisSystem()) {
        is CipherAvailability.Available -> availability.cipher
        CipherAvailability.NotOnThisSystem -> error("no container cipher on this system")
    }
    val gcm = checkNotNull(platformCipherSuite()).aesGcm
    val key16 = hex("feffe9928665731c6d6a8f9467308308feffe9928665731c6d6a8f9467308308")
    val plain16 = hex("d9313225f88406e5a55909c5aff5269a86a7a9531534f7da2e4c303d8a318a721c3c0c95956809532fcf0e2449a6b525b16aedf5aa0de657ba637b39")
    val sealed16 = ByteArray(plain16.size + 16)
    gcm.seal(key16, hex("cafebabefacedbaddecaf888"), hex("feedfacedeadbeeffeedfacedeadbeefabaddad2"), plain16, 0, plain16.size, sealed16, 0)
    check(sealed16.toHex().endsWith("c5f61e6393ba7a0abcc9f662" + "76fc6ece0f4e1768cddf8853bb2d551b")) { "AES-256-GCM does not give the published vector" }

    val container = UUID.randomUUID().toString()
    val password = "self-test été".toCharArray()
    val made = cipher.newKey(container, password, System.currentTimeMillis(), iterations = 1_000)
    val key = (cipher.openKeyFile(made.keyFile, container, password) as? KeyFileOpening.Opened)?.key ?: error("the key file does not open with its password")
    val typed = RecoveryKey.read(made.recoveryKey.formatted()) as? RecoveryKeyReading.Read ?: error("the recovery key does not read back")
    check(cipher.openKeyFile(made.keyFile, container, typed.key) is KeyFileOpening.Opened) { "the key file does not open with its recovery key" }
    check(cipher.openKeyFile(made.keyFile, container, "wrong".toCharArray()) == KeyFileOpening.Wrong) { "a wrong password is not told apart" }

    val note = UUID.randomUUID().toString()
    val head = "{\"title\":\"Coffre\"}".encodeToByteArray()
    val sealed = cipher.seal(key, PieceKind.NoteHead, note, head)
    check((cipher.open(key, PieceKind.NoteHead, note, sealed) as? PieceOpening.Opened)?.bytes?.contentEquals(head) == true) { "a note's head does not open" }
    check(cipher.open(key, PieceKind.NoteBody, note, sealed) == PieceOpening.Damaged) { "a head opens in a body's place" }

    val file = Random(200).nextBytes(200 * 1024)
    val sealedFile = ByteArrayOutputStream().also { cipher.sealFile(key, note, ByteArrayInputStream(file)::read, it::write) }.toByteArray()
    val opened = ByteArrayOutputStream()
    check(cipher.openFile(key, note, ByteArrayInputStream(sealedFile)::read, opened::write) is FileOpening.Opened && opened.toByteArray().contentEquals(file)) {
        "a 200 KiB file does not come back"
    }
    key.wipe()

    val unlock = cipher.newKey(container, password, 0)
    val millis = measureTime { check(cipher.openKeyFile(unlock.keyFile, container, password) is KeyFileOpening.Opened) { "the design's count does not open" } }.inWholeMilliseconds
    unlock.key.wipe()
    password.fill('\u0000')
    return "the GCM vector, a key file by password and recovery key, a note's head, a 200 KiB file sealed in ${sealedFile.size} bytes; " +
        "an unlock at $LOCK_ITERATIONS iterations takes $millis ms here"
}

private fun hex(text: String) = ByteArray(text.length / 2) { i -> text.substring(2 * i, 2 * i + 2).toInt(16).toByte() }

private fun ByteArray.toHex() = joinToString("") { (it.toInt() and 0xFF).toString(16).padStart(2, '0') }
