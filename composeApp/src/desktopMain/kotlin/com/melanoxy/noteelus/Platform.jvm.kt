package com.melanoxy.noteelus

actual fun getPlatform(): Platform = Platform(
    name = "Java ${System.getProperty("java.version")}",
    platformCategory = PlatformCategory.DESKTOP,
    platformOs = if(System.getProperty("os.name").contains("Mac")) PlatformOs.MAC else PlatformOs.WINDOWS,
    osVersion = System.getProperty("os.version"),
    model = System.getProperty("os.arch"),
    brand = try {
        if (System.getProperty("os.name").contains("Mac", ignoreCase = true)) {
            "Apple"
        } else if (System.getProperty("os.name").contains("Windows", ignoreCase = true)) {
            // Use WMIC command on Windows to get the manufacturer
            val process = ProcessBuilder("wmic", "computersystem", "get", "manufacturer").start()
            process.inputStream.bufferedReader().useLines { lines ->
                lines.drop(1).firstOrNull()?.trim() ?: "Unknown"
            }
        } else {
            "Unknown"
        }
    } catch (e: Exception) {
        "Unknown"
    }
)
