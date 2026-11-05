package com.melanoxy.noteelus.data.services

import com.melanoxy.noteelus.ui.components.fileKit.core.FileKit
import com.melanoxy.noteelus.ui.components.fileKit.core.PickerMode
import com.melanoxy.noteelus.ui.components.fileKit.core.PickerType
import com.melanoxy.noteelus.ui.components.fileKit.core.PlatformFile

// Where Importer gets its files: the system's open dialog in the app, a fake in the tests
interface FilePicker {
    // Empty when the dialog is closed without a choice
    suspend fun pickFiles(extensions: List<String>): List<PlatformFile>
    // A folder, for the Mac's auto backup: its path, null when the dialog is closed without a choice
    suspend fun pickFolder(): String?
}

// Android's document picker, the Files picker on iOS, the Mac's open dialog, with several files
// at once. Android shows every file, see FileKit.android.kt, so the caller checks the extensions
class FileKitPicker : FilePicker {
    override suspend fun pickFiles(extensions: List<String>): List<PlatformFile> {
        return FileKit.pickFile(type = PickerType.File(extensions), mode = PickerMode.Multiple()) ?: emptyList()
    }

    override suspend fun pickFolder(): String? = FileKit.pickDirectory()?.path
}
