package com.melanoxy.noteelus.ui.components.codeDetector.prettify.lang

import com.melanoxy.noteelus.ui.components.codeDetector.prettify.parser.Prettify
import com.melanoxy.noteelus.ui.components.codeDetector.prettify.parser.StylePattern
import com.melanoxy.noteelus.ui.components.codeDetector.utils.new

class LangCosmeticNotee : Lang() {
    companion object {
        val fileExtensions = listOf("nr", "noteeRaw")
    }

    override fun getFileExtensions(): List<String> = fileExtensions

    override val fallthroughStylePatterns = ArrayList<StylePattern>() // checked after shortcut one, for more complex
    override val shortcutStylePatterns = ArrayList<StylePattern>() // Used for common, simple patterns that can be identified by their first character

    init { // top element will be prioritized

        //whitespace
        /*shortcutStylePatterns.new(
            Prettify.PR_PLAIN,
            Regex("^[\\t\\n\\r \\xA0]+"),
            null
        )*/

        // curlybrace test



        //symbols. A + is no mark: it starts no item of a list
        fallthroughStylePatterns.new(
            Prettify.PR_TAG,
            Regex("^([~*|\\{\\}]|->)")
        )

        //variables
        fallthroughStylePatterns.new(
            Prettify.PR_DECLARATION,
            Regex("\\$\\{[^\\}]*\\}|\\$[a-zA-Z0-9_]+")
         )

        // directive: ::var[…]{…}, :red[…], :::details[…], its colons, its name and the bracket after it
        fallthroughStylePatterns.new(
            Prettify.PR_TYPE,
            Regex("^:{1,3}[a-zA-Z][\\w-]*[\\[\\{]")
        )

        // A uuid, as the one of the note a ::note line links to: greyed, so that its label reads
        fallthroughStylePatterns.new(
            Prettify.PR_COMMENT,
            Regex("^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}")
        )

        // divider: --- (or more)
        fallthroughStylePatterns.new(
            Prettify.PR_TAG,
            Regex("^-{3,}.*")  // matches lines starting with 3 or more dashes
        )

        // # mardown size font wait for /n
        /*fallthroughStylePatterns.new(
            Prettify.PR_DECLARATION,
            Regex("^#.*?[\\n\\r]")
        )*/

        // # mardown size font : # BigTitme
        fallthroughStylePatterns.new(
            Prettify.PR_KEYWORD,
            Regex("^#.*")
        )

        fallthroughStylePatterns.new(
            Prettify.PR_PLAIN,
            Regex("^\\|.*?[\\n\\r]")  // matches lines starting with |
        )


        // Quoted strings in commands: "quoted string"
        fallthroughStylePatterns.new(
            Prettify.PR_STRING,
            Regex("\"[^\"]*\"")
        )

        //avoid highlight var1 like a number
        fallthroughStylePatterns.new(
            Prettify.PR_PLAIN,
            Regex("[a-zA-Z]\\d+[a-zA-Z]|[a-zA-Z]\\d+|\\d+[a-zA-Z]")
         )


        //path or path
        fallthroughStylePatterns.new(
            Prettify.PR_SOURCE,
            Regex("(?:[A-Za-z]:[\\\\/]|/|https?://)[\\w\\-./]+(?:\\.[\\w]+)?")
         )

        // Numbers in commands
        fallthroughStylePatterns.new(
            Prettify.PR_ATTRIB_VALUE,
            Regex("\\b\\d+(?:\\.\\d+)?\\b")
        )

    }
}