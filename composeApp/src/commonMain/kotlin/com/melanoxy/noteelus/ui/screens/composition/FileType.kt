package com.melanoxy.noteelus.ui.screens.composition

// What a joined file is, from its extension
enum class FileType {

    PICTURE,
    AUDIO,
    RAW;

    companion object {

        fun fromExtension(extension: String): FileType = when (extension) {
            "jpg", "jpeg", "png" -> PICTURE
            "mp3", "wav" -> AUDIO
            else -> RAW
        }

    }

}
