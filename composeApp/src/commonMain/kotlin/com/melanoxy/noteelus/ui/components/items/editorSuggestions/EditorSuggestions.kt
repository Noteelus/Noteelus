package com.melanoxy.noteelus.ui.components.items.editorSuggestions

import androidx.compose.foundation.background
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import com.melanoxy.noteelus.ui.components.items.menu.NoteeDropdownMenu
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.PopupProperties
import com.melanoxy.noteelus.notee.NoteeConstruct
import com.melanoxy.noteelus.notee.NoteeDefinedName
import com.melanoxy.noteelus.notee.NoteeFunction
import com.melanoxy.noteelus.notee.NOTEE_FIELD_OPTIONS
import com.melanoxy.noteelus.notee.NOTEE_PICTURE_ALIGN
import com.melanoxy.noteelus.notee.NOTEE_PICTURE_CROP
import com.melanoxy.noteelus.notee.NOTEE_PICTURE_ROTATION
import com.melanoxy.noteelus.notee.NOTEE_PICTURE_RATIO
import com.melanoxy.noteelus.notee.NOTEE_PICTURE_WIDTH
import com.melanoxy.noteelus.notee.NOTEE_SECTION_OPEN
import com.melanoxy.noteelus.notee.NoteeSuggestion
import com.melanoxy.noteelus.notee.NoteeSuggestionKind
import com.melanoxy.noteelus.notee.NoteeSuggestionPlace
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.melanoxy.noteelus.notee.NoteeSuggestions
import com.melanoxy.noteelus.notee.noteeSuggestionTriggerAt
import com.melanoxy.noteelus.notee.noteeSuggestionsOf
import com.melanoxy.noteelus.ui.components.codeDetector.prettify.parser.Prettify
import com.melanoxy.noteelus.ui.components.items.menu.NoteeMenuItem
import com.melanoxy.noteelus.ui.components.utils.LocalIsSoftKeyboardOpen
import com.melanoxy.noteelus.ui.components.utils.clickable
import com.melanoxy.noteelus.ui.icons.ToolbarIconPack
import com.melanoxy.noteelus.ui.icons.toolbariconpack.Blockquote
import com.melanoxy.noteelus.ui.icons.toolbariconpack.ChartDots
import com.melanoxy.noteelus.ui.icons.toolbariconpack.ColorSwatch
import com.melanoxy.noteelus.ui.icons.toolbariconpack.InnerShadowBottomLeft
import com.melanoxy.noteelus.ui.icons.toolbariconpack.Link
import com.melanoxy.noteelus.ui.icons.toolbariconpack.NoteLink
import com.melanoxy.noteelus.ui.icons.toolbariconpack.Polaroid
import com.melanoxy.noteelus.ui.icons.toolbariconpack.Prompt
import com.melanoxy.noteelus.ui.icons.toolbariconpack.SourceCode
import com.melanoxy.noteelus.ui.icons.toolbariconpack.TableRow
import com.melanoxy.noteelus.ui.icons.toolbariconpack.Underline
import com.melanoxy.noteelus.ui.icons.toolbariconpack.Variable
import com.melanoxy.noteelus.ui.screens.composition.prettifyNameOf
import com.melanoxy.noteelus.ui.theme.DefaultPadding
import com.melanoxy.noteelus.ui.theme.ElectricBlueColor
import com.melanoxy.noteelus.ui.theme.ForestGreenColor
import com.melanoxy.noteelus.ui.theme.IconSize
import com.melanoxy.noteelus.ui.theme.MediumPadding
import com.melanoxy.noteelus.ui.theme.PhoenixRedColor
import com.melanoxy.noteelus.ui.theme.SmallIconSize
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.editor_suggestion_api
import noteelus.composeapp.generated.resources.editor_suggestion_api_key
import noteelus.composeapp.generated.resources.editor_suggestion_args_if
import noteelus.composeapp.generated.resources.editor_suggestion_args_len
import noteelus.composeapp.generated.resources.editor_suggestion_args_list
import noteelus.composeapp.generated.resources.editor_suggestion_args_number
import noteelus.composeapp.generated.resources.editor_suggestion_args_round
import noteelus.composeapp.generated.resources.editor_suggestion_args_text
import noteelus.composeapp.generated.resources.editor_suggestion_args_values
import noteelus.composeapp.generated.resources.editor_suggestion_callout
import noteelus.composeapp.generated.resources.editor_suggestion_code
import noteelus.composeapp.generated.resources.editor_suggestion_colour
import noteelus.composeapp.generated.resources.editor_suggestion_column
import noteelus.composeapp.generated.resources.editor_suggestion_field
import noteelus.composeapp.generated.resources.editor_suggestion_graph
import noteelus.composeapp.generated.resources.editor_suggestion_highlight
import noteelus.composeapp.generated.resources.editor_suggestion_key_align
import noteelus.composeapp.generated.resources.editor_suggestion_key_crop
import noteelus.composeapp.generated.resources.editor_suggestion_key_open
import noteelus.composeapp.generated.resources.editor_suggestion_key_options
import noteelus.composeapp.generated.resources.editor_suggestion_key_rotation
import noteelus.composeapp.generated.resources.editor_suggestion_key_ratio
import noteelus.composeapp.generated.resources.editor_suggestion_key_width
import noteelus.composeapp.generated.resources.editor_suggestion_link
import noteelus.composeapp.generated.resources.editor_suggestion_linked_name
import noteelus.composeapp.generated.resources.editor_suggestion_section
import noteelus.composeapp.generated.resources.editor_suggestion_table
import noteelus.composeapp.generated.resources.editor_suggestion_underline
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

