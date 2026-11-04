package com.melanoxy.noteelus.data.services

import com.melanoxy.noteelus.ui.components.fileKit.core.FileKit

// Where Télécharger puts a file: the system's save dialog in the app, a fake in the tests
interface FileSaver {
    // false when the dialog is closed without saving
    suspend fun saveFile(bytes: ByteArray, baseName: String, extension: String): Boolean
}

// Android's « create document » screen, the « Save to Files » sheet on iOS, the Mac's save
// dialog. The Mac shows it on its own, since the window is known only to the screens
class FileKitSaver : FileSaver {
    override suspend fun saveFile(bytes: ByteArray, baseName: String, extension: String): Boolean {
        return FileKit.saveFile(bytes = bytes, baseName = baseName, extension = extension) != null
    }
}
