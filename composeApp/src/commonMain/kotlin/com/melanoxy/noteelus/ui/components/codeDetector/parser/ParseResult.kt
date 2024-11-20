package com.melanoxy.noteelus.ui.components.codeDetector.parser

class ParseResult(
    /**
     * The start position of the content.
     */
    var offset: Int,
    /**
     * The length of the content.
     */
    var length: Int, styleKeys: List<String>?
) {
    /**
     * The start position of the content.
     * @return the start position of the content
     */
    /**
     * The start position of the content.
     * @param offset the start position of the content
     */
    /**
     * The length of the content.
     * @return the length of the content
     */
    /**
     * The length of the content.
     * @param length the length of the content
     */

    /**
     * The style keys of the content. The style at higher index of the list will
     * override the style of the lower index.
     */
    private var styleKeys: MutableList<String>

    /**
     * Get the style keys represented by one string key, see
     * [Theme.getStylesAttributeSet].
     * @return the style keys of the content
     */
    val styleKeysString: String
        get() {
            val sb = StringBuilder(10)
            var i = 0
            val iEnd = styleKeys.size
            while (i < iEnd) {
                if (i != 0) {
                    sb.append(" ")
                }
                sb.append(styleKeys[i])
                i++
            }
            return sb.toString()
        }

    /**
     * The style keys of the content.
     * @param styleKey the style key
     * @return see the return value of [List.add]
     */
    fun addStyleKey(styleKey: String): Boolean {
        return styleKeys.add(styleKey)
    }

    /**
     * The style keys of the content.
     * @param styleKey the style key
     * @return see the return value of [List.remove]
     */
    fun removeStyleKey(styleKey: String): Boolean {
        return styleKeys.remove(styleKey)
    }

    /**
     * The style keys of the content.
     */
    fun clearStyleKeys() {
        styleKeys.clear()
    }

    /**
     * {@inheritDoc}
     */
    override fun toString(): String {
        val sb = StringBuilder()
        sb.append("[")
        sb.append(offset)
        sb.append("; ")
        sb.append(length)
        sb.append("; ")
        var i = 0
        val iEnd = styleKeys.size
        while (i < iEnd) {
            if (i != 0) {
                sb.append(", ")
            }
            sb.append(styleKeys[i])
            i++
        }
        sb.append("]")
        return sb.toString()
    }

    /**
     * Constructor.
     *
     * @param offset the start position of the content
     * @param length the length of the content
     * @param styleKeys the style keys of the content
     */
    init {
        this.styleKeys = styleKeys?.toMutableList() ?: mutableListOf()
    }
}