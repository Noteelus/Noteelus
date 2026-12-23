package com.melanoxy.noteelus.data.services

import platform.Foundation.NSCharacterSet
import platform.Foundation.NSString
import platform.Foundation.NSURL
import platform.Foundation.URLQueryAllowedCharacterSet
import platform.Foundation.stringByAddingPercentEncodingWithAllowedCharacters
import platform.UIKit.UIApplication

// On iOS, Apple does not allow enumerating installed browsers or targeting an arbitrary app for https://.
// We probe a curated list of popular iOS browsers via their custom URL schemes (declared in Info.plist).
class IosBrowserOpener : BrowserOpener {

    private data class KnownIosBrowser(
        val id: String,
        val displayName: String,
        val probeScheme: String,
        val buildUrl: (String) -> String?,
    )

    private val knownBrowsers: List<KnownIosBrowser> = listOf(
        KnownIosBrowser(
            id = "ios.chrome",
            displayName = "Google Chrome",
            probeScheme = "googlechromes://",
            buildUrl = { url -> replaceHttpScheme(url, http = "googlechrome://", https = "googlechromes://") },
        ),
        KnownIosBrowser(
            id = "ios.firefox",
            displayName = "Firefox",
            probeScheme = "firefox://",
            buildUrl = { url -> percentEncode(url)?.let { "firefox://open-url?url=$it" } },
        ),
        KnownIosBrowser(
            id = "ios.brave",
            displayName = "Brave",
            probeScheme = "brave://",
            buildUrl = { url -> percentEncode(url)?.let { "brave://open-url?url=$it" } },
        ),
        KnownIosBrowser(
            id = "ios.edge",
            displayName = "Microsoft Edge",
            probeScheme = "microsoft-edge-https://",
            buildUrl = { url -> replaceHttpScheme(url, http = "microsoft-edge-http://", https = "microsoft-edge-https://") },
        ),
        KnownIosBrowser(
            id = "ios.duckduckgo",
            displayName = "DuckDuckGo",
            probeScheme = "ddgQuickLink://",
            buildUrl = { url -> "ddgQuickLink://$url" },
        ),
        KnownIosBrowser(
            id = "ios.opera",
            displayName = "Opera",
            probeScheme = "opera-https://",
            buildUrl = { url -> replaceHttpScheme(url, http = "opera-http://", https = "opera-https://") },
        ),
        KnownIosBrowser(
            id = "ios.vivaldi",
            displayName = "Vivaldi",
            probeScheme = "vivaldis://",
            buildUrl = { url -> replaceHttpScheme(url, http = "vivaldi://", https = "vivaldis://") },
        ),
    )

    override fun installedBrowsers(): List<InstalledBrowser> {
        val app = UIApplication.sharedApplication
        return knownBrowsers.mapNotNull { browser ->
            val probeUrl = NSURL.URLWithString(browser.probeScheme) ?: return@mapNotNull null
            if (app.canOpenURL(probeUrl)) InstalledBrowser(browser.id, browser.displayName) else null
        }.sortedBy { it.displayName.lowercase() }
    }

    override fun openInBrowser(url: String, browserId: String): Boolean {
        if (!isWebUrl(url) || browserId.isBlank()) return false
        val browser = knownBrowsers.firstOrNull { it.id == browserId } ?: return false
        val target = browser.buildUrl(url) ?: return false
        val nsUrl = NSURL.URLWithString(target) ?: return false
        val app = UIApplication.sharedApplication
        if (!app.canOpenURL(nsUrl)) return false
        app.openURL(nsUrl, options = emptyMap<Any?, Any?>(), completionHandler = null)
        return true
    }

    private fun replaceHttpScheme(url: String, http: String, https: String): String? {
        val trimmed = url.trim()
        return when {
            trimmed.startsWith("https://", ignoreCase = true) -> https + trimmed.substring("https://".length)
            trimmed.startsWith("http://", ignoreCase = true) -> http + trimmed.substring("http://".length)
            else -> null
        }
    }

    @Suppress("CAST_NEVER_SUCCEEDS")
    private fun percentEncode(value: String): String? =
        (value as NSString).stringByAddingPercentEncodingWithAllowedCharacters(
            NSCharacterSet.URLQueryAllowedCharacterSet
        )?.replace("&", "%26")?.replace("=", "%3D")?.replace("+", "%2B")
}
