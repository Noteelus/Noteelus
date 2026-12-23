package com.melanoxy.noteelus.core.platform

import com.melanoxy.noteelus.core.common.appDataDirectory
import java.io.File
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

// Encrypted file keystore for Linux desktops: mirrors MacFileNoteeKeyStore so Noteelus keeps
// API keys, Drive OAuth tokens, AppLock state, and LAN rooms reliably even when secret-tool
// or a Secret Service daemon (GNOME Keyring / KWallet) is unavailable or headless.
class LinuxFileNoteeKeyStore(
    service: String = NOTEE_KEYS_SERVICE,
    protector: DataProtector = LinuxDeviceProtector(),
    folder: () -> File = ::appDataDirectory,
) : ProtectedFileNoteeKeyStore(service, protector, "keys", isForItsOwnerOnly = true, folder)

// AES-256-GCM under a key derived from this Linux machine's ID and user name.
// Each call returns null on failure and throws nothing.
class LinuxDeviceProtector(private val deviceId: () -> String? = ::linuxDeviceId) : DataProtector {

    private val key: SecretKeySpec? by lazy {
        val id = deviceId()?.takeIf { it.isNotBlank() } ?: return@lazy null
        val seed = "noteelus keys 1\n$id\n${System.getProperty("user.name").orEmpty()}"
        SecretKeySpec(MessageDigest.getInstance("SHA-256").digest(seed.encodeToByteArray()), "AES")
    }

    override fun protect(plain: ByteArray): ByteArray? = guarded {
        val secret = key ?: return@guarded null
        val nonce = ByteArray(NONCE_SIZE).also { SecureRandom().nextBytes(it) }
        val cipher = Cipher.getInstance(ALGORITHM).apply {
            init(Cipher.ENCRYPT_MODE, secret, GCMParameterSpec(TAG_BITS, nonce))
        }
        byteArrayOf(VERSION) + nonce + cipher.doFinal(plain)
    }

    override fun unprotect(data: ByteArray): ByteArray? = guarded {
        val secret = key ?: return@guarded null
        if (data.size <= 1 + NONCE_SIZE || data[0] != VERSION) return@guarded null
        val cipher = Cipher.getInstance(ALGORITHM).apply {
            init(Cipher.DECRYPT_MODE, secret, GCMParameterSpec(TAG_BITS, data, 1, NONCE_SIZE))
        }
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

private val LINUX_MACHINE_ID_PATHS = listOf(
    "/etc/machine-id",
    "/var/lib/dbus/machine-id",
    "/sys/class/dmi/id/product_uuid",
)

// Reads a stable per-machine identifier on Linux, returning null if none is readable.
fun linuxDeviceId(paths: List<String> = LINUX_MACHINE_ID_PATHS): String? {
    for (path in paths) {
        val id = runCatching {
            val file = File(path)
            if (file.isFile && file.canRead()) {
                file.readLines(Charsets.UTF_8).firstOrNull()?.trim()?.takeIf { it.isNotEmpty() }
            } else {
                null
            }
        }.getOrNull()
        if (id != null) return id
    }
    return null
}
