package com.melanoxy.noteelus.ui.screens.composition

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.melanoxy.noteelus.data.repository.noteRepository.NoteRepository
import com.melanoxy.noteelus.data.services.NoteeManager
import com.melanoxy.noteelus.notee.NoteeBlock
import com.melanoxy.noteelus.notee.NoteeGraphChipKind
import com.melanoxy.noteelus.notee.isNoteeBoxMark
import com.melanoxy.noteelus.notee.isNoteeLineEnd
import com.melanoxy.noteelus.notee.isNoteeLineStart
import com.melanoxy.noteelus.notee.isUnknownNoteeComponent
import com.melanoxy.noteelus.notee.noteeGraphKindOf
import com.melanoxy.noteelus.notee.noteeGraphTitleOf
import com.melanoxy.noteelus.notee.noteeTagEnd
import com.melanoxy.noteelus.notee.parseNoteeBlocks
import com.melanoxy.noteelus.notee.readNoteeGraph
import com.melanoxy.noteelus.ui.components.codeDetector.prettify.PrettifyParser
import com.melanoxy.noteelus.ui.components.codeDetector.theme.CodeThemeType
import com.melanoxy.noteelus.ui.components.codeDetector.utils.parseCodeAsAnnotatedString
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeGraph.NoteeGraphChipUiState
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeGraph.NoteeGraphItem
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeGraph.NoteeGraphUiState
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeList.NoteeListItemUiState
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeList.NoteeListUiState
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeTitle.NoteeTitleSize
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeTitle.NoteeTitleUiState
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeVariable.NoteeVariableUiState
import com.melanoxy.noteelus.ui.components.items.trafficLightControls.WindowControlAction
import com.melanoxy.noteelus.ui.components.items.trafficLightControls.WindowControlButtonStateItem
import com.melanoxy.noteelus.ui.icons.NoteeIconPack
import com.melanoxy.noteelus.ui.icons.noteeiconpack.CaretRight
import com.melanoxy.noteelus.ui.icons.noteeiconpack.ExpandTraffic
import com.melanoxy.noteelus.ui.icons.noteeiconpack.MinimizeTraffic
import com.melanoxy.noteelus.ui.navigation.Navigator
import com.melanoxy.noteelus.ui.navigation.NoteeScreen
import com.melanoxy.noteelus.ui.theme.AmberGoldColor
import com.melanoxy.noteelus.ui.theme.CoralOrangeColor
import com.melanoxy.noteelus.ui.theme.TitaniumGrayColor
import com.melanoxy.noteelus.utils.generateDistinctNoteeColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.composition_error_cannot_show
import noteelus.composeapp.generated.resources.composition_error_unclosed_fence
import noteelus.composeapp.generated.resources.composition_error_unclosed_tag
import noteelus.composeapp.generated.resources.composition_error_unknown_file_type
import noteelus.composeapp.generated.resources.composition_error_unreadable_variable
import noteelus.composeapp.generated.resources.composition_graph_chip_decimal_comma
import noteelus.composeapp.generated.resources.composition_graph_chip_different_lengths
import noteelus.composeapp.generated.resources.composition_graph_chip_list_expected
import noteelus.composeapp.generated.resources.composition_graph_chip_no_x_line
import noteelus.composeapp.generated.resources.composition_graph_chip_no_y_line
import noteelus.composeapp.generated.resources.composition_graph_chip_not_a_number
import noteelus.composeapp.generated.resources.composition_graph_chip_other_line
import noteelus.composeapp.generated.resources.composition_graph_chip_second_x_line
import noteelus.composeapp.generated.resources.composition_graph_chip_unclosed_list
import noteelus.composeapp.generated.resources.composition_hint_unknown_component
import noteelus.composeapp.generated.resources.window_control_button_collapse_composition_screen
import noteelus.composeapp.generated.resources.window_control_button_maximize_minimize_composition_screen
import org.jetbrains.compose.resources.StringResource
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject

