package com.melanoxy.noteelus.ui.screens.composition

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.TextFieldValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.melanoxy.noteelus.data.repository.noteRepository.NoteRepository
import com.melanoxy.noteelus.data.services.NoteeManager
import com.melanoxy.noteelus.ui.components.codeDetector.model.CodeLang
import com.melanoxy.noteelus.ui.components.codeDetector.parser.ParseResult
import com.melanoxy.noteelus.ui.components.codeDetector.prettify.PrettifyParser
import com.melanoxy.noteelus.ui.components.codeDetector.prettify.parser.Prettify.Companion.NR_LOGIC_DIVIDER
import com.melanoxy.noteelus.ui.components.codeDetector.prettify.parser.Prettify.Companion.NR_LOGIC_KEY_QUOTE
import com.melanoxy.noteelus.ui.components.codeDetector.prettify.parser.Prettify.Companion.NR_LOGIC_KEY_TAG
import com.melanoxy.noteelus.ui.components.codeDetector.prettify.parser.Prettify.Companion.NR_LOGIC_KEY_TITLE
import com.melanoxy.noteelus.ui.components.codeDetector.prettify.parser.Prettify.Companion.PR_PLAIN
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeGraph.NoteeGraphUiState
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeGraph.toNoteeGraphItems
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
import com.melanoxy.noteelus.utils.trimOneNewline
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.composition_error_cannot_show
import noteelus.composeapp.generated.resources.composition_error_unknown_file_type
import noteelus.composeapp.generated.resources.window_control_button_collapse_composition_screen
import noteelus.composeapp.generated.resources.window_control_button_maximize_minimize_composition_screen
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject

class CompositionViewModel : ViewModel(), KoinComponent {

    // ---- DI ----
    private val noteRepository: NoteRepository by inject()
    private val noteeManager: NoteeManager by inject()
    private val navigator: Navigator by inject()
    private val noteEditorSession = noteRepository.noteEditorSession

    private val logicParser = PrettifyParser()
    private val langProvider = CodeLang.LogicNotee.langProvider
    private var currentNoteParseResult : List<ParseResult> = emptyList()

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

    @OptIn(FlowPreview::class)
    val compositionUiState = CompositionUiState(
        compositionItemListStateFlow = noteEditorSession.editorStateFlow
            //.debounce(150) // Add debounce to be less aggressive
            .distinctUntilChangedBy { it.bufferId to it.textFieldValue.text }
            .map { editorState ->

                try {

                    val text = editorState.textFieldValue.text
                    currentNoteParseResult = logicParser.parse(langProvider!!, text)
                    val currentNoteParsedContent =
                        getCurrentNoteParsedContent(currentNoteParseResult, text)

                    currentNoteParseResult.mapIndexed { index, parseResult ->

                        // A part that fails is shown as an error line, the rest of the note as usual
                        compositionItemOrError(index = index, raw = currentNoteParsedContent[index]) {

                            when (parseResult.styleKeysString) {

                                NR_LOGIC_KEY_TITLE -> {

                                    val (title, size) = processTitle(currentNoteParsedContent[index])

                                    CompositionItem.Title(
                                        index = index, uiState = NoteeTitleUiState(
                                            title = title,
                                            // #### and more take the smallest size there is
                                            size = NoteeTitleSize.entries.getOrElse(size - 1) { NoteeTitleSize.entries.last() }
                                        )
                                    )


                                }

                                NR_LOGIC_DIVIDER -> CompositionItem.Divider(index = index)

                                NR_LOGIC_KEY_QUOTE -> CompositionItem.Quote(
                                    index = index,
                                    quote = currentNoteParsedContent[index].removePrefix("|")
                                )

                                NR_LOGIC_KEY_TAG -> resolveTagToCompositionItem(
                                    bufferId = editorState.bufferId,
                                    index = index,
                                    input = currentNoteParsedContent[index]
                                )


                                else -> CompositionItem.Text(
                                    index = index, text = currentNoteParsedContent[index]
                                )

                            }

                        }

                    }


                } catch (e: Exception) {
                    // Only a note that cannot be parsed at all gets here: it is shown as one error line
                    listOf(
                        CompositionItem.Error(
                            index = 0,
                            raw = editorState.textFieldValue.text,
                            reason = Res.string.composition_error_cannot_show
                        )
                    )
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

    private fun resolveTagToCompositionItem(bufferId: Long, index: Int, input: String): CompositionItem {

        val tagRawFormat = extractTagInfo(input)

        return when (
            val tagCode = parseToTagCode(tagRawFormat)
        ) {

            is TagCode.Graph -> CompositionItem.Graph(
                    index = index, uiState = NoteeGraphUiState(
                        title = input.substringAfter('{').substringBefore(';').replace("\"", ""),
                        graphType = tagCode.parameterOne,
                        graphItems = input.toNoteeGraphItems()
                    )
                )

            is TagCode.Variable -> {

                val varInfo = getVariableTagParameters(input)

                CompositionItem.Variable(
                    index = index, uiState = NoteeVariableUiState(
                        editType = tagCode.parameterOne,
                        inputType = tagCode.parameterTwo,
                        onValueChange = { newValue ->
                            replaceVariableValueInCurrentNote(bufferId, index, input, newValue)
                        },
                        name = varInfo.first,
                        label = varInfo.second,
                        value = varInfo.third
                    )
                )
            }

            else -> CompositionItem.Text(
                index = index, text = input
            )

        }

    }

    // A field can outlive the parse it came from, it only writes over the variable it was made for
    private fun replaceVariableValueInCurrentNote(bufferId: Long, index: Int, input: String, newValue: String) {

        noteEditorSession.edit(bufferId) { textFieldValue ->

            val text = textFieldValue.text
            val parseResult = currentNoteParseResult.getOrNull(index)
            val tag = parseResult?.let { text.drop(it.offset).take(it.length) }

            if (parseResult != null && tag?.updateVariableValue("") == input.updateVariableValue("")) {
                TextFieldValue(
                    text.replaceRange(parseResult.offset, parseResult.offset + parseResult.length, tag.updateVariableValue(newValue))
                )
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

    private fun processTitle(title: String): Pair<String, Int> {
        val hashCount = title.takeWhile { it == '#' }.count()
        // No trimStart() needed since we just want to remove the # symbols
        return title.substring(hashCount) to hashCount
    }


    // One text per part, at the index of its part: a range that cannot be read gives an empty text
    private fun getCurrentNoteParsedContent(
        currentNoteParsedResult: List<ParseResult>, text: String
    ) = currentNoteParsedResult.map { parseResult ->

        if (text.isEmpty() || parseResult.offset < 0 || parseResult.length < 0 || parseResult.offset + parseResult.length > text.length) {
            ""  // Nothing to read in an invalid range
        } else {

            try {
                text.substring(parseResult.offset, parseResult.offset + parseResult.length).let {
                    if (parseResult.styleKeysString == PR_PLAIN) it.trimOneNewline() else it.trim()
                }//.trim()//.removeLineBreaks()
            } catch (e: Exception) {
                ""  // Nothing to read if substring fails
            }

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
internal inline fun compositionItemOrError(index: Int, raw: String, build: () -> CompositionItem): CompositionItem {
    return try {
        build()
    } catch (e: Exception) {
        val reason = when (e) {
            is UnknownFileTypeException -> Res.string.composition_error_unknown_file_type
            else -> Res.string.composition_error_cannot_show
        }
        CompositionItem.Error(index = index, raw = raw, reason = reason)
    }
}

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
