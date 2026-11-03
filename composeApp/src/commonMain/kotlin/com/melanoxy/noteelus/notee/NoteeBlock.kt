package com.melanoxy.noteelus.notee

// A part of a note, as the rendered pane shows it. start and end are offsets in the text of the note:
// end is just after the last character of the part, the line break after it is left out
sealed class NoteeBlock {

    abstract val start: Int
    abstract val end: Int

    // # Title at the very start of a line, with a space after the #. #### and more are level 4 and up
    data class Title(
        override val start: Int,
        override val end: Int,
        val level: Int,
        val text: String,
    ) : NoteeBlock()

    // --- or more, alone on its line
    data class Divider(
        override val start: Int,
        override val end: Int,
    ) : NoteeBlock()

    // Lines that follow each other and start with | or >, each one without its mark and the space after it
    data class Quote(
        override val start: Int,
        override val end: Int,
        val text: String,
    ) : NoteeBlock()

    // A | line with a |---| line under it, and the | lines after them. Tables come with M3, until
    // then it is shown as typed
    data class Table(
        override val start: Int,
        override val end: Int,
    ) : NoteeBlock()

    // @name-level-level{...} alone on its line, from its @ to the } that closes it
    data class Tag(
        override val start: Int,
        override val end: Int,
    ) : NoteeBlock()

    // A line that starts a tag whose braces never close: that line only, the next ones are read as usual
    data class UnclosedTag(
        override val start: Int,
        override val end: Int,
    ) : NoteeBlock()

    // ```language to ```, or to the end of the note while the closing ``` is not typed
    data class Code(
        override val start: Int,
        override val end: Int,
        val language: String,
        val code: String,
    ) : NoteeBlock()

    // Lines that are none of the above, up to a blank line or a line that starts another part
    data class Paragraph(
        override val start: Int,
        override val end: Int,
    ) : NoteeBlock()

    // Blank lines that follow each other
    data class Blank(
        override val start: Int,
        override val end: Int,
    ) : NoteeBlock()

}
