package com.melanoxy.noteelus.data.services

import java.io.File

// Where the desktop app keeps what must survive: attachments and the database
fun appDataDirectory(): File {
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
