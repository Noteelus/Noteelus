package com.melanoxy.noteelus.core.common

import com.sun.jna.platform.win32.Advapi32Util
import com.sun.jna.platform.win32.WinReg

private fun readWindowsSystemManufacturer(): String? =
    Advapi32Util.registryGetStringValue(
        WinReg.HKEY_LOCAL_MACHINE,
        "HARDWARE\\DESCRIPTION\\System\\BIOS",
        "SystemManufacturer",
    )

internal fun buildDesktopPlatform(
    javaVersion: String = System.getProperty("java.version").orEmpty(),
    osName: String = System.getProperty("os.name").orEmpty(),
    osVersion: String = System.getProperty("os.version").orEmpty(),
    osArch: String = System.getProperty("os.arch").orEmpty(),
    windowsManufacturerProvider: () -> String? = ::readWindowsSystemManufacturer,
): Platform {
    val isMac = osName.contains("Mac", ignoreCase = true)
    val isWindows = osName.contains("Windows", ignoreCase = true)
    val brand = when {
        isMac -> "Apple"
        isWindows -> runCatching { windowsManufacturerProvider()?.trim() }
            .getOrNull()
            ?.takeIf { it.isNotEmpty() }
            ?: "Unknown"
        else -> "Unknown"
    }
    return Platform(
        name = "Java $javaVersion",
        platformCategory = PlatformCategory.DESKTOP,
        platformOs = if (isMac) PlatformOs.MAC else PlatformOs.WINDOWS,
        osVersion = osVersion,
        model = osArch,
        brand = brand,
    )
}

private val cachedPlatform: Platform by lazy { buildDesktopPlatform() }

actual fun getPlatform(): Platform = cachedPlatform
