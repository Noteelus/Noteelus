package com.melanoxy.noteelus.feature.pane

import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import com.melanoxy.noteelus.data.notes.repository.noteRepository.NoteEditorSession
import com.melanoxy.noteelus.data.notes.repository.noteRepository.PaneInsertionTarget
import com.melanoxy.noteelus.core.notee.NoteeBlock
import com.melanoxy.noteelus.core.notee.NoteeEdit
import com.melanoxy.noteelus.core.notee.parseNoteeBlocks
import com.melanoxy.noteelus.core.notee.NoteePiece
import com.melanoxy.noteelus.core.notee.NoteePieceLanding
import com.melanoxy.noteelus.core.notee.isNoteeLineEnd
import com.melanoxy.noteelus.core.notee.isNoteeLineStart
import com.melanoxy.noteelus.core.notee.lineEndAt
import com.melanoxy.noteelus.core.notee.noteeBlockInsertAfterLineEdit
import com.melanoxy.noteelus.core.notee.noteeBlockInsertAtEmptyLineEdit
import com.melanoxy.noteelus.core.notee.noteeBlockInsertBeforeEdit
import com.melanoxy.noteelus.core.notee.noteeBlockInsertEdit
import com.melanoxy.noteelus.core.notee.noteeBlockInsertInContainerEdit
import com.melanoxy.noteelus.core.notee.noteeBlockMoveEdits
import com.melanoxy.noteelus.core.notee.noteeFirstLineStart
import com.melanoxy.noteelus.core.notee.noteePieceMoveEdits
import com.melanoxy.noteelus.core.notee.withNoteeEdits
import androidx.compose.runtime.Composable
import com.melanoxy.noteelus.core.notee.format.TextAndSelection
import com.melanoxy.noteelus.core.notee.format.insertField
import com.melanoxy.noteelus.core.notee.format.insertGraph
import com.melanoxy.noteelus.core.notee.format.insertMap
import com.melanoxy.noteelus.core.notee.format.insertTableOrRow
import com.melanoxy.noteelus.core.notee.format.setHeading
import com.melanoxy.noteelus.core.notee.format.toggleCheckbox
import com.melanoxy.noteelus.core.notee.format.toggleCode
import com.melanoxy.noteelus.core.notee.format.toggleDetailsSection
import com.melanoxy.noteelus.core.notee.format.toggleQuote
import com.melanoxy.noteelus.core.designsystem.menu.NoteeMenuEntry
import com.melanoxy.noteelus.core.designsystem.icons.ToolbarIconPack
import com.melanoxy.noteelus.core.designsystem.icons.WhiteboardIcons
import com.melanoxy.noteelus.core.resources.whiteboard_insert_inline
import com.melanoxy.noteelus.core.designsystem.icons.toolbariconpack.Blockquote
import com.melanoxy.noteelus.core.designsystem.icons.toolbariconpack.ChartDots
import com.melanoxy.noteelus.core.designsystem.icons.toolbariconpack.Checkbox
import com.melanoxy.noteelus.core.designsystem.icons.toolbariconpack.ListBullets
import com.melanoxy.noteelus.core.designsystem.icons.toolbariconpack.ListNumbers
import com.melanoxy.noteelus.core.designsystem.icons.toolbariconpack.NoteLink
import com.melanoxy.noteelus.core.designsystem.icons.toolbariconpack.Paperclip
import com.melanoxy.noteelus.core.designsystem.icons.toolbariconpack.Pilcrow
import com.melanoxy.noteelus.core.designsystem.icons.toolbariconpack.Polaroid
import com.melanoxy.noteelus.core.designsystem.icons.toolbariconpack.Prompt
import com.melanoxy.noteelus.core.designsystem.icons.toolbariconpack.SeparatorHorizontal
import com.melanoxy.noteelus.core.designsystem.icons.toolbariconpack.CollapsedSection
import com.melanoxy.noteelus.core.designsystem.icons.toolbariconpack.TableRow
import com.melanoxy.noteelus.core.designsystem.icons.toolbariconpack.TextSize
import com.melanoxy.noteelus.core.designsystem.icons.toolbariconpack.Variable
import com.melanoxy.noteelus.core.designsystem.icons.toolbariconpack.World
import com.melanoxy.noteelus.core.resources.Res
import com.melanoxy.noteelus.core.resources.composition_insert_bullet_list
import com.melanoxy.noteelus.core.resources.composition_insert_divider
import com.melanoxy.noteelus.core.resources.composition_insert_list
import com.melanoxy.noteelus.core.resources.composition_insert_title
import com.melanoxy.noteelus.core.resources.composition_insert_numbered_list
import com.melanoxy.noteelus.core.resources.composition_insert_text
import com.melanoxy.noteelus.core.resources.composition_menu_insert
import com.melanoxy.noteelus.core.resources.toolbar_blockquote
import com.melanoxy.noteelus.core.resources.toolbar_checkbox
import com.melanoxy.noteelus.core.resources.toolbar_code
import com.melanoxy.noteelus.core.resources.toolbar_collapsed_section
import com.melanoxy.noteelus.core.resources.toolbar_field
import com.melanoxy.noteelus.core.resources.toolbar_graph
import com.melanoxy.noteelus.core.resources.toolbar_map
import com.melanoxy.noteelus.core.resources.toolbar_media
import com.melanoxy.noteelus.core.resources.toolbar_heading_1
import com.melanoxy.noteelus.core.resources.toolbar_heading_2
import com.melanoxy.noteelus.core.resources.toolbar_heading_3
import com.melanoxy.noteelus.core.resources.toolbar_join_file
import com.melanoxy.noteelus.core.resources.toolbar_note_link
import com.melanoxy.noteelus.core.resources.toolbar_link
import com.melanoxy.noteelus.core.resources.toolbar_text_color
import com.melanoxy.noteelus.core.resources.toolbar_color_red
import com.melanoxy.noteelus.core.resources.toolbar_color_green
import com.melanoxy.noteelus.core.resources.toolbar_color_blue
import com.melanoxy.noteelus.core.resources.composition_text_formula
import com.melanoxy.noteelus.core.resources.composition_text_value
import com.melanoxy.noteelus.core.resources.toolbar_table
import com.melanoxy.noteelus.core.resources.toolbar_word_column_1
import com.melanoxy.noteelus.core.resources.toolbar_word_column_2
import com.melanoxy.noteelus.core.resources.toolbar_word_field_name
import com.melanoxy.noteelus.core.resources.toolbar_word_label
import com.melanoxy.noteelus.core.resources.toolbar_word_title
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