class CompositionViewModel(
    // How a note is read into its parts, for a test to slow it down
    private val parseNote: (String) -> List<NoteeBlock> = ::parseNoteeBlocks
) : ViewModel(), KoinComponent {

    // ---- DI ----
    private val noteRepository: NoteRepository by inject()
    private val noteeManager: NoteeManager by inject()
    private val navigator: Navigator by inject()
    private val noteEditorSession = noteRepository.noteEditorSession

    // Colours the code blocks, off the main thread: the editor keeps its own parser for itself
    private val codeParser by lazy { PrettifyParser() }

    private val windowControlButtonListInitial = listOf(

        WindowControlButtonStateItem(color = CoralOrangeColor.copy(alpha = 0.7f),
            colorHover = CoralOrangeColor,
            iconImageVector = NoteeIconPack.CaretRight,
            contentDescriptionResourceId = Res.string.window_control_button_collapse_composition_screen,
            onClick = { onWindowControlActionClick(WindowControlAction.OnFoldCompositionScreenClick) }),

        WindowControlButtonStateItem(color = AmberGoldColor.copy(alpha = 0.7f),
            colorHover = AmberGoldColor,
            iconImageVector = NoteeIconPack.ExpandTraffic,
            contentDescriptionResourceId = Res.string.window_control_button_maximize_minimize_composition_screen,
            onClick = { onWindowControlActionClick(WindowControlAction.OnToggleCompositionScreenExpansionClick) }),

        )

    private fun onWindowControlActionClick(windowCtrlActionClick: WindowControlAction) {

        when (windowCtrlActionClick) {
            WindowControlAction.OnToggleCompositionScreenExpansionClick -> {

                viewModelScope.launch {

                    noteeManager.toggleIsCompositionScreenMaximized().also {
                        if (!noteeManager.isCompositionScreenMaximizedStateFlow.value) {
                            navigator.navigateBack()
                        } else {
                            navigator.navigateTo(NoteeScreen.Composition.route)

                        }
                    }

                }


            }

            WindowControlAction.OnFoldCompositionScreenClick -> {
                noteeManager.toggleIsSecondScreenToFold()
            }

        }

    }

    @OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
    val compositionUiState = CompositionUiState(
        compositionItemListStateFlow = noteEditorSession.editorStateFlow
            //.debounce(150) // Add debounce to be less aggressive
            .distinctUntilChangedBy { it.bufferId to it.textFieldValue.text }
            // Off the main thread, so that the editor never waits for it. A newer text cancels the
            // parse of an older one: a parse that ends late can never replace a newer one
            .mapLatest { editorState ->
                withContext(Dispatchers.Default) {
                    compositionItemsOf(bufferId = editorState.bufferId, text = editorState.textFieldValue.text)
                }
            }
            //.distinctUntilChanged() // Only emit if the result actually changed
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(), emptyList()),
        windowControlButtonsStateFlow = noteeManager.isCompositionScreenMaximizedStateFlow.map { isMaximized ->

            windowControlButtonListInitial.let { windowControlButtonStateItems ->

                if (isMaximized) windowControlButtonStateItems.subList(1, 2).map {
                    it.copy( // only one remaining
                        iconImageVector = NoteeIconPack.MinimizeTraffic,
                        color = TitaniumGrayColor,
                        colorHover = Color(0xFFFF5F57)
                    )
                } else windowControlButtonStateItems

            }

        }.stateIn(
            viewModelScope, SharingStarted.WhileSubscribed(), windowControlButtonListInitial
        ),
        isFullScreenStateFlow = noteeManager.isCompositionScreenMaximizedStateFlow
    )

    // One item per part of the note. A part that fails is shown as an error line, the rest of the
    // note as usual
    private fun compositionItemsOf(bufferId: Long, text: String): List<CompositionItem> = try {

        // The key of an item is the n-th part of its kind in this note: typing inside a part, or
        // adding a part of another kind before it, keeps it
        val partsOfKind = mutableMapOf<String, Int>()

        // Blank lines keep the other parts apart, they are not shown
        parseNote(text).filter { it !is NoteeBlock.Blank }.map { block ->

            val raw = text.substring(block.start, block.end)
            val kind = kindOf(block)
            val key = "$bufferId:$kind:${partsOfKind[kind] ?: 0}"
            partsOfKind[kind] = (partsOfKind[kind] ?: 0) + 1

            compositionItemOrError(key = key, raw = raw) {

                when (block) {

                    is NoteeBlock.Title -> CompositionItem.Title(
                        key = key, uiState = NoteeTitleUiState(
                            title = noteeStyledText(block.text),
                            // #### and more take the smallest size there is
                            size = NoteeTitleSize.entries.getOrElse(block.level - 1) { NoteeTitleSize.entries.last() }
                        )
                    )

                    is NoteeBlock.Divider -> CompositionItem.Divider(key = key)

                    is NoteeBlock.Quote -> CompositionItem.Quote(key = key, quote = noteeStyledText(block.text))

                    is NoteeBlock.Tag -> resolveTagToCompositionItem(
                        bufferId = bufferId,
                        key = key,
                        tagStart = block.start,
                        input = raw
                    )

                    is NoteeBlock.UnclosedTag -> CompositionItem.Error(
                        key = key, raw = raw, reason = Res.string.composition_error_unclosed_tag
                    )

                    // A ```graph fence is a graph, any other a code block
                    is NoteeBlock.Code -> noteeGraphKindOf(block.language)?.let { kind ->
                        CompositionItem.Graph(key = key, uiState = graphUiStateOf(kind, block))
                    } ?: CompositionItem.Code(
                        key = key, language = block.language, code = coloredCode(block.language, block.code),
                        hint = Res.string.composition_hint_unknown_component.takeIf { isUnknownNoteeComponent(block.language) }
                    )

                    is NoteeBlock.UnclosedFence -> CompositionItem.Error(
                        key = key, raw = raw, reason = Res.string.composition_error_unclosed_fence
                    )

                    is NoteeBlock.ItemList -> CompositionItem.ItemList(
                        key = key, uiState = NoteeListUiState(
                            items = block.items.map { item ->
                                val line = text.substring(item.start, item.end)
                                NoteeListItemUiState(
                                    level = item.level,
                                    number = item.number,
                                    isChecked = item.isChecked.takeIf { item.box != null },
                                    text = noteeStyledText(item.text),
                                    onCheckedChange = { isChecked ->
                                        item.box?.let { box ->
                                            replaceTaskBoxInCurrentNote(bufferId, item.start, line, box, isChecked)
                                        }
                                    }
                                )
                            }
                        )
                    )

                    is NoteeBlock.Paragraph -> CompositionItem.Text(key = key, text = noteeStyledText(raw))

                    // A table is shown as typed until tables come with M3
                    is NoteeBlock.Table, is NoteeBlock.Blank -> CompositionItem.Text(
                        key = key, text = AnnotatedString(raw)
                    )

                }

            }

        }

    } catch (e: Exception) {
        // Only a note that cannot be parsed at all gets here: it is shown as one error line
        listOf(CompositionItem.Error(key = "$bufferId:note", raw = text, reason = Res.string.composition_error_cannot_show))
    }

    // A ``` block coloured by the prettify language its fence names, plain when it names none
    // prettify knows
    private fun coloredCode(language: String, code: String): AnnotatedString {
        val name = language.lowercase().let { prettifyNameOf[it] ?: it }
        if (!codeParser.knowsLanguage(name)) return AnnotatedString(code)
        return parseCodeAsAnnotatedString(
            parser = codeParser, theme = CodeThemeType.NoteeLight.theme, lang = name, code = code
        )
    }

    // A graph, its series in colours of their own, the labels under its points, and a chip for each
    // line it cannot draw. A graph that draws nothing still shows its title and its chips
    private fun graphUiStateOf(kind: String, block: NoteeBlock.Code): NoteeGraphUiState {
        val graph = readNoteeGraph(block.code)
        val colors = generateDistinctNoteeColors(graph.series.size)
        return NoteeGraphUiState(
            title = noteeGraphTitleOf(block.title),
            graphType = kind,
            // A list has no name: the legend shows its colour alone
            graphItems = graph.series.mapIndexedNotNull { index, yValues ->
                if (yValues == null) null else NoteeGraphItem(
                    label = "", color = colors[index], xUnitLabel = "", yUnitLabel = "",
                    xValues = graph.xValues.take(yValues.size), yValues = yValues
                )
            },
            xLabels = graph.xLabels,
            chips = graph.chips.map { chip -> NoteeGraphChipUiState(chipTextOf(chip.kind), chip.args) }
        )
    }

    // An unclosed tag or fence is a tag or a code block being typed: it keeps the key it will have
    // once closed. A graph is a code block too
    private fun kindOf(block: NoteeBlock): String = when (block) {
        is NoteeBlock.Title -> "title"
        is NoteeBlock.Divider -> "divider"
        is NoteeBlock.Quote -> "quote"
        is NoteeBlock.Table -> "table"
        is NoteeBlock.Tag, is NoteeBlock.UnclosedTag -> "tag"
        is NoteeBlock.Code, is NoteeBlock.UnclosedFence -> "code"
        is NoteeBlock.ItemList -> "list"
        is NoteeBlock.Paragraph -> "paragraph"
        is NoteeBlock.Blank -> "blank"
    }

    private fun resolveTagToCompositionItem(bufferId: Long, key: String, tagStart: Int, input: String): CompositionItem {

        val tagRawFormat = extractTagInfo(input)

        return when (
            val tagCode = parseToTagCode(tagRawFormat)
        ) {

            is TagCode.Variable -> {

                // The field writes its value back through this same pattern: a tag it cannot read
                // would take what is typed and write none of it into the note
                if (!variableTagPattern.matches(input)) {
                    return CompositionItem.Error(key = key, raw = input, reason = Res.string.composition_error_unreadable_variable)
                }

                val varInfo = getVariableTagParameters(input)

                CompositionItem.Variable(
                    key = key, uiState = NoteeVariableUiState(
                        editType = tagCode.parameterOne,
                        inputType = tagCode.parameterTwo,
                        onValueChange = { newValue ->
                            replaceVariableValueInCurrentNote(bufferId, tagStart, input, newValue)
                        },
                        name = varInfo.first,
                        label = varInfo.second,
                        value = varInfo.third
                    )
                )
            }

            else -> CompositionItem.Text(
                key = key, text = AnnotatedString(input)
            )

        }

    }

    // A field can outlive the parse it came from: it writes only over the tag that starts where its
    // own did in the current text, and only if that tag is still the same apart from its value
    private fun replaceVariableValueInCurrentNote(bufferId: Long, tagStart: Int, input: String, newValue: String) {

        noteEditorSession.edit(bufferId) { textFieldValue ->

            val text = textFieldValue.text
            // The end is read again: an earlier write may have made the value longer or shorter
            val tagEnd = noteeTagEnd(text, tagStart)
            val tag = tagEnd?.let { text.substring(tagStart, it) }

            if (tagEnd != null && tag?.updateVariableValue("") == input.updateVariableValue("")) {
                textFieldValue.replaceKeepingSelection(tagStart, tagEnd, tag.updateVariableValue(newValue))
            } else {
                textFieldValue
            }
        }
    }

    // A box can outlive the parse it came from, as a field can: it writes only if its line is
    // still there in the current text, the same apart from what is between its [ ]
    private fun replaceTaskBoxInCurrentNote(bufferId: Long, lineStart: Int, line: String, box: Int, isChecked: Boolean) {

        noteEditorSession.edit(bufferId) { textFieldValue ->

            val text = textFieldValue.text
            val lineEnd = lineStart + line.length
            val isTheSameLine = lineEnd <= text.length &&
                isNoteeLineStart(text, lineStart) && isNoteeLineEnd(text, lineEnd) &&
                text[box].isNoteeBoxMark() &&
                text.substring(lineStart, lineEnd).withEmptyBox(box - lineStart) == line.withEmptyBox(box - lineStart)

            if (isTheSameLine) {
                textFieldValue.replaceKeepingSelection(box, box + 1, if (isChecked) "x" else " ")
            } else {
                textFieldValue
            }
        }
    }

    private fun parseToTagCode(input: String): TagCode {
        // Remove @ symbol and split by first dash
        val cleanInput = input.removePrefix("@")
        val parts = cleanInput.split("-", limit = 3)

        val root = TagRoot.fromCode(parts[0])
        val levelTwoCode = parts.getOrNull(1)
        val levelThreeCode = parts.getOrNull(2)

        return TagCode.create(root, levelTwoCode, levelThreeCode)
    }

    // Helper function to extract tag from complex string formats
    private fun extractTagInfo(input: String): String {
        val tagEndIndex = input.indexOf("{")
        return if (tagEndIndex != -1) {
            input.substring(0, tagEndIndex)
        } else {
            input
        }
    }


    /*    @OptIn(FlowPreview::class)
        val compositionUiState = CompositionUiState(
            demoListParseResult = noteRepository.currentNoteContentStateFlow
                .debounce(150) // Add debounce to be less aggressive
                .map { noteContentTextField ->
                    try {
                        val text = noteContentTextField.text
                        logicParser.parse(langProvider!!,text).mapNotNull { parseResult ->
                            if (text.isEmpty() || parseResult.offset < 0 ||
                                parseResult.length < 0 ||
                                parseResult.offset + parseResult.length > text.length) {
                                null  // Skip invalid ranges
                            } else {
                                try {
                                    "${text.substring(parseResult.offset, parseResult.offset + parseResult.length).removeLineBreaks()} : $parseResult"
                                } catch (e: Exception) {
                                    null  // Skip if substring fails
                                }
                            }
                        }
                    } catch (e: Exception) {
                        emptyList()  // Return empty list if any error occurs
                    }
                }
                .distinctUntilChanged() // Only emit if the result actually changed
                .stateIn(viewModelScope, SharingStarted.WhileSubscribed(), emptyList())
        )*/


}

