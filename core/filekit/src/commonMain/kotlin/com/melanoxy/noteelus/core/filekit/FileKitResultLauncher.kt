package com.melanoxy.noteelus.core.filekit

class PickerResultLauncher(
    private val onLaunch: () -> Unit,
) {
    fun launch() {
        onLaunch()
    }
}