// What a handle of the pane takes, but for a whole block: one row of it, the line at index of a
// paragraph, or the item at index of a list with the items under it. count is how many rows the
// pane showed, which the note must still have
data class PanePiece(val isItem: Boolean, val index: Int, val count: Int)

// Where a piece lands: between two blocks next to the block with key, or into the block with key,
// before its row at before, or under its last for its row count; at level in a list
sealed class PanePieceTarget {
    abstract val key: String
    data class NextTo(override val key: String, val after: Boolean) : PanePieceTarget()
    data class Into(override val key: String, val before: Int, val level: Int = 0) : PanePieceTarget()
}

// Where an item of the pane is in the text it was built from: its part's range, and the key of the
// section that holds it, empty at the top of the note. The parts of one paragraph share its range
data class PaneItemSource(val start: Int, val end: Int, val group: String) {
    val range get() = start until end
}

// A place the pane's + chose: after the part at after, in this text of this note. An empty after is
// a note with no block yet, which the block is written into as its first
data class PanePlace(
    val bufferId: Long,
    val text: String,
    val after: IntRange,
    val before: Boolean = false,
    val inside: Boolean = false,
    val emptyLineAt: Int? = null,
    val afterLineAt: Int? = null,
)

fun PaneInsertionTarget.toPanePlace(): PanePlace = when (this) {
    is PaneInsertionTarget.Block -> PanePlace(bufferId, text, range, before = before, inside = inside)
    is PaneInsertionTarget.EmptyLine -> PanePlace(bufferId, text, lineStart until lineStart, emptyLineAt = lineStart)
    is PaneInsertionTarget.AfterLine -> PanePlace(bufferId, text, lineEnd until lineEnd, afterLineAt = lineEnd)
    is PaneInsertionTarget.EmptyNote -> PanePlace(bufferId, text, IntRange.EMPTY)
}