// A part of the note that fails to become an item is shown as an error line, with its text as typed,
// so that it does not take the rest of the rendered pane with it
internal inline fun compositionItemOrError(key: String, raw: String, build: () -> CompositionItem): CompositionItem {
    return try {
        build()
    } catch (e: Exception) {
        val reason = when (e) {
            is UnknownFileTypeException -> Res.string.composition_error_unknown_file_type
            else -> Res.string.composition_error_cannot_show
        }
        CompositionItem.Error(key = key, raw = raw, reason = reason)
    }
}

// The text of each chip of a graph
private fun chipTextOf(kind: NoteeGraphChipKind): StringResource = when (kind) {
    NoteeGraphChipKind.DecimalComma -> Res.string.composition_graph_chip_decimal_comma
    NoteeGraphChipKind.UnclosedList -> Res.string.composition_graph_chip_unclosed_list
    NoteeGraphChipKind.NotANumber -> Res.string.composition_graph_chip_not_a_number
    NoteeGraphChipKind.ListExpected -> Res.string.composition_graph_chip_list_expected
    NoteeGraphChipKind.DifferentLengths -> Res.string.composition_graph_chip_different_lengths
    NoteeGraphChipKind.SecondXLine -> Res.string.composition_graph_chip_second_x_line
    NoteeGraphChipKind.OtherLine -> Res.string.composition_graph_chip_other_line
    NoteeGraphChipKind.NoXLine -> Res.string.composition_graph_chip_no_x_line
    NoteeGraphChipKind.NoYLine -> Res.string.composition_graph_chip_no_y_line
}

