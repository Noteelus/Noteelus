package com.melanoxy.noteelus.feature.capture.data

import com.melanoxy.noteelus.core.platform.AppDiagnostics
import com.melanoxy.noteelus.core.platform.MacLoginItemNative
import com.melanoxy.noteelus.data.mcp.BACKGROUND_ARGUMENT
import com.melanoxy.noteelus.data.mcp.resolveNoteelusExecutablePath
import com.sun.jna.platform.win32.Advapi32Util
import com.sun.jna.platform.win32.WinReg
import java.awt.GraphicsEnvironment
import java.io.File
import java.util.concurrent.TimeUnit

interface MacLoginItemBridge {
    fun isAvailable(): Boolean
    fun isEnabled(): Boolean
    fun setEnabled(enabled: Boolean): Boolean
}

object DefaultMacLoginItemBridge : MacLoginItemBridge {
    override fun isAvailable(): Boolean = MacLoginItemNative.isAvailable()
    override fun isEnabled(): Boolean = MacLoginItemNative.isEnabled()
    override fun setEnabled(enabled: Boolean): Boolean = MacLoginItemNative.setEnabled(enabled)
}

interface WindowsAutoStartRegistryBridge {
    fun isAvailable(): Boolean
    fun isEnabled(): Boolean
    fun setEnabled(commandLine: String): Boolean
    fun clear(): Boolean
}

object DefaultWindowsAutoStartRegistryBridge : WindowsAutoStartRegistryBridge {
    override fun isAvailable(): Boolean =
        System.getProperty("os.name").orEmpty().lowercase().contains("win")

    override fun isEnabled(): Boolean = runCatching {
        Advapi32Util.registryValueExists(
            WinReg.HKEY_CURRENT_USER,
            DesktopAutoStart.WIN_RUN_SUBKEY,
            DesktopAutoStart.WIN_VALUE_NAME,
        )
    }.getOrDefault(false)

    override fun setEnabled(commandLine: String): Boolean = runCatching {
        if (!Advapi32Util.registryKeyExists(WinReg.HKEY_CURRENT_USER, DesktopAutoStart.WIN_RUN_SUBKEY)) {
            Advapi32Util.registryCreateKey(WinReg.HKEY_CURRENT_USER, DesktopAutoStart.WIN_RUN_SUBKEY)
        }
        Advapi32Util.registrySetStringValue(
            WinReg.HKEY_CURRENT_USER,
            DesktopAutoStart.WIN_RUN_SUBKEY,
            DesktopAutoStart.WIN_VALUE_NAME,
            commandLine,
        )
        true
    }.getOrDefault(false)

    override fun clear(): Boolean = runCatching {
        if (Advapi32Util.registryValueExists(
                WinReg.HKEY_CURRENT_USER,
                DesktopAutoStart.WIN_RUN_SUBKEY,
                DesktopAutoStart.WIN_VALUE_NAME,
            )
        ) {
            Advapi32Util.registryDeleteValue(
                WinReg.HKEY_CURRENT_USER,
                DesktopAutoStart.WIN_RUN_SUBKEY,
                DesktopAutoStart.WIN_VALUE_NAME,
            )
        }
        true
    }.getOrDefault(false)
}

enum class DesktopAutoStartOs {
    MAC,
    WINDOWS,
    LINUX,
    OTHER,
}

data class AutoStartCommandResult(
    val exitCode: Int,
    val output: String,
)

/**
 * Manages OS login autostart entries:
 * - macOS 13+ packaged `.app`: native `SMAppService.mainApp` (no legacy LaunchAgent duplicate in System Settings),
 *   automatically migrating and removing any pre-existing `~/Library/LaunchAgents/com.melanoxy.noteelus.autostart.plist`.
 * - macOS 11/12 (or unpackaged dev runs): legacy LaunchAgent plist with `AssociatedBundleIdentifiers`.
 * - Windows: HKCU Run key launching with `--background`.
 * - Linux: XDG `.desktop` autostart entry launching with `--background`.
 */