// What « Insérer » writes after a block of the pane, from the + under it or from its menu: every
// block the editor's toolbar writes, in the toolbar's own words and with its icons, then what the
// toolbar has no button for: a paragraph, the two lists with no box and the divider. words are
// what it writes for the user to type over. A picture, a file and a link to a note first ask which,
// through the toolbar's own dialogs; a link in a text and the marks of a text are no block
enum class PaneInsertKind(
    val label: StringResource,
    val icon: ImageVector,
    val words: List<StringResource> = emptyList(),
    val family: PaneInsertFamily? = null,
) {
    Text(Res.string.composition_insert_text, ToolbarIconPack.Pilcrow),
    Heading1(Res.string.toolbar_heading_1, ToolbarIconPack.TextSize, listOf(Res.string.toolbar_word_title), PaneInsertFamily.Title),
    Heading2(Res.string.toolbar_heading_2, ToolbarIconPack.TextSize, listOf(Res.string.toolbar_word_title), PaneInsertFamily.Title),
    Heading3(Res.string.toolbar_heading_3, ToolbarIconPack.TextSize, listOf(Res.string.toolbar_word_title), PaneInsertFamily.Title),
    BulletList(Res.string.composition_insert_bullet_list, ToolbarIconPack.ListBullets, family = PaneInsertFamily.List),
    NumberedList(Res.string.composition_insert_numbered_list, ToolbarIconPack.ListNumbers, family = PaneInsertFamily.List),
    Checklist(Res.string.toolbar_checkbox, ToolbarIconPack.Checkbox, family = PaneInsertFamily.List),
    Quote(Res.string.toolbar_blockquote, ToolbarIconPack.Blockquote),
    Code(Res.string.toolbar_code, ToolbarIconPack.Prompt),
    Table(Res.string.toolbar_table, ToolbarIconPack.TableRow, listOf(Res.string.toolbar_word_column_1, Res.string.toolbar_word_column_2)),
    Graph(Res.string.toolbar_graph, ToolbarIconPack.ChartDots, listOf(Res.string.toolbar_word_title)),
    Map(Res.string.toolbar_map, ToolbarIconPack.World, listOf(Res.string.toolbar_word_title)),
    Whiteboard(Res.string.whiteboard_insert_inline, WhiteboardIcons.Whiteboard, listOf(Res.string.toolbar_word_title)),
    Field(Res.string.toolbar_field, ToolbarIconPack.Variable, listOf(Res.string.toolbar_word_label, Res.string.toolbar_word_field_name)),
    Picture(Res.string.toolbar_media, ToolbarIconPack.Polaroid),
    File(Res.string.toolbar_join_file, ToolbarIconPack.Paperclip),
    NoteLink(Res.string.toolbar_note_link, ToolbarIconPack.NoteLink),
    Section(Res.string.toolbar_collapsed_section, ToolbarIconPack.CollapsedSection, listOf(Res.string.toolbar_word_title)),
    Divider(Res.string.composition_insert_divider, ToolbarIconPack.SeparatorHorizontal);

    // Whether the block starts with a text the user types at once: in the pane alone, its caret
    // goes there. The others are chosen, set or typed in once they show
    val startsWithText: Boolean get() = when (this) {
        Text, Heading1, Heading2, Heading3, BulletList, NumberedList, Checklist -> true
        else -> false
    }

    // The first of a group of the list: a divider is drawn above it. What is written, what is
    // quoted, what holds data, what comes from elsewhere, what lays out the page
    val startsAGroup: Boolean get() = this == Quote || this == Table || this == Picture || this == Section
}

// The kinds « Insérer » keeps under one entry that opens on them, so that its list stays short
// enough for a small window: the titles by size, in the words alone as a title's own « Niveau »,
// and the three lists
enum class PaneInsertFamily(val label: StringResource, val icon: ImageVector, val showsIcons: Boolean) {
    Title(Res.string.composition_insert_title, ToolbarIconPack.TextSize, showsIcons = false),
    List(Res.string.composition_insert_list, ToolbarIconPack.ListBullets, showsIcons = true),
}

