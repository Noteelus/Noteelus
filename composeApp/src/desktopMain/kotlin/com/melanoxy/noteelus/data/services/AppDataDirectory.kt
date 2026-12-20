package com.melanoxy.noteelus.data.services

import java.io.File
import java.nio.file.Files

// The self-test (Noteelus --self-test) sets this before anything is opened, so that it works in a
// folder of its own and never reaches the owner's notes. null everywhere else
@Volatile
internal var appDataDirectoryOverride: File? = null

@Volatile
private var cachedDefaultAppDataDir: File? = null

private fun hideDirectoryOnWindows(dir: File) {
    runCatching { Files.setAttribute(dir.toPath(), "dos:hidden", true) }
}

internal fun resolveAppDataDirectory(
    osName: String = System.getProperty("os.name").orEmpty(),
    appDataEnv: String? = System.getenv("APPDATA"),
    userHome: String = System.getProperty("user.home").orEmpty(),
    xdgDataHomeEnv: String? = System.getenv("XDG_DATA_HOME"),
    hideOnWindows: (File) -> Unit = ::hideDirectoryOnWindows,
): File {
    val lowerOs = osName.lowercase()
    val isWindows = lowerOs.contains("win")
    val appDataDir = when {
        isWindows -> appDataEnv?.takeIf { it.isNotBlank() } ?: userHome
        lowerOs.contains("mac") -> "$userHome/Library/Application Support"
        else -> xdgDataHomeEnv?.trim()?.takeIf { it.isNotEmpty() && File(it).isAbsolute } ?: "$userHome/.local/share"
    }
    return File(appDataDir, "Noteelus").apply {
        mkdirs()
        if (isWindows) hideOnWindows(this)
    }
}

// Where the desktop app keeps what must survive: attachments and the database
fun appDataDirectory(): File {
    appDataDirectoryOverride?.let { return it.apply { mkdirs() } }
    cachedDefaultAppDataDir?.takeIf { it.isDirectory }?.let { return it }
    return resolveAppDataDirectory().also { cachedDefaultAppDataDir = it }
}
