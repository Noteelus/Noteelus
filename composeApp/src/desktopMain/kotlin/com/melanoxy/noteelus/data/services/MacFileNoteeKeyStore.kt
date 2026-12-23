package com.melanoxy.noteelus.data.services

import com.melanoxy.noteelus.core.common.appDataDirectory
import java.io.File
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec
import kotlin.time.Duration.Companion.seconds

// The keys of a Mac: one file per service in the app's data folder, readable by its owner only
// and holding only what MacDeviceProtector made of them.
// Not the login Keychain, the owner's choice of 12 November 2026: the Keychain gives an item back
// only to the program that stored it, and an app without Apple's signature is another program at
// each build, so every update asked for the session's password. What is given up: another program
// run by the same user on this Mac can read the file, where the Keychain would have asked
class MacFileNoteeKeyStore(
    service: String = NOTEE_KEYS_SERVICE,
    protector: DataProtector = MacDeviceProtector(),
    folder: () -> File = ::appDataDirectory,
) : ProtectedFileNoteeKeyStore(service, protector, "keys", isForItsOwnerOnly = true, folder)

// AES-256-GCM under a key made of this Mac's hardware id and the user's name: a copy of the file
// on another Mac, on another account or in a backup read elsewhere holds no key. It keeps nothing
// from a program run by this user on this Mac, which can make the same key.
// The bytes: a version, the 12 bytes of a fresh nonce, then what GCM gives. Each call gives null
// when it fails (no hardware id, a file of another Mac, a changed byte), and throws nothing
class MacDeviceProtector(private val deviceId: () -> String? = ::macDeviceId) : DataProtector {

    // Asked once: it starts a program
    private val key: SecretKeySpec? by lazy {
        val id = deviceId()?.takeIf { it.isNotBlank() } ?: return@lazy null
        val seed = "noteelus keys 1\n$id\n${System.getProperty("user.name").orEmpty()}"
        SecretKeySpec(MessageDigest.getInstance("SHA-256").digest(seed.encodeToByteArray()), "AES")
    }

    override fun protect(plain: ByteArray): ByteArray? = guarded {
        val secret = key ?: return@guarded null
        val nonce = ByteArray(NONCE_SIZE).also { SecureRandom().nextBytes(it) }
        val cipher = Cipher.getInstance(ALGORITHM).apply { init(Cipher.ENCRYPT_MODE, secret, GCMParameterSpec(TAG_BITS, nonce)) }
        byteArrayOf(VERSION) + nonce + cipher.doFinal(plain)
    }

    override fun unprotect(data: ByteArray): ByteArray? = guarded {
        val secret = key ?: return@guarded null
        if (data.size <= 1 + NONCE_SIZE || data[0] != VERSION) return@guarded null
        val cipher = Cipher.getInstance(ALGORITHM).apply { init(Cipher.DECRYPT_MODE, secret, GCMParameterSpec(TAG_BITS, data, 1, NONCE_SIZE)) }
        cipher.doFinal(data, 1 + NONCE_SIZE, data.size - 1 - NONCE_SIZE)
    }

    private inline fun guarded(block: () -> ByteArray?): ByteArray? = try {
        block()
    } catch (_: Exception) {
        null
    } catch (_: Error) {
        null
    }

    private companion object {
        const val VERSION: Byte = 1
        const val NONCE_SIZE = 12
        const val TAG_BITS = 128
        const val ALGORITHM = "AES/GCM/NoPadding"
    }
}

// The hardware id of this Mac (IOPlatformUUID), as ioreg prints it, or null when it cannot be read
fun macDeviceId(runner: CommandRunner = ProcessCommandRunner(5.seconds)): String? =
    macDeviceIdOf(runner.run(listOf("/usr/sbin/ioreg", "-rd1", "-c", "IOPlatformExpertDevice"), "").takeIf { it.exitCode == 0 }?.output.orEmpty())

// The id in what ioreg printed: the line « "IOPlatformUUID" = "…" »
internal fun macDeviceIdOf(output: String): String? =
    Regex("\"IOPlatformUUID\"\\s*=\\s*\"([^\"]+)\"").find(output)?.groupValues?.get(1)