// How the toolbar writes this kind on an empty line, with the words read in the app's language.
// Null for what is written once chosen in a dialog: a picture, a file, the note linked
fun PaneInsertKind.toolbarWrite(words: kotlin.collections.List<String>): ((TextAndSelection) -> TextAndSelection)? = when (this) {
    PaneInsertKind.Text -> { line -> line }
    // The word to type over, then the toolbar's # on its line
    PaneInsertKind.Heading1 -> { line -> line.typed(words[0]).setHeading(1) }
    PaneInsertKind.Heading2 -> { line -> line.typed(words[0]).setHeading(2) }
    PaneInsertKind.Heading3 -> { line -> line.typed(words[0]).setHeading(3) }
    // The toolbar has the list with boxes only: the two others are its mark, the cursor after it
    PaneInsertKind.BulletList -> { line -> line.marked("- ") }
    PaneInsertKind.NumberedList -> { line -> line.marked("1. ") }
    PaneInsertKind.Checklist -> { line -> line.toggleCheckbox() }
    PaneInsertKind.Quote -> { line -> line.toggleQuote() }
    PaneInsertKind.Code -> { line -> line.toggleCode() }
    PaneInsertKind.Table -> { line -> line.insertTableOrRow(words[0], words[1]) }
    PaneInsertKind.Graph -> { line -> line.insertGraph(words[0]) }
    PaneInsertKind.Map -> { line -> line.insertMap(words[0]) }
    PaneInsertKind.Field -> { line -> line.insertField(words[0], words[1]) }
    PaneInsertKind.Section -> { line -> line.toggleDetailsSection(words[0]) }
    PaneInsertKind.Divider -> { line -> line.marked("---") }
    PaneInsertKind.Picture, PaneInsertKind.File, PaneInsertKind.NoteLink, PaneInsertKind.Whiteboard -> null
}

// The words of « Insérer », of each kind and of each family, read once for the whole pane in the
// app's language: the menu of each block is then made of them without reading a resource again.
// The same words read again are the same labels: no menu is made again for them
data class PaneInsertLabels(val insert: String, val kinds: kotlin.collections.List<String>, val families: kotlin.collections.List<String>)

// Reads them into the pane's blocks. On its own, so that a note typed in, which draws the pane
// again, reads nothing again
@Composable
internal fun PaneInsertLabelsReader(blocks: PaneBlocks) {
    blocks.insertLabels = PaneInsertLabels(
        insert = stringResource(Res.string.composition_menu_insert),
        kinds = PaneInsertKind.entries.map { stringResource(it.label) },
        families = PaneInsertFamily.entries.map { stringResource(it.label) },
    )
}

// The words of the menu of a text being typed in, read by the text that gets the caret, once, and
// not by the pane each time it is drawn
@Composable
internal fun PaneTextLabelsReader(blocks: PaneBlocks) {
    blocks.textLabels = PaneTextLabels(
        marks = PaneMark.entries.map { stringResource(it.label) },
        link = stringResource(Res.string.toolbar_link),
        colour = stringResource(Res.string.toolbar_text_color),
        colours = listOf(Res.string.toolbar_color_red, Res.string.toolbar_color_green, Res.string.toolbar_color_blue).map { stringResource(it) },
        formula = stringResource(Res.string.composition_text_formula),
        value = stringResource(Res.string.composition_text_value),
        noteLink = stringResource(Res.string.toolbar_note_link),
    )
}

// The list of « Insérer », in groups with a divider between two, a family under its one entry
internal fun paneInsertMenuEntries(labels: PaneInsertLabels, onInsert: (PaneInsertKind) -> Unit): kotlin.collections.List<NoteeMenuEntry> {
    fun entryOf(kind: PaneInsertKind) = NoteeMenuEntry.Action(
        label = labels.kinds[kind.ordinal],
        icon = kind.icon.takeIf { kind.family?.showsIcons != false },
        onClick = { onInsert(kind) },
    )
    return PaneInsertKind.entries.flatMapIndexed { index, kind ->
        val family = kind.family
        val entry = when {
            family == null -> entryOf(kind)
            // Its first kind is where the family's entry goes
            PaneInsertKind.entries.getOrNull(index - 1)?.family != family -> NoteeMenuEntry.SubMenu(
                label = labels.families[family.ordinal],
                icon = family.icon,
                entries = PaneInsertKind.entries.filter { it.family == family }.map(::entryOf),
            )
            else -> null
        }
        listOfNotNull(NoteeMenuEntry.Divider.takeIf { kind.startsAGroup }, entry)
    }
}

// The text with a mark typed at the cursor, the cursor after it
private fun TextAndSelection.marked(mark: String): TextAndSelection = typed(mark).let { it.copy(selection = TextRange(it.selection.max)) }

// The text with a word typed at the cursor, selected
fun TextAndSelection.typed(word: String): TextAndSelection {
    val at = selection.min
    return TextAndSelection(text.substring(0, at) + word + text.substring(at), TextRange(at, at + word.length))
}

