package com.melanoxy.noteelus.data.services

import java.io.File

// The key store of this desktop: the login Keychain on macOS, Windows's data protection on Windows,
// the Secret Service on Linux when secret-tool is there, and none elsewhere
fun desktopNoteeKeyStore(
    osName: String = System.getProperty("os.name"),
    hasSecretTool: Boolean = isOnThePath("secret-tool"),
    service: String = NOTEE_KEYS_SERVICE,
): NoteeKeyStore {
    val os = osName.lowercase()
    return when {
        os.contains("mac") -> MacKeychainNoteeKeyStore(service)
        os.contains("win") -> WindowsNoteeKeyStore(service)
        os.contains("linux") && hasSecretTool -> SecretToolNoteeKeyStore(service = service)
        else -> NoNoteeKeyStore
    }
}

// Whether one of the folders of the path holds a program of this name
internal fun isOnThePath(command: String, path: String? = System.getenv("PATH")): Boolean =
    path.orEmpty().split(File.pathSeparator).any { folder ->
        folder.isNotEmpty() && File(folder, command).let { it.isFile && it.canExecute() }
    }
