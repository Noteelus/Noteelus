package com.melanoxy.noteelus.ui.screens.composition

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import com.melanoxy.noteelus.core.database.model.KeyShortcut
import com.melanoxy.noteelus.core.database.model.keysName
import com.melanoxy.noteelus.core.notee.NoteeShownValue
import com.melanoxy.noteelus.core.notee.parseNoteeInline
import com.melanoxy.noteelus.core.notee.parseNoteeInlineWithMap
import androidx.compose.ui.text.TextRange
import com.melanoxy.noteelus.core.notee.format.TextAndSelection
import com.melanoxy.noteelus.core.notee.format.TextColor
import com.melanoxy.noteelus.core.notee.format.clearFormatting
import com.melanoxy.noteelus.core.notee.format.toggleBold
import com.melanoxy.noteelus.core.notee.format.toggleCode
import com.melanoxy.noteelus.core.notee.format.toggleHighlight
import com.melanoxy.noteelus.core.notee.format.toggleItalic
import com.melanoxy.noteelus.core.notee.format.toggleStrikethrough
import com.melanoxy.noteelus.core.notee.format.toggleTextColor
import com.melanoxy.noteelus.core.notee.format.toggleUnderline
import com.melanoxy.noteelus.ui.components.items.menu.NoteeMenuEntry
import com.melanoxy.noteelus.core.designsystem.icons.ToolbarIconPack
import com.melanoxy.noteelus.core.designsystem.icons.toolbariconpack.Bold
import com.melanoxy.noteelus.core.designsystem.icons.toolbariconpack.ColorFilter
import com.melanoxy.noteelus.core.designsystem.icons.toolbariconpack.ColorSwatch
import com.melanoxy.noteelus.core.designsystem.icons.toolbariconpack.Eraser
import com.melanoxy.noteelus.core.designsystem.icons.toolbariconpack.Italic
import com.melanoxy.noteelus.core.designsystem.icons.toolbariconpack.Link
import com.melanoxy.noteelus.core.designsystem.icons.toolbariconpack.MathFunction
import com.melanoxy.noteelus.core.designsystem.icons.toolbariconpack.NoteLink
import com.melanoxy.noteelus.core.designsystem.icons.toolbariconpack.Prompt
import com.melanoxy.noteelus.core.designsystem.icons.toolbariconpack.Strikethrough
import com.melanoxy.noteelus.core.designsystem.icons.toolbariconpack.Underline
import com.melanoxy.noteelus.core.designsystem.icons.toolbariconpack.Variable
import com.melanoxy.noteelus.core.designsystem.theme.parseHexColor
import com.melanoxy.noteelus.core.designsystem.theme.ElectricBlueColor
import com.melanoxy.noteelus.core.designsystem.theme.ForestGreenColor
import com.melanoxy.noteelus.core.designsystem.theme.PhoenixRedColor
import com.melanoxy.noteelus.core.resources.Res
import com.melanoxy.noteelus.core.resources.toolbar_bold
import com.melanoxy.noteelus.core.resources.toolbar_code
import com.melanoxy.noteelus.core.resources.toolbar_highlight
import com.melanoxy.noteelus.core.resources.toolbar_italic
import com.melanoxy.noteelus.core.resources.toolbar_remove_syntax
import com.melanoxy.noteelus.core.resources.toolbar_strikethrough
import com.melanoxy.noteelus.core.resources.toolbar_underline
import org.jetbrains.compose.resources.StringResource

// What a text of the pane being typed in offers at the top of its menu (the backlog's row R): with
// text selected, the marks of the editor's toolbar, written by its own functions; with a caret, what
// the toolbar writes there. Couper, Copier and Coller follow, then the block's own entries

// The marks of the toolbar, in its order, each written by its own function as its button writes it:
// a selection's menu offers them as a row of buttons, with their keys where the toolbar has some
enum class PaneMark(
    val label: StringResource,
    val icon: ImageVector,
    val keys: KeyShortcut? = null,
    val function: (TextAndSelection) -> TextAndSelection,
) {
    Bold(Res.string.toolbar_bold, ToolbarIconPack.Bold, KeyShortcut.BOLD, TextAndSelection::toggleBold),
    Italic(Res.string.toolbar_italic, ToolbarIconPack.Italic, KeyShortcut.ITALIC, TextAndSelection::toggleItalic),
    Underline(Res.string.toolbar_underline, ToolbarIconPack.Underline, KeyShortcut.UNDERLINE, TextAndSelection::toggleUnderline),
    Strikethrough(Res.string.toolbar_strikethrough, ToolbarIconPack.Strikethrough, function = TextAndSelection::toggleStrikethrough),
    Highlight(Res.string.toolbar_highlight, ToolbarIconPack.ColorSwatch, function = TextAndSelection::toggleHighlight),
    Code(Res.string.toolbar_code, ToolbarIconPack.Prompt, function = TextAndSelection::toggleCode),
    Clear(Res.string.toolbar_remove_syntax, ToolbarIconPack.Eraser, function = TextAndSelection::clearFormatting),
}

// The colours of the toolbar's « Couleur du texte », as its drop-down tints them
internal val TextColor.tint: Color
    get() = when (this) {
        TextColor.Red -> PhoenixRedColor
        TextColor.Green -> ForestGreenColor
        TextColor.Blue -> ElectricBlueColor
        is TextColor.Custom -> parseHexColor(hex) ?: PhoenixRedColor
    }

