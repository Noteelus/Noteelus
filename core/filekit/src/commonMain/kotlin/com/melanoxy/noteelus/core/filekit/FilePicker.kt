package com.melanoxy.noteelus.core.filekit

import com.melanoxy.noteelus.core.filekit.core.FileKit
import com.melanoxy.noteelus.core.filekit.core.FileKitPlatformSettings
import com.melanoxy.noteelus.core.filekit.core.PickerMode
import com.melanoxy.noteelus.core.filekit.core.PickerType
import com.melanoxy.noteelus.core.filekit.core.PlatformFile
import com.melanoxy.noteelus.core.filekit.core.imageExtensions
import com.melanoxy.noteelus.core.filekit.core.imageWithMetadataExtensions
import com.melanoxy.noteelus.core.filekit.core.videoExtensions

// Where Importer gets its files: the system's open dialog in the app, a fake in the tests
interface FilePicker {
    // Empty when the dialog is closed without a choice
    suspend fun pickFiles(extensions: List<String>): List<PlatformFile>
    // A folder, for the Mac's auto backup: its path, null when the dialog is closed without a choice
    suspend fun pickFolder(): String?
    // General file picking entry point so Compose launchers and dialogs respect the Koin fake in tests
    suspend fun <Out> pick(
        type: PickerType = PickerType.File(),
        mode: PickerMode<Out>,
        title: String? = null,
        initialDirectory: String? = null,
        platformSettings: FileKitPlatformSettings? = null,
    ): Out? {
        val extensions = when (type) {
            is PickerType.File -> type.extensions ?: emptyList()
            PickerType.Image -> imageExtensions
            PickerType.ImageWithMetadata -> imageWithMetadataExtensions
            PickerType.Video -> videoExtensions
            PickerType.ImageAndVideo -> imageExtensions + videoExtensions
        }
        val files = pickFiles(extensions)
        return if (files.isEmpty()) null else mode.parseResult(files)
    }
}

// Android's document picker, the Files picker on iOS, the Mac's open dialog, with several files
// at once. Android shows every file, see FileKit.android.kt, so the caller checks the extensions
class FileKitPicker : FilePicker {
    override suspend fun pickFiles(extensions: List<String>): List<PlatformFile> {
        return FileKit.pickFile(type = PickerType.File(extensions), mode = PickerMode.Multiple()) ?: emptyList()
    }

    override suspend fun pickFolder(): String? = FileKit.pickDirectory()?.path

    override suspend fun <Out> pick(
        type: PickerType,
        mode: PickerMode<Out>,
        title: String?,
        initialDirectory: String?,
        platformSettings: FileKitPlatformSettings?,
    ): Out? = FileKit.pickFile(
        type = type,
        mode = mode,
        title = title,
        initialDirectory = initialDirectory,
        platformSettings = platformSettings,
    )
}
