package com.melanoxy.noteelus.core.filekit.core.platform

import com.melanoxy.noteelus.core.filekit.core.FileKitPlatformSettings
import com.melanoxy.noteelus.core.filekit.core.platform.awt.AwtFilePicker
import com.melanoxy.noteelus.core.filekit.core.platform.awt.AwtFileSaver
import com.melanoxy.noteelus.core.filekit.core.platform.linux.LinuxFilePicker
import com.melanoxy.noteelus.core.filekit.core.platform.mac.MacOSFilePicker
import com.melanoxy.noteelus.core.filekit.core.platform.swing.SwingFilePicker
import com.melanoxy.noteelus.core.filekit.core.platform.util.Platform
import com.melanoxy.noteelus.core.filekit.core.platform.util.PlatformUtil
import com.melanoxy.noteelus.core.filekit.core.platform.windows.WindowsFilePicker
import com.melanoxy.noteelus.core.filekit.core.platform.xdg.XdgFilePickerPortal
import java.io.File

interface PlatformFilePicker {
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
