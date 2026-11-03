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

        // A level left out takes its default: @graph is @graph-xy, @var is @var-edit-str
        fun create(root: TagRoot?, levelTwoCode: Any? = null, levelThreeCode: Any? = null): TagCode {
            return when (root) {
                TagRoot.GRAPH -> {
                    Graph(parameterOne = levelTwoCode as? String ?: "xy", parameterTwo =  levelThreeCode as? String)
                }
                TagRoot.MEDIA -> {
                    // The level is the code of the file type, as in @media-img
                    val fileType = (levelTwoCode as? String)?.let { FileType.fromCode(it) }
                        ?: throw UnknownFileTypeException(levelTwoCode as? String)
                    Media(parameterOne = fileType, parameterTwo = levelThreeCode as? String)
                }
                TagRoot.VARIABLE -> {
                    Variable(levelTwoCode as? String ?: "edit", levelThreeCode as? String ?: "str")
                }

                else -> Unknown()
            }
        }

    }
}

// A media tag whose file type is none of FileType, like @media-xyz{...} or @media{...}
class UnknownFileTypeException(code: String?) : IllegalArgumentException("Unknown file type: $code")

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