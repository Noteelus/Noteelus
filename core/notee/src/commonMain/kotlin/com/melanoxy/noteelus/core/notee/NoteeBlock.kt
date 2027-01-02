package com.melanoxy.noteelus.core.notee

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
    // them, as in GFM. The Table: line directly above it names it, and is part of it. Each row has as
    // many cells as the header: empty ones are added, and the ones past them left out
    data class Table(
        override val start: Int,
        override val end: Int,
        val caption: NoteeTableCaption?,
        val columns: List<NoteeTableColumn>,
        val rows: List<NoteeTableRow>,
    ) : NoteeBlock() {
        // The explicit minimum height of the header row in dp, from {h=...} on a header cell
        val headerHeightDp: Int? get() = columns.firstNotNullOfOrNull { it.header.heightDp }
    }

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

    // :::name[label]{attributes} on its line, the blocks under it, then the ::: line that closes it,
    // as :::details[Titre] … :::. The name is in small letters and the label as typed, null when there
    // is no [ ]. colons is how many : open it: a closer closes the innermost container opened with as
    // many or fewer
    data class Container(
        override val start: Int,
        override val end: Int,
        val colons: Int,
        val name: String,
        val label: String?,
        val attributes: List<NoteeAttribute>,
        val blocks: List<NoteeBlock>,
    ) : NoteeBlock()

    // A ::: line that opens or closes nothing: that line only. The blocks after an opener never
    // closed, or one too deep, are read where they are, in the container around it
    data class ContainerCard(
        override val start: Int,
        override val end: Int,
        val problem: NoteeContainerProblem,
        val mark: String, // the colons and the name as typed, :::details, or the colons of a closer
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

// Why a ::: line is a card
enum class NoteeContainerProblem {
    NeverClosed, // an opener that no closer of as many colons or more closes
    TooDeep, // an opener inside 8 containers
    NothingToClose, // a closer with no container open of as many colons or fewer
}

// The Table: line above a table: its text, without the {settings} that may end it, and the name it
// gives the table, null when its text holds no letter or digit
data class NoteeTableCaption(
    val text: String,
    val name: String?,
)

// One column of a table: its header, how its cells line up, and the name a formula reads it by, null
// when it has none
data class NoteeTableColumn(
    val header: NoteeTableCell,
    val alignment: NoteeTableAlignment,
    val name: String?,
) {
    // The explicit width of this column in dp, from {w=...} on its header, null for auto
    val widthDp: Int? get() = header.widthDp
}

// One row of a table under its |---| line, from the start of its line to its end. A footer is its
// total: one of its cells reads its own column of its own table, as =sum(t.prix) in Prix
data class NoteeTableRow(
    val start: Int,
    val end: Int,
    val cells: List<NoteeTableCell>,
    val isFooter: Boolean,
    // How many of its cells its line writes: the ones after them are added empty, at the end of the line
    val writtenCells: Int = cells.size,
) {
    // The explicit minimum height of this row in dp, from {h=...} on one of its cells, null for auto
    val heightDp: Int? get() = cells.firstNotNullOfOrNull { it.heightDp }
}

// One cell of a table: what it holds as typed, \| and \= in, without the spaces around it and
// without the {settings} that may end it, which are its own part. An empty cell added to a short row
// is at the end of its line. An empty cell with settings is just before them
data class NoteeTableCell(
    val start: Int,
    val end: Int,
    val text: String,
    val settings: NoteeCellSettings? = null,
) {
    // A cell that starts with = holds a formula, which M4 computes: until then it shows as typed
    val isFormula get() = text.startsWith('=')

    // The colour of its background, null when it has none
    val background: NoteeColor? get() = settings?.background

    // The explicit width (header cells only) or height in dp, null when unset
    val widthDp: Int? get() = settings?.widthDp
    val heightDp: Int? get() = settings?.heightDp

    // Where what it writes ends, its settings included
    val writtenEnd get() = settings?.end ?: end
}

// The {…} group that ends a cell after a space, as {bg=yellow} (4.11) or {w=180 h=60}: where it is,
// the colour its bg key names, optional explicit width/height in dp, and whether it holds anything
// else, which is kept and ignored with the warning dot
data class NoteeCellSettings(
    val start: Int,
    val end: Int,
    val background: NoteeColor?,
    val hasIgnoredKeys: Boolean,
    val widthDp: Int? = null,
    val heightDp: Int? = null,
)

// How the cells of a column line up, as its cell of the |---| line says: :--- left, :-: centre,
// ---: right, --- as the pane lines up text
enum class NoteeTableAlignment { None, Left, Center, Right }
