package com.melanoxy.noteelus.ui.components.codeDetector.prettify.parser

/**
 * This is the job object that similar to those in JavaScript Prettify.
 *
 * @author Chan Wai Shing <cws1989></cws1989>@gmail.com>
 */
class Job constructor(basePos: Int = 0, sourceCode: String? = "") {
    /**
     * Set the starting point of the source code.
     *
     * @return the position
     */
    /**
     * Set the starting point of the source code.
     *
     * @param basePos the position
     */
    /**
     * The starting point of the source code.
     */
    var basePos: Int

    /**
     * The source code.
     */
    private var sourceCode: String

    /**
     * The parsed results. n<sup>th</sup> items are starting position position,
     * n+1<sup>th</sup> items are the three-letter style keyword, where n start
     * from 0.
     */
    internal var decorations: List<Any>

    /**
     * Get the source code.
     *
     * @return the source code
     */
    fun getSourceCode(): String {
        return sourceCode
    }

    /**
     * Set the source code.
     *
     * @param sourceCode the source code
     */
    fun setSourceCode(sourceCode: String?) {
        if (sourceCode == null) {
            throw NullPointerException("argument 'sourceCode' cannot be null")
        }
        this.sourceCode = sourceCode
    }

    /**
     * Get the parsed results. see [.decorations].
     *
     * @return the parsed results
     */
    fun getDecorations(): List<Any> {
        return ArrayList(decorations)
    }

    /**
     * Set the parsed results. see [.decorations].
     *
     * @param decorations the parsed results
     */
    fun setDecorations(decorations: List<Any>?) {
        if (decorations == null) {
            this.decorations = ArrayList()
            return
        }
        this.decorations = ArrayList(decorations)
    }
    /**
     * Constructor.
     *
     * @param basePos the starting point of the source code
     * @param sourceCode the source code
     */
    /**
     * Constructor.
     */
    init {
        if (sourceCode == null) {
            throw NullPointerException("argument 'sourceCode' cannot be null")
        }
        this.basePos = basePos
        this.sourceCode = sourceCode
        decorations = ArrayList()
    }
}