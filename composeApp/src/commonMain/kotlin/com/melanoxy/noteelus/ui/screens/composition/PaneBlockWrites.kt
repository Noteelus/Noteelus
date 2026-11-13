package com.melanoxy.noteelus.ui.screens.composition

import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextRange
import com.melanoxy.noteelus.data.repository.noteRepository.NoteEditorSession
import com.melanoxy.noteelus.notee.NoteeEdit
import com.melanoxy.noteelus.notee.NoteePiece
import com.melanoxy.noteelus.notee.NoteePieceLanding
import com.melanoxy.noteelus.notee.isNoteeLineEnd
import com.melanoxy.noteelus.notee.noteeBlockInsertEdit
import com.melanoxy.noteelus.notee.noteeBlockMoveEdits
import com.melanoxy.noteelus.notee.noteeFirstLineStart
import com.melanoxy.noteelus.notee.noteePieceMoveEdits
import com.melanoxy.noteelus.notee.withNoteeEdits
import androidx.compose.runtime.Composable
import com.melanoxy.noteelus.notee.format.TextAndSelection
import com.melanoxy.noteelus.notee.format.insertField
import com.melanoxy.noteelus.notee.format.insertGraph
import com.melanoxy.noteelus.notee.format.insertTableOrRow
import com.melanoxy.noteelus.notee.format.setHeading
import com.melanoxy.noteelus.notee.format.toggleCheckbox
import com.melanoxy.noteelus.notee.format.toggleCode
import com.melanoxy.noteelus.notee.format.toggleDetailsSection
import com.melanoxy.noteelus.notee.format.toggleQuote
import com.melanoxy.noteelus.ui.components.items.menu.NoteeMenuEntry
import com.melanoxy.noteelus.ui.icons.ToolbarIconPack
import com.melanoxy.noteelus.ui.icons.toolbariconpack.Blockquote
import com.melanoxy.noteelus.ui.icons.toolbariconpack.ChartDots
import com.melanoxy.noteelus.ui.icons.toolbariconpack.Checkbox
import com.melanoxy.noteelus.ui.icons.toolbariconpack.Pilcrow
import com.melanoxy.noteelus.ui.icons.toolbariconpack.Polaroid
import com.melanoxy.noteelus.ui.icons.toolbariconpack.Prompt
import com.melanoxy.noteelus.ui.icons.toolbariconpack.SeparatorHorizontal
import com.melanoxy.noteelus.ui.icons.toolbariconpack.SourceCode
import com.melanoxy.noteelus.ui.icons.toolbariconpack.TableRow
import com.melanoxy.noteelus.ui.icons.toolbariconpack.TextSize
import com.melanoxy.noteelus.ui.icons.toolbariconpack.Variable
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.composition_insert_bullet_list
import noteelus.composeapp.generated.resources.composition_insert_divider
import noteelus.composeapp.generated.resources.composition_insert_list
import noteelus.composeapp.generated.resources.composition_insert_numbered_list
import noteelus.composeapp.generated.resources.composition_insert_picture
import noteelus.composeapp.generated.resources.composition_insert_text
import noteelus.composeapp.generated.resources.composition_insert_title
import noteelus.composeapp.generated.resources.toolbar_blockquote
import noteelus.composeapp.generated.resources.toolbar_checkbox
import noteelus.composeapp.generated.resources.toolbar_code
import noteelus.composeapp.generated.resources.toolbar_collapsed_section
import noteelus.composeapp.generated.resources.toolbar_field
import noteelus.composeapp.generated.resources.toolbar_graph
import noteelus.composeapp.generated.resources.toolbar_heading_1
import noteelus.composeapp.generated.resources.toolbar_heading_2
import noteelus.composeapp.generated.resources.toolbar_heading_3
import noteelus.composeapp.generated.resources.toolbar_table
import noteelus.composeapp.generated.resources.toolbar_word_column_1
import noteelus.composeapp.generated.resources.toolbar_word_column_2
import noteelus.composeapp.generated.resources.toolbar_word_field_name
import noteelus.composeapp.generated.resources.toolbar_word_label
import noteelus.composeapp.generated.resources.toolbar_word_title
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
internal data class PaneItemSource(val start: Int, val end: Int, val group: String) {
    val range get() = start until end
}

