package com.melanoxy.noteelus.ui.screens.composition

sealed class TagCode {
    abstract val rootTag: TagRoot
    abstract val parameterOne: String?
    abstract val parameterTwo: String?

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
        override val parameterOne: String,
        override val parameterTwo: String? = null
    ) : TagCode() {
        override val rootTag = TagRoot.MEDIA
    }

    data class Unknown(
        override val parameterOne: String? = null,
        override val parameterTwo: String? = null
    ) : TagCode() {
        override val rootTag = TagRoot.UNKNOWN
    }

    companion object {
        fun create(root: TagRoot?, levelTwoCode: String? = null, levelThreeCode: String? = null): TagCode {
            return when (root) {
                TagRoot.GRAPH -> {
                    levelTwoCode ?: throw IllegalArgumentException("Level two code is required")
                    Graph(levelTwoCode, levelThreeCode)
                }
                TagRoot.MEDIA -> {
                    levelTwoCode ?: throw IllegalArgumentException("Level two code is required")
                    Media(levelTwoCode, levelThreeCode)
                }

                else -> Unknown()
            }
        }
    }
}

enum class TagRoot(val code: String) {

    GRAPH("graph"),
    MEDIA("media"),
    UNKNOWN("unknown");

    companion object {
        fun fromCode(code: String): TagRoot? =
            entries.find { it.code == code }
    }

}