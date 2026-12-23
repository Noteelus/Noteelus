package com.melanoxy.noteelus.data.services

import com.melanoxy.noteelus.core.common.PlatformOs
import com.melanoxy.noteelus.core.common.getPlatform
import java.io.File
import java.util.concurrent.TimeUnit

// Discovers installed web browsers and opens http/https links in a chosen one on macOS, Windows, and Linux.
class DesktopBrowserOpener : BrowserOpener {

    override fun installedBrowsers(): List<InstalledBrowser> =
        if (isLinuxHost()) discoverLinuxBrowsers()
        else when (getPlatform().platformOs) {
            PlatformOs.MAC -> discoverMacOsBrowsers()
            PlatformOs.WINDOWS -> discoverWindowsBrowsers()
            else -> emptyList()
        }

    override fun openInBrowser(url: String, browserId: String): Boolean {
        if (!isWebUrl(url) || browserId.isBlank()) return false
        return if (isLinuxHost()) openOnLinux(url, browserId)
        else when (getPlatform().platformOs) {
            PlatformOs.MAC -> openOnMacOs(url, browserId)
            PlatformOs.WINDOWS -> openOnWindows(url, browserId)
            else -> false
        }
    }

    private fun isLinuxHost(): Boolean =
        System.getProperty("os.name").orEmpty().lowercase().contains("linux")

    private fun openOnMacOs(url: String, bundleId: String): Boolean = runCatching {
        val process = ProcessBuilder("open", "-b", bundleId, url)
            .redirectOutput(ProcessBuilder.Redirect.DISCARD)
            .redirectError(ProcessBuilder.Redirect.DISCARD)
            .start()
        monitorBrowserLaunch(process, url)
        true
    }.getOrDefault(false)

    private fun openOnWindows(url: String, exePath: String): Boolean = runCatching {
        val exe = File(exePath)
        if (!exe.isFile) return false
        ProcessBuilder(exe.absolutePath, url)
            .redirectOutput(ProcessBuilder.Redirect.DISCARD)
            .redirectError(ProcessBuilder.Redirect.DISCARD)
            .start()
        true
    }.getOrDefault(false)

    private fun openOnLinux(url: String, desktopId: String): Boolean = runCatching {
        val process = ProcessBuilder("gtk-launch", desktopId, url)
            .redirectOutput(ProcessBuilder.Redirect.DISCARD)
            .redirectError(ProcessBuilder.Redirect.DISCARD)
            .start()
        monitorBrowserLaunch(process, url)
        true
    }.getOrElse {
        runCatching {
            ProcessBuilder("xdg-open", url)
                .redirectOutput(ProcessBuilder.Redirect.DISCARD)
                .redirectError(ProcessBuilder.Redirect.DISCARD)
                .start()
            true
        }.getOrDefault(false)
    }

    private fun monitorBrowserLaunch(process: Process, url: String) {
        Thread({
            val failed = runCatching {
                process.waitFor(5, TimeUnit.SECONDS) && process.exitValue() != 0
            }.getOrDefault(false)
            if (failed) {
                val browsed = runCatching {
                    if (java.awt.Desktop.isDesktopSupported() && java.awt.Desktop.getDesktop().isSupported(java.awt.Desktop.Action.BROWSE)) {
                        java.awt.Desktop.getDesktop().browse(java.net.URI(url))
                        true
                    } else false
                }.getOrDefault(false)
                if (!browsed && isLinuxHost()) {
                    runCatching {
                        ProcessBuilder("xdg-open", url)
                            .redirectOutput(ProcessBuilder.Redirect.DISCARD)
                            .redirectError(ProcessBuilder.Redirect.DISCARD)
                            .start()
                    }
                }
            }
        }, "noteelus-open-browser").apply {
            isDaemon = true
            start()
        }
    }