// The words of these menus, read once for the whole pane in the app's language, as those of
// « Insérer »: in the order of PaneMark and of TextColor
internal data class PaneTextLabels(
    val marks: List<String>,
    val link: String,
    val colour: String,
    val colours: List<String>,
    val formula: String,
    val value: String,
    val noteLink: String,
)

// What the text being typed in does for each entry, at the caret or on the selection the menu was
// opened on
internal interface PaneTextActions {
    // A function of the toolbar on the selection, or on the word at the caret
    fun format(function: (TextAndSelection) -> TextAndSelection)

    // The link field, as the toolbar's button and Cmd+K open it
    fun link()

    // The card that asks for a formula, written ${…} at the caret
    fun formula()

    // The value of the field of this name, written at the caret
    fun value(name: String)

    // « Lier une note »: the toolbar's picker, and the line written under the block. Null where the
    // text is in no block that can be written after
    val noteLink: (() -> Unit)?
}

// The entries: the marks as a row of buttons and the colours as dots for a selection; the link, a
// formula, a field's value, code and a link to a note for a caret. Code only in a word, which it
// wraps, as the toolbar's button does with a caret: elsewhere it would write two backticks that
// show as they are. None in a text that takes no marks, as code
internal fun paneTextMenuEntries(
    labels: PaneTextLabels,
    hasASelection: Boolean,
    isInAWord: Boolean,
    takesMarks: Boolean,
    fieldNames: List<String>,
    actions: PaneTextActions,
): List<NoteeMenuEntry> {
    if (!takesMarks) return emptyList()
    if (hasASelection) {
        val buttons = PaneMark.entries.map { mark ->
            NoteeMenuEntry.Buttons.Button(labels.marks[mark.ordinal], mark.icon, mark.keys?.keysName()) { actions.format(mark.function) }
        }
        // The link right after the code, as in the toolbar
        val link = NoteeMenuEntry.Buttons.Button(labels.link, ToolbarIconPack.Link, KeyShortcut.LINK.keysName()) { actions.link() }
        return listOf(
            NoteeMenuEntry.Buttons(buttons.take(PaneMark.Code.ordinal + 1) + link + buttons.drop(PaneMark.Code.ordinal + 1)),
            NoteeMenuEntry.Swatches(
                label = labels.colour,
                icon = ToolbarIconPack.ColorFilter,
                swatches = TextColor.entries.mapIndexed { idx, color -> color.tint to labels.colours[idx] },
                selectedIndex = null,
                onSelect = { index -> actions.format { text -> text.toggleTextColor(TextColor.entries[index]) } },
                onSelectCustomHex = { hex -> actions.format { text -> text.toggleTextColor(TextColor.Custom(hex)) } },
            ),
        )
    }
    val value = if (fieldNames.isEmpty()) {
        NoteeMenuEntry.Action(labels.value, ToolbarIconPack.Variable, isEnabled = false, onClick = {})
    } else {
        NoteeMenuEntry.SubMenu(labels.value, ToolbarIconPack.Variable, fieldNames.map { name -> NoteeMenuEntry.Action(name, onClick = { actions.value(name) }) })
    }
    return listOfNotNull(
        NoteeMenuEntry.Action(labels.link, ToolbarIconPack.Link, KeyShortcut.LINK.keysName(), onClick = actions::link),
        NoteeMenuEntry.Action(labels.formula, ToolbarIconPack.MathFunction, onClick = actions::formula),
        value,
        NoteeMenuEntry.Action(labels.marks[PaneMark.Code.ordinal], ToolbarIconPack.Prompt, isEnabled = isInAWord, onClick = { actions.format(PaneMark.Code.function) }),
        actions.noteLink?.let { noteLink -> NoteeMenuEntry.Action(labels.noteLink, ToolbarIconPack.NoteLink, onClick = noteLink) },
    )
}

// What a value of the field name is written as at a caret, the first that reads right there:
// $name, unless a letter, a digit or a _ follows, which it would take as part of the name; else
// ${name}, whose } leaves a mark after it a mark
internal fun paneValueSources(name: String, next: Char?): List<String> =
    if (next != null && (next.isLetterOrDigit() || next == '_')) listOf("\${$name}") else listOf("\$$name", "\${$name}")

// The text with the first of sources written at its caret that reads as one value there, and the
// text around it as it read before: a value written against a mark could undo it, as $prix**gras**
// whose ** follow a letter. Null when none does
internal fun noteeValueWrittenAt(text: TextAndSelection, sources: List<String>): TextAndSelection? {
    if (!text.selection.collapsed) return null
    // Every value shows as one character, whatever it holds
    val oneCharacter: (String) -> NoteeShownValue = { NoteeShownValue("￼", isChip = false) }
    val (before, map) = parseNoteeInlineWithMap(text.text, oneCharacter)
    val at = text.selection.min
    val shownAt = (0 until minOf(before.text.length, map.size)).count { map.sourceEnd(it) <= at }
    val expected = before.text.substring(0, shownAt) + "￼" + before.text.substring(shownAt)
    return sources.firstNotNullOfOrNull { source ->
        val written = text.text.substring(0, at) + source + text.text.substring(at)
        TextAndSelection(written, TextRange(at + source.length)).takeIf { parseNoteeInline(written, oneCharacter).text == expected }
    }
}
