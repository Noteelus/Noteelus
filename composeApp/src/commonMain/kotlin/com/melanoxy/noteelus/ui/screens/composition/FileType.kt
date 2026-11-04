package com.melanoxy.noteelus.ui.screens.composition

enum class FileType(val code: String){

    PICTURE("img"),
    AUDIO("audio"),
    RAW("file");

    companion object {

        fun fromCode(code: String): FileType? =
            entries.find { it.code == code }

        fun fromExtension(extension: String): FileType = when (extension) {
            "jpg", "jpeg", "png" -> PICTURE
            "mp3", "wav" -> AUDIO
            else -> RAW
        }

    }

}
