package com.melanoxy.noteelus.data.services

import com.melanoxy.noteelus.core.common.appDataDirectory
import com.melanoxy.noteelus.core.notee.NoteeKey
import com.sun.jna.Memory
import com.sun.jna.platform.win32.Crypt32
import com.sun.jna.platform.win32.Kernel32
import com.sun.jna.platform.win32.WinCrypt
import java.io.File
import java.io.FileOutputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.nio.file.attribute.PosixFilePermission
import java.nio.file.attribute.PosixFilePermissions
import kotlin.io.encoding.Base64

// What protects the bytes of a store so that only this user of this system can read them back.
// Each call gives null when it is refused, and throws nothing
interface DataProtector {
    fun protect(plain: ByteArray): ByteArray?
    fun unprotect(data: ByteArray): ByteArray?
}

// The keys of a Windows desktop: one file per service in the app's data folder, holding only what
// Windows's data protection (DPAPI) made of them, which only the same Windows user can read back.
class WindowsNoteeKeyStore(
    service: String = NOTEE_KEYS_SERVICE,
    protector: DataProtector = DpapiProtector,
    folder: () -> File = ::appDataDirectory,
) : ProtectedFileNoteeKeyStore(service, protector, "dpapi", isForItsOwnerOnly = false, folder)

// Keys kept in one file per service, holding only what a DataProtector made of them.
// Nothing readable is ever written. A file that cannot be read back (another user, a copied disk,
// a refused call) holds no key for the app, and is left as it is: a save then fails rather than
// write over the keys it may still hold, so that a passing failure never costs every other key.
// A store that fails keeps nothing, says nothing and throws nothing
open class ProtectedFileNoteeKeyStore(
    internal val service: String,
    private val protector: DataProtector,
    private val extension: String,
    // On a system with file permissions, the file is the user's alone from before its first byte
    private val isForItsOwnerOnly: Boolean,
    folder: () -> File,
) : NoteeKeyStore {

    // Found the first time a key is read or kept: building the store touches no disk
    internal val file by lazy { File(folder(), "$service.$extension") }

    override fun keyOf(name: String): NoteeKey? = synchronized(this) {
        (read() as? Contents.Keys)?.keys?.get(name.lowercase())
    }

    override fun keys(): List<NoteeKeyInfo> = synchronized(this) {
        val keys = (read() as? Contents.Keys)?.keys.orEmpty()
        keys.map { (name, key) -> NoteeKeyInfo(name, key.host) }.sortedBy { it.name }
    }

    override fun save(name: String, key: NoteeKey): Boolean = synchronized(this) {
        val keys = (read() as? Contents.Keys)?.keys ?: return false
        write(keys + (name.lowercase() to key))
    }

    override fun delete(name: String) {
        synchronized(this) {
            val keys = (read() as? Contents.Keys)?.keys ?: return
            if (name.lowercase() in keys) write(keys - name.lowercase())
        }
    }

    private sealed interface Contents {
        class Keys(val keys: Map<String, NoteeKey>) : Contents
        object Unreadable : Contents
    }

    // No file is a store with no key yet; a file that cannot be read back is an unreadable one
    private fun read(): Contents = guarded(Contents.Unreadable) {
        if (!file.exists()) return@guarded Contents.Keys(emptyMap())
        val plain = protector.unprotect(file.readBytes()) ?: return@guarded Contents.Unreadable
        try {
            protectedKeysOf(plain.decodeToString(), service)?.let { Contents.Keys(it) } ?: Contents.Unreadable
        } finally {
            plain.fill(0)
        }
    }

    // The new file is written beside the old one, flushed to the disk, and then takes its place, so
    // that a write cut short, even by a power cut, never leaves half a file, which would hold no key
    // and refuse every later save. The last key gone, the file goes too
    private fun write(keys: Map<String, NoteeKey>): Boolean = guarded(false) {
        if (keys.isEmpty()) return@guarded file.delete() || !file.exists()
        val plain = protectedKeysText(keys, service).encodeToByteArray()
        val data = try {
            protector.protect(plain)
        } finally {
            plain.fill(0)
        } ?: return@guarded false
        file.parentFile.mkdirs()
        val next = File(file.parentFile, file.name + ".new")
        try {
            if (isForItsOwnerOnly) {
                Files.deleteIfExists(next.toPath())
                Files.createFile(next.toPath(), PosixFilePermissions.asFileAttribute(OWNER_ONLY))
            }
            FileOutputStream(next).use { out ->
                out.write(data)
                out.fd.sync()
            }
            Files.move(next.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
            true
        } catch (t: Throwable) {
            runCatching { Files.deleteIfExists(next.toPath()) }
            throw t
        }
    }

    private inline fun <T> guarded(failed: T, block: () -> T): T = try {
        block()
    } catch (_: Exception) {
        failed
    } catch (_: Error) {
        failed
    }
}

private val OWNER_ONLY = setOf(PosixFilePermission.OWNER_READ, PosixFilePermission.OWNER_WRITE)

// The first line of what a store protects: it names the service, so that the file of one service
// put in the place of the other's holds no key for it
private const val PROTECTED_KEYS_HEADER = "noteelus keys 1 "

// The keys of a service as the text its file protects: the header, then one line per key, its name
// in Base64 and the key as noteeKeyText writes it, host and secret
internal fun protectedKeysText(keys: Map<String, NoteeKey>, service: String): String =
    (listOf(PROTECTED_KEYS_HEADER + service) + keys.map { (name, key) -> Base64.encode(name.encodeToByteArray()) + " " + noteeKeyText(key) })
        .joinToString("\n")

// The keys such a text holds, or null when any of it is not what protectedKeysText writes for this
// service: a store never keeps part of a file, as its next save would lose the rest
internal fun protectedKeysOf(text: String, service: String): Map<String, NoteeKey>? {
    val lines = text.split('\n')
    if (lines.first() != PROTECTED_KEYS_HEADER + service) return null
    return lines.drop(1).associate { line ->
        val parts = line.split(' ', limit = 2)
        if (parts.size != 2) return null
        val name = try {
            Base64.decode(parts[0]).decodeToString()
        } catch (_: IllegalArgumentException) {
            return null
        }
        name to (noteeKeyOfText(parts[1]) ?: return null)
    }
}

// Windows's data protection for the current user (CryptProtectData and CryptUnprotectData of
// crypt32). The input blobs are the app's own memory, cleared after the call; the output blob is
// allocated by Windows with LocalAlloc and must be given back with LocalFree, after what it held
// was copied, and cleared when it was the secret. No prompt is ever shown (CRYPTPROTECT_UI_FORBIDDEN).
// Off Windows, or when Windows refuses, each call gives null
object DpapiProtector : DataProtector {

    override fun protect(plain: ByteArray): ByteArray? = call(plain, clearOutput = false) { input, output ->
        Crypt32.INSTANCE.CryptProtectData(input, null, null, null, null, WinCrypt.CRYPTPROTECT_UI_FORBIDDEN, output)
    }

    override fun unprotect(data: ByteArray): ByteArray? = call(data, clearOutput = true) { input, output ->
        Crypt32.INSTANCE.CryptUnprotectData(input, null, null, null, null, WinCrypt.CRYPTPROTECT_UI_FORBIDDEN, output)
    }

    private fun call(
        bytes: ByteArray,
        clearOutput: Boolean,
        crypt: (WinCrypt.DATA_BLOB, WinCrypt.DATA_BLOB) -> Boolean,
    ): ByteArray? = try {
        val input = WinCrypt.DATA_BLOB(bytes)
        val output = WinCrypt.DATA_BLOB()
        try {
            if (!crypt(input, output) || output.pbData == null) null
            else output.pbData.getByteArray(0, output.cbData)
        } finally {
            (input.pbData as? Memory)?.clear()
            output.pbData?.let { buffer ->
                if (clearOutput) buffer.clear(output.cbData.toLong())
                Kernel32.INSTANCE.LocalFree(buffer)
            }
        }
    } catch (_: Exception) {
        null
    } catch (_: Error) {
        null
    }
}
