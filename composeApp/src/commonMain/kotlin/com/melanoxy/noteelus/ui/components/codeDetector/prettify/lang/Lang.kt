package com.melanoxy.noteelus.ui.components.codeDetector.prettify.lang

import com.melanoxy.noteelus.ui.components.codeDetector.prettify.parser.StylePattern

abstract class Lang {
    abstract val shortcutStylePatterns: List<StylePattern>
    abstract val fallthroughStylePatterns: List<StylePattern>
    abstract fun getFileExtensions(): List<String>
}