package com.melanoxy.noteelus.data.services

import com.melanoxy.noteelus.core.notee.NoteeKey
import java.io.File

// The key store of this desktop: a private file on macOS (not the Keychain, see
// MacFileNoteeKeyStore), Windows's data protection on Windows,
// the Secret Service on Linux when secret-tool is there (with encrypted file fallback),
// encrypted Linux file store when secret-tool is absent, and none elsewhere
fun desktopNoteeKeyStore(
    osName: String = System.getProperty("os.name"),
    hasSecretTool: Boolean = isOnThePath("secret-tool"),
    service: String = NOTEE_KEYS_SERVICE,
): NoteeKeyStore {
    val os = osName.lowercase()
    return when {
        os.contains("mac") -> MacFileNoteeKeyStore(service)
        os.contains("win") -> WindowsNoteeKeyStore(service)
        os.contains("linux") && hasSecretTool -> SecretToolNoteeKeyStore(
            service = service,
            fallback = LinuxFileNoteeKeyStore(service = service),
        )
        os.contains("linux") -> LinuxFileNoteeKeyStore(service = service)
        else -> NoNoteeKeyStore
    }
}

// Whether one of the folders of the path holds a program of this name
internal fun isOnThePath(command: String, path: String? = System.getenv("PATH")): Boolean =
    path.orEmpty().split(File.pathSeparator).any { folder ->
        folder.isNotEmpty() && File(folder, command).let { it.isFile && it.canExecute() }
    }

// The keys of a process that must never reach the device's key store, as the self-test, the tests
// and every app a test starts (noteelus.keystore=memory, di/AppModules.desktop.kt): kept in memory
// and gone with the process
class MemoryNoteeKeyStore : NoteeKeyStore {
    private val items = java.util.concurrent.ConcurrentHashMap<String, NoteeKey>()
    override fun keyOf(name: String): NoteeKey? = items[name.lowercase()]
    override fun keys(): List<NoteeKeyInfo> = items.map { NoteeKeyInfo(it.key, it.value.host) }.sortedBy { it.name }
    override fun save(name: String, key: NoteeKey): Boolean {
        items[name.lowercase()] = key
        return true
    }
    override fun delete(name: String) {
        items.remove(name.lowercase())
    }
}
