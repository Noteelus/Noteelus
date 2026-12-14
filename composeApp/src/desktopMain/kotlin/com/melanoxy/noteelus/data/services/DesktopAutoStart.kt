package com.melanoxy.noteelus.data.services

import com.melanoxy.noteelus.data.mcp.BACKGROUND_ARGUMENT
import com.melanoxy.noteelus.data.mcp.resolveNoteelusExecutablePath
import java.awt.GraphicsEnvironment
import java.io.File
import java.util.concurrent.TimeUnit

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
 * Manages OS login autostart entries (macOS LaunchAgent, Windows HKCU Run key, Linux XDG .desktop)
 * launching Noteelus with `--background` so it starts silently in the system tray / menu bar.
 */
class DesktopAutoStart(
    private val os: DesktopAutoStartOs = detectOs(),
    private val userHome: File = File(System.getProperty("user.home", ".")),
    private val executablePathProvider: () -> String? = ::resolveNoteelusExecutablePath,
    private val environmentEnabled: () -> Boolean = {
        !GraphicsEnvironment.isHeadless() && System.getProperty("noteelus.keystore") != "memory"
    },
    private val commandRunner: (List<String>) -> AutoStartCommandResult = ::runProcessCommand,
) {
    val macLaunchAgentFile: File
        get() = File(userHome, "Library/LaunchAgents/$MAC_AGENT_LABEL.plist")

    val linuxDesktopFile: File
        get() = File(userHome, ".config/autostart/noteelus.desktop")

    fun isSupported(): Boolean = environmentEnabled() && os != DesktopAutoStartOs.OTHER

    fun isEnabled(): Boolean {
        if (!environmentEnabled()) return false
        return when (os) {
            DesktopAutoStartOs.MAC -> macLaunchAgentFile.isFile
            DesktopAutoStartOs.WINDOWS -> {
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
        if (isEnabled()) {
            setEnabled(true)
        }
    }

    private fun setMacEnabled(enabled: Boolean): Boolean {
        if (!enabled) {
            runCatching {
                if (macLaunchAgentFile.exists()) macLaunchAgentFile.delete()
            }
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

    private fun setWindowsEnabled(enabled: Boolean): Boolean {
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
            val desktopEntry = buildString {
                appendLine("[Desktop Entry]")
                appendLine("Type=Application")
                appendLine("Name=Noteelus")
                appendLine("Exec=\"$exe\" $BACKGROUND_ARGUMENT")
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
        const val WIN_RUN_KEY = "HKCU\\Software\\Microsoft\\Windows\\CurrentVersion\\Run"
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
    } catch (_: Throwable) {
        AutoStartCommandResult(-1, "")
    }
}