// While a formula or a construct of Notee 1 is typed in the raw editor, the choices it can take
// next: a menu under the caret, or a row of chips above a phone's keyboard

// The code languages the app colours, read once from the colouring itself. Kotlin is no language
// of prettify's own, and the pane colours it all the same
private val codeLanguages: List<String> by lazy {
    (Prettify().languageNames() + prettifyNameOf.keys.maxBy { it.length }).distinct().sorted()
}

// How many choices show at once: the lit one is always among them
private const val SHOWN_CHOICES = 8

// What the list keeps across the keys: the choice lit by the arrows, and where Esc closed it
internal class SuggestionsMemory {
    var lit by mutableStateOf<Pair<Any, Int>?>(null)
    var closedAt by mutableStateOf<Int?>(null)
}

// The list as it shows now. Taking a choice hands the session a change, which writes it as one step
class EditorSuggestions internal constructor(
    val suggestions: NoteeSuggestions,
    val asChips: Boolean,
    private val memory: SuggestionsMemory,
    private val onTake: ((TextFieldValue) -> TextFieldValue) -> Unit,
) {
    private val litKey: Any = suggestions.trigger.let { Triple(it.start, it.from, it.typed) }

    // The choice Enter takes: none until something is typed after the trigger or an arrow is pressed,
    // so that an Enter right after a = or a ``` is still a new line. Read from the memory each time:
    // a key right after an arrow, before the next frame, takes the choice the arrow lit
    val lit: Int
        get() = memory.lit?.takeIf { it.first == litKey }?.second?.takeIf { it < suggestions.choices.size }
            ?: if (suggestions.trigger.typed.isEmpty()) -1 else 0

    fun take(choice: NoteeSuggestion) {
        val suggestions = suggestions
        onTake { value ->
            suggestions.taken(choice, value.text, value.selection.min, value.selection.max)
                ?.let { (text, caret) -> TextFieldValue(text, TextRange(caret)) }
                ?: value
        }
    }

    fun move(delta: Int) {
        val count = suggestions.choices.size
        val next = if (lit < 0) (if (delta > 0) 0 else count - 1) else (lit + delta + count) % count
        memory.lit = litKey to next
    }

    fun close() {
        memory.closedAt = suggestions.trigger.start
    }

    // The keys of the list, while it shows as a menu: the arrows, Enter and Tab on a lit choice, and
    // Esc. Their key ups go too, so that the field never sees half of a key. Anything else, and a key
    // with a modifier, goes on to the field
    fun onKey(event: KeyEvent): Boolean {
        if (asChips || event.isCtrlPressed || event.isMetaPressed || event.isAltPressed || event.isShiftPressed) return false
        val isTaken = when (event.key) {
            Key.DirectionDown, Key.DirectionUp, Key.Escape -> true
            Key.Enter, Key.NumPadEnter, Key.Tab -> lit >= 0
            else -> false
        }
        if (!isTaken) return false
        if (event.type == KeyEventType.KeyDown) when (event.key) {
            Key.DirectionDown -> move(1)
            Key.DirectionUp -> move(-1)
            Key.Escape -> close()
            else -> take(suggestions.choices[lit])
        }
        return true
    }

    // The choices that show: SHOWN_CHOICES of them, around the lit one
    val shown: List<IndexedValue<NoteeSuggestion>>
        get() {
            val all = suggestions.choices.withIndex().toList()
            if (all.size <= SHOWN_CHOICES) return all
            val first = (lit - SHOWN_CHOICES + 1).coerceIn(0, all.size - SHOWN_CHOICES)
            return all.subList(first, first + SHOWN_CHOICES)
        }
}

