package com.melanoxy.noteelus.ui.components.fileKit.core.platform

import com.melanoxy.noteelus.ui.components.fileKit.core.FileKitPlatformSettings
import com.melanoxy.noteelus.ui.components.fileKit.core.platform.awt.AwtFilePicker
import com.melanoxy.noteelus.ui.components.fileKit.core.platform.awt.AwtFileSaver
import com.melanoxy.noteelus.ui.components.fileKit.core.platform.linux.LinuxFilePicker
import com.melanoxy.noteelus.ui.components.fileKit.core.platform.mac.MacOSFilePicker
import com.melanoxy.noteelus.ui.components.fileKit.core.platform.swing.SwingFilePicker
import com.melanoxy.noteelus.ui.components.fileKit.core.platform.util.Platform
import com.melanoxy.noteelus.ui.components.fileKit.core.platform.util.PlatformUtil
import com.melanoxy.noteelus.ui.components.fileKit.core.platform.windows.WindowsFilePicker
import com.melanoxy.noteelus.ui.components.fileKit.core.platform.xdg.XdgFilePickerPortal
import java.io.File

internal interface PlatformFilePicker {
    suspend fun pickFile(
        initialDirectory: String?,
        fileExtensions: List<String>?,
        title: String?,
        platformSettings: FileKitPlatformSettings?,
    ): File?

    suspend fun pickFiles(
        initialDirectory: String?,
        fileExtensions: List<String>?,
        title: String?,
        platformSettings: FileKitPlatformSettings?,
    ): List<File>?

    suspend fun pickDirectory(
        initialDirectory: String?,
        title: String?,
        platformSettings: FileKitPlatformSettings?,
    ): File?

    suspend fun saveFile(
        bytes: ByteArray?,
        baseName: String,
        extension: String,
        initialDirectory: String?,
        platformSettings: FileKitPlatformSettings?,
    ): File? = AwtFileSaver.saveFile(
        bytes = bytes,
        baseName = baseName,
        extension = extension,
        initialDirectory = initialDirectory,
        platformSettings = platformSettings,
    )


    companion object {
        val current: PlatformFilePicker by lazy { createPlatformFilePicker() }

        private fun createPlatformFilePicker(): PlatformFilePicker {
            return when (PlatformUtil.current) {
                Platform.MacOS -> MacOSFilePicker()
                Platform.Windows -> WindowsFilePicker()
                Platform.Linux -> LinuxFilePicker(XdgFilePickerPortal(), AwtFilePicker(), SwingFilePicker())
            }
        }
    }
}
