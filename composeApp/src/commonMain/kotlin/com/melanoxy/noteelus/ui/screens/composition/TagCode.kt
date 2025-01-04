package com.melanoxy.noteelus.ui.screens.composition

sealed class TagCode {
    abstract val rootTag: TagRoot
    abstract val parameterOne: Any?
    abstract val parameterTwo: Any?

    // Common properties now use the enum
    val rootCode: String get() = rootTag.code

    // Data classes for specific types
    data class Graph(
        override val parameterOne: String,
        override val parameterTwo: String? = null
    ) : TagCode() {
        override val rootTag = TagRoot.GRAPH
    }

    data class Media(
        override val parameterOne: FileType,
        override val parameterTwo: String? = null
    ) : TagCode() {
        override val rootTag = TagRoot.MEDIA
    }

    data class Variable(
        override val parameterOne: String,
        override val parameterTwo: String
    ) : TagCode() {
        override val rootTag = TagRoot.VARIABLE
    }

    data class Unknown(
        override val parameterOne: String? = null,
        override val parameterTwo: String? = null
    ) : TagCode() {
        override val rootTag = TagRoot.UNKNOWN
    }

    companion object {

        fun create(root: TagRoot?, levelTwoCode: Any? = null, levelThreeCode: Any? = null): TagCode {
            return when (root) {
                TagRoot.GRAPH -> {
                    levelTwoCode as? String ?: throw IllegalArgumentException("Level two code is required")
                    Graph(parameterOne = levelTwoCode, parameterTwo =  levelThreeCode as? String)
                }
                TagRoot.MEDIA -> {
                    levelTwoCode as? FileType ?: throw IllegalArgumentException("Level two code is required")
                    Media(parameterOne = levelTwoCode, parameterTwo = levelThreeCode as? String)
                }
                TagRoot.VARIABLE -> {
                    levelTwoCode as? String ?: throw IllegalArgumentException("Level two code is required")
                    levelThreeCode as? String ?: throw IllegalArgumentException("Level three code is required")
                    Variable(levelTwoCode, levelThreeCode)
                }

                else -> Unknown()
            }
        }

    }
}

enum class TagRoot(val code: String) {

    GRAPH("graph"),
    MEDIA("media"),
    VARIABLE("var"),
    UNKNOWN("unknown");

    companion object {
        fun fromCode(code: String): TagRoot? =
            entries.find { it.code == code }
    }

}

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