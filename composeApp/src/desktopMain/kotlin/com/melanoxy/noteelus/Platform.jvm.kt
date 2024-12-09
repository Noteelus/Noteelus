package com.melanoxy.noteelus

/*class JVMPlatform: Platform {
    override val name: String = "Java ${System.getProperty("java.version")}"
    override val platformCategory: PlatformCategory = PlatformCategory.DESKTOP
    override val platformOs: PlatformOs = if(System.getProperty("os.name").contains("Mac")) PlatformOs.MAC else PlatformOs.WINDOWS
    override val osVersion: String = System.getProperty("os.version")
    override val model:String = System.getProperty("os.arch")
    override val brand:String = try {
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
}*/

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

) //JVMPlatform()