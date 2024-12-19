package com.melanoxy.noteelus.ui.components.codeDetector.prettify.lang

import com.melanoxy.noteelus.ui.components.codeDetector.prettify.parser.Prettify
import com.melanoxy.noteelus.ui.components.codeDetector.prettify.parser.StylePattern
import com.melanoxy.noteelus.ui.components.codeDetector.utils.new

class LangLogicNotee : Lang() {
    companion object {
        val fileExtensions = listOf("nl", "noteeLogic")
    }

    override fun getFileExtensions(): List<String> = fileExtensions

    override val fallthroughStylePatterns = ArrayList<StylePattern>() // checked after shortcut one, for more complex
    override val shortcutStylePatterns = ArrayList<StylePattern>() // Used for common, simple patterns that can be identified by their first character

    init { // top element will be prioritized


      /*  // Operator : $val1 or ${ 2 * 3 }
        fallthroughStylePatterns.new(
            Prettify.NR_LOGIC_KEY_OPERATOR,
            Regex("\\$\\{[^}]*\\}|\\$[a-zA-Z0-9_]+")
        )*/

        // @ type of element
        fallthroughStylePatterns.new(
            Prettify.NR_LOGIC_KEY_TAG,
            Regex("@[\\w-]+\\{[^}]*\\}")
        )

        // divider: --- (or more)
        fallthroughStylePatterns.new(
            Prettify.NR_LOGIC_DIVIDER,
            Regex("^-{3,}.*")  // matches lines starting with 3 or more dashes
        )

        // # mardown size font : # BigTitme
        fallthroughStylePatterns.new(
            Prettify.NR_LOGIC_KEY_TITLE,
            Regex("^#.*")
        )

        // | My quote
        fallthroughStylePatterns.new(
            Prettify.NR_LOGIC_KEY_QUOTE,
            Regex("^\\|.*")  // matches lines starting with |
        )


        //path or link
        fallthroughStylePatterns.new(
            Prettify.NR_LOGIC_KEY_PATH_LINK,
            Regex("(?:[A-Za-z]:[\\\\/]|/|https?://)[\\w\\-./]+(?:\\.[\\w]+)?")
        )

        /*// xml style tag
        fallthroughStylePatterns.new(
            Prettify.NR_LOGIC_XML,
            Regex("<[^>]*>")
        )*/

    }
}