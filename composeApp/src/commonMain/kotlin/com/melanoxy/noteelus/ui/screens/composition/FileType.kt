package com.melanoxy.noteelus.ui.screens.composition

// What a joined file is, from its extension
enum class FileType {

    PICTURE,
    AUDIO,
    RAW;

    companion object {

        // The case of the extension does not matter: a phone writes .HEIC and .M4A
        fun fromExtension(extension: String): FileType = when (extension.lowercase()) {
            "jpg", "jpeg", "png", "heic", "webp", "gif" -> PICTURE
            "mp3", "wav", "m4a", "aac" -> AUDIO
            else -> RAW
        }

    }

}