// A place the pane's + chose: after the part at after, in this text of this note
data class PanePlace(val bufferId: Long, val text: String, val after: IntRange)

// What the pane's + and context menu insert, as the toolbar does: its label and icon, the words it writes
// for the user to type over, and how the toolbar's own function writes it on an empty line. The picture
// goes through the toolbar's file dialog, and the divider has no button of its own
enum class PaneInsertKind(
    val label: StringResource,
    val icon: ImageVector,
    val words: List<StringResource> = emptyList(),
) {
    Text(Res.string.composition_insert_text, ToolbarIconPack.Pilcrow),
    Heading1(Res.string.toolbar_heading_1, ToolbarIconPack.TextSize, listOf(Res.string.toolbar_word_title)),
    Heading2(Res.string.toolbar_heading_2, ToolbarIconPack.TextSize, listOf(Res.string.toolbar_word_title)),
    Heading3(Res.string.toolbar_heading_3, ToolbarIconPack.TextSize, listOf(Res.string.toolbar_word_title)),
    BulletList(Res.string.composition_insert_bullet_list, ToolbarIconPack.Pilcrow),
    NumberedList(Res.string.composition_insert_numbered_list, ToolbarIconPack.Pilcrow),
    Checklist(Res.string.toolbar_checkbox, ToolbarIconPack.Checkbox),
    Quote(Res.string.toolbar_blockquote, ToolbarIconPack.Blockquote),
    Code(Res.string.toolbar_code, ToolbarIconPack.Prompt),
    Table(Res.string.toolbar_table, ToolbarIconPack.TableRow, listOf(Res.string.toolbar_word_column_1, Res.string.toolbar_word_column_2)),
    Graph(Res.string.toolbar_graph, ToolbarIconPack.ChartDots, listOf(Res.string.toolbar_word_title)),
    Field(Res.string.toolbar_field, ToolbarIconPack.Variable, listOf(Res.string.toolbar_word_label, Res.string.toolbar_word_field_name)),
    Section(Res.string.toolbar_collapsed_section, ToolbarIconPack.SourceCode, listOf(Res.string.toolbar_word_title)),
    Picture(Res.string.composition_insert_picture, ToolbarIconPack.Polaroid),
    Divider(Res.string.composition_insert_divider, ToolbarIconPack.SeparatorHorizontal);

    companion object {
        val Title: PaneInsertKind get() = Heading1
        val List: PaneInsertKind get() = Checklist
    }
}

// How the toolbar writes this kind on an empty line, with the words read in the app's language.
// Null for the picture, which the editor writes once its files are chosen
internal fun PaneInsertKind.toolbarWrite(words: kotlin.collections.List<String>): ((TextAndSelection) -> TextAndSelection)? = when (this) {
    PaneInsertKind.Text -> { line -> line }
    // The word to type over, then the toolbar's # on its line
    PaneInsertKind.Heading1 -> { line -> line.typed(words[0]).setHeading(1) }
    PaneInsertKind.Heading2 -> { line -> line.typed(words[0]).setHeading(2) }
    PaneInsertKind.Heading3 -> { line -> line.typed(words[0]).setHeading(3) }
    PaneInsertKind.BulletList -> { line -> line.typed("- ").let { it.copy(selection = TextRange(it.selection.max)) } }
    PaneInsertKind.NumberedList -> { line -> line.typed("1. ").let { it.copy(selection = TextRange(it.selection.max)) } }
    PaneInsertKind.Checklist -> { line -> line.toggleCheckbox() }
    PaneInsertKind.Quote -> { line -> line.toggleQuote() }
    PaneInsertKind.Code -> { line -> line.toggleCode() }
    PaneInsertKind.Table -> { line -> line.insertTableOrRow(words[0], words[1]) }
    PaneInsertKind.Graph -> { line -> line.insertGraph(words[0]) }
    PaneInsertKind.Field -> { line -> line.insertField(words[0], words[1]) }
    PaneInsertKind.Section -> { line -> line.toggleDetailsSection(words[0]) }
    PaneInsertKind.Divider -> { line -> line.typed("---").let { it.copy(selection = TextRange(it.selection.max)) } }
    PaneInsertKind.Picture -> null
}

