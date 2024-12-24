package com.melanoxy.noteelus.ui.components.fileKit

class PickerResultLauncher(
    private val onLaunch: () -> Unit,
) {
    fun launch() {
        onLaunch()
    }
}

class SaverResultLauncher(
    private val onLaunch: (
        bytes: ByteArray?,
        baseName: String,
        extension: String,
        initialDirectory: String?,
    ) -> Unit,
) {
    fun launch(
        bytes: ByteArray? = null,
        baseName: String = "file",
        extension: String,
        initialDirectory: String? = null,
    ) {
        onLaunch(bytes, baseName, extension, initialDirectory)
    }
}
