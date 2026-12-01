package com.melanoxy.noteelus.ui.components.fileKit.core

import com.melanoxy.noteelus.ui.components.fileKit.core.platform.PlatformFilePicker
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

actual object FileKit {
    actual suspend fun <Out> pickFile(
        type: PickerType,
        mode: PickerMode<Out>,
        title: String?,
        initialDirectory: String?,
        platformSettings: FileKitPlatformSettings?,
    ): Out? = withContext(Dispatchers.IO) {
        // Filter by extension
        val extensions = when (type) {
            PickerType.Image -> imageExtensions
            PickerType.ImageWithMetadata -> imageWithMetadataExtensions
            PickerType.Video -> videoExtensions
            PickerType.ImageAndVideo -> imageExtensions + videoExtensions
            is PickerType.File -> type.extensions
        }

        // Open native file picker
        val result = when (mode) {
            is PickerMode.Single -> PlatformFilePicker.current.pickFile(
                title = title,
                initialDirectory = initialDirectory,
                fileExtensions = extensions,
                platformSettings = platformSettings,
            )?.let { listOf(PlatformFile(it)) }

            is PickerMode.Multiple -> PlatformFilePicker.current.pickFiles(
                title = title,
                initialDirectory = initialDirectory,
                fileExtensions = extensions,
                platformSettings = platformSettings,
            )?.map { PlatformFile(it) }
        }

        // Return result
        mode.parseResult(result)
    }

    actual suspend fun pickDirectory(
        title: String?,
        initialDirectory: String?,
        platformSettings: FileKitPlatformSettings?,
    ): PlatformDirectory? = withContext(Dispatchers.IO) {
        // Open native file picker
        val file = PlatformFilePicker.current.pickDirectory(
            title = title,
            initialDirectory = initialDirectory,
            platformSettings = platformSettings,
        )

        // Return result
        file?.let { PlatformDirectory(it) }
    }

    actual fun isDirectoryPickerSupported(): Boolean = true

    actual suspend fun saveFile(
        bytes: ByteArray?,
        baseName: String,
        extension: String,
        initialDirectory: String?,
        platformSettings: FileKitPlatformSettings?,
    ): PlatformFile? = withContext(Dispatchers.IO) {
        val result = PlatformFilePicker.current.saveFile(
            bytes = bytes,
            baseName = baseName,
            extension = extension,
            initialDirectory = initialDirectory,
            platformSettings = platformSettings,
        )
        result?.let { PlatformFile(result) }
    }

    actual suspend fun isSaveFileWithoutBytesSupported(): Boolean = true
}