// The insert actions for all kinds, grouped with dividers between major categories matching the toolbar layout
@Composable
internal fun paneInsertMenuEntries(onInsert: (PaneInsertKind) -> Unit): kotlin.collections.List<NoteeMenuEntry> {
    return PaneInsertKind.entries.flatMap { kind ->
        val entry = NoteeMenuEntry.Action(
            label = stringResource(kind.label),
            icon = kind.icon,
            onClick = { onInsert(kind) },
        )
        if (kind == PaneInsertKind.BulletList ||
            kind == PaneInsertKind.Quote ||
            kind == PaneInsertKind.Table ||
            kind == PaneInsertKind.Section
        ) {
            listOf(NoteeMenuEntry.Divider, entry)
        } else {
            listOf(entry)
        }
    }
}

// The text with a word typed at the cursor, selected
internal fun TextAndSelection.typed(word: String): TextAndSelection {
    val at = selection.min
    return TextAndSelection(text.substring(0, at) + word + text.substring(at), TextRange(at, at + word.length))
}

// The new block a toolbar function writes after the part at after, and where its selection goes in
// the block. It runs on the note itself, with an empty line there, so that a field gets a name no
// other field has. Null when the function wrote anything outside that line
internal fun paneBlockOf(text: String, after: IntRange, write: (TextAndSelection) -> TextAndSelection): Pair<String, TextRange>? {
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

// Writes the block a toolbar function gives after the part at the place, with a blank line on each
// side, in one step of Annuler, and selects in the editor what the toolbar would. Nothing is written
// unless the note is still the text the place was chosen in. False when nothing was
internal fun NoteEditorSession.writePaneInsert(place: PanePlace, write: (TextAndSelection) -> TextAndSelection): Boolean {
    if (editorStateFlow.value.bufferId != place.bufferId || editorStateFlow.value.textFieldValue.text != place.text) return false
    val (block, selection) = paneBlockOf(place.text, place.after, write) ?: return false
    val (edit, start) = noteeBlockInsertEdit(place.text, place.after, block) ?: return false
    if (!writeNoteEdits(place.bufferId, place.text, listOf(edit))) return false
    val written = place.text.withNoteeEdits(listOf(edit))
    // Only the cursor moves: no step of its own
    edit(place.bufferId) { current ->
        if (current.text == written) current.copy(selection = TextRange(start + selection.start, start + selection.end)) else current
    }
    return true
}

// Moves the part at moved next to the part at target, after or before it, in one step of Annuler.
// Nothing is written unless the note is still this text and both are parts of one list in it
internal fun NoteEditorSession.writePaneMove(bufferId: Long, text: String, moved: IntRange, target: IntRange, after: Boolean): Boolean {
    if (editorStateFlow.value.bufferId != bufferId || editorStateFlow.value.textFieldValue.text != text) return false
    val edits = noteeBlockMoveEdits(text, moved, target, after) ?: return false
    return writeNoteEdits(bufferId, text, edits)
}

// Moves one line of a paragraph or one item of a list, as its handle took it, in one step of
// Annuler. Nothing is written unless the note is still this text and reads as the move means
internal fun NoteEditorSession.writePanePieceMove(bufferId: Long, text: String, piece: NoteePiece, landing: NoteePieceLanding): Boolean {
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