// The list at the caret of this text, or null when there is none. namesOf reads the names the note
// defines, off the main thread; it is asked only while a trigger needs them, so typing prose reads
// nothing. onTake writes a choice through the session
@Composable
fun rememberEditorSuggestions(
    bufferId: Long,
    value: TextFieldValue,
    namesOf: suspend (String) -> List<NoteeDefinedName>,
    onTake: ((TextFieldValue) -> TextFieldValue) -> Unit,
): EditorSuggestions? {
    val memory = remember(bufferId) { SuggestionsMemory() }
    val caret = if (value.selection.collapsed) value.selection.start else -1
    val trigger = remember(value.text, caret) { if (caret >= 0) noteeSuggestionTriggerAt(value.text, caret) else null }

    // The names of the note as last read: they rarely change while a formula is typed, so the list
    // keeps them until the new ones are read
    var names by remember(bufferId) { mutableStateOf(emptyList<NoteeDefinedName>()) }
    val textToRead = value.text.takeIf { trigger?.needsNames == true }
    LaunchedEffect(textToRead) {
        if (textToRead != null) names = namesOf(textToRead)
    }

    // Esc closes the list until the caret leaves its trigger
    LaunchedEffect(trigger?.start) {
        if (memory.closedAt != trigger?.start) memory.closedAt = null
    }

    // The languages are read once off the main thread, when the editor opens: reading them builds
    // the colouring of every language
    LaunchedEffect(Unit) { withContext(Dispatchers.Default) { codeLanguages } }
    val suggestions = remember(trigger, names) {
        trigger?.let { noteeSuggestionsOf(it, names, if (it.place == NoteeSuggestionPlace.Fence) codeLanguages else emptyList()) }
    }
        ?.takeIf { it.trigger.start != memory.closedAt }
        ?: return null
    return EditorSuggestions(suggestions, asChips = LocalIsSoftKeyboardOpen.current == true, memory, onTake)
}

// ---- THE MENU ----

// The list as the app's menu, opened at the box it is in: under it, or above it near the bottom of
// the window. It never takes the focus, so the keys go on reaching the note
@Composable
fun EditorSuggestionMenu(suggestions: EditorSuggestions) {
    NoteeDropdownMenu(
        expanded = true,
        onDismissRequest = suggestions::close,
        properties = PopupProperties(focusable = false),
    ) {
        suggestions.shown.forEach { (index, choice) ->
            val look = lookOf(suggestions, choice)
            NoteeMenuItem(
                label = choice.label,
                icon = look.icon,
                iconTint = look.tint,
                shortcut = look.hint?.let { stringResource(it) },
                isLit = index == suggestions.lit,
                onClick = { suggestions.take(choice) },
            )
        }
    }
}

// ---- THE CHIPS ----

// The list as a row of chips, for a phone: above its keyboard, with the toolbar's boxes. A chip is
// tapped, never focused, so the keyboard stays open
@Composable
fun EditorSuggestionChips(suggestions: EditorSuggestions, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.background)
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = DefaultPadding, vertical = DefaultPadding),
        horizontalArrangement = Arrangement.spacedBy(DefaultPadding),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        suggestions.suggestions.choices.forEachIndexed { index, choice ->
            SuggestionChip(choice, lookOf(suggestions, choice), isLit = index == suggestions.lit) { suggestions.take(choice) }
        }
    }
}

@Composable
private fun SuggestionChip(choice: NoteeSuggestion, look: ChoiceLook, isLit: Boolean, onClick: () -> Unit) {
    val interactionSource = remember { MutableInteractionSource() }
    val isHovered by interactionSource.collectIsHoveredAsState()
    val isAccent = isLit || isHovered
    val content = if (isAccent) MaterialTheme.colorScheme.background else MaterialTheme.colorScheme.onBackground
    Row(
        modifier = Modifier
            .height(IconSize)
            .pointerHoverIcon(PointerIcon.Hand)
            .hoverable(interactionSource)
            .background(
                color = if (isAccent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onTertiary,
                shape = RoundedCornerShape(4.dp),
            )
            .focusProperties { canFocus = false }
            .clickable(interactionSource = interactionSource, onClick = onClick)
            .padding(horizontal = MediumPadding),
        horizontalArrangement = Arrangement.spacedBy(DefaultPadding),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = look.icon,
            contentDescription = null,
            modifier = Modifier.size(SmallIconSize),
            tint = if (isAccent) content else look.tint ?: MaterialTheme.colorScheme.primary,
        )
        Text(choice.label, color = content, style = MaterialTheme.typography.labelLarge)
    }
}

// ---- WHAT EACH CHOICE LOOKS LIKE ----

// The icon of a choice, as the toolbar's button that writes the same thing, its tint when it is a
// colour, and its hint
private class ChoiceLook(val icon: ImageVector, val hint: StringResource?, val tint: Color? = null)

private fun lookOf(suggestions: EditorSuggestions, choice: NoteeSuggestion): ChoiceLook = when (choice.kind) {
    NoteeSuggestionKind.Function -> ChoiceLook(ToolbarIconPack.Prompt, argumentsOf(choice.function!!))
    NoteeSuggestionKind.Column -> ChoiceLook(ToolbarIconPack.TableRow, Res.string.editor_suggestion_column)
    NoteeSuggestionKind.Table -> ChoiceLook(ToolbarIconPack.TableRow, Res.string.editor_suggestion_table)
    NoteeSuggestionKind.Field, NoteeSuggestionKind.Directive -> ChoiceLook(ToolbarIconPack.Variable, Res.string.editor_suggestion_field)
    NoteeSuggestionKind.Api, NoteeSuggestionKind.ApiFence -> ChoiceLook(ToolbarIconPack.Link, Res.string.editor_suggestion_api)
    NoteeSuggestionKind.ApiKey -> ChoiceLook(ToolbarIconPack.Link, Res.string.editor_suggestion_api_key)
    NoteeSuggestionKind.Link, NoteeSuggestionKind.NoteLink -> ChoiceLook(ToolbarIconPack.NoteLink, Res.string.editor_suggestion_link)
    NoteeSuggestionKind.LinkedName -> ChoiceLook(ToolbarIconPack.NoteLink, Res.string.editor_suggestion_linked_name)
    NoteeSuggestionKind.Section -> ChoiceLook(ToolbarIconPack.SourceCode, Res.string.editor_suggestion_section)
    NoteeSuggestionKind.Graph -> ChoiceLook(ToolbarIconPack.ChartDots, Res.string.editor_suggestion_graph)
    NoteeSuggestionKind.Language -> ChoiceLook(ToolbarIconPack.Prompt, Res.string.editor_suggestion_code)
    NoteeSuggestionKind.Colour -> ChoiceLook(
        ToolbarIconPack.InnerShadowBottomLeft, Res.string.editor_suggestion_colour,
        tint = when (choice.label) {
            "red" -> PhoenixRedColor
            "green" -> ForestGreenColor
            else -> ElectricBlueColor
        },
    )
    NoteeSuggestionKind.Highlight -> ChoiceLook(ToolbarIconPack.ColorSwatch, Res.string.editor_suggestion_highlight)
    NoteeSuggestionKind.Underline -> ChoiceLook(ToolbarIconPack.Underline, Res.string.editor_suggestion_underline)
    NoteeSuggestionKind.Callout -> ChoiceLook(ToolbarIconPack.Blockquote, Res.string.editor_suggestion_callout)
    NoteeSuggestionKind.Key -> ChoiceLook(
        icon = when (suggestions.suggestions.trigger.construct) {
            NoteeConstruct.Picture, NoteeConstruct.Video -> ToolbarIconPack.Polaroid
            NoteeConstruct.Section -> ToolbarIconPack.SourceCode
            NoteeConstruct.Field, null -> ToolbarIconPack.Variable
        },
        hint = when (choice.label) {
            NOTEE_PICTURE_WIDTH -> Res.string.editor_suggestion_key_width
            NOTEE_PICTURE_ALIGN -> Res.string.editor_suggestion_key_align
            NOTEE_PICTURE_CROP -> Res.string.editor_suggestion_key_crop
            NOTEE_PICTURE_ROTATION -> Res.string.editor_suggestion_key_rotation
            NOTEE_PICTURE_RATIO -> Res.string.editor_suggestion_key_ratio
            NOTEE_FIELD_OPTIONS -> Res.string.editor_suggestion_key_options
            NOTEE_SECTION_OPEN -> Res.string.editor_suggestion_key_open
            else -> null
        },
    )
}

// What a function is given, as its hint: a new function of the evaluator has to say it here
private fun argumentsOf(function: NoteeFunction): StringResource = when (function) {
    NoteeFunction.Sum, NoteeFunction.Avg, NoteeFunction.Min, NoteeFunction.Max -> Res.string.editor_suggestion_args_values
    NoteeFunction.Count -> Res.string.editor_suggestion_args_list
    NoteeFunction.Round -> Res.string.editor_suggestion_args_round
    NoteeFunction.Abs, NoteeFunction.Floor, NoteeFunction.Ceil -> Res.string.editor_suggestion_args_number
    NoteeFunction.If -> Res.string.editor_suggestion_args_if
    NoteeFunction.Len -> Res.string.editor_suggestion_args_len
    NoteeFunction.Upper, NoteeFunction.Lower -> Res.string.editor_suggestion_args_text
}
