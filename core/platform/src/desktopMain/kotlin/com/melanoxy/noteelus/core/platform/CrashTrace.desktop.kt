package com.melanoxy.noteelus.data.services

actual fun crashSystemSummary(): String {
    val osName = System.getProperty("os.name")?.takeIf { it.isNotBlank() } ?: "Desktop"
    val osVersion = System.getProperty("os.version")?.takeIf { it.isNotBlank() }
    val arch = System.getProperty("os.arch")?.takeIf { it.isNotBlank() }
    val javaVersion = System.getProperty("java.version")?.takeIf { it.isNotBlank() }
    val osPart = listOfNotNull(osName, osVersion).joinToString(" ")
    val archPart = arch?.let { " ($it)" }.orEmpty()
    val javaPart = javaVersion?.let { ", Java $it" }.orEmpty()
    return "$osPart$archPart$javaPart"
}