// The new block a toolbar function writes after the part at after, and where its selection goes in
// the block. It runs on the note itself, with an empty line there, so that a field gets a name no
// other field has. Null when the function wrote anything outside that line
fun paneBlockOf(text: String, after: IntRange, write: (TextAndSelection) -> TextAndSelection): Pair<String, TextRange>? {
    var at = after.last + 1
    while (!isNoteeLineEnd(text, at)) at++
    val nl = when {
        text.startsWith("\r\n", at) -> "\r\n"
        at < text.length -> text[at].toString()
        text.contains("\r\n") -> "\r\n"
        else -> "\n"
    }
    val before = text.substring(0, at) + nl
    val rest = text.substring(at)
    val written = write(TextAndSelection(before + rest, TextRange(before.length)))
    if (!written.text.startsWith(before) || !written.text.endsWith(rest) || written.text.length < before.length + rest.length) return null
    // A function that keeps a gap around what it writes on an empty line, as files do, writes it
    // here with no gap: the insert puts the blank lines between blocks
    val raw = written.text.substring(before.length, written.text.length - rest.length)
    val lead = raw.length - raw.trimStart('\n', '\r').length
    val block = raw.trim('\n', '\r')
    val selection = TextRange(
        (written.selection.start - before.length - lead).coerceIn(0, block.length),
        (written.selection.end - before.length - lead).coerceIn(0, block.length),
    )
    return block to selection
}

// The new block a toolbar function writes on the blank line at emptyLineAt, and where its
// selection goes in the block. Null when the function wrote anything outside that line
internal fun paneBlockAt(text: String, emptyLineAt: Int, write: (TextAndSelection) -> TextAndSelection): Pair<String, TextRange>? {
    val lineEnd = lineEndAt(text, emptyLineAt)
    val before = text.substring(0, emptyLineAt)
    val rest = text.substring(lineEnd)
    val written = write(TextAndSelection(before + rest, TextRange(before.length)))
    if (!written.text.startsWith(before) || !written.text.endsWith(rest) || written.text.length < before.length + rest.length) return null
    val raw = written.text.substring(before.length, written.text.length - rest.length)
    val lead = raw.length - raw.trimStart('\n', '\r').length
    val block = raw.trim('\n', '\r')
    val selection = TextRange(
        (written.selection.start - before.length - lead).coerceIn(0, block.length),
        (written.selection.end - before.length - lead).coerceIn(0, block.length),
    )
    return block to selection
}

// The new block a toolbar function writes after the line ending at afterLineAt, and where its
// selection goes in the block. Null when the function wrote anything outside that line
internal fun paneBlockAfterLine(text: String, afterLineAt: Int, write: (TextAndSelection) -> TextAndSelection): Pair<String, TextRange>? {
    if (afterLineAt < noteeFirstLineStart(text) || afterLineAt > text.length || !isNoteeLineEnd(text, afterLineAt)) return null
    val nl = when {
        text.startsWith("\r\n", afterLineAt) -> "\r\n"
        afterLineAt < text.length -> text[afterLineAt].toString()
        text.contains("\r\n") -> "\r\n"
        else -> "\n"
    }
    val before = text.substring(0, afterLineAt) + nl
    val rest = text.substring(afterLineAt)
    val written = write(TextAndSelection(before + rest, TextRange(before.length)))
    if (!written.text.startsWith(before) || !written.text.endsWith(rest) || written.text.length < before.length + rest.length) return null
    val raw = written.text.substring(before.length, written.text.length - rest.length)
    val lead = raw.length - raw.trimStart('\n', '\r').length
    val block = raw.trim('\n', '\r')
    val selection = TextRange(
        (written.selection.start - before.length - lead).coerceIn(0, block.length),
        (written.selection.end - before.length - lead).coerceIn(0, block.length),
    )
    return block to selection
}

