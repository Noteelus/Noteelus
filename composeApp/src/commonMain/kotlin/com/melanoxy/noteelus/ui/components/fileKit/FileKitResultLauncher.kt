package com.melanoxy.noteelus.ui.components.fileKit

class PickerResultLauncher(
    private val onLaunch: () -> Unit,
) {
    fun launch() {
        onLaunch()
    }
}