class DesktopAutoStart(
    private val os: DesktopAutoStartOs = detectOs(),
    private val userHome: File = File(System.getProperty("user.home", ".")),
    private val xdgConfigHomeEnv: String? = System.getenv("XDG_CONFIG_HOME"),
    private val executablePathProvider: () -> String? = ::resolveNoteelusExecutablePath,
    private val environmentEnabled: () -> Boolean = {
        !GraphicsEnvironment.isHeadless() && System.getProperty("noteelus.keystore") != "memory"
    },
    private val commandRunner: (List<String>) -> AutoStartCommandResult = ::runProcessCommand,
    private val macLoginItemBridge: MacLoginItemBridge = DefaultMacLoginItemBridge,
    private val windowsRegistryBridge: WindowsAutoStartRegistryBridge = DefaultWindowsAutoStartRegistryBridge,
) {
    val macLaunchAgentFile: File
        get() = File(userHome, "Library/LaunchAgents/$MAC_AGENT_LABEL.plist")

    val linuxDesktopFile: File
        get() {
            val configHome = xdgConfigHomeEnv?.trim()?.takeIf { it.isNotEmpty() && File(it).isAbsolute }
                ?.let(::File) ?: File(userHome, ".config")
            return File(configHome, "autostart/noteelus.desktop")
        }

    fun isSupported(): Boolean = environmentEnabled() && os != DesktopAutoStartOs.OTHER

    fun isEnabled(): Boolean {
        if (!environmentEnabled()) return false
        return when (os) {
            DesktopAutoStartOs.MAC -> if (macLoginItemBridge.isAvailable()) {
                macLoginItemBridge.isEnabled() || macLaunchAgentFile.isFile
            } else {
                macLaunchAgentFile.isFile
            }
            DesktopAutoStartOs.WINDOWS -> if (windowsRegistryBridge.isAvailable()) {
                windowsRegistryBridge.isEnabled()
            } else {
                val res = commandRunner(listOf("reg.exe", "query", WIN_RUN_KEY, "/v", WIN_VALUE_NAME))
                res.exitCode == 0 && res.output.contains(WIN_VALUE_NAME, ignoreCase = true)
            }
            DesktopAutoStartOs.LINUX -> linuxDesktopFile.isFile
            DesktopAutoStartOs.OTHER -> false
        }
    }

    fun setEnabled(enabled: Boolean): Boolean {
        if (!environmentEnabled()) return false
        return when (os) {
            DesktopAutoStartOs.MAC -> setMacEnabled(enabled)
            DesktopAutoStartOs.WINDOWS -> setWindowsEnabled(enabled)
            DesktopAutoStartOs.LINUX -> setLinuxEnabled(enabled)
            DesktopAutoStartOs.OTHER -> false
        }
    }

    fun syncExecutablePathIfEnabled() {
        if (!environmentEnabled()) return
        if (os == DesktopAutoStartOs.MAC && macLoginItemBridge.isAvailable()) {
            if (macLaunchAgentFile.isFile) {
                val migrated = macLoginItemBridge.isEnabled() || macLoginItemBridge.setEnabled(true)
                if (migrated) {
                    removeLegacyMacLaunchAgent()
                }
            }
            return
        }
        if (isEnabled()) {
            setEnabled(true)
        }
    }

    private fun setMacEnabled(enabled: Boolean): Boolean {
        if (macLoginItemBridge.isAvailable()) {
            if (!enabled) {
                removeLegacyMacLaunchAgent()
                return macLoginItemBridge.setEnabled(false)
            }
            val applied = macLoginItemBridge.setEnabled(true)
            if (applied || macLoginItemBridge.isEnabled()) {
                removeLegacyMacLaunchAgent()
                return true
            }
            return false
        }
        if (!enabled) {
            removeLegacyMacLaunchAgent()
            return !macLaunchAgentFile.exists()
        }
        val exe = executablePathProvider() ?: return false
        return runCatching {
            macLaunchAgentFile.parentFile?.mkdirs()
            val plist = buildString {
                appendLine("""<?xml version="1.0" encoding="UTF-8"?>""")
                appendLine("""<!DOCTYPE plist PUBLIC "-//Apple//DTD PLIST 1.0//EN" "http://www.apple.com/DTDs/PropertyList-1.0.dtd">""")
                appendLine("""<plist version="1.0">""")
                appendLine("<dict>")
                appendLine("    <key>Label</key>")
                appendLine("    <string>$MAC_AGENT_LABEL</string>")
                appendLine("    <key>AssociatedBundleIdentifiers</key>")
                appendLine("    <array>")
                appendLine("        <string>$MAC_BUNDLE_ID</string>")
                appendLine("    </array>")
                appendLine("    <key>ProgramArguments</key>")
                appendLine("    <array>")
                appendLine("        <string>${xmlEscape(exe)}</string>")
                appendLine("        <string>$BACKGROUND_ARGUMENT</string>")
                appendLine("    </array>")
                appendLine("    <key>RunAtLoad</key>")
                appendLine("    <true/>")
                appendLine("    <key>KeepAlive</key>")
                appendLine("    <false/>")
                appendLine("    <key>ProcessType</key>")
                appendLine("    <string>Interactive</string>")
                appendLine("</dict>")
                appendLine("</plist>")
            }
            macLaunchAgentFile.writeText(plist, Charsets.UTF_8)
            true
        }.getOrDefault(false)
    }

    private fun removeLegacyMacLaunchAgent() {
        if (!macLaunchAgentFile.exists()) return
        runCatching {
            commandRunner(listOf("launchctl", "remove", MAC_AGENT_LABEL))
        }
        runCatching {
            macLaunchAgentFile.delete()
        }
    }

    private fun setWindowsEnabled(enabled: Boolean): Boolean {
        if (windowsRegistryBridge.isAvailable()) {
            if (!enabled) return windowsRegistryBridge.clear()
            val exe = executablePathProvider() ?: return false
            return windowsRegistryBridge.setEnabled("\"$exe\" $BACKGROUND_ARGUMENT")
        }
        if (!enabled) {
            commandRunner(listOf("reg.exe", "delete", WIN_RUN_KEY, "/v", WIN_VALUE_NAME, "/f"))
            return true
        }
        val exe = executablePathProvider() ?: return false
        val res = commandRunner(
            listOf(
                "reg.exe",
                "add",
                WIN_RUN_KEY,
                "/v",
                WIN_VALUE_NAME,
                "/t",
                "REG_SZ",
                "/d",
                "\"$exe\" $BACKGROUND_ARGUMENT",
                "/f",
            ),
        )
        return res.exitCode == 0
    }

    private fun setLinuxEnabled(enabled: Boolean): Boolean {
        if (!enabled) {
            runCatching {
                if (linuxDesktopFile.exists()) linuxDesktopFile.delete()
            }
            return !linuxDesktopFile.exists()
        }
        val exe = executablePathProvider() ?: return false
        return runCatching {
            linuxDesktopFile.parentFile?.mkdirs()
            val escapedExe = exe.replace("\\", "\\\\").replace("\"", "\\\"")
            val desktopEntry = buildString {
                appendLine("[Desktop Entry]")
                appendLine("Type=Application")
                appendLine("Name=Noteelus")
                appendLine("Exec=\"$escapedExe\" $BACKGROUND_ARGUMENT")
                appendLine("Icon=noteelus")
                appendLine("Hidden=false")
                appendLine("NoDisplay=false")
                appendLine("X-GNOME-Autostart-enabled=true")
            }
            linuxDesktopFile.writeText(desktopEntry, Charsets.UTF_8)
            true
        }.getOrDefault(false)
    }

    companion object {
        const val MAC_AGENT_LABEL = "com.melanoxy.noteelus.autostart"
        const val MAC_BUNDLE_ID = "com.melanoxy.noteelus"
        const val WIN_RUN_KEY = "HKCU\\Software\\Microsoft\\Windows\\CurrentVersion\\Run"
        const val WIN_RUN_SUBKEY = "Software\\Microsoft\\Windows\\CurrentVersion\\Run"
        const val WIN_VALUE_NAME = "Noteelus"

        fun detectOs(): DesktopAutoStartOs {
            val name = System.getProperty("os.name").orEmpty().lowercase()
            return when {
                "mac" in name -> DesktopAutoStartOs.MAC
                "win" in name -> DesktopAutoStartOs.WINDOWS
                "nux" in name || "nix" in name || "aix" in name -> DesktopAutoStartOs.LINUX
                else -> DesktopAutoStartOs.OTHER
            }
        }
    }
}

private fun xmlEscape(raw: String): String = buildString(raw.length) {
    for (ch in raw) {
        when (ch) {
            '&' -> append("&amp;")
            '<' -> append("&lt;")
            '>' -> append("&gt;")
            '"' -> append("&quot;")
            '\'' -> append("&apos;")
            else -> append(ch)
        }
    }
}

private fun runProcessCommand(command: List<String>): AutoStartCommandResult {
    return try {
        val process = ProcessBuilder(command)
            .redirectErrorStream(true)
            .start()
        val output = process.inputStream.bufferedReader().use { it.readText() }
        val finished = process.waitFor(5, TimeUnit.SECONDS)
        if (!finished) {
            process.destroyForcibly()
            AutoStartCommandResult(-1, output)
        } else {
            AutoStartCommandResult(process.exitValue(), output)
        }
    } catch (t: Throwable) {
        AppDiagnostics.recordError(
            tag = "capture",
            event = "autostart_cmd_failed",
            throwable = t,
            reportToTelemetry = true,
        )
        AutoStartCommandResult(-1, "")
    }
}
