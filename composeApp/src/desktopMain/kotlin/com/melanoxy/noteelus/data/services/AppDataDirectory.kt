package com.melanoxy.noteelus.data.services

import java.io.File

// The self-test (Noteelus --self-test) sets this before anything is opened, so that it works in a
// folder of its own and never reaches the owner's notes. null everywhere else
@Volatile
internal var appDataDirectoryOverride: File? = null

// Where the desktop app keeps what must survive: attachments and the database
fun appDataDirectory(): File {
    appDataDirectoryOverride?.let { return it.apply { mkdirs() } }

    val appDataDir = when {
        System.getProperty("os.name").lowercase().contains("win") -> {
            System.getenv("APPDATA")
        }
        System.getProperty("os.name").lowercase().contains("mac") -> {
            System.getProperty("user.home") + "/Library/Application Support"
        }
        else -> {
            System.getProperty("user.home") + "/.local/share"
        }
    }

    return File(appDataDir, "Noteelus").apply {
        mkdirs()
        if (System.getProperty("os.name").lowercase().contains("win")) {
            Runtime.getRuntime().exec("attrib +h \"$absolutePath\"")
        }
    }
}
