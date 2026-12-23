package com.melanoxy.noteelus.core.platform

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri

// Discovers installed web browsers via PackageManager and opens http/https links in a chosen package.
class AndroidBrowserOpener(private val context: Context) : BrowserOpener {

    override fun installedBrowsers(): List<InstalledBrowser> = runCatching {
        val pm = context.packageManager
        val probe = Intent(Intent.ACTION_VIEW, Uri.parse("https://example.com")).apply {
            addCategory(Intent.CATEGORY_BROWSABLE)
        }
        val resolved = pm.queryIntentActivities(probe, PackageManager.MATCH_ALL)
        val byPackage = LinkedHashMap<String, InstalledBrowser>()
        val ownPackage = context.packageName
        for (info in resolved) {
            val pkg = info.activityInfo?.packageName ?: continue
            if (pkg == ownPackage || pkg in byPackage) continue
            val label = info.loadLabel(pm)?.toString()?.trim().orEmpty().ifEmpty { pkg }
            byPackage[pkg] = InstalledBrowser(id = pkg, displayName = label)
        }
        byPackage.values.sortedBy { it.displayName.lowercase() }
    }.getOrDefault(emptyList())

    override fun openInBrowser(url: String, browserId: String): Boolean {
        if (!isWebUrl(url) || browserId.isBlank()) return false
        return runCatching {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                setPackage(browserId)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }
}
