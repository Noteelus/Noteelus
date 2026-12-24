package com.melanoxy.noteelus.feature.capture.data

import java.awt.GraphicsEnvironment
import java.io.File

class DesktopTrayController(
    private val platform: DesktopCapturePlatform,
    private val isMacOs: Boolean,
) {
    @Volatile
    private var installed = false

    val isInstalled: Boolean get() = installed

    fun syncEnabled(
        enabled: Boolean,
        openLabel: String,
        settingsLabel: String,
        quitLabel: String,
        onAction: (TrayEventAction) -> Unit,
    ) {
        if (GraphicsEnvironment.isHeadless() || System.getProperty("noteelus.keystore") == "memory") return
        if (!enabled) {
            if (installed) {
                platform.destroyTray()
                installed = false
            }
            return
        }
        if (installed) return

        val normalRes = if (isMacOs) "tray/tray-mac-template.png" else "tray/tray-win.png"
        val recRes = if (isMacOs) "tray/tray-mac-recording.png" else "tray/tray-win-recording.png"
        val normalFile = extractResourceToTemp(normalRes) ?: return
        val recFile = extractResourceToTemp(recRes) ?: normalFile
        installed = platform.createTray(
            normalIconPath = normalFile.absolutePath,
            recordingIconPath = recFile.absolutePath,
            openLabel = openLabel,
            settingsLabel = settingsLabel,
            quitLabel = quitLabel,
            onAction = onAction,
        )
    }

    fun setRecording(recording: Boolean) {
        if (installed) platform.setTrayRecording(recording)
    }

    fun anchorRect(): TrayAnchorRect? =
        if (installed) platform.getTrayAnchorRect() else null

    fun dispose() {
        if (installed) {
            platform.destroyTray()
            installed = false
        }
    }

    private fun extractResourceToTemp(resourcePath: String): File? = runCatching {
        val bytes = DesktopTrayController::class.java.classLoader.getResourceAsStream(resourcePath)?.use { it.readBytes() }
            ?: return null
        val fileName = resourcePath.substringAfterLast('/')
        val dir = File(System.getProperty("java.io.tmpdir"), "noteelus-tray-icons").apply { mkdirs() }
        val target = File(dir, fileName)
        if (!target.exists() || !target.readBytes().contentEquals(bytes)) {
            target.writeBytes(bytes)
        }
        target
    }.getOrNull()
}
