package com.melanoxy.noteelus.notee

// A part of a note, as the rendered pane shows it. start and end are offsets in the text of the note:
// end is just after the last character of the part, the line break after it is left out
sealed class NoteeBlock {

    abstract val start: Int
    abstract val end: Int

    // # Title at the very start of a line: 1 to 6 #, then a space or the end of the line
    data class Title(
        override val start: Int,
        override val end: Int,
        val level: Int,
        val text: String,
    ) : NoteeBlock()

    // --- or more, ***, ___ or - - -, alone on its line from its start
    data class Divider(
        override val start: Int,
        override val end: Int,
    ) : NoteeBlock()

    // Lines that follow each other and start with >, each one without its > and the space after it
    data class Quote(
        override val start: Int,
        override val end: Int,
        val text: String,
    ) : NoteeBlock()

    // A line with a | in it and a |---| line of as many cells under it, then the lines with a | after
    // them, as in GFM. Tables come with M3, until then it is shown as typed
    data class Table(
        override val start: Int,
        override val end: Int,
    ) : NoteeBlock()

    // ::name[label]{attributes} alone on its line, from its start to its ] or its }, as
    // ::var[Budget]{budget=80}. The name is in small letters, its levels in it: var-ro-num. The label
    // is as typed, null when there is no [ ]
    data class Directive(
        override val start: Int,
        override val end: Int,
        val name: String,
        val label: String?,
        val attributes: List<NoteeAttribute>,
    ) : NoteeBlock()

    // A line that starts with :: and a letter but reads as no directive: that line only, the next
    // ones are read as usual. The problem says why, with what it names
    data class DirectiveError(
        override val start: Int,
        override val end: Int,
        val problem: NoteeDirectiveProblem,
        val args: List<String> = emptyList(),
    ) : NoteeBlock()

    // ```language to the first line below it of as many ` or more. The language is in small letters,
    // and the title is what follows it on the fence line, as typed: ```graph-bar Dépenses
    data class Code(
        override val start: Int,
        override val end: Int,
        val language: String,
        val title: String,
        val code: String,
    ) : NoteeBlock()

    // A ``` line that no line below it closes: that line only, the next ones are read as usual
    data class UnclosedFence(
        override val start: Int,
        override val end: Int,
    ) : NoteeBlock()

    // Lines that follow each other and start with "- ", "* ", "1. " or "1) ", one item each
    data class ItemList(
        override val start: Int,
        override val end: Int,
        val items: List<NoteeListItem>,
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

// One item of a list, from the start of the line of its mark to its end
data class NoteeListItem(
    val start: Int,
    val end: Int,
    val level: Int, // 0 to 7: how deep it is indented under the items above it
    val number: String?, // "1." or "1)" as typed for a numbered item, null for a - or * one
    val box: Int?, // where the space or the x between its [ ] is, null when it has no box
    val isChecked: Boolean,
    val text: String, // what follows its mark and its box, then the lines that go on with it
)