// Kotlin is no language of its own in prettify: its words are in the one it uses by default
private val prettifyNameOf = mapOf("kotlin" to "default-code", "kt" to "default-code", "kts" to "default-code")

// The text with start until end replaced. The cursor and the selection of the editor stay where they
// were in the rest of the text, and one that was inside the replaced range stays inside it
private fun TextFieldValue.replaceKeepingSelection(start: Int, end: Int, replacement: String): TextFieldValue {
    val newEnd = start + replacement.length
    fun moved(offset: Int) = when {
        offset <= start -> offset
        offset >= end -> offset + newEnd - end
        else -> minOf(offset, newEnd)
    }
    return TextFieldValue(
        text = text.replaceRange(start, end, replacement),
        selection = TextRange(moved(selection.start), moved(selection.end)),
        composition = null // what the keyboard was composing has moved
    )
}

// The line with a space between the [ ] of its box, so that two lines are compared apart from it
private fun String.withEmptyBox(box: Int) = replaceRange(box, box + 1, " ")

// @var-edit-str{"label";name="value"}. Reading a tag and writing it back share this one pattern,
// its groups are: all that is before the value, the label, the name, the value, all that is after
private val variableTagPattern =
    """([^{]*\{\s*("[^"]*"|[^;]*?)\s*;\s*([^=;"]*?)\s*=\s*)("[^"]*"|[^;}]*)([\s\S]*)""".toRegex()

// The tag ends at the first } and the value at the next ", so neither can be in the text as is.
// Percent escapes need no change to the patterns. An older value reads as before, unless it holds
// %22, %7D or %25
private fun String.escapeVariableValue(): String =
    replace("%", "%25").replace("\"", "%22").replace("}", "%7D")

private fun String.unescapeVariableValue(): String =
    replace("%7D", "}").replace("%22", "\"").replace("%25", "%")

// name, label, value
internal fun getVariableTagParameters(input: String): Triple<String, String, String> {
    val (_, label, name, value) = variableTagPattern.matchEntire(input)?.destructured
        ?: return Triple("", "", "")

    return Triple(
        name,
        label.removeSurrounding("\""),
        value.trim().removeSurrounding("\"").unescapeVariableValue()
    )
}

internal fun String.updateVariableValue(newValue: String): String {
    return variableTagPattern.matchEntire(this)?.let { matchResult ->
        matchResult.groupValues[1] + "\"" + newValue.escapeVariableValue() + "\"" + matchResult.groupValues[5]
    } ?: this
}
