package com.melanoxy.noteelus.ui.screens.composition

import androidx.compose.ui.graphics.Color
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.melanoxy.noteelus.data.repository.NoteRepository
import com.melanoxy.noteelus.data.services.NoteeManager
import com.melanoxy.noteelus.ui.components.codeDetector.model.CodeLang
import com.melanoxy.noteelus.ui.components.codeDetector.parser.ParseResult
import com.melanoxy.noteelus.ui.components.codeDetector.prettify.PrettifyParser
import com.melanoxy.noteelus.ui.components.codeDetector.prettify.parser.Prettify.Companion.NR_LOGIC_KEY_TITLE
import com.melanoxy.noteelus.ui.components.codeDetector.prettify.parser.Prettify.Companion.PR_PLAIN
import com.melanoxy.noteelus.ui.components.items.composeViewItems.noteeTitle.NoteeTitleSize
import com.melanoxy.noteelus.ui.components.items.composeViewItems.noteeTitle.NoteeTitleUiState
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
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.window_control_button_collapse_composition_screen
import noteelus.composeapp.generated.resources.window_control_button_maximize_minimize_composition_screen
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject

class CompositionViewModel : ViewModel(), KoinComponent {

    // ---- DI ----
    private val noteRepository: NoteRepository by inject()
    private val noteeManager: NoteeManager by inject()
    private val navigator: Navigator by inject()

    private val logicParser = PrettifyParser()
    private val langProvider = CodeLang.LogicNotee.langProvider

    private val windowControlButtonListInitial = listOf(

        WindowControlButtonStateItem(
            color = CoralOrangeColor.copy(alpha = 0.7f),
            colorHover = CoralOrangeColor,
            iconImageVector = NoteeIconPack.CaretRight,
            contentDescriptionResourceId = Res.string.window_control_button_collapse_composition_screen,
            onClick = { onWindowControlActionClick(WindowControlAction.OnFoldCompositionScreenClick) }
        ),

        WindowControlButtonStateItem(
            color = AmberGoldColor.copy(alpha = 0.7f),
            colorHover = AmberGoldColor,
            iconImageVector = NoteeIconPack.ExpandTraffic,
            contentDescriptionResourceId = Res.string.window_control_button_maximize_minimize_composition_screen,
            onClick = { onWindowControlActionClick(WindowControlAction.OnToggleCompositionScreenExpansionClick) }
        ),

        )

    private fun onWindowControlActionClick(windowCtrlActionClick: WindowControlAction) {

        when (windowCtrlActionClick) {
            WindowControlAction.OnToggleCompositionScreenExpansionClick -> {

                viewModelScope.launch {

                    noteeManager.toggleIsCompositionScreenMaximized().also {
                        if(!noteeManager.isCompositionScreenMaximizedStateFlow.value) {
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
            compositionItemListStateFlow = noteRepository.currentNoteContentStateFlow
                .debounce(150) // Add debounce to be less aggressive
                .map { noteContentTextField ->

                    try {

                        val text = noteContentTextField.text
                        val currentNoteParseResult = logicParser.parse(langProvider!!, text)
                        val currentNoteParsedContent =
                            getCurrentNoteParsedContent(currentNoteParseResult, text)

                        currentNoteParseResult.mapIndexed { index, parseResult ->

                            when (parseResult.styleKeysString) {

                                NR_LOGIC_KEY_TITLE -> {

                                    val (title, size) = processTitle(currentNoteParsedContent[index])

                                    CompositionItem.Title(
                                        index = index,
                                        uiState = NoteeTitleUiState(
                                            title = title,
                                            size = NoteeTitleSize.entries[size - 1]
                                        )
                                    )


                                }


                                else -> CompositionItem.Text(
                                    index = index,
                                    text = currentNoteParsedContent[index]
                                )

                            }

                        }


                    } catch (e: Exception) {
                        emptyList()  // Return empty list if any error occurs
                    }


                }.distinctUntilChanged() // Only emit if the result actually changed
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
                viewModelScope,
                SharingStarted.WhileSubscribed(),
                windowControlButtonListInitial
            ),
            isFullScreenStateFlow = noteeManager.isCompositionScreenMaximizedStateFlow
        )

        private fun processTitle(title: String): Pair<String, Int> {
            val hashCount = title.takeWhile { it == '#' }.count()
            // No trimStart() needed since we just want to remove the # symbols
            return title.substring(hashCount) to hashCount
        }


        private fun getCurrentNoteParsedContent(
            currentNoteParsedResult: List<ParseResult>,
            text: String
        ) = currentNoteParsedResult.mapNotNull { parseResult ->

            if (text.isEmpty() || parseResult.offset < 0 ||
                parseResult.length < 0 ||
                parseResult.offset + parseResult.length > text.length
            ) {
                null  // Skip invalid ranges
            } else {

                try {
                    text.substring(parseResult.offset, parseResult.offset + parseResult.length)
                        .let {
                            if (parseResult.styleKeysString == PR_PLAIN) it.trimOneNewline() else it.trim()
                        }//.trim()//.removeLineBreaks()
                } catch (e: Exception) {
                    null  // Skip if substring fails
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