    companion object {
        // JXA script querying macOS LaunchServices (NSWorkspace) for all apps able to open https URLs.
        private const val MACOS_DISCOVERY_JXA =
            """ObjC.import("AppKit"); """ +
                """var urls = $.NSWorkspace.sharedWorkspace.URLsForApplicationsToOpenURL($.NSURL.URLWithString("https://example.com")); """ +
                """var out = []; """ +
                """for (var i = 0; i < urls.count; i++) { """ +
                """var u = urls.objectAtIndex(i); """ +
                """var b = $.NSBundle.bundleWithURL(u); """ +
                """var id = b.bundleIdentifier; """ +
                """if (!id || id.isNil()) continue; """ +
                """var n = b.objectForInfoDictionaryKey("CFBundleDisplayName"); """ +
                """if (!n || n.isNil()) n = b.objectForInfoDictionaryKey("CFBundleName"); """ +
                """var name = (n && !n.isNil()) ? ObjC.unwrap(n) : ObjC.unwrap(u.lastPathComponent).replace(/\.app$/, ""); """ +
                """out.push(ObjC.unwrap(id) + "\t" + name); """ +
                """} out.join("\n");"""

        internal fun discoverMacOsBrowsers(): List<InstalledBrowser> {
            val output = runCommandCapture(listOf("osascript", "-l", "JavaScript", "-e", MACOS_DISCOVERY_JXA))
            return parseMacOsJxaOutput(output)
        }

        internal fun parseMacOsJxaOutput(output: String?): List<InstalledBrowser> {
            if (output.isNullOrBlank()) return emptyList()
            val byId = LinkedHashMap<String, InstalledBrowser>()
            output.lineSequence().forEach { line ->
                val tab = line.indexOf('\t')
                if (tab <= 0) return@forEach
                val id = line.substring(0, tab).trim()
                val name = line.substring(tab + 1).trim()
                if (id.isNotEmpty() && name.isNotEmpty() && id !in byId) {
                    byId[id] = InstalledBrowser(id = id, displayName = name)
                }
            }
            return byId.values.sortedBy { it.displayName.lowercase() }
        }

        internal fun discoverWindowsBrowsers(): List<InstalledBrowser> {
            val roots = listOf(
                "HKLM\\SOFTWARE\\Clients\\StartMenuInternet",
                "HKCU\\SOFTWARE\\Clients\\StartMenuInternet",
            )
            val combined = roots.mapNotNull { root ->
                runCommandCapture(listOf("reg", "query", root, "/s"))
            }.joinToString("\n")
            return parseWindowsRegistryOutput(combined) { File(it).isFile }
        }

        internal fun parseWindowsRegistryOutput(
            output: String?,
            fileExists: (String) -> Boolean = { true },
        ): List<InstalledBrowser> {
            if (output.isNullOrBlank()) return emptyList()
            val namesByKey = LinkedHashMap<String, String>()
            val exeByKey = LinkedHashMap<String, String>()
            var currentKey: String? = null
            var currentSubPath: String? = null

            val marker = "\\Clients\\StartMenuInternet\\"
            for (rawLine in output.lineSequence()) {
                val line = rawLine.trim()
                if (line.isEmpty()) continue
                val markerIdx = line.indexOf(marker, ignoreCase = true)
                if (markerIdx >= 0 && (line.startsWith("HKEY_", ignoreCase = true) || line.startsWith("HK", ignoreCase = true))) {
                    val rest = line.substring(markerIdx + marker.length)
                    val slashIdx = rest.indexOf('\\')
                    if (slashIdx < 0) {
                        currentKey = rest.trim()
                        currentSubPath = ""
                    } else {
                        currentKey = rest.substring(0, slashIdx).trim()
                        currentSubPath = rest.substring(slashIdx + 1).trim().lowercase()
                    }
                    continue
                }
                val key = currentKey ?: continue
                if (!line.startsWith("(Default)", ignoreCase = true)) continue
                val regSzIdx = line.indexOf("REG_SZ", ignoreCase = true)
                if (regSzIdx < 0) continue
                val value = line.substring(regSzIdx + "REG_SZ".length).trim()
                if (value.isEmpty()) continue
                when (currentSubPath) {
                    "" -> namesByKey.putIfAbsent(key, value)
                    "shell\\open\\command" -> {
                        val exe = extractWindowsExePath(value)
                        if (exe != null && fileExists(exe)) {
                            exeByKey.putIfAbsent(key, exe)
                        }
                    }
                }
            }

            val byExeLower = LinkedHashMap<String, InstalledBrowser>()
            for ((key, exe) in exeByKey) {
                val name = namesByKey[key] ?: File(exe).nameWithoutExtension
                val norm = exe.lowercase()
                if (norm !in byExeLower) {
                    byExeLower[norm] = InstalledBrowser(id = exe, displayName = name)
                }
            }
            return byExeLower.values.sortedBy { it.displayName.lowercase() }
        }

        internal fun extractWindowsExePath(command: String): String? {
            val trimmed = command.trim()
            if (trimmed.isEmpty()) return null
            return if (trimmed.startsWith("\"")) {
                val endQuote = trimmed.indexOf('"', 1)
                if (endQuote > 1) trimmed.substring(1, endQuote) else null
            } else {
                val exeIdx = trimmed.indexOf(".exe", ignoreCase = true)
                if (exeIdx > 0) trimmed.substring(0, exeIdx + 4) else trimmed.substringBefore(' ')
            }
        }

        internal fun discoverLinuxBrowsers(
            xdgDataHomeEnv: String? = System.getenv("XDG_DATA_HOME"),
        ): List<InstalledBrowser> {
            val home = System.getProperty("user.home").orEmpty()
            val xdgApps = xdgDataHomeEnv?.trim()?.takeIf { it.isNotEmpty() && File(it).isAbsolute }
                ?.let { File(it, "applications") }
            val dirs = listOfNotNull(
                xdgApps,
                home.takeIf { it.isNotBlank() }?.let { File(it, ".local/share/applications") },
                home.takeIf { it.isNotBlank() }?.let { File(it, ".local/share/flatpak/exports/share/applications") },
                File("/usr/local/share/applications"),
                File("/usr/share/applications"),
                File("/var/lib/flatpak/exports/share/applications"),
            )
            val byId = LinkedHashMap<String, InstalledBrowser>()
            for (dir in dirs) {
                if (!dir.isDirectory) continue
                val files = dir.listFiles { f -> f.isFile && f.name.endsWith(".desktop") } ?: continue
                for (file in files) {
                    if (file.name in byId) continue
                    val content = runCatching { file.readText() }.getOrNull() ?: continue
                    val parsed = parseLinuxDesktopEntry(file.name, content) ?: continue
                    byId[parsed.id] = parsed
                }
            }
            return byId.values.sortedBy { it.displayName.lowercase() }
        }

        internal fun parseLinuxDesktopEntry(fileName: String, content: String): InstalledBrowser? {
            var inDesktopEntry = false
            var name: String? = null
            var noDisplay = false
            var hidden = false
            var handlesHttps = false

            for (rawLine in content.lineSequence()) {
                val line = rawLine.trim()
                if (line.isEmpty() || line.startsWith("#")) continue
                if (line.startsWith("[")) {
                    inDesktopEntry = line == "[Desktop Entry]"
                    continue
                }
                if (!inDesktopEntry) continue
                when {
                    line.startsWith("Name=") && name == null -> name = line.substringAfter("Name=").trim()
                    line.equals("NoDisplay=true", ignoreCase = true) -> noDisplay = true
                    line.equals("Hidden=true", ignoreCase = true) -> hidden = true
                    line.startsWith("MimeType=") -> {
                        val mimes = line.substringAfter("MimeType=").split(';')
                        if (mimes.any { it.equals("x-scheme-handler/https", ignoreCase = true) }) {
                            handlesHttps = true
                        }
                    }
                }
            }
            if (!handlesHttps || noDisplay || hidden || name.isNullOrBlank()) return null
            return InstalledBrowser(id = fileName, displayName = name)
        }

        private fun runCommandCapture(command: List<String>): String? = runCatching {
            val process = ProcessBuilder(command)
                .redirectErrorStream(false)
                .start()
            val out = process.inputStream.bufferedReader().use { it.readText() }
            if (!process.waitFor(5, TimeUnit.SECONDS)) {
                process.destroyForcibly()
                return null
            }
            if (process.exitValue() == 0) out else null
        }.getOrNull()
    }
}