// Writes the block a toolbar function gives after the part at the place, with a blank line on each
// side, in one step of Annuler, and selects in the editor what the toolbar would. Nothing is written
// unless the note is still the text the place was chosen in. False when nothing was
fun NoteEditorSession.writePaneInsert(place: PanePlace, write: (TextAndSelection) -> TextAndSelection): Boolean {
    if (editorStateFlow.value.bufferId != place.bufferId || editorStateFlow.value.textFieldValue.text != place.text) return false
    if (place.after.isEmpty() && place.emptyLineAt == null && place.afterLineAt == null) return writeIntoANoteWithNoBlock(place, write)
    val (block, selection) = when {
        place.emptyLineAt != null -> paneBlockAt(place.text, place.emptyLineAt, write)
        place.afterLineAt != null -> paneBlockAfterLine(place.text, place.afterLineAt, write)
        else -> paneBlockOf(place.text, place.after, write)
    } ?: return false
    if (place.emptyLineAt != null && block.isEmpty()) {
        edit(place.bufferId) { current ->
            if (current.text == place.text) current.copy(selection = TextRange(place.emptyLineAt)) else current
        }
        return true
    }
    val (edit, start) = when {
        place.emptyLineAt != null -> noteeBlockInsertAtEmptyLineEdit(place.text, place.emptyLineAt, block)
        place.afterLineAt != null -> noteeBlockInsertAfterLineEdit(place.text, place.afterLineAt, block)
        place.inside -> noteeBlockInsertInContainerEdit(place.text, place.after, block)?.let { (at, inserted, blockStart) ->
            NoteeEdit(at, at, inserted) to blockStart
        }
        place.before -> noteeBlockInsertBeforeEdit(place.text, place.after, block)
        else -> noteeBlockInsertEdit(place.text, place.after, block)
    } ?: return false
    if (!writeNoteEdits(place.bufferId, place.text, listOf(edit))) return false
    val written = place.text.withNoteeEdits(listOf(edit))
    // Only the cursor moves: no step of its own
    edit(place.bufferId) { current ->
        if (current.text == written) current.copy(selection = TextRange(start + selection.start, start + selection.end)) else current
    }
    return true
}

// A note with no block yet, empty or blank lines only: what the toolbar writes with the cursor on its
// first empty line, after the BOM some editors save, or on a new one after a line of spaces, as one
// step of Annuler. False when the note has a block, or when the function writes nothing
private fun NoteEditorSession.writeIntoANoteWithNoBlock(place: PanePlace, write: (TextAndSelection) -> TextAndSelection): Boolean {
    val text = place.text
    if (!isANoteWithNoBlock(text)) return false
    val emptyLine = (noteeFirstLineStart(text)..text.length).firstOrNull { isNoteeLineStart(text, it) && isNoteeLineEnd(text, it) }
    val nl = if ("\r\n" in text) "\r\n" else "\n"
    val written = write(if (emptyLine != null) TextAndSelection(text, TextRange(emptyLine)) else TextAndSelection(text + nl, TextRange(text.length + nl.length)))
    if (written.text == place.text) return false
    edit(place.bufferId) { current -> if (current.text == place.text) TextFieldValue(written.text, written.selection) else current }
    return editorStateFlow.value.textFieldValue.text == written.text
}

// Whether the note has no block: nothing, or blank lines
fun isANoteWithNoBlock(text: String): Boolean = parseNoteeBlocks(text).all { it is NoteeBlock.Blank }

// Moves the part at moved next to the part at target, after or before it, in one step of Annuler.
// Nothing is written unless the note is still this text and both are parts of one list in it
fun NoteEditorSession.writePaneMove(bufferId: Long, text: String, moved: IntRange, target: IntRange, after: Boolean): Boolean {
    if (editorStateFlow.value.bufferId != bufferId || editorStateFlow.value.textFieldValue.text != text) return false
    val edits = noteeBlockMoveEdits(text, moved, target, after) ?: return false
    return writeNoteEdits(bufferId, text, edits)
}

// Moves one line of a paragraph or one item of a list, as its handle took it, in one step of
// Annuler. Nothing is written unless the note is still this text and reads as the move means
fun NoteEditorSession.writePanePieceMove(bufferId: Long, text: String, piece: NoteePiece, landing: NoteePieceLanding): Boolean {
    if (editorStateFlow.value.bufferId != bufferId || editorStateFlow.value.textFieldValue.text != text) return false
    val edits = noteePieceMoveEdits(text, piece, landing) ?: return false
    return writeNoteEdits(bufferId, text, edits)
}

// The pane's one writer, over the whole lines these edits touch, which must be as this text has them.
// The first line starts after the BOM some editors save
private fun NoteEditorSession.writeNoteEdits(bufferId: Long, text: String, edits: kotlin.collections.List<NoteeEdit>): Boolean {
    var start = edits.minOf { it.start }
    while (start > noteeFirstLineStart(text) && text[start - 1] != '\n' && text[start - 1] != '\r') start--
    val block = noteePaneBlockOf(text, start, edits.maxOf { it.end })
    return writeIntoBlock(bufferId, block) { edits.map { it.copy(start = it.start - start, end = it.end - start) } } != null
}
