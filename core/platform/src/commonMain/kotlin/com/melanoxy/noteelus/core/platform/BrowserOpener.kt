package com.melanoxy.noteelus.core.platform

// A web browser installed on this device that can open http/https links from notes.
// id is platform-specific (macOS bundle ID, Android package name, Linux .desktop ID, Windows exe path, iOS scheme key).
data class InstalledBrowser(
    val id: String,
    val displayName: String,
)

// Lists web browsers available on this device and opens a URL in a chosen one.
interface BrowserOpener {
    // Returns the browsers available on this device, sorted by displayName.
    fun installedBrowsers(): List<InstalledBrowser>

    // Opens url in the browser identified by browserId. Returns true if launched, false to fall back to OS default.
    fun openInBrowser(url: String, browserId: String): Boolean
}

object NoOpBrowserOpener : BrowserOpener {
    override fun installedBrowsers(): List<InstalledBrowser> = emptyList()
    override fun openInBrowser(url: String, browserId: String): Boolean = false
}

// Only http/https links are routed to a chosen browser; custom schemes (mailto:, tel:, noteelus:, ...)
// always go to the OS handler.
fun isWebUrl(url: String): Boolean {
    val trimmed = url.trimStart()
    return trimmed.startsWith("http://", ignoreCase = true) ||
        trimmed.startsWith("https://", ignoreCase = true)
}
