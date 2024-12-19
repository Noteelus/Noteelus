package com.melanoxy.noteelus.ui.screens.composition

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.melanoxy.noteelus.data.repository.NoteRepository
import com.melanoxy.noteelus.ui.components.codeDetector.model.CodeLang
import com.melanoxy.noteelus.ui.components.codeDetector.parser.ParseResult
import com.melanoxy.noteelus.ui.components.codeDetector.prettify.PrettifyParser
import com.melanoxy.noteelus.ui.components.codeDetector.prettify.parser.Prettify.Companion.NR_LOGIC_KEY_TITLE
import com.melanoxy.noteelus.ui.components.codeDetector.prettify.parser.Prettify.Companion.PR_PLAIN
import com.melanoxy.noteelus.ui.components.items.composeViewItems.noteeTitle.NoteeTitleSize
import com.melanoxy.noteelus.ui.components.items.composeViewItems.noteeTitle.NoteeTitleUiState
import com.melanoxy.noteelus.utils.trimOneNewline
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject

class CompositionViewModel : ViewModel(), KoinComponent {

    // ---- DI ----
    private val noteRepository: NoteRepository by inject()

    private val logicParser = PrettifyParser()
    private val langProvider = CodeLang.LogicNotee.langProvider

    @OptIn(FlowPreview::class)
    val compositionUiState = CompositionUiState(
        compositionItemList = noteRepository.currentNoteContentStateFlow
            .debounce(150) // Add debounce to be less aggressive
            .map { noteContentTextField ->

                try {

                    val text = noteContentTextField.text
                    val currentNoteParseResult = logicParser.parse(langProvider!!, text)
                    val currentNoteParsedContent = getCurrentNoteParsedContent(currentNoteParseResult, text)

                    currentNoteParseResult.mapIndexed { index, parseResult ->

                        when(parseResult.styleKeysString){

                            NR_LOGIC_KEY_TITLE -> {

                                val (title, size) = processTitle(currentNoteParsedContent[index])

                                CompositionItem.Title(
                                    index = index,
                                    uiState = NoteeTitleUiState(
                                        title = title,
                                        size = NoteeTitleSize.entries[size-1]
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
                    emptyList<CompositionItem>()  // Return empty list if any error occurs
                }


            }.distinctUntilChanged() // Only emit if the result actually changed
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(), emptyList())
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
                text.substring(parseResult.offset, parseResult.offset + parseResult.length).let {
                    if(parseResult.styleKeysString == PR_PLAIN) it.trimOneNewline() else it.trim()